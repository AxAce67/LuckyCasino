"""Draws the slot symbols (16x16) into the bundled resource pack.

Run from the repository root: python3 tools/draw-symbols.py
Needs Pillow. Replace the PNGs with your own art at any time; this is only the starting set.
"""
import math
import os
from PIL import Image

OUT = "paper/src/main/resources/pack/assets/luckycasino/textures/item"

PALETTE = {
    ".": (0, 0, 0, 0),
    "k": (28, 20, 24, 255),      # outline
    "r": (214, 38, 46, 255),     # red
    "R": (140, 18, 30, 255),     # dark red
    "h": (255, 160, 150, 255),   # red highlight
    "g": (110, 190, 60, 255),    # green
    "G": (52, 110, 40, 255),     # dark green
    "y": (250, 208, 50, 255),    # yellow / gold
    "Y": (200, 150, 20, 255),    # dark yellow
    "o": (150, 96, 20, 255),     # gold shade
    "l": (255, 245, 170, 255),   # light highlight
    "w": (250, 250, 250, 255),   # white
}

CHERRY = """
................
.........GGG....
........GgggG...
.......Gg.GG....
......Gg..G.....
.....G....G.....
....G......G....
...G.......G....
..kkkk....kkkk..
.krrhhk..krrhhk.
krrrrhrkkrrrrhrk
krrrrrrkkrrrrrrk
kRrrrrrkkRrrrrrk
kRRrrrRkkRRrrrRk
.kRRRRk..kRRRRk.
..kkkk....kkkk..
"""

LEMON = """
................
................
..........gg....
.....kkkkkkg....
...kkyyyllykk...
..kyyyyllyyyyk..
.kyyyyyylyyyyyk.
kkyyyyyyyyyyyykk
kYyyyyyyyyyyyyYk
.kYyyyyyyyyyyYk.
..kYYyyyyyyYYk..
...kkYYYYYYkk...
.....kkkkkk.....
................
................
................
"""

BELL = """
................
.......kk.......
......kYYk......
.....kYyyYk.....
....kYylyyYk....
...kYylyyyyYk...
...kYylyyyyYk...
...kYylyyyyYk...
..kYylyyyyyyYk..
..kYyyyyyyyyYk..
.kYyyyyyyyyyyYk.
kooooooooooooook
kkkkkkkkkkkkkkkk
......kYYk......
.......kk.......
................
"""

BAR = """
................
................
................
oooooooooooooooo
oyyyyyyyyyyyyyyo
okkkkkkkkkkkkkko
okkwwkkkwkkwwkko
okkwkwkwkwkwkwko
okkwwkkwwwkwwkko
okkwkwkwkwkwkwko
okkwwkkwkwkwkwko
okkkkkkkkkkkkkko
oyyyyyyyyyyyyyyo
oooooooooooooooo
................
................
"""

SEVEN = """
................
................
.kkkkkkkkkkkkkk.
.krrhhhhhhhrrrk.
.krrrrrrrrrrrrk.
.kRRRRRRRrrrrRk.
.kkkkkkkkrrrRk..
.......krrrRk...
......krrrRk....
......krrRk.....
.....krrrRk.....
.....krrRk......
....krrrRk......
....krrRk.......
....kkkkk.......
................
"""


def grid(art):
    rows = [r for r in art.strip("\n").split("\n")]
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            img.putpixel((x, y), PALETTE[c])
    return img


def grape():
    """Round berries, each drawn over the ones behind it."""
    img = Image.new("RGBA", (16, 16))
    berries = [(5, 6), (10.5, 6), (8, 7.5), (4, 9.5), (7.5, 10.5), (11.5, 9.5), (6, 13), (10, 13)]
    light, mid, dark = (190, 120, 230, 255), (128, 60, 180, 255), (76, 30, 120, 255)
    for cx, cy in berries:
        for y in range(16):
            for x in range(16):
                d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
                if d <= 1.9:
                    shade = light if (x + 0.5 - cx) + (y + 0.5 - cy) < -1.2 else mid if d < 1.4 else dark
                    img.putpixel((x, y), shade)
                elif d <= 2.6 and img.getpixel((x, y))[3] == 0:
                    img.putpixel((x, y), PALETTE["k"])
    for x, y, c in [(8, 1, "G"), (8, 2, "G"), (9, 2, "g"), (10, 1, "g"), (11, 1, "g"), (8, 3, "G")]:
        img.putpixel((x, y), PALETTE[c])
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    art = {
        "cherry": grid(CHERRY),
        "lemon": grid(LEMON),
        "grape": grape(),
        "bell": grid(BELL),
        "bar": grid(BAR),
        "seven": grid(SEVEN),
    }
    for name, img in art.items():
        img.save(os.path.join(OUT, name + ".png"))
    print("wrote", ", ".join(art))


if __name__ == "__main__":
    main()
