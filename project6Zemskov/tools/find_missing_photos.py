"""Find new licensed review candidates, without assigning training labels."""
import argparse
import hashlib
import json
import re
import time
from urllib.parse import urlsplit
from PIL import Image

from search_openverse_candidates import fetch
from download_commons_dataset import ROOT, prepare_image, average_hash, existing_hashes, request_bytes

QUERIES = {
    "croissant": ["butter croissant", "croissants au beurre", "croissant pur beurre", "fresh croissants", "croissants maison"],
    "plushka": ["плюшки", "плюшка", "plushki", "plushka", "heart shaped buns", "sugar heart buns"],
    "baton": ["нарезной", "батоны", "батон белый", "батон", "baton bread", "батон нарізний"],
    "saika": ["сайки", "сайка булка", "сайка московская", "saiki buns", "булка сайка"],
    "borodinsky": ["бородинский хлеб", "бородинський хліб", "borodinsky bread", "borodinski bread", "borodinskij", "borodinsky rye", "borodinskiy bread"],
    "darnitsky": ["дарницкий хлеб", "дарницький хліб", "darnitsky bread", "darnitskiy bread", "darnitski bread", "дарницкого хлеба"],
    "kalach": ["калачи", "калач хлеб", "коломенский калач", "калачі", "moscow kalach", "kalach bread", "калач"],
    "sushka": ["сушки", "сухарики сушки", "сушка хлеб", "сушки мак", "баранки", "sushki", "sushky", "baranki"],
    "karavay": ["коровай", "каравай", "korovai", "korovay", "karavai", "karavay", "wedding bread"],
    "poppy": ["маковые булочки", "булочка с маком", "poppy seed roll", "poppyseed rolls", "mohnschnecke", "makowiec", "mohnstrudel"],
    "bublik": ["бублики", "бублики хлеб", "bublyky", "sesame bagel", "bagels sesame", "homemade bagels", "fresh bagels", "bagel baking", "bagels"],
    "toast": ["sandwich bread", "white bread", "sliced bread", "pain de mie", "shokupan", "milk bread loaf", "sandwich loaf", "sliced white bread", "toastbrot", "sliced loaf", "white sandwich bread"],
    "pita": ["pita bread", "homemade pita", "pitta bread", "pita pocket", "arabic bread", "خبز عربي", "pitas", "pita brot", "פיתות", "pita bread oven", "pita"],
    "lavash": ["lavash", "лаваш", "армянский лаваш", "lavash bread", "armenian lavash", "lavash armenia", "lavaş", "լավաշի", "لواش", "yufka ekmek"],
}
BAD = re.compile("salmon|lox|sandwich with|bagel shop|bagel store|cheesecake|cream cheese|garlic bread|pizza|soup|salad|peanut butter|salami|creamcheese|breakfast|bridge|мост|монастыр|музей|собор|памятник|футбол|фестиваль спорта|battle|palace|church|tower|город|река |river|улица|landscape|burger|stuffed|chicken|kebab|fish|рыба|building|sculpture|statue|monument|portrait|preparation|unbaked|raw dough", re.I)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classes", nargs="+", choices=list(QUERIES), default=["bublik", "toast", "pita", "lavash"])
    parser.add_argument("--page", type=int, default=2)
    args = parser.parse_args()
    if args.page < 1:
        parser.error("--page must be positive")
    dataset = ROOT / "dataset"
    rows = json.loads((dataset / "manifest.json").read_text(encoding="utf-8"))
    rows += json.loads((dataset / "outside_holdout.json").read_text(encoding="utf-8"))
    coverage = json.loads((dataset / "coverage.json").read_text(encoding="utf-8"))
    counts = {k: v["photos"] for k, v in coverage["classes"].items()}
    hashes = existing_hashes()
    for path in (dataset / "open_review").glob("*.jpg"):
        with Image.open(path) as photo:
            hashes.append(average_hash(photo))
    seen = {r.get("source") for r in rows}
    seen.update(r.get("title","").casefold() for r in rows)
    out = dataset / "open_candidates"
    out.mkdir(exist_ok=True)
    records = []
    for key, queries in QUERIES.items():
        if args.classes and key not in args.classes:
            continue
        limit = min(48, 6 * max(0, 50 - counts[key]))
        if not limit:
            continue
        creators = set()
        for query in queries:
            if len(creators) >= limit:
                break
            time.sleep(1.6)
            try:
                results = fetch(query, page=args.page).get("results", [])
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
