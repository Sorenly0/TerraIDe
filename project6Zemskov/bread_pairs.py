"""Уточнение порядка и уверенности для двух близких пар хлеба."""
import numpy as np

PAIR_CONFIG = {
    ("saika", "baton"): 0.75,
    ("darnitsky", "borodinsky"): 3.0,
}


def load_pair_heads(path):
    with np.load(path, allow_pickle=False) as archive:
        heads = {}
        for pair in PAIR_CONFIG:
            key = "_".join(pair)
            heads[pair] = archive[key + "_weights"], float(archive[key + "_bias"])
        return heads


def refine_pair(vector, probabilities, keys, heads):
    order = np.argsort(-probabilities)
    leaders = {keys[index] for index in order[:2]}
    for pair, strength in PAIR_CONFIG.items():
        if leaders != set(pair):
            continue
        first, second = (keys.index(key) for key in pair)
        base = float(np.log(probabilities[first] / probabilities[second]))
        weights, bias = heads[pair]
        evidence = float(weights @ vector + bias)
        difference = base + strength * evidence

        # Оставляем массу двух вариантов внутри пары и сохраняем порядок
        # остальных классов. Оценка «Вне каталога» рассчитана отдельно.
        mass = probabilities[first] + probabilities[second]
        floor = float(probabilities[order[2]])
        first_score = mass / (1 + np.exp(-np.clip(difference, -50, 50)))
        first_score = np.clip(first_score, floor, mass - floor)
        adjusted = probabilities.copy()
        adjusted[first] = first_score
        adjusted[second] = mass - first_score
        disputed = base * evidence < 0 and abs(evidence) >= 0.20 and abs(difference) < 1.5
        return adjusted, bool(abs(difference) < 0.90 or disputed)
    return probabilities, False
