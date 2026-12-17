"""Search Openverse for openly licensed, class-specific bakery photographs.

This first pass records candidates only. It does not download or label images:
each candidate must be visually reviewed before it enters the training dataset.
"""
from collections import defaultdict
import json
from pathlib import Path
import re
import time
from urllib.parse import urlencode
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "dataset" / "openverse_candidates.json"
API = "https://api.openverse.org/v1/images/"
USER_AGENT = "TerraIDe-Bakery-Dataset/1.1 (https://github.com/Sorenly0/TerraIDe)"

SEARCHES = {
    "saika": [
        "сайка", "saika", "sajka", "saika bread", "saika bun", "сайка хлеб",
    ],
    "kalach": [
        "калач", "kalach", "murom kalach", "kolacz bread", "kolach bread",
        "russian bread ring",
    ],
}
BREAD_MARKERS = (
    "bread", "bakery", "baked", "loaf", "bun", "roll", "bread roll",
    "хлеб", "бул", "выпеч", "калач", "kalach", "saika", "сайк",
)
FISH_MARKERS = (
    "fish", "cod", "arctic", "seafood", "рыба", "треска",
)
NON_FOOD_KALACH_MARKERS = (
    "monument", "statue", "sculpture", "souvenir", "museum", "painting",
    "stamp", "coat of arms", "city", "town", "sign", "logo", "памятник",
    "скульптур", "сувенир", "герб", "город", "карта", "музей",
)


def clean(value):
    return re.sub(r"\\s+", " ", str(value or "")).strip().casefold()


def fetch(query, page=1):
    params = urlencode({
        "q": query,
        "license": "cc0,by,by-sa,pdm",
        "license_type": "commercial",
        "page": str(page),
        "page_size": "20",
        "filter_dead": "true",
        "mature": "false",
    })
    request = Request(API + "?" + params, headers={"User-Agent": USER_AGENT})
    with urlopen(request, timeout=40) as response:
        return json.loads(response.read().decode("utf-8"))


def inspect_candidate(class_id, item):
    title = clean(item.get("title"))
    tags = [clean(tag.get("name")) for tag in item.get("tags", [])]
    searchable = " ".join([title, *tags])
    if class_id == "saika":
        exact = any(term in title for term in ("сайка", "saika", "sajka"))
        exact = exact or any(term in tag for tag in tags for term in ("сайка", "saika", "sajka"))
        if not exact:
            return False, "no exact saika name in title or tags"
        if any(term in searchable for term in FISH_MARKERS):
            return False, "possible fish / Arctic cod homonym"
        if not any(term in searchable for term in BREAD_MARKERS):
            return False, "no bread evidence in title or tags"
        return True, "exact saika name plus bread evidence"
    exact = "калач" in title or "kalach" in title
    exact = exact or any("калач" in tag or "kalach" in tag for tag in tags)
    if not exact:
        return False, "no exact kalach name in title or tags"
    if any(term in searchable for term in NON_FOOD_KALACH_MARKERS):
        return False, "likely monument, artwork, city, souvenir or sign"
    if not any(term in searchable for term in BREAD_MARKERS):
        return False, "no bread evidence in title or tags"
    return True, "exact kalach name plus bread evidence"


def main():
    report = {
        "source": "Openverse API",
        "license_filter": "license_type=commercial (commercial-use compatible CC / public-domain results)",
        "policy": "Candidates only; no image is imported until title/tags, license and actual image are reviewed.",
        "queries": {},
        "candidates": {"saika": [], "kalach": []},
        "rejected": {"saika": [], "kalach": []},
        "errors": [],
    }
    seen = defaultdict(set)
    for class_id, queries in SEARCHES.items():
        for query in queries:
            try:
                data = fetch(query)
                results = data.get("results", [])
                report["queries"][f"{class_id}:{query}"] = {
                    "result_count": data.get("result_count", 0),
                    "returned": len(results),
                }
                for item in results:
                    item_id = str(item.get("id") or "")
                    if not item_id or item_id in seen[class_id]:
                        continue
                    seen[class_id].add(item_id)
                    accepted, reason = inspect_candidate(class_id, item)
                    record = {
                        "id": item_id,
                        "title": item.get("title"),
                        "creator": item.get("creator"),
                        "provider": item.get("provider"),
                        "source": item.get("source"),
                        "url": item.get("url"),
                        "thumbnail": item.get("thumbnail"),
                        "landing_url": item.get("foreign_landing_url"),
                        "license": item.get("license"),
                        "license_version": item.get("license_version"),
                        "license_url": item.get("license_url"),
                        "attribution": item.get("attribution"),
                        "width": item.get("width"),
                        "height": item.get("height"),
                        "tags": [tag.get("name") for tag in item.get("tags", [])],
                        "matched_reason": reason,
                    }
                    report["candidates" if accepted else "rejected"][class_id].append(record)
                time.sleep(1.2)
            except Exception as exc:
                report["errors"].append({"class": class_id, "query": query, "error": str(exc)})
                time.sleep(2)
    for class_id in SEARCHES:
        report["candidates"][class_id].sort(
            key=lambda item: (item.get("source") or "", item.get("title") or "")
        )
    OUTPUT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\\n", encoding="utf-8")
    print(json.dumps({
        "queries": report["queries"],
        "candidate_counts": {key: len(value) for key, value in report["candidates"].items()},
        "rejected_counts": {key: len(value) for key, value in report["rejected"].items()},
        "errors": report["errors"],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
