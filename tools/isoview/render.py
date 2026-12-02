"""Isometric block render of a planned window dumped by Dump.java (heights straight from the 0.4.0 terrain plan)."""
import sys, math, random
from PIL import Image, ImageDraw

src, dst = sys.argv[1], sys.argv[2]
TW = float(sys.argv[3]) if len(sys.argv) > 3 else 6.0   # tile width in px
BH = float(sys.argv[4]) if len(sys.argv) > 4 else 2.6   # px per block of height
head = open(src, encoding='utf-8').readline().split()
dirx, dirz = float(head[head.index('dir') + 1]), float(head[head.index('dir') + 2])
style = head[-1]
cols = {}
for line in open(src, encoding='utf-8'):
    if line.startswith('#'):
        continue
    u, v, y, w, kind, wf, sp, lg, flag = line.split()
    cols[(int(u), int(v))] = (int(y), int(w), kind, int(wf), int(sp), lg, int(flag))
n = max(k[0] for k in cols) + 1

# Pick the 90-degree view whose depth axis best matches the direction into the basin.
rots = [lambda a, b: (a, b), lambda a, b: (n - 1 - b, a), lambda a, b: (n - 1 - a, n - 1 - b), lambda a, b: (b, n - 1 - a)]
vec = [lambda x, z: (x, z), lambda x, z: (-z, x), lambda x, z: (-x, -z), lambda x, z: (z, -x)]
flip = -1 if (len(sys.argv) > 5 and sys.argv[5] == 'facefall') else 1
best = max(range(4), key=lambda r: -flip * (vec[r](dirx, dirz)[0] + vec[r](dirx, dirz)[1]))
grid = {}
for (u, v), c in cols.items():
    grid[rots[best](u, v)] = c

BANDS = [(152, 94, 66), (161, 83, 37), (161, 83, 37), (143, 61, 46), (152, 94, 66), (186, 133, 35), (209, 178, 161),
         (161, 83, 37), (143, 61, 46), (143, 61, 46), (77, 51, 35), (135, 107, 98)]
rnd = random.Random(7)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def jitter(c, i, j, amt=10):
    h = (i * 73856093 ^ j * 19349663) & 0xffff
    d = (h % (2 * amt + 1)) - amt
    return tuple(max(0, min(255, v + d)) for v in c)


def ground(i, j):
    c = grid.get((i, j))
    return c[1] if c and c[1] != -999 else (c[0] if c else -64)


def top_color(c, i, j, drop):
    y, w, kind, wf, sp, lg, flag = c
    if flag == 1 or kind == 'WATER' or (w != -999 and w >= y):
        return (52, 98, 196) if (flag == 1 or w >= 60) else (60, 120, 205)
    if flag == 2:
        return (176, 146, 92)
    if drop >= 3 and kind in ('BAND', 'BERM', 'OUTER'):
        if style == 'TERRACOTTA' and kind == 'BAND':
            return BANDS[(y // 3) % len(BANDS)]
        return (128, 128, 124)
    if kind == 'BERM':
        return jitter((104, 160, 66), i, j)
    if kind == 'FLOOR':
        return jitter((96, 168, 62), i, j)
    return jitter((92, 150, 60), i, j)


def side_color(c, h, i, j):
    y, w, kind, *_ = c
    if style == 'TERRACOTTA' and kind == 'BAND':
        return BANDS[(h // 3) % len(BANDS)]
    if h >= y - 3 and kind in ('BERM', 'FLOOR', 'UNTOUCHED', 'OUTER'):
        return (121, 85, 58)
    return jitter((125, 125, 122), i, h, 6)


# Screen extents
ys = [max(c[0], c[1]) for c in grid.values()]
ymax, ymin = max(ys), min(c[0] for c in grid.values())
W = int(n * TW + 40)
H = int(n * TW / 2 + (ymax - ymin) * BH + 80)
img = Image.new('RGB', (W, H), (150, 196, 235))
d = ImageDraw.Draw(img)
# Sky gradient
for yy in range(H):
    t = yy / H
    d.line([(0, yy), (W, yy)], fill=(int(150 + 60 * t), int(196 + 40 * t), int(235 + 10 * t)))
ox, oy = W / 2, 30 + (ymax - ymin) * BH


def P(i, j, y):
    return (ox + (i - j) * TW / 2, oy + (i + j) * TW / 4 - (y - ymin) * BH)


for s in range(2 * n - 1):
    for i in range(max(0, s - n + 1), min(n, s + 1)):
        j = s - i
        c = grid[(i, j)]
        y, w, kind, wf, sp, lg, flag = c
        surf = w if (w != -999 and w > y) else y
        if flag == 1:
            surf = max(y, 62)
        nb = [grid.get((i + 1, j)), grid.get((i, j + 1)), grid.get((i - 1, j)), grid.get((i, j - 1))]
        lows = [ground(i + 1, j), ground(i, j + 1)]
        drop = y - min(k[0] for k in nb if k) if all(nb) else 0
        # Left face (toward +j) and right face (toward +i)
        for face, low, f in ((0, lows[1], .72), (1, lows[0], .86)):
            bottom = min(surf, max(low, ymin))
            if bottom >= surf:
                continue
            for h in range(int(bottom), int(surf)):
                if w != -999 and h >= y:
                    col = (40, 90, 185)
                else:
                    col = side_color(c, h, i, j)
                a = P(i, j + 1, h + 1) if face == 0 else P(i + 1, j + 1, h + 1)
                b = P(i + 1, j + 1, h + 1) if face == 0 else P(i + 1, j, h + 1)
                if h + 1 > surf:
                    continue
                quad = [a, b, (b[0], b[1] + BH), (a[0], a[1] + BH)]
                d.polygon(quad, fill=shade(col, f))
        col = top_color(c, i, j, drop)
        d.polygon([P(i, j, surf), P(i + 1, j, surf), P(i + 1, j + 1, surf), P(i, j + 1, surf)], fill=col)
        # Falling sheet: a curtain of white water from the spring down to the pool.
        if wf == 2 and sp > y:
            for h in range(y, sp + 1):
                a, b = P(i, j + 1, h + 1), P(i + 1, j + 1, h + 1)
                tone = 235 - (h * 7 + i * 13 + j * 5) % 40
                d.polygon([a, b, (b[0], b[1] + BH), (a[0], a[1] + BH)], fill=(tone - 20, tone, 255))
            p = P(i, j, sp + 1)
        # Fallen logs on the floor
        if lg != '-':
            layers = int(lg[1])
            wood = (78, 52, 30) if lg[0] == 'L' else (112, 84, 52)
            for l in range(layers):
                hh = y + l
                d.polygon([P(i, j + 1, hh + 1), P(i + 1, j + 1, hh + 1), (P(i + 1, j + 1, hh + 1)[0], P(i + 1, j + 1, hh + 1)[1] + BH), (P(i, j + 1, hh + 1)[0], P(i, j + 1, hh + 1)[1] + BH)], fill=shade(wood, .75))
                d.polygon([P(i + 1, j, hh + 1), P(i + 1, j + 1, hh + 1), (P(i + 1, j + 1, hh + 1)[0], P(i + 1, j + 1, hh + 1)[1] + BH), (P(i + 1, j, hh + 1)[0], P(i + 1, j, hh + 1)[1] + BH)], fill=shade(wood, .9))
                top = (88, 130, 52) if (i * 7 + j * 3) % 5 < 2 else wood
                d.polygon([P(i, j, hh + 1), P(i + 1, j, hh + 1), P(i + 1, j + 1, hh + 1), P(i, j + 1, hh + 1)], fill=top)

img.save(dst, quality=90)
print(dst, img.size)
