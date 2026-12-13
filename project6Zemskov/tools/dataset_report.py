"""Проверка баланса, источников и целостности фотографий датасета."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=DATASET / "dataset_quality_report.json")
    parser.add_argument("--min-train", type=int, default=10)
    parser.add_argument("--fail-on-missing", action="store_true")
    args = parser.parse_args()

    rows = json.loads((DATASET / "manifest.json").read_text(encoding="utf-8"))
    classes = json.loads((ROOT / "classes.json").read_text(encoding="utf-8"))
    image_rows = [row for row in rows if row.get("image")]
    counts = defaultdict(Counter)
    groups = defaultdict(set)
    licenses = Counter()
    sources = Counter()
    missing, duplicate_ids, duplicate_paths = [], [], []
    seen_ids, seen_paths = set(), set()

    for row in image_rows:
        category = row.get("category", "unknown")
        split = row.get("split", "unknown")
        counts[category][split] += 1
        group = row.get("group") or row.get("author") or "unknown"
        if split in ("train", "train_extra"):
            groups[category].add(str(group).casefold())
        licenses[row.get("license") or "not recorded"] += 1
        source = row.get("source") or "not recorded"
        if "commons.wikimedia.org" in source:
            sources["Wikimedia Commons"] += 1
        elif source == "User-provided local photograph":
            sources["Local/user-provided"] += 1
        else:
            sources["Other/legacy"] += 1
        image_path = row["image"]
        if not (ROOT / image_path).is_file():
            missing.append(image_path)
        if row.get("id") in seen_ids:
            duplicate_ids.append(row.get("id"))
        seen_ids.add(row.get("id"))
        if image_path in seen_paths:
            duplicate_paths.append(image_path)
        seen_paths.add(image_path)

    class_rows, below_minimum = [], []
    for item in classes:
        key = item["id"]
        c = counts[key]
        training = c["train"] + c["train_extra"]
        entry = {
            "id": key, "name": item["name"],
            "train": c["train"], "train_extra": c["train_extra"],
            "training_total": training, "test": c["test"],
            "new_test": c["new_test"], "outside_test": c["outside_test"],
            "excluded_packaging": c["excluded_packaging"],
            "training_groups": len(groups[key]),
            "below_minimum": training < args.min_train,
        }
        class_rows.append(entry)
        if training < args.min_train:
            below_minimum.append({
                "id": key, "name": item["name"],
                "training_photos": training, "needed": args.min_train - training,
            })

    summary = {
        "classes": len(classes),
        "image_rows": len(image_rows),
        "train_photos": sum(counts[item["id"]]["train"] for item in classes),
        "train_extra_photos": sum(counts[item["id"]]["train_extra"] for item in classes),
        "training_photos": sum(counts[item["id"]]["train"] + counts[item["id"]]["train_extra"] for item in classes),
        "test_photos": sum(counts[item["id"]]["test"] for item in classes),
        "new_test_photos": sum(counts[item["id"]]["new_test"] for item in classes),
        "outside_reference_photos": counts["outside"]["outside_train"],
        "outside_test_photos": sum(value["outside_test"] for value in counts.values()),
        "excluded_packaging_photos": sum(counts[item["id"]]["excluded_packaging"] for item in classes),
        "commons_photos": sources["Wikimedia Commons"],
        "missing_files": len(missing),
        "duplicate_ids": len(duplicate_ids),
        "duplicate_paths": len(duplicate_paths),
        "classes_below_minimum": len(below_minimum),
        "minimum_training_photos_per_class": args.min_train,
    }
    report = {
        "generated_by": "tools/dataset_report.py",
        "summary": summary,
        "classes": class_rows,
        "below_minimum": below_minimum,
        "sources": dict(sources),
        "licenses": dict(licenses),
        "missing_files": missing,
        "duplicate_ids": duplicate_ids,
        "duplicate_paths": duplicate_paths,
    }
    output = args.output if args.output.is_absolute() else ROOT / args.output
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print("Класс | train | train_extra | всего для обучения | test | new_test | исключено упаковок | групп")
    print("-" * 94)
    for entry in class_rows:
        warning = "  <-- НУЖНЫ ФОТО" if entry["below_minimum"] else ""
        print(f"{entry['name']} | {entry['train']} | {entry['train_extra']} | {entry['training_total']} | {entry['test']} | {entry['new_test']} | {entry['excluded_packaging']} | {entry['training_groups']}{warning}")
    print("\nИтог:", json.dumps(summary, ensure_ascii=False))
    print("Отчёт:", output)

    if args.fail_on_missing and (missing or duplicate_ids or duplicate_paths):
        raise SystemExit(
            "Проверка целостности не пройдена: "
            f"missing={len(missing)}, duplicate_ids={len(duplicate_ids)}, duplicate_paths={len(duplicate_paths)}"
        )


if __name__ == "__main__":
    main()
