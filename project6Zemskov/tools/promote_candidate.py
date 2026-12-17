"""Promote the candidate only when no evaluated class regresses."""
from pathlib import Path
import json
import shutil

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "models"
REPORT = MODELS / "reports/evaluation_candidate.json"
ACTIVE_MODEL = MODELS / "03_trained/heads.npz"
CANDIDATE_MODEL = MODELS / "03_trained/heads_candidate.npz"
ACTIVE_REPORT = MODELS / "reports/evaluation.json"


def metric(result, split, metric_name):
    block = result["fresh"]["trained"] if split == "fresh" else result["checkpoints"]["trained"]
    return int(block.get(metric_name, 0))


def class_correct(result, class_name, split="checkpoints"):
    block = result["fresh"]["trained"] if split == "fresh" else result["checkpoints"]["trained"]
    entry = block.get("by_class", {}).get(class_name, {})
    return int(entry.get("correct", 0))


def all_classes_not_worse(before, after, split):
    before_block = before["fresh"]["trained"] if split == "fresh" else before["checkpoints"]["trained"]
    after_block = after["fresh"]["trained"] if split == "fresh" else after["checkpoints"]["trained"]
    before_rows = before_block.get("by_class", {})
    after_rows = after_block.get("by_class", {})
    details = {}
    accepted = True
    for class_name in sorted(set(before_rows) | set(after_rows)):
        old = before_rows.get(class_name, {})
        new = after_rows.get(class_name, {})
        old_correct = int(old.get("correct", 0))
        new_correct = int(new.get("correct", 0))
        ok = new_correct >= old_correct
        details[class_name] = {
            "baseline_correct": old_correct,
            "candidate_correct": new_correct,
            "baseline_total": int(old.get("total", 0)),
            "candidate_total": int(new.get("total", 0)),
            "not_worse": ok,
        }
        accepted = accepted and ok
    return accepted, details


def main():
    report = json.loads(REPORT.read_text(encoding="utf-8"))
    baseline = report["baseline"]
    candidate = report["candidate"]
    test_classes_ok, test_class_details = all_classes_not_worse(baseline, candidate, "checkpoints")
    fresh_classes_ok, fresh_class_details = all_classes_not_worse(baseline, candidate, "fresh")

    checks = {
        "test_top1_not_worse": metric(candidate, "checkpoints", "top1") >= metric(baseline, "checkpoints", "top1"),
        "test_top3_not_worse": metric(candidate, "checkpoints", "top3") >= metric(baseline, "checkpoints", "top3"),
        "accepted_correct_not_worse": metric(candidate, "checkpoints", "accepted_correct") >= metric(baseline, "checkpoints", "accepted_correct"),
        "known_rejection_not_worse": metric(candidate, "checkpoints", "known_rejected") <= metric(baseline, "checkpoints", "known_rejected"),
        "outside_rejection_not_worse": metric(candidate, "checkpoints", "outside_rejected") >= metric(baseline, "checkpoints", "outside_rejected"),
        "new_test_known_rejection_not_worse": metric(candidate, "fresh", "known_rejected") <= metric(baseline, "fresh", "known_rejected"),
        "new_test_outside_rejection_not_worse": metric(candidate, "fresh", "outside_rejected") >= metric(baseline, "fresh", "outside_rejected"),
        "new_test_top1_not_worse": metric(candidate, "fresh", "top1") >= metric(baseline, "fresh", "top1"),
        "all_test_classes_not_worse": test_classes_ok,
        "all_new_test_classes_not_worse": fresh_classes_ok,
    }
    improvements = {
        "test_top1": metric(candidate, "checkpoints", "top1") > metric(baseline, "checkpoints", "top1"),
        "test_top3": metric(candidate, "checkpoints", "top3") > metric(baseline, "checkpoints", "top3"),
        "accepted_correct": metric(candidate, "checkpoints", "accepted_correct") > metric(baseline, "checkpoints", "accepted_correct"),
        "new_test_top1": metric(candidate, "fresh", "top1") > metric(baseline, "fresh", "top1"),
        "darnitsky": class_correct(candidate, "darnitsky") > class_correct(baseline, "darnitsky"),
        "plushka": class_correct(candidate, "plushka") > class_correct(baseline, "plushka"),
        "vatrushka": class_correct(candidate, "vatrushka") > class_correct(baseline, "vatrushka"),
        "poppy": class_correct(candidate, "poppy") > class_correct(baseline, "poppy"),
        "toast": class_correct(candidate, "toast") > class_correct(baseline, "toast"),
        "borodinsky": class_correct(candidate, "borodinsky") > class_correct(baseline, "borodinsky"),
    }
    accepted = all(checks.values()) and any(improvements.values())
    result = {
        "promoted": accepted,
        "checks": checks,
        "improvements": improvements,
        "per_class_test": test_class_details,
        "per_class_new_test": fresh_class_details,
        "baseline": {"test": baseline["checkpoints"]["trained"], "new_test": baseline["fresh"]["trained"]},
        "candidate": {"test": candidate["checkpoints"]["trained"], "new_test": candidate["fresh"]["trained"]},
        "reason": (
            "Candidate is non-regressing for every evaluated class and improves at least one metric."
            if accepted else
            "Candidate was not promoted: an evaluated metric regressed or no measured metric improved."
        ),
    }
    (MODELS / "reports/promotion_result.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    if accepted:
        shutil.copy2(ACTIVE_MODEL, MODELS / "backups/heads_before_academic_update.npz")
        shutil.copy2(ACTIVE_REPORT, MODELS / "backups/evaluation_before_academic_update.json")
        shutil.copy2(CANDIDATE_MODEL, ACTIVE_MODEL)
        from sync_weights import sync_weights
        sync_weights()
        shutil.copy2(REPORT, ACTIVE_REPORT)
    print(json.dumps({"promoted":accepted,"checks":checks,"improvements":improvements,"reason":result["reason"]},ensure_ascii=False))


if __name__ == "__main__":
    main()
