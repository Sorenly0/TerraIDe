import hashlib
import json
import sys
from collections import Counter
from pathlib import Path
import numpy as np
from PIL import ImageOps

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from classifier import Classifier, KEYS, MODELS, ROOT, CHECKPOINTS, decode_image, normalized
from linear_head import validation_mask, softmax
from train import load_bank
from audit_all_photos import group as audit_group

TRAIN = {"train", "train_extra"}
TEST = {"test", "new_test", "outside_test"}


def group(row):
    return audit_group(row)


def fit(x, y, w0, b0, epochs, validation=None, weights=None, learning_rate=.012):
    w, b = w0.astype(np.float64).copy(), b0.astype(np.float64).copy()
    m, v = np.zeros_like(w), np.zeros_like(w)
    mb, vb = np.zeros_like(b), np.zeros_like(b)
    weights = np.ones(len(y)) if weights is None else weights
    sample = weights / (len(KEYS) * np.bincount(y, weights=weights, minlength=len(KEYS))[y])
    history = []
    for epoch in range(1, epochs + 1):
        p = softmax(x @ w.T + b)
        p[np.arange(len(y)), y] -= 1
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
            xx, yy = validation
            pv = softmax(xx @ w.T + b)
            nll = -np.log(np.maximum(pv[np.arange(len(yy)), yy], 1e-12))
            history.append({"epoch":epoch, "loss":float(np.mean([nll[yy==k].mean() for k in np.unique(yy)])),
                            "correct":int((pv.argmax(axis=1)==yy).sum())})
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
        predictions.append({"id":row["id"], "target":target, "first":order[0], "top3":order[:3], "status":status, "outside":result["outside"]})
        if target == "outside":
            counts["outside_test"] += 1
            counts["outside_rejected"] += int(status=="outside")
            continue
        counts["test"] += 1
        good = order[0] == target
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
    active = MODELS/"heads.npz"
    encoder_file = MODELS/"vision.onnx"
    original_sha = hashlib.sha256(active.read_bytes()).hexdigest()
    vision_sha = hashlib.sha256(encoder_file.read_bytes()).hexdigest()
    baseline = load_bank(active)
    previous = json.loads((MODELS/"evaluation.json").read_text(encoding="utf-8"))
    rows = json.loads((ROOT/"dataset/manifest.json").read_text(encoding="utf-8"))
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
    verified = np.array([r["split"] in TRAIN for r in train])
    weights = np.where(verified, 1.0, .35)
    mask = np.zeros(len(train), dtype=bool)
    mask[verified] = validation_mask([r for r in train if r["split"] in TRAIN])
    validation_groups = {(r["category"],group(r)) for r,v in zip(train,mask) if v}
    fit_mask = np.array([not v and (r["category"],group(r)) not in validation_groups for r,v in zip(train,mask)])
    for i,r in enumerate(train):
        photo,_ = decode_image((ROOT/r["image"]).read_bytes())
        x.append(encoder(photo)); y.append(KEYS.index(r["category"]))
        if i%50==0: print("Encoded",i,"/",len(train),flush=True)
    x,y = np.stack(x),np.asarray(y)
    if not mask.any() or set(y[fit_mask]) != set(range(len(KEYS))):
        raise ValueError("Insufficient independent validation groups")
    w0,b0 = baseline["linear_w"],baseline["linear_b"]
    hist = []
    for rate in (.006,.012,.024):
        _,_,h = fit(x[fit_mask],y[fit_mask],w0,b0,100,(x[mask],y[mask]),weights[fit_mask],rate)
        hist.extend(dict(v,learning_rate=rate) for v in h)
    selected = min(hist,key=lambda h:h["loss"])
    w,b,_ = fit(x,y,w0,b0,selected["epoch"],weights=weights,learning_rate=selected["learning_rate"])
    candidate = dict(baseline,linear_w=w,linear_b=b)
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
    approved = bool(safe and improved)
    fitinfo = {"epochs":selected["epoch"],"optimization":"Adam","loss":"balanced cross-entropy + L2 to original weights",
               "validation":int(mask.sum()),"validation_fit":int(fit_mask.sum()),"training":len(train),"verified_training":int(verified.sum()),"weak_training":int((~verified).sum()),
               "validation_choice":selected,"validation_history":hist}
    report = {"promoted":approved,"no_regression":bool(safe),"improved":bool(improved),
              "original_head_sha256":original_sha,"encoder_sha256":vision_sha,
              "training_by_class":dict(counts),"training_images":len(train),"verified_training":int(verified.sum()),"weak_training":int((~verified).sum()),"test_class_coverage":len(coverage),"per_class":per_class,"fit":fitinfo,
              "baseline":old,"candidate":new}
    assert hashlib.sha256(encoder_file.read_bytes()).hexdigest()==vision_sha
    assert hashlib.sha256(active.read_bytes()).hexdigest()==original_sha
    if approved:
        import shutil
        backup=MODELS/"heads_before_finetune.npz"
        if not backup.exists(): shutil.copy2(active,backup)
        tmp=MODELS/"heads.tmp.npz"
        np.savez_compressed(tmp,ids=np.asarray(KEYS),**candidate)
        tmp.replace(active)
        previous.update(fit=fitinfo,training_rows=len(train),recipe_features=0,
                        method="Fine-tuned existing linear head, frozen MobileCLIP-S2",
                        baseline=old,candidate=new)
    else:
        previous["candidate"]=old
    previous["evaluation_kind"]="Current active checkpoint evaluated with actual prediction pipeline"
    previous["active_head_sha256"]=hashlib.sha256(active.read_bytes()).hexdigest()
    report["active_head_sha256"]=previous["active_head_sha256"]
    (MODELS/"evaluation.json").write_text(json.dumps(previous,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    (MODELS/"finetune_evaluation.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print("Promoted:",approved,"Training images:",len(train),flush=True)

if __name__=="__main__":
    main()
