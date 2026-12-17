"""Screen primary photos on named product and recipe pages. No image uploads."""
import hashlib
import ipaddress
import json
import re
import socket
import time
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor, as_completed
from html.parser import HTMLParser
from pathlib import Path
from threading import Lock
from urllib.parse import urljoin, urlsplit, quote
from urllib.request import build_opener, HTTPRedirectHandler, Request

import numpy as np
from PIL import ImageOps
from audit_all_photos import ROOT, KEYS, fingerprint, decode_image
from classifier import Encoder

DATA = ROOT / "dataset"
locks = defaultdict(Lock)
page_locks=defaultdict(Lock)
docs={}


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
        with build_opener(Redirects).open(req, timeout=6) as f:
            data = f.read(limit + 1)
        time.sleep(.17)
    if len(data) > limit:
        raise ValueError("oversized")
    return data


class Page(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links, self.plain, self.meta = [], [], []
        self.gallery=[]
    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        prop = (a.get("property") or a.get("name") or a.get("itemprop") or "").lower()
        if prop in ("og:image","og:image:url","og:image:secure_url","twitter:image","image","twitter:image:src") or a.get("rel")=="image_src":
            self.meta.append(a.get("content") or a.get("href") or a.get("src"))
        if tag=="img":
            src=a.get("data-src") or a.get("src") or ""
            alt=a.get("alt") or a.get("title") or ""
            self.gallery.append((src,alt))
            if re.search("сайк|саечк|хл[еі]б|сушки|сушечки|калач|корова[йю]|каравай|лавaш|лаваш|lavash|pita bread|пита |батон",alt,re.I):
                self.links.append(src)
            if re.search("product-image|recipe-image|recipe__photo|product__image|product.gallery|main.photo|mainimage|product.photo|recipe-photo",a.get("class") or "",re.I):
                self.plain.append(src)


def photos(item):
    i,(key,page,title,*pos)=item
    try:
        if pos and isinstance(pos[0],str):
            raw=fetch(pos[0])
            photo,_=decode_image(raw)
            if min(photo.size)<160:return
            photo.thumbnail((512,512))
            return i,key,pos[0],hashlib.sha256(raw).hexdigest(),photo,title
        with page_locks[page]:
            if page not in docs: docs[page]=fetch(page,4000000)
            doc=docs[page]
        p=Page()
        p.feed(doc.decode("utf-8","replace"))
        candidates=p.meta[:2]+p.links[:1]+p.plain[:1]
        if "hlebopechka.ru/a/" in page and "topic=" in page:
            candidates.insert(0,"https://hlebopechka.ru/forum/result-photo/"+page.split("topic=")[1].split(".")[0]+".webp")
        if pos:
            pattern={"saika":"сайк[аиу]|саечки", "sushka":"сушки|сушек|сушечки", "borodinsky":"бородинск", "darnitsky":"дарницк", "karavay":"каравай|коровай", "kalach":"калач"}[key]
            items=[(url,alt) for url,alt in p.gallery if re.search(pattern,alt,re.I) and not re.search("упаковк|батон|орнамент|закуск|рисунок|из сушек|из хлеба|начинк",alt,re.I)]
            items=list(dict.fromkeys(items))
            if len(items)<=pos[0]:return
            candidates=[items[pos[0]][0]]
            title=items[pos[0]][1]
        attempts=set()
        for src in candidates:
            if not src or len(src)>1000 or re.search(r"logo|noimage|placeholder|avatar|favicon|banner|\.svg",src,re.I):
                continue
            url=urljoin(page,src).split("#")[0].replace('http://','https://',1)
            if url in attempts: continue
            attempts.add(url)
            try:
                raw=fetch(url)
                photo,_=decode_image(raw)
                if min(photo.size)<160 or max(photo.size)/min(photo.size)>2.35: continue
                photo.thumbnail((512,512))
                return i,key,url,hashlib.sha256(raw).hexdigest(),photo,title
            except Exception:
                continue
    except Exception:
        pass


def main():
    pages=json.loads((DATA/"shortlist.json").read_text())
    rows=json.loads((DATA/"manifest.json").read_text())+json.loads((DATA/"outside_holdout.json").read_text())
    model=Encoder()
    with np.load(ROOT/"models/heads.npz",allow_pickle=False) as h:
        names=h["labels"]
        other=h["other"]
        centers=h["linear_centers"]
    hashes=set()
    packaging=[]
    for r in rows:
        if not r.get("image"):continue
        photo,_=decode_image((ROOT/r["image"]).read_bytes())
        hashes.add(fingerprint(photo))
        if r["split"]=="excluded_packaging" and len(packaging)<50:
            packaging.append(model.encode(photo))
    packs=np.array(packaging)
    stats=Counter()
    vectors=[]
    with ThreadPoolExecutor(max_workers=14) as pool:
        jobs=list(enumerate(pages))
        import random
        random.Random(64).shuffle(jobs)
        futures=[pool.submit(photos,x) for x in jobs]
        for future in as_completed(futures):
            data=future.result()
            if not data:continue
            i,key,url,digest,photo,title=data
            if key not in KEYS:continue
            h=fingerprint(photo)
            if min((h^old).bit_count() for old in hashes)<5:continue
            hashes.add(h)
            v=model.encode(photo)
            if vectors and max(np.stack(vectors)@v)>.977:continue
            vectors.append(v)
            text=names@v
            sims=centers@v
            scores=text+.32*sims
            target=KEYS.index(key)
            top=np.argsort(-scores)[:3]
            info=[i,url,digest,format(h,"016x"),[KEYS[j] for j in top]]
            info+=[round(float(n),4) for n in (text.max()-(other@v).max(),sims[target],(packs@v).max(),scores.max()-scores[target])]
            info.append(title[:60])
            print("CASE",json.dumps(info,ensure_ascii=True,separators=(",",":")))
            stats[key]+=1
    print("Summary",dict(stats))


if __name__=="__main__":
    main()
