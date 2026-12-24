import numpy as np, sys
from PIL import Image, ImageFilter
out=sys.argv[1]; W,H=int(sys.argv[2]),int(sys.argv[3])
def fbm(seed):
    rng=np.random.default_rng(seed); acc=np.zeros((H,W),np.float32); amp=1; tot=0
    for o in range(6):
        s=2**o*3
        n=rng.random((max(2,H*s//W+2),s+2)).astype(np.float32)
        im=Image.fromarray((n*255).astype(np.uint8)).resize((W,H),Image.BICUBIC)
        acc+=np.asarray(im,np.float32)/255*amp; tot+=amp; amp*=0.55
    acc/=tot
    return acc
for kind,seed,c1,c2 in [('gold',3,(255,232,150),(196,124,32)),('green',9,(170,235,160),(40,110,55))]:
    n=fbm(seed); n2=fbm(seed+50)
    # billowy: ridged contrast
    d=np.clip((n-0.38)*2.4,0,1)**1.1
    x=np.linspace(0,1,W)[None,:]
    fall=np.clip(1.25-x*1.3,0,1) if kind=='gold' else np.clip(x*1.3-0.05,0,1)
    yv=np.linspace(-1,1,H)[:,None]; vfall=np.clip(1.15-np.abs(yv)**2*0.6,0,1)
    a=np.clip(d*fall*vfall*1.6,0,1)
    t=np.clip(n2*1.3-0.15,0,1)[...,None]
    col=np.array(c2)*(1-t)+np.array(c1)*t
    img=np.dstack([col,a*255]).astype(np.uint8)
    Image.fromarray(img,'RGBA').filter(ImageFilter.GaussianBlur(1.2)).save(f'{out}/smoke_{kind}.webp','WEBP',quality=75)
