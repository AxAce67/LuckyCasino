"""Builds the 3D models in the bundled resource pack: the slot cabinet, the printed blackjack felt and the dealer.

Run from the repository root: python3 tools/draw-models.py
Needs Pillow (10.1 or newer, for its built-in font). Writes model JSON and textures.

Models are seen from their south side (+z): that side faces the players. Units are pixels, 16 to a block,
and the bottom centre of each model is (8, 0, 8).
"""
import json
import os
import random
from PIL import Image, ImageDraw, ImageFont

ROOT = "paper/src/main/resources/pack/assets/luckycasino"
MODELS = ROOT + "/models/item"
TEXTURES = ROOT + "/textures/item"

# Same as item/generated, so the south side faces the front like the flat pictures do.
DISPLAY = {"fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}


def font(size):
    return ImageFont.load_default(size=size)


def save_model(name, texture, elements, size=64):
    model = {
        "textures": {"t": "luckycasino:item/" + texture, "particle": "luckycasino:item/" + texture},
        "display": DISPLAY,
        "elements": elements,
    }
    with open(os.path.join(MODELS, name + ".json"), "w") as f:
        json.dump(model, f, separators=(",", ":"))


def box(frm, to, uv, faces=None, south=None):
    """A cuboid. uv is a pixel rectangle (x1, y1, x2, y2) on a 64x64 texture for every face; south overrides the front."""
    def u(r):
        return [r[0] / 4, r[1] / 4, r[2] / 4, r[3] / 4]
    names = faces or ["north", "south", "east", "west", "up", "down"]
    out = {}
    for n in names:
        r = south if (n == "south" and south) else uv
        out[n] = {"uv": u(r), "texture": "#t"}
    return {"from": frm, "to": to, "faces": out}


# --- Slot cabinet --------------------------------------------------------------------------------

RED, DARK, GOLD, BLACK = (0, 0, 16, 16), (16, 0, 32, 16), (32, 0, 48, 16), (48, 0, 64, 16)
WHITE, B_RED, B_YELLOW, B_GREEN = (0, 16, 16, 32), (16, 16, 32, 32), (32, 16, 48, 32), (48, 16, 64, 32)
MARQUEE, CHROME, PANEL = (0, 32, 64, 48), (0, 48, 16, 64), (16, 48, 48, 64)


def slot_texture():
    img = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(img)
    rnd = random.Random(3)

    def fill(r, c, noise=10):
        for y in range(r[1], r[3]):
            for x in range(r[0], r[2]):
                n = rnd.randint(-noise, noise)
                img.putpixel((x, y), (max(0, min(255, c[0] + n)), max(0, min(255, c[1] + n)), max(0, min(255, c[2] + n)), 255))

    fill(RED, (200, 30, 42))
    fill(DARK, (130, 16, 26))
    fill(GOLD, (232, 184, 60), 14)
    for x in range(32, 48):  # a shine line on the gold
        img.putpixel((x, 3), (255, 236, 150, 255))
    fill(BLACK, (24, 22, 28), 4)
    fill(WHITE, (246, 244, 236), 3)
    fill(B_RED, (230, 40, 40), 6)
    fill(B_YELLOW, (250, 210, 40), 6)
    fill(B_GREEN, (60, 200, 70), 6)
    fill(CHROME, (190, 195, 205), 12)
    # Panel on the lower cabinet: red with a gold inset line.
    fill(PANEL, (190, 26, 38))
    d.rectangle([18, 50, 45, 61], outline=(232, 184, 60, 255))
    # Marquee: dark sign with lit letters.
    fill(MARQUEE, (40, 10, 50), 6)
    d.rectangle([0, 32, 63, 47], outline=(232, 184, 60, 255))
    for i, x in enumerate(range(3, 62, 4)):  # bulbs along the top and bottom
        c = (255, 240, 160, 255) if i % 2 == 0 else (255, 120, 60, 255)
        img.putpixel((x, 33), c)
        img.putpixel((x, 46), c)
    f = font(10)
    text = "LUCKY 7"
    w = d.textlength(text, font=f)
    d.text(((64 - w) / 2, 34), text, font=f, fill=(255, 220, 80, 255))
    return img


def slot_model():
    e = [
        box([0.5, 0, 1.5], [15.5, 1.5, 14.5], GOLD),                     # plinth
        box([1, 1.5, 2], [15, 7, 13.5], RED, south=PANEL),               # lower cabinet
        box([3.5, 2.5, 13.5], [12.5, 4, 15], CHROME),                    # coin tray
        box([0.5, 7, 2], [15.5, 8.5, 15.5], GOLD),                       # shelf
        box([3, 8.5, 14.5], [5, 9.2, 15.5], B_RED),                      # buttons
        box([7, 8.5, 14.5], [9, 9.2, 15.5], B_YELLOW),
        box([11, 8.5, 14.5], [13, 9.2, 15.5], B_GREEN),
        box([1, 8.5, 2], [15, 19.5, 12], RED),                           # upper cabinet
        box([3, 8.5, 12], [13, 18, 12.5], WHITE),                        # behind the reels
        box([1, 8.5, 12], [3, 19.5, 14], DARK),                          # window frame
        box([13, 8.5, 12], [15, 19.5, 14], DARK),
        box([3, 18, 12], [13, 19.5, 14], DARK),
        box([0.5, 19.5, 1.5], [15.5, 24, 14.5], GOLD, south=MARQUEE),    # sign
        box([5, 24, 6], [11, 25.5, 10], GOLD),                           # light on top
    ]
    save_model("slot_machine", "slot_machine", e)
    slot_texture().save(os.path.join(TEXTURES, "slot_machine.png"))


# --- Blackjack felt --------------------------------------------------------------------------------

# The felt is 2.8 x 1.6 blocks: x -1.4..1.4, z -0.8..0.8 in the table's frame (z towards the players).
FELT_W, FELT_D = 2.8, 1.6
FELT_PX = 512


def felt_texture():
    h = int(FELT_PX * FELT_D / FELT_W)
    img = Image.new("RGBA", (FELT_PX, FELT_PX), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    rnd = random.Random(5)
    for y in range(h):
        for x in range(FELT_PX):
            n = rnd.randint(-6, 6)
            img.putpixel((x, y), (26 + n, 104 + n, 58 + n, 255))
    gold = (226, 190, 92, 255)
    cream = (236, 228, 200, 255)

    def px(lx, lz):
        return ((lx + FELT_W / 2) / FELT_W * FELT_PX, (lz + FELT_D / 2) / FELT_D * h)

    # The arc the players sit around, and the insurance arc inside it.
    cx, cy = px(0, -1.3)
    for r, width in ((px(0, 0.5)[1] - cy, 3), (px(0, 0.17)[1] - cy, 2)):
        d.arc([cx - r * 1.6, cy - r, cx + r * 1.6, cy + r], 18, 162, fill=gold, width=width)
    for text, z, fnt, color in (("BLACKJACK PAYS 3 TO 2", -0.22, font(22), cream),
                                ("Dealer must draw to 16 and stand on all 17s", -0.09, font(15), cream),
                                ("LUCKY CASINO", -0.7, font(14), gold)):
        w = d.textlength(text, font=fnt)
        x, y = px(0, z)
        d.text((x - w / 2, y - fnt.size / 2), text, font=fnt, fill=color)
    # Betting circles at the three seats (the chip spots).
    for sx in (0.9, 0.0, -0.9):
        x, y = px(sx, 0.62)
        r = 0.13 / FELT_W * FELT_PX
        d.ellipse([x - r, y - r, x + r, y + r], outline=cream, width=3)
    return img, h


def felt_model():
    img, h = felt_texture()
    img.save(os.path.join(TEXTURES, "bj_felt.png"))
    half_w, half_d = FELT_W / 2 * 16, FELT_D / 2 * 16
    up = {"uv": [0, 0, 16, 16 * h / FELT_PX], "texture": "#t"}
    model = {
        "textures": {"t": "luckycasino:item/bj_felt", "particle": "luckycasino:item/bj_felt"},
        "display": DISPLAY,
        "elements": [{"from": [8 - half_w, 0, 8 - half_d], "to": [8 + half_w, 0, 8 + half_d], "faces": {"up": up}}],
    }
    with open(os.path.join(MODELS, "bj_felt.json"), "w") as f:
        json.dump(model, f, separators=(",", ":"))


# --- Dealer ---------------------------------------------------------------------------------------

FACE, HEAD_SIDE, HEAD_BACK, HEAD_TOP = (0, 0, 16, 16), (16, 0, 32, 16), (32, 0, 48, 16), (48, 0, 64, 16)
TORSO_FRONT, TORSO_BACK, TORSO_SIDE = (0, 16, 16, 40), (16, 16, 32, 40), (32, 16, 40, 40)
ARM, LEG, SKIN, SUIT = (40, 16, 48, 40), (48, 16, 56, 40), (56, 16, 64, 24), (56, 24, 64, 32)


def dealer_texture():
    img = Image.new("RGBA", (64, 64))
    d = ImageDraw.Draw(img)
    skin, hair, suit, shirt = (224, 178, 140, 255), (52, 34, 24, 255), (28, 28, 36, 255), (244, 244, 240, 255)
    red, eye = (180, 20, 32, 255), (40, 60, 90, 255)
    d.rectangle([0, 0, 15, 15], fill=skin)
    d.rectangle([0, 0, 15, 3], fill=hair)              # hair line
    d.rectangle([3, 7, 5, 8], fill=(255, 255, 255, 255))
    d.rectangle([10, 7, 12, 8], fill=(255, 255, 255, 255))
    d.rectangle([4, 7, 5, 8], fill=eye)
    d.rectangle([10, 7, 11, 8], fill=eye)
    d.rectangle([6, 11, 9, 11], fill=(150, 90, 80, 255))  # mouth
    d.rectangle([16, 0, 31, 15], fill=skin)
    d.rectangle([16, 0, 31, 5], fill=hair)
    d.rectangle([32, 0, 63, 15], fill=hair)
    # Torso front: vest over a white shirt, bow tie, buttons.
    d.rectangle([0, 16, 15, 39], fill=suit)
    d.polygon([(4, 16), (11, 16), (8, 30)], fill=shirt)
    d.rectangle([6, 17, 9, 19], fill=red)
    d.rectangle([5, 18, 10, 18], fill=red)
    for y in (24, 29, 34):
        d.point((8, y), fill=(200, 170, 90, 255))
    d.rectangle([0, 36, 15, 37], fill=(60, 50, 40, 255))  # belt
    d.rectangle([16, 16, 39, 39], fill=suit)
    d.rectangle([40, 16, 47, 39], fill=shirt)              # white sleeves (vest has none)
    d.rectangle([40, 34, 47, 39], fill=skin)               # hands
    d.rectangle([40, 32, 47, 33], fill=suit)               # cuffs
    d.rectangle([48, 16, 55, 39], fill=(36, 36, 44, 255))  # trousers
    d.rectangle([48, 36, 55, 39], fill=(16, 16, 18, 255))  # shoes
    d.rectangle([56, 16, 63, 23], fill=skin)
    d.rectangle([56, 24, 63, 31], fill=suit)
    return img


def dealer_model():
    def part(frm, to, front, side, back, top, bottom):
        e = box(frm, to, side)
        e["faces"]["south"]["uv"] = [v / 4 for v in front]
        e["faces"]["north"]["uv"] = [v / 4 for v in back]
        e["faces"]["up"]["uv"] = [v / 4 for v in top]
        e["faces"]["down"]["uv"] = [v / 4 for v in bottom]
        return e
    e = [
        part([4, 0, 6], [8, 12, 10], LEG, LEG, LEG, SUIT, SUIT),
        part([8, 0, 6], [12, 12, 10], LEG, LEG, LEG, SUIT, SUIT),
        part([4, 12, 6], [12, 24, 10], TORSO_FRONT, TORSO_SIDE, TORSO_BACK, SUIT, SUIT),
        part([0, 12, 6], [4, 24, 10], ARM, ARM, ARM, (40, 16, 47, 17), SKIN),
        part([12, 12, 6], [16, 24, 10], ARM, ARM, ARM, (40, 16, 47, 17), SKIN),
        part([4, 24, 4], [12, 32, 12], FACE, HEAD_SIDE, HEAD_BACK, HEAD_TOP, SKIN),
    ]
    save_model("dealer", "dealer", e)
    dealer_texture().save(os.path.join(TEXTURES, "dealer.png"))


# --- Roulette bowl ---------------------------------------------------------------------------------

WOOD, WOOD_DARK, FELT, BRASS = (0, 0, 16, 16), (16, 0, 32, 16), (32, 0, 48, 16), (48, 0, 64, 16)


def bowl_texture():
    img = Image.new("RGBA", (64, 64))
    rnd = random.Random(7)
    for r, c, noise in ((WOOD, (120, 70, 36), 10), (WOOD_DARK, (70, 38, 20), 8), (FELT, (24, 110, 56), 6), (BRASS, (214, 172, 70), 14)):
        for y in range(r[1], r[3]):
            for x in range(r[0], r[2]):
                n = rnd.randint(-noise, noise) + (6 if (y - r[1]) % 4 == 0 and r[0] < 32 else 0)  # wood grain
                img.putpixel((x, y), (max(0, min(255, c[0] + n)), max(0, min(255, c[1] + n)), max(0, min(255, c[2] + n)), 255))
    return img


def bowl_model():
    """An eight-sided bowl about a block across, flat enough for the number tiles to lie on its rim."""
    def octagon(size, y0, y1, uv):
        lo, hi = 8 - size / 2, 8 + size / 2
        out = []
        for angle in (0, 45):
            e = box([lo, y0, lo], [hi, y1, hi], uv)
            if angle:
                e["rotation"] = {"angle": 45, "axis": "y", "origin": [8, 0, 8]}
            out.append(e)
        return out
    e = octagon(17, 0, 0.5, WOOD) + octagon(9.6, 0.5, 0.6, FELT)
    # A raised rim of dark wood around the edge: four bars on each of the two squares.
    for angle in (0, 45):
        for frm, to in (([-0.5, 0, -0.5], [16.5, 1.4, 0.4]), ([-0.5, 0, 15.6], [16.5, 1.4, 16.5]),
                        ([-0.5, 0, 0.4], [0.4, 1.4, 15.6]), ([15.6, 0, 0.4], [16.5, 1.4, 15.6])):
            b = box(frm, to, WOOD_DARK)
            if angle:
                b["rotation"] = {"angle": 45, "axis": "y", "origin": [8, 0, 8]}
            e.append(b)
    e.append(box([7, 0.6, 7], [9, 1.6, 9], BRASS))  # the turret in the middle
    save_model("roulette_bowl", "roulette_bowl", e)
    bowl_texture().save(os.path.join(TEXTURES, "roulette_bowl.png"))


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    slot_model()
    felt_model()
    dealer_model()
    bowl_model()
    print("wrote slot_machine, bj_felt, dealer, roulette_bowl")


if __name__ == "__main__":
    main()
