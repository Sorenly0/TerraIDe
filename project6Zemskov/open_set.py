"""Оценка принадлежности каталогу независимо от ранжирования изделий."""
import numpy as np

OUTSIDE_THRESHOLD = 0.5


def image_support(vector, references):
    scores = references @ vector
    return float(np.sort(scores)[-2:].mean())


def outside_score(vector, known_text, other_text, references):
    # Расширение каталога может дать ложное сходство с новой фотографией.
    # Сохраняем отказ исходного проверенного банка при обновлении образцов.
    if references and "guard_known" in references:
        previous = dict(references)
        previous["known"] = previous.pop("guard_known")
        previous["outside"] = previous.pop("guard_outside")
        score = outside_score(vector, known_text, other_text, previous)
        if score >= OUTSIDE_THRESHOLD:
            return score
    # Сравниваем фото с фото, а тексты с текстами. Сильное совпадение
    # с несколькими фото выпечки ослабляет отрицательную текстовую оценку.
    semantic_margin = known_text - other_text
    margin = semantic_margin + 0.04
    if references and "known" in references:
        known = image_support(vector, references["known"])
        outside = image_support(vector, references["outside"])
        margin += 0.30 * max(0.0, known - 0.72)
        if outside >= 0.50:
            photo_margin = known - outside + 0.045 + 2 * min(semantic_margin, 0.0)
            margin = min(margin, photo_margin)
        # Сходства с посторонним описанием недостаточно для выбора изделия.
        # Если нет поддержки двух фото, требуем явного перевеса описания выпечки.
        margin = min(margin, max(known - 0.50, semantic_margin - 0.025))
        if known < 0.60:
            margin = min(margin, semantic_margin)
    else:
        margin = min(margin, semantic_margin - 0.025)

    # Фрукты и другие бытовые объекты не входят в каталог даже при близкой форме.
    if references and "non_bakery" in references:
        unrelated = float(np.max(references["non_bakery"] @ vector))
        margin = min(margin, known_text - unrelated - 0.005)

    if references and "lookalikes" in references:
        # На похожую форму могут реагировать и признаки выпечки, и фотобанк.
        # Учитываем текстовые признаки муляжа, если сходство само по себе высокое.
        lookalike = float(np.max(references["lookalikes"] @ vector))
        if lookalike >= 0.25:
            margin = min(margin, known_text - lookalike - 0.02)

    return float(1 / (1 + np.exp(np.clip(24 * margin, -16, 16))))
