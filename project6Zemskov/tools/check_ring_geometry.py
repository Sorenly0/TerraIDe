import json
import sys
import hashlib
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from ring_geometry import refine_ring_shape
from classifier import ROOT, MODELS, Encoder, decode_image, load_bread_references, load_outside_references
from bread_pairs import load_pair_heads
from train import evaluate, load_bank

def main():
    keys = ["kalach", "pretzel", "poppy", "donut", "brioche", "baton", "saika"]
    scores = np.array([.111,.384,.097,.09,.08,.07,.058])
    image = Image.new("RGB",(160,160),(190,190,190))
    draw = ImageDraw.Draw(image)
    draw.ellipse((14,14,146,146), fill=(195,110,35))
    draw.ellipse((69,69,91,91), fill=(190,190,190))
    refined, changed = refine_ring_shape(image,scores,keys)
    assert changed and refined[0]>refined[1] and np.isclose(refined.sum(), scores.sum())
    assert np.array_equal(refined[2:],scores[2:])
    draw.ellipse((42,42,59,59), fill=(190,190,190))
    assert not refine_ring_shape(image,scores,keys)[1]
    active=MODELS/"03_trained/heads.npz"
    digest=hashlib.sha256(active.read_bytes()).hexdigest()
    rows=json.loads((ROOT/"dataset/manifest.json").read_text(encoding="utf-8"))
    rows=[r for r in rows if r.get("image") and r["split"] in ("test","new_test","outside_test")]
    encoder=Encoder()
    vectors={r["id"]:encoder.encode(decode_image((ROOT/r["image"]).read_bytes())[0]) for r in rows}
    bank=load_bank(active)
    references=load_bread_references()
    pairs=load_pair_heads(MODELS/"03_trained/bread_pairs.npz")
    outside=load_outside_references()
    report={}
    for split in ("test","new_test"):
        old=evaluate(rows,vectors,bank,"trained",split,references,pairs,outside,ring_shape=False)
        new=evaluate(rows,vectors,bank,"trained",split,references,pairs,outside,ring_shape=True)
        changed=[{"id":a["id"],"target":a["target"],"before":a["first"],"after":b["first"]} for a,b in zip(old["predictions"],new["predictions"]) if a["first"]!=b["first"]]
        report[split]={"baseline":old,"geometry":new,"changed":changed}
    assert hashlib.sha256(active.read_bytes()).hexdigest()==digest
    report["weights_changed"]=False
    (MODELS/"reports/ring_geometry_evaluation.json").write_text(json.dumps(report,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")

if __name__=="__main__":
    main()
