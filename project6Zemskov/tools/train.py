"""Build and evaluate a candidate with the original MobileCLIP-S2 training path."""
from collections import Counter
import argparse
import json
from pathlib import Path
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from bread_pairs import load_pair_heads, refine_pair
from ring_geometry import refine_ring_shape
from linear_head import train_linear
from photo_archive import check_archive
from classifier import CHECKPOINTS, OUTSIDE_THRESHOLD, Encoder, KEYS, MODELS, ROOT, darnitsky_catalog_scores, decode_image, load_bread_references, load_outside_references, normalized, score


def evaluate(rows, vectors, bank, checkpoint, split="test", references=None, pair_heads=None, outside_references=None, ring_shape=True):
    split_set = {split} if isinstance(split, str) else set(split)
    known = [row for row in rows if row["split"] in split_set]
    outside = [row for row in rows if row["split"] == "outside_test"]
    counts = Counter()
    details = {}
    predictions = []
    for row in known + outside:
        probs, unknown = score(vectors[row["id"]], checkpoint, bank, references, outside_references)
        if checkpoint == "trained" and pair_heads is not None and unknown < OUTSIDE_THRESHOLD:
            probs, _ = refine_pair(vectors[row["id"]], probs, KEYS, pair_heads)
        if ring_shape and checkpoint == "trained" and unknown < OUTSIDE_THRESHOLD and row.get("image") and {KEYS[i] for i in np.argsort(-probs)[:2]} == {"kalach", "pretzel"}:
            photo, _ = decode_image((ROOT / row["image"]).read_bytes())
            probs, _ = refine_ring_shape(photo, probs, KEYS)
        ordering = [KEYS[i] for i in np.argsort(-probs)]
        label = row["category"]
        reject = unknown >= OUTSIDE_THRESHOLD
        diagnostic = {}
        if references is not None:
            rye_support, wheat_support = darnitsky_catalog_scores(vectors[row["id"]], references)
            diagnostic = {
                "darnitsky_support": round(float(rye_support), 4),
                "wheat_support": round(float(wheat_support), 4),
            }
        predictions.append(dict(id=row["id"], target=label, first=ordering[0], top3=ordering[:3],
                                outside_score=round(float(unknown), 4), rejected=bool(reject),
                                **diagnostic))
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


def load_bank(path):
    with np.load(path, allow_pickle=False) as saved:
        if list(saved["ids"]) != KEYS:
            raise ValueError(f"Class order in {path.name} does not match classes.json")
        bank = {
            key: saved[key]
            for key in ("labels", "centers", "other", "linear_w", "linear_b", "linear_centers")
        }
        if "refinement_flags" in saved:
            bank["refinement_flags"] = saved["refinement_flags"]
        return bank


def evaluate_all(rows, vectors, bank, references, pair_heads, outside_references):
    return {
        "checkpoints": {key: evaluate(rows, vectors, bank, key, references=references, pair_heads=pair_heads, outside_references=outside_references) for key in CHECKPOINTS},
        "fresh": {key: evaluate(rows, vectors, bank, key, "new_test", references, pair_heads, outside_references) for key in CHECKPOINTS},
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--candidate",
        action="store_true",
        help="Save a separate candidate and evaluate it against the active model on the same data.",
    )
    args = parser.parse_args()

    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    check_archive(rows)
    rows = [r for r in rows if r["split"] in {"train", "train_extra", "test", "new_test", "outside_test"}
            and not r.get("audit_duplicate")]
    encoder = Encoder()
    with np.load(ROOT / "dataset/recipe_features.npz", allow_pickle=False) as entries:
        vectors = dict(zip(entries["ids"], entries["vectors"]))
    for index, row in enumerate(rows, start=1):
        if row["image"]:
            image, _ = decode_image((ROOT / row["image"]).read_bytes())
            vectors[row["id"]] = encoder.encode(image)
        if index % 50 == 0 or index == len(rows):
            print(f"Признаки: {index}/{len(rows)}")

    baseline_bank = load_bank(MODELS / "03_trained/heads.npz")
    references = load_bread_references()
    pair_heads = load_pair_heads(MODELS / "03_trained/bread_pairs.npz")
    outside_references = load_outside_references()
    baseline = evaluate_all(rows, vectors, baseline_bank, references, pair_heads, outside_references)

    centers = []
    for key in KEYS:
        examples = [
            vectors[row["id"]]
            for row in rows
            if row["category"] == key and row["split"] == "train"
        ]
        if not examples:
            raise ValueError(f"В train нет класса {key}")
        centers.append(normalized(np.mean(examples, axis=0)))

    with np.load(MODELS / "shared/text.npz", allow_pickle=False) as saved:
        if list(saved["ids"]) != KEYS:
            raise ValueError("Классы текстового чекпоинта изменились.")
        bank = dict(labels=saved["labels"], centers=np.asarray(centers), other=saved["other"])

    linear, fit_info = train_linear(rows, vectors, KEYS, bank["labels"])
    bank.update(linear)
    candidate = evaluate_all(rows, vectors, bank, references, pair_heads, outside_references)

    info = {
        "encoder": "MobileCLIP-S2",
        "method": "Original frozen encoder + original linear-head training; no architecture change",
        "image_size": 256,
        "features": 512,
        "total_rows": len(rows),
        "training_rows": sum(row["split"] in ("train", "train_extra") for row in rows),
        "image_rows": sum(bool(row["image"]) for row in rows),
        "recipe_features": sum(not row["image"] for row in rows),
        "groups": {
            key: dict(Counter(row["split"] for row in rows if row["category"] == key))
            for key in KEYS
        },
        "baseline": baseline,
        "candidate": candidate,
        "fit": fit_info,
    }

    if args.candidate:
        output_model = MODELS / "03_trained/heads_candidate.npz"
        output_report = MODELS / "reports/evaluation_candidate.json"
    else:
        output_model = MODELS / "03_trained/heads.npz"
        output_report = MODELS / "reports/evaluation.json"

    temp_model = output_model.parent / (output_model.stem + ".tmp.npz")
    np.savez_compressed(temp_model, ids=np.array(KEYS), **bank)
    temp_model.replace(output_model)
    if output_model.name == "heads.npz":
        from sync_weights import sync_weights
        sync_weights()
    temp_report = output_report.parent / (output_report.stem + ".tmp.json")
    temp_report.write_text(json.dumps(info, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temp_report.replace(output_report)

    for label, result in (("baseline", baseline), ("candidate", candidate)):
        trained = result["checkpoints"]["trained"]
        fresh = result["fresh"]["trained"]
        print(
            f"{label}: test top-1 {trained['top1']}/{trained['test']}, "
            f"top-3 {trained['top3']}/{trained['test']}, "
            f"accepted-correct {trained['accepted_correct']}/{trained['test']}; "
            f"new-test top-1 {fresh['top1']}/{fresh['test']}"
        )


if __name__ == "__main__":
    main()
