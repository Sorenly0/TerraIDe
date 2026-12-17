"""Find new licensed review candidates, without assigning training labels."""
import hashlib
import json
import re
import time
from urllib.parse import urlsplit
from pathlib import Path

from search_openverse_candidates import fetch
from download_commons_dataset import ROOT, prepare_image, average_hash, existing_hashes, request_bytes

QUERIES = {
    "focaccia": ["focaccia rosemary", "homemade focaccia", "focaccia genovese"],
    "pretzel": ["laugenbrezel", "soft pretzels", "brezeln"],
    "donut": ["glazed donuts", "glazed doughnut", "donuts"],
    "baguette": ["baguettes", "baguette de pain"],
    "brioche": ["brioche parisienne", "brioche tressée", "brioche"],
    "croissant": ["croissants", "croissant au beurre", "croissant"],
    "pirozhok": ["piroshki", "пирожки", "pirozhki"],
    "plushka": ["плюшка московская", "plushka buns"],
    "baton": ["батон нарезной", "батон хлеба", "батон хлеб"],
    "saika": ["сайки булочки", "сайка хлеб", "saika bread"],
    "borodinsky": ["borodino bread", "бородинский", "borodinsky"],
    "darnitsky": ["darnitskiy", "дарницкий", "darnitsky"],
    "karavay": ["korowaj", "каравай хлеб", "весільний коровай", "karavai bread"],
    "sushka": ["сушки чай", "сушки баранки", "sushki bread"],
    "toast": ["pain de mie", "食パン", "white bread loaf", "sliced bread"],
    "kalach": ["калачи хлеб", "kalach russian", "калач муромский"],
    "bublik": ["бублик", "bublik", "plain bagels"],
    "poppy": ["poppy seed bun", "mohnbrötchen", "poppy seed rolls"],
    "pita": ["pita loaves", "homemade pita", "pita breads", "khubz"],
    "lavash": ["lavash", "լավաշ", "lavaş ekmeği"],
}
BAD = re.compile("sandwich with|burger|stuffed|chicken|kebab|fish|рыба|building|sculpture|statue|monument|portrait|preparation|unbaked|raw dough", re.I)


def main():
    dataset = ROOT / "dataset"
    rows = json.loads((dataset / "manifest.json").read_text(encoding="utf-8"))
    coverage = json.loads((dataset / "coverage.json").read_text(encoding="utf-8"))
    counts = {k: v["photos"] for k, v in coverage["classes"].items()}
    hashes = existing_hashes()
    seen = {r.get("source") for r in rows}
    seen.update(r.get("title","").casefold() for r in rows)
    out = dataset / "open_candidates"
    out.mkdir(exist_ok=True)
    records = []
    for key, queries in QUERIES.items():
        limit = min(26, 4 * max(0, 50 - counts[key]))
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
                                    image="dataset/open_candidates/" + identifier + ".jpg"))
                if len(creators) >= limit:
                    break
        print(key, len(creators), flush=True)
        (out / "index.json").write_text(json.dumps(records, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")


if __name__ == "__main__":
    main()
