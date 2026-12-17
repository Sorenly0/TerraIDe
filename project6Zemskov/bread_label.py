"""Читаемая маркировка уточняет близкие визуальные варианты."""
import re
from pathlib import Path
from threading import Lock
import unicodedata

import numpy as np
from PIL import Image

OCR_MODELS = Path(__file__).resolve().parent / "models" / "shared" / "ocr"

# Слова вроде «хлеб», «булочка» и «ржаной» характеризуют сразу несколько классов.
LABEL_NAMES = {
    "baton": ("батон", "baton"),
    "baguette": ("багет", "baguette", "baguettes"),
    "ciabatta": ("чиабатта", "чиабатты", "ciabatta", "ciabattas"),
    "saika": ("сайка", "сайки", "saika", "saiki", "sayka"),
    "brioche": ("бриошь", "brioche", "brioches"),
    "kalach": ("калач", "kalach"),
    "borodinsky": ("бородинский", "borodinsky", "borodinskiy", "borodinski"),
    "darnitsky": ("дарницкий", "darnitsky", "darnitskiy", "darnitskii"),
    "toast": ("хлеб тостовый", "тостовый хлеб", "тостовый", "toast bread", "sandwich bread", "pain de mie"),
    "karavay": ("каравай", "karavay", "korovai"),
    "croissant": ("круассан", "круассаны", "croissant", "croissants"),
    "plushka": ("плюшка", "плюшки", "plushka", "plyushka"),
    "vatrushka": ("ватрушка", "ватрушки", "vatrushka", "vatrushki"),
    "pirozhok": ("пирожок", "пирожки", "pirozhok", "pirozhki"),
    "poppy": ("булочка с маком", "poppy seed bun", "poppy seed buns", "poppyseed roll"),
    "cinnamon": ("булочка с корицей", "cinnamon roll", "cinnamon rolls", "cinnamon bun"),
    "bublik": ("бублик", "бублики", "bublik", "bagel", "bagels"),
    "sushka": ("сушка", "сушки", "sushka", "sushki"),
    "pretzel": ("брецель", "brezel", "brezeln", "pretzel", "pretzels"),
    "donut": ("пончик", "пончики", "donut", "donuts", "doughnut", "doughnuts"),
    "lavash": ("лаваш", "lavash"),
    "pita": ("пита", "pita bread", "pita breads", "pita"),
    "focaccia": ("фокачча", "focaccia"),
    "kulich": ("кулич", "куличи", "kulich"),
}
LABEL_PATTERNS = {
    key: re.compile(r"(?<!\w)(?:" + "|".join(map(re.escape, names)) + r")(?!\w)")
    for key, names in LABEL_NAMES.items()
}


class BreadLabelReader:
    def __init__(self):
        self.engine = None
        self.available = True
        self.lock = Lock()

    def read(self, image):
        with self.lock:
            if not self.available:
                return []
            if self.engine is None:
                try:
                    from rapidocr_onnxruntime import RapidOCR
                except ImportError:
                    self.available = False
                    return []
                self.engine = RapidOCR(
                    rec_model_path=str(OCR_MODELS / "cyrillic.onnx"),
                    rec_keys_path=str(OCR_MODELS / "cyrillic.txt"),
                    intra_op_num_threads=2,
                    inter_op_num_threads=1,
                )
            reduced = image.copy()
            reduced.thumbnail((1200, 1200))
            result, _ = self.engine(np.asarray(reduced)[:, :, ::-1].copy())
            if min(reduced.size) < 240 and max(reduced.size) <= 480:
                scale = min(3, 1200 / max(reduced.size))
                enlarged = reduced.resize(tuple(round(size * scale) for size in reduced.size), Image.Resampling.BICUBIC)
                larger_result, _ = self.engine(np.asarray(enlarged)[:, :, ::-1].copy())
                result = (result or []) + (larger_result or [])
        return [(text, confidence) for _, text, confidence in result or []]


def supported_label(lines, supported):
    matches = {}
    for text, confidence in lines:
        clean = re.sub(r"[^\w]+", " ", unicodedata.normalize("NFKC", text).casefold())
        minimum_confidence = 0.82 if re.search("[а-яё]", clean) else 0.88
        if confidence < minimum_confidence:
            continue
        for key, pattern in LABEL_PATTERNS.items():
            if pattern.search(clean) and key not in matches:
                matches[key] = text.strip()
    if len(matches) == 1:
        key, text = next(iter(matches.items()))
        if key in supported:
            return key, text
    return None, None


def refine_with_label(image, probabilities, keys, reader, *, pair_uncertain=False):
    if min(image.size) < 32:
        return probabilities, None
    ranked = np.argsort(-probabilities)
    first, second = ranked[:2]
    if probabilities[first] > 0.60:
        return probabilities, None
    if probabilities[first] - probabilities[second] > 0.22 and not pair_uncertain:
        return probabilities, None
    candidates = {
        keys[index] for index in ranked[:3]
        if probabilities[index] >= max(0.10, 0.45 * probabilities[first])
    }
    if len(candidates) < 2:
        return probabilities, None
    key, text = supported_label(reader.read(image), candidates)
    if key is None:
        return probabilities, None
    if key == keys[first]:
        return probabilities, text

    updated = probabilities.copy()
    updated[keys.index(key)] *= 2.5
    return updated * (probabilities.sum() / updated.sum()), text
