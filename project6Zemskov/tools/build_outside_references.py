"""Сохранить визуальные образцы для проверки принадлежности каталогу."""
from collections import defaultdict
from pathlib import Path
import json
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from audit_all_photos import group as source_group
from linked_photos import linked_rows
from classifier import Encoder, KEYS, MODELS, ROOT, decode_image, normalized


def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    rows.extend(linked_rows(rows))
    known, outside = defaultdict(list), defaultdict(list)
    encoder = Encoder()
    cached = {}
    if "--use-training-cache" in sys.argv:
        temporary = MODELS / "shared/training_vectors.tmp.npz"
        with np.load(temporary, allow_pickle=False) as data:
            cached = dict(zip(data["ids"], data["vectors"]))
        temporary.unlink()
    for row in rows:
        if not row.get("image") or row.get("audit_duplicate"):
            continue
        if row["split"] in ("train", "train_extra") and row["category"] in KEYS:
            bank = known
        elif row["split"] == "outside_train" and row["category"] == "outside":
            bank = outside
        else:
            continue
        source = source_group(row)
        group = row["category"], source.strip().casefold()
        vector = cached.get(row["id"])
        if vector is None:
            image, _ = decode_image((ROOT / row["image"]).read_bytes())
            vector = encoder.encode(image)
        bank[group].append(vector)

    if len(outside) < 2 or {category for category, _ in known} != set(KEYS):
        raise ValueError("Нужны образцы всех классов и хотя бы два источника вне каталога.")

    def centers(bank):
        # Серия снимков одной буханки или предмета даёт один голос.
        return normalized(np.stack([np.mean(values, axis=0) for values in bank.values()]))

    active = MODELS / "shared/outside_references.npz"
    guard = {}
    if active.is_file():
        with np.load(active, allow_pickle=False) as previous:
            # Keep one fixed baseline across rebuilds, never a chain of banks.
            for key in ("known", "outside"):
                name = "guard_" + key
                guard[name] = previous[name] if name in previous else previous[key]
    temporary = MODELS / "shared/outside_references.tmp.npz"
    np.savez_compressed(
        temporary, known=centers(known), outside=centers(outside),
        known_groups=np.asarray(list(known)), outside_groups=np.asarray(list(outside)), **guard,
    )
    temporary.replace(MODELS / "shared/outside_references.npz")
    print(f"Группы источников: выпечка — {len(known)}, посторонние объекты — {len(outside)}.")


if __name__ == "__main__":
    main()
