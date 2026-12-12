"""Импорт пользовательских фотографий в обучающую выборку."""
import argparse
import hashlib
import json
from pathlib import Path

from PIL import Image, ImageOps, UnidentifiedImageError

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST = DATASET / "manifest.json"
CLASSES_FILE = ROOT / "classes.json"
MAX_EDGE = 1600
SUPPORTED = {".jpg", ".jpeg", ".png", ".webp", ".bmp", ".tif", ".tiff"}


def main():
    parser = argparse.ArgumentParser(
        description="Import user-owned bakery photos grouped by loaf or photo session."
    )
    parser.add_argument("--class", dest="category", required=True)
    parser.add_argument("--input", required=True, help="Folder containing separate loaf/session subfolders")
    args = parser.parse_args()

    classes = json.loads(CLASSES_FILE.read_text(encoding="utf-8"))
    valid = {item["id"] for item in classes}
    if args.category not in valid:
        raise SystemExit(
            f"Неизвестный класс: {args.category}. Допустимые: {', '.join(sorted(valid))}"
        )

    source_dir = Path(args.input).expanduser().resolve()
    if not source_dir.is_dir():
        raise SystemExit(f"Папка не найдена: {source_dir}")

    rows = json.loads(MANIFEST.read_text(encoding="utf-8"))
    known_ids = {row["id"] for row in rows}
    target_dir = DATASET / "photos" / args.category
    target_dir.mkdir(parents=True, exist_ok=True)

    imported = skipped = 0
    for source in sorted(source_dir.rglob("*")):
        if not source.is_file() or source.suffix.lower() not in SUPPORTED:
            continue
        try:
            raw = source.read_bytes()
            digest = hashlib.sha256(raw).hexdigest()
            sample_id = "local_" + digest[:16]
            if sample_id in known_ids:
                skipped += 1
                continue

            with Image.open(source) as opened:
                image = ImageOps.exif_transpose(opened).convert("RGB")
                image.thumbnail((MAX_EDGE, MAX_EDGE), Image.Resampling.LANCZOS)
                if min(image.size) < 128:
                    print(f"Пропуск маленького изображения: {source}")
                    skipped += 1
                    continue
                destination = target_dir / f"{sample_id}.jpg"
                image.save(destination, format="JPEG", quality=92, optimize=True)

            relative_group = source.parent.relative_to(source_dir).as_posix()
            group_name = relative_group if relative_group != "." else source.stem
            rows.append({
                "id": sample_id,
                "category": args.category,
                "title": source.name,
                "source": "User-provided local photograph",
                "author": "user-provided",
                "group": f"local-{group_name}",
                "license": "User-provided; confirm permission before public redistribution",
                "license_url": "",
                "image": destination.relative_to(ROOT).as_posix(),
                "split": "train_extra",
            })
            known_ids.add(sample_id)
            imported += 1
            print(f"Добавлено: {source.name} -> {destination.relative_to(ROOT)}")
        except (OSError, UnidentifiedImageError, ValueError) as exc:
            print(f"Не удалось обработать {source}: {exc}")
            skipped += 1

    MANIFEST.write_text(
        json.dumps(rows, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(f"Готово. Добавлено: {imported}; пропущено: {skipped}.")
    print("Новые изображения записаны в manifest.json как train_extra.")


if __name__ == "__main__":
    main()
