"""Builds the baccarat, sic bo, big six and hold'em tables, the big six wheel and the dice in the bundled resource pack.

Run from the repository root: python3 tools/draw-tables.py
Needs Pillow (10.1 or newer, for its built-in font).

Geometry here must match the Java tables (BaccaratTable, SicBoTable, BigSixTable, HoldemTable, CrapsTable, RaceTable): sizes in blocks, x to the
table's right, z towards the players, the table standing on y 0 with its top at TOP. Tables are built at half size
and shown at scale 2, so they may be up to six blocks across.
"""
import json
import math
import os
import random
from PIL import Image, ImageDraw, ImageFont

ROOT = "paper/src/main/resources/pack/assets/luckycasino"
MODELS = ROOT + "/models/item"
TEXTURES = ROOT + "/textures/item"
DISPLAY = {"fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}
TOP, RAIL = 0.955, 0.14
CREAM = (236, 226, 196)
GOLD = (222, 184, 92)
RED, BLACK, BLUE = (178, 22, 30), (20, 20, 24), (36, 92, 190)
FELT_PX = 4096


def font(size):
    return ImageFont.load_default(size=max(8, int(size)))


def tex(name, img):
    img.save(os.path.join(TEXTURES, name + ".png"))
    return "luckycasino:item/" + name


def face(t, uv=(0, 0, 16, 16)):
    return {"uv": list(uv), "texture": "#" + t}


def write(name, textures, elements):
    textures = dict(textures)
    textures.setdefault("particle", next(iter(textures.values())))
    with open(os.path.join(MODELS, name + ".json"), "w") as f:
        json.dump({"textures": textures, "display": DISPLAY, "elements": elements}, f, separators=(",", ":"))
    print("%s: %d elements" % (name, len(elements)))


def half_box(x0, y0, z0, x1, y1, z1, t, faces=("north", "south", "east", "west", "up", "down")):
    """A box in blocks, for a model built at half size (shown at scale 2)."""
    frm = [round(8 + 8 * x0, 4), round(8 * y0, 4), round(8 + 8 * z0, 4)]
    to = [round(8 + 8 * x1, 4), round(8 * y1, 4), round(8 + 8 * z1, 4)]
    for v in frm + to:
        assert -16 <= v <= 32, (frm, to)
    return {"from": frm, "to": to, "faces": {n: face(t) for n in faces}}


def noise(base, size=64, amount=8, seed=1):
    img = Image.new("RGBA", (size, size))
    rnd = random.Random(seed)
    for y in range(size):
        for x in range(size):
            n = rnd.randint(-amount, amount)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in base) + (255,))
    return img


class Felt:
    """A felt top from x0..x1, z0..z1 (blocks) with things printed on it."""

    def __init__(self, x0, x1, z0, z1, colour=(24, 100, 54), seed=31):
        self.x0, self.x1, self.z0, self.z1 = x0, x1, z0, z1
        self.k = FELT_PX / (x1 - x0)
        self.h = int((z1 - z0) * self.k)
        rnd = random.Random(seed)
        small = Image.new("RGBA", (FELT_PX // 4, self.h // 4 + 1))
        sp = small.load()
        for y in range(small.height):
            for x in range(small.width):
                n = rnd.randint(-5, 5)
                sp[x, y] = (colour[0] + n, colour[1] + n, colour[2] + n, 255)
        self.img = Image.new("RGBA", (FELT_PX, FELT_PX), (0, 0, 0, 0))
        self.img.paste(small.resize((FELT_PX, self.h), Image.BILINEAR), (0, 0))
        self.d = ImageDraw.Draw(self.img)

    def p(self, x, z):
        return ((x - self.x0) * self.k, (z - self.z0) * self.k)

    def rect(self, cx, cz, w, dd, outline=CREAM, fill=None, width=10, radius=0):
        x0, y0 = self.p(cx - w / 2, cz - dd / 2)
        x1, y1 = self.p(cx + w / 2, cz + dd / 2)
        if radius:
            self.d.rounded_rectangle([x0, y0, x1, y1], radius=radius, outline=outline + (255,) if outline else None,
                                     fill=fill + (255,) if fill else None, width=width)
        else:
            self.d.rectangle([x0, y0, x1, y1], outline=outline + (255,) if outline else None,
                             fill=fill + (255,) if fill else None, width=width)

    def text(self, cx, cz, s, size, fill=CREAM, max_w=None):
        """size in blocks of letter height."""
        px = size * self.k
        f = font(px)
        tw = self.d.textlength(s, font=f)
        if max_w and tw > max_w * self.k:
            px *= max_w * self.k / tw
            f = font(px)
            tw = self.d.textlength(s, font=f)
        x, y = self.p(cx, cz)
        self.d.text((x - tw / 2, y - px * 0.62), s, font=f, fill=fill + (255,), stroke_width=2, stroke_fill=fill + (255,))

    def done(self):
        return self.img.resize((FELT_PX // 2, FELT_PX // 2), Image.LANCZOS), self.h / FELT_PX


def rect_table(name, x0, x1, z0, z1, felt, extra=()):
    """A rectangular table with a padded rail, a wooden top, an apron and four legs; the felt printed."""
    img, used = felt.done()
    t = {"felt": tex(name + "_felt", img), "rail": "luckycasino:item/bj_rail", "wood": "luckycasino:item/bj_wood",
         "dark": "luckycasino:item/bj_wood_dark", "brass": "luckycasino:item/bj_brass"}
    fx0, fx1, fz0, fz1 = x0 + RAIL, x1 - RAIL, z0 + RAIL, z1 - RAIL
    e = [half_box(fx0, TOP, fz0, fx1, TOP, fz1, "felt", ("up",))]
    e[0]["faces"]["up"]["uv"] = [0, 0, 16, round(16 * used, 4)]
    e.append(half_box(x0, TOP - 0.06, z0, x1, TOP - 0.003, z1, "wood"))
    e.append(half_box(x0, TOP - 0.05, z1 - RAIL, x1, TOP + 0.06, z1, "rail"))
    e.append(half_box(x0, TOP - 0.05, z0, x1, TOP + 0.04, z0 + RAIL, "wood"))
    e.append(half_box(x0, TOP - 0.05, z0 + RAIL, x0 + RAIL, TOP + 0.06, z1 - RAIL, "rail"))
    e.append(half_box(x1 - RAIL, TOP - 0.05, z0 + RAIL, x1, TOP + 0.06, z1 - RAIL, "rail"))
    e.append(half_box(x0 + 0.12, 0.62, z0 + 0.12, x1 - 0.12, TOP - 0.06, z1 - 0.12, "dark"))
    for lx in (x0 + 0.2, x1 - 0.32):
        for lz in (z0 + 0.2, z1 - 0.32):
            e.append(half_box(lx, 0, lz, lx + 0.12, 0.62, lz + 0.12, "dark"))
    e.extend(extra)
    write(name, t, e)


# --- Baccarat (BaccaratTable) ---------------------------------------------------------------------------

BAC_X, BAC_Z0, BAC_Z1 = 1.5, -0.7, 0.7
BAC_CARDS_Z, BAC_PLAYER_X, BAC_BANKER_X = -0.28, -0.45, 0.45
BAC_BET_Z, BAC_BET_W, BAC_BET_D = 0.25, 0.38, 0.36
BAC_BETS = [(-0.84, "P PAIR", "11:1", BLUE), (-0.42, "PLAYER", "1:1", BLUE), (0.0, "TIE", "8:1", (40, 140, 70)),
            (0.42, "BANKER", "0.95:1", RED), (0.84, "B PAIR", "11:1", RED)]
BAC_SHOE = (1.12, -0.35)


def baccarat():
    f = Felt(-BAC_X + RAIL, BAC_X - RAIL, BAC_Z0 + RAIL, BAC_Z1 - RAIL)
    for x, label, colour in ((BAC_PLAYER_X, "PLAYER", BLUE), (BAC_BANKER_X, "BANKER", RED)):
        f.rect(x, BAC_CARDS_Z, 0.7, 0.3, outline=CREAM, width=8, radius=30)
        f.text(x, BAC_CARDS_Z - 0.2, label, 0.07, fill=colour)
    for x, label, pays, colour in BAC_BETS:
        f.rect(x, BAC_BET_Z, BAC_BET_W - 0.02, BAC_BET_D - 0.02, outline=CREAM, width=10, radius=40)
        f.rect(x, BAC_BET_Z, BAC_BET_W - 0.07, BAC_BET_D - 0.07, outline=colour, width=6, radius=30)
        f.text(x, BAC_BET_Z - 0.05, label, 0.06, max_w=BAC_BET_W - 0.1)
        f.text(x, BAC_BET_Z + 0.07, pays, 0.045)
    f.text(0, -0.02, "BACCARAT", 0.09, fill=GOLD)
    f.text(0, 0.06, "Banker wins pay 0.95 to 1   Tie pays 8 to 1", 0.035)
    sx, sz = BAC_SHOE
    shoe = [half_box(sx - 0.11, TOP, sz - 0.2, sx + 0.11, TOP + 0.13, sz + 0.12, "dark"),
            half_box(sx - 0.08, TOP + 0.131, sz - 0.18, sx + 0.08, TOP + 0.132, sz + 0.1, "brass", ("up",))]
    rect_table("bac_table", -BAC_X, BAC_X, BAC_Z0, BAC_Z1, f, shoe)


# --- Sic bo (SicBoTable) --------------------------------------------------------------------------------

SB_X, SB_Z0, SB_Z1 = 1.85, -1.05, 0.75
SB_CW = 0.21
SB_ROWS = (-0.50, -0.29, -0.08, 0.13, 0.36)
SB_SHAKER = (0.0, -0.78)


def sb_x(pos):
    return (pos - 7) * SB_CW


def sicbo_cells():
    """(label, x, z, w, d, fill) for every cell, the same as SicBoTable."""
    out = []
    r1, r2, r3, r4, r5 = SB_ROWS
    out.append(("SMALL\n4-10  1:1", sb_x(1), r1, 3 * SB_CW, SB_CW, (150, 60, 30)))
    out.append(("ANY TRIPLE\n30:1", sb_x(7), r1, 3 * SB_CW, SB_CW, (150, 120, 30)))
    out.append(("BIG\n11-17  1:1", sb_x(13), r1, 3 * SB_CW, SB_CW, (150, 60, 30)))
    for i, pos in enumerate((3, 4, 5, 9, 10, 11)):
        out.append(("D%d" % (i + 1), sb_x(pos), r1, SB_CW, SB_CW, None))
    out.append(("ODD  1:1", sb_x(1), r2, 3 * SB_CW, SB_CW, (120, 100, 30)))
    out.append(("EVEN  1:1", sb_x(13), r2, 3 * SB_CW, SB_CW, (120, 100, 30)))
    for i, pos in enumerate((3, 4, 5, 9, 10, 11)):
        out.append(("T%d" % (i + 1), sb_x(pos), r2, SB_CW, SB_CW, None))
    for k in range(14):
        out.append(("%d" % (k + 4), (k - 6.5) * SB_CW, r3, SB_CW, SB_CW, None))
    k = 0
    for a in range(1, 7):
        for b in range(a + 1, 7):
            out.append(("C%d%d" % (a, b), sb_x(k), r4, SB_CW, SB_CW, None))
            k += 1
    for n in range(1, 7):
        out.append(("S%d" % n, (n - 3.5) * 0.525, r5, 0.525, 0.24, None))
    return out


TOTAL_PAYS = {4: 60, 5: 30, 6: 17, 7: 12, 8: 8, 9: 6, 10: 6, 11: 6, 12: 6, 13: 8, 14: 12, 15: 17, 16: 30, 17: 60}


def pips(f, cx, cz, n, size, colour=(250, 250, 250), pip=(30, 30, 30)):
    """A little die face, n pips, size blocks across."""
    f.rect(cx, cz, size, size, outline=None, fill=colour, radius=int(size * f.k * 0.18))
    spots = {1: [(0, 0)], 2: [(-1, -1), (1, 1)], 3: [(-1, -1), (0, 0), (1, 1)], 4: [(-1, -1), (1, -1), (-1, 1), (1, 1)],
             5: [(-1, -1), (1, -1), (0, 0), (-1, 1), (1, 1)], 6: [(-1, -1), (1, -1), (-1, 0), (1, 0), (-1, 1), (1, 1)]}[n]
    r = size * 0.11 * f.k
    for dx, dz in spots:
        x, y = f.p(cx + dx * size * 0.27, cz + dz * size * 0.27)
        f.d.ellipse([x - r, y - r, x + r, y + r], fill=(RED if n in (1, 4) else pip) + (255,))


def sicbo():
    f = Felt(-SB_X + RAIL, SB_X - RAIL, SB_Z0 + RAIL, SB_Z1 - RAIL, colour=(20, 84, 64))
    for label, x, z, w, d, fill in sicbo_cells():
        f.rect(x, z, w, d, outline=CREAM, fill=fill, width=6)
        if label[0] == "D" and label[1:].isdigit():
            n = int(label[1:])
            pips(f, x - 0.045, z - 0.02, n, 0.07)
            pips(f, x + 0.045, z - 0.02, n, 0.07)
            f.text(x, z + 0.07, "10:1", 0.03)
        elif label[0] == "T" and label[1:].isdigit():
            n = int(label[1:])
            for j, dx in enumerate((-0.06, 0, 0.06)):
                pips(f, x + dx, z - 0.03 + (0.03 if j == 1 else 0), n, 0.055)
            f.text(x, z + 0.075, "180:1", 0.028)
        elif label[0] == "C" and label[1:].isdigit():
            pips(f, x, z - 0.05, int(label[1]), 0.065)
            pips(f, x, z + 0.025, int(label[2]), 0.065)
            f.text(x, z + 0.083, "5:1", 0.025)
        elif label[0] == "S" and label[1:].isdigit():
            pips(f, x - 0.1, z, int(label[1]), 0.12)
            f.text(x + 0.1, z, "1:1 2:1 3:1", 0.035, max_w=0.2)
        elif label.isdigit():
            f.text(x, z - 0.03, label, 0.08)
            f.text(x, z + 0.06, "%d:1" % TOTAL_PAYS[int(label)], 0.03)
        else:
            top, _, bottom = label.partition("\n")
            if bottom:
                f.text(x, z - 0.035, top, 0.06, max_w=w - 0.06)
                f.text(x, z + 0.05, bottom, 0.035)
            else:
                f.text(x, z, top, 0.055, max_w=w - 0.06)
    f.text(0, SB_ROWS[1], "SIC BO", 0.08, fill=GOLD)
    # The shaker's place: a round brass plate.
    x, y = f.p(*SB_SHAKER)
    r = 0.15 * f.k
    f.d.ellipse([x - r, y - r, x + r, y + r], outline=GOLD + (255,), width=10)
    rect_table("sicbo_table", -SB_X, SB_X, SB_Z0, SB_Z1, f)


# --- Big six (BigSixTable) ------------------------------------------------------------------------------

B6_X, B6_Z0, B6_Z1 = 1.0, -0.5, 0.45
B6_BET_Z, B6_BET_W, B6_BET_D = 0.05, 0.22, 0.4
SEGMENTS = [("1", 1, (230, 200, 60)), ("2", 2, (70, 140, 220)), ("5", 5, (190, 70, 170)), ("10", 10, (60, 170, 80)),
            ("20", 20, (230, 130, 40)), ("JOKER", 40, (200, 30, 40)), ("LOGO", 40, (235, 235, 235))]


def b6_x(k):
    return -0.72 + 0.24 * k


def bigsix_table():
    f = Felt(-B6_X + RAIL, B6_X - RAIL, B6_Z0 + RAIL, B6_Z1 - RAIL)
    for k, (label, pays, colour) in enumerate(SEGMENTS):
        x = b6_x(k)
        f.rect(x, B6_BET_Z, B6_BET_W - 0.02, B6_BET_D - 0.02, outline=CREAM, fill=colour, width=8, radius=20)
        f.text(x, B6_BET_Z - 0.07, label, 0.06 if len(label) <= 2 else 0.04, fill=(20, 20, 20) if k == 6 or k == 0 else CREAM,
               max_w=B6_BET_W - 0.06)
        f.text(x, B6_BET_Z + 0.09, "%d:1" % pays, 0.04, fill=(20, 20, 20) if k == 6 or k == 0 else CREAM)
    f.text(0, -0.25, "BIG SIX", 0.07, fill=GOLD)
    rect_table("bigsix_table", -B6_X, B6_X, B6_Z0, B6_Z1, f)


WHEEL_ORDER_FILE = None  # the order comes from the Java side's BigSix.WHEEL; mirrored below


def wheel_order():
    """The same layout as BigSix.java: joker at 0, logo opposite, rarer symbols spread first."""
    n = 54
    out = [None] * n
    out[0] = "JOKER"
    out[n // 2] = "LOGO"
    for name, count in (("20", 2), ("10", 4), ("5", 7), ("2", 15)):
        step = n / count
        for k in range(count):
            want = int(java_round(step / 2 + k * step)) % n
            for dist in range(n):
                done = False
                for sign in (1, -1):
                    i = (want + sign * dist) % n
                    if out[i] is None:
                        out[i] = name
                        done = True
                        break
                if done:
                    break
    return [s or "1" for s in out]


def java_round(x):
    return math.floor(x + 0.5)


def bigsix_wheel():
    """The wheel, built lying flat (the table stands it up): segments on a disc, pegs, a rim and a hub."""
    size = 2048
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size / 2
    order = wheel_order()
    colours = {label: colour for label, _, colour in SEGMENTS}
    r_out, r_in = c * 0.94, c * 0.42
    step = 360 / 54
    for i, label in enumerate(order):
        a0, a1 = i * step - step / 2, i * step + step / 2
        pts = []
        for j in range(9):
            a = math.radians(a0 + (a1 - a0) * j / 8)
            pts.append((c + r_out * math.sin(a), c + r_out * math.cos(a)))
        for j in range(9):
            a = math.radians(a1 - (a1 - a0) * j / 8)
            pts.append((c + r_in * math.sin(a), c + r_in * math.cos(a)))
        d.polygon(pts, fill=colours[label] + (255,), outline=(40, 30, 20, 255))
        # The label, its top pointing out from the middle.
        text = label if len(label) <= 2 else label[0]
        f = font(70 if len(text) == 1 else 58)
        glyph = Image.new("RGBA", (140, 100), (0, 0, 0, 0))
        gd = ImageDraw.Draw(glyph)
        tw = gd.textlength(text, font=f)
        dark = label in ("1", "LOGO")
        if label == "JOKER":
            # A five-pointed star.
            pts = [(70 + (40 if k % 2 == 0 else 17) * math.sin(math.radians(36 * k)), 52 - (40 if k % 2 == 0 else 17) * math.cos(math.radians(36 * k)))
                   for k in range(10)]
            gd.polygon(pts, fill=GOLD + (255,), outline=(60, 20, 10, 255))
        elif label == "LOGO":
            # The casino's mark: a red diamond with a gold edge.
            gd.polygon([(70, 10), (104, 50), (70, 90), (36, 50)], fill=(190, 30, 40, 255), outline=GOLD + (255,), width=5)
        else:
            gd.text(((140 - tw) / 2, 10), text, font=f, fill=((20, 20, 20) if dark else (250, 246, 236)) + (255,))
        glyph = glyph.rotate(i * step - 180, resample=Image.BICUBIC, expand=True)
        rr = (r_out + r_in) / 2 + c * 0.12
        a = math.radians(i * step)
        x, y = c + rr * math.sin(a), c + rr * math.cos(a)
        img.alpha_composite(glyph, (int(x - glyph.width / 2), int(y - glyph.height / 2)))
        # Peg on each line between segments.
        pa = math.radians(a1)
        px, py = c + c * 0.97 * math.sin(pa), c + c * 0.97 * math.cos(pa)
        d.ellipse([px - 12, py - 12, px + 12, py + 12], fill=GOLD + (255,))
    d.ellipse([c - r_out, c - r_out, c + r_out, c + r_out], outline=GOLD + (255,), width=14)
    # Hub: dark wood with a gold star.
    d.ellipse([c - r_in, c - r_in, c + r_in, c + r_in], fill=(70, 36, 18, 255), outline=GOLD + (255,), width=12)
    for k in range(8):
        a = math.radians(k * 45)
        d.line([(c, c), (c + r_in * 0.9 * math.sin(a), c + r_in * 0.9 * math.cos(a))], fill=GOLD + (255,), width=10)
    # "BIG" above the axle cap and "SIX" below it. The texture's bottom is the wheel's top, so the words are
    # drawn upside down here to read upright when the joker is at the top.
    f = font(96)
    for word, dy in (("BIG", 1), ("SIX", -1)):
        tw = d.textlength(word, font=f)
        w, h = int(tw + 50), 130
        plate = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        pd = ImageDraw.Draw(plate)
        pd.rounded_rectangle([0, 0, w - 1, h - 1], radius=24, fill=(30, 20, 14, 255), outline=GOLD + (255,), width=6)
        pd.text(((w - tw) / 2, 8), word, font=f, fill=GOLD + (255,))
        plate = plate.rotate(180)
        cy = c + dy * r_in * 0.56
        img.alpha_composite(plate, (int(c - w / 2), int(cy - h / 2)))
    t = {"face": tex("b6_face", img.resize((1024, 1024), Image.LANCZOS)), "gold": "luckycasino:item/rl_gold",
         "wood": "luckycasino:item/bj_wood_dark"}
    e = [{"from": [0, 8.6, 0], "to": [16, 8.6, 16], "faces": {"up": face("face")}},
         {"from": [0.6, 7.6, 0.6], "to": [15.4, 8.55, 15.4], "faces": {n: face("wood") for n in ("north", "south", "east", "west", "down")}}]
    # Hub cap.
    e.append({"from": [7.2, 8.6, 7.2], "to": [8.8, 9.4, 8.8], "faces": {n: face("gold") for n in ("north", "south", "east", "west", "up")}})
    write("bigsix_wheel", t, e)


def bigsix_stand():
    """The post and frame that hold the wheel, and the leather clapper at the top. Built full size."""
    t = {"wood": "luckycasino:item/bj_wood_dark", "gold": "luckycasino:item/rl_gold", "rail": "luckycasino:item/bj_rail"}

    def b(x0, y0, z0, x1, y1, z1, tt):
        frm = [round(8 + 16 * x0, 3), round(16 * y0, 3), round(8 + 16 * z0, 3)]
        to = [round(8 + 16 * x1, 3), round(16 * y1, 3), round(8 + 16 * z1, 3)]
        for v in frm + to:
            assert -16 <= v <= 32, (frm, to)
        return {"from": frm, "to": to, "faces": {n: face(tt) for n in ("north", "south", "east", "west", "up", "down")}}

    # Half size (shown at scale 2): the foot on y 0, the post behind the wheel up to its axle at 1.95 blocks,
    # the clapper above the wheel's top (1.95 + 0.9), reaching out past the wheel's face (BigSixTable.WHEEL_Z), its
    # leather tongue hanging down to the pegs.
    e = [b(-0.16, 0, -0.14, 0.16, 0.03, 0.06, "wood"), b(-0.03, 0.03, -0.07, 0.03, 0.99, -0.04, "wood"),
         b(-0.02, 0.955, -0.05, 0.02, 0.995, 0.03, "gold"),
         b(-0.015, 1.42, -0.06, 0.015, 1.5, 0.11, "gold"), b(-0.008, 1.385, 0.095, 0.008, 1.44, 0.105, "rail"),
         b(-0.015, 0.995, -0.07, 0.015, 1.5, -0.05, "wood")]
    write("bigsix_stand", t, e)


# --- Casino hold'em (HoldemTable) -----------------------------------------------------------------------

HE_X, HE_Z0, HE_Z1 = 1.2, -0.7, 0.7
HE_DEALER_Z, HE_BOARD_Z, HE_HOLE_Z, HE_BOARD_STEP = -0.38, -0.02, 0.33, 0.23
HE_ANTE, HE_CALL, HE_BOX = (-0.62, 0.33), (0.62, 0.33), 0.34
HE_PAYS = [("Royal flush", "100:1"), ("Straight flush", "20:1"), ("Four of a kind", "10:1"), ("Full house", "3:1"),
           ("Flush", "2:1"), ("Others", "1:1")]


def holdem_table():
    f = Felt(-HE_X + RAIL, HE_X - RAIL, HE_Z0 + RAIL, HE_Z1 - RAIL)
    f.rect(0, HE_DEALER_Z, 0.5, 0.3, outline=CREAM, width=8, radius=30)
    f.rect(0, HE_BOARD_Z, 5 * HE_BOARD_STEP + 0.04, 0.3, outline=GOLD, width=8, radius=30)
    f.rect(0, HE_HOLE_Z, 0.5, 0.3, outline=CREAM, width=8, radius=30)
    for (x, z), label, sub, colour in ((HE_ANTE, "ANTE", "", (150, 120, 30)), (HE_CALL, "CALL", "2 x ANTE", (40, 120, 60))):
        f.rect(x, z, HE_BOX - 0.02, HE_BOX - 0.02, outline=CREAM, width=10, radius=40)
        f.rect(x, z, HE_BOX - 0.07, HE_BOX - 0.07, outline=colour, width=6, radius=30)
        f.text(x, z - (0.03 if sub else 0), label, 0.07)
        if sub:
            f.text(x, z + 0.07, sub, 0.035)
    f.text(-0.7, HE_DEALER_Z - 0.04, "CASINO", 0.07, fill=GOLD)
    f.text(-0.7, HE_DEALER_Z + 0.05, "HOLD'EM", 0.07, fill=GOLD)
    f.text(0.72, -0.5, "ANTE PAYS", 0.035, fill=GOLD)
    for i, (hand, pays) in enumerate(HE_PAYS):
        z = -0.45 + 0.045 * i
        f.text(0.62, z, hand, 0.03)
        f.text(0.92, z, pays, 0.03)
    f.text(-0.7, HE_DEALER_Z + 0.14, "Dealer qualifies with", 0.03)
    f.text(-0.7, HE_DEALER_Z + 0.185, "a pair of 4s or better", 0.03)
    rect_table("holdem_table", -HE_X, HE_X, HE_Z0, HE_Z1, f)


# --- Craps (CrapsTable) ---------------------------------------------------------------------------------

CR_X, CR_Z0, CR_Z1 = 2.7, -1.2, 0.8
CR_PASS_Z, CR_PASS_D, CR_DONT_Z, CR_DONT_D, CR_FIELD_Z, CR_FIELD_D = 0.54, 0.2, 0.36, 0.14, 0.15, 0.26
CR_LINE_X, CR_LINE_W = 1.62, 1.8
CR_COME_X, CR_COME_W, CR_COME_Z, CR_COME_D, CR_DC_Z, CR_DC_D = 1.47, 1.5, -0.15, 0.3, -0.40, 0.18
CR_BIG_X, CR_BIG_W, CR_BIG6_Z, CR_BIG8_Z, CR_BIG_D = 2.38, 0.3, -0.13, -0.39, 0.24
CR_PLACE_X0, CR_PLACE_W, CR_PLACE_Z, CR_PLACE_D = 0.87, 0.3, -0.78, 0.5
CR_PLACE = [(4, "9:5"), (5, "7:5"), (6, "7:6"), (8, "7:6"), (9, "7:5"), (10, "9:5")]
CR_BOWL = (0.0, 0.5)
CR_RED = (170, 35, 35)


def craps_end(f, side):
    """One end of the layout; side 1 for the right end, -1 for its mirror image on the left."""
    def x(v):
        return side * v

    f.rect(x(CR_LINE_X), CR_PASS_Z, CR_LINE_W - 0.02, CR_PASS_D - 0.02, outline=CREAM, width=8, radius=24)
    f.text(x(CR_LINE_X), CR_PASS_Z, "PASS LINE", 0.1)
    f.rect(x(CR_LINE_X), CR_DONT_Z, CR_LINE_W - 0.02, CR_DONT_D - 0.02, outline=CREAM, width=8, radius=18)
    f.text(x(CR_LINE_X - 0.25), CR_DONT_Z, "DON'T PASS BAR", 0.07)
    f.text(x(CR_LINE_X + 0.55), CR_DONT_Z, "12 pushes", 0.045)
    f.rect(x(CR_LINE_X), CR_FIELD_Z, CR_LINE_W - 0.02, CR_FIELD_D - 0.02, outline=CREAM, width=8, radius=18)
    f.text(x(CR_LINE_X - 0.62), CR_FIELD_Z, "FIELD", 0.09, fill=GOLD)
    f.text(x(CR_LINE_X + 0.2), CR_FIELD_Z - 0.04, "2  3  4  9  10  11  12", 0.075)
    f.text(x(CR_LINE_X + 0.2), CR_FIELD_Z + 0.07, "2 pays double   12 pays triple", 0.04)
    f.rect(x(CR_COME_X), CR_COME_Z, CR_COME_W - 0.02, CR_COME_D - 0.02, outline=CREAM, width=8, radius=18)
    f.text(x(CR_COME_X), CR_COME_Z, "COME", 0.16, fill=CR_RED)
    f.rect(x(CR_COME_X), CR_DC_Z, CR_COME_W - 0.02, CR_DC_D - 0.02, outline=CREAM, width=8, radius=14)
    f.text(x(CR_COME_X + 0.15), CR_DC_Z, "DON'T COME BAR", 0.065)
    for z, n in ((CR_BIG6_Z, "6"), (CR_BIG8_Z, "8")):
        f.rect(x(CR_BIG_X), z, CR_BIG_W - 0.02, CR_BIG_D - 0.02, outline=CREAM, fill=CR_RED, width=6, radius=14)
        f.text(x(CR_BIG_X), z - 0.03, n, 0.12)
        f.text(x(CR_BIG_X), z + 0.08, "BIG", 0.035)
    for k, (n, pays) in enumerate(CR_PLACE):
        px = x(CR_PLACE_X0 + CR_PLACE_W * k)
        f.rect(px, CR_PLACE_Z, CR_PLACE_W - 0.02, CR_PLACE_D - 0.02, outline=CREAM, width=8, radius=16)
        # The don't come strip at the top of each box, and the number's name the way casinos spell 6 and 9.
        f.rect(px, CR_PLACE_Z - CR_PLACE_D / 2 + 0.06, CR_PLACE_W - 0.06, 0.08, outline=CREAM, width=4, radius=8)
        f.text(px, CR_PLACE_Z + 0.02, "SIX" if n == 6 else "NINE" if n == 9 else str(n), 0.11 if n not in (6, 9) else 0.075)
        f.text(px, CR_PLACE_Z + 0.17, pays, 0.04)


def craps_table():
    f = Felt(-CR_X + RAIL, CR_X - RAIL, CR_Z0 + RAIL, CR_Z1 - RAIL)
    craps_end(f, 1)
    craps_end(f, -1)
    # The middle: hardways, any seven, the one-roll numbers, any craps.
    mid = [(-0.3, -0.88, "HARD 6", "9:1", (110, 50, 120)), (0.3, -0.88, "HARD 10", "7:1", (110, 50, 120)),
           (-0.3, -0.64, "HARD 8", "9:1", (110, 50, 120)), (0.3, -0.64, "HARD 4", "7:1", (110, 50, 120)),
           (-0.3, -0.18, "ACES 2", "30:1", (150, 90, 30)), (0.3, -0.18, "BOXCARS 12", "30:1", (150, 90, 30)),
           (-0.3, 0.04, "ACE-DEUCE 3", "15:1", (150, 90, 30)), (0.3, 0.04, "YO 11", "15:1", (150, 90, 30))]
    for cx, cz, label, pays, colour in mid:
        f.rect(cx, cz, 0.56, 0.2, outline=CREAM, fill=colour, width=6, radius=14)
        f.text(cx, cz - 0.03, label, 0.055, max_w=0.5)
        f.text(cx, cz + 0.06, pays, 0.04)
    for cz, label, pays in ((-0.40, "SEVEN", "4 to 1"), (0.26, "ANY CRAPS", "7 to 1")):
        f.rect(0, cz, 1.16, 0.18, outline=CREAM, fill=CR_RED, width=6, radius=14)
        f.text(-0.15, cz, label, 0.075)
        f.text(0.4, cz, pays, 0.045)
    x, y = f.p(*CR_BOWL)
    r = 0.15 * f.k
    f.d.ellipse([x - r, y - r, x + r, y + r], outline=GOLD + (255,), width=8)
    rect_table("craps_table", -CR_X, CR_X, CR_Z0, CR_Z1, f)


# --- Horse racing (RaceTable) ---------------------------------------------------------------------------

RC_X, RC_Z0, RC_Z1 = 1.8, -1.0, 0.7
RC_START, RC_FINISH, RC_LANE0, RC_LANE = -1.45, 1.35, -0.75, 0.14
RC_BET_Z, RC_BET_W, RC_BET_D = 0.3, 0.48, 0.4
RC_SILKS = [(200, 40, 40), (60, 150, 220), (230, 200, 50), (60, 170, 80), (170, 70, 190)]
RC_ODDS = [2, 3, 4, 5, 7]
RC_NAMES = ["THUNDER", "COMET", "CLOVER", "BISCUIT", "MIDNIGHT"]


def race_table():
    f = Felt(-RC_X + RAIL, RC_X - RAIL, RC_Z0 + RAIL, RC_Z1 - RAIL)
    # The track: dirt lanes with white rails, the start gate and the chequered finish.
    top, bottom = RC_LANE0 - RC_LANE / 2, RC_LANE0 + RC_LANE * 4.5
    x0, y0 = f.p(RC_START - 0.12, top)
    x1, y1 = f.p(RC_FINISH + 0.12, bottom)
    f.d.rectangle([x0, y0, x1, y1], fill=(150, 108, 66, 255))
    for k in range(6):
        _, y = f.p(0, top + RC_LANE * k)
        f.d.line([(x0, y), (x1, y)], fill=CREAM + (255,), width=6)
    xs, _ = f.p(RC_START, 0)
    f.d.line([(xs, y0), (xs, y1)], fill=CREAM + (255,), width=10)
    xf, _ = f.p(RC_FINISH, 0)
    sq = (y1 - y0) / 12
    for i in range(12):
        for j in range(2):
            c = (20, 20, 20) if (i + j) % 2 else (245, 245, 245)
            f.d.rectangle([xf - sq + j * sq, y0 + i * sq, xf + j * sq, y0 + (i + 1) * sq], fill=c + (255,))
    for k in range(5):
        f.text(RC_START - 0.06, RC_LANE0 + RC_LANE * k, str(k + 1), 0.07, fill=RC_SILKS[k])
    f.text(0, bottom + 0.1, "LUCKY DOWNS", 0.08, fill=GOLD)
    for k in range(5):
        x = -1.0 + 0.5 * k
        f.rect(x, RC_BET_Z, RC_BET_W - 0.02, RC_BET_D - 0.02, outline=CREAM, fill=RC_SILKS[k], width=8, radius=24)
        ink = (30, 24, 10) if k == 2 else CREAM
        f.text(x, RC_BET_Z - 0.09, str(k + 1), 0.09, fill=ink)
        f.text(x, RC_BET_Z + 0.02, RC_NAMES[k], 0.045, fill=ink, max_w=RC_BET_W - 0.08)
        f.text(x, RC_BET_Z + 0.1, "%d:1" % RC_ODDS[k], 0.05, fill=ink)
    x, y = f.p(1.5, RC_BET_Z)
    r = 0.14 * f.k
    f.d.ellipse([x - r, y - r, x + r, y + r], outline=GOLD + (255,), width=10)
    rect_table("race_table", -RC_X, RC_X, RC_Z0, RC_Z1, f)


def horses():
    """Little horses with jockeys, nose towards model -x (the item's display turns it to run along +x)."""
    coat = tex("race_coat", noise((120, 78, 44), 16, 10, 3))
    mane = tex("race_mane", noise((40, 28, 20), 16, 6, 4))
    for k, silk in enumerate(RC_SILKS):
        t = {"coat": coat, "mane": mane, "silk": tex("race_silk_%d" % (k + 1), noise(silk, 16, 12, 10 + k)),
             "skin": "luckycasino:item/race_mane"}

        def b(x0, y0, z0, x1, y1, z1, tt):
            return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {n: face(tt) for n in ("north", "south", "east", "west", "up", "down")}}

        e = [b(4, 5, 6, 12, 9, 10, "coat"),                      # body
             b(4.5, 0, 6.3, 5.8, 5, 7.5, "coat"), b(4.5, 0, 8.5, 5.8, 5, 9.7, "coat"),      # front legs
             b(10.2, 0, 6.3, 11.5, 5, 7.5, "coat"), b(10.2, 0, 8.5, 11.5, 5, 9.7, "coat"),  # back legs
             b(2.5, 8, 6.8, 5, 12, 9.2, "coat"),                  # neck
             b(0.5, 10.5, 6.9, 3.5, 12.8, 9.1, "coat"),           # head
             b(3.5, 9, 7.6, 5.5, 13, 8.4, "mane"),                # mane
             b(12, 6, 7.4, 13.5, 9, 8.6, "mane"),                 # tail
             b(6.5, 9, 6.6, 9.5, 12.5, 9.4, "silk"),              # jockey
             b(6.8, 12.5, 7, 8.8, 14, 9, "silk")]                 # cap
        write("horse_%d" % (k + 1), t, e)


# --- Keno (KenoMachine) ---------------------------------------------------------------------------------

def keno_machine():
    """A video keno cabinet: a pedestal, a console with buttons, the screen (the board is drawn on it in game) and the lit sign on top."""
    t = {"wood": "luckycasino:item/bj_wood_dark", "brass": "luckycasino:item/bj_brass",
         "screen": tex("keno_screen", noise((14, 15, 22), 16, 3, 41)), "red": tex("keno_red", noise((150, 22, 32), 16, 8, 42))}
    e = [half_box(-0.42, 0, -0.34, 0.42, 0.08, 0.34, "wood"),             # foot
         half_box(-0.36, 0.08, -0.3, 0.36, 0.78, 0.3, "wood"),            # pedestal
         half_box(-0.4, 0.78, -0.32, 0.4, 0.86, 0.38, "brass"),           # console
         half_box(-0.38, 0.86, -0.3, 0.38, 1.55, 0.0, "wood"),            # screen housing
         half_box(-0.345, 0.9, 0.0, 0.345, 1.52, 0.008, "screen", ("south",)),
         half_box(-0.38, 1.55, -0.3, 0.38, 1.78, 0.02, "red")]            # sign box
    for k in range(5):                                                   # buttons on the console
        x = -0.28 + 0.14 * k
        e.append(half_box(x - 0.045, 0.86, 0.2, x + 0.045, 0.885, 0.3, "brass"))
    write("keno_machine", t, e)


# --- Dice -----------------------------------------------------------------------------------------------

def die_face(n):
    s = 64
    img = Image.new("RGBA", (s, s), (246, 244, 238, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, s - 1, s - 1], outline=(200, 196, 186, 255), width=2)
    spots = {1: [(0, 0)], 2: [(-1, -1), (1, 1)], 3: [(-1, -1), (0, 0), (1, 1)], 4: [(-1, -1), (1, -1), (-1, 1), (1, 1)],
             5: [(-1, -1), (1, -1), (0, 0), (-1, 1), (1, 1)], 6: [(-1, -1), (1, -1), (-1, 0), (1, 0), (-1, 1), (1, 1)]}[n]
    r = 7 if n != 1 else 10
    for dx, dz in spots:
        x, y = s / 2 + dx * 17, s / 2 + dz * 17
        d.ellipse([x - r, y - r, x + r, y + r], fill=((190, 20, 30) if n in (1, 4) else (24, 24, 28)) + (255,))
    return img


def dice():
    faces = {n: tex("die_face_%d" % n, die_face(n)) for n in range(1, 7)}
    # Faces round each top, opposite sides adding to seven.
    around = {1: (2, 3, 5, 4), 2: (1, 3, 6, 4), 3: (1, 2, 6, 5), 4: (1, 5, 6, 2), 5: (1, 4, 6, 3), 6: (2, 4, 5, 3)}
    for n in range(1, 7):
        north, east, south, west = around[n]
        t = {"f%d" % k: faces[k] for k in range(1, 7)}
        e = [{"from": [4, 4, 4], "to": [12, 12, 12], "faces": {
            "up": face("f%d" % n), "down": face("f%d" % (7 - n)), "north": face("f%d" % north),
            "east": face("f%d" % east), "south": face("f%d" % south), "west": face("f%d" % west)}}]
        write("die_%d" % n, t, e)


def shaker():
    """Sic bo's shaker: a brass base and a clear dome over it."""
    t = {"brass": "luckycasino:item/bj_brass", "glass": "luckycasino:item/bj_acrylic", "wood": "luckycasino:item/bj_wood_dark"}
    e = [{"from": [3, 0, 3], "to": [13, 1.2, 13], "faces": {n: face("wood") for n in ("north", "south", "east", "west", "up", "down")}},
         {"from": [3.5, 1.2, 3.5], "to": [12.5, 1.6, 12.5], "faces": {n: face("brass") for n in ("north", "south", "east", "west", "up")}}]
    for i, (lo, hi, y0, y1) in enumerate(((3.6, 12.4, 1.6, 4.5), (4.4, 11.6, 4.5, 6.2), (5.6, 10.4, 6.2, 7.2))):
        e.append({"from": [lo, y0, lo], "to": [hi, y1, hi], "faces": {n: face("glass") for n in ("north", "south", "east", "west", "up")}})
    e.append({"from": [7.3, 7.2, 7.3], "to": [8.7, 8.2, 8.7], "faces": {n: face("brass") for n in ("north", "south", "east", "west", "up")}})
    write("sicbo_shaker", t, e)


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    baccarat()
    sicbo()
    bigsix_table()
    bigsix_wheel()
    bigsix_stand()
    holdem_table()
    craps_table()
    race_table()
    horses()
    keno_machine()
    dice()
    shaker()


if __name__ == "__main__":
    main()
    # Faces in the same plane flicker; push them apart.
    import runpy
    runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "separate-faces.py"), run_name="__main__")
