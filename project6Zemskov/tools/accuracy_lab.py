import json
import sys
from pathlib import Path
from collections import Counter
from concurrent.futures import ThreadPoolExecutor

sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import classifier as c
from linked_photos import records, CACHE, download, check
from audit_all_photos import fingerprint, group

CACHE.mkdir(exist_ok=True)
model=c.Classifier()
support=model.photo_support
used=set(json.load(open('dataset/linked_audit.json'))['selected'])
rows=[r for r in records() if r['sha256'] not in used]
with ThreadPoolExecutor(max_workers=8) as pool:
    ok=list(pool.map(download,rows))
print('Checked reserve downloads',sum(ok),len(rows))
hashes=set()
for r in json.load(open('dataset/manifest.json')):
    if r.get('image'):
        hashes.add(fingerprint(c.decode_image(Path(r['image']).read_bytes())[0]))
encode=model.encoder.encode
stats=[Counter(),Counter()]
seen=set(support.groups[:,1])
for r,valid in zip(rows,ok):
    if not valid or group(r) in seen:continue
    data=Path(r['image']).read_bytes()
    h=check(data,r)
    if any((v^h).bit_count()<5 for v in hashes):continue
    hashes.add(h)
    photo,_=c.decode_image(data)
    vector=encode(photo)
    model.encoder.encode=lambda p:vector
    decisions=[]
    for i,bank in enumerate([None,support]):
        model.photo_support=bank
        result=model.predict(photo)
        first=result['ranking'][0]['id'] if result['ranking'] else None
        status=result['status']
        outcome=('correct' if first==r['category'] else 'mistake') if status=='known' else status
        stats[i][outcome]+=1
        decisions.append([outcome,first,[t["percent"] for t in result["ranking"][:2]]])
    if decisions[0][0]!="correct" or decisions[0]!=decisions[1]:
        sims=support.vectors@vector
        print("EVIDENCE",r["review_id"],result["outside"], [t["id"]+"="+str(t["percent"]) for t in result["ranking"][:3]], [(str(support.groups[i][0]),round(float(sims[i]),4)) for i in sims.argsort()[::-1][:6]])
    print("RESERVE",r['category'],r['review_id'],decisions)
print('Independent check',stats)
