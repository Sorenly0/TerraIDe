"""Import exact Moscow/Russian kalach photos for a private classroom demo."""
from collections import Counter
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST_PATH = DATASET / "manifest.json"
REPORT_PATH = DATASET / "private_classroom_sources.json"
PHOTOS = DATASET / "photos" / "kalach"
USER_AGENT = "Mozilla/5.0 (compatible; TerraIDe-Bakery-Dataset/1.1)"
MAX_BYTES = 24 * 1024 * 1024
MAX_EDGE = 640

SOURCES = [
    {
        "id": "web_kalach_gastronom_moscow_32997",
        "title": "Московский калач — готовый хлеб",
        "url": "https://images.gastronom.ru/pJRoFjC2-3IVFVEF3cJCBnsFOVR9gkW5DBsvjdNd1SQ/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzIxMTE3MWIxLTU3YjYtNDBkZi04NjI4LTFmMWY3M2ZiYmVlMy5qcGc.webp",
        "page": "https://www.gastronom.ru/recipe/32997/kalach-moskovskij",
        "author": "ООО «Издательский дом «Гастроном» / Е. и С. Моргуновы",
        "group": "gastronom-moscow-kalach-32997",
        "note": "Recipe page explicitly identifies Moscow kalach; photo shows ring loaves and open crumb.",
    },
    {
        "id": "web_kalach_hlebopechka_150387",
        "title": "Калач московский по старинному рецепту",
        "url": "https://hlebopechka.ru/forum/result-photo/150387.webp",
        "page": "https://hlebopechka.ru/a/index.php?topic=150387.0",
        "author": "Omela",
        "group": "hlebopechka-omela-moscow-kalach",
        "note": "Finished Moscow kalach with its characteristic ring and handle from a named recipe.",
    },
    {
        "id": "web_kalach_tvc",
        "title": "Калач — готовая выпечка",
        "url": "https://cdn.tvc.ru/pictures/mood/bw/113/481.jpg",
        "page": "https://nastroenie.tv/episode/276320",
        "author": "ТВ Центр",
        "group": "tvc-kalach-feature",
        "note": "Editorial page labels the product as Калач; photo shows several ring-shaped kalachi.",
    },
    {
        "id": "web_kalach_es911_basket",
        "title": "Русский калач с ручкой — корзина",
        "url": "https://d1nizz91i54auc.cloudfront.net/_service/54321/display/img_version/7888137/t/1674860781/img_name/8321_54321_190ab60578.jpg",
        "page": "https://www.es911.ru/katalogi/fan-catering/eda/article/1657021",
        "author": "Источник страницы ES911; индивидуальный фотограф не указан",
        "group": "es911-kalach-catering",
        "note": "Page identifies Russian kalach with handle; image shows a basket of traditional ring-shaped loaves.",
    },
    {
        "id": "web_kalach_moscowtimes",
        "title": "Калач — традиционный русский хлеб",
        "url": "https://static.themoscowtimes.com/image/article_1360/b2/top.jpeg",
        "page": "https://www.themoscowtimes.com/2023/10/14/russian-fast-food-circa-1382-a82767",
        "author": "The Moscow Times / author credit on article page",
        "group": "moscowtimes-russian-fast-food-kalach",
        "note": "Article about historical Russian street food; photo depicts the traditional kalach with handle.",
    },
    {
        "id": "web_kalach_dabudetxleb",
        "title": "Московские калачи — готовая выпечка",
        "url": "https://dabudetxleb.ru/uploads/s/l/e/q/leqchexqpaxs/img/full_8uwWgyTE.jpg",
        "page": "https://dabudetxleb.ru/moscow_kalach",
        "author": "Dabudetxleb.ru (author listed on source page)",
        "group": "dabudetxleb-moscow-kalach",
        "note": "Recipe page explicitly titled Московский калач; photo shows several finished ring-shaped loaves and crumb.",
    },
    {
        "id": "web_kalach_pikabu",
        "title": "Калач — традиционные хлебные кольца",
        "url": "https://cs13.pikabu.ru/post_img/big/2023/07/20/6/1689842427163760805.png",
        "page": "https://pikabu.ru/story/a_vyi_kogdanibud_eli_kalach_10481961",
        "author": "Автор публикации на Pikabu",
        "group": "pikabu-kalach-10481961",
        "note": "User post about kalach; image shows several finished ring-shaped loaves.",
    },
    {
        "id": "web_kalach_rambler_eda",
        "title": "Калачи — традиционная русская выпечка",
        "url": "https://s1.eda.ru/StaticContent/Photos/4/8e/48ec6d736fe9426386e42d9a295a4056.jpg",
        "page": "https://eda.rambler.ru/media/vsjudu-zhizn/ot-kalacha-k-toponimu-istoriya-kalashnogo-pereulka",
        "author": "Фото: источник указан в публикации Rambler/Еда",
        "group": "rambler-eda-kalach-feature",
        "note": "Editorial page about kalach; image depicts traditional ring-shaped kalachi with handles.",
    },
]

RIGHTS_NOTE = (
    "Copyright remains with the respective publisher or uploader. Included only in the "
    "user's private, non-commercial classroom demonstration; no public redistribution."
)


def fetch(url, referer):
    request = Request(url, headers={
        "User-Agent": USER_AGENT,
        "Referer": referer,
        "Accept": "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
    })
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
        dimensions = image.size
        image.thumbnail((MAX_EDGE, MAX_EDGE), Image.Resampling.LANCZOS)
        output = BytesIO()
        image.save(output, "JPEG", quality=91, optimize=True)
        return output.getvalue(), dimensions


def main():
    rows = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    existing = {row["id"] for row in rows}
    PHOTOS.mkdir(parents=True, exist_ok=True)
    report = json.loads(REPORT_PATH.read_text(encoding="utf-8")) if REPORT_PATH.exists() else {
        "purpose": "Private, non-commercial classroom demonstration only.",
        "rights_note": RIGHTS_NOTE,
        "sources": [],
        "summary": {},
    }
    known_sources = {item.get("id") for item in report.get("sources", [])}
    added, failures, seen_hashes = [], [], set()

    for source in SOURCES:
        record = dict(source)
        record["rights_status"] = "Rights not verified; private classroom demo only"
        record["rights_note"] = RIGHTS_NOTE
        record["image_path"] = None
        if source["id"] in existing:
            record["status"] = "already present"
            if source["id"] not in known_sources:
                report["sources"].append(record)
            continue
        try:
            raw = fetch(source["url"], source["page"])
            digest = sha256(raw).hexdigest()
            if digest in seen_hashes:
                raise ValueError("duplicate image bytes within this import batch")
            seen_hashes.add(digest)
            jpeg, dimensions = prepare(raw)
            relative = f"dataset/photos/kalach/{source['id']}.jpg"
            output = ROOT / relative
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_bytes(jpeg)
            row = {
                "id": source["id"],
                "category": "kalach",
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

    if len(added) < 3:
        raise RuntimeError(
            f"Only {len(added)} kalach images downloaded; at least 3 are required. "
            f"Failures: {json.dumps(failures, ensure_ascii=False)}"
        )

    MANIFEST_PATH.write_text(
        json.dumps(rows, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    report["summary"] = {
        "saika_training_photos": sum(
            1 for row in rows if row.get("category") == "saika"
            and row.get("image") and row.get("split") in ("train", "train_extra")
        ),
        "kalach_training_photos": sum(
            1 for row in rows if row.get("category") == "kalach"
            and row.get("image") and row.get("split") in ("train", "train_extra")
        ),
        "kalach_added_this_run": len(added),
        "kalach_added_ids": [row["id"] for row in added],
        "kalach_download_failures": failures,
    }
    REPORT_PATH.write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    print(json.dumps(report["summary"], ensure_ascii=False))


if __name__ == "__main__":
    main()
