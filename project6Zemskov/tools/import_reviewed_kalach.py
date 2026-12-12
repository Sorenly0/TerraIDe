from collections import Counter
from hashlib import sha1
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
REVIEW = DATASET / "candidate_review"
PHOTOS = DATASET / "photos" / "kalach"
MANIFEST = DATASET / "manifest.json"


def save_jpeg(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.convert("RGB").save(path, "JPEG", quality=91, optimize=True)


def main():
    rows = json.loads(MANIFEST.read_text(encoding="utf-8"))
    known_ids = {row["id"] for row in rows}
    additions = []

    flickr_id = "openverse_kalach_flickr_24283679085"
    flickr_path = "dataset/photos/kalach/openverse_kalach_flickr_24283679085.jpg"
    if flickr_id not in known_ids:
        with Image.open(REVIEW / "openverse-kalach-flickr-24283679085.jpg") as opened:
            save_jpeg(opened, ROOT / flickr_path)
        additions.append({
            "id": flickr_id,
            "category": "kalach",
            "title": "калач",
            "source": "https://www.flickr.com/photos/44701759@N04/24283679085",
            "author": "polnostyuvse",
            "license": "CC BY 2.0",
            "license_url": "https://creativecommons.org/licenses/by/2.0/",
            "image": flickr_path,
            "split": "train_extra",
            "group": "polnostyuvse",
            "source_note": "Openverse indexed Flickr photo; manually reviewed and confirmed as a round bread ring."
        })

    wedding_source = "https://commons.wikimedia.org/wiki/File:%D0%A1%D0%B2%D0%B0%D0%B4%D0%B5%D0%B1%D0%BD%D1%8B%D0%B9_%D0%BA%D0%B0%D0%BB%D0%B0%D1%87.jpg"
    wedding_id_prefix = "commons_wedding_kalach"
    wedding_path = REVIEW / "commons-wedding-kalach.jpg"
    crops = [
        ("left", (285, 245, 505, 475)),
        ("right", (610, 230, 960, 560)),
    ]
    with Image.open(wedding_path) as opened:
        for side, bounds in crops:
            identifier = f"{wedding_id_prefix}_{side}"
            if identifier in known_ids:
                continue
            crop = opened.crop(bounds)
            relative = f"dataset/photos/kalach/{identifier}.jpg"
            save_jpeg(crop, ROOT / relative)
            additions.append({
                "id": identifier,
                "category": "kalach",
                "title": f"Свадебный калач.jpg — {side} bread crop",
                "source": wedding_source,
                "author": "Pîslari Xenia",
                "license": "CC BY-SA 4.0",
                "license_url": "https://creativecommons.org/licenses/by-sa/4.0/",
                "image": relative,
                "split": "train_extra",
                "group": "Pîslari Xenia — one original wedding photograph",
                "source_note": "Crop of a traditional wedding kalach; crop is an adaptation under CC BY-SA 4.0."
            })

    if additions:
        rows.extend(additions)
        MANIFEST.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\\n", encoding="utf-8")

    counts = Counter(
        row["category"] for row in rows
        if row.get("image") and row.get("split") in ("train", "train_extra")
    )
    print(json.dumps({
        "added": len(additions),
        "added_ids": [row["id"] for row in additions],
        "kalach_training_photos": counts["kalach"],
        "saika_training_photos": counts["saika"],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
