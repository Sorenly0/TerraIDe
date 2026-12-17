import json,sys
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import classifier as c
from PIL import ImageOps
import numpy as np
from audit_all_photos import group
m=c.Classifier()
enc=m.encoder.encode
print('KEYS',json.dumps(c.KEYS))
rows=[r for r in json.load(open('dataset/manifest.json')) if r.get('image') and r['split'] in ('test','new_test')]
with np.load(c.MODELS/'outside_references.npz',allow_pickle=False) as f:
    print('BANK',f.files)
    if 'known_groups' in f:
        groups=f['known_groups']
        print('GROUPS',groups.shape, len(set(map(tuple,groups)) & {(r['category'],group(r).strip().casefold()) for r in rows}))
        y=np.array([c.KEYS.index(k) for k in groups[:,0]])
    else: y=None
x=m.outside_references['known']
def nearest(s):
    return np.array([np.sort(s[y==i])[::-1][:8] for i in range(len(c.KEYS))])
if y is not None:
    sim=x@x.T
    sim[groups[:,1,None]==groups[None,:,1]]=-1
    knn=np.stack([nearest(s) for s in sim])
    for k in (1,2,3,5,8):
        v=knn[:,:,:k].mean(axis=-1)
        good=v.argmax(axis=1)==y
        print('KNNCV',k,len(v),good.mean(),np.array([good[y==i].mean() for i in range(len(c.KEYS))]).mean())
for r in rows:
    photo,_=c.decode_image(Path(r['image']).read_bytes())
    w,h=photo.size
    vs=[enc(p) for p in (photo,ImageOps.mirror(photo),photo.crop((w*.1,h*.1,w*.9,h*.9)))]
    out=[]
    for v in vs+[c.normalized(np.mean(vs,axis=0))]:
        m.encoder.encode=lambda p:v
        a=m.predict(photo)
        out.append([a['status'],a['outside'],bool(a['label_text']),[round(next((t['percent'] for t in a['ranking'] if t['id']==l),0)/max(100-a['outside'],0.01),4) for l in c.KEYS]])
    near=nearest(x@vs[0]) if y is not None else np.zeros((24,8))
    print("ROW",json.dumps([r['split'],r['id'],r['category'],out,(near*10000).round().astype(int).tolist()],separators=(',',':')))
