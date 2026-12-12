"""Import exact bakery products from Open Food Facts under its image license.

Only product names that explicitly identify a class are accepted. Search aliases
are merged by barcode, product photos retain attribution and CC BY-SA metadata,
and generic lookalikes are never relabelled as named Russian breads.
"""
from collections import Counter
from io import BytesIO
import json
from pathlib import Path
import re
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

from PIL import Image, ImageOps, UnidentifiedImageError

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST_PATH = DATASET / "manifest.json"
REPORT_PATH = DATASET / "openfoodfacts_import_report.json"
API = "https://world.openfoodfacts.org/cgi/search.pl"
USER_AGENT = "TerraIDe-Bakery-Dataset/1.1 (https://github.com/Sorenly0/TerraIDe)"
LICENSE = "CC BY-SA 3.0"
LICENSE_URL = "https://creativecommons.org/licenses/by-sa/3.0/"
MAX_DOWNLOAD = 24 * 1024 * 1024
MAX_EDGE = 640
MAX_NEW_PER_CLASS = 10
TARGET_TRAINING_PHOTOS_PER_CLASS = 10

SEARCHES = {
    "saika": {
        "queries": ["сайка", "сайка хлеб", "сайки", "булка сайка", "булочки сайки", "saika bread", "sajka bread"],
        "markers": ("сайк", "saika", "sajka"),
    },
    "darnitsky": {
        "queries": ["дарницкий", "дарницкий хлеб", "хлеб дарницкий", "darnitsky", "darnitsky rye bread"],
        "markers": ("дарницк", "darnitsk"),
    },
    "borodinsky": {
        "queries": ["бородинский", "borodinsky"],
        "markers": ("бородинск", "borodinsk"),
    },
    "toast": {
        "queries": ["тостовый хлеб", "toast bread", "pain de mie", "sandwich bread", "weizen toast", "vollkorntoast"],
        "markers": ("тостов", "toast bread", "weizen toast", "vollkorntoast", "toast integrale", "toast dunkel", "pain de mie", "sandwich bread"),
    },
    "brioche": {
        "queries": ["бриошь", "brioche"],
        "markers": ("бриош", "brioche"),
    },
    "plushka": {
        "queries": ["плюшка", "plyushka"],
        "markers": ("плюшк", "plyushka", "plushka"),
    },
    "vatrushka": {
        "queries": ["ватрушка", "vatrushka"],
        "markers": ("ватрушк", "vatrushka", "vatrouchka"),
    },
    "kalach": {
        "queries": ["муромский калач", "murom kalach"],
        "markers": ("муромский калач", "калач с ручкой", "murom kalach", "muromskiy kalach"),
    },
}


def request_bytes(url):
    request = Request(url, headers={"User-Agent": USER_AGENT})
    for attempt in range(3):
        try:
            with urlopen(request, timeout=15) as response:
                data = response.read(MAX_DOWNLOAD + 1)
            if len(data) > MAX_DOWNLOAD:
                raise ValueError("file exceeds 24 MB")
            return data
        except HTTPError as exc:
            if exc.code not in (429, 503) or attempt == 2:
                raise
            delay = min(20, 5 * (2 ** attempt))
            print(f"Open Food Facts rate limit; retrying in {delay}s", flush=True)
            time.sleep(delay)


def fetch_products(term):
    params = urlencode({
        "search_terms": term,
        "search_simple": "1",
        "action": "process",
        "json": "1",
        "page_size": "100",
        "fields": "code,product_name,brands,image_front_url,image_url,creator,photographers_tags,categories_tags",
    })
    data = json.loads(request_bytes(API + "?" + params))
    return data.get("products", [])


def average_hash(image):
    small = ImageOps.fit(image.convert("L"), (8, 8), method=Image.Resampling.LANCZOS)
    pixels = list(small.getdata())
    mean = sum(pixels) / len(pixels)
    value = 0
    for pixel in pixels:
        value = (value << 1) | int(pixel >= mean)
    return value


def hash_distance(left, right):
    return (left ^ right).bit_count()


def existing_hashes():
    hashes = []
    for path in (DATASET / "photos").rglob("*"):
        if not path.is_file():
            continue
        try:
            with Image.open(path) as image:
                hashes.append(average_hash(ImageOps.exif_transpose(image)))
        except (OSError, UnidentifiedImageError, ValueError):
            continue
    return hashes


def prepare_image(data):
    with Image.open(BytesIO(data)) as opened:
        image = ImageOps.exif_transpose(opened).convert("RGB")
        if min(image.size) < 180:
            raise ValueError("image is too small for training")
        if image.width * image.height > 80_000_000:
            raise ValueError("image resolution is excessive")
        image.thumbnail((MAX_EDGE, MAX_EDGE), Image.Resampling.LANCZOS)
        output = BytesIO()
        image.save(output, format="JPEG", quality=88, optimize=True)
        return image.copy(), output.getvalue()


EXCLUDED_PRODUCT_CODES = {
    "toast": {
        "12111886": "Open Food Facts image shows fruit crisps, not sandwich bread.",
        "4009097037001": "Product image is labelled Toastbrötchen (toast rolls), not a soft sliced toast loaf.",
    }
}


def is_relevant(class_id, product):
    name = str(product.get("product_name") or "").casefold()
    categories = " ".join(product.get("categories_tags") or []).casefold()
    markers = SEARCHES[class_id]["markers"]

    if class_id == "kalach":
        return (
            ("муром" in name and "калач" in name)
            or "калач с ручкой" in name
            or ("murom" in name and "kalach" in name)
            or ("muromskiy" in name and "kalach" in name)
        )

    if class_id == "toast":
        snack_markers = (
            "melba", "crostini", "crouton", "rusk", "rusks",
            "apero", "apéro", "brötchen", "toasts fins",
            "toasts grillés", "toasts grilles", "mini toast",
            "toasts briochés", "toasts brioches", "toast brioché",
            "toast brioche",
        )
        if any(term in name for term in snack_markers):
            return False
        return any(term in name for term in markers)

    if class_id == "brioche" and any(term in name for term in ("biscotte", "biscottes", "rusk")):
        return False

    if not any(term in name for term in markers):
        return False

    if class_id in ("darnitsky", "borodinsky"):
        bakery_markers = ("хлеб", "bread", "loaf", "булка", "bakery")
        return any(term in name + " " + categories for term in bakery_markers)

    if class_id == "saika":
        bakery_markers = ("хлеб", "бул", "выпеч", "bread", "bakery", "baked")
        food_categories = ("bread", "bakery", "breads", "хлеб", "выпеч")
        return any(term in name + " " + categories for term in bakery_markers) or any(
            term in categories for term in food_categories
        )
    return True


def main():
    rows = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    training_counts_before = Counter(
        row["category"] for row in rows
        if row.get("image") and row.get("split") in ("train", "train_extra")
    )
    existing_ids = {str(row.get("id")) for row in rows}
    existing_codes = {
        str(row.get("openfoodfacts_code") or row.get("id", "")).removeprefix("off")
        for row in rows
    }
    seen_hashes = existing_hashes()
    report = {
        "source": "Open Food Facts",
        "license": LICENSE,
        "license_url": LICENSE_URL,
        "classes": {},
        "totals": {"downloaded": 0, "duplicates": 0, "skipped": 0, "errors": 0, "queries": 0},
    }

    for class_id, config in SEARCHES.items():
        class_report = report["classes"].setdefault(class_id, {
            "queries": {}, "found": 0, "added": [], "skipped": []
        })
        if training_counts_before[class_id] >= TARGET_TRAINING_PHOTOS_PER_CLASS:
            class_report["skipped_reason"] = (
                f"already has {training_counts_before[class_id]} training photos; "
                f"target is {TARGET_TRAINING_PHOTOS_PER_CLASS}"
            )
            continue
        products_by_code = {}
        for query in config["queries"]:
            try:
                products = fetch_products(query)
                class_report["queries"][query] = len(products)
                report["totals"]["queries"] += 1
                for product in products:
                    code = str(product.get("code") or "").strip()
                    if code:
                        products_by_code.setdefault(code, product)
            except Exception as exc:
                class_report["queries"][query] = {"error": str(exc)}
                report["totals"]["errors"] += 1
            time.sleep(2)

        class_report["found"] = len(products_by_code)
        added_for_class = 0
        for code, product in products_by_code.items():
            if added_for_class >= MAX_NEW_PER_CLASS:
                break
            name = str(product.get("product_name") or "").strip()
            image_url = product.get("image_front_url") or product.get("image_url")
            if not name:
                class_report["skipped"].append({"code": code, "reason": "missing product name"})
                report["totals"]["skipped"] += 1
                continue
            if not image_url:
                class_report["skipped"].append({"code": code, "name": name, "reason": "missing product image"})
                report["totals"]["skipped"] += 1
                continue
            excluded_reason = EXCLUDED_PRODUCT_CODES.get(class_id, {}).get(code)
            if excluded_reason:
                class_report["skipped"].append({"code": code, "name": name, "reason": excluded_reason})
                report["totals"]["skipped"] += 1
                continue
            if not is_relevant(class_id, product):
                class_report["skipped"].append({"code": code, "name": name, "reason": "product name does not match the exact class label"})
                report["totals"]["skipped"] += 1
                continue
            identifier = "off" + re.sub(r"[^A-Za-z0-9_-]", "", code)
            if identifier in existing_ids or code in existing_codes:
                continue

            try:
                raw = request_bytes(image_url)
                image, encoded = prepare_image(raw)
                perceptual = average_hash(image)
                if any(hash_distance(perceptual, previous) <= 2 for previous in seen_hashes):
                    class_report["skipped"].append({
                        "code": code, "name": name, "reason": "near-duplicate image"
                    })
                    report["totals"]["duplicates"] += 1
                    continue

                brand = str(product.get("brands") or "").split(",")[0].strip()
                creator = str(product.get("creator") or "").strip()
                photographers = product.get("photographers_tags") or []
                contributor = creator or (photographers[0] if photographers else "contributors")
                author = "Open Food Facts contributors • " + contributor
                group = "brand:" + brand.casefold() if brand else "product:" + code
                relative = Path("dataset") / "photos" / class_id / (identifier + ".jpg")
                destination = ROOT / relative
                destination.parent.mkdir(parents=True, exist_ok=True)
                destination.write_bytes(encoded)

                rows.append({
                    "id": identifier,
                    "category": class_id,
                    "title": name,
                    "source": "https://world.openfoodfacts.org/product/" + code,
                    "author": author,
                    "license": LICENSE,
                    "license_url": LICENSE_URL,
                    "image": relative.as_posix(),
                    "split": "train_extra",
                    "group": group,
                    "openfoodfacts_code": code,
                    "brand": brand,
                })
                existing_ids.add(identifier)
                existing_codes.add(code)
                seen_hashes.append(perceptual)
                added_for_class += 1
                report["totals"]["downloaded"] += 1
                class_report["added"].append({
                    "code": code, "name": name, "brand": brand,
                    "author": author, "image": relative.as_posix()
                })
            except Exception as exc:
                class_report["skipped"].append({
                    "code": code, "name": name, "reason": str(exc)
                })
                report["totals"]["errors"] += 1
            time.sleep(1.5)
        time.sleep(5)

    MANIFEST_PATH.write_text(
        json.dumps(rows, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    counts = Counter(
        row["category"] for row in rows
        if row.get("image") and row.get("split") in ("train", "train_extra")
    )
    report["training_counts_after"] = dict(counts)
    report["totals"]["training_photos_after"] = sum(counts.values())
    report["totals"]["classes_below_10"] = {
        key: max(0, 10 - counts[key]) for key in SEARCHES if counts[key] < 10
    }
    REPORT_PATH.write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    print("Open Food Facts import:", json.dumps(report["totals"], ensure_ascii=False))
    for class_id in SEARCHES:
        print(f"  {class_id}: {counts[class_id]} training photos; "
              f"{len(report['classes'][class_id]['added'])} newly imported")


if __name__ == "__main__":
    main()
