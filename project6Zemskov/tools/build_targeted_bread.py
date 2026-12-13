import json
import sys
from collections import defaultdict
from pathlib import Path
import numpy as np
import onnxruntime as ort
from tokenizers import Tokenizer

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import ROOT, MODELS, KEYS, Encoder, decode_image, normalized, load_bread_references, load_outside_references
from bread_pairs import load_pair_heads
from train import evaluate, load_bank
from targeted_bread import FAMILIES

def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    rows = [r for r in rows if r.get("image") and r["split"] in ("train", "train_extra", "test", "new_test", "outside_test")]
    keys = {k for target, rivals in FAMILIES for k in (target, *rivals)}
    prompts = json.loads((MODELS / "bread_shape_prompts.json").read_text(encoding="utf-8"))
    classes = {r["id"]: r["prompts"] for r in json.loads((ROOT / "classes.json").read_text(encoding="utf-8"))}
    encoder = Encoder()
    vectors = {}
    groups = defaultdict(list)
    for row in rows:
        key = row["category"]
        training = row["split"] in ("train", "train_extra")
        if training and key not in keys:
            continue
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        vec = encoder.encode(image)
        vectors[row["id"]] = vec
        if training:
            group = str(row.get("group") or row.get("author") or row["id"]).strip().casefold()
            groups[(key, group)].append(vec)
    tokenizer = Tokenizer.from_file(sys.argv[2])
    tokenizer.enable_truncation(max_length=77)
    tokenizer.enable_padding(length=77, pad_id=0)
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    session = ort.InferenceSession(sys.argv[1], options, providers=["CPUExecutionProvider"])
    candidate = {}
    for key in sorted(keys):
        values = [normalized(np.mean(v, axis=0)) for (category, _), v in groups.items() if category == key]
        if len(values) < 3:
            continue
        candidate["visual_" + key] = np.asarray(values, dtype=np.float32)
        descriptions = prompts.get(key, classes[key])
        ids = np.asarray([x.ids for x in tokenizer.encode_batch(descriptions)], dtype=np.int64)
        candidate["text_" + key] = normalized(session.run(["text_embeds"], {"input_ids": ids})[0])
    references = load_bread_references()
    baseline_bank = load_bank(MODELS / "heads.npz")
    pairs = load_pair_heads(MODELS / "bread_pairs.npz")
    outside = load_outside_references()
    report = {}
    safe, improved = True, False
    tested = set()
    for split in ("test", "new_test"):
        old = evaluate(rows, vectors, baseline_bank, "trained", split, references, pairs, outside)
        new = evaluate(rows, vectors, baseline_bank, "trained", split, dict(references, targeted=candidate), pairs, outside)
        tested.update(key for key, value in new["by_class"].items() if value["total"])
        for metric in ("top1", "top3", "accepted_correct", "outside_rejected"):
            safe &= new[metric] >= old[metric]
        safe &= new["known_rejected"] <= old["known_rejected"]
        for key, value in old["by_class"].items():
            safe &= new["by_class"][key]["correct"] >= value["correct"]
            if key in ("vatrushka", "kalach"):
                improved |= new["by_class"][key]["correct"] > value["correct"]
        report[split] = {"baseline": old, "candidate": new}
    promoted = bool(safe and improved and {"vatrushka", "kalach", "pretzel", "pirozhok"} <= tested)
    np.savez_compressed(MODELS / "targeted_bread_candidate.npz", **candidate)
    if promoted:
        np.savez_compressed(MODELS / "targeted_bread.npz", **candidate)
    report.update(promoted=promoted, no_regression=bool(safe), target_improvement=bool(improved), tested_classes=sorted(tested))
    (MODELS / "targeted_bread_evaluation.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Targeted refinement promoted:", promoted)

if __name__ == "__main__":
    main()
