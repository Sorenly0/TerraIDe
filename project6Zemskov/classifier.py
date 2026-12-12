"""Инференс MobileCLIP-S2 для классификации хлебобулочных изделий."""
from io import BytesIO
from pathlib import Path
import json
import warnings

import numpy as np
import onnxruntime as ort
from PIL import Image, ImageOps, UnidentifiedImageError

ROOT = Path(__file__).resolve().parent
MODELS = ROOT / "models"
CLASSES = json.loads((ROOT / "classes.json").read_text(encoding="utf-8"))
KEYS = [item["id"] for item in CLASSES]
CHECKPOINTS = {
    "trained": "Дообученная модель",
    "adapted": "По описаниям и фотографиям",
    "text": "По описаниям",
}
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


def score(vector, checkpoint, bank):
    known = bank["labels"] @ vector
    other = float(np.max(bank["other"] @ vector))
    scores = known.copy()
    evidence = float(np.max(known))
    if checkpoint in ("adapted", "trained"):
        centers = bank["centers"] if checkpoint == "adapted" else bank["linear_centers"]
        photo = centers @ vector
        scores += 0.32 * photo
        evidence = float(np.max(known + 0.24 * np.maximum(photo - 0.60, 0)))
    margin = min(evidence - other, evidence - 0.16)
    outside = float(1 / (1 + np.exp(np.clip(65 * margin, -50, 50))))
    logits = (
        bank["linear_w"] @ vector + bank["linear_b"]
        if checkpoint == "trained"
        else 55 * scores
    )
    exp = np.exp(logits - logits.max())
    probabilities = (1 - outside) * exp / exp.sum()
    return probabilities, outside


class Classifier:
    """Приложение всегда использует проверенную активную голову heads.npz."""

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

    def predict(self, image):
        vector = self.encoder.encode(image)
        probabilities, outside = score(vector, "trained", self.bank)
        order = np.argsort(-probabilities)
        best, second = probabilities[order[:2]]
        status = (
            "outside" if outside >= 0.5
            else "uncertain" if best < 0.35 or best - second < 0.08
            else "known"
        )
        return {
            "status": status,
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
