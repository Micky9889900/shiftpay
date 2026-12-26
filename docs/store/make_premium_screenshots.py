#!/usr/bin/env python3
"""Compose 1080x1920 Google Play marketing images from real ShiftPay screens."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops
import numpy as np
import math

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "docs/store/screenshots-916"
OUT = ROOT / "docs/store/screenshots-premium"
OUT.mkdir(parents=True, exist_ok=True)
HEAD = str(ROOT / "app/src/main/res/font/barlow_condensed_black_italic.ttf")
BODY = "/usr/share/fonts/truetype/sand-box/google/Barlow/Barlow-Bold.ttf"
if not Path(BODY).exists():
    BODY = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"

W, H = 1080, 1920
GREEN = (92, 255, 112)
BLUE = (30, 151, 255)
WHITE = (255, 255, 255)

SCREENS = [
 dict(name="01-know-your-earnings", raw="01-home.png",
      title=("KNOW EVERY EURO", "YOU EARN"), sub="See your gross pay and net profit at a glance",
      badges=[("euro","GROSS PAY"),("wallet","NET PROFIT"),("target","WEEKLY GOALS")],
      slogan="DRIVE. DELIVER. GET PAID."),
 dict(name="02-log-trips", raw="04-edit-trip-flatbed.png",
      title=("LOG TRIPS", "IN SECONDS"), sub="Record routes, distance, waiting time and extras",
      badges=[("route","ROUTES"),("clock","WAITING TIME"),("fuel","EXPENSES")],
      slogan="EVERY TRIP. EVERY EURO."),
 dict(name="03-driving-hours", raw="05-driving-hours.png",
      title=("STAY ON TOP OF", "DRIVING HOURS"), sub="Track driving limits, breaks and rest",
      badges=[("clock","DRIVING TIME"),("coffee","BREAK REMINDERS"),("shield","REGIONAL RULES")],
      slogan="PLAN YOUR BREAKS. DRIVE SMARTER."),
 dict(name="04-payslip-check", raw="06-payslip-check.png",
      title=("CATCH PAYSLIP", "MISTAKES"), sub="Compare your employer's pay with your logged trips",
      badges=[("receipt","COMPARE PAY"),("check","CHECK EXTRAS"),("euro","SPOT SHORTFALLS")],
      slogan="MAKE SURE YOU GET PAID RIGHT."),
 dict(name="05-truck-types", raw="08-setup-truck-type.png",
      title=("BUILT FOR YOUR", "TRUCK TYPE"), sub="Dry van, reefer, flatbed, tanker and more",
      badges=[("truck","13 TRUCK TYPES"),("layers","MULTIPLE VEHICLES"),("sliders","YOUR PAY RULES")],
      slogan="YOUR TRUCK. YOUR MONEY."),
 dict(name="06-share-your-week", raw="07-share-card.png",
      title=("SHARE YOUR", "WEEK"), sub="Turn your trips and distance into a weekly card",
      badges=[("share","SHARE CARD"),("route","DISTANCE"),("eye","HIDE EARNINGS")],
      slogan="SHOW OFF YOUR WEEK ON THE ROAD."),
 dict(name="07-earnings-trends", raw="10-home-30d.png",
      title=("TRACK 7D / 30D", "/ 90D"), sub="Compare earnings across weeks and months",
      badges=[("chart","EARNINGS CHARTS"),("calendar","3 TIME PERIODS"),("target","TRACK PROGRESS")],
      slogan="SEE WHERE YOUR MONEY COMES FROM."),
 dict(name="08-language-region", raw="12-home-arabic.png",
      title=("YOUR LANGUAGE,", "YOUR REGION"), sub="8 languages, local currencies and driving rules",
      badges=[("globe","8 LANGUAGES"),("euro","YOUR CURRENCY"),("sliders","REGIONAL RULES")],
      slogan="MADE FOR DRIVERS EVERYWHERE."),
]
SCREENS[6]["title"] = ("TRACK 7D / 30D / 90D", "EARNINGS")
SCREENS[5]["title"] = ("SHARE YOUR WEEK", "ON THE ROAD")

def font(path, size):
    return ImageFont.truetype(path, size)

def fit(path, text, size, maxw):
    while size > 10:
        f = font(path, size)
        b = f.getbbox(text)
        if b[2]-b[0] <= maxw:
            return f
        size -= 1
    return font(path, size)

def glow(base, mask, color, radius=20, strength=1.0):
    a = mask.filter(ImageFilter.GaussianBlur(radius))
    if strength != 1:
        a = a.point(lambda v: min(255, int(v*strength)))
    layer = Image.new("RGBA", base.size, tuple(color)+(0,))
    layer.putalpha(a)
    base.alpha_composite(layer)

def solid(base, mask, color):
    layer = Image.new("RGBA", base.size, tuple(color)+(0,))
    layer.putalpha(mask)
    base.alpha_composite(layer)

def gradient(size, c1, c2, horizontal=False):
    w,h=size
    t=np.linspace(0,1,w if horizontal else h)
    arr=np.array(c1)[None,:]*(1-t[:,None])+np.array(c2)[None,:]*t[:,None]
    if horizontal:
        arr=np.repeat(arr[None,:,:],h,axis=0)
    else:
        arr=np.repeat(arr[:,None,:],w,axis=1)
    return Image.fromarray(arr.astype("uint8"),"RGB").convert("RGBA")

def text_mask(text, f, cx, y):
    m=Image.new("L",(W,H),0)
    d=ImageDraw.Draw(m)
    b=d.textbbox((0,0),text,font=f)
    x=cx-(b[2]-b[0])/2-b[0]
    d.text((x,y-b[1]),text,font=f,fill=255)
    return m

def headline(base,text,y,accent,size=126,maxw=960):
    f=fit(HEAD,text,size,maxw)
    m=text_mask(text,f,W/2,y)
    color=GREEN if accent else BLUE
    glow(base,m,color,26,1.25)
    glow(base,m,color,10,0.9)
    for i in range(9,0,-1):
        shifted=ImageChops.offset(m,0,i)
        c=(4,70+i*2,65) if accent else (3,25+i*3,75+i*5)
        solid(base,shifted,c)
    top=(225,255,190) if accent else (255,255,255)
    bottom=(65,235,105) if accent else (174,218,255)
    g=gradient((W,H),top,bottom)
    # Map gradient to the actual text bounds.
    bb=m.getbbox()
    if bb:
        local=gradient((W,bb[3]-bb[1]),top,bottom)
        g=Image.new("RGBA",(W,H),bottom+(255,))
        g.paste(local,(0,bb[1]))
    g.putalpha(m)
    base.alpha_composite(g)
    return bb

def centered(base,text,y,size=38,maxw=960,color=(226,237,255),path=None,cx=W/2):
    f=fit(path or BODY,text,size,maxw)
    m=text_mask(text,f,cx,y)
    solid(base,m,color)
    return m.getbbox()

def rounded_mask(size,box,r):
    # Antialiased mask
    scale=2
    m=Image.new("L",(size[0]*scale,size[1]*scale),0)
    ImageDraw.Draw(m).rounded_rectangle(tuple(int(v*scale) for v in box),radius=int(r*scale),fill=255)
    return m.resize(size,Image.Resampling.LANCZOS)

def background(index):
    yy,xx=np.mgrid[0:H,0:W].astype(np.float32)
    base=np.zeros((H,W,3),np.float32)
    base[:]=[2,10,32]
    def add(cx,cy,sx,sy,col,k):
        g=np.exp(-(((xx-cx)/sx)**2+((yy-cy)/sy)**2)/2)
        for c in range(3):
            base[:,:,c]+=g*col[c]*k
    add(850 if index%2==0 else 220,500,480,650,(0,65,155),0.55)
    add(120,1450,430,530,(0,125,105),0.60)
    add(540,100,650,300,(0,45,120),0.55)
    add(1000,1700,350,450,(0,100,150),0.65)
    im=Image.fromarray(np.clip(base,0,255).astype("uint8")).convert("RGBA")

    lines=Image.new("RGBA",(W,H),(0,0,0,0))
    d=ImageDraw.Draw(lines)
    # Perspective road behind the phone.
    vx,vy=540,650
    for k in range(-7,8):
        d.line([(vx+k*18,vy),(vx+k*230,H)],fill=(30,150,255,45),width=3)
    for j in range(1,15):
        y=vy+(j/14)**2*(H-vy)
        d.line([(0,y),(W,y)],fill=(40,190,180,32),width=2)
    # Concentric speedometer-like rings.
    for r in [330,390,455,520]:
        d.ellipse((640-r,1080-r,640+r,1080+r),outline=(30,160,255,45),width=2)
    for a in range(120,421,10):
        t=math.radians(a)
        d.line([(640+455*math.cos(t),1080+455*math.sin(t)),
                (640+480*math.cos(t),1080+480*math.sin(t))],fill=(80,255,140,80),width=4)
    rng=np.random.default_rng(12+index)
    for _ in range(85):
        x=int(rng.integers(0,W)); y=int(rng.integers(0,H)); r=int(rng.choice([1,1,2,2,3]))
        col=GREEN if rng.random()>.5 else (80,180,255)
        d.ellipse((x-r,y-r,x+r,y+r),fill=col+(int(rng.integers(60,170)),))
    im.alpha_composite(lines)
    return im

def icon(kind, color):
    S=4
    im=Image.new("RGBA",(100*S,100*S),(0,0,0,0))
    d=ImageDraw.Draw(im)
    c=tuple(color)+(255,)
    def pts(p):
        if p and not isinstance(p[0], (tuple,list)):
            p=list(zip(p[0::2],p[1::2]))
        return [(int(x*S),int(y*S)) for x,y in p]
    def line(p,w=6):
        q=pts(p); d.line(q,fill=c,width=int(w*S),joint="curve")
        for x,y in [q[0],q[-1]]:
            r=w*S/2; d.ellipse((x-r,y-r,x+r,y+r),fill=c)
    def ellipse(b,fill=False,w=6):
        d.ellipse(tuple(int(v*S) for v in b),fill=c if fill else None,outline=None if fill else c,width=int(w*S))
    def rect(b,r=5,fill=False,w=6):
        d.rounded_rectangle(tuple(int(v*S) for v in b),radius=int(r*S),fill=c if fill else None,outline=None if fill else c,width=int(w*S))
    def arc(b,a,z,w=6):
        d.arc(tuple(int(v*S) for v in b),a,z,fill=c,width=int(w*S))
    if kind=="euro":
        arc((27,17,80,83),43,317,8)
        line((17,42,62,42),6); line((17,58,57,58),6)
    elif kind=="wallet":
        rect((15,27,83,79),10)
        line((23,27,65,17,73,27),5)
        rect((57,44,87,64),5)
        ellipse((66,51,72,57),True)
    elif kind=="target":
        ellipse((15,15,85,85)); ellipse((29,29,71,71)); ellipse((43,43,57,57),True)
    elif kind=="route":
        ellipse((15,65,35,85)); ellipse((65,15,85,35))
        line((35,75,65,75,76,65,76,57,66,49,35,49,25,40,25,32,36,25,65,25),6)
    elif kind=="clock":
        ellipse((15,15,85,85)); line((50,29,50,51,66,61),7)
    elif kind=="fuel":
        rect((20,16,60,84),6)
        rect((29,26,51,43),3,w=4)
        line((14,84,67,84),6)
        line((60,40,73,40,81,49,81,70,73,76,68,70),5)
        line((69,23,82,36),5)
    elif kind=="coffee":
        line((20,39,70,39,66,73,57,81,32,81,24,73,20,39),6)
        arc((59,42,87,68),-90,90,6)
        line((17,88,77,88),5)
        line((34,15,30,23,35,30),5); line((53,15,49,23,54,30),5)
    elif kind=="shield":
        line((50,13,81,25,78,56,68,73,50,87,32,73,22,56,19,25,50,13),6)
        line((34,49,46,61,67,37),7)
    elif kind=="receipt":
        line((25,14,75,14,75,86,66,80,58,86,50,80,42,86,34,80,25,86,25,14),5)
        line((37,34,63,34),5); line((37,49,63,49),5); line((37,64,54,64),5)
    elif kind=="check":
        ellipse((14,14,86,86)); line((31,50,44,64,70,36),7)
    elif kind=="truck":
        rect((10,27,59,68),4)
        line((59,40,77,40,90,55,90,70,59,70),5)
        ellipse((21,64,39,82),True); ellipse((67,64,85,82),True)
        line((39,72,67,72),5)
    elif kind=="layers":
        line((50,17,87,36,50,55,13,36,50,17),5)
        line((15,52,50,70,85,52),5)
        line((15,67,50,85,85,67),5)
    elif kind=="sliders":
        for y,x in [(25,35),(50,65),(75,43)]:
            line((15,y,85,y),5)
            d.ellipse(tuple(int(v*S) for v in (x-9,y-9,x+9,y+9)),fill=(3,24,48,255),outline=c,width=5*S)
    elif kind=="share":
        line((30,50,70,25),6); line((30,50,70,75),6)
        for x,y in [(27,50),(73,23),(73,77)]:
            ellipse((x-11,y-11,x+11,y+11),True)
    elif kind=="eye":
        # Eye outline made from two curves.
        upper=[]; lower=[]
        for i in range(41):
            x=12+76*i/40
            dy=25*math.sin(math.pi*i/40)
            upper.append((x,50-dy)); lower.append((x,50+dy))
        line(upper+lower[1:]+[upper[0]],5)
        ellipse((38,38,62,62))
    elif kind=="chart":
        line((16,16,16,84,87,84),5)
        rect((28,55,40,75),2,True); rect((49,39,61,75),2,True); rect((70,22,82,75),2,True)
    elif kind=="calendar":
        rect((16,23,84,84),8)
        line((16,42,84,42),5)
        line((34,14,34,31),6); line((66,14,66,31),6)
        for x in [34,50,66]:
            for y in [55,70]:
                ellipse((x-3,y-3,x+3,y+3),True)
    elif kind=="globe":
        ellipse((15,15,85,85),w=5)
        ellipse((34,15,66,85),w=5)
        line((16,50,84,50),5)
        line((23,31,77,31),4); line((23,69,77,69),4)
    return im.resize((100,100),Image.Resampling.LANCZOS)

def badge(base,cx,cy,kind,label,color):
    r=73
    m=Image.new("L",(W,H),0)
    ImageDraw.Draw(m).ellipse((cx-r,cy-r,cx+r,cy+r),fill=255)
    glow(base,m,color,25,1.0)
    d=ImageDraw.Draw(base)
    # Supersampled circular badge.
    S=3; size=2*r+12
    b=Image.new("RGBA",(size*S,size*S),(0,0,0,0))
    bd=ImageDraw.Draw(b)
    def box(p): return tuple(int(v*S) for v in p)
    bd.ellipse(box((6,10,size-6,size-2)),fill=(0,5,18,255))
    bd.ellipse(box((6,6,size-6,size-6)),fill=tuple(color)+(255,))
    bd.ellipse(box((11,11,size-11,size-11)),fill=(4,24,53,255))
    bd.ellipse(box((19,19,size-19,size-19)),outline=tuple(int(v*.45) for v in color)+(255,),width=2*S)
    b=b.resize((size,size),Image.Resampling.LANCZOS)
    base.alpha_composite(b,(cx-size//2,cy-size//2))
    ic=icon(kind,color).resize((88,88),Image.Resampling.LANCZOS)
    base.alpha_composite(ic,(cx-44,cy-44))

    words=label.split(" ")
    if len(label)>11 and len(words)>1:
        # Balanced two-line label.
        candidates=[(" ".join(words[:i])," ".join(words[i:])) for i in range(1,len(words))]
        pair=min(candidates,key=lambda p:max(len(p[0]),len(p[1])))
    else:
        pair=(label,)
    for i,t in enumerate(pair):
        centered(base,t,cy+r+19+i*34,30,maxw=190,color=WHITE,path=HEAD,cx=cx)

def truck_art(base):
    src=Image.open(ROOT/"app/src/main/res/drawable-nodpi/hero_truck.webp").convert("RGBA")
    # Show the complete brand truck in a glowing, slightly tilted frame.
    tw,th=210,184
    tile=Image.new("RGBA",(tw,th),(3,20,48,255))
    art=src.resize((tw,round(src.height*tw/src.width)),Image.Resampling.LANCZOS)
    tile.alpha_composite(art,(0,(th-art.height)//2))
    tile.putalpha(rounded_mask((tw,th),(0,0,tw-1,th-1),25))
    framed=Image.new("RGBA",(tw+12,th+12),(0,0,0,0))
    fd=ImageDraw.Draw(framed)
    fd.rounded_rectangle((0,0,tw+11,th+11),radius=31,fill=(35,165,255,255))
    fd.rounded_rectangle((3,3,tw+8,th+8),radius=28,fill=(3,15,38,255))
    framed.alpha_composite(tile,(6,6))
    framed=framed.rotate(4,resample=Image.Resampling.BICUBIC,expand=True)
    x=132-framed.width//2
    y=1585-framed.height//2
    layer=Image.new("RGBA",(W,H),(0,0,0,0))
    layer.alpha_composite(framed,(x,y))
    glow(base,layer.getchannel("A"),BLUE,28,1.3)
    base.alpha_composite(layer)

def phone(base,raw):
    # Preserve the complete, undistorted app screen.
    sh=1328; sw=747
    x=270; y=397
    bez=13
    outer=(x-bez,y-bez,x+sw+bez,y+sh+bez)
    om=rounded_mask((W,H),outer,55)
    shadow=ImageChops.offset(om,0,18)
    glow(base,shadow,(0,0,0),25,1.8)
    glow(base,om,BLUE,34,1.25)
    glow(base,om,GREEN,13,.65)

    d=ImageDraw.Draw(base)
    # Side buttons.
    d.rounded_rectangle((outer[2]-1,y+210,outer[2]+7,y+310),radius=3,fill=(55,130,190,255))
    d.rounded_rectangle((outer[0]-7,y+170,outer[0]+1,y+245),radius=3,fill=(55,190,160,255))
    d.rounded_rectangle((outer[0]-7,y+265,outer[0]+1,y+340),radius=3,fill=(55,190,160,255))

    rim=gradient((W,H),(92,255,160),(20,145,255))
    rim.putalpha(om)
    base.alpha_composite(rim)
    inner=rounded_mask((W,H),(outer[0]+4,outer[1]+4,outer[2]-4,outer[3]-4),51)
    solid(base,inner,(3,8,20))

    screen=Image.open(RAW/raw).convert("RGB")
    assert screen.size==(1080,1920), (raw,screen.size)
    screen=screen.resize((sw,sh),Image.Resampling.LANCZOS)
    sm=rounded_mask((sw,sh),(0,0,sw-1,sh-1),42)
    base.paste(screen,(x,y),sm)
    return (x,y,sw,sh)

def render(s,index):
    im=background(index)
    # Small brand header.
    logo=Image.open(ROOT/"app/src/main/res/drawable-nodpi/brand_logo.webp").convert("RGBA")
    logo.thumbnail((64,64),Image.Resampling.LANCZOS)
    f=font(HEAD,35)
    label="SHIFTPAY TRUCKER"
    d=ImageDraw.Draw(im)
    tw=d.textlength(label,font=f)
    total=64+12+tw
    lx=int((W-total)/2)
    im.alpha_composite(logo,(lx,35))
    d.text((lx+76,49),label,font=f,fill=(220,235,255,255))

    headline(im,s["title"][0],116,False,size=119)
    headline(im,s["title"][1],229,True,size=119)
    centered(im,s["sub"],337,36,maxw=960)

    truck_art(im)
    box=phone(im,s["raw"])
    for j,(kind,label) in enumerate(s["badges"]):
        badge(im,132,[535,855,1175][j],kind,label,GREEN if j!=1 else (55,190,255))

    # Bottom slogan banner.
    bb=(48,1780,1032,1878)
    bm=rounded_mask((W,H),bb,28)
    glow(im,bm,GREEN,22,.65)
    g=gradient((W,H),(139,255,119),(30,220,139),horizontal=True)
    g.putalpha(bm); im.alpha_composite(g)
    d=ImageDraw.Draw(im)
    d.rounded_rectangle(bb,radius=28,outline=(190,255,180,255),width=2)
    f=fit(HEAD,s["slogan"],65,900)
    tb=d.textbbox((0,0),s["slogan"],font=f)
    centered(im,s["slogan"],1829-(tb[3]-tb[1])/2,65,maxw=900,color=(2,20,40),path=HEAD)

    out=OUT/(s["name"]+".png")
    im.convert("RGB").save(out,optimize=True)
    return out

if __name__=="__main__":
    paths=[render(s,i) for i,s in enumerate(SCREENS)]
    sheet=Image.new("RGB",(4*360,2*640),(0,0,0))
    for i,p in enumerate(paths):
        sheet.paste(Image.open(p).resize((360,640),Image.Resampling.LANCZOS),((i%4)*360,(i//4)*640))
        print(p)
    sheet.save("/tmp/shiftpay-premium-sheet.jpg",quality=92)
