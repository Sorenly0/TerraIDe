"""Move source groups shared by training and holdouts into training.

This prevents the same photographer/source from appearing in both training and
validation for a known class, and prevents outside references from sharing a
source group with outside_test.
"""
from collections import defaultdict
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST = DATASET / "manifest.json"
REPORT = DATASET / "group_split_report.json"

TRAIN_SPLITS = {"train", "train_extra"}
HOLDOUT_SPLITS = {"test", "new_test"}


def group_key(row):
    value = row.get("group") or row.get("author") or row.get("id") or ""
    return str(value).strip().casefold()


def main():
    rows = json.loads(MANIFEST.read_text(encoding="utf-8"))
    moved = []
    moved_by_class = defaultdict(lambda: {
        "from_test": 0,
        "from_new_test": 0,
        "to_train_extra": 0,
    })

    known_classes = sorted({
        row["category"] for row in rows
        if row.get("category") != "outside"
    })

    for category in known_classes:
        class_rows = [row for row in rows if row.get("category") == category]
        train_groups = {
            group_key(row) for row in class_rows
            if row.get("split") in TRAIN_SPLITS
        }
        test_groups = {
            group_key(row) for row in class_rows
            if row.get("split") == "test"
        }
        new_test_groups = {
            group_key(row) for row in class_rows
            if row.get("split") == "new_test"
        }
        bad_groups = (
            train_groups.intersection(test_groups | new_test_groups)
            | test_groups.intersection(new_test_groups)
        )

        for row in class_rows:
            old_split = row.get("split")
            if old_split not in HOLDOUT_SPLITS or group_key(row) not in bad_groups:
                continue
            row["split"] = "train_extra"
            moved.append({
                "id": row.get("id"),
                "category": category,
                "title": row.get("title"),
                "group": group_key(row),
                "from": old_split,
                "to": "train_extra",
                "has_image": bool(row.get("image")),
            })
            moved_by_class[category][f"from_{old_split}"] += 1
            moved_by_class[category]["to_train_extra"] += 1

    outside_rows = [row for row in rows if row.get("category") == "outside"]
    outside_train_groups = {
        group_key(row) for row in outside_rows
        if row.get("split") == "outside_train"
    }
    outside_test_groups = {
        group_key(row) for row in outside_rows
        if row.get("split") == "outside_test"
    }
    outside_bad_groups = outside_train_groups.intersection(outside_test_groups)

    for row in outside_rows:
        if row.get("split") != "outside_test" or group_key(row) not in outside_bad_groups:
            continue
        old_split = row.get("split")
        row["split"] = "outside_train"
        moved.append({
            "id": row.get("id"),
            "category": "outside",
            "title": row.get("title"),
            "group": group_key(row),
            "from": old_split,
            "to": "outside_train",
            "has_image": bool(row.get("image")),
        })

    remaining = []
    for category in known_classes:
        class_rows = [row for row in rows if row.get("category") == category]
        train_groups = {
            group_key(row) for row in class_rows
            if row.get("split") in TRAIN_SPLITS
        }
        test_groups = {
            group_key(row) for row in class_rows
            if row.get("split") == "test"
        }
        new_test_groups = {
            group_key(row) for row in class_rows
            if row.get("split") == "new_test"
        }
        for group in sorted(train_groups.intersection(test_groups | new_test_groups)):
            remaining.append({"category": category, "group": group, "problem": "train_holdout_overlap"})
        for group in sorted(test_groups.intersection(new_test_groups)):
            remaining.append({"category": category, "group": group, "problem": "test_new_test_overlap"})

    outside_train_groups = {
        group_key(row) for row in rows
        if row.get("category") == "outside" and row.get("split") == "outside_train"
    }
    outside_test_groups = {
        group_key(row) for row in rows
        if row.get("category") == "outside" and row.get("split") == "outside_test"
    }
    for group in sorted(outside_train_groups.intersection(outside_test_groups)):
        remaining.append({"category": "outside", "group": group, "problem": "outside_train_test_overlap"})

    if remaining:
        raise RuntimeError("Source-group overlap remains after sanitizing: " + json.dumps(remaining, ensure_ascii=False))

    MANIFEST.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    result = {
        "moved_total": len(moved),
        "moved_known": sum(item["category"] != "outside" for item in moved),
        "moved_outside": sum(item["category"] == "outside" for item in moved),
        "moved_by_class": dict(moved_by_class),
        "remaining_overlaps": remaining,
        "grouping_rule": "category + normalized group/author; holdouts sharing a source with training are moved to training",
        "moved": moved,
    }
    REPORT.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "moved_total": result["moved_total"],
        "moved_known": result["moved_known"],
        "moved_outside": result["moved_outside"],
        "remaining_overlaps": 0,
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
