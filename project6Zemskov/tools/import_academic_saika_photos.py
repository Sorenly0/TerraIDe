"""Import carefully selected saika photos for a private classroom demo.

Only finished bread photographs are included; dough preparation steps are excluded.
Source pages and authors are retained. Non-open-license images remain marked as
rights-unverified and are intended only for the private, non-commercial class demo.
"""
from collections import Counter
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from PIL import Image, ImageOps, UnidentifiedImageError

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST_PATH = DATASET / "manifest.json"
REPORT_PATH = DATASET / "private_classroom_sources.json"
PHOTOS = DATASET / "photos" / "saika"
USER_AGENT = "Mozilla/5.0 (compatible; TerraIDe-Bakery-Dataset/1.1)"
MAX_BYTES = 24 * 1024 * 1024
MAX_EDGE = 640

SOURCES = [
    {
        "id": "web_saika_golosilovskaya_main",
        "title": "Сайка Голосиловская — готовый хлеб",
        "url": "https://hlebopechka.ru/forum/result-photo/409927.webp",
        "page": "https://hlebopechka.ru/a/index.php?topic=409927.0",
        "author": "notglass",
        "group": "hlebopechka-golosilovskaya-notglass",
        "note": "Main finished loaf photo from a recipe explicitly titled Сайка Голосиловская.",
    },
    {
        "id": "web_saika_golosilovskaya_close",
        "title": "Сайка Голосиловская — крупный план",
        "url": "https://hlebopechka.ru/gallery/albums/userpics/60758/9464.jpg",
        "page": "https://hlebopechka.ru/a/index.php?topic=409927.0",
        "author": "notglass",
        "group": "hlebopechka-golosilovskaya-notglass",
        "note": "Close-up of the finished loaf from the same named recipe.",
    },
    {
        "id": "web_saika_golosilovskaya_cut",
        "title": "Сайка Голосиловская — мякиш",
        "url": "https://hlebopechka.ru/gallery/albums/userpics/60758/9467.jpg",
        "page": "https://hlebopechka.ru/a/index.php?topic=409927.0",
        "author": "notglass",
        "group": "hlebopechka-golosilovskaya-notglass",
        "note": "Cut view showing the crumb of the finished saika.",
    },
    {
        "id": "web_saika_milk_sesame_main",
        "title": "Сайки молочные с кунжутом",
        "url": "https://hlebopechka.ru/forum/result-photo/390796.webp",
        "page": "https://hlebopechka.ru/a/index.php?topic=390796.0",
        "author": "Sonadora",
        "group": "hlebopechka-milk-sesame-sonadora",
        "note": "Finished loaf from a recipe explicitly titled Сайки молочные с кунжутом.",
    },
    {
        "id": "web_saika_milk_sesame_slice1",
        "title": "Сайки молочные с кунжутом — разрез",
        "url": "https://hlebopechka.ru/gallery/albums/userpics/37222/saika2.jpg",
        "page": "https://hlebopechka.ru/a/index.php?topic=390796.0",
        "author": "Sonadora",
        "group": "hlebopechka-milk-sesame-sonadora",
        "note": "Cut view of the finished milk saika from the same recipe.",
    },
    {
        "id": "web_saika_milk_sesame_slice2",
        "title": "Сайки молочные с кунжутом — мякиш",
        "url": "https://hlebopechka.ru/gallery/albums/userpics/37222/saika3.jpg",
        "page": "https://hlebopechka.ru/a/index.php?topic=390796.0",
        "author": "Sonadora",
        "group": "hlebopechka-milk-sesame-sonadora",
        "note": "Another crumb view from the same explicitly named recipe.",
    },
    {
        "id": "web_saika_moscow_baked",
        "title": "Сайка Московская — готовые булочки",
        "url": "https://hlebopechka.ru/gallery/albums/userpics/90696/IMG_20151223_131138.jpg",
        "page": "https://hlebopechka.ru/a/index.php?topic=439336.0",
        "author": "Тришка",
        "group": "hlebopechka-moscow-saika-trishka",
        "note": "Finished baked buns from a recipe explicitly titled Сайка Московская.",
    },
    {
        "id": "web_saika_moscow_cut",
        "title": "Сайка Московская — готовая выпечка на тарелке",
        "url": "https://hlebopechka.ru/gallery/albums/userpics/90696/IMG_20151223_132037.jpg",
        "page": "https://hlebopechka.ru/a/index.php?topic=439336.0",
        "author": "Тришка",
        "group": "hlebopechka-moscow-saika-trishka",
        "note": "Finished Moscow saika from the same named recipe, shown on a plate.",
    },
    {
        "id": "web_saika_povar_galina",
        "title": "Хлеб Сайка",
        "url": "https://img.povar.ru/main-micro/49/1c/90/00/hleb_quotsaikaquot-577078.jpg",
        "page": "https://povar.ru/recipes/hleb_saika-75283.html",
        "author": "Galina.budanova",
        "group": "povar-galina-budanova-saika",
        "note": "Finished elongated oval buns from a recipe explicitly titled Хлеб Сайка.",
    },
    {
        "id": "web_saika_danilov_factory",
        "title": "Сайка 450 г",
        "url": "https://danilovhleb.ru/images/hlebbul/sajka-450-gr.jpg",
        "page": "https://danilovhleb.ru/xlebobulochnyie-izdeliya/",
        "author": "Даниловский хлебозавод",
        "group": "danilov-bakery",
        "note": "Manufacturer catalogue image listed as Сайка 450 гр.",
    },
    {
        "id": "web_saika_novkolos",
        "title": "Булка Сайка",
        "url": "https://novkolos.ru/wp-content/uploads/2018/12/%D0%91%D1%83%D0%BB%D0%BA%D0%B0-%D0%A1%D0%B0%D0%B9%D0%BA%D0%B0-600x400.jpg",
        "page": "https://novkolos.ru/product/%D1%85%D0%BB%D0%B5%D0%B1%D0%BD%D0%B0%D1%8F-%D0%BF%D1%80%D0%BE%D0%B4%D1%83%D0%BA%D1%86%D0%B8%D1%8F/%D0%B1%D1%83%D0%BB%D0%BA%D0%B0-%D1%81%D0%B0%D0%B9%D0%BA%D0%B0/",
        "author": "ООО Новый Колос",
        "group": "novkolos-bakery",
        "note": "Manufacturer product page names the item Булка Сайка.",
    },
    {
        "id": "web_saika_100foto",
        "title": "Сайка хлеб",
        "url": "https://100foto.club/uploads/posts/2022-08/1659494245_1-100foto-club-p-saika-khleb-1.png",
        "page": "https://100foto.club/21559-sajka-hleb.html",
        "author": "100foto.club (individual photographer not listed on the page)",
        "group": "100foto-saika",
        "note": "Image page labels the bread as сайка хлеб.",
    },
    {
        "id": "web_saika_perekrestok_cut",
        "title": "Из пекарни: Сайка с изюмом, 70 г",
        "url": "https://tsx.x5static.net/i/800x800-fit/xdelivery/files/e2/1c/a7654cb5931ea407c6b2d3310c2b.jpg",
        "page": "https://www.perekrestok.ru/cat/196/p/iz-pekarni-sajka-s-izumom-70g-78035707",
        "author": "Пекарня Перекрёсток",
        "group": "perekrestok-bakery-saika-raisins",
        "note": "Retail bakery product explicitly named Сайка с изюмом; cut side shows crumb.",
    },
    {
        "id": "web_saika_zelenodolsk",
        "title": "Сайка 0,2 кг",
        "url": "https://zelenodolskhleb.ru/thumb/2/Xp0k0ECQMZ9GYXWrqEIgew/r/d/sajka.jpg",
        "page": "https://zelenodolskhleb.ru/hlebobulochnye-izdeliya-1",
        "author": "Зеленодольский хлебозавод",
        "group": "zelenodolsk-bakery",
        "note": "Manufacturer catalogue lists the product as Сайка, 0.2 kg.",
    },
]

RIGHTS_NOTE = (
    "Copyright remains with the respective publisher or uploader. Included only in the "
    "user's private, non-commercial classroom demonstration; no public redistribution."
)


def fetch(url, referer):
    headers = {
        "User-Agent": USER_AGENT,
        "Referer": referer,
        "Accept": "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
    }
    request = Request(url, headers=headers)
    for attempt in range(4):
        try:
            with urlopen(request, timeout=40) as response:
                data = response.read(MAX_BYTES + 1)
            if len(data) > MAX_BYTES:
                raise ValueError("image exceeds 24 MB")
            return data
        except HTTPError as exc:
            if exc.code not in (403, 408, 429, 500, 502, 503, 504) or attempt == 3:
                raise
            time.sleep(2 + attempt * 2)


def prepare(data):
    with Image.open(BytesIO(data)) as opened:
        image = ImageOps.exif_transpose(opened).convert("RGB")
        if min(image.size) < 180:
            raise ValueError(f"image too small: {image.size}")
        if image.width * image.height > 80_000_000:
            raise ValueError("image resolution exceeds 80 megapixels")
        original_size = image.size
        image.thumbnail((MAX_EDGE, MAX_EDGE), Image.Resampling.LANCZOS)
        output = BytesIO()
        image.save(output, format="JPEG", quality=91, optimize=True)
        return output.getvalue(), original_size


def main():
    rows = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    existing = {row["id"] for row in rows}
    PHOTOS.mkdir(parents=True, exist_ok=True)
    report = {
        "purpose": "Private, non-commercial classroom demonstration only.",
        "rights_note": RIGHTS_NOTE,
        "sources": [],
        "summary": {},
    }
    added = []
    failures = []
    seen_hashes = set()

    for source in SOURCES:
        record = dict(source)
        record["rights_status"] = "Rights not verified; private classroom demo only"
        record["rights_note"] = RIGHTS_NOTE
        record["image_path"] = None
        if source["id"] in existing:
            record["status"] = "already present"
            report["sources"].append(record)
            continue
        try:
            raw = fetch(source["url"], source["page"])
            digest = sha256(raw).hexdigest()
            if digest in seen_hashes:
                raise ValueError("duplicate image bytes within this import batch")
            seen_hashes.add(digest)
            jpeg, dimensions = prepare(raw)
            relative = f"dataset/photos/saika/{source['id']}.jpg"
            output = ROOT / relative
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_bytes(jpeg)
            row = {
                "id": source["id"],
                "category": "saika",
                "title": source["title"],
                "source": source["page"],
                "image_source_url": source["url"],
                "author": source["author"],
                "group": source["group"],
                "license": "Rights not verified; private non-commercial classroom demo only",
                "license_url": source["page"],
                "rights_note": RIGHTS_NOTE,
                "source_note": source["note"],
                "image": relative,
                "split": "train_extra",
            }
            rows.append(row)
            added.append(row)
            record["image_path"] = relative
            record["original_dimensions"] = list(dimensions)
            record["status"] = "downloaded and visually pre-reviewed"
        except Exception as exc:
            record["status"] = "download failed"
            record["error"] = str(exc)
            failures.append({"id": source["id"], "error": str(exc)})
        report["sources"].append(record)
        time.sleep(0.4)

    if len(added) < 8:
        raise RuntimeError(
            f"Only {len(added)} saika images downloaded; at least 8 are required. "
            f"Failures: {json.dumps(failures, ensure_ascii=False)}"
        )

    MANIFEST_PATH.write_text(
        json.dumps(rows, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    report["summary"] = {
        "attempted": len(SOURCES),
        "added": len(added),
        "failed": len(failures),
        "saika_training_photos_including_existing": sum(
            1 for row in rows
            if row.get("category") == "saika"
            and bool(row.get("image"))
            and row.get("split") in ("train", "train_extra")
        ),
        "added_ids": [row["id"] for row in added],
        "failures": failures,
    }
    REPORT_PATH.write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(json.dumps(report["summary"], ensure_ascii=False))


if __name__ == "__main__":
    main()
