"""Уточнение визуально близких вариантов по форме и виду начинки."""
import numpy as np

SHAPE_COMPARISONS = (
    ("pirozhok", ("saika", "vatrushka", "poppy", "brioche"), 80, 4),
    ("lavash", ("pita",), 95, 2),
)

LOAF_COMPARISONS = (
    ("baguette", ("baton", "focaccia"), "loaf", 0.08),
    ("saika", ("brioche", "vatrushka"), "round", 0.075),
)


def reweight_pair(probabilities, indices, correction):
    matched = probabilities[indices]
    adjusted = matched * [np.exp(correction), 1.0]
    result = probabilities.copy()
    result[indices] = adjusted * (matched.sum() / adjusted.sum())
    return result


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
        correction = np.copysign(abs(gap) - 0.003, gap) * weight
        return reweight_pair(probabilities, indices, np.clip(correction, -3.2, 3.2))
    return probabilities


def refine_loaf_shape(vector, probabilities, keys, descriptions, round_saika):
    leaders = [keys[index] for index in np.argsort(-probabilities)[:4]]
    for target, alternatives, prefix, minimum_share in LOAF_COMPARISONS:
        if leaders[0] not in (target, *alternatives) or target not in leaders:
            continue
        rival = next((key for key in leaders if key in alternatives), None)
        if rival is None:
            break
        indices = [keys.index(target), keys.index(rival)]
        if probabilities[indices].min() < minimum_share * probabilities.sum():
            break
        first, second = (
            float(np.max(descriptions[f"{prefix}_{key}"] @ vector)) for key in (target, rival)
        )
        if max(first, second) < 0.24:
            break
        gap = first - second
        if target == "baguette":
            # У багета и батона общие признаки корки и надрезов.
            minimum_gap = 0.04 if rival == "baton" else 0.012
            correction = 74 * np.copysign(max(0.0, abs(gap) - minimum_gap), gap)
        else:
            # По одной блестящей корке форму сайки легко спутать с бриошью.
            similarity = float(np.max(round_saika @ vector))
            if gap >= 0.003 and similarity >= 0.83:
                correction = 0.8 + 45 * (similarity - 0.83)
            else:
                correction = 62 * min(0.0, gap + 0.012)
        if abs(correction) > 0:
            return reweight_pair(probabilities, indices, np.clip(correction, -2.6, 2.6))
    return probabilities
