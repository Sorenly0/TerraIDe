import sys
import json
from pathlib import Path
from collections import Counter

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from classifier import Classifier, ROOT, decode_image

model = Classifier()

rows = json.loads(
    (ROOT / "dataset/manifest.json").read_text(
        encoding="utf-8"
    )
)

tests = [
    r for r in rows
    if r.get("image")
    and r["split"] in ("test", "new_test")
]

report = {}

for mode in ["text", "adapted", "trained"]:
    stats = Counter(
        total=0,
        correct=0,
        wrong=0,
        uncertain=0,
        rejected=0,
        top1=0
    )

    for row in tests:
        image, _ = decode_image(
            (ROOT / row["image"]).read_bytes()
        )

        result = model.predict(image, mode)
        status = result["status"]

        ranking = result["ranking"]
        best = ranking[0]["id"] if ranking else None

        stats["total"] += 1
        stats["top1"] += int(best == row["category"])

        if status == "outside":
            stats["rejected"] += 1
        elif status == "uncertain":
            stats["uncertain"] += 1
        elif best == row["category"]:
            stats["correct"] += 1
        else:
            stats["wrong"] += 1

    report[mode] = dict(stats)
    report[mode]["accuracy"] = round(
        100 * stats["correct"] / stats["total"], 2
    )

    print(mode, report[mode], flush=True)

output = ROOT / "models/reports/models_comparison.json"
output.write_text(
    json.dumps(report, indent=2),
    encoding="utf-8"
)

print("Отчет сохранен:", output)
