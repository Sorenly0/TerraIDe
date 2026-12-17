"""Organize reviewed exclusions without turning them into negative examples."""
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PHOTOS = Path("dataset/photos")
OUTSIDE = PHOTOS / "outside"


def archived(row):
    return row["split"].startswith("excluded_") or row["split"] == "pending_review"


def check_archive(rows):
    for row in rows:
        path = Path(row.get("image") or "")
        if OUTSIDE in path.parents and path.parent != OUTSIDE:
            if not archived(row) or path.parent != OUTSIDE / row["split"] / row["category"]:
                raise ValueError(f"Unexpected active photo or wrong archive folder: {path}")
        if row.get("removed_image") and (row.get("image") or not archived(row)):
            raise ValueError(f"Removed photo cannot be an active example: {row['id']}")


def organize(rows, root=ROOT, apply=False):
    check_archive(rows)
    moves = []
    destinations = set()
    for row in rows:
        if not archived(row) or not row.get("image"):
            continue
        src = Path(row["image"])
        if src.parent.parent != PHOTOS or src.parent == OUTSIDE:
            continue
        if src.parent.name != row["category"] or not row["split"].isidentifier():
            raise ValueError(f"Invalid folder or split: {src}")
        dst = OUTSIDE / row["split"] / row["category"] / src.name
        if not (root / src).is_file() or (root / dst).exists() or dst in destinations:
            raise ValueError(f"Missing source or occupied destination: {src} -> {dst}")
        destinations.add(dst)
        moves.append((row, src, dst))
    if apply and moves:
        manifest = root / "dataset/manifest.json"
        temporary = manifest.with_suffix(".json.tmp")
        done = []
        try:
            for row, src, dst in moves:
                (root / dst).parent.mkdir(parents=True, exist_ok=True)
                (root / src).rename(root / dst)
                done.append((row, src, dst))
                row["image"] = dst.as_posix()
            temporary.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            temporary.replace(manifest)
        except BaseException:
            for row, src, dst in reversed(done):
                (root / dst).rename(root / src)
                row["image"] = src.as_posix()
            raise
    return len(moves)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true", help="Move files and update manifest.json")
    args = parser.parse_args()
    records = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    print("Moved" if args.apply else "Would move", organize(records, apply=args.apply))
