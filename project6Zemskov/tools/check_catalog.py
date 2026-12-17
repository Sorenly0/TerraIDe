"""Measure actual decisions on frozen holdouts and independent outside images."""
import hashlib
import json
import sys
from collections import Counter
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import URLError
from concurrent.futures import ThreadPoolExecutor

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app import BUILD_ID
from audit_all_photos import group as source_group
from classifier import Classifier, CHECKPOINTS, ROOT, MODELS, MAX_BYTES, decode_image


def apple(case):
    path = ROOT / "dataset" / "apple_tests" / (case["id"] + ".jpg")
    if path.exists():
        return path.read_bytes()
    url = case["image_url"]
    if not url.startswith("https://upload.wikimedia.org/wikipedia/commons/"):
        raise ValueError(url)
    thumb = url.replace("/commons/", "/commons/thumb/") + "/960px-" + url.rsplit("/", 1)[-1]
    for source in (url, thumb):
        try:
            req = Request(source, headers={"User-Agent": "TerraIDeBakery/1.0 (https://github.com/Sorenly0/TerraIDe)"})
            with urlopen(req, timeout=25) as response:
                raw = response.read(MAX_BYTES + 1)
            photo, _ = decode_image(raw)
            if "--cache-apples" in sys.argv:
                path.parent.mkdir(exist_ok=True)
                photo.thumbnail((800, 800))
                photo.save(path, quality=94)
                return path.read_bytes()
            return raw
        except (URLError, OSError, ValueError):
            if source == thumb:
                raise


def main():
    rows = json.loads((ROOT / "dataset/manifest.json").read_text(encoding="utf-8"))
    tests = [r for r in rows if r.get("image") and r["split"] in ("test", "new_test", "outside_test")]
    extra = json.loads((ROOT / "dataset/outside_holdout.json").read_text(encoding="utf-8"))
    used = {r["id"] for r in rows}
    for r in extra:
        digest = hashlib.sha256((ROOT / r["image"]).read_bytes()).hexdigest()
        if (r["id"] in used or r["id"] != "ov_" + digest[:20] or
                r["category"] != "outside" or r["split"] != "outside_test"):
            raise ValueError("Invalid outside holdout " + r["id"])
        used.add(r["id"])
        tests.append(r)
    apples = json.loads((ROOT / "dataset/apple_tests.json").read_text(encoding="utf-8"))["cases"]
    model = Classifier()
    if model.photo_support is None:
        raise SystemExit("Missing source groups in reference bank")
    held_out = {(row["category"], source_group(row)) for row in tests}
    if held_out.intersection(map(tuple, model.photo_support.groups)):
        raise SystemExit("A test source is being used for photo voting")
    report = {"app_version": BUILD_ID,
              "references_sha256": hashlib.sha256((MODELS / "shared/outside_references.npz").read_bytes()).hexdigest(),
              "weights": hashlib.sha256((MODELS / "03_trained/weights.npz").read_bytes()).hexdigest(),
              "results": [], "unavailable": []}
    counts = {s: Counter(total=0, known_correct=0, rejected=0, wrong_known=0, uncertain=0)
              for s in ("test", "new_test", "outside_test", "apple")}
    failures = []
    def check(row, data):
        photo, _ = decode_image(data)
        split = row["split"]
        negative = row["category"] == "outside"
        for mode in CHECKPOINTS if negative else ["trained"]:
            result = model.predict(photo, mode)
            status = result["status"]
            best = result["ranking"][0]["id"] if result["ranking"] else None
            if negative and (status != "outside" or best or result["label_text"] or result["review_pair"]):
                failures.append((row["id"], mode, status, best))
            report["results"].append({"id": row["id"], "split": split, "target": row["category"],
                                      "mode": mode, "status": status, "first": best, "outside": result["outside"]})
            if mode == "trained":
                group = counts[split]
                group["total"] += 1
                group["known_correct"] += int(status == "known" and best == row["category"])
                group["wrong_known"] += int(status == "known" and best != row["category"])
                group["uncertain"] += int(status == "uncertain")
                group["rejected"] += int(status == "outside")
    with ThreadPoolExecutor(max_workers=2) as pool:
        downloads = [(case, pool.submit(apple, case)) for case in apples]
        for row in tests:
            check(row, (ROOT / row["image"]).read_bytes())
        for case, future in downloads:
            try:
                raw = future.result()
                decode_image(raw)
            except (URLError, OSError, ValueError) as exc:
                report["unavailable"].append(case["id"])
                print("Unavailable:", case["id"], str(exc))
                continue
            check(dict(case, split="apple", category="outside"), raw)
    report["summary"] = counts
    print(json.dumps(counts), "Failures:", failures, flush=True)
    (MODELS / "reports/catalog_check.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    if failures or report["unavailable"] or counts["apple"]["total"] < 5 or counts["outside_test"]["total"] < 40:
        raise SystemExit("Outside rejection or coverage failed")
    for split, size, minimum, limit, errors in [("test", 24, 20, 1, 0), ("new_test", 50, 41, 0, 2)]:
        if (counts[split]["total"] != size or counts[split]["wrong_known"] > errors
                or counts[split]["known_correct"] < minimum or counts[split]["rejected"] > limit):
            raise SystemExit("Known-class regression: " + split)

    if "--compare" in sys.argv:
        prior = json.loads(Path(sys.argv[sys.argv.index("--compare") + 1]).read_text(encoding="utf-8"))
        def decisions(data):
            return {r["id"]: r for r in data["results"] if r["mode"] == "trained"}
        def performance(summary):
            return (sum(summary[k]["known_correct"] for k in ("test", "new_test")),
                    -sum(summary[k]["wrong_known"] for k in ("test", "new_test")))
        if performance(counts) <= performance(prior["summary"]):
            raise SystemExit("No improvement in confirmed decisions")
        current = decisions(report)
        for key, old in decisions(prior).items():
            new = current[key]
            if ((old["status"] == "known" and old["first"] == old["target"] and
                 (new["status"] != "known" or new["first"] != new["target"])) or
                (old["status"] != "known" and new["status"] == "known" and new["first"] != new["target"]) or
                (old["status"] != "outside" and new["status"] == "outside")):
                raise SystemExit("Catalog regression: " + key)


if __name__ == "__main__":
    main()
