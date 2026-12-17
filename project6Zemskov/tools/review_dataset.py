"""Apply visual decisions by stable ID and report actual training coverage."""
import hashlib
import json
import sys
from collections import Counter

from photo_archive import check_archive
from audit_all_photos import MANIFEST, ROOT, TRAIN, TEST, KEYS, group, fingerprint, decode_image

from linked_photos import linked_rows

DATA = ROOT / "dataset"
TARGET = 50


def read(name):
    return json.loads((DATA / (name + ".json")).read_text(encoding="utf-8"))


def write(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def source(r):
    return r["category"], group(r)


def apply(rows, held, controls):
    by_id = {r["id"]: r for r in rows}
    for batch in ("review_529", "review_300", "review_legacy"):
        for reason, ids in read(batch).items():
            for key in ids:
                row = by_id[key]
                if row.get("manual_review_batch") == batch:
                    continue
                if row.get("manual_review_batch") == "review_legacy":
                    continue
                allowed = TRAIN if batch == "review_legacy" else {"weak_train", "pending_review"}
                if row["split"] not in allowed:
                    raise ValueError((key, row["split"]))
                result = "group_conflict" if reason == "accept" and source(row) in held else reason
                row["manual_review_batch"] = batch
                row["visual_review"] = "manual_image_and_title" if result == "accept" else "manual_" + result
                row["split"] = {
                    "accept": "train_extra", "defer": "pending_review", "reject": "excluded_visual_review",
                    "group_conflict": "pending_review", "ambiguous": "pending_review",
                    "packaging": "excluded_packaging", "duplicate": "excluded_duplicate",
                    "subject": "excluded_wrong_subject",
                }[result]
    hashes = [fingerprint(decode_image((ROOT / r["image"]).read_bytes())[0]) for r in controls]
    for r in rows:
        if r.get("image") and r["split"] in TRAIN:
            hashes.append(fingerprint(decode_image((ROOT / r["image"]).read_bytes())[0]))
    for r in read("review_open"):
        if r["id"] in by_id:
            continue
        data = (ROOT / r["image"]).read_bytes()
        if r["id"] != "ov_" + hashlib.sha256(data).hexdigest()[:20]:
            raise ValueError(r["id"])
        h = fingerprint(decode_image(data)[0])
        if source(r) in held or any((h ^ old).bit_count() <= 4 for old in hashes):
            print("Quarantined", r["id"])
            r["visual_review"] = "manual_check_source_or_duplicate"
        else:
            hashes.append(h)
            r.update(split="train_extra", visual_review="manual_image_and_title")
        r["manual_review_batch"] = "review_open"
        rows.append(r)
    exclusions = read("review_exclusions")
    for r in rows:
        if r.get("manual_review_batch") == "review_open" and r["id"] in exclusions:
            reason = exclusions[r["id"]]
            if reason not in ("packaging", "wrong_subject", "ambiguous"):
                raise ValueError(reason)
            r.update(split="excluded_" + reason, visual_review="manual_" + reason)


def main():
    rows = read("manifest")
    check_archive(rows)
    controls = [r for r in rows if r.get("image") and r["split"] in TEST | {"independent_review"}]
    controls.extend(read("outside_holdout"))
    for apple in read("apple_tests")["cases"]:
        controls.append({"category": "outside", "id": apple["id"],
                         "image": "dataset/apple_tests/" + apple["id"] + ".jpg"})
    held = set(map(source, controls))
    if "--apply" in sys.argv:
        apply(rows, held, controls)
    seen = {hashlib.sha256((ROOT / r["image"]).read_bytes()).digest() for r in controls}
    extra = linked_rows(rows)
    linked = Counter(r["category"] for r in extra)
    counts = Counter()
    for r in rows + extra:
        if not r.get("image") or r["split"] not in TRAIN or r.get("audit_duplicate"):
            continue
        digest = hashlib.sha256((ROOT / r["image"]).read_bytes()).digest()
        if digest in seen or source(r) in held or r["category"] not in KEYS:
            raise ValueError("Invalid training example: " + r["id"])
        seen.add(digest)
        counts[r["category"]] += 1
    classes = {k: {"photos": counts[k], "bundled": counts[k] - linked[k], "linked": linked[k], "missing": max(0, TARGET-counts[k])} for k in KEYS}
    summary = {"target": TARGET, "bundled": sum(counts.values()) - len(extra), "linked": len(extra), "total": sum(counts.values()),
               "complete": sum(counts[k] >= TARGET for k in KEYS),
               "missing": sum(v["missing"] for v in classes.values()), "classes": classes}
    print(json.dumps(summary), flush=True)
    audit = {"selected": [r["sha256"] for r in extra],
             "index_sha256": hashlib.sha256((DATA / "linked_photos.json").read_bytes()).hexdigest()}
    if "--apply" in sys.argv:
        write(MANIFEST, rows)
    write(DATA / "coverage.json", summary)
    write(DATA / "linked_audit.json", audit)
    if "--require-target" in sys.argv and summary["missing"]:
        raise SystemExit("Training set incomplete")


if __name__ == "__main__":
    main()
