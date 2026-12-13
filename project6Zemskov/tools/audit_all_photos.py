import hashlib
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path
import numpy as np
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT))
from classifier import decode_image, KEYS

MANIFEST=ROOT/"dataset/manifest.json"
REPORT=ROOT/"dataset/full_photo_audit.json"
TRAIN={"train","train_extra"}
TEST={"test","new_test","outside_test"}
BAD=re.compile(r"baton rouge|monument|painting|drawing|illustration|museum|packag|wrapper|logo|raw dough|uncooked|preparation|ingredients|sandwich|burger|hot dog|shawarma|kebab|falafel|soup|salad|breakfast|pudding|french toast|pastrami|tartare|tahdig|simit|roscon|симит|роскон|упаков|памятник|рисунок|логотип|сырой тест|сэндвич|бутерброд|шаурм|салат|пицц|чипс|сухар|из лаваша|из баранок|из сушек|из батона|из багета|похож на|королевская ватрушка|ленивая ватрушка|торт|пирог с|с мясом в пите",re.I)
NEGATIVE=[
"a photograph of a sandwich filled with meat cheese and vegetables",
"a plate of a cooked meal with bread as an accompaniment",
"packaged bread in a plastic bag with a printed label",
"raw unbaked dough or ingredients on a kitchen counter",
"a photograph of a person, building, map, sign, drawing or unrelated object",
"a collage or a screenshot of a website with several photos and text",
"a cake, pizza, pancake, cookie, tart or unrelated pastry",
"a sheet of cardboard, paper, cloth or a household object"
]
PATTERNS={
"baton":r"батон|batonas|baton.*bread|bread.*baton",
"baguette":r"багет|baguette|bagiet",
"ciabatta":r"чиабат|ciabatt",
"saika":r"сайк|saika|sayka",
"brioche":r"бриош|brioche",
"kalach":r"калач|kalach|kalatsch|kolacz",
"borodinsky":r"бородин|borodin",
"darnitsky":r"дарниц|darnits",
"toast":r"тостов|хлеб для тостов|sandwich bread|pullman|shokupan|pain de mie",
"karavay":r"каравай|korovai|karavay|коровай",
"croissant":r"круассан|croissant",
"plushka":r"плюшк|plyushk|plushk",
"vatrushka":r"ватруш|vatrush|vatrus",
"pirozhok":r"пирожк|пирожок|pirozh|piroj|pirosh",
"poppy":r"булоч.*мак|маков.*булоч|poppy.seed (bun|roll|bread)|mohnschneck",
"cinnamon":r"булоч.*кориц|синнабон|cinnamon (roll|bun)|kanelbull",
"bublik":r"бублик|bublik|bagel",
"sushka":r"сушк|sushk|sooshk",
"pretzel":r"брецел|бретцел|pretzel|brezel|bretzel|brezn",
"donut":r"пончик|donut|doughnut",
"lavash":r"лаваш|lavash|lavaş|lavasi",
"pita":r"\bpita\b|\bpitta\b|\bпита\b",
"focaccia":r"фокач|focaccia",
"kulich":r"кулич|kulich|kulitsch"
}
def group(row):
    title=str(row.get("title",""))
    author=re.search(r"пошаговый от (.+?)\s*[-–]\s*Овкусе",title,re.I)
    if author:
        name=re.sub(r"[^\w ]","",author[1].casefold())
        name=re.sub(r"\b(амбассадор|ambassador)\b","",name).strip()
        if name:return "ovkuse-author:"+ " ".join(name.split())
    return str(row.get("group") or row.get("author") or row["id"]).strip().casefold()

def fingerprint(image):
    small=np.asarray(ImageOps.grayscale(image).resize((9,8),Image.Resampling.LANCZOS))
    a=small[:,1:]>small[:,:-1]
    return int.from_bytes(np.packbits(a).tobytes(),"big")

def title_ok(row):
    title=re.split(r"\s+\d+\s*ккал|\s*рецепт с фото",str(row.get("title","")),maxsplit=1,flags=re.I)[0]
    # Sandwich bread is the name of the unfilled loaf; do not reject this phrase.
    clean=re.sub(r"sandwich bread","white loaf",title,flags=re.I) if row["category"]=="toast" else title
    if BAD.search(clean):return False
    return bool(re.search(PATTERNS[row["category"]],title,re.I))

REVIEWED_ACCEPT = [
    "catalog_brioche_40b25a5bcfcbd9",
    "catalog_brioche_411138fe911862",
    "catalog_brioche_705dc8c2fff685",
    "catalog_brioche_a9c239ce3826e4",
    "catalog_brioche_5a78bbda778845",
    "catalog_brioche_9725875ff58a79",
    "catalog_saika_23b2d05c9639ea",
    "catalog_saika_c4f7243f94b539",
    "catalog_saika_5edd188c97e9cd",
    "catalog_saika_b72e41118009b2",
    "catalog_lavash_b82edf0d580a74",
    "catalog_lavash_49187dbd656ed5",
    "catalog_lavash_ff1e87d873a5f4",
    "catalog_lavash_9e72f2aaeb84a9",
    "catalog_lavash_48e934594b1673",
    "catalog_ciabatta_d635f3e0fce40a",
    "catalog_ciabatta_27a475fada8682",
    "catalog_ciabatta_8fe3a448ed28c3",
    "catalog_ciabatta_8c8546c55d7583",
    "catalog_vatrushka_40b939ec467542",
    "catalog_vatrushka_4b6e5af1efd21a",
    "catalog_vatrushka_c393f9f4be559e",
    "catalog_vatrushka_74966b40ad021c",
    "catalog_plushka_3c881d50a6bffd",
    "catalog_plushka_2762e1d12d1a71",
    "catalog_plushka_1afb4f96c5e093",
    "catalog_plushka_75a8d12e087ea7",
    "catalog_plushka_0c9ff36d3e0ccc",
    "targeted_baton_edim120100",
    "targeted_baton_edim48442",
    "catalog_kalach_39ecbabaeb2ba3",
    "catalog_kalach_6631df034e40ea"
]
REVIEWED_REJECT = [
    "catalog_brioche_34b98e5a926884",
    "catalog_brioche_2968eaeda7ee99",
    "catalog_brioche_3f9d50cdbcb683",
    "catalog_lavash_0d466f915af7af"
]

def main():
    rows=json.loads(MANIFEST.read_text(encoding="utf-8"))
    report={"method":"metadata, exact/difference hash, independent CLIP visual screening; automatic labels are weak training only, not manual verification","items":[]}
    seen=[]; raw_seen={}; candidates=[]
    held_groups={(r["category"],group(r)) for r in rows if r["split"] in TEST}
    manual_accepted=Counter()
    # Existing verified train photos take precedence over evaluation duplicates, then pending.
    order=sorted(rows,key=lambda r:0 if r["split"] in TRAIN or r["split"]=="outside_train" else 1 if r["split"] in TEST else 2)
    for r in order:
        if not r.get("image") or r["split"] not in TRAIN|TEST|{"outside_train","pending_review","weak_train"}:continue
        original=r["split"]
        try:
            raw=(ROOT/r["image"]).read_bytes()
            photo,_=decode_image(raw)
            if min(photo.size)<120:raise ValueError("short side under 120 pixels")
        except Exception as exc:
            if original in {"pending_review","weak_train"}:r["split"]="excluded_invalid"
            else:raise RuntimeError("Invalid existing dataset image: "+r["id"]) from exc
            report["items"].append({"id":r["id"],"result":"invalid","reason":str(exc)})
            continue
        sha=hashlib.sha256(raw).hexdigest(); dh=fingerprint(photo)
        duplicate=raw_seen.get(sha) or next((i for h,i in seen if (h^dh).bit_count()<=3),None)
        if duplicate:
            if original in TEST:
                # A verified holdout that duplicates training cannot measure generalization.
                r["split"]="excluded_duplicate"
            elif original in {"pending_review","weak_train"}:r["split"]="excluded_duplicate"
            # Retain original training labels, but prevent duplicate weighting in training.
            else:r["audit_duplicate"]=duplicate
            report["items"].append({"id":r["id"],"result":"duplicate","of":duplicate,"previous_split":original})
            continue
        raw_seen[sha]=r["id"];seen.append((dh,r["id"]))
        if original not in {"pending_review","weak_train"}:continue
        if r["id"] in REVIEWED_REJECT:
            r["split"]="excluded_wrong_subject"
            report["items"].append({"id":r["id"],"result":"excluded_wrong_subject","reason":"Visual review: prepared dish or filled wrap rather than plain bread."})
            continue
        if r["id"] in REVIEWED_ACCEPT and (r["category"],group(r)) not in held_groups:
            r["split"]="train_extra"
            r["visual_review"]="manual_image_and_title"
            r["source_note"]="Visually checked finished unwrapped product and named source; training only."
            manual_accepted[r["category"]]+=1
            report["items"].append({"id":r["id"],"category":r["category"],"result":"manual_train_extra"})
            continue
        if not title_ok(r):
            r["split"]="pending_review"
            report["items"].append({"id":r["id"],"result":"metadata_uncertain"})
            continue
        candidates.append(r)
    import torch
    from transformers import CLIPModel,CLIPProcessor
    torch.set_num_threads(2)
    name="openai/clip-vit-base-patch32"
    processor=CLIPProcessor.from_pretrained(name)
    reviewer=CLIPModel.from_pretrained(name).eval()
    classes=json.loads((ROOT/"classes.json").read_text(encoding="utf-8"))
    prompts=[p for c in classes for p in c["prompts"][:4]]+NEGATIVE
    sizes=[len(c["prompts"][:4]) for c in classes]
    with torch.inference_mode():
        txt=reviewer.get_text_features(**processor(text=prompts,return_tensors="pt",padding=True,truncation=True))
        txt=torch.nn.functional.normalize(txt,dim=-1)
    held={(r["category"],group(r)) for r in rows if r["split"] in TEST}
    strong=Counter(r["category"] for r in rows if r.get("image") and r["split"] in TRAIN and not r.get("audit_duplicate"))
    accepted=Counter()
    for start in range(0,len(candidates),12):
        batch=candidates[start:start+12]
        photos=[decode_image((ROOT/r["image"]).read_bytes())[0] for r in batch]
        views=[ImageOps.pad(p,(224,224),color=p.resize((1,1)).getpixel((0,0))) for p in photos]
        with torch.inference_mode():
            inp=processor(images=photos+views,return_tensors="pt")
            vec=reviewer.get_image_features(**inp)
            sim=(torch.nn.functional.normalize(vec,dim=-1)@txt.T).cpu().numpy()
        for i,r in enumerate(batch):
            key=r["category"];target=KEYS.index(key)
            scores=[]
            for view in (sim[i],sim[i+len(batch)]):
                pos=0;values=[]
                for n in sizes:
                    values.append(float(np.max(view[pos:pos+n])));pos+=n
                scores.append((np.array(values),float(np.max(view[pos:]))))
            margins=[float(s[target]-max(np.max(np.delete(s,target)),neg)) for s,neg in scores]
            target_scores=[float(s[target]) for s,_ in scores]
            qualifies=(min(margins)>=.008 and min(target_scores)>=.22 and (key,group(r)) not in held)
            r["split"]="weak_train" if qualifies else "pending_review"
            if qualifies:
                r["visual_review"]="automatic_weak"
                accepted[key]+=1
            else:
                r.pop("visual_review",None)
            report["items"].append({"id":r["id"],"category":key,"result":r["split"],"margin":round(min(margins),4),"score":round(min(target_scores),4)})
        if start%120==0:print("Visual screening",start,"/",len(candidates),flush=True)
    report["classes"]={k:{"verified_train":strong[k],"weak_train":accepted[k],
        "pending":sum(1 for r in rows if r["category"]==k and r["split"]=="pending_review"),
        "test":sum(1 for r in rows if r["category"]==k and r["split"] in TEST),
        "remaining_to_50_verified":max(0,50-strong[k])} for k in KEYS}
    report["reviewed_items"]=len(report["items"])
    report["automatic_weak_total"]=sum(accepted.values())
    report["manual_accepted_this_run"]=dict(manual_accepted)
    report["manual_review_allowlist_size"]=len(REVIEWED_ACCEPT)
    MANIFEST.write_text(json.dumps(rows,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    REPORT.write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("Audit complete:",report["reviewed_items"],"weak training:",sum(accepted.values()),flush=True)
if __name__=="__main__":
    main()
