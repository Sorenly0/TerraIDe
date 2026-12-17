"""Обновить признаки каталожных образцов без сохранения снимков в проекте."""
import argparse
from collections import defaultdict
from io import BytesIO
import json
from pathlib import Path
import sys
from urllib.request import Request, urlopen

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import Encoder, MAX_BYTES, MODELS, ROOT, decode_image


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--set", choices=("darnitsky", "round_saika"), default="darnitsky")
    parser.add_argument("--local", type=Path, help="Папка с подготовленными снимками по ID источника")
    args = parser.parse_args()
    sources = json.loads((ROOT / "dataset" / f"{args.set}_catalog_sources.json").read_text(encoding="utf-8"))
    encoder = Encoder()
    references = defaultdict(list)
    for row in sources:
        if "image" in row:
            image, _ = decode_image((ROOT / row["image"]).read_bytes())
        elif args.local:
            image, _ = decode_image((args.local / f"{row['id']}.jpg").read_bytes())
        else:
            request = Request(row["image_url"], headers={"User-Agent": "Mozilla/5.0"})
            with urlopen(request, timeout=20) as response:
                image, _ = decode_image(response.read(MAX_BYTES + 1))
            image.thumbnail((800, 800), Image.Resampling.BICUBIC)
            jpeg = BytesIO()
            image.save(jpeg, format="JPEG", quality=93)
            image, _ = decode_image(jpeg.getvalue())
        references[row["category"]].append(encoder.encode(image))
    temporary = MODELS / f"03_trained/{args.set}_catalog.tmp.npz"
    np.savez_compressed(temporary, **{key: np.stack(rows) for key, rows in references.items()})
    temporary.replace(MODELS / f"03_trained/{args.set}_catalog.npz")


if __name__ == "__main__":
    main()
