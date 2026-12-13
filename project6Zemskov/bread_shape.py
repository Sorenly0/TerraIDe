"""Уточнение визуально близких вариантов по форме и виду начинки."""
import numpy as np

SHAPE_COMPARISONS = (
    ("pirozhok", ("saika", "vatrushka", "poppy", "brioche"), 80, 4),
    ("lavash", ("pita",), 95, 2),
)


def refine_with_shape(vector, probabilities, keys, descriptions):
    ranked = np.argsort(-probabilities)
    leader = keys[ranked[0]]
    for target, alternatives, weight, candidate_count in SHAPE_COMPARISONS:
        if leader != target and leader not in alternatives:
            continue
        candidate_ids = [keys[index] for index in ranked[:candidate_count]]
        rival = next((key for key in candidate_ids if key in alternatives), None)
        if target not in candidate_ids or rival is None:
            break

        target_similarity = float(np.max(descriptions[target] @ vector))
        rival_similarity = float(np.max(descriptions[rival] @ vector))
        gap = target_similarity - rival_similarity
        if max(target_similarity, rival_similarity) < 0.24 or abs(gap) <= 0.003:
            break

        # Перераспределяем сумму только двух правдоподобных классов.
        # Общее сходство с выпечкой и оценки других классов сохраняются.
        indices = [keys.index(target), keys.index(rival)]
        matched = probabilities[indices]
        correction = np.copysign(abs(gap) - 0.003, gap) * weight
        adjusted = matched * [np.exp(np.clip(correction, -3.2, 3.2)), 1.0]
        result = probabilities.copy()
        result[indices] = adjusted * (matched.sum() / adjusted.sum())
        return result
    return probabilities
