from pathlib import Path
import json
import sys

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import Encoder, MODELS, ROOT, decode_image, normalized


def main():
    manifest = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    rows = [
        row for row in manifest
        if row.get("category") == "outside"
        and row.get("split") == "outside_train"
        and row.get("image")
    ]
    if len(rows) < 6:
        raise RuntimeError(
            f"Нужно не менее 6 обучающих фотографий посторонних объектов, найдено {len(rows)}."
        )

    encoder = Encoder()
    vectors = []
    ids = []
    for index, row in enumerate(rows, start=1):
        image, _ = decode_image((ROOT / row["image"]).read_bytes())
        vectors.append(encoder.encode(image))
        ids.append(row["id"])
        if index % 5 == 0 or index == len(rows):
            print(f"Посторонние объекты: {index}/{len(rows)}")

    bank = normalized(np.stack(vectors).astype(np.float32))
    temporary = MODELS / "outside_references.tmp.npz"
    np.savez_compressed(temporary, ids=np.asarray(ids), vectors=bank)
    temporary.replace(MODELS / "outside_references.npz")
    print(f"Сохранено отрицательных визуальных образцов: {len(ids)}")


if __name__ == "__main__":
    main()
