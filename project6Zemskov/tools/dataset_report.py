"""Показывает баланс именно фотографий в датасете."""
from collections import Counter, defaultdict
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
image_rows = [row for row in rows if row.get("image")]
counts = defaultdict(Counter)
groups = defaultdict(lambda: defaultdict(set))
missing = []

for row in image_rows:
    counts[row["category"]][row["split"]] += 1
    if row["split"] in ("train", "train_extra"):
        groups[row["category"]][row.get("group") or row.get("author", "unknown")].add(row["id"])
    if not (ROOT / row["image"]).is_file():
        missing.append(row["image"])

classes = json.loads((ROOT / "classes.json").read_text(encoding="utf-8"))
print("Класс | train + train_extra | test | new_test | групп в обучении")
print("-" * 88)
for item in classes:
    key = item["id"]
    train = counts[key]["train"] + counts[key]["train_extra"]
    test = counts[key]["test"]
    new_test = counts[key]["new_test"]
    group_count = len(groups[key])
    warning = "  <-- МАЛО ФОТО" if train < 10 else ""
    print(f"{item['name']} | {train} | {test} | {new_test} | {group_count}{warning}")

print(f"\nВсего фотографий: {len(image_rows)}")
print(f"Отсутствующих файлов: {len(missing)}")
for path in missing:
    print("НЕТ ФАЙЛА:", path)
