import json
import sys
import hashlib
from collections import defaultdict
from pathlib import Path
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import ROOT, MODELS, Encoder, decode_image, normalized, load_bread_references, load_outside_references
from bread_pairs import load_pair_heads
from train import evaluate, load_bank
from targeted_bread import FAMILIES

def group_key(row):
    return str(row.get("group") or row.get("author") or row["id"]).strip().casefold()

def main():
    active = MODELS / "03_trained/heads.npz"
    digest = hashlib.sha256(active.read_bytes()).hexdigest()
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    rows = [r for r in rows if r.get("image") and r["split"] in ("train", "train_extra", "test", "new_test", "outside_test")
            and "visual review still required" not in str(r.get("source_note", "")).lower()]
    keys = {k for target, rivals in FAMILIES for k in (target, *rivals)}
    encoder = Encoder()
    vectors, groups = {}, defaultdict(list)
    holdout_groups = {(r["category"], group_key(r)) for r in rows if r["split"] in ("test", "new_test")}
    for row in rows:
        key = row["category"]
        training = row["split"] in ("train", "train_extra")
        if training and key not in keys:
            continue
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        vec = encoder.encode(image)
        vectors[row["id"]] = vec
        group = (key, group_key(row))
        if training and group not in holdout_groups:
            groups[group].append(vec)
    candidate = {}
    for key in sorted(keys):
        values = [normalized(np.mean(v, axis=0)) for (category, _), v in groups.items() if category == key]
        if len(values) >= 3:
            candidate["visual_" + key] = np.asarray(values, dtype=np.float32)
    references = load_bread_references()
    baseline_bank = load_bank(active)
    pairs = load_pair_heads(MODELS / "03_trained/bread_pairs.npz")
    outside = load_outside_references()
    report, approved = {}, {}
    for target, rivals in FAMILIES:
        family = {k:v for k,v in candidate.items() if k.removeprefix("visual_") in (target, *rivals)}
        comparison = {}
        safe, improved = True, False
        counts = defaultdict(int)
        for split in ("test", "new_test"):
            old = evaluate(rows, vectors, baseline_bank, "trained", split, references, pairs, outside)
            new = evaluate(rows, vectors, baseline_bank, "trained", split, dict(references, targeted={**references.get("targeted", {}), **approved, **family}), pairs, outside)
            for metric in ("top1", "top3", "accepted_correct", "outside_rejected"):
                safe &= new[metric] >= old[metric]
            safe &= new["known_rejected"] <= old["known_rejected"]
            for key, value in old["by_class"].items():
                counts[key] += value["total"]
                safe &= new["by_class"][key]["correct"] >= value["correct"]
                if key == target:
                    improved |= new["by_class"][key]["correct"] > value["correct"]
            comparison[split] = {"baseline": old, "refined": new}
        required = "pretzel" if target == "kalach" else "pirozhok"
        accepted = bool(safe and improved and counts[target] >= 1 and counts[required] >= 1)
        if accepted:
            approved.update(family)
            references["targeted"] = {**references.get("targeted", {}), **family}
        report[target] = {"accepted": accepted, "no_regression": bool(safe), "improved": bool(improved), "holdout_counts": dict(counts), "results": comparison}
    if approved:
        np.savez_compressed(MODELS / "03_trained/targeted_bread.npz", **references["targeted"])
    assert hashlib.sha256(active.read_bytes()).hexdigest() == digest
    report["active_head_sha256"] = digest
    report["reference_groups"] = {k: len(v) for k,v in candidate.items()}
    report["weights_changed"] = False
    (MODELS / "reports/targeted_bread_evaluation.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Approved reference families:", [k for k in ("vatrushka","kalach") if report[k]["accepted"]])

if __name__ == "__main__":
    main()
