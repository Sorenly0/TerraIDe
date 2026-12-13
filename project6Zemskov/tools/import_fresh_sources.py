import hashlib
import json
import re
from html.parser import HTMLParser
from io import BytesIO
from pathlib import Path
from urllib.parse import urljoin, urlsplit
from urllib.request import Request, urlopen
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "dataset/manifest.json"
SOURCES = [
    ("saika", "Сайки с изюмом", "https://www.gastronom.ru/recipe/31382/sajki-sdobnye-s-izjumom", False),
    ("saika", "Сайки с заварным кремом", "https://www.edimdoma.ru/retsepty/86587-sayki-s-zavarnym-kremom", False),
    ("saika", "Сайки цельнозерновые с изюмом", "https://realcooks.ru/vypechka/bulochki/bulochki-saechki-tselnozernovye-s-izyumom", False),
    ("saika", "Филипповские сайки с изюмом", "https://www.gotovim.ru/sbs/saykasizumom.shtml", True),
    ("brioche", "Classic Brioche", "https://www.kingarthurbaking.com/recipes/classic-brioche-recipe", False),
    ("brioche", "Brioche Buns", "https://www.kingarthurbaking.com/recipes/brioche-buns-recipe", False),
    ("brioche", "Brioche", "https://www.kingarthurbaking.com/recipes/brioche-recipe", False),
    ("brioche", "Булочки Бриошь", "https://finecooking.ru/recipe/bulochki-briosh", False),
    ("brioche", "Французские булочки бриошь с изюмом", "https://www.iamcook.ru/showrecipe/1711", False),
    ("brioche", "Brioche à Tête", "https://www.marthastewart.com/864487/brioche-tete", False),
    ("brioche", "Brioche à tête", "https://www.cuisinealafrancaise.com/fr/recettes/desserts-et-boulangerie/boulangerie/brioche-a-tete.html", False),
    ("brioche", "Brioches à Tête", "https://www.pbs.org/food/recipes/brioches-tete", True),
    ("ciabatta", "Хлеб Чиабатта", "https://www.iamcook.ru/showrecipe/4075", False),
    ("ciabatta", "Итальянская чиабатта", "https://www.iamcook.ru/showrecipe/19657", False),
    ("ciabatta", "Итальянский хлеб чиабатта", "https://finecooking.ru/recipe/italjanskij-hleb-chiabatta", False),
    ("ciabatta", "Чиабатта на закваске", "https://finecooking.ru/recipe/chiabatta-na-zakvaske", True),
    ("kalach", "Калач московский", "https://www.gastronom.ru/recipe/9482/kalach-moskovskij", False),
    ("kalach", "Московский калач", "https://nevcbs.spb.ru/bez-rubriki/recept-moskovskogo-kalacha/", True),
]

class Metadata(HTMLParser):
    def __init__(self):
        super().__init__()
        self.images = []
    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == "meta" and (a.get("property") or a.get("name") or "").lower() in ("og:image", "og:image:secure_url", "twitter:image", "twitter:image:src"):
            if a.get("content"): self.images.append(a["content"])
        if tag == "link" and a.get("rel") == "image_src" and a.get("href"):
            self.images.append(a["href"])

def get(url, limit, referer=None):
    if urlsplit(url).scheme not in ("http","https"): raise ValueError("Non-HTTP image URL")
    headers={"User-Agent":"Mozilla/5.0 (compatible; BakeryClassroomDataset/2.0)"}
    if referer: headers["Referer"]=referer
    with urlopen(Request(url, headers=headers), timeout=18) as res:
        data=res.read(limit+1)
        if len(data)>limit: raise ValueError("Response too large")
        return data

def canonical(url):
    u=urlsplit(url)
    return (u.hostname or "").removeprefix("www.")+u.path.rstrip("/")

def main():
    rows=json.loads(MANIFEST.read_text(encoding="utf-8"))
    seen_sources={canonical(r.get("source","")) for r in rows}
    seen_images={canonical(r.get("image_source_url","")) for r in rows}
    report=[]
    for category,title,page,reserve in SOURCES:
        record={"category":category,"page":page,"reserve":reserve}
        if canonical(page) in seen_sources:
            report.append(dict(record,status="existing_source"));continue
        try:
            parser=Metadata()
            parser.feed(get(page,4*1024*1024).decode("utf-8",errors="replace"))
            candidates=list(dict.fromkeys(urljoin(page,u) for u in parser.images))
            for url in candidates:
                if canonical(url) in seen_images:continue
                try:
                    raw=get(url,20*1024*1024,page)
                    with Image.open(BytesIO(raw)) as original:
                        if original.width*original.height>32_000_000:raise ValueError("Image too large")
                        photo=ImageOps.exif_transpose(original).convert("RGB")
                    if min(photo.size)<160:raise ValueError("Image too small")
                    photo.thumbnail((800,800),Image.Resampling.LANCZOS)
                    key="freshweb_"+category+"_"+hashlib.sha256(page.encode()).hexdigest()[:16]
                    path=ROOT/"dataset/photos"/category/(key+".jpg")
                    path.parent.mkdir(parents=True,exist_ok=True)
                    photo.save(path,"JPEG",quality=92)
                    rows.append({"id":key,"category":category,"title":title,"source":page,"image_source_url":url,
                                 "author":"Source page contributor; see source","group":"freshweb:"+canonical(page),
                                 "license":"Rights not verified; private classroom review only",
                                 "image":path.relative_to(ROOT).as_posix(),"split":"independent_review" if reserve else "pending_review",
                                 "source_note":"Source metadata only; not manually verified. Independent reserve is excluded from training."})
                    seen_sources.add(canonical(page));seen_images.add(canonical(url))
                    report.append(dict(record,status="downloaded_for_review",id=key,image=url))
                    break
                except Exception as exc:
                    record["last_image_error"]=str(exc)
            else:report.append(dict(record,status="no_usable_image"))
        except Exception as exc:report.append(dict(record,status="download_failed",error=str(exc)))
    MANIFEST.write_text(json.dumps(rows,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    (ROOT/"dataset/fresh_web_import.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("New source imports:",sum(r["status"]=="downloaded_for_review" for r in report),flush=True)

if __name__=="__main__":
    main()
