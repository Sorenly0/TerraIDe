"""Инференс MobileCLIP-S2 для классификации хлебобулочных изделий."""
from io import BytesIO
from pathlib import Path
import json
import warnings

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageOps, UnidentifiedImageError

from bread_label import BreadLabelReader, refine_with_label
from bread_pairs import PAIR_CONFIG, load_pair_heads, refine_pair

ROOT = Path(__file__).resolve().parent
MODELS = ROOT / "models"
CLASSES = json.loads((ROOT / "classes.json").read_text(encoding="utf-8"))
KEYS = [item["id"] for item in CLASSES]
CHECKPOINTS = {
    "trained": "Дообученная модель",
    "adapted": "По описаниям и фотографиям",
    "text": "По описаниям",
}
SAIKA_NEIGHBORS = frozenset({"saika", "baton", "baguette", "ciabatta", "brioche", "toast", "kalach"})
FORM_LOAF_NEIGHBORS = frozenset({"saika", "baton", "toast"})
RYE_NEIGHBORS = frozenset({"borodinsky", "darnitsky", "toast", "baton", "ciabatta", "focaccia"})
# Если первые варианты из одной визуально близкой группы, нужен больший отрыв.
SIMILAR_CLASSES = (
    SAIKA_NEIGHBORS,
    RYE_NEIGHBORS,
    FORM_LOAF_NEIGHBORS | {"darnitsky"},
    frozenset({"bublik", "sushka", "donut", "pretzel"}),
    frozenset({"lavash", "pita", "focaccia"}),
    frozenset({"brioche", "plushka", "vatrushka", "pirozhok", "poppy", "cinnamon", "kulich"}),
)
MAX_BYTES = 20 * 1024 * 1024
MAX_PIXELS = 32_000_000
OUTSIDE_THRESHOLD = 0.18
# Calibrated on held-out bread photos and non-bakery objects. These classes have
# a clear validation gap: known examples score below the listed cutoff, while
# the tested non-bakery objects predicted as the same class score above it.
CLASS_OUTSIDE_THRESHOLDS = {
    "baguette": 0.9995,
    "baton": 0.9995,
    "lavash": 0.9995,
    "pita": 0.9995,
    "toast": 0.995,
    "saika": 0.90,
    "pirozhok": 0.72,
    "sushka": 0.50,
    "donut": 0.98,
    "vatrushka": 0.50,
}


def decode_image(data):
    if not data or len(data) > MAX_BYTES:
        raise ValueError("Выберите непустое изображение размером до 20 МБ.")
    try:
        with warnings.catch_warnings():
            warnings.simplefilter("error", Image.DecompressionBombWarning)
            with Image.open(BytesIO(data)) as original:
                fmt = original.format
                if fmt not in {"JPEG", "PNG", "WEBP", "BMP", "GIF", "TIFF", "AVIF", "ICO"}:
                    raise ValueError("Формат файла не поддерживается.")
                if original.width * original.height > MAX_PIXELS:
                    raise ValueError("Слишком большое разрешение. Допустимо до 32 мегапикселей.")
                image = ImageOps.exif_transpose(original)
                if "A" in image.getbands() or "transparency" in image.info:
                    rgba = image.convert("RGBA")
                    canvas = Image.new("RGB", rgba.size, "white")
                    canvas.paste(rgba, mask=rgba.getchannel("A"))
                    image = canvas
                else:
                    image = image.convert("RGB")
                return image, fmt
    except (UnidentifiedImageError, OSError, Image.DecompressionBombError,
            Image.DecompressionBombWarning, SyntaxError) as exc:
        raise ValueError(
            "Не удалось прочитать изображение. Проверьте формат и целостность файла."
        ) from exc


def normalized(values):
    return values / np.maximum(np.linalg.norm(values, axis=-1, keepdims=True), 1e-8)


class Encoder:
    def __init__(self):
        options = ort.SessionOptions()
        options.intra_op_num_threads = 2
        options.inter_op_num_threads = 1
        self.session = ort.InferenceSession(
            str(MODELS / "vision.onnx"),
            options,
            providers=["CPUExecutionProvider"],
        )

    def encode(self, image):
        center = ImageOps.fit(image, (256, 256), method=Image.Resampling.BILINEAR)
        full = ImageOps.pad(
            image,
            (256, 256),
            method=Image.Resampling.BILINEAR,
            color=image.resize((1, 1)).getpixel((0, 0)),
        )
        pixels = np.asarray([center, full], dtype=np.float32).transpose(0, 3, 1, 2) / 255.0
        vectors = self.session.run(["image_embeds"], {"pixel_values": pixels})[0]
        return normalized(normalized(vectors).mean(axis=0))


def darnitsky_catalog_scores(vector, references):
    """Compare against several independent rye-loaf references and wheat controls."""
    def top_two_mean(matrix):
        similarities = matrix @ vector
        count = min(2, len(similarities))
        return float(np.sort(similarities)[-count:].mean())

    rye = max(
        top_two_mean(references["darnitsky_catalog"]),
        top_two_mean(references["darnitsky"]),
    )
    wheat = max(float(np.max(references[key] @ vector)) for key in (
        "saika", "toast", "wheat_catalog",
    ))
    return rye, wheat


def darnitsky_catalog_bonus(vector, logits, references):
    order = np.argsort(-logits)
    leader = order[0]
    darnitsky = KEYS.index("darnitsky")
    rye, wheat = darnitsky_catalog_scores(vector, references)
    if (
        KEYS[leader] not in (FORM_LOAF_NEIGHBORS | RYE_NEIGHBORS)
        or (darnitsky not in order[:4] and rye < 0.92)
        or logits[leader] - logits[darnitsky] > np.log(8)
    ):
        return 0.0

    # Два независимых визуальных образца должны подтверждать ржано-пшеничный хлеб,
    # а белый пшеничный контроль не должен совпадать с ним сильнее.
    if rye < 0.88 or wheat > rye + 0.025:
        return 0.0
    return float(np.clip(34 * (rye - 0.86), 0, 2.0))


def refine_bread_logits(vector, logits, references):
    leader = KEYS[int(np.argmax(logits))]
    adjusted = logits.copy()
    if leader in SAIKA_NEIGHBORS:
        # Два близких образца снижают влияние случайного сходства с одним кадром.
        closest = np.sort(references["saika"] @ vector)[-2:]
        adjusted[KEYS.index("saika")] += np.clip(16 * (closest.mean() - 0.83), 0, 1.2)
    if leader in RYE_NEIGHBORS:
        toast_similarity = (references["toast"] @ vector).max()
        for category in ("darnitsky", "borodinsky"):
            similarity = (references[category] @ vector).max()
            bonus = np.clip(18 * (similarity - 0.70), 0, 2)
            # Если тостовый хлеб хорошо подтверждён образцом, небольшого
            # сходства с тёмной коркой недостаточно для смены лидера.
            if leader == "toast" and toast_similarity >= 0.84 and toast_similarity + 0.02 >= similarity:
                lead = logits[KEYS.index("toast")] - logits[KEYS.index(category)]
                bonus = min(bonus, 0.8 * lead)
            adjusted[KEYS.index(category)] += bonus
    adjusted[KEYS.index("darnitsky")] += darnitsky_catalog_bonus(vector, adjusted, references)
    return adjusted


def similar_classes(first, second):
    return any(first in group and second in group for group in SIMILAR_CLASSES)


def load_bread_references():
    with np.load(MODELS / "bread_references.npz", allow_pickle=False) as archive:
        references = {key: archive[key] for key in ("saika", "darnitsky", "borodinsky", "toast")}
    with np.load(MODELS / "darnitsky_catalog.npz", allow_pickle=False) as archive:
        references.update(darnitsky_catalog=archive["darnitsky"], wheat_catalog=archive["wheat"])
    return references


def load_outside_references():
    path = MODELS / "outside_references.npz"
    if not path.is_file():
        return np.empty((0, 512), dtype=np.float32)
    with np.load(path, allow_pickle=False) as archive:
        return normalized(archive["vectors"].astype(np.float32))


def robust_outside_similarity(vector, outside_references, neighbors=3):
    """Use consensus from several negatives instead of one accidental nearest match."""
    similarities = outside_references @ vector
    count = min(neighbors, len(similarities))
    if count == 0:
        return float("-inf")
    closest = np.partition(similarities, len(similarities) - count)[-count:]
    return float(np.mean(closest))


def score(vector, checkpoint, bank, references=None, outside_references=None):
    known = bank["labels"] @ vector
    other = float(np.max(bank["other"] @ vector))
    if outside_references is not None and len(outside_references):
        # A single unrelated object can look like bread in a frozen embedding.
        # Require agreement among the three closest negative examples; otherwise
        # a lone cardboard/paper photo can reject a real baguette or loaf.
        other = max(other, robust_outside_similarity(vector, outside_references, neighbors=3))
    scores = known.copy()
    evidence = float(np.max(known))
    if checkpoint in ("adapted", "trained"):
        centers = bank["centers"] if checkpoint == "adapted" else bank["linear_centers"]
        photo = centers @ vector
        scores += 0.32 * photo
        evidence = float(np.max(known + 0.24 * np.maximum(photo - 0.60, 0)))
    margin = min(evidence - other, evidence - 0.16)
    raw_outside = float(1 / (1 + np.exp(np.clip(65 * margin, -50, 50))))
    logits = (
        bank["linear_w"] @ vector + bank["linear_b"]
        if checkpoint == "trained"
        else 55 * scores
    )
    if checkpoint == "trained" and references is not None:
        # Refine class logits before OOD rejection. A real rye loaf can have weak
        # zero-shot evidence even when several independent Darnitsky references agree.
        logits = refine_bread_logits(vector, logits, references)
        rye_support, wheat_support = darnitsky_catalog_scores(vector, references)
        if rye_support >= 0.88 and wheat_support <= rye_support + 0.025:
            raw_outside = min(raw_outside, OUTSIDE_THRESHOLD * 0.75)

    predicted = KEYS[int(np.argmax(logits))]
    class_threshold = CLASS_OUTSIDE_THRESHOLDS.get(predicted, OUTSIDE_THRESHOLD)

    # Convert the class-calibrated cutoff back to the common UI threshold.
    # For classes with a clean validation gap, this prevents a single negative
    # reference from rejecting a real loaf while keeping strong OOD matches rejected.
    outside = raw_outside * OUTSIDE_THRESHOLD / class_threshold
    exp = np.exp(logits - logits.max())
    probabilities = (1 - outside) * exp / exp.sum()
    return probabilities, outside


class Classifier:
    """Активная голова и дополнительные образцы для близких классов хлеба."""

    def __init__(self):
        self.encoder = Encoder()
        with np.load(MODELS / "heads.npz", allow_pickle=False) as archive:
            if list(archive["ids"]) != KEYS:
                raise RuntimeError("Порядок классов не соответствует чекпоинту.")
            self.bank = {
                key: archive[key]
                for key in (
                    "labels", "centers", "other",
                    "linear_w", "linear_b", "linear_centers",
                )
            }

        self.references = load_bread_references()
        self.outside_references = load_outside_references()
        self.pair_heads = load_pair_heads(MODELS / "bread_pairs.npz")
        self.label_reader = BreadLabelReader()

    def predict(self, image):
        vector = self.encoder.encode(image)
        probabilities, outside = score(vector, "trained", self.bank, self.references, self.outside_references)
        pair_uncertain = False
        label_text = None
        if outside < OUTSIDE_THRESHOLD:
            probabilities, pair_uncertain = refine_pair(vector, probabilities, KEYS, self.pair_heads)
            probabilities, label_text = refine_with_label(image, probabilities, KEYS, self.label_reader)
        order = np.argsort(-probabilities)
        best, second = probabilities[order[:2]]
        first_id, second_id = (KEYS[index] for index in order[:2])
        same_rye_family = {first_id, second_id} <= {"darnitsky", "borodinsky", "toast"}
        minimum_gap = 0.20 if same_rye_family else 0.16
        close_pair = similar_classes(first_id, second_id) and best - second < minimum_gap
        status = (
            "outside" if outside >= OUTSIDE_THRESHOLD
            else "uncertain" if best < 0.35 or best - second < 0.08 or close_pair or pair_uncertain
            else "known"
        )
        review_pair = next(
            (pair for pair in PAIR_CONFIG if set(pair) == {first_id, second_id}), None
        ) if status == "uncertain" else None
        return {
            "status": status,
            "label_text": label_text,
            "similar_pair": status == "uncertain" and bool(close_pair or pair_uncertain),
            "review_pair": "_".join(review_pair) if review_pair else None,
            "outside": round(100 * outside, 2),
            "ranking": [
                {
                    "id": KEYS[index],
                    "name": CLASSES[index]["name"],
                    "percent": round(100 * float(probabilities[index]), 2),
                }
                for index in order
            ],
        }
