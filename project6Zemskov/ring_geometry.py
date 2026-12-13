import numpy as np
from PIL import Image, ImageFilter, ImageOps
from collections import deque


def components(mask):
    seen = np.zeros(mask.shape, dtype=bool)
    h, w = mask.shape
    result = []
    for y, x in zip(*np.nonzero(mask)):
        if seen[y, x]:
            continue
        seen[y, x] = True
        q = deque([(int(y), int(x))])
        pts = []
        while q:
            yy, xx = q.popleft()
            pts.append((yy, xx))
            for ny, nx in ((yy-1,xx),(yy+1,xx),(yy,xx-1),(yy,xx+1)):
                if 0 <= ny < h and 0 <= nx < w and mask[ny,nx] and not seen[ny,nx]:
                    seen[ny,nx] = True
                    q.append((ny,nx))
        result.append(np.asarray(pts))
    return result


def ring_geometry(image):
    frame = ImageOps.contain(image.convert('RGB'), (160,160), Image.Resampling.BILINEAR)
    a = np.asarray(frame, dtype=np.float32)
    r,g,b = a.transpose(2,0,1)
    warm = (r-b>25)&(r>1.12*g)&(g>1.06*b)&(r>65)
    measures = []
    for k in (3,5):
        mask = np.asarray(Image.fromarray(warm.astype(np.uint8)*255).filter(ImageFilter.MaxFilter(k)).filter(ImageFilter.MinFilter(k))) > 0
        parts = components(mask)
        if not parts:
            return False, []
        main = max(parts, key=len)
        y0,x0=main.min(axis=0); y1,x1=main.max(axis=0)
        hh,ww=y1-y0+1,x1-x0+1
        coverage=len(main)/(hh*ww)
        if min(hh,ww)<65 or min(hh,ww)/max(hh,ww)<.80 or coverage<.62 or coverage>.86 or len(main)<.28*mask.size or y0<2 or x0<2 or y1>=mask.shape[0]-2 or x1>=mask.shape[1]-2:
            return False, []
        fg=np.zeros_like(mask); fg[main[:,0],main[:,1]]=True
        holes=[]
        for p in components(~fg):
            lo=p.min(axis=0); hi=p.max(axis=0)
            if (lo==0).any() or hi[0]==mask.shape[0]-1 or hi[1]==mask.shape[1]-1 or len(p)<.003*len(main):
                continue
            center=p.mean(axis=0)
            dy,dx=abs(center-np.array([(y0+y1)/2,(x0+x1)/2]))/np.array([hh,ww])
            holes.append((len(p)/len(main),float(dy),float(dx)))
        measures.append((coverage,holes))
        if len(holes)!=1 or not (.004<=holes[0][0]<=.10) or max(holes[0][1:])>.19:
            return False, measures
    return True, measures


def refine_ring_shape(image, probabilities, keys):
    order=np.argsort(-probabilities)
    if {keys[i] for i in order[:2]} != {'kalach','pretzel'}:
        return probabilities, False
    a,b=keys.index('kalach'),keys.index('pretzel')
    if probabilities[b]<=probabilities[a] or probabilities[b]>4*probabilities[a] or probabilities[a]<.10*probabilities.sum():
        return probabilities,False
    good,_=ring_geometry(image)
    if not good:
        return probabilities,False
    result=probabilities.copy()
    mass=result[a]+result[b]
    odds=np.log(result[a]/result[b])+2.2
    result[a]=mass/(1+np.exp(-odds));result[b]=mass-result[a]
    return result, bool(result[a]>result[b])
