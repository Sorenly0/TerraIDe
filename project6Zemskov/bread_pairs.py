"""Уточнение порядка и уверенности для близких пар хлеба."""
from pathlib import Path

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
    extra = Path(path).with_name("extra_pairs.npz")
    if extra.is_file():
        with np.load(extra, allow_pickle=False) as archive:
            for name in archive.files:
                if not name.endswith("_weights"):
                    continue
                key = name.removesuffix("_weights")
                pair = tuple(key.split("_"))
                if len(pair) != 2 or pair in heads or pair[::-1] in heads:
                    raise ValueError(f"Invalid extra pair: {key}")
                heads[pair] = archive[name], float(archive[key + "_bias"])
    return heads


def refine_pair(vector, probabilities, keys, heads):
    order = np.argsort(-probabilities)
    leaders = {keys[index] for index in order[:2]}
    for pair in heads:
        if leaders != set(pair):
            continue
        first, second = (keys.index(key) for key in pair)
        base = float(np.log(probabilities[first] / probabilities[second]))
        weights, bias = heads[pair]
        evidence = float(weights @ vector + bias)
        difference = base + PAIR_CONFIG.get(pair, 0.75) * evidence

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
