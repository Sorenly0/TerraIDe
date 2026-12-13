"""Оценка принадлежности каталогу независимо от ранжирования изделий."""
import numpy as np

OUTSIDE_THRESHOLD = 0.5


def image_support(vector, references):
    scores = references @ vector
    return float(np.partition(scores, len(scores) - 2)[-2:].mean())


def outside_score(vector, semantic_margin, references):
    # Сравниваем фото с фото, а тексты с текстами. Сильное совпадение
    # с несколькими фото выпечки ослабляет отрицательную текстовую оценку.
    margin = semantic_margin + 0.04
    if references is not None:
        known = image_support(vector, references["known"])
        outside = image_support(vector, references["outside"])
        margin += 0.30 * max(0.0, known - 0.72)
        if outside >= 0.50:
            photo_margin = known - outside + 0.045 + 2 * min(semantic_margin, 0.0)
            margin = min(margin, photo_margin)
        if known < 0.38:
            # Ни похожего фото, ни выраженного текстового признака выпечки.
            margin = min(margin, max(known - 0.38, semantic_margin - 0.055))

    return float(1 / (1 + np.exp(np.clip(24 * margin, -16, 16))))
