"""Import verified, openly licensed Wikimedia Commons bakery photos.

The script only downloads manually curated Commons file titles from commons_sources.json.
It checks the license metadata before download, records attribution, deduplicates images,
and reserves a small author-grouped holdout when there is enough training data.
"""
from collections import Counter, defaultdict
from hashlib import sha1
from html.parser import HTMLParser
from io import BytesIO
import json
from pathlib import Path
import re
import time
from urllib.error import HTTPError
from urllib.parse import quote, urlencode
from urllib.request import Request, urlopen

from PIL import Image, ImageOps, UnidentifiedImageError

ROOT = Path(__file__).resolve().parents[1]
DATASET = ROOT / "dataset"
MANIFEST_PATH = DATASET / "manifest.json"
SOURCES_PATH = DATASET / "commons_sources.json"
REPORT_PATH = DATASET / "commons_import_report.json"
API = "https://commons.wikimedia.org/w/api.php"
USER_AGENT = "TerraIDe-Bakery-Dataset/1.1 (https://github.com/Sorenly0/TerraIDe)"
MAX_DOWNLOAD = 24 * 1024 * 1024
MAX_EDGE = 320
OUTSIDE_TEST_TITLES = {
    "Longitudinal view through stack of cardboard sheets - DSG9053.jpg",
    "Paper.png",
    "Wooden boards.jpg",
    "Folded microfiber cloth.jpg",
    "Plastic objects.jpg",
    "Keyboard laptop.jpg",
    "Toilet Paper roll.jpg",
    "Paper towel.png",
    "HK SWCC public toilet white paper tissue roll October 2023 R12S 01.jpg",
}


class TextExtractor(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.parts = []

    def handle_data(self, data):
        self.parts.append(data)

    def text(self):
        return " ".join(" ".join(self.parts).split())


def plain(value):
    parser = TextExtractor()
    parser.feed(str(value or ""))
    return parser.text()


def metadata_value(metadata, key):
    item = metadata.get(key) or {}
    return plain(item.get("value", ""))


def allowed_license(short_name):
    value = re.sub(r"\s+", " ", (short_name or "").strip().upper())
    if not value or "NC" in value or "NONCOMMERCIAL" in value or "ND" in value or "NO DERIVATIVES" in value:
        return False
    if "CC0" in value or "PUBLIC DOMAIN" in value:
        return True
    return bool(re.match(r"^CC BY(?:-SA)?\s*[0-9]", value))


def commons_page_url(title):
    return "https://commons.wikimedia.org/wiki/File:" + quote(
        title.replace(" ", "_"), safe="()!,._'-"
    )


def request_bytes(url):
    request = Request(url, headers={"User-Agent": USER_AGENT})
    for attempt in range(7):
        try:
            with urlopen(request, timeout=30) as response:
                data = response.read(MAX_DOWNLOAD + 1)
            if len(data) > MAX_DOWNLOAD:
                raise ValueError("file exceeds 24 MB")
            return data
        except HTTPError as exc:
            if exc.code not in (429, 503) or attempt == 6:
                raise
            retry_after = exc.headers.get("Retry-After")
            try:
                delay = min(120, float(retry_after)) if retry_after else min(90, 5 * (2 ** attempt))
            except ValueError:
                delay = min(90, 5 * (2 ** attempt))
            print(f"Commons rate limit; retrying in {delay:.0f}s: {url}", flush=True)
            time.sleep(delay)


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


def fetch_metadata(titles):
    params = {
        "action": "query",
        "format": "json",
        "formatversion": "2",
        "prop": "imageinfo",
        "iiprop": "url|extmetadata",
        "iiurlwidth": str(MAX_EDGE),
        "titles": "|".join("File:" + title for title in titles),
    }
    data = json.loads(request_bytes(API + "?" + urlencode(params)))
    pages = data.get("query", {}).get("pages", [])
    result = {}
    for page in pages:
        info = (page.get("imageinfo") or [{}])[0]
        if info:
            result[page.get("title", "")] = info
    return result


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


def main():
    sources = json.loads(SOURCES_PATH.read_text(encoding="utf-8"))
    rows = json.loads(MANIFEST_PATH.read_text(encoding="utf-8"))
    target = int(sources.get("target_training_photos_per_class", 10))
    existing_titles = {
        str(row.get("title", "")).strip().casefold()
        for row in rows
        if row.get("title")
    }
    existing_ids = {row["id"] for row in rows}
    counts_before = Counter(
        row["category"] for row in rows
        if row.get("image") and row.get("split") in ("train", "train_extra")
    )
    seen_hashes = existing_hashes()
    new_by_class = defaultdict(list)
    report = {
        "source": "Wikimedia Commons",
        "target_training_photos_per_class": target,
        "license_policy": sources.get("license_policy", ""),
        "classes": {},
        "not_added": sources.get("not_added", {}),
        "totals": {"downloaded": 0, "rejected": 0, "duplicates": 0, "errors": 0},
    }

    requested = []
    for class_id, details in sources.get("classes", {}).items():
        for title in details.get("files", []):
            if title.strip().casefold() not in existing_titles:
                requested.append((class_id, details.get("commons_category", ""), title))

    metadata_by_title = {}
    for offset in range(0, len(requested), 25):
        batch = requested[offset:offset + 25]
        titles = [item[2] for item in batch]
        try:
            metadata_by_title.update(fetch_metadata(titles))
        except Exception as exc:
            for class_id, _, title in batch:
                report["classes"].setdefault(class_id, {"added": [], "skipped": []})
                report["classes"][class_id]["skipped"].append({
                    "title": title, "reason": "Commons metadata request failed: " + str(exc)
                })
                report["totals"]["errors"] += 1
        time.sleep(1.0)

    for class_id, commons_category, title in requested:
        class_report = report["classes"].setdefault(class_id, {"added": [], "skipped": []})
        if title.strip().casefold() in existing_titles:
            class_report["skipped"].append({"title": title, "reason": "already in manifest"})
            continue

        page = metadata_by_title.get("File:" + title)
        if not page:
            class_report["skipped"].append({"title": title, "reason": "file not found on Commons"})
            report["totals"]["errors"] += 1
            continue

        ext = page.get("extmetadata", {})
        license_name = metadata_value(ext, "LicenseShortName")
        license_url = metadata_value(ext, "LicenseUrl")
        if not allowed_license(license_name):
            class_report["skipped"].append({
                "title": title, "reason": "license not in allowlist", "license": license_name
            })
            report["totals"]["rejected"] += 1
            continue

        image_url = page.get("thumburl") or page.get("url")
        if not image_url:
            class_report["skipped"].append({"title": title, "reason": "no image URL"})
            report["totals"]["errors"] += 1
            continue

        try:
            raw = request_bytes(image_url)
            image, encoded = prepare_image(raw)
            perceptual = average_hash(image)
            if any(hash_distance(perceptual, previous) <= 2 for previous in seen_hashes):
                class_report["skipped"].append({"title": title, "reason": "near-duplicate image"})
                report["totals"]["duplicates"] += 1
                continue

            author = metadata_value(ext, "Artist")
            if not author:
                uploader = page.get("user", "unknown uploader")
                author = "Author not stated; uploaded by " + str(uploader)

            identifier = "commons_" + sha1(
                (class_id + "\n" + title).encode("utf-8")
            ).hexdigest()[:16]
            if identifier in existing_ids:
                class_report["skipped"].append({"title": title, "reason": "duplicate ID"})
                continue

            relative = Path("dataset") / "photos" / class_id / (identifier + ".jpg")
            destination = ROOT / relative
            destination.parent.mkdir(parents=True, exist_ok=True)
            destination.write_bytes(encoded)

            row = {
                "id": identifier,
                "category": class_id,
                "title": title,
                "source": commons_page_url(title),
                "author": author,
                "license": license_name,
                "license_url": license_url,
                "image": relative.as_posix(),
                "split": (
                    "outside_test" if class_id == "outside" and title in OUTSIDE_TEST_TITLES
                    else "outside_train" if class_id == "outside"
                    else "train_extra"
                ),
                "group": author,
                "commons_category": commons_category,
            }
            rows.append(row)
            if class_id != "outside":
                new_by_class[class_id].append(row)
            existing_ids.add(identifier)
            existing_titles.add(title.strip().casefold())
            seen_hashes.append(perceptual)
            class_report["added"].append({
                "title": title, "id": identifier, "license": license_name,
                "author": author, "image": relative.as_posix()
            })
            report["totals"]["downloaded"] += 1
        except Exception as exc:
            class_report["skipped"].append({"title": title, "reason": str(exc)})
            report["totals"]["errors"] += 1
        time.sleep(2.0)

    held_out = 0
    for class_id, new_rows in new_by_class.items():
        groups = defaultdict(list)
        for row in new_rows:
            groups[str(row.get("group", "unknown")).casefold()].append(row)
        total_after = counts_before[class_id] + len(new_rows)
        if total_after < target + 1 or len(new_rows) < 4 or len(groups) < 2:
            continue
        candidate_group = min(
            groups,
            key=lambda key: (len(groups[key]), key)
        )
        if total_after - len(groups[candidate_group]) < target:
            continue
        for row in groups[candidate_group]:
            row["split"] = "new_test"
            held_out += 1

    MANIFEST_PATH.write_text(
        json.dumps(rows, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    after_counts = Counter(
        row["category"] for row in rows
        if row.get("image") and row.get("split") in ("train", "train_extra")
    )
    new_test_counts = Counter(
        row["category"] for row in rows
        if row.get("image") and row.get("split") == "new_test"
    )
    report["totals"]["new_test_holdout"] = held_out
    report["totals"]["outside_train"] = sum(
        row.get("category") == "outside" and row.get("split") == "outside_train" for row in rows
    )
    report["totals"]["outside_test"] = sum(
        row.get("category") == "outside" and row.get("split") == "outside_test" for row in rows
    )
    report["training_counts_before"] = dict(counts_before)
    report["training_counts_after"] = dict(after_counts)
    report["new_test_counts_after"] = dict(new_test_counts)
    report["below_target_after_import"] = {
        key: max(0, target - after_counts[key])
        for key in sorted(set(counts_before) | set(after_counts))
        if key != "outside" and after_counts[key] < target
    }
    REPORT_PATH.write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    print("Commons import:", json.dumps(report["totals"], ensure_ascii=False))
    print("Training counts after import:")
    for class_id in sorted(after_counts):
        print(f"  {class_id}: {after_counts[class_id]}")
    print("New held-out photos:", held_out)
    for class_id, details in sorted(report["classes"].items()):
        for item in details["skipped"]:
            print(f"SKIPPED [{class_id}] {item['title']}: {item['reason']}")

    if report["totals"]["downloaded"] == 0:
        print("Новых фотографий не добавлено. Продолжаем проверку и обучение на текущем датасете.")


if __name__ == "__main__":
    main()
