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

REVIEW_BATCH_100 = {
    "accept": [
        "catalog_brioche_8cf0f472672c64",
        "catalog_brioche_a09d27b136c45b",
        "catalog_brioche_9313f542c413ce",
        "catalog_lavash_324238e9f2a6ff",
        "catalog_lavash_3fe119c09c190b",
        "catalog_lavash_54af46d1748410",
        "catalog_lavash_6a4ac184d5272e",
        "catalog_lavash_9746ca73037e8f",
        "catalog_lavash_93ebecb57282f7",
        "catalog_lavash_d284044905db42",
        "catalog_lavash_5bfdc28230d8e6",
        "catalog_ciabatta_94304a12460423",
        "catalog_ciabatta_ee20e7a84a7aee",
        "catalog_ciabatta_6c350dce45c69a",
        "catalog_ciabatta_cd21128d58cad5",
        "catalog_ciabatta_dfc2646b8d9766",
        "catalog_ciabatta_67b6885993b46b",
        "catalog_ciabatta_eb00db0169eae7",
        "catalog_ciabatta_c0195da403eefb",
        "catalog_vatrushka_7fda0018c21701",
        "catalog_vatrushka_c9a3eb97ea5ae3",
        "catalog_vatrushka_dc091aaf10ae85",
        "catalog_vatrushka_55f73731c9dfc8",
        "catalog_vatrushka_abe23e81c6a72b",
        "catalog_vatrushka_41644816d34104",
        "catalog_baton_3fc9bfe96c343e",
        "catalog_baton_459517e56aae42",
        "catalog_baton_81e5a9e862ff72",
        "catalog_baton_f5af812d089167",
        "catalog_baton_e05bb3c0239967",
        "catalog_baton_87ba9e17b1876e",
        "catalog_baton_98f5c56f48307f",
        "catalog_baton_ff17e0b1f9bab7",
        "catalog_baton_bd40c3bb5848fd",
        "catalog_baton_cc6106c71321f5",
        "catalog_toast_7fcf4f05c3745c",
        "catalog_toast_8cffce1048cadc",
        "catalog_toast_963a18bba4b375",
        "catalog_toast_cd51b0de9fb534",
        "catalog_toast_e9babf535ea593",
        "catalog_plushka_fd838c765bd03b",
        "catalog_plushka_50650813c803ac",
        "catalog_plushka_22be0a5d96a762",
        "catalog_plushka_7450ded6e87f29",
        "catalog_plushka_2b5bc5b963c484",
        "catalog_plushka_75984ab46bf77c",
        "catalog_plushka_7faf7892d59d58",
        "catalog_pita_9c490f52603725",
        "catalog_pita_5bc0eb1c5f92dd",
        "catalog_pita_8e782d8f2efc16",
        "catalog_darnitsky_f997505268a139",
        "catalog_darnitsky_dd06ff2134e232",
        "catalog_darnitsky_98609279cc20c3"
    ],
    "reject": [
        "catalog_brioche_76ce9c53ed243f",
        "catalog_brioche_6a18eb0cc933ea",
        "catalog_brioche_b7dd15547b23cf",
        "catalog_brioche_998d598d28c3f4",
        "catalog_lavash_786118008b4b34",
        "catalog_lavash_d7c9d0af56a460",
        "catalog_ciabatta_aec1759550e10f",
        "catalog_baton_08f1b1d48f250b",
        "catalog_toast_1ea6d12eea553a",
        "catalog_toast_90b89c96388c19",
        "catalog_pita_da443a6cbd53e6",
        "catalog_pita_be5a06bdab7c17",
        "catalog_pita_b198fbb429520c",
        "catalog_pita_ed262e5f933044",
        "catalog_pita_56b966cf9e87d4"
    ],
    "defer": [
        "catalog_brioche_9ec5abbf1f9fcf",
        "catalog_brioche_3663bb144fcc02",
        "catalog_brioche_79e079a196d0f8",
        "catalog_brioche_fe8e1f80116379",
        "catalog_brioche_2c78441efeed08",
        "catalog_lavash_a25619900c17fc",
        "catalog_lavash_9ddb2261d01f49",
        "catalog_ciabatta_74ef53a08d71db",
        "catalog_ciabatta_0351dbcb7a67af",
        "catalog_ciabatta_6f4028d8e08f81",
        "catalog_vatrushka_e5f8765eebac31",
        "catalog_vatrushka_0d02d34bcecb5a",
        "catalog_vatrushka_23c4378cfec9d1",
        "catalog_vatrushka_a27ff42b9926d3",
        "catalog_vatrushka_122e75391ef883",
        "catalog_vatrushka_49215a97a22e20",
        "catalog_baton_801a66a75a4cc6",
        "catalog_toast_d3417af7198597",
        "catalog_toast_bc70738170c2b7",
        "catalog_toast_ca783e9d514c65",
        "catalog_toast_f920c29d920192",
        "catalog_toast_1eb962d8bff989",
        "catalog_plushka_24c539c0acee4f",
        "catalog_plushka_e757a83d023906",
        "catalog_plushka_865e41b6a89bf0",
        "catalog_plushka_a37d95de0d0092",
        "catalog_plushka_2df2dec5ce1042",
        "catalog_darnitsky_9731dd7c40475b",
        "catalog_darnitsky_fbf75c9e1b741a",
        "catalog_darnitsky_aa797f5398fade",
        "catalog_darnitsky_9ce50ba3aeb630",
        "catalog_darnitsky_221b50295e4a04"
    ]
}

REVIEW_BATCH_62 = {
    "accept": [
        "expanded_420950b69bf61ace",
        "catalog_brioche_d51b9fea15a8ba",
        "expanded_9c64192aa9cc6ef6",
        "expanded_eaf368fa68f4cf8f",
        "catalog_brioche_323ce366e25a34",
        "catalog_saika_c5e6bef470ea7d",
        "catalog_saika_3b84de13ae1e8a",
        "catalog_toast_a12e11bc658e6c",
        "catalog_toast_0a5010945904fb",
        "targeted_kalach_sesame_tutknow",
        "catalog_kalach_a24f3f92d2eab6",
        "catalog_kalach_66ffe42fb30738",
        "catalog_kalach_36b38907f7e7d2",
        "catalog_plushka_c1fde43114300a",
        "catalog_plushka_fb9b862d011d31",
        "catalog_plushka_7ac7d83809467a",
        "catalog_plushka_78bf179ac7eb91",
        "catalog_plushka_9de26d9970fa60",
        "catalog_baton_8e4e3a2e22da1e",
        "catalog_baton_6b65bb1f6ad799",
        "catalog_baton_7d915ee3e772d3",
        "catalog_baton_143789dd3bfe58",
        "catalog_baton_5bdbc5a8d5ff09",
        "catalog_baton_905e758b839591",
        "catalog_baton_285c80babb4cc5",
        "expanded_9a18f1334c694366",
        "expanded_3b3dbeb0fd95130d",
        "expanded_59ae4d1a3dd2ac12",
        "catalog_ciabatta_dcd11c09296f79",
        "catalog_ciabatta_9131b3ad0acd07",
        "catalog_ciabatta_e56e312d15e38d"
    ],
    "reject": [
        "expanded_e2552c65aae6aa6d",
        "expanded_bf2d21b8435986d0",
        "catalog_brioche_f2c25fac69fab4",
        "expanded_2d49913ca7a173aa",
        "expanded_b5fa79c35eb01b2f",
        "expanded_c5f85eaf98903daf",
        "catalog_baton_c033ecb93b7a92",
        "expanded_f4f9d16dcd166d31",
        "expanded_7d930fd8d0dbd5cf",
        "expanded_671563215f9517bc",
        "expanded_de68975d602759fa",
        "catalog_ciabatta_815a2d6b386e83"
    ],
    "defer": [
        "expanded_667f955d46dda035",
        "expanded_664aa8d6c32d0a45",
        "catalog_brioche_6e24e812b38489",
        "catalog_saika_7846a934d1eb10",
        "catalog_kalach_3fcfdb3a9afb51",
        "catalog_kalach_90650d5d72523f",
        "catalog_kalach_64f49e1bfe4f33",
        "catalog_plushka_990b653cfe0f76",
        "catalog_plushka_2bad7c7ce22d86",
        "catalog_plushka_d15c18a2a9a236",
        "expanded_bd8c0095d8011364",
        "expanded_986c8a691bb8cb87",
        "expanded_09580e59b72143ad",
        "expanded_7e51d17dda7e41c6",
        "catalog_brioche_530195e1f4d7be",
        "catalog_brioche_adfc5e82ea6f22",
        "expanded_dcbd9e97dd3573be",
        "targeted_ciabatta_edim36191",
        "catalog_ciabatta_925ed65712820b"
    ]
}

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
        if r.get("manual_review_batch") in {"review_529","review_300","review_legacy","review_open"}:
            report["items"].append({"id":r["id"],"result":"manual_hold"})
            continue
        if r["id"] in REVIEW_BATCH_62["reject"]:
            r["split"]="excluded_visual_review"
            r["visual_review"]="manual_unsuitable"
            report["items"].append({"id":r["id"],"result":"excluded_visual_review","reason":"Visual review: package, prepared dish or unsuitable view."})
            continue
        if r["id"] in REVIEW_BATCH_62["defer"]:
            r["split"]="pending_review"
            r["visual_review"]="manual_ambiguous"
            report["items"].append({"id":r["id"],"result":"manual_deferred","reason":"Unclear class or atypical product."})
            continue
        if r["id"] in REVIEW_BATCH_62["accept"]:
            if (r["category"],group(r)) in held_groups:
                r["split"]="pending_review"
                report["items"].append({"id":r["id"],"result":"manual_group_conflict"})
                continue
            r["split"]="train_extra"
            r["visual_review"]="manual_image_and_title"
            r["manual_review_batch"]="visual_62_v2"
            r["source_note"]="Visually checked finished unwrapped product and named source; training only."
            manual_accepted[r["category"]]+=1
            report["items"].append({"id":r["id"],"category":r["category"],"result":"manual_train_extra"})
            continue
        if r["id"] in REVIEW_BATCH_100["reject"]:
            r["split"]="excluded_visual_review"
            r["visual_review"]="manual_unsuitable"
            report["items"].append({"id":r["id"],"result":"excluded_visual_review","reason":"Wrong subject, filled dish, collage or intrusive text overlay."})
            continue
        if r["id"] in REVIEW_BATCH_100["defer"]:
            r["split"]="pending_review"
            r["visual_review"]="manual_ambiguous"
            report["items"].append({"id":r["id"],"result":"manual_deferred","reason":"Atypical form, unclear class or insufficient image quality."})
            continue
        if r["id"] in REVIEWED_REJECT:
            r["split"]="excluded_wrong_subject"
            report["items"].append({"id":r["id"],"result":"excluded_wrong_subject","reason":"Visual review: prepared dish or filled wrap rather than plain bread."})
            continue
        if r["id"] in REVIEW_BATCH_100["accept"] and (r["category"],group(r)) not in held_groups:
            r["split"]="train_extra"
            r["visual_review"]="manual_image_and_title"
            r["manual_review_batch"]="visual_100_v1"
            r["source_note"]="Visually checked finished unwrapped product and named source; training only."
            manual_accepted[r["category"]]+=1
            report["items"].append({"id":r["id"],"category":r["category"],"result":"manual_train_extra"})
            continue
        if r["id"] in REVIEW_BATCH_100["accept"]:
            r["split"]="pending_review"
            report["items"].append({"id":r["id"],"result":"manual_group_conflict"})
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
    report["manual_review_allowlist_size"]=len(REVIEWED_ACCEPT)+len(REVIEW_BATCH_100["accept"])
    report["manual_review_batch_100"]={k:len(v) for k,v in REVIEW_BATCH_100.items()}
    report["manual_review_batch_62"]={k:len(v) for k,v in REVIEW_BATCH_62.items()}
    report["manual_review_allowlist_size"]+=len(REVIEW_BATCH_62["accept"])
    MANIFEST.write_text(json.dumps(rows,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    REPORT.write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("Audit complete:",report["reviewed_items"],"weak training:",sum(accepted.values()),flush=True)
if __name__=="__main__":
    main()
