"""Find new licensed review candidates, without assigning training labels."""
import hashlib
import json
import re
import time
from collections import Counter
from urllib.parse import urlsplit
from pathlib import Path

from search_openverse_candidates import fetch
from download_commons_dataset import ROOT, prepare_image, average_hash, existing_hashes, request_bytes

QUERIES = {
    "saika": ["сайки хлеб", "сайка булочка"],
    "borodinsky": ["borodinsky bread", "бородинский хлеб"],
    "darnitsky": ["darnitsky bread", "дарницкий хлеб"],
    "karavay": ["korovai", "коровай", "каравай"],
    "sushka": ["сушки хлеб", "sushki"],
    "toast": ["shokupan", "pullman loaf", "sandwich bread"],
    "kalach": ["kalach bread", "калач хлеб"],
    "bublik": ["бублики", "bubliki"],
    "poppy": ["poppy seed buns", "mohnschnecke"],
    "plushka": ["плюшки", "plyushka"],
    "pita": ["pita bread", "pitta bread"],
    "lavash": ["lavash bread", "лаваш"],
    "brioche": ["brioche loaf", "brioche buns"],
    "croissant": ["butter croissants"],
    "baguette": ["french baguettes"],
}
BAD = re.compile("sandwich with|burger|stuffed|chicken|kebab|fish|рыба|building|sculpture|statue|monument|portrait|preparation|unbaked|raw dough", re.I)


def main():
    dataset = ROOT / "dataset"
    rows = json.loads((dataset / "manifest.json").read_text(encoding="utf-8"))
    counts = Counter(r["category"] for r in rows if r.get("image") and r["split"] in ("train", "train_extra", "weak_train") and not r.get("audit_duplicate"))
    for r in rows:
        if r["id"] in accepted and r["split"] == "pending_review":
            counts[r["category"]] += 1
    hashes = existing_hashes()
    seen = {r["source"] for r in rows}
    seen.update(r["title"].casefold() for r in rows)
    out = dataset / "open_review"
    out.mkdir(exist_ok=True)
    records = []
    for key, queries in QUERIES.items():
        limit = min(30, 2 * max(0, 50 - counts[key]))
        if not limit:
            continue
        creators = set()
        for query in queries:
            if len(creators) >= limit:
                break
            time.sleep(1.3)
            try:
                results = fetch(query).get("results", [])
            except Exception as error:
                print(query, str(error), flush=True)
                continue
            for item in results:
                title = item.get("title") or ""
                page = item.get("foreign_landing_url")
                author = item.get("creator")
                url = item.get("url") or ""
                host = urlsplit(url).hostname or ""
                if (not title or not page or not author or author in creators or page in seen
                        or title.casefold() in seen or BAD.search(title)
                        or item.get("license") not in {"cc0", "pdm", "by", "by-sa"}
                        or not item.get("license_url") or not url.startswith("https://")
                        or not (host.endswith(".staticflickr.com") or host == "upload.wikimedia.org")):
                    continue
                try:
                    photo, jpeg = prepare_image(request_bytes(url))
                except Exception:
                    continue
                fingerprint = average_hash(photo)
                if any((fingerprint ^ h).bit_count() <= 3 for h in hashes):
                    continue
                identifier = "ov_" + hashlib.sha256(jpeg).hexdigest()[:20]
                (out / (identifier + ".jpg")).write_bytes(jpeg)
                hashes.append(fingerprint)
                creators.add(author)
                seen.update([page, title.casefold()])
                records.append(dict(id=identifier, title=title, category=key, source=page, author=author,
                                    license=item["license"], license_url=item["license_url"], image_source_url=url,
                                    attribution=item.get("attribution"), split="pending_review",
                                    image="dataset/open_review/" + identifier + ".jpg"))
                if len(creators) >= limit:
                    break
        print(key, len(creators), flush=True)
        (out / "index.json").write_text(json.dumps(records, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")


if __name__ == "__main__":
    accepted = set(json.loads((ROOT / "dataset/review_529.json").read_text(encoding="utf-8"))["accept"])
    main()
