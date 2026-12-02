"""Block cross-section of the rim from the 0.4.0 terrain plan: basin floor, cliff, raised ridge, vanilla ground."""
import sys, os
from PIL import Image, ImageDraw, ImageFont

rows = [l.split() for l in open(sys.argv[1], encoding='utf-8') if not l.startswith('#')]
pts = [(int(s), int(y), int(t), int(w), k) for s, y, t, w, k in rows]
B = 4                       # px per block, both axes (true proportions)
ylo, yhi = 0, 100
W, H = len(pts) * B + 40, (yhi - ylo) * B + 120
img = Image.new('RGB', (W, H), (205, 226, 244))
d = ImageDraw.Draw(img)
fontp = next((f for f in [r'C:/Windows/Fonts/LeelawUI.ttf', r'C:/Windows/Fonts/tahoma.ttf'] if os.path.exists(f)), None)
F = ImageFont.truetype(fontp, 17) if fontp else ImageFont.load_default()
FB = ImageFont.truetype(r'C:/Windows/Fonts/LeelaUIb.ttf', 18) if os.path.exists(r'C:/Windows/Fonts/LeelaUIb.ttf') else F
X0, Y0 = 20, 60


def sx(i): return X0 + i * B
def sy(y): return Y0 + (yhi - y) * B


for i, (s, y, t, w, k) in enumerate(pts):
    for h in range(ylo, y + 1):
        if h == y:
            col = (95, 160, 60)
        elif h >= y - 3 and k != 'BAND':
            col = (125, 88, 58)
        else:
            col = (132, 132, 128) if (h + i) % 7 else (118, 118, 114)
        if h > t and k == 'BERM':          # ground added by the ridge
            col = tuple(min(255, int(c * 1.12)) for c in col)
        d.rectangle([sx(i), sy(h), sx(i) + B - 1, sy(h) + B - 1], fill=col)
    if w != -999:
        for h in range(y + 1, w + 1):
            d.rectangle([sx(i), sy(h), sx(i) + B - 1, sy(h) + B - 1], fill=(64, 120, 210))
# Vanilla ground before the edit (dashed)
for i, (s, y, t, w, k) in enumerate(pts):
    if i % 2 == 0 and s > -5:
        d.line([sx(i), sy(t), sx(i) + B, sy(t)], fill=(200, 40, 40), width=2)
# Labels from the data
rim = next(i for i, p in enumerate(pts) if p[0] == 0)
crest = max(range(rim, min(len(pts), rim + 15)), key=lambda i: pts[i][1])
toe = next((i for i in range(crest, len(pts)) if pts[i][1] <= pts[i][2]), len(pts) - 1)
floor = pts[0][1]
cy = pts[crest][1]
d.text((sx(crest) + 8, sy(cy) - 30), f'Y={cy}', fill=(20, 40, 20), font=FB)
mid = (crest + toe) // 2
run = (toe - crest) or 1
d.text((sx(mid) - 20, sy(pts[mid][1]) - 34), f'<- {run} ->', fill=(20, 40, 20), font=F)
d.text((sx(toe) - 10, sy(pts[toe][2]) + 12), f'Y={pts[toe][2]}', fill=(150, 20, 20), font=F)
d.text((sx(4), sy(floor) - 30), f'Y={floor}', fill=(20, 40, 20), font=F)
d.text((sx(rim) - 60, sy((cy + floor) // 2)), f'{cy - floor}', fill=(20, 20, 20), font=FB)
img.save(sys.argv[2])
print(sys.argv[2], img.size, 'crest', cy, 'floor', floor, 'run', run)
