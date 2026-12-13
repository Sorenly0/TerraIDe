"""Import manually reviewed unwrapped bakery photos for the private classroom demo."""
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
SOURCE_REPORT = DATASET / "private_classroom_sources.json"
REPORT_PATH = DATASET / "web_photo_import_report.json"
MAX_BYTES = 24 * 1024 * 1024
MAX_EDGE = 640
USER_AGENT = "Mozilla/5.0 (compatible; TerraIDe-Bakery-Dataset/1.1)"
RIGHTS_NOTE = (
    "Copyright remains with the respective publisher or uploader. Kept only in the "
    "user's private, non-commercial classroom project; no public redistribution."
)
RIGHTS_STATUS = "Rights not verified; private non-commercial classroom demo only"

SOURCES = [
    # Darnitsky rye-wheat bread.
    {"id":"web_darnitsky_garlyn","class_id":"darnitsky","title":"Дарницкий хлеб — готовая буханка","url":"https://s3.garlyn.ru/recipe-images/5efac40a-aa3d-48d9-8bde-846764ef9d62/a1399e0d-9070-4a14-a83e-f3904db9e295.jpg","page":"https://garlyn.ru/recipes/116","author":"Garlyn; photographer not stated","group":"garlyn-darnitsky","note":"Finished Darnitsky loaf; no retail packaging visible."},
    {"id":"web_darnitsky_svizhe","class_id":"darnitsky","title":"Дарницкий хлеб 500 г","url":"https://svizhe.com.ua/erpadmin/img/product_images/dir_0/dir_1135/1.jpg","page":"https://svizhe.com.ua/darnitskiy-hlb-500gr/p1135/","author":"Svіzhe bakery; photographer not stated","group":"svizhe-darnitsky","note":"Unwrapped Darnitsky loaf on a plain background."},
    {"id":"web_darnitsky_mondaydelights","class_id":"darnitsky","title":"Дарницкий хлеб на закваске","url":"https://mondaydelights.ru/images/recipe/87263_DSC_8026.jpg","page":"https://mondaydelights.ru/retsepty/retsepty_spiskom/darnickiy-hleb-na-zakvaske","author":"Monday Delights; photographer not stated","group":"mondaydelights-darnitsky","note":"Finished rye-wheat loaf from a recipe specifically titled Darnitsky bread."},
    {"id":"web_darnitsky_iamcook","class_id":"darnitsky","title":"Дарницкий хлеб по ГОСТу","url":"https://img.iamcook.ru/2021/upl/recipes/cat/u-bbda1a9ae90463489d64fc76978aecca.jpg","page":"https://www.iamcook.ru/showrecipe/24122","author":"iamcook recipe contributor; name on page","group":"iamcook-darnitsky-24122","note":"Finished Darnitsky loaf and crumb view; no retail package."},
    {"id":"web_darnitsky_gastronom","class_id":"darnitsky","title":"Дарницкий хлеб","url":"https://images.gastronom.ru/ZloeQijzxsI2X4fM1saTc9Da0BUxOIg4B7nF2MwP6Fg/pr%3Arecipe-cover-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzIxMDY3MmJjLTgzMjAtNGYyOS04ZDNmLTg1ODVkZGJjMDMxMS5qcGc.webp","page":"https://www.gastronom.ru/recipe/42433/darnickij-hleb","author":"Gastronom editorial; photographer not stated","group":"gastronom-darnitsky-42433","note":"Finished Darnitsky loaf from a recipe page specifically naming the bread."},
    {"id":"web_darnitsky_ovkuse","class_id":"darnitsky","title":"Дарницкий хлеб — домашняя выпечка","url":"https://media.ovkuse.ru/images/step_attachments/ed302aa1-4dfa-4b77-b04d-a233f02bec99/ed302aa1-4dfa-4b77-b04d-a233f02bec99.jpg","page":"https://ovkuse.ru/recipes/16273134","author":"Svetlana.indiana_rp","group":"ovkuse-darnitsky-16273134","note":"Finished Darnitsky loaf from a named recipe; no retail packaging."},
    {"id":"web_darnitsky_magend","class_id":"darnitsky","title":"Дарницкий хлеб — буханка","url":"https://magend.ru/upload/iblock/55c/55c72b091292569625bec2aff9912420.jpg","page":"https://magend.ru/novosti/darnickiy-hleb-istoriya-kirpichika/","author":"Magend; photographer not stated","group":"magend-darnitsky","note":"Finished unwrapped Darnitsky loaf."},
    {"id":"web_darnitsky_natasha_sliced","class_id":"darnitsky","title":"Darnitskiy rye bread — sliced loaf","url":"https://i0.wp.com/natashasbaking.com/wp-content/uploads/2025/04/Darnitskiy_Rye_6739.jpg?ssl=1","page":"https://natashasbaking.com/darnitskiy-rye-bread/","author":"Natalya Syanova","group":"natashasbaking-darnitsky","note":"Finished Darnitsky loaf with visible crumb; no retail packaging."},
    {"id":"web_darnitsky_natasha_pan","class_id":"darnitsky","title":"Darnitskiy rye bread — loaf in baking tin","url":"https://i0.wp.com/natashasbaking.com/wp-content/uploads/2025/04/Darnitskiy_Rye_6717.jpg?ssl=1","page":"https://natashasbaking.com/darnitskiy-rye-bread/","author":"Natalya Syanova","group":"natashasbaking-darnitsky","note":"Finished bread in a baking tin; tin is baking equipment, not retail packaging."},
    {"id":"web_darnitsky_edimdoma","class_id":"darnitsky","title":"Дарницкий хлеб на закваске","url":"https://e3.edimdoma.ru/data/recipes/0014/8766/148766-ed4_big_wide.jpg?1759115941=","page":"https://www.edimdoma.ru/retsepty/148766-darnitskiy-hleb-na-zakvaske","author":"alla_33","group":"edimdoma-darnitsky-148766","note":"Finished Darnitsky bread from a recipe page."},
    {"id":"web_darnitsky_yummybook","class_id":"darnitsky","title":"Хлеб Дарницкий","url":"https://yummybook.ru/cloud/images/recipe/item/9674/image_large_90355f0adbaa36fa794554060_94554061.jpg","page":"https://yummybook.ru/recept/hleb-darnickij","author":"vishenka","group":"yummybook-darnitsky-9674","note":"Finished Darnitsky loaf from a named recipe."},
    {"id":"web_darnitsky_malinika","class_id":"darnitsky","title":"Дарницкий хлеб в домашних условиях","url":"https://malinika.ru/wp-content/uploads/e/b/7/eb7914309d0095d543d5ae5b8c721677.jpeg","page":"https://malinika.ru/darnickij-hleb-v-domasnih-usloviah-3-foto-recepta/","author":"Malinika; contributor name not stated","group":"malinika-darnitsky","note":"Finished homemade Darnitsky loaf, not packaged."},
    {"id":"web_darnitsky_cookcrumb","class_id":"darnitsky","title":"Homemade Darnitsky bread","url":"https://cookcrumb.com/storage/5/27/233650/conversions/medium.jpg","page":"https://www.cookcrumb.com/pastries-and-cakes/6124-homemade-darnitsky-bread","author":"Lucas Halstead","group":"cookcrumb-darnitsky-6124","note":"Finished Darnitsky bread from a recipe page."},
    {"id":"web_darnitsky_finecooking","class_id":"darnitsky","title":"Дарницкий хлеб на закваске — готовый хлеб","url":"https://finecooking.ru/images/recipe/darnickij-hleb-na-zakvaske/step-5fb96bc579423/480w.jpg","page":"https://finecooking.ru/","author":"FineCooking; recipe contributor not stated","group":"finecooking-darnitsky","note":"Finished Darnitsky loaf from a recipe photo gallery."},
    {"id":"web_darnitsky_hozoboz","class_id":"darnitsky","title":"Дарницкий хлеб — готовая буханка","url":"https://hozoboz.com/wp-content/webpc-passthru.php?nocache=1&src=https%3A%2F%2Fhozoboz.com%2Fwp-content%2Fuploads%2F2021%2F04%2F7-11.jpg","page":"https://hozoboz.com/","author":"Hozoboz; contributor not stated","group":"hozoboz-darnitsky","note":"Finished unwrapped Darnitsky bread from recipe content."},

    # Other underrepresented classes.
    {"id":"web_borodinsky_m2","class_id":"borodinsky","title":"Бородинский хлеб — буханка","url":"https://www.m2-shop.ru/img/products_photos/106550231.jpg","page":"https://www.m2-shop.ru/","author":"M2-Shop; photographer not stated","group":"m2-shop-borodinsky","note":"Plain Borodinsky loaf product photo; no package or label visible."},
    {"id":"web_toast_silpo","class_id":"toast","title":"Хлеб тостовый — буханка и ломтики","url":"https://images.silpo.ua/v2/products/744x744/webp/5de66557-88c4-439c-9e92-2f0ecf0719b0.png","page":"https://silpo.ua/","author":"Silpo bakery catalogue","group":"silpo-toast","note":"Unwrapped toast bread loaf and slices on a plain background."},
    {"id":"web_brioche_freshdirect","class_id":"brioche","title":"Brioche loaf","url":"https://www.freshdirect.com/media/images/product/bakery_1/bak_pid_4651290_j.jpg?lastModify=2020-02-10T11%3A52%3A20","page":"https://www.freshdirect.com/","author":"FreshDirect bakery catalogue","group":"freshdirect-brioche","note":"Unwrapped brioche loaf product photo."},

    # Plushka sugar buns.
    {"id":"web_plushka_b2b","class_id":"plushka","title":"Плюшка московская","url":"https://img.b2b.trade/b90483eb-8607-4cd8-a439-3b1610951525/-/preview/-/format/webp/","page":"https://b2b.trade/","author":"B2B.Trade catalogue; photographer not stated","group":"b2b-plushka","note":"Finished sugar bun on a plain surface, no retail packaging."},
    {"id":"web_plushka_ecosever","class_id":"plushka","title":"Плюшки с сахаром","url":"https://www.ecosever.ru/image/preview/article/8/3/6/51836_amp.jpeg","page":"https://www.ecosever.ru/","author":"EcoSever editorial; photographer not stated","group":"ecosever-plushka","note":"Finished sugar buns on a baking surface, not packaged."},
    {"id":"web_plushka_askania","class_id":"plushka","title":"Плюшка московская","url":"https://askania-hлеб.ru/thumb/2/gbr9xZHalbl4IlyXFmdGIQ/r/d/img_1844.png","page":"https://askania-hлеб.ru/","author":"Askania bakery","group":"askania-plushka","note":"Single finished plushka bun, no package."},
    {"id":"web_plushka_gastronom_main","class_id":"plushka","title":"Московская плюшка с сахаром","url":"https://images.gastronom.ru/LPwAuvAq_Rp_JAF0Bkssyv_41oxZuGPRGZNzTQonVmM/pr%3Aarticle-content-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzBiYTc3MmE1LTVjZmMtNDYzMS1hZTcyLTEzNzg2ZDE3MzM2NS5qcGc.webp","page":"https://www.gastronom.ru/text/moskovskaya-plyushka-s-saharom-po-gostu-kak-ona-poyavilas-i-kak-prigotovit-doma-1017428","author":"Gastronom editorial; photographer not stated","group":"gastronom-plushka-1017428","note":"Finished Moscow plushka buns from a dedicated recipe/history article."},
    {"id":"web_plushka_gastronom_plate","class_id":"plushka","title":"Московские плюшки — готовая выпечка","url":"https://images.gastronom.ru/sPSWqsdVD2j50AZZ2i5KSYLtmUTMQ7zmYI2UJoJgNq8/pr%3Aarticle-content-image/g%3Ace/rs%3Aauto%3A0%3A0%3A0/L2Ntcy9hbGwtaW1hZ2VzLzliMmRkZTkxLWNkNWEtNGE5MS04ODVlLTIwODNjMzYzYjhmMS5qcGc.webp","page":"https://www.gastronom.ru/text/moskovskaya-plyushka-s-saharom-po-gostu-kak-ona-poyavilas-i-kak-prigotovit-doma-1017428","author":"Gastronom editorial; photographer not stated","group":"gastronom-plushka-1017428","note":"Finished sugar plushka buns, loose on a plate."},
    {"id":"web_plushka_nyamkin","class_id":"plushka","title":"Плюшка сахарная московская","url":"https://nyamkin.ru/images/recepts/medium/5e4f41b8cdab9.jpg","page":"https://nyamkin.ru/","author":"Nyamkin recipe contributor; name not stated","group":"nyamkin-plushka","note":"Finished sugar plushka buns from a named recipe."},
    {"id":"web_plushka_karamelka","class_id":"plushka","title":"Булочка плюшка московская","url":"https://karamelkaeda.ru/wp-content/uploads/2026/02/bulochka-plyushka-moskovskaya-1024x683.jpg","page":"https://karamelkaeda.ru/","author":"Karamelkaeda recipe contributor; name not stated","group":"karamelka-plushka","note":"Finished Moscow plushka buns on a plate."},

    # Vatrushka.
    {"id":"web_vatrushka_babushka","class_id":"vatrushka","title":"Ватрушка с творогом","url":"https://babushkadeli.uk/images/thumbs/0011656_pastry-with-soft-cheese-vatrushka-1-pcs_550.jpeg","page":"https://babushkadeli.uk/","author":"Babushka Deli bakery","group":"babushkadeli-vatrushka","note":"Single finished open-faced vatrushka with cottage-cheese filling."},
    {"id":"web_vatrushka_omsk_cheese","class_id":"vatrushka","title":"Ватрушка с творогом","url":"https://supermarket.tc-omsk.ru/cache/img/stRateably_235x145_0/upload_import_46743.jpg","page":"https://supermarket.tc-omsk.ru/glavnaya-stranitsa/ujutnyy-ugolok","author":"Supermarket TC-Omsk bakery catalogue","group":"tc-omsk-vatrushka","note":"Unwrapped finished vatrushka with cottage-cheese centre."},
    {"id":"web_vatrushka_omsk_jam","class_id":"vatrushka","title":"Ватрушка с ягодной начинкой","url":"https://supermarket.tc-omsk.ru/cache/img/stRateably_235x145_0/upload_import_63404.jpg","page":"https://supermarket.tc-omsk.ru/glavnaya-stranitsa/ujutnyy-ugolok","author":"Supermarket TC-Omsk bakery catalogue","group":"tc-omsk-vatrushka","note":"Unwrapped finished open bun with fruit filling."},

    # Pirozhki.
    {"id":"web_pirozhok_konditer1","class_id":"pirozhok","title":"Пирожок печёный","url":"https://www.konditer1.ru/goods/577x547_pirozok_64e872c7eaae9.jpg","page":"https://www.konditer1.ru/","author":"Konditer1 bakery catalogue","group":"konditer1-pirozhok","note":"Single finished baked pirozhok, not packaged."},
    {"id":"web_pirozhok_gaskvas","class_id":"pirozhok","title":"Пирожок с начинкой","url":"https://gas-kvas.com/grafic/uploads/posts/2023-09/1695921834_gas-kvas-com-p-kartinki-pirozhok-30.jpg","page":"https://gas-kvas.com/","author":"Gas-Kvas recipe contributor; name not stated","group":"gas-kvas-pirozhok","note":"Finished baked pirozhok, loose on a plate."},

    # Poppy-seed buns and rolls.
    {"id":"web_poppy_tirhleb","class_id":"poppy","title":"Булочка с маком","url":"https://www.tirhleb.com/export/sites/THK/.galleries/pictures/Bulochka-S-makom.jpg","page":"https://www.tirhleb.com/","author":"TIRHLEB bakery catalogue","group":"tirhleb-poppy","note":"Finished poppy-seed bun, no package."},
    {"id":"web_poppy_ebdrups","class_id":"poppy","title":"Poppy seed bun","url":"https://ebdrupsbageri.mitbageri.dk/media/com_eshop/products/64.jpeg","page":"https://ebdrupsbageri.mitbageri.dk/","author":"Ebdrupps Bageri","group":"ebdrups-poppy","note":"Finished poppy-seed bun on a plain background."},
    {"id":"web_poppy_zakaz","class_id":"poppy","title":"Булочка с маком","url":"https://img3.zakaz.ua/545820fcbd89436c85553d42218e5ca8/1740119952-s1350x1350.jpg","page":"https://zakaz.ua/","author":"Zakaz bakery catalogue","group":"zakaz-poppy","note":"Finished poppy-seed pastry; no retail package visible."},
    {"id":"web_poppy_tilda1","class_id":"poppy","title":"Булочка с маком — витая выпечка","url":"https://static.tildacdn.com/tild3635-6632-4463-a634-353631653161/4S8A7574.jpg","page":"https://tildacdn.com/","author":"Bakery page using Tilda CDN; photographer not stated","group":"tilda-poppy-buns","note":"Finished poppy-seed bun with visible swirl, no package."},
    {"id":"web_poppy_tilda2","class_id":"poppy","title":"Булочка с маком — спиральная форма","url":"https://static.tildacdn.com/tild6664-6534-4539-a339-633135393434/__.jpg","page":"https://tildacdn.com/","author":"Bakery page using Tilda CDN; photographer not stated","group":"tilda-poppy-buns","note":"Finished poppy-seed swirl bun, no package."},
    {"id":"web_poppy_valentain","class_id":"poppy","title":"Булочка с маком","url":"https://valentain.ru/upload/images/products/510034_1.png","page":"https://valentain.ru/","author":"Valentain bakery catalogue","group":"valentain-poppy","note":"Finished poppy-seed pastry, standalone product."},

    # A few more plain product photographs.
    {"id":"web_baton_foodcity","class_id":"baton","title":"Батон — готовая буханка","url":"https://foodcity.ru/storage/products/38165/image/large_38165.jpg","page":"https://foodcity.ru/","author":"FoodCity product catalogue","group":"foodcity-baton","note":"Unwrapped baton loaf on a plain background."},
    {"id":"web_ciabatta_wolt","class_id":"ciabatta","title":"Ciabatta loaf","url":"https://imageproxy.wolt.com/assets/6915cda297dc9b47c0937ace","page":"https://wolt.com/","author":"Wolt restaurant catalogue","group":"wolt-ciabatta","note":"Finished ciabatta loaf; no retail packaging visible."},
    {"id":"web_croissant_moss","class_id":"croissant","title":"Butter croissant","url":"https://baeckerei-moss.de/app/uploads/2024/02/29-1024x1024.jpg","page":"https://baeckerei-moss.de/","author":"Bäckerei Moss","group":"baeckerei-moss-croissant","note":"Finished plain croissant from bakery photo; no packaging."},
    {"id":"web_sushka_tdpve","class_id":"sushka","title":"Сушка посольская","url":"https://tdpve.ru/assets/cache_image/sushki/%D0%A1%D1%83%D1%88%D0%BA%D0%B0%20%D0%9F%D0%BE%D1%81%D0%BE%D0%BB%D1%8C%D1%81%D0%BA%D0%B0%D1%8F_480x500_671.jpg","page":"https://tdpve.ru/","author":"TDPVE product catalogue","group":"tdpve-sushka","note":"Standalone sushka product photo; packaging not visible in preview."},
]


def fetch(url, referer):
    request = Request(url, headers={
        "User-Agent": USER_AGENT,
        "Referer": referer,
        "Accept": "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
    })
    for attempt in range(4):
        try:
            with urlopen(request, timeout=45) as response:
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


def average_hash(data):
    with Image.open(BytesIO(data)) as opened:
        gray = ImageOps.exif_transpose(opened).convert("L").resize((8, 8), Image.Resampling.LANCZOS)
        pixels = list(gray.getdata())
    mean = sum(pixels) / len(pixels)
    return sum((1 << i) for i, pixel in enumerate(pixels) if pixel >= mean)


def load_existing_hashes():
    hashes = []
    for path in (DATASET / "photos").rglob("*"):
        if not path.is_file():
            continue
        try:
            with Image.open(path) as opened:
                gray = ImageOps.exif_transpose(opened).convert("L").resize((8, 8), Image.Resampling.LANCZOS)
                pixels = list(gray.getdata())
            mean = sum(pixels) / len(pixels)
            hashes.append(sum((1 << i) for i, pixel in enumerate(pixels) if pixel >= mean))
        except Exception:
            continue
    return hashes


def main():
    rows = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    existing_ids = {str(row.get("id")) for row in rows}
    existing_hashes = load_existing_hashes()
    seen_batch = []
    added, failed, duplicates = [], [], []
    report = json.loads(SOURCE_REPORT.read_text(encoding="utf-8")) if SOURCE_REPORT.exists() else {
        "purpose": "Private, non-commercial classroom demonstration only.",
        "rights_note": RIGHTS_NOTE,
        "sources": [],
        "summary": {},
    }
    known_source_ids = {str(item.get("id")) for item in report.get("sources", [])}

    for source in SOURCES:
        item = dict(source)
        item["rights_status"] = RIGHTS_STATUS
        item["rights_note"] = RIGHTS_NOTE
        item["image_path"] = None
        if source["id"] in existing_ids:
            item["status"] = "already present"
            if source["id"] not in known_source_ids:
                report["sources"].append(item)
            continue
        try:
            raw = fetch(source["url"], source["page"])
            digest = sha256(raw).hexdigest()
            jpeg, dimensions = prepare(raw)
            h = average_hash(jpeg)
            if any((h ^ old).bit_count() <= 2 for old in existing_hashes + seen_batch):
                duplicates.append(source["id"])
                item["status"] = "near-duplicate image; skipped"
                report["sources"].append(item)
                continue
            relative = f"dataset/photos/{source['class_id']}/{source['id']}.jpg"
            output = ROOT / relative
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_bytes(jpeg)
            row = {
                "id": source["id"],
                "category": source["class_id"],
                "title": source["title"],
                "source": source["page"],
                "image_source_url": source["url"],
                "author": source["author"],
                "group": source["group"],
                "license": RIGHTS_STATUS,
                "license_url": source["page"],
                "rights_note": RIGHTS_NOTE,
                "source_note": source["note"],
                "image": relative,
                "split": "train_extra",
            }
            rows.append(row)
            added.append({"id": source["id"], "category": source["class_id"], "sha256": digest})
            seen_batch.append(h)
            item["image_path"] = relative
            item["original_dimensions"] = list(dimensions)
            item["sha256"] = digest
            item["status"] = "downloaded; visually pre-reviewed as unwrapped finished product"
            report["sources"].append(item)
            time.sleep(0.35)
        except Exception as exc:
            item["status"] = "download failed"
            item["error"] = str(exc)
            failed.append({"id": source["id"], "class_id": source["class_id"], "error": str(exc)})
            report["sources"].append(item)
            time.sleep(0.5)

    if len(added) < 8:
        raise RuntimeError(
            f"Only {len(added)} unwrapped web photos downloaded; at least 8 are required. "
            f"Failures: {json.dumps(failed, ensure_ascii=False)}"
        )

    MANIFEST_PATH.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    counts = Counter(item["category"] for item in added)
    report["summary"] = {
        "web_photos_added": len(added),
        "web_photos_failed": len(failed),
        "web_photos_skipped_as_duplicates": len(duplicates),
        "added_by_class": dict(counts),
        "added_ids": [item["id"] for item in added],
        "failed": failed,
        "duplicates": duplicates,
        "rights_status": RIGHTS_STATUS,
    }
    SOURCE_REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    REPORT_PATH.write_text(json.dumps(report["summary"], ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report["summary"], ensure_ascii=False))


if __name__ == "__main__":
    main()
