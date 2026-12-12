"""Построить прототипы на train и оценить два чекпоинта на фиксированном test."""
from collections import Counter
import json
from pathlib import Path
import sys
from linear_head import train_linear

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import CHECKPOINTS, Encoder, KEYS, MODELS, ROOT, decode_image, normalized, score


def evaluate(rows, vectors, bank, checkpoint, split="test"):
    split_set = {split} if isinstance(split, str) else set(split)
    known = [row for row in rows if row["split"] in split_set]
    outside = [row for row in rows if row["split"] == "outside_test"]
    counts = Counter()
    details = {}
    predictions = []
    for row in known + outside:
        probs, unknown = score(vectors[row["id"]], checkpoint, bank)
        ordering = [KEYS[i] for i in np.argsort(-probs)]
        label = row["category"]
        reject = unknown >= 0.5
        predictions.append(dict(id=row["id"], target=label, first=ordering[0],
                                outside_score=round(float(unknown), 4), rejected=bool(reject)))
        if label == "outside":
            counts["outside_rejected"] += int(reject)
            continue
        top1 = ordering[0] == label
        counts["top1"] += int(top1)
        counts["top3"] += int(label in ordering[:3])
        counts["accepted_correct"] += int(top1 and not reject)
        counts["known_rejected"] += int(reject)
        result = details.setdefault(label, dict(total=0, correct=0))
        result["total"] += 1
        result["correct"] += int(top1)
    return dict(test=len(known), outside_test=len(outside), top1=counts["top1"], top3=counts["top3"],
                accepted_correct=counts["accepted_correct"], known_rejected=counts["known_rejected"],
                outside_rejected=counts["outside_rejected"], by_class=details, predictions=predictions)


def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    encoder = Encoder()
    with np.load(ROOT / "dataset/recipe_features.npz", allow_pickle=False) as entries:
        vectors = dict(zip(entries["ids"], entries["vectors"]))
    for row in rows:
        if row["image"]:
            image, _ = decode_image((ROOT / row["image"]).read_bytes())
            vectors[row["id"]] = encoder.encode(image)
    centers = []
    for key in KEYS:
        examples = [vectors[r["id"]] for r in rows if r["category"] == key and r["split"] == "train"]
        if not examples:
            raise ValueError(f"В train нет класса {key}")
        centers.append(normalized(np.mean(examples, axis=0)))
    with np.load(MODELS / "text.npz", allow_pickle=False) as saved:
        if list(saved["ids"]) != KEYS:
            raise ValueError("Классы текстового чекпоинта изменились.")
        bank = dict(labels=saved["labels"], centers=np.asarray(centers), other=saved["other"])
    linear, fit_info = train_linear(rows, vectors, KEYS, bank["labels"])
    bank.update(linear)
    results = {key: evaluate(rows, vectors, bank, key) for key in CHECKPOINTS}
    fresh = {key: evaluate(rows, vectors, bank, key, "new_test") for key in CHECKPOINTS}
    info = dict(encoder="MobileCLIP-S2", image_size=256, features=512, train=sum(r["split"] == "train" for r in rows),
                total=len(rows), recipe_features=sum(not r["image"] for r in rows),
                groups={k:dict(Counter(r["split"] for r in rows if r["category"] == k)) for k in KEYS},
                checkpoints=results, fresh=fresh, fit=fit_info)
    # Запись во временный файл препятствует чтению незавершённого архива.
    temp = MODELS / "heads.tmp.npz"
    np.savez_compressed(temp, ids=np.array(KEYS), **bank)
    temp.replace(MODELS / "heads.npz")
    temp = MODELS / "evaluation.tmp.json"
    temp.write_text(json.dumps(info, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temp.replace(MODELS / "evaluation.json")
    for key, r in results.items():
        print(f"{key}: top-1 {r['top1']}/{r['test']}, top-3 {r['top3']}/{r['test']}, "
              f"верно с учётом отказа {r['accepted_correct']}/{r['test']}, "
              f"отказ для посторонних {r['outside_rejected']}/{r['outside_test']}")


if __name__ == "__main__":
    main()
