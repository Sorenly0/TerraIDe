import numpy as np

FAMILIES = (
    ("vatrushka", ("pirozhok", "poppy", "brioche", "saika", "plushka", "sushka")),
    ("kalach", ("pretzel", "bublik", "sushka", "karavay")),
)

def evidence(vector, bank, key):
    visual = bank["visual_" + key] @ vector
    text = bank["text_" + key] @ vector
    return float(np.sort(visual)[-min(3, len(visual)):].mean()), float(np.max(text))

def refine_targeted(vector, probabilities, keys, bank):
    ranking = np.argsort(-probabilities)
    leader = keys[ranking[0]]
    for target, rivals in FAMILIES:
        if leader not in (target, *rivals):
            continue
        rival = next((keys[i] for i in ranking if keys[i] in rivals), None)
        if rival is None:
            continue
        if any(prefix + key not in bank for key in (target, rival) for prefix in ("visual_", "text_")):
            continue
        a, b = keys.index(target), keys.index(rival)
        av, at = evidence(vector, bank, target)
        bv, bt = evidence(vector, bank, rival)
        visual_gap, text_gap = av - bv, at - bt
        if max(av, bv) < 0.72 or max(at, bt) < 0.22:
            continue
        if visual_gap * text_gap <= 0 or abs(visual_gap) < 0.018 or abs(text_gap) < 0.008:
            continue
        correction = float(np.clip(55 * visual_gap + 50 * text_gap, -3.2, 3.2))
        if leader != target and leader != rival:
            continue
        result = probabilities.copy()
        mass = result[a] + result[b]
        if mass <= 0:
            continue
        odds = np.log(max(float(result[a]), 1e-12) / max(float(result[b]), 1e-12)) + correction
        result[a] = mass / (1 + np.exp(-np.clip(odds, -50, 50)))
        result[b] = mass - result[a]
        return result
    return probabilities
