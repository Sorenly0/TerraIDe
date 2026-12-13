"""Сохранить визуальные образцы для проверки принадлежности каталогу."""
from collections import defaultdict
from pathlib import Path
import json
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import Encoder, KEYS, MODELS, ROOT, decode_image, normalized


def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    known, outside = defaultdict(list), defaultdict(list)
    encoder = Encoder()
    for row in rows:
        if not row.get("image"):
            continue
        if row["split"] in ("train", "train_extra") and row["category"] in KEYS:
            bank = known
        elif row["split"] == "outside_train" and row["category"] == "outside":
            bank = outside
        else:
            continue
        source = row.get("group") or row.get("author") or row["source"]
        group = row["category"], source.strip().casefold()
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        bank[group].append(encoder.encode(image))

    if len(outside) < 2 or {category for category, _ in known} != set(KEYS):
        raise ValueError("Нужны образцы всех классов и хотя бы два источника вне каталога.")

    def centers(bank):
        # Серия снимков одной буханки или предмета даёт один голос.
        return normalized(np.stack([np.mean(values, axis=0) for values in bank.values()]))

    temporary = MODELS / "outside_references.tmp.npz"
    np.savez_compressed(
        temporary, known=centers(known), outside=centers(outside),
        known_groups=np.asarray(list(known)), outside_groups=np.asarray(list(outside)),
    )
    temporary.replace(MODELS / "outside_references.npz")
    print(f"Группы источников: выпечка — {len(known)}, посторонние объекты — {len(outside)}.")


if __name__ == "__main__":
    main()
