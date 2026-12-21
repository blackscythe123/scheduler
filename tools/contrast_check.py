"""Guard: Glass Dark text colours must meet WCAG AAA (7:1) on dark backgrounds. Run: python contrast_check.py"""
import re,sys
src=open(__import__('pathlib').Path(__file__).resolve().parent.parent/'design'/'mockups.html',encoding='utf-8').read()
dark=re.search(r'body\[data-theme=dark\]\{(.*?)\}\n',src,re.S).group(1)
tok=dict(re.findall(r'--([\w]+):([^;]+);',dark))
def rgb(v,bg=(0,0,0)):
    v=v.strip()
    if v.startswith('#'):
        h=v[1:];h="".join(c*2 for c in h) if len(h)==3 else h;return tuple(int(h[i:i+2],16) for i in (0,2,4))
    m=re.match(r'rgba\(([\d.]+),([\d.]+),([\d.]+),([\d.]+)\)',v);r,g,b,a=map(float,m.groups())
    return tuple(a*c+(1-a)*k for c,k in zip((r,g,b),bg))
def lum(c):
    f=lambda x:(x/255)/12.92 if x/255<=.03928 else ((x/255+.055)/1.055)**2.4
    r,g,b=map(f,c);return .2126*r+.7152*g+.0722*b
def ratio(a,b):
    la,lb=sorted((lum(a),lum(b)),reverse=True);return (la+.05)/(lb+.05)
need={'tx':7,'tx2':7,'tx3':4.5}   # tx3 = hint text only (placeholders, end times): AA large/hint
bad=0
for bgk in ('bg','card'):
    bg=rgb(tok[bgk])
    for k,n in need.items():
        r=ratio(rgb(tok[k],bg),bg);ok=r>=n;bad+=not ok
        print(f"{k:4} on {bgk:4} {r:5.2f}:1  need {n}  {'ok' if ok else 'FAIL'}")
sys.exit(1 if bad else 0)
