"""Fit additional heads using only verified training source means."""

import json
from pathlib import Path
import sys
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import ROOT, MODELS, Encoder, decode_image, normalized
from collections import defaultdict
from photo_archive import check_archive
from audit_all_photos import group
from build_bread_pairs import fit_head

PAIRS = [
    ("brioche", "saika"),
    ("brioche", "vatrushka"),
    ("brioche", "baton"),
    ("ciabatta", "toast"),
    ("ciabatta", "baguette"),
    ("kalach", "poppy"),
    ("baton", "croissant"),
    ("focaccia", "ciabatta"),
]


def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    check_archive(rows)
    controls = {
        group(r)
        for r in rows
        if r.get("image")
        and r["split"] in ("test", "new_test", "independent_review", "outside_test")
    }
    categories = {k for pair in PAIRS for k in pair}
    groups = defaultdict(list)
    encoder = Encoder()
    for r in rows:
        k = r["category"]
        if (
            not r.get("image")
            or k not in categories
            or r["split"] not in ("train", "train_extra")
            or r.get("audit_duplicate")
            or group(r) in controls
        ):
            continue
        photo, _ = decode_image((ROOT / r["image"]).read_bytes())
        groups[(k, group(r))].append(encoder.encode(photo))
    vectors = {key: normalized(np.mean(views, axis=0)) for key, views in groups.items()}
    report = {}
    data = [dict(category=k, group=g, id=(k, g)) for k, g in vectors]
    out = {}
    for pair in PAIRS:
        subset = [r for r in data if r["category"] in pair]
        hits = {k: [] for k in pair}
        if min(sum(r["category"] == k for r in subset) for k in pair) < 15:
            raise ValueError(f"Too few sources for {pair}")
        for g in sorted({r["group"] for r in subset}):
            w, b = fit_head([r for r in subset if r["group"] != g], vectors, pair[0])
            for r in subset:
                if r["group"] == g:
                    hits[r["category"]].append(
                        (w @ vectors[r["id"]] + b > 0) == (r["category"] == pair[0])
                    )
        scores = [float(np.mean(hits[k])) for k in pair]
        ok = (
            min(map(len, hits.values())) >= 15
            and min(scores) >= 0.75
            and np.mean(scores) >= 0.85
        )
        report["_".join(pair)] = dict(
            sources=[len(hits[k]) for k in pair], recall=scores, accepted=bool(ok)
        )
        print(pair, [len(hits[k]) for k in pair], scores, ok)
        if ok:
            w, b = fit_head(subset, vectors, pair[0])
            key = "_".join(pair)
            out[key + "_weights"] = w.astype(np.float32)
            out[key + "_bias"] = np.float32(b)
    dst = MODELS / "03_trained/extra_pairs.npz"
    tmp = dst.with_suffix(".tmp.npz")
    np.savez_compressed(tmp, **out)
    tmp.replace(dst)
    (MODELS / "reports/extra_pairs.json").write_text(
        json.dumps(report, indent=2) + "\n", encoding="utf-8", encoding="utf-8"
    )


if __name__ == "__main__":
    main()
