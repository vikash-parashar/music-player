import numpy as np, sys
from PIL import Image
src,out,S=sys.argv[1],sys.argv[2],int(sys.argv[3])
day=np.asarray(Image.open(src+'/earth-blue-marble.jpg').convert('RGB').resize((1024,512)),dtype=np.float32)/255
R=S*2
yy,xx=np.mgrid[0:R,0:R].astype(np.float32)
x=(xx+0.5)/R*2-1; y=1-(yy+0.5)/R*2; rad=0.92
r2=x*x+y*y; xs=x/rad; ys=y/rad; zs=np.sqrt(np.clip(1-xs*xs-ys*ys,0,1))
tilt=np.radians(18); y2=ys*np.cos(tilt)-zs*np.sin(tilt); z2=ys*np.sin(tilt)+zs*np.cos(tilt)
lat=np.arcsin(np.clip(y2,-1,1))
for kind,ph,tint,atm in [('gold',np.radians(20),np.array([1.08,1.0,0.86]),np.array([1,.78,.32])),('green',np.radians(100),np.array([0.86,1.04,0.92]),np.array([.23,.88,.54]))]:
    lon=np.arctan2(xs,z2)+ph
    u=((lon/(2*np.pi)+0.5)%1)*1023; v=(0.5-lat/np.pi)*511
    d=day[np.clip(v.astype(int),0,511),u.astype(int)]
    lam=(0.55+0.6*zs)[...,None]
    col=np.clip(d*lam*tint*1.15+atm*((1-zs)**3)[...,None]*0.8,0,1)
    a=np.clip((rad-np.sqrt(r2))*R/2+0.5,0,1)
    im=Image.fromarray((np.dstack([col,a])*255).astype(np.uint8),'RGBA').resize((S,S),Image.LANCZOS)
    im.save(f'{out}/earth_{kind}_piece.webp','WEBP',quality=82)
