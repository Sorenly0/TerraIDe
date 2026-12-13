import numpy as np

FAMILIES = (
    ("vatrushka", ("pirozhok", "poppy", "brioche", "saika", "plushka", "sushka")),
    ("kalach", ("pretzel", "bublik", "sushka", "karavay")),
)

def evidence(vector, bank, key):
    similarities = bank["visual_" + key] @ vector
    return float(np.sort(similarities)[-min(3, len(similarities)):].mean())

def refine_targeted(vector, probabilities, keys, bank):
    ranking = np.argsort(-probabilities)
    leader = keys[ranking[0]]
    for target, rivals in FAMILIES:
        if leader not in (target, *rivals):
            continue
        rival = next((keys[i] for i in ranking if keys[i] in rivals), None)
        if rival is None or any("visual_" + k not in bank for k in (target, rival)):
            continue
        a, b = keys.index(target), keys.index(rival)
        av, bv = evidence(vector, bank, target), evidence(vector, bank, rival)
        gap = av - bv
        if max(av, bv) < 0.74 or abs(gap) < 0.035:
            continue
        if min(probabilities[a], probabilities[b]) < 0.025 * probabilities.sum():
            continue
        correction = float(np.clip(65 * np.sign(gap) * (abs(gap) - 0.02), -2.6, 2.6))
        result = probabilities.copy()
        mass = result[a] + result[b]
        odds = np.log(max(float(result[a]), 1e-12) / max(float(result[b]), 1e-12)) + correction
        result[a] = mass / (1 + np.exp(-np.clip(odds, -50, 50)))
        result[b] = mass - result[a]
        return result
    return probabilities

def ring_uncertain(probabilities, keys):
    ranking = np.argsort(-probabilities)
    if {keys[i] for i in ranking[:2]} != {"kalach", "pretzel"}:
        return False
    best, second = probabilities[ranking[:2]]
    return bool(best < 0.65 and second >= 0.10 and best < 4 * second)
