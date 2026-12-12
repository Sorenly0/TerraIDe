"""Promote the candidate only when it does not regress the active model."""
from pathlib import Path
import json
import shutil

ROOT = Path(__file__).resolve().parents[1]
MODELS = ROOT / "models"
REPORT = MODELS / "evaluation_candidate.json"
ACTIVE_MODEL = MODELS / "heads.npz"
CANDIDATE_MODEL = MODELS / "heads_candidate.npz"
ACTIVE_REPORT = MODELS / "evaluation.json"


def metric(result, split, key, metric_name):
    block = result[split]["trained"] if split == "fresh" else result["checkpoints"]["trained"]
    return block.get(metric_name, 0)


def class_correct(result, class_name):
    block = result["checkpoints"]["trained"]
    entry = block.get("by_class", {}).get(class_name, {})
    return int(entry.get("correct", 0))


def main():
    report = json.loads(REPORT.read_text(encoding="utf-8"))
    baseline = report["baseline"]
    candidate = report["candidate"]

    checks = {
        "test_top1_not_worse": metric(candidate, "checkpoints", "", "top1")
            >= metric(baseline, "checkpoints", "", "top1"),
        "test_top3_not_worse": metric(candidate, "checkpoints", "", "top3")
            >= metric(baseline, "checkpoints", "", "top3"),
        "accepted_correct_not_worse": metric(candidate, "checkpoints", "", "accepted_correct")
            >= metric(baseline, "checkpoints", "", "accepted_correct"),
        "new_test_top1_not_worse": metric(candidate, "fresh", "", "top1")
            >= metric(baseline, "fresh", "", "top1"),
        "saika_test_not_worse": class_correct(candidate, "saika")
            >= class_correct(baseline, "saika"),
        "kalach_test_not_worse": class_correct(candidate, "kalach")
            >= class_correct(baseline, "kalach"),
    }

    improvements = {
        "test_top1": metric(candidate, "checkpoints", "", "top1")
            > metric(baseline, "checkpoints", "", "top1"),
        "test_top3": metric(candidate, "checkpoints", "", "top3")
            > metric(baseline, "checkpoints", "", "top3"),
        "accepted_correct": metric(candidate, "checkpoints", "", "accepted_correct")
            > metric(baseline, "checkpoints", "", "accepted_correct"),
        "new_test_top1": metric(candidate, "fresh", "", "top1")
            > metric(baseline, "fresh", "", "top1"),
        "saika": class_correct(candidate, "saika")
            > class_correct(baseline, "saika"),
        "kalach": class_correct(candidate, "kalach")
            > class_correct(baseline, "kalach"),
    }

    accepted = all(checks.values()) and any(improvements.values())
    result = {
        "promoted": accepted,
        "checks": checks,
        "improvements": improvements,
        "baseline": {
            "test": baseline["checkpoints"]["trained"],
            "new_test": baseline["fresh"]["trained"],
        },
        "candidate": {
            "test": candidate["checkpoints"]["trained"],
            "new_test": candidate["fresh"]["trained"],
        },
        "reason": (
            "Candidate is non-regressing and improves at least one measured metric."
            if accepted else
            "Candidate was not promoted: it regressed a protected metric or did not improve measured accuracy."
        ),
    }
    (MODELS / "promotion_result.json").write_text(
        json.dumps(result, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    if accepted:
        shutil.copy2(ACTIVE_MODEL, MODELS / "heads_before_academic_update.npz")
        shutil.copy2(ACTIVE_REPORT, MODELS / "evaluation_before_academic_update.json")
        shutil.copy2(CANDIDATE_MODEL, ACTIVE_MODEL)
        shutil.copy2(REPORT, ACTIVE_REPORT)

    print(json.dumps({
        "promoted": accepted,
        "checks": checks,
        "improvements": improvements,
        "reason": result["reason"],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
