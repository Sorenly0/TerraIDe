"""Download a small, openly licensed candidate set for manual visual review only."""
from io import BytesIO
import json
from pathlib import Path
import re
from urllib.request import Request, urlopen

from PIL import Image, ImageOps, UnidentifiedImageError

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "dataset" / "candidate_review"
REPORT = ROOT / "dataset" / "candidate_review_report.json"
UA = "TerraIDe-Bakery-Dataset/1.1 (https://github.com/Sorenly0/TerraIDe)"

SOURCES = [
    {
        "id": "openverse-saikas-150463250",
        "class_candidate": "saika",
        "title": "Saikas",
        "url": "https://www.epaveldas.lt/static/sam-bucket/LIMIS-150463250/thumbnail-original/get.jpg",
        "landing_url": "https://www.limis.lt/valuables/e/805391/150463250",
        "creator": "Not provided by Openverse",
        "license": "CC BY",
        "license_url": "https://creativecommons.org/licenses/by/4.0/",
        "attribution": "Openverse Europeana result titled Saikas; inspect source record for creator details.",
    },
    {
        "id": "openverse-saikas-221011304",
        "class_candidate": "saika",
        "title": "Saikas",
        "url": "https://www.epaveldas.lt/static/sam-bucket/LIMIS-221011304/thumbnail-original/get.jpg",
        "landing_url": "https://www.limis.lt/valuables/e/805391/221011304",
        "creator": "Not provided by Openverse",
        "license": "CC BY",
        "license_url": "https://creativecommons.org/licenses/by/4.0/",
        "attribution": "Openverse Europeana result titled Saikas; inspect source record for creator details.",
    },
    {
        "id": "openverse-kalach-flickr-4156283296",
        "class_candidate": "kalach",
        "title": "Калач",
        "url": "https://live.staticflickr.com/2762/4156283296_dd4434bbd7.jpg",
        "landing_url": "https://www.flickr.com/photos/88974794@N00/4156283296",
        "creator": "kudinov_dm",
        "license": "CC BY",
        "license_url": "https://creativecommons.org/licenses/by/2.0/",
        "attribution": "Openverse Flickr result titled Калач by kudinov_dm.",
    },
    {
        "id": "openverse-kalach-flickr-24283679085",
        "class_candidate": "kalach",
        "title": "калач",
        "url": "https://live.staticflickr.com/1679/24283679085_fd05a24696.jpg",
        "landing_url": "https://www.flickr.com/photos/44701759@N04/24283679085",
        "creator": "polnostyuvse",
        "license": "CC BY",
        "license_url": "https://creativecommons.org/licenses/by/2.0/",
        "attribution": "Openverse Flickr result titled калач by polnostyuvse.",
    },
    {
        "id": "commons-wedding-kalach",
        "class_candidate": "kalach",
        "title": "Свадебный калач.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/0/07/%D0%A1%D0%B2%D0%B0%D0%B4%D0%B5%D0%B1%D0%BD%D1%8B%D0%B9_%D0%BA%D0%B0%D0%BB%D0%B0%D1%87.jpg",
        "landing_url": "https://commons.wikimedia.org/wiki/File:%D0%A1%D0%B2%D0%B0%D0%B4%D0%B5%D0%B1%D0%BD%D1%8B%D0%B9_%D0%BA%D0%B0%D0%BB%D0%B0%D1%87.jpg",
        "creator": "Pîslari Xenia",
        "license": "CC BY-SA 4.0",
        "license_url": "https://creativecommons.org/licenses/by-sa/4.0/",
        "attribution": "Pîslari Xenia, Свадебный калач.jpg, Wikimedia Commons.",
    },
    {
        "id": "commons-ritual-kalach",
        "class_candidate": "kalach",
        "title": "Обрядовий калач.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/c/ce/%D0%9E%D0%B1%D1%80%D1%8F%D0%B4%D0%BE%D0%B2%D0%B8%D0%B9_%D0%BA%D0%B0%D0%BB%D0%B0%D1%87.jpg",
        "landing_url": "https://commons.wikimedia.org/wiki/File:%D0%9E%D0%B1%D1%80%D1%8F%D0%B4%D0%BE%D0%B2%D0%B8%D0%B9_%D0%BA%D0%B0%D0%BB%D0%B0%D1%87.jpg",
        "creator": "Slava0576",
        "license": "CC BY-SA 4.0",
        "license_url": "https://creativecommons.org/licenses/by-sa/4.0/",
        "attribution": "Slava0576, Обрядовий калач.jpg, Wikimedia Commons.",
    },
    {
        "id": "commons-russian-round-bread",
        "class_candidate": "kalach",
        "title": "Русский круглый хлеб.jpg",
        "url": "https://upload.wikimedia.org/wikipedia/commons/3/3b/%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9_%D0%BA%D1%80%D1%83%D0%B3%D0%BB%D1%8B%D0%B9_%D1%85%D0%BB%D0%B5%D0%B1.jpg",
        "landing_url": "https://commons.wikimedia.org/wiki/File:%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9_%D0%BA%D1%80%D1%83%D0%B3%D0%BB%D1%8B%D0%B9_%D1%85%D0%BB%D0%B5%D0%B1.jpg",
        "creator": "Пётр Барчуков",
        "license": "CC BY-SA 4.0",
        "license_url": "https://creativecommons.org/licenses/by-sa/4.0/",
        "attribution": "Пётр Барчуков, Русский круглый хлеб.jpg, Wikimedia Commons.",
    },
]


def download(url):
    request = Request(url, headers={"User-Agent": UA})
    with urlopen(request, timeout=45) as response:
        return response.read(24 * 1024 * 1024 + 1)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    report = []
    for source in SOURCES:
        item = dict(source)
        try:
            data = download(source["url"])
            if len(data) > 24 * 1024 * 1024:
                raise ValueError("download exceeds 24 MB")
            with Image.open(BytesIO(data)) as opened:
                image = ImageOps.exif_transpose(opened).convert("RGB")
                if min(image.size) < 180:
                    raise ValueError("image is too small")
                original_size = image.size
                image.thumbnail((960, 960), Image.Resampling.LANCZOS)
                output = OUT / (source["id"] + ".jpg")
                image.save(output, "JPEG", quality=90, optimize=True)
            item["path"] = output.relative_to(ROOT).as_posix()
            item["original_dimensions"] = list(original_size)
            item["review_status"] = "downloaded; not added to training manifest"
        except (OSError, ValueError, UnidentifiedImageError) as exc:
            item["error"] = str(exc)
            item["review_status"] = "download failed"
        report.append(item)
    REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\\n", encoding="utf-8")
    print(json.dumps({
        "downloaded": sum("path" in item for item in report),
        "failed": sum("error" in item for item in report),
        "items": [{"id": item["id"], "path": item.get("path"), "error": item.get("error")} for item in report],
    }, ensure_ascii=False))


if __name__ == "__main__":
    main()
