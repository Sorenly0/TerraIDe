"""Fetch real classroom photos locally. Do not commit the originals."""
import argparse
import hashlib
import ipaddress
import json
import re
import socket
import time
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from threading import Lock
from urllib.parse import urlsplit, quote
from urllib.request import build_opener, HTTPRedirectHandler, Request

from audit_all_photos import ROOT, KEYS, fingerprint, decode_image

DATA = ROOT / "dataset"
CACHE = DATA / "classroom_cache"
SOURCES = DATA / "linked_photos.json"
locks = defaultdict(Lock)


def public_url(url):
    p = urlsplit(url)
    if p.scheme != "https" or not p.hostname or p.username or p.password or p.port not in (443, None):
        raise ValueError("Invalid source")
    for addr in socket.getaddrinfo(p.hostname, 443):
        if not ipaddress.ip_address(addr[4][0]).is_global:
            raise ValueError("Source must be public")
    return quote(url, safe=":/?%&=+#,@!$'()*;~[]")


class Redirects(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, hdrs, newurl):
        return super().redirect_request(req, fp, code, msg, hdrs, public_url(newurl))


def fetch(url, limit=9500000):
    req = Request(public_url(url), headers={"User-Agent":"Mozilla/5.0 (compatible; TerraIDeBakery/2.0; +https://github.com/Sorenly0/TerraIDe)"})
    with locks[urlsplit(url).hostname]:
        with build_opener(Redirects).open(req, timeout=9) as f:
            data = f.read(limit + 1)
        time.sleep(.17)
    if len(data) > limit:
        raise ValueError("oversized")
    return data


def records():
    data = json.loads(SOURCES.read_text(encoding="utf-8"))
    seen = set()
    for r in data["photos"]:
        digest = r["sha256"]
        if not re.fullmatch("[0-9a-f]{64}", digest) or digest in seen or r["category"] not in KEYS:
            raise ValueError("Invalid photo record")
        seen.add(digest)
        yield dict(r, id="linked_" + digest, split="train_extra",
                   image=(CACHE / (digest + ".img")).relative_to(ROOT).as_posix())


def check(raw, r):
    if hashlib.sha256(raw).hexdigest() != r["sha256"]:
        raise ValueError("source changed")
    photo, _ = decode_image(raw)
    if min(photo.size) < 160:
        raise ValueError("image too small")
    photo.thumbnail((512, 512))
    return fingerprint(photo)


def download(r):
    path = ROOT / r["image"]
    try:
        if path.exists():
            check(path.read_bytes(), r)
            return True
        for attempt in range(2):
            try:
                raw = fetch(r["image_source_url"])
                break
            except OSError:
                if attempt:
                    raise
                time.sleep(2)
        check(raw, r)
        pending = path.with_suffix(".part")
        pending.write_bytes(raw)
        pending.replace(path)
        return True
    except (OSError, ValueError, SyntaxError) as exc:
        print("Unavailable", r["id"], type(exc).__name__, flush=True)
        return False


def linked_rows(rows):
    """Use only hash-verified files, never a URL or a vector by itself."""
    present = [r for r in records() if (ROOT / r["image"]).is_file()]
    if not present:
        return []
    hashes = set()
    paths = [ROOT / r["image"] for r in rows if r.get("image")]
    paths.extend((DATA / "outside_holdout").glob("*.jpg"))
    paths.extend((DATA / "apple_tests").glob("*.jpg"))
    for path in paths:
        photo, _ = decode_image(path.read_bytes())
        hashes.add(fingerprint(photo))
    counts = Counter(r["category"] for r in rows if r.get("image")
                     and r["split"] in ("train", "train_extra") and not r.get("audit_duplicate"))
    extra = []
    for r in present:
        if counts[r["category"]] >= 50:
            continue
        try:
            value = check((ROOT / r["image"]).read_bytes(), r)
        except (OSError, ValueError):
            print("Excluded changed file", r["id"])
            continue
        if any((value ^ old).bit_count() < 5 for old in hashes):
            print("Excluded duplicate", r["id"])
            continue
        hashes.add(value)
        counts[r["category"]] += 1
        extra.append(r)
    return extra


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--all", action="store_true", help="Also check reserve sources")
    args = parser.parse_args()
    CACHE.mkdir(exist_ok=True)
    sources = list(records())
    primary = [r for r in sources if not r.get("reserve")]
    rows = json.loads((DATA / "manifest.json").read_text(encoding="utf-8"))
    with ThreadPoolExecutor(max_workers=8) as pool:
        results = list(pool.map(download, sources if args.all else primary))
        if not args.all:
            accepted = linked_rows(rows)
            count = Counter(r["category"] for r in accepted)
            needed = Counter(r["category"] for r in primary) - count
            reserves = [r for r in sources if r.get("reserve") and r["category"] in needed]
            results.extend(pool.map(download, reserves))
    print("Verified downloads", sum(results), "/", len(results), flush=True)


if __name__ == "__main__":
    main()
