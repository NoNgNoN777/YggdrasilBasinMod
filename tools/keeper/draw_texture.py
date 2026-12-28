"""Paint the branch keeper's own 64x64 texture, laid out for the villager model.

    python tools/keeper/draw_texture.py <repo root>

A bark-brown cloak with leaves on the shoulders and a leaf hood. Every pixel comes from a fixed seed.
"""
import random
import sys
from pathlib import Path

from PIL import Image

SKIN = [(176, 128, 98), (168, 120, 92), (184, 136, 104)]
BARK = [(86, 61, 38), (74, 52, 33), (98, 71, 45)]
DARK = [(55, 39, 26), (48, 34, 22), (62, 45, 30)]
LEAF = [(70, 112, 40), (88, 136, 46), (56, 92, 34), (110, 156, 56)]
WOOD = [(150, 112, 70), (138, 102, 62)]
BEARD = [(140, 146, 110), (122, 130, 96), (156, 160, 126)]


def main(repo):
    rng = random.Random(1300)
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    def px(x, y, colour):
        image.putpixel((x, y), colour + (255,))

    def fill(x, y, w, h, shades):
        for i in range(x, x + w):
            for j in range(y, y + h):
                px(i, j, rng.choice(shades))

    def box(u, v, w, h, d, shades):
        """All six faces of a model box whose texture starts at (u, v)."""
        fill(u + d, v, w, d, shades)
        fill(u + d + w, v, w, d, shades)
        fill(u, v + d, d + w + d + w, h, shades)

    def leaves(x, y, w, h, keep):
        for i in range(x, x + w):
            for j in range(y, y + h):
                if rng.random() < keep:
                    px(i, j, rng.choice(LEAF))

    box(0, 0, 8, 10, 8, SKIN)          # head
    box(24, 0, 2, 4, 2, SKIN)          # nose
    box(16, 20, 8, 12, 6, DARK)        # body
    box(0, 38, 8, 20, 6, BARK)         # cloak
    box(44, 22, 4, 8, 4, BARK)         # arms
    box(40, 38, 8, 4, 4, BARK)         # crossed arms
    box(0, 22, 4, 12, 4, DARK)         # legs

    # Face (front of the head is at 8..15, 8..17): heavy brow, green eyes, mossy beard.
    fill(9, 11, 6, 1, DARK)
    for x, colour in ((9, (222, 226, 214)), (10, (60, 128, 70)), (13, (60, 128, 70)), (14, (222, 226, 214))):
        px(x, 12, colour)
    fill(9, 15, 6, 3, BEARD)
    fill(10, 15, 4, 1, DARK)
    # Sides and back of the head are covered by hair the colour of the beard.
    fill(0, 8, 8, 3, BEARD)
    fill(16, 8, 16, 3, BEARD)
    fill(24, 11, 8, 4, BEARD)
    fill(8, 0, 8, 8, BEARD)

    # Grain down the cloak, a seam at the front and a rope belt.
    for x in range(0, 28, 3):
        fill(x, 44, 1, 20, DARK)
    fill(9, 44, 2, 20, DARK)
    fill(0, 54, 28, 1, WOOD)
    # Leaves on the shoulders: the top of the cloak and of the arms, thinning downwards.
    fill(6, 38, 8, 6, LEAF)
    for row, keep in enumerate((1.0, .7, .35)):
        leaves(0, 44 + row, 28, 1, keep)
    fill(48, 22, 4, 4, LEAF)
    leaves(44, 26, 16, 2, .6)
    # Bare hands at the end of the crossed arms.
    fill(44, 44, 8, 2, SKIN)
    # Boots.
    fill(0, 34, 16, 4, BARK)

    # Hood: the hat layer (head box at 32,0), leaves over the top, sides and back, open at the face.
    fill(40, 0, 8, 8, LEAF)
    for x, width in ((32, 8), (48, 8), (56, 8)):
        fill(x, 8, width, 3, LEAF)
        leaves(x, 11, width, 2, .5)
    fill(40, 8, 8, 1, LEAF)
    leaves(40, 9, 8, 1, .35)

    target = Path(repo) / "src/main/resources/assets/yggdrasil/textures/entity/branch_keeper.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    image.save(target)
    print(target)


if __name__ == "__main__":
    main(sys.argv[1])
