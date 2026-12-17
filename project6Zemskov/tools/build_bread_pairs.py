"""Обучить две линейные модели с группировкой фотографий одной съёмки."""
from collections import Counter
import json
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from bread_pairs import PAIR_CONFIG
from classifier import Encoder, MODELS, ROOT, decode_image

# Упаковка, сдоба с кремом, неподтверждённый сорт и фотоагрегатор.
# Серию Saboteur исключаем целиком из обучения: один снимок серии в test.
EXCLUDED = {
    "off2000000132958", "commons_d67550611e235f33", "recipe87009",
    "commons_c766ac762cfdf8a6", "web_saika_100foto",
    "commons_227588a0d35c73fa", "commons_e5036a8ea85b5a63", "commons_a6a06427d40ccbc9",
}


def source_group(row):
    return (row.get("group") or row.get("author") or row["id"]).strip().casefold()


def fit_head(rows, vectors, positive):
    features = np.stack([vectors[row["id"]] for row in rows]).astype(np.float64)
    groups = [(row["category"], source_group(row)) for row in rows]
    members = Counter(groups)
    by_category = Counter(category for category, _ in members)
    weights = np.array([0.5 / (members[g] * by_category[g[0]]) for g in groups])
    center = weights @ features
    scale = np.sqrt(weights)
    x = (features - center) * scale[:, None]
    target = np.array([1 if row["category"] == positive else -1 for row in rows])
    # Двойственная форма L2-регрессии, размер системы равен числу снимков.
    coefficients = x.T @ np.linalg.solve(
        x @ x.T + 0.04 * np.eye(len(x)), scale * target
    )
    return coefficients, float(-center @ coefficients)


def main():
    manifest = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    category_ids = {key for pair in PAIR_CONFIG for key in pair}
    examples = [
        row for row in manifest
        if row["category"] in category_ids and row["split"] in ("train", "train_extra")
        and row["id"] not in EXCLUDED
    ]
    with np.load(ROOT / "dataset/recipe_features.npz", allow_pickle=False) as archive:
        recipes = dict(zip(archive["ids"], archive["vectors"]))
    encoder = Encoder()
    vectors = {}
    for row in examples:
        if row.get("image"):
            image, _ = decode_image((ROOT / row["image"]).read_bytes())
            vectors[row["id"]] = encoder.encode(image)
        else:
            vectors[row["id"]] = recipes[row["id"]]

    output = {}
    for pair in PAIR_CONFIG:
        subset = [row for row in examples if row["category"] in pair]
        groups = sorted({source_group(row) for row in subset})
        correct = 0
        for held_group in groups:
            fit = [row for row in subset if source_group(row) != held_group]
            val = [row for row in subset if source_group(row) == held_group]
            w, b = fit_head(fit, vectors, pair[0])
            correct += sum((vectors[row["id"]] @ w + b > 0) == (row["category"] == pair[0])
                           for row in val)
        w, b = fit_head(subset, vectors, pair[0])
        key = "_".join(pair)
        output[key + "_weights"] = w.astype(np.float32)
        output[key + "_bias"] = np.float32(b)
        print(f"{key}: {correct}/{len(subset)} при проверке по группам ({len(groups)} групп)")
    tmp = MODELS / "03_trained/bread_pairs.tmp.npz"
    np.savez_compressed(tmp, **output)
    tmp.replace(MODELS / "03_trained/bread_pairs.npz")


if __name__ == "__main__":
    main()
