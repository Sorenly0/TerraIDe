import hashlib
import json
import sys
from collections import Counter, defaultdict
from pathlib import Path
import numpy as np
from PIL import ImageOps

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app import BUILD_ID
from photo_archive import check_archive
from classifier import Classifier, KEYS, MODELS, ROOT, CHECKPOINTS, decode_image, normalized
from linear_head import softmax
from train import load_bank
from linked_photos import linked_rows
from audit_all_photos import group as audit_group

TRAIN = {"train", "train_extra"}
RECENT = {"visual_62_v2", "review_529", "review_300", "review_open"}
TEST = {"test", "new_test", "outside_test"}


def group(row):
    return audit_group(row)


def grouped_validation(rows):
    by_class = defaultdict(lambda: defaultdict(list))
    for i, row in enumerate(rows):
        if row["split"] in TRAIN and not row["id"].startswith("linked_"):
            by_class[row["category"]][group(row)].append(i)
    mask = np.zeros(len(rows), dtype=bool)
    for category, groups in by_class.items():
        if len(groups) < 2:
            continue
        target = max(1, round(.20 * sum(map(len, groups.values()))))
        order = sorted(groups, key=lambda g: (
            not all(rows[i].get("manual_review_batch") in RECENT for i in groups[g]),
            hashlib.sha256((category + ":" + g + ":group-val-v3").encode()).digest()
        ))
        chosen = []
        size = 0
        for g in order:
            if len(chosen) >= len(groups) - 1:
                break
            if not chosen or abs(size + len(groups[g]) - target) < abs(size - target):
                chosen.append(g)
                size += len(groups[g])
        for g in chosen:
            mask[groups[g]] = True
    return mask


def group_weights(rows, weak_weight, fresh_weight=1.0):
    counts = Counter((r["category"], group(r)) for r in rows)
    return np.array([
        (.6 if r["id"].startswith("linked_") else fresh_weight if r.get("manual_review_batch") in RECENT else 1.0 if r["split"] in TRAIN else weak_weight) /
        np.sqrt(counts[(r["category"], group(r))])
        for r in rows
    ], dtype=np.float64)


def fit(x, y, w0, b0, epochs, validation=None, weights=None, learning_rate=.012, preserve=.0, margin_weight=.0):
    w, b = w0.astype(np.float64).copy(), b0.astype(np.float64).copy()
    m, v = np.zeros_like(w), np.zeros_like(w)
    mb, vb = np.zeros_like(b), np.zeros_like(b)
    weights = np.ones(len(y)) if weights is None else weights
    sample = weights / (len(KEYS) * np.bincount(y, weights=weights, minlength=len(KEYS))[y])
    history = []
    teacher_logits = x @ w0.T + b0
    teacher = softmax(teacher_logits / 2.0)
    teacher_correct = teacher_logits.argmax(axis=1) == y
    families = (
        ("brioche", "saika", "baton", "vatrushka", "toast", "poppy"),
        ("ciabatta", "baguette", "baton", "toast"),
        ("kalach", "poppy", "pretzel", "bublik", "sushka"),
        ("plushka", "cinnamon", "poppy"),
        ("lavash", "pita", "focaccia"),
    )
    rivals = np.zeros((len(KEYS), len(KEYS)), dtype=bool)
    for family in families:
        indices = [KEYS.index(k) for k in family]
        rivals[np.ix_(indices, indices)] = True
    np.fill_diagonal(rivals, False)
    rival_mask = rivals[y]
    for epoch in range(1, epochs + 1):
        logits = x @ w.T + b
        p = softmax(logits)
        p[np.arange(len(y)), y] -= 1
        if preserve:
            distill = 2.0 * (softmax(logits / 2.0) - teacher)
            p += preserve * distill * teacher_correct[:, None]
        if margin_weight:
            rival_logits = np.where(rival_mask, logits, -np.inf)
            has_rival = rival_mask.any(axis=1)
            rival = rival_logits.argmax(axis=1)
            ids = np.arange(len(y))
            gap = logits[ids, y] - logits[ids, rival]
            active = has_rival & (gap < 1.0)
            p[ids[active], rival[active]] += margin_weight
            p[ids[active], y[active]] -= margin_weight
        p *= sample[:, None]
        gw = p.T @ x + .001 * (w - w0)
        gb = p.sum(axis=0) + .001 * (b - b0)
        m = .9*m + .1*gw
        v = .999*v + .001*gw**2
        mb = .9*mb + .1*gb
        vb = .999*vb + .001*gb**2
        rate = learning_rate * np.sqrt(1-.999**epoch)/(1-.9**epoch)
        w -= rate*m/(np.sqrt(v)+1e-8)
        b -= rate*mb/(np.sqrt(vb)+1e-8)
        if validation is not None and (epoch % 5 == 0 or epoch == 1):
            xx, yy, fresh = validation
            pv = softmax(xx @ w.T + b)
            nll = -np.log(np.maximum(pv[np.arange(len(yy)), yy], 1e-12))
            fresh_loss = float(np.mean([nll[fresh & (yy==k)].mean() for k in np.unique(yy[fresh])])) if fresh.any() else float(np.mean(nll))
            history.append({"epoch":epoch, "fresh_loss":fresh_loss, "loss":float(np.mean([nll[yy==k].mean() for k in np.unique(yy)])),
                            "correct":int((pv.argmax(axis=1)==yy).sum()),
                            "macro_accuracy":float(np.mean([(pv.argmax(axis=1)[yy==k]==k).mean() for k in np.unique(yy)]))})
    return w.astype(np.float32), b.astype(np.float32), history


def evaluate(model, rows, images, vectors, bank, mode, split):
    model.bank = bank
    counts, by, predictions = Counter(), {}, []
    for row in rows:
        if row["split"] not in (split, "outside_test"):
            continue
        model.encoder.encode = lambda image, vector=vectors[row["id"]]: vector
        result = model.predict(images[row["id"]], mode)
        order = [r["id"] for r in result["ranking"]]
        target = row["category"]
        status = result["status"]
        predictions.append({"id":row["id"], "target":target, "first":order[0] if order else None, "top3":order[:3], "status":status, "outside":result["outside"]})
        if target == "outside":
            counts["outside_test"] += 1
            counts["outside_rejected"] += int(status=="outside")
            continue
        counts["test"] += 1
        good = bool(order) and order[0] == target
        counts["top1"] += int(good)
        counts["top3"] += int(target in order[:3])
        counts["accepted_correct"] += int(good and status=="known")
        counts["known_rejected"] += int(status=="outside")
        counts["uncertain"] += int(status=="uncertain")
        cell = by.setdefault(target, {"total":0, "correct":0})
        cell["total"] += 1
        cell["correct"] += int(good)
    return {**{k:counts[k] for k in ("test","outside_test","top1","top3","accepted_correct","known_rejected","outside_rejected","uncertain")}, "by_class":by, "predictions":predictions}


def main():
    active = MODELS/"03_trained/heads.npz"
    encoder_file = MODELS/"shared/vision.onnx"
    original_sha = hashlib.sha256(active.read_bytes()).hexdigest()
    vision_sha = hashlib.sha256(encoder_file.read_bytes()).hexdigest()
    baseline = load_bank(active)
    previous = json.loads((MODELS/"reports/evaluation.json").read_text(encoding="utf-8"))
    rows = json.loads((ROOT/"dataset/manifest.json").read_text(encoding="utf-8"))
    check_archive(rows)
    rows.extend(linked_rows(rows))
    rows = [r for r in rows if r.get("image") and r["split"] in TRAIN|TEST|{"weak_train"}]
    train = [r for r in rows if r["split"] in TRAIN|{"weak_train"} and r["category"] in KEYS and not r.get("audit_duplicate")]
    test = [r for r in rows if r["split"] in TEST]
    testgroups = {(r["category"],group(r)) for r in test}
    train = [r for r in train if (r["category"],group(r)) not in testgroups]
    counts = Counter(r["category"] for r in train)
    if set(counts) != set(KEYS): raise ValueError("Missing classes")
    model = Classifier()
    encoder = model.encoder.encode
    x, y = [], []
    validation_photos = {}
    linked_count = sum(r["id"].startswith("linked_") for r in train)
    verified = np.array([r["split"] in TRAIN for r in train])
    mask = grouped_validation(train)
    validation_groups = {(r["category"],group(r)) for r,v in zip(train,mask) if v}
    fit_mask = np.array([not v and (r["category"],group(r)) not in validation_groups for r,v in zip(train,mask)])
    mirrored = {}
    for i,r in enumerate(train):
        photo,_ = decode_image((ROOT/r["image"]).read_bytes())
        x.append(encoder(photo)); y.append(KEYS.index(r["category"]))
        if mask[i]: validation_photos[i] = photo
        if verified[i]:
            mirrored[i] = encoder(ImageOps.mirror(photo))
        if i%50==0: print("Encoded",i,"/",len(train),flush=True)
    x,y = np.stack(x),np.asarray(y)
    if "--cache-references" in sys.argv:
        # Temporary file shared only within this training run.
        np.savez(MODELS / "shared/training_vectors.tmp.npz",
                 ids=np.asarray([r["id"] for r in train]), vectors=x)
    if not mask.any() or set(y[fit_mask]) != set(range(len(KEYS))):
        raise ValueError("Insufficient independent validation groups")
    fresh_val = np.array([r.get("manual_review_batch") in RECENT for r in train])[mask]
    w0,b0 = baseline["linear_w"],baseline["linear_b"]
    def training_views(selection, weak_weight, augment, fresh_weight=1.0):
        indices = np.flatnonzero(selection)
        weights = group_weights([train[i] for i in indices], weak_weight, fresh_weight)
        features, labels, values = [], [], []
        for i, weight in zip(indices, weights):
            views = [x[i]]
            if augment and i in mirrored:
                views.append(mirrored[i])
            for view in views:
                features.append(view)
                labels.append(y[i])
                values.append(weight / len(views))
        return np.stack(features), np.asarray(labels), np.asarray(values)

    hist = []
    for weak_weight in ((.15, .35, .55) if not verified.all() else (0.,)):
        for augment in (False, True):
            for fresh_weight in (1.0, 1.8):
                xf,yf,wf = training_views(fit_mask, weak_weight, augment, fresh_weight)
                for preserve, margin_weight in ((.35,.15),(.8,.15),(.8,.35),(1.5,.35)):
                    for rate in (.006,.012):
                        _,_,h = fit(xf,yf,w0,b0,80,(x[mask],y[mask],fresh_val),wf,rate,preserve,margin_weight)
                        hist.extend(dict(v,learning_rate=rate,weak_weight=weak_weight,augment=augment,fresh_weight=fresh_weight,preserve=preserve,margin_weight=margin_weight) for v in h)
    def config(h):
        return tuple(h[k] for k in ("weak_weight","augment","fresh_weight","learning_rate","preserve","margin_weight"))

    shortlist = []
    used = set()
    for rank in (
        lambda h:(.65*h["fresh_loss"]+.35*h["loss"],-h["macro_accuracy"]),
        lambda h:(-h["macro_accuracy"],h["fresh_loss"]),
        lambda h:(h["fresh_loss"],h["loss"]),
        lambda h:(h["loss"],h["fresh_loss"]),
    ):
        added = 0
        for h in sorted(hist,key=rank):
            key = config(h)
            if key in used: continue
            used.add(key)
            shortlist.append(h)
            added += 1
            if added == 2: break

    val_indices = np.flatnonzero(mask)
    fresh_indices = {i for i in val_indices if train[i].get("manual_review_batch") in RECENT}
    reader = model.label_reader.read
    ocr_cache = {}
    def cached_read(photo):
        key = id(photo)
        if key not in ocr_cache: ocr_cache[key] = reader(photo)
        return ocr_cache[key]
    model.label_reader.read = cached_read

    def pipeline_validation(bank):
        model.bank = bank
        by_class, fresh_by_class = defaultdict(list), defaultdict(list)
        accepted, rejected = 0, 0
        for i in val_indices:
            model.encoder.encode = lambda image, vector=x[i]: vector
            result = model.predict(validation_photos[i], "trained")
            target = train[i]["category"]
            good = bool(result["ranking"]) and result["ranking"][0]["id"] == target
            by_class[target].append(good)
            if i in fresh_indices: fresh_by_class[target].append(good)
            accepted += int(good and result["status"] == "known")
            rejected += int(result["status"] == "outside")
        macro = float(np.mean([np.mean(v) for v in by_class.values()]))
        fresh_macro = float(np.mean([np.mean(v) for v in fresh_by_class.values()])) if fresh_by_class else macro
        return {"macro":macro,"fresh_macro":fresh_macro,"correct":sum(sum(v) for v in by_class.values()),
                "accepted":accepted,"rejected":rejected,"per_class":{k:sum(v) for k,v in by_class.items()}}

    # Keep every validation source out of the labeled nearest-neighbor vote.
    full_support = model.photo_support
    if full_support is not None:
        model.photo_support = full_support.excluding({group(train[i]) for i in val_indices})
    old_validation = pipeline_validation(baseline)
    pipeline_trials = []
    for h in shortlist:
        xf,yf,wf = training_views(fit_mask,h["weak_weight"],h["augment"],h["fresh_weight"])
        wv,bv,_ = fit(xf,yf,w0,b0,h["epoch"],weights=wf,learning_rate=h["learning_rate"],
                      preserve=h["preserve"],margin_weight=h["margin_weight"])
        for blend in (.15,.35,.5,.65,.8,1.0):
            bank = dict(baseline,linear_w=(w0+blend*(wv-w0)).astype(np.float32),
                        linear_b=(b0+blend*(bv-b0)).astype(np.float32))
            v = pipeline_validation(bank)
            lost = sum(max(0,n-v["per_class"].get(k,0)) for k,n in old_validation["per_class"].items())
            pipeline_trials.append(dict(h,blend=blend,pipeline=v,validation_regressions=lost))
    model.label_reader.read = reader
    model.encoder.encode = encoder
    def pipeline_rank(h):
        v=h["pipeline"]
        return (.65*v["fresh_macro"]+.35*v["macro"]-.015*h["validation_regressions"],
                v["accepted"],-v["rejected"],v["correct"],-h["fresh_loss"])
    selected = max(pipeline_trials,key=pipeline_rank)
    base_flags=int(np.asarray(baseline.get("refinement_flags",31)).item())
    xf,yf,wf = training_views(fit_mask,selected["weak_weight"],selected["augment"],selected["fresh_weight"])
    vw,vb,_=fit(xf,yf,w0,b0,selected["epoch"],weights=wf,learning_rate=selected["learning_rate"],preserve=selected["preserve"],margin_weight=selected["margin_weight"])
    blend=selected["blend"]
    validation_bank=dict(baseline,linear_w=(w0+blend*(vw-w0)).astype(np.float32),linear_b=(b0+blend*(vb-b0)).astype(np.float32))
    model.label_reader.read=cached_read
    ablations=[]
    for use_trained,bank in ((False,baseline),(True,validation_bank)):
        flags_to_try = {base_flags}
        if "--ablate-refinements" in sys.argv:
            flags_to_try.update([0] + [base_flags & ~bit for bit in (1, 2, 4, 8, 16)])
        for flags in sorted(flags_to_try):
            v=pipeline_validation(dict(bank,refinement_flags=np.asarray(flags,dtype=np.int32)))
            lost=sum(max(0,n-v["per_class"].get(k,0)) for k,n in old_validation["per_class"].items())
            ablations.append(dict(selected,blend=blend if use_trained else 0.0,refinement_flags=flags,pipeline=v,validation_regressions=lost))
    selected=max(ablations,key=pipeline_rank)
    model.photo_support = full_support
    model.label_reader.read=reader
    model.encoder.encode=encoder
    xa,ya,wa = training_views(np.ones(len(train),dtype=bool),selected["weak_weight"],selected["augment"],selected["fresh_weight"])
    w,b,_ = fit(xa,ya,w0,b0,selected["epoch"],weights=wa,learning_rate=selected["learning_rate"],
                preserve=selected["preserve"],margin_weight=selected["margin_weight"])
    blend=selected["blend"]
    candidate = dict(baseline,linear_w=(w0+blend*(w-w0)).astype(np.float32),
                     linear_b=(b0+blend*(b-b0)).astype(np.float32),refinement_flags=np.asarray(selected["refinement_flags"],dtype=np.int32))
    images,vectors = {},{}
    for r in test:
        images[r["id"]],_ = decode_image((ROOT/r["image"]).read_bytes())
        vectors[r["id"]] = encoder(images[r["id"]])
    old,new = {},{}
    for split,name in (("test","checkpoints"),("new_test","fresh")):
        old[name] = {mode:evaluate(model,test,images,vectors,baseline,mode,split) for mode in CHECKPOINTS}
        new[name] = dict(old[name],trained=evaluate(model,test,images,vectors,candidate,"trained",split))
    pairs = [(old[k]["trained"],new[k]["trained"]) for k in old]
    safe = all(b["top1"]>=a["top1"] and b["top3"]>=a["top3"] and
               b["accepted_correct"]>=a["accepted_correct"] and
               b["outside_rejected"]>=a["outside_rejected"] and
               b["known_rejected"]<=a["known_rejected"] for a,b in pairs)
    improved = sum(b["top1"] for a,b in pairs)>sum(a["top1"] for a,b in pairs)
    # Holdouts are never selected by the automatic screening model. Check overall class coverage.
    coverage = set().union(*(set(a["by_class"]) for a,b in pairs))
    per_class = {k: {"before":sum(a["by_class"].get(k,{}).get("correct",0) for a,b in pairs), "after":sum(b["by_class"].get(k,{}).get("correct",0) for a,b in pairs), "total":sum(a["by_class"].get(k,{}).get("total",0) for a,b in pairs)} for k in KEYS}
    class_safe = all(b["by_class"][k]["correct"] >= v["correct"] for a,b in pairs for k,v in a["by_class"].items())
    def mistakes(metrics):
        return metrics["test"] - metrics["accepted_correct"] - metrics["uncertain"] - metrics["known_rejected"]
    safe = safe and all(mistakes(b) <= mistakes(a) for a, b in pairs)
    # Aggregate accuracy can hide a new confident mistake on a different item.
    def preserves_decisions(before, after):
        current = {row["id"]: row for row in after["predictions"]}
        for old in before["predictions"]:
            new = current[old["id"]]
            if old["status"] == "known" and old["first"] == old["target"]:
                if new["status"] != "known" or new["first"] != old["target"]:
                    return False
            if old["status"] != "known" and new["status"] == "known" and new["first"] != old["target"]:
                return False
            if old["target"] != "outside" and old["status"] != "outside" and new["status"] == "outside":
                return False
        return True

    safe = safe and all(preserves_decisions(a, b) for a, b in pairs)
    approved = bool(safe and class_safe and improved)
    fitinfo = {"epochs":selected["epoch"],"optimization":"Adam","loss":"balanced cross-entropy + teacher preservation + family margin + L2 to original weights",
               "validation":int(mask.sum()),"validation_fit":int(fit_mask.sum()),"training":len(train),"verified_training":int(verified.sum())-linked_count,"weak_training":int((~verified).sum()),
               "validation_choice":selected,"validation_history":hist,
               "selection_metric":"actual application prediction on group-disjoint validation; fresh and overall macro accuracy with regression penalty",
               "baseline_pipeline_validation":old_validation,"pipeline_trials":pipeline_trials,"refinement_ablation":ablations,
               "fresh_validation":int(fresh_val.sum()),
               "training_views":len(xa),"group_weighting":"inverse square root of source group size"}
    fitinfo["linked_photos"] = linked_count
    report = {"linked_photos":linked_count,"promoted":approved,"no_regression":bool(safe and class_safe),"per_class_no_regression":bool(class_safe),"improved":bool(improved),
              "original_head_sha256":original_sha,"encoder_sha256":vision_sha,
              "training_by_class":dict(counts),"training_images":len(train),"verified_training":int(verified.sum())-linked_count,"weak_training":int((~verified).sum()),"test_class_coverage":len(coverage),"per_class":per_class,"fit":fitinfo,
              "baseline":old,"candidate":new}
    assert hashlib.sha256(encoder_file.read_bytes()).hexdigest()==vision_sha
    assert hashlib.sha256(active.read_bytes()).hexdigest()==original_sha
    if approved:
        import shutil
        backup=MODELS/"backups/heads_before_finetune.npz"
        if not backup.exists(): shutil.copy2(active,backup)
        tmp=MODELS/"03_trained/heads.tmp.npz"
        np.savez_compressed(tmp,ids=np.asarray(KEYS),**candidate)
        tmp.replace(active)
        from sync_weights import sync_weights
        sync_weights()
        previous.update(fit=fitinfo,training_rows=len(train),recipe_features=0,
                        method="Fine-tuned existing linear head, frozen MobileCLIP-S2",
                        baseline=old,candidate=new)
    else:
        previous["candidate"]=old
    previous["app_version"] = BUILD_ID
    previous["references_sha256"] = hashlib.sha256((MODELS / "shared/outside_references.npz").read_bytes()).hexdigest()
    previous["evaluation_kind"]="Current active checkpoint evaluated with actual prediction pipeline"
    previous["active_head_sha256"]=hashlib.sha256((MODELS / "03_trained/weights.npz").read_bytes()).hexdigest()
    report["active_head_sha256"]=previous["active_head_sha256"]
    (MODELS/"reports/evaluation.json").write_text(json.dumps(previous,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    (MODELS/"reports/finetune_evaluation.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("Promoted:",approved,"Training images:",len(train),flush=True)

if __name__=="__main__":
    main()
