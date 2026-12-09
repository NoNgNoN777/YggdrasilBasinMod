"""Render four block study models and four review diagrams. Run after RouteSurvey from the repository root."""
import math
from collections import defaultdict
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path("concept/v090")
data = defaultdict(list)
for line in Path("build/expeditions/sample.txt").read_text().splitlines():
    key, *values = line.split()
    data[key].append(list(map(float, values)))
SKY = "#beddf0"
palette = dict(grass="#77a455", soil="#876741", water="#4482bb", oak="#bd965d",
               beam="#6a4831", roof="#846243", light="#ffd671", leaf="#64904e",
               paper="#f4e3b9", ink="#4e805c", flag="#407fb5", stone="#899683")
def color(key, f):
    s = palette[key][1:]
    return tuple(round(int(s[i:i+2],16)*f) for i in (0,2,4))

def blocks(scene):
    v = {}
    def fill(x,y,z,w,h,d,k):
        for i in range(x,x+w):
            for j in range(y,y+h):
                for l in range(z,z+d): v[i,j,l]=k
    for x in range(22):
        for z in range(18):
            k = "water" if scene in ("port","journal") and z>=7 else "grass"
            fill(x,-1,z,1,1,1,"soil"); fill(x,0,z,1,1,1,k)
    if scene=="map":
        # Open map on a survey table; crop walls so the sheet is visible.
        for x in (4,16):
            for z in (4,13): fill(x,1,z,1,4,1,"beam")
        fill(3,5,3,15,1,12,"oak"); fill(4,6,4,13,1,10,"paper")
        for x in range(5,16): fill(x,6,8+round(2*math.sin(x/3)),1,1,1,"water")
        for x,z in [(11,6),(10,7),(11,7),(12,7),(11,8)]: fill(x,6,z,1,1,1,"ink")
        fill(2,1,6,1,8,1,"beam"); fill(2,9,6,1,1,1,"light")
    if scene=="port":
        for x in range(2,19):
            y=round(3+8*math.sin((x-2)*math.pi/16))
            fill(x,y,3,1,3,3,"beam")
        for x in (2,18): fill(x,1,3,1,4,3,"beam")
        fill(6,1,4,8,1,5,"oak")
        for x in (6,13):
            for z in (4,8): fill(x,2,z,1,3,1,"beam")
        for z in range(3,10): fill(5,5+min(z-3,9-z),z,10,1,1,"roof")
        fill(7,1,8,3,1,7,"oak")
        for x in (7,9): fill(x,1,14,1,3,1,"beam")
        fill(9,4,14,1,1,1,"light")
    if scene=="journal":
        fill(2,1,5,4,1,6,"oak");fill(3,2,7,1,2,1,"beam");fill(2,4,7,3,1,2,"paper")
        for x in (10,13): fill(x,1,6,1,6,1,"beam");fill(x+1,5,6,2,2,1,"flag")
        fill(19,1,6,1,4,1,"beam");fill(19,5,6,1,1,1,"light")
        fill(8,1,12,5,1,2,"oak")
    if scene=="canopy":
        fill(4,1,4,5,16,4,"beam")
        for i in range(10): fill(8+i,9+i//3,5,1,2,3,"beam")
        for i in range(11):
            fill(4+i,2+i,8,2,1,2,"oak")
        fill(14,12,5,6,1,6,"oak")
        for x in (14,17,19): fill(x,13,5,1,2,1,"beam")
        fill(14,15,5,6,1,1,"oak")
        for x in range(1,12):
            for z in range(2,9):
                if (x-6)**2+(z-5)**2<28: fill(x,17,z,1,2,1,"leaf")
    return v

def iso(scene):
    cells=blocks(scene)
    def p(x,y,z): return ((x-z)*14,(x+z)*7-y*15)
    polys=[]
    for (x,y,z),k in sorted(cells.items(),key=lambda kv:(sum(kv[0]),kv[0])):
        for off, face, shade in [
            ((0,0,1),[(0,0,1),(1,0,1),(1,1,1),(0,1,1)],.72),
            ((1,0,0),[(1,0,0),(1,0,1),(1,1,1),(1,1,0)],.85),
            ((0,1,0),[(0,1,0),(1,1,0),(1,1,1),(0,1,1)],1)]:
            if (x+off[0],y+off[1],z+off[2]) not in cells:
                polys.append(([p(x+a,y+b,z+c) for a,b,c in face],color(k,shade)))
    points=[pt for face,c in polys for pt in face]
    xs,ys=zip(*points); im=Image.new("RGB",(680,470),SKY); d=ImageDraw.Draw(im)
    scale=min(608/(max(xs)-min(xs)),405/(max(ys)-min(ys)))
    cx, cy = (max(xs)+min(xs))/2, (max(ys)+min(ys))/2
    for face,c in polys:
        d.polygon([(340+(x-cx)*scale,235+(y-cy)*scale) for x,y in face],fill=c)
    im.save(OUT/(scene+"-iso.png"))

def diagram(scene):
    im=Image.new("RGB",(680,470),"#8eb66c"); d=ImageDraw.Draw(im)
    font=ImageFont.truetype("C:/Windows/Fonts/arialbd.ttf",20)
    def label(x,y,t):
        b=d.textbbox((x,y),t,font=font)
        d.rectangle((b[0]-5,b[1]-4,b[2]+5,b[3]+4),fill="#273c35")
        d.text((x,y),t,font=font,fill="white")
    if scene=="map":
        tx,tz=data["tree"][0]
        def pt(x,z): return 312+(x-tx)*.43,224+(z-tz)*.43
        waterways=defaultdict(list)
        for n,x,z in data["creek"]: waterways[n].append(pt(x,z))
        for pts in waterways.values(): d.line(pts,fill="#4381be",width=7)
        for x,z in data["arch"]:
            a,b=pt(x,z); d.ellipse((a-3,b-3,a+3,b+3),fill="#745436")
        for key,name in [("cell","CELL"),("tree","TREE"),("dock","PIER")]:
            x,y=pt(*data[key][0][-2:]);d.ellipse((x-6,y-6,x+6,y+6),fill="#ffdb72");label(x+9,y-12,name)
        d.line((25,429,111,429),fill="white",width=4);label(24,391,"200 m")
    if scene=="port":
        d.rectangle((0,151,680,470),fill="#4985be")
        d.rectangle((140,122,216,300),fill="#c6a476")
        d.rectangle((65,40,228,134),fill="#705039");label(84,67,"STORE")
        for i in range(7):
            d.line((239+27*i,210,239+27*i,372),fill="white",width=2)
            d.line((239,210+27*i,401,210+27*i),fill="white",width=2)
        label(260,378,"6 x 6");label(439,264,"RETURN")
        d.arc((288,218,510,350),180,450,fill="#fbd675",width=6)
    if scene=="journal":
        for pts in [[(-10,369),(135,350),(290,233),(420,220),(675,95)],[(290,233),(335,117),(440,-10)]]:
            d.line(pts,fill="#4381be",width=52,joint="curve")
        route=[(35,361),(133,350),(290,233),(419,220),(620,122)]
        d.line(route,fill="#ffdf77",width=4)
        for i,(x,y) in enumerate([route[0],(250,218),route[-1]]):
            d.ellipse((x-8,y-8,x+8,y+8),fill="white");label(x-12,y+18,str(i+1))
    if scene=="canopy":
        d.rectangle((0,0,680,470),fill=SKY)
        # Elevation: horizontal distance from trunk and absolute Y from the actual skeleton.
        for x,y,z,vx,vy,vz in data["branch"]:
            tx,tz=data["tree"][0]
            a=math.hypot(x-tx,z-tz);b=math.hypot(x+vx-tx,z+vz-tz)
            d.line((90+a*2.6,426-y*1.17,90+b*2.6,426-(y+vy)*1.17),fill="#755237",width=6)
        d.line((90,425,90,61),fill="#785b3e",width=15)
        for y in (100,200,300):
            d.line((35,426-y*1.17,644,426-y*1.17),fill="#a1bfd0")
            label(8,397-y*1.17,str(y))
        label(370,400,"Y / BRANCH PROFILE")
    im.save(OUT/(scene+"-plan.png"))

for scene in ("map","port","journal","canopy"):
    iso(scene); diagram(scene)
