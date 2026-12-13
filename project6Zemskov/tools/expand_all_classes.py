import json
import re
import time
from collections import Counter
from hashlib import sha1
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from pathlib import Path
import download_commons_dataset as commons

ROOT=commons.ROOT
DATASET=commons.DATASET
CONFIG=DATASET/"expanded_sources.json"
REPORT=DATASET/"expanded_import_report.json"
BAD=re.compile(r"baton rouge|kalach-na-don|памятник|sandwich|burger|shawarma|kebab|falafel|soup|salad|ingredients|oil painting|art installation|monument|preparation|museum|baking process|dough ready|after second rise|city of|packag|wrapper|logo|drawing|illustration|recipe step|dough preparation|uncooked|raw dough|diagram|stamp|coin|label|museum model|упаков|рисунок|логотип|сырой тест",re.I)

def api(**params):
    params.update(action="query",format="json",formatversion=2)
    url=commons.API+"?"+urlencode(params)
    request=Request(url,headers={"User-Agent":commons.USER_AGENT})
    for retry in range(3):
        try:
            with urlopen(request,timeout=25) as response:
                return json.load(response)
        except Exception:
            if retry==2: raise
            time.sleep(2*(retry+1))

def discover(details):
    names={}
    category=details.get("category")
    if category:
        continuation={}
        for _ in range(3):
            try:
                data=api(list="categorymembers",cmtitle="Category:"+category,cmtype="file",cmlimit=100,**continuation)
            except Exception as exc:
                print("Category discovery failed",category,str(exc),flush=True)
                break
            for x in data.get("query",{}).get("categorymembers",[]):
                names[x["title"]]="category"
            continuation=data.get("continue",{})
            if not continuation: break
            time.sleep(.5)
    for term in details["terms"]:
        try:
            continuation={}
            for _ in range(3):
                data=api(list="search",srnamespace=6,srsearch=term,srlimit=50,**continuation)
                for x in data.get("query",{}).get("search",[]):
                    names.setdefault(x["title"],"search")
                continuation=data.get("continue",{})
                if not continuation:break
                time.sleep(.5)
        except Exception as exc:
            print("Search failed",term,str(exc),flush=True)
        time.sleep(.5)
    match=re.compile(details["match"],re.I)
    return [(t.removeprefix("File:"),origin) for t,origin in names.items()
            if match.search(t) and not BAD.search(t) and re.search(r"\.(jpg|jpeg|png|webp)$",t,re.I)]

def count_photos(rows, key, splits):
    return sum(1 for r in rows if r.get('category') == key and r.get('image') and r.get('split') in splits)


def main():
    conf=json.loads(CONFIG.read_text(encoding="utf-8"))
    rows=json.loads(commons.MANIFEST_PATH.read_text(encoding="utf-8"))
    existing={str(r.get("title","")).casefold() for r in rows}
    existing_ids={r["id"] for r in rows}
    groups={(r["category"],str(r.get("group") or r.get("author") or r["id"]).strip().casefold()) for r in rows if r.get("image")}
    hashes=commons.existing_hashes()
    report={"target_training":conf["target_training"],"target_test":conf["target_test"],"classes":{}}
    order=conf["priority"]+[k for k in conf["classes"] if k not in conf["priority"]]
    for key in order:
        cfg=conf["classes"][key]
        train=count_photos(rows,key,("train","train_extra"))
        test=count_photos(rows,key,("test","new_test"))
        pending=count_photos(rows,key,("pending_review",))
        limit=max(0,max(0,conf["target_training"]-train)+max(0,conf["target_test"]-test)-pending)
        entry={"training_before":train,"test_before":test,"pending_before":pending,"downloaded":0,"errors":[]}
        report["classes"][key]=entry
        if not limit: continue
        try:
            candidates=discover(cfg)
        except Exception as exc:
            entry["errors"].append(str(exc));continue
        candidates=[(title,origin) for title,origin in candidates if title.casefold() not in existing]
        entry["discovered"]=len(candidates)
        for start in range(0,len(candidates),20):
            if entry["downloaded"]>=limit:break
            batch=candidates[start:start+20]
            try: metadata=commons.fetch_metadata([t for t,_ in batch])
            except Exception as exc:
                entry["errors"].append(str(exc));continue
            for title,origin in batch:
                if entry["downloaded"]>=limit:break
                info=metadata.get("File:"+title)
                if not info:continue
                ext=info.get("extmetadata",{})
                license=commons.metadata_value(ext,"LicenseShortName")
                if not commons.allowed_license(license):continue
                author=commons.metadata_value(ext,"Artist") or str(info.get("user","unknown"))
                group=(key,author.strip().casefold())
                if group in groups:continue
                if BAD.search(commons.metadata_value(ext,"ImageDescription")):continue
                identifier="expanded_"+sha1((key+"\n"+title).encode()).hexdigest()[:16]
                if identifier in existing_ids:continue
                try:
                    url=info.get("thumburl") or info.get("url")
                    if not url:continue
                    photo,jpeg=commons.prepare_image(commons.request_bytes(url))
                    ph=commons.average_hash(photo)
                    if any(commons.hash_distance(ph,h)<=3 for h in hashes):continue
                    relative=Path("dataset/photos")/key/(identifier+".jpg")
                    dest=ROOT/relative
                    dest.parent.mkdir(parents=True,exist_ok=True)
                    dest.write_bytes(jpeg)
                    rows.append({"id":identifier,"category":key,"title":title,"source":commons.commons_page_url(title),"author":author,"license":license,"license_url":commons.metadata_value(ext,"LicenseUrl"),"image":relative.as_posix(),"split":"pending_review","group":author,"source_note":"Openly licensed candidate discovered by exact class-name match; visual review still required.","discovery":origin})
                    existing.add(title.casefold());existing_ids.add(identifier);groups.add(group);hashes.append(ph)
                    entry["downloaded"]+=1
                except Exception as exc:
                    entry["errors"].append(title+": "+str(exc))
                time.sleep(.7)
        commons.MANIFEST_PATH.write_text(json.dumps(rows,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
        REPORT.write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
        print(key,entry["downloaded"],flush=True)
    REPORT.write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")

if __name__=="__main__":
    main()
