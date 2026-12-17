"""Promote the image-only augmented head only when held-out images do not regress."""
from pathlib import Path
import json
import shutil

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "models"
REPORT = MODELS / "reports/evaluation_augmented.json"
ACTIVE_MODEL = MODELS / "03_trained/heads.npz"
CANDIDATE_MODEL = MODELS / "03_trained/heads_augmented.npz"
ACTIVE_EVALUATION = MODELS / "reports/evaluation.json"
BACKUP_MODEL = MODELS / "backups/heads_before_image_only_update.npz"
BACKUP_EVALUATION = MODELS / "backups/evaluation_before_image_only_update.json"
RESULT = MODELS / "reports/promotion_augmented_result.json"

METRICS = (
    ("top1_correct", "top1_not_worse"),
    ("top3_correct", "top3_not_worse"),
    ("accepted_correct", "accepted_correct_not_worse"),
)


def value(block, key):
    return int(block.get(key, 0))


def compare_classes(before, after):
    before_rows = before.get("per_class", {})
    after_rows = after.get("per_class", {})
    details = {}
    accepted = True
    improved = []
    for name in sorted(set(before_rows) | set(after_rows)):
        old = before_rows.get(name, {})
        new = after_rows.get(name, {})
        old_correct = value(old, "correct")
        new_correct = value(new, "correct")
        ok = new_correct >= old_correct
        if new_correct > old_correct:
            improved.append(name)
        details[name] = {
            "baseline_correct": old_correct,
            "candidate_correct": new_correct,
            "baseline_total": value(old, "total"),
            "candidate_total": value(new, "total"),
            "not_worse": ok,
        }
        accepted = accepted and ok
    return accepted, details, improved


def compare_split(name, before, after):
    checks = {}
    improvements = {}
    for metric, suffix in METRICS:
        checks[f"{name}_{suffix}"] = value(after, metric) >= value(before, metric)
        improvements[f"{name}_{metric}_improved"] = value(after, metric) > value(before, metric)

    checks[f"{name}_known_rejection_not_worse"] = (
        value(after, "known_rejected") <= value(before, "known_rejected")
    )
    checks[f"{name}_outside_rejection_not_worse"] = (
        value(after, "outside_rejected") >= value(before, "outside_rejected")
    )
    improvements[f"{name}_outside_rejection_improved"] = (
        value(after, "outside_rejected") > value(before, "outside_rejected")
    )

    class_ok, class_details, improved_classes = compare_classes(before, after)
    checks[f"{name}_all_classes_not_worse"] = class_ok
    improvements[f"{name}_class_improved"] = bool(improved_classes)
    return checks, improvements, class_details, improved_classes


def main():
    if not REPORT.is_file() or not CANDIDATE_MODEL.is_file():
        raise FileNotFoundError("Image-only candidate model or evaluation report is missing.")

    report = json.loads(REPORT.read_text(encoding="utf-8"))
    baseline_test = report["baseline"]["trained"]
    candidate_test = report["candidate"]["trained"]
    baseline_fresh = report["baseline_new_test_photos"]["trained"]
    candidate_fresh = report["candidate_new_test_photos"]["trained"]

    test_checks, test_improvements, test_classes, test_improved = compare_split(
        "test_images", baseline_test, candidate_test
    )
    fresh_checks, fresh_improvements, fresh_classes, fresh_improved = compare_split(
        "new_test_images", baseline_fresh, candidate_fresh
    )
    checks = {**test_checks, **fresh_checks}
    improvements = {**test_improvements, **fresh_improvements}

    checks["fresh_image_holdout_has_at_least_8_photos"] = (
        value(candidate_fresh, "count") >= 8
    )
    checks["outside_test_is_present"] = value(candidate_test, "outside_count") > 0
    improvements["any_metric_or_class_improved"] = any(improvements.values())

    promoted = all(checks.values()) and improvements["any_metric_or_class_improved"]
    if promoted:
        if not BACKUP_MODEL.exists():
            shutil.copy2(ACTIVE_MODEL, BACKUP_MODEL)
        if ACTIVE_EVALUATION.exists() and not BACKUP_EVALUATION.exists():
            shutil.copy2(ACTIVE_EVALUATION, BACKUP_EVALUATION)
        shutil.copy2(CANDIDATE_MODEL, ACTIVE_MODEL)
        from sync_weights import sync_weights
        sync_weights()

    result = {
        "promoted": promoted,
        "reason": (
            "Image-only candidate passed held-out image and fresh-source checks."
            if promoted else
            "Candidate not promoted: a held-out image metric/class regressed, the fresh image holdout was too small, or no metric improved."
        ),
        "checks": checks,
        "improvements": improvements,
        "baseline": {
            "test_images": baseline_test,
            "new_test_images": baseline_fresh,
        },
        "candidate": {
            "test_images": candidate_test,
            "new_test_images": candidate_fresh,
        },
        "per_class_test_images": test_classes,
        "per_class_new_test_images": fresh_classes,
        "improved_test_classes": test_improved,
        "improved_new_test_classes": fresh_improved,
        "training": report.get("training", {}),
        "model": "heads_augmented.npz",
        "evaluation": "evaluation_augmented.json",
    }
    RESULT.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "promoted": promoted,
        "checks": checks,
        "improvements": improvements,
        "test_top1": [value(baseline_test, "top1_correct"), value(candidate_test, "top1_correct")],
        "fresh_top1": [value(baseline_fresh, "top1_correct"), value(candidate_fresh, "top1_correct")],
        "outside_test": [value(candidate_test, "outside_rejected"), value(candidate_test, "outside_count")],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
