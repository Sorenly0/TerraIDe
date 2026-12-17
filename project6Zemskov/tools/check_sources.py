"""Cross-check named sources with independent CLIP and verify downloaded bytes."""
import json
from concurrent.futures import ThreadPoolExecutor
from linked_photos import records, download, CACHE, ROOT, decode_image
from PIL import ImageOps
import numpy as np
from classifier import KEYS, Encoder
from collections import Counter
import torch
from transformers import CLIPModel,CLIPProcessor

CACHE.mkdir(exist_ok=True)
sources=list(records())
with ThreadPoolExecutor(max_workers=10) as pool:
    ok=list(pool.map(download,sources))
sources=[r for r,success in zip(sources,ok) if success]
print("Summary",Counter(r["category"] for r in sources))
encoder=Encoder()
features=[]
for r in sources:
    photo,_=decode_image((ROOT/r["image"]).read_bytes())
    features.append(encoder.encode(photo))
matrix=np.stack(features)
for j,r in enumerate(sources):
    scores=matrix[:j]@matrix[j]
    for q in np.flatnonzero(scores>.953):
        print("SIMILAR",r["review_id"],sources[q]["review_id"],round(float(scores[q]),3))
print("Summary dedup done")
torch.set_num_threads(2)
name="openai/clip-vit-base-patch32"
processor=CLIPProcessor.from_pretrained(name)
model=CLIPModel.from_pretrained(name).eval()
prompts={
 "bread":["freshly baked bread on a tray","a bakery product, a loaf of bread","a simple homemade yeast bun or roll","a photo of baked bread showing the crumb"],
 "kalach":["a thick braided wreath shaped ring loaf of bread","a round kalach Russian bread with a handle"],
 "sushka":["a photo of a pile of small Russian hard bread rings called sushki","small round crunchy crispy bread rings with holes"],
 "toast":["slices of white sandwich bread","a sandwich bread loaf baked in a pan"],
 "rye":["a loaf of dark rye bread","a brown loaf of homemade rye bread"],
 "lavash":["a stack of thin sheets of baked Armenian lavash bread","thin flatbread on a tray"],
 "pita":["fluffy puffy round pita breads"],
 "karavay":["a Ukrainian wedding bread decorated with dough roses"],
 "pack":["a product label with text on a sealed plastic bag","a bag of packaged bread with a sticker","a package of groceries at the store"],
 "dough":["raw dough or ingredients in a bowl","kneading dough by hand"],
 "graphic":["a cartoon drawing or painting","a company logo","an illustration in a cookbook","an advertisement with printed text"],
 "other":["a photo of a person","a prepared meal with vegetables and meat","a decorated dessert cake with cream","a plate of pasta","fruit","a sandwich with meat and vegetables"]}
groups=[k for k in prompts for _ in prompts[k]]
with torch.inference_mode():
    txt=model.get_text_features(**processor(text=sum(prompts.values(),[]),return_tensors="pt",padding=True))
    txt=torch.nn.functional.normalize(txt,dim=-1)
    for start in range(0,len(sources),12):
        batch=sources[start:start+12]
        photos=[decode_image((ROOT/r['image']).read_bytes())[0] for r in batch]
        vec=model.get_image_features(**processor(images=[ImageOps.pad(p,(224,224)) for p in photos],return_tensors='pt'))
        sim=(torch.nn.functional.normalize(vec,dim=-1)@txt.T).cpu().numpy()
        for row,v in zip(batch,sim):
            s={k:round(float(max(score for key,score in zip(groups,v) if k==key)),4) for k in prompts}
            neg=max(list(s.keys())[-4:],key=s.get)
            pos=max(list(s.keys())[:-4],key=s.get)
            print("REVIEW",json.dumps([row['review_id'],pos,s[pos],neg,s[neg],s[row['category']] if row['category'] in s else s["rye" if row["category"] in ("borodinsky","darnitsky") else "bread"]]))
