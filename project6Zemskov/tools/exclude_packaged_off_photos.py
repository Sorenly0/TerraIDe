"""Exclude retail-packaged product-front photos from classifier training."""
from collections import Counter
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST = DATASET / "manifest.json"
REPORT = DATASET / "packaging_exclusion_report.json"

KEEP_UNWRAPPED = {
    "off2000000132958",  # baton, visually checked unwrapped loaf
    "off2000000133957",  # toast bread, visually checked unwrapped loaf and slices
}
EXCLUDE_TITLES = {
    "сушки в германском супермаркете.jpeg":
        "Retail display photo; not a clean standalone product image.",
}


def is_openfoodfacts(row):
    source = str(row.get("source") or "").casefold()
    image_source = str(row.get("image_source_url") or "").casefold()
    return "openfoodfacts" in source or "openfoodfacts" in image_source


def main():
    rows = json.loads(MANIFEST.read_text(encoding="utf-8"))
    excluded = Counter()
    retained = Counter()
    changed = 0
    for row in rows:
        if not row.get("image"):
            continue
        identifier = str(row.get("id") or "")
        title = str(row.get("title") or "").strip()
        if identifier in KEEP_UNWRAPPED:
            retained[row.get("category", "unknown")] += 1
            row["visual_audit"] = "bare baked product; no retail packaging visible"
            continue
        reason = None
        if is_openfoodfacts(row):
            reason = (
                "Open Food Facts product-front photo: retail packaging is visible or "
                "cannot be reliably ruled out. Kept for provenance, excluded from training/evaluation."
            )
        elif title.casefold() in EXCLUDE_TITLES:
            reason = EXCLUDE_TITLES[title.casefold()]
        if reason and row.get("split") != "excluded_packaging":
            row["previous_split"] = row.get("split")
            row["split"] = "excluded_packaging"
            row["exclusion_reason"] = reason
            excluded[row.get("category", "unknown")] += 1
            changed += 1
        elif row.get("split") == "excluded_packaging":
            excluded[row.get("category", "unknown")] += 1

    MANIFEST.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    report = {
        "policy": "Training/evaluation photos must show the finished baked product itself, not a retail packet, bag, wrapper, label or supermarket product display.",
        "kept_unwrapped_openfoodfacts_ids": sorted(KEEP_UNWRAPPED),
        "newly_excluded_rows": changed,
        "excluded_by_class": dict(excluded),
        "retained_verified_unwrapped_by_class": dict(retained),
        "excluded_total": sum(excluded.values()),
    }
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
