import json
import re
from collections import Counter
from hashlib import sha1
from html.parser import HTMLParser
from urllib.parse import quote, urljoin, urlsplit
from urllib.request import Request, urlopen
import import_targeted_photos as targeted
import import_unwrapped_web_photos as importer

TERMS = {"baton":"батон нарезной","baguette":"багет хлеб","ciabatta":"чиабатта","saika":"сайка хлеб","brioche":"бриошь","kalach":"калач хлеб","borodinsky":"бородинский хлеб","darnitsky":"дарницкий хлеб","toast":"тостовый хлеб","karavay":"каравай хлеб","croissant":"круассаны","plushka":"плюшка московская","vatrushka":"ватрушки","pirozhok":"пирожки печеные","poppy":"булочки с маком","cinnamon":"булочки с корицей","bublik":"бублики","sushka":"сушки домашние","pretzel":"брецели","donut":"пончики","lavash":"лаваш тонкий","pita":"пита хлеб","focaccia":"фокачча","kulich":"кулич"}
MATCH = {"baton":"батон","baguette":"багет","ciabatta":"чиабат","saika":"сайк","brioche":"бриош","kalach":"калач","borodinsky":"бородинск","darnitsky":"дарницк","toast":"тостов","karavay":"каравай","croissant":"круассан","plushka":"плюшк","vatrushka":"ватруш","pirozhok":"пирожк|пирожок","poppy":"мак","cinnamon":"кориц","bublik":"бублик","sushka":"сушк","pretzel":"брецел|бретцел","donut":"пончик","lavash":"лаваш","pita":"пита","focaccia":"фокач","kulich":"кулич"}
BAD = re.compile(r"салат|бутерброд|суп|пицц|сэндвич|шаурм|закуск|сухар|чипс|из лаваша|из сушек|из батона|из багета|из бубликов|королевская ватрушка|ленивая ватрушка|торт|пирог с|с мясом в пите",re.I)

class Page(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links=[]
        self.href=None
        self.text=[]
        self.meta={}
    def handle_starttag(self,tag,attrs):
        attrs=dict(attrs)
        if tag=="a":
            self.href=attrs.get("href")
            self.text=[]
        if tag=="meta":
            key=attrs.get("property",attrs.get("name","")).lower()
            if key and attrs.get("content"): self.meta.setdefault(key,attrs["content"])
    def handle_data(self,data):
        if self.href:self.text.append(data)
    def handle_endtag(self,tag):
        if tag=="a" and self.href:
            self.links.append((self.href," ".join(self.text).strip()))
            self.href=None

def get(url):
    req=Request(url,headers={"User-Agent":importer.USER_AGENT,"Accept":"text/html"})
    with urlopen(req,timeout=12) as res:
        if urlsplit(res.geturl()).hostname not in ("ovkuse.ru","www.ovkuse.ru"):
            raise ValueError("unexpected host")
        p=Page()
        p.feed(res.read(3_000_000).decode("utf-8",errors="replace"))
        return p

def main():
    rows=json.loads(importer.MANIFEST_PATH.read_text(encoding="utf-8"))
    seen={str(r.get("source","")).rstrip("/") for r in rows}
    counts=Counter(r["category"] for r in rows if r.get("image") and r["split"] in ("train","train_extra","pending_review"))
    report={}
    for key,term in TERMS.items():
        limit=max(0,60-counts[key])
        sources=[]
        try:
            catalog="https://ovkuse.ru/catalog/"+quote(term.replace(" ","+"),safe="")
            for link,label in get(catalog).links:
                if len(sources)>=limit:break
                page=urljoin(catalog,link).split("?")[0].rstrip("/")
                if urlsplit(page).hostname not in ("ovkuse.ru","www.ovkuse.ru") or not re.fullmatch(r"/recipes/\d+",urlsplit(page).path) or page in seen:
                    continue
                if not re.search(MATCH[key],label,re.I) or BAD.search(label):continue
                try:
                    p=get(page)
                    title=p.meta.get("og:title","")
                    if not re.search(MATCH[key],title,re.I) or BAD.search(title):continue
                    if key=="poppy" and not re.search(r"булоч|рулет",title,re.I):continue
                    if key=="cinnamon" and not re.search(r"булоч|синнабон",title,re.I):continue
                    if key in ("darnitsky","borodinsky","toast","karavay") and "хлеб" not in title.lower() and key!="karavay":continue
                    url=p.meta.get("og:image:secure_url") or p.meta.get("og:image")
                    if not url:continue
                    url=urljoin(page,url)
                    if urlsplit(url).scheme!="https":continue
                    identifier="catalog_"+key+"_"+sha1(page.encode()).hexdigest()[:14]
                    sources.append(dict(id=identifier,class_id=key,title=title,url=url,page=page,author="Recipe contributor",group=page,note="Recipe title matched; main photo requires visual review.",metadata_only=True))
                    seen.add(page)
                except Exception:continue
        except Exception as exc:
            report[key]={"error":str(exc)}
        if sources:
            importer.SOURCES=sources
            importer.main()
        report.setdefault(key,{})["candidate_sources"]=len(sources)
        print(key,len(sources),flush=True)
    (importer.DATASET/"recipe_catalog_report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
if __name__=="__main__":
    main()
