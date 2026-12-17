"""Инференс MobileCLIP-S2 для классификации хлебобулочных изделий."""
from io import BytesIO
from pathlib import Path
import json
import warnings

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageOps, UnidentifiedImageError

from bread_label import BreadLabelReader, refine_with_label
from bread_pairs import load_pair_heads, refine_pair
from bread_shape import refine_loaf_shape, refine_with_shape
from targeted_bread import refine_targeted, ring_uncertain
from ring_geometry import refine_ring_shape
from photo_support import PhotoSupport
from open_set import OUTSIDE_THRESHOLD, outside_score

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
    frozenset({"bublik", "sushka", "donut", "pretzel", "kalach"}),
    frozenset({"lavash", "pita", "focaccia"}),
    frozenset({"saika", "pirozhok"}),
    frozenset({"saika", "brioche", "vatrushka"}),
    frozenset({"baguette", "focaccia"}),
    frozenset({"brioche", "plushka", "vatrushka", "pirozhok", "poppy", "cinnamon", "kulich"}),
)
MAX_BYTES = 20 * 1024 * 1024
MAX_PIXELS = 32_000_000


def decode_image(data):
    if not data or len(data) > MAX_BYTES:
        raise ValueError("Выберите непустое изображение размером до 20 МБ.")
    try:
        with warnings.catch_warnings():
            warnings.simplefilter("error", Image.DecompressionBombWarning)
            with Image.open(BytesIO(data)) as original:
                fmt = original.format
                if fmt not in {"JPEG", "MPO", "PNG", "WEBP", "BMP", "GIF", "TIFF", "AVIF", "ICO"}:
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
        ort.disable_telemetry_events()
        options = ort.SessionOptions()
        options.intra_op_num_threads = 2
        options.inter_op_num_threads = 1
        self.session = ort.InferenceSession(
            str(MODELS / "shared/vision.onnx"),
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
    with np.load(MODELS / "03_trained/bread_references.npz", allow_pickle=False) as archive:
        references = {key: archive[key] for key in ("saika", "darnitsky", "borodinsky", "toast")}
    with np.load(MODELS / "03_trained/darnitsky_catalog.npz", allow_pickle=False) as archive:
        references.update(darnitsky_catalog=archive["darnitsky"], wheat_catalog=archive["wheat"])
    with np.load(MODELS / "03_trained/bread_shape_text.npz", allow_pickle=False) as archive:
        references["shape_text"] = dict(archive)
    with np.load(MODELS / "03_trained/round_saika_catalog.npz", allow_pickle=False) as archive:
        references["round_saika"] = archive["saika"]
    targeted = MODELS / "03_trained/targeted_bread.npz"
    if targeted.is_file():
        with np.load(targeted, allow_pickle=False) as archive:
            references["targeted"] = dict(archive)
    return references


def load_outside_references():
    references = {}
    path = MODELS / "shared/outside_references.npz"
    if path.is_file():
        with np.load(path, allow_pickle=False) as archive:
            if "known" in archive:
                references.update({
                    key: normalized(archive[key].astype(np.float32)) for key in ("known", "outside")
                })
                if "known_groups" in archive:
                    references["photo_support"] = PhotoSupport(
                        references["known"], archive["known_groups"], KEYS,
                    )
            if "guard_known" in archive:
                references["guard_known"] = normalized(archive["guard_known"].astype(np.float32))
                references["guard_outside"] = normalized(archive["guard_outside"].astype(np.float32))
    # Use the prompt names stored with the original text vectors, independent
    # of the ordering of prompts in a newly trained head.
    prompts = json.loads((MODELS / "shared/outside_prompts.json").read_text(encoding="utf-8"))
    with np.load(MODELS / "shared/text.npz", allow_pickle=False) as archive:
        other = archive["other"]
        if len(other) != len(prompts):
            raise RuntimeError("Число описаний не соответствует текстовым векторам.")
        references["non_bakery"] = other[[prompts.index(name) for name in (
            "a fresh apple or an orange", "a cat", "a dog", "a wild animal",
            "a car or a truck", "a computer keyboard", "a phone or electronic device",
            "a bird with feathers", "a landscape with mountains", "a person or a portrait",
        )]]
    references["lookalikes"] = np.load(MODELS / "shared/outside_lookalikes.npy", allow_pickle=False)
    return references


def refinement_flags(bank):
    return int(np.asarray(bank.get("refinement_flags", 31)).item())


def score(vector, checkpoint, bank, references=None, outside_references=None):
    flags = refinement_flags(bank)
    known = bank["labels"] @ vector
    other = float(np.max(bank["other"] @ vector))
    outside = outside_score(vector, float(known.max()), other, outside_references)
    scores = known
    if checkpoint in ("adapted", "trained"):
        centers = bank["centers"] if checkpoint == "adapted" else bank["linear_centers"]
        scores = known + 0.32 * (centers @ vector)
    logits = (
        bank["linear_w"] @ vector + bank["linear_b"]
        if checkpoint == "trained"
        else 55 * scores
    )
    if checkpoint == "trained" and references is not None and flags & 1:
        logits = refine_bread_logits(vector, logits, references)
    exp = np.exp(logits - logits.max())
    probabilities = (1 - outside) * exp / exp.sum()
    if checkpoint == "trained" and outside < OUTSIDE_THRESHOLD and references and "shape_text" in references and flags & 2:
        probabilities = refine_with_shape(vector, probabilities, KEYS, references["shape_text"])
        if "round_saika" in references:
            probabilities = refine_loaf_shape(
                vector, probabilities, KEYS, references["shape_text"], references["round_saika"],
            )
    if checkpoint == "trained" and outside < OUTSIDE_THRESHOLD and references and "targeted" in references and flags & 4:
        probabilities = refine_targeted(vector, probabilities, KEYS, references["targeted"])
    return probabilities, outside


class Classifier:
    """Активная голова и дополнительные образцы для близких классов хлеба."""

    def __init__(self):
        self.encoder = Encoder()
        self.banks = {}

        for mode, folder in {
            "text": "01_text",
            "adapted": "02_adapted",
            "trained": "03_trained"
        }.items():
            with np.load(
                MODELS / folder / "weights.npz",
                allow_pickle=False
            ) as archive:
                if list(archive["ids"]) != KEYS:
                    raise RuntimeError("Invalid class order")

                self.banks[mode] = {
                    k: archive[k]
                    for k in archive.files
                    if k != "ids"
                }

        self.bank = {
            **self.banks["adapted"],
            **self.banks["trained"]
        }

        self.references = load_bread_references()
        self.outside_references = load_outside_references()
        self.photo_support = self.outside_references.pop("photo_support", None)
        self.pair_heads = load_pair_heads(MODELS / "03_trained/bread_pairs.npz")
        self.label_reader = BreadLabelReader()

    def predict(self, image, checkpoint="trained"):
        if checkpoint not in CHECKPOINTS:
            raise ValueError("Неизвестный чекпоинт.")
        vector = self.encoder.encode(image)
        probabilities, outside = score(vector, checkpoint, self.bank if checkpoint == "trained" else self.banks[checkpoint], self.references, self.outside_references)
        if outside >= OUTSIDE_THRESHOLD:
            return {"checkpoint": checkpoint, "status": "outside", "label_text": None,
                    "similar_pair": False, "review_pair": None,
                    "outside": round(100 * outside, 2), "ranking": []}
        # Уверенность в конкретном изделии оценивается внутри каталога.
        # Проценты в ответе снова учитывают долю «Вне каталога».
        known_mass = 1 - outside
        probabilities /= known_mass
        pair_uncertain = False
        shape_confirms = False
        label_text = None
        if checkpoint == "trained":
            flags = refinement_flags(self.bank)
            if flags & 8:
                probabilities, pair_uncertain = refine_pair(vector, probabilities, KEYS, self.pair_heads)
            if flags & 16:
                probabilities, shape_confirms = refine_ring_shape(image, probabilities, KEYS)
            probabilities, label_text = refine_with_label(
                image, probabilities, KEYS, self.label_reader, pair_uncertain=pair_uncertain,
            )
        def assess(values):
            order = np.argsort(-values)
            best, second = values[order[:2]]
            first_id, second_id = (KEYS[index] for index in order[:2])
            same_rye_family = {first_id, second_id} <= {"darnitsky", "borodinsky", "toast"}
            minimum_gap = 0.20 if same_rye_family else 0.16
            close_pair = similar_classes(first_id, second_id) and best - second < minimum_gap
            label_confirms = label_text is not None and best >= 0.32 and best - second >= 0.06
            ring_disputed = (ring_uncertain(values, KEYS) and not label_confirms
                             and not (shape_confirms and first_id == "kalach"))
            ambiguous = best < 0.35 or best - second < 0.08 or close_pair
            return order, ambiguous, close_pair, label_confirms, ring_disputed

        order, ambiguous, close_pair, label_confirms, ring_disputed = assess(probabilities)
        disputed = False
        if (checkpoint == "trained" and self.photo_support is not None and outside < 0.35
                and label_text is None and not (shape_confirms or pair_uncertain or ring_disputed)):
            probabilities, disputed = self.photo_support.refine(vector, probabilities, known_mass, ambiguous)
            order, ambiguous, close_pair, label_confirms, ring_disputed = assess(probabilities)
        first_id, second_id = (KEYS[index] for index in order[:2])
        visually_uncertain = ambiguous or pair_uncertain or ring_disputed or disputed
        status = (
            "uncertain" if outside >= 0.35 or (visually_uncertain and not label_confirms)
            else "known"
        )
        review_pair = next(
            (pair for pair in self.pair_heads if set(pair) == {first_id, second_id}), None
        ) if status == "uncertain" else None
        if status == "uncertain" and {first_id, second_id} == {"kalach", "pretzel"}:
            review_pair = ("kalach", "pretzel")
        return {
            "checkpoint": checkpoint,
            "status": status,
            "label_text": label_text,
            "similar_pair": status == "uncertain" and bool(close_pair or pair_uncertain or ring_disputed),
            "review_pair": "_".join(review_pair) if review_pair else None,
            "outside": round(100 * outside, 2),
            "ranking": [
                {
                    "id": KEYS[index],
                    "name": CLASSES[index]["name"],
                    "percent": round(100 * known_mass * float(probabilities[index]), 2),
                }
                for index in order
            ],
        }
