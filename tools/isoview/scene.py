"""Isometric render of a Scene.java dump: planned ground plus the giant tree, true proportions unless VEX is given.
usage: scene.py in.txt out.jpg TW [VEX] [rot 0-3]"""
import sys
from PIL import Image, ImageDraw

src, dst, TW = sys.argv[1], sys.argv[2], float(sys.argv[3])
VEX = float(sys.argv[4]) if len(sys.argv) > 4 else 1.0
ROT = int(sys.argv[5]) if len(sys.argv) > 5 else 0
head = open(src, encoding='utf-8').readline()
k = int(head.split('| k ')[1].split()[0])
style = head.split('| style ')[1].split()[0]
BH = 0.6 * TW / k * VEX          # px per block of height
cols = {}
for line in open(src, encoding='utf-8'):
    if line.startswith('#'):
        continue
    i, j, y, w, kind, flag, runs = line.split()
    rr = []
    if runs != '-':
        for r in runs.split(','):
            a, b, t = r.split(':')
            rr.append((int(a), int(b), t))
    cols[(int(i), int(j))] = (int(y), int(w), kind, int(flag), rr)
n = max(c[0] for c in cols) + 1
rot = [lambda a, b: (a, b), lambda a, b: (n - 1 - b, a), lambda a, b: (n - 1 - a, n - 1 - b), lambda a, b: (b, n - 1 - a)][ROT]
grid = {rot(i, j): c for (i, j), c in cols.items()}

BANDS = [(152, 94, 66), (161, 83, 37), (161, 83, 37), (143, 61, 46), (152, 94, 66), (186, 133, 35), (209, 178, 161),
         (161, 83, 37), (143, 61, 46), (143, 61, 46), (77, 51, 35), (135, 107, 98)]


def jit(c, a, b, amt=9):
    h = (a * 73856093 ^ b * 19349663) & 0xffff
    d = (h % (2 * amt + 1)) - amt
    return tuple(max(0, min(255, v + d)) for v in c)


def sh(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def surf(c):
    y, w, kind, flag, rr = c
    if flag == 1:
        return 62
    return w if w != -999 and w > y else y


ymax = max(max(surf(c), max([r[1] for r in c[4]], default=-99)) for c in grid.values())
ymin = min(c[0] for c in grid.values()) - 2
W = int(n * TW + 60)
H = int(n * TW / 2 + (ymax - ymin) * BH + 80)
img = Image.new('RGB', (W, H))
d = ImageDraw.Draw(img)
for yy in range(H):
    t = yy / H
    d.line([(0, yy), (W, yy)], fill=(int(140 + 70 * t), int(190 + 45 * t), int(236 + 12 * t)))
ox, oy = W / 2, 40 + (ymax - ymin) * BH


def P(i, j, y):
    return (ox + (i - j) * TW / 2, oy + (i + j) * TW / 4 - (y - ymin) * BH)


def prism(i, j, y0, y1, top, left, right):
    """Column from height y0 to y1 (blocks): left face (+j side), right face (+i side), top."""
    if y1 <= y0:
        return
    a, b, c2 = P(i, j + 1, y1), P(i + 1, j + 1, y1), P(i + 1, j, y1)
    a0, b0, c0 = P(i, j + 1, y0), P(i + 1, j + 1, y0), P(i + 1, j, y0)
    d.polygon([a, b, b0, a0], fill=left)
    d.polygon([b, c2, c0, b0], fill=right)
    d.polygon([P(i, j, y1), c2, b, a], fill=top)


def ground_colors(c, i, j, drop):
    y, w, kind, flag, rr = c
    if flag == 1 or (w != -999 and w >= y):
        base = (55, 104, 200)
        return base, sh(base, .8), sh(base, .9)
    if flag == 3:
        return (225, 240, 255), (200, 220, 250), (210, 230, 255)
    if flag == 2:
        top = (180, 150, 96)
    elif kind == 'FLOOR':
        top = jit((98, 168, 64), i, j)
    else:
        top = jit((96, 156, 62), i, j)
    if drop >= 3 * k and kind in ('BAND', 'BERM', 'OUTER'):
        top = BANDS[(y // 3) % len(BANDS)] if style == 'TERRACOTTA' and kind == 'BAND' else (130, 130, 126)
    if style == 'TERRACOTTA' and kind == 'BAND':
        side = BANDS[(y // 4) % len(BANDS)]
    else:
        side = (118, 98, 80) if drop < 3 * k else jit((128, 128, 124), i, y, 6)
    return top, sh(side, .72), sh(side, .88)


for s in range(2 * n - 1):
    for i in range(max(0, s - n + 1), min(n, s + 1)):
        j = s - i
        c = grid[(i, j)]
        y, w, kind, flag, rr = c
        top_y = surf(c)
        front = [grid.get((i + 1, j)), grid.get((i, j + 1))]
        low = min([surf(f) for f in front if f] + [top_y])
        nbs = [grid.get(p) for p in ((i + 1, j), (i, j + 1), (i - 1, j), (i, j - 1))]
        drop = y - min(nb[0] for nb in nbs if nb)
        tc, lc, rc = ground_colors(c, i, j, drop)
        # Banded red cliffs: draw the face in 3-block slices so the strata show.
        if style == 'TERRACOTTA' and kind == 'BAND' and drop >= 3 * k:
            for h in range(int(low), int(top_y), 3):
                bc = BANDS[(h // 3) % len(BANDS)]
                prism(i, j, h, min(top_y, h + 3), bc, sh(bc, .72), sh(bc, .88))
            prism(i, j, top_y - .01, top_y, tc, lc, rc)
        else:
            prism(i, j, min(low, top_y - 1), top_y, tc, lc, rc)
        for (a, b, t) in rr:
            a = max(a, top_y)
            if b + 1 <= a:
                continue
            if t == 'W':
                col = jit((92, 62, 38), i, a, 6)
            else:
                g = min(1.0, .78 + (b - ymin) / max(1, ymax - ymin) * .35)
                col = sh(jit((58, 128, 52), i * 3 + a, j, 12), g)
            prism(i, j, a, b + 1, sh(col, 1.08), sh(col, .7), sh(col, .86))

img.convert('RGB').save(dst, quality=88)
print(dst, img.size)
