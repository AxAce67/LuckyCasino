"""Builds the blackjack table model in the bundled resource pack: the table (felt, padded rail, wooden apron,
chip tray, shoe and discard holder) and its printed felt.

Run from the repository root: python3 tools/draw-blackjack.py
Needs Pillow (10.1 or newer, for its built-in font).

The table is round on the players' side and straight on the dealer's. Its outline is a polygon round the point
C = (0, CZ): edges facing every 22.5 degrees from -90 to 90, all APOTHEM from C, and the dealer's edge at
z = -DEPTH. Angles are measured from +z towards +x, as in BlackjackTable.java; an element turned by angle a
about y turns +z towards +x by a.
Units: blocks in the table's frame (players at +z), 16 pixels to a block in the model. The model's bottom centre
is the table's origin, so model point (8 + 16x, 16y, 8 + 16z) is table point (x, y, z).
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

# Must match BlackjackTable.java.
CZ, APOTHEM, DEPTH, TOP = -0.65, 1.45, 0.8, 0.955
SEAT_ANGLES = (45, 0, -45)
SPOT_R = 1.05
SHOE = (1.08, -0.5)
DISCARD = (-1.08, -0.5)

RAIL_W = 0.15
GOLD, CREAM = (226, 190, 92), (236, 228, 200)


def font(size):
    return ImageFont.load_default(size=size)


def px(x, y, z):
    return [8 + 16 * x, 16 * y, 8 + 16 * z]


def tex(name, img):
    img.save(os.path.join(TEXTURES, name + ".png"))
    return "luckycasino:item/" + name


def face(t, uv=(0, 0, 16, 16)):
    return {"uv": [round(v, 4) for v in uv], "texture": "#" + t}


def box(lo, hi, t, angle=0, origin=None, faces=("north", "south", "east", "west", "up", "down"), uv=(0, 0, 16, 16),
        axis="y"):
    """A cuboid between table points lo and hi, optionally turned about y through table point origin."""
    a, b = px(*lo), px(*hi)
    e = {"from": [round(min(a[i], b[i]), 4) for i in range(3)], "to": [round(max(a[i], b[i]), 4) for i in range(3)],
         "faces": {n: face(t, uv) for n in faces}}
    if angle:
        e["rotation"] = {"angle": angle, "axis": axis, "origin": [round(v, 4) for v in px(*origin)]}
    for v in e["from"] + e["to"]:
        assert -16 <= v <= 32, ("outside the model's room", e)
    return e


def edge_box(theta, r_in, r_out, y0, y1, t, half=None):
    """A piece along the edge facing theta (a multiple of 22.5): from r_in to r_out out of C, half wide each side."""
    half = APOTHEM * math.tan(math.radians(11.25)) + 0.004 if half is None else half
    c = (0, 0, CZ)
    if abs(theta) <= 45:      # built facing +z, then turned
        return box((-half, y0, CZ + r_in), (half, y1, CZ + r_out), t, theta, c)
    side = 1 if theta > 0 else -1  # built facing +x or -x, then turned back towards z
    lo, hi = (side * r_in, y0, CZ - half), (side * r_out, y1, CZ + half)
    return box(lo, hi, t, theta - 90 * side, c)


# --- Outline -------------------------------------------------------------------------------------------

def outline(apothem=APOTHEM, steps=40):
    """The table's outline as (x, z) points, going round from the dealer's right corner."""
    k = apothem / math.cos(math.radians(11.25))
    pts = [(-apothem, -DEPTH), (-apothem, CZ + apothem * math.tan(math.radians(11.25)))]
    for i in range(8):
        a = math.radians(-78.75 + 22.5 * i)
        pts.append((k * math.sin(a), CZ + k * math.cos(a)))
    pts += [(apothem, CZ + apothem * math.tan(math.radians(11.25))), (apothem, -DEPTH)]
    return pts


# --- Felt ----------------------------------------------------------------------------------------------

FELT_PX = 2048  # drawn, then halved
X0, X1 = -APOTHEM, APOTHEM
Z0, Z1 = -DEPTH, CZ + APOTHEM


def felt_texture():
    k = FELT_PX / (X1 - X0)
    h = int((Z1 - Z0) * k)

    def p(x, z):
        return ((x - X0) * k, (z - Z0) * k)

    rnd = random.Random(5)
    base = Image.new("RGBA", (FELT_PX, h))
    pix = base.load()
    for y in range(h):
        for x in range(FELT_PX):
            n = rnd.randint(-5, 5)
            pix[x, y] = (24 + n, 98 + n, 56 + n, 255)
    d = ImageDraw.Draw(base)
    cx, cy = p(0, CZ)

    def arc(r, width, colour):
        rr = r * k
        d.arc([cx - rr, cy - rr, cx + rr, cy + rr], 0, 180, fill=colour + (255,), width=width)

    def curved(text, r, size, colour, spacing=1.0):
        """Text along a circle round C, reading left to right for the players, tops towards the dealer."""
        f = font(size)
        widths = [d.textlength(ch, font=f) * spacing for ch in text]
        total = sum(widths) / (r * k)
        a = -total / 2
        for ch, w in zip(text, widths):
            mid = a + w / (r * k) / 2
            glyph = Image.new("RGBA", (int(size * 1.6), int(size * 1.6)), (0, 0, 0, 0))
            gd = ImageDraw.Draw(glyph)
            gw = gd.textlength(ch, font=f)
            gd.text(((glyph.width - gw) / 2, glyph.height / 2 - size * 0.62), ch, font=f, fill=colour + (255,),
                    stroke_width=1, stroke_fill=colour + (255,))
            glyph = glyph.rotate(math.degrees(mid), resample=Image.BICUBIC)
            x, y = cx + r * k * math.sin(mid), cy + r * k * math.cos(mid)
            base.alpha_composite(glyph, (int(x - glyph.width / 2), int(y - glyph.height / 2)))
            a += w / (r * k)

    arc(0.62, 7, GOLD)
    arc(0.30, 5, GOLD)
    curved("BLACKJACK PAYS 3 TO 2", 0.52, 64, CREAM)
    curved("Dealer must draw to 16 and stand on all 17s", 0.39, 40, CREAM)
    # Betting circles: a ring and the seat number.
    for i, a in enumerate(SEAT_ANGLES):
        x, z = SPOT_R * math.sin(math.radians(a)), CZ + SPOT_R * math.cos(math.radians(a))
        sx, sy = p(x, z)
        r = 0.14 * k
        d.ellipse([sx - r, sy - r, sx + r, sy + r], outline=CREAM + (255,), width=8)
        d.ellipse([sx - r + 18, sy - r + 18, sx + r - 18, sy + r - 18], outline=GOLD + (255,), width=3)
    # Cut to the outline (inside the rail).
    mask = Image.new("L", base.size, 0)
    ImageDraw.Draw(mask).polygon([p(x, z) for x, z in outline(APOTHEM - RAIL_W + 0.02)], fill=255)
    felt = Image.new("RGBA", (FELT_PX, FELT_PX), (0, 0, 0, 0))
    felt.paste(base, (0, 0), mask)
    return felt.resize((FELT_PX // 2, FELT_PX // 2), Image.LANCZOS), h / FELT_PX


# --- Materials -----------------------------------------------------------------------------------------

def noise(base, size=64, amount=8, seed=1, streaks=False):
    img = Image.new("RGBA", (size, size))
    rnd = random.Random(seed)
    for y in range(size):
        for x in range(size):
            n = rnd.randint(-amount, amount) + (8 * math.sin(y / 3 + math.sin(x / 9) * 2) if streaks else 0)
            img.putpixel((x, y), tuple(max(0, min(255, int(c + n))) for c in base) + (255,))
    return img


def leather():
    """Padded rail: dark leather with stitching along it."""
    img = noise((44, 26, 20), 64, 5, 7)
    d = ImageDraw.Draw(img)
    for x in range(0, 64, 4):
        d.line([(x, 6), (x + 2, 6)], fill=(120, 90, 60, 255))
        d.line([(x, 57), (x + 2, 57)], fill=(120, 90, 60, 255))
    for y in range(64):  # rounded look: lighter in the middle
        for x in range(64):
            c = img.getpixel((x, y))
            k = 1 + 0.25 * math.sin(math.pi * y / 63)
            img.putpixel((x, y), tuple(min(255, int(v * k)) for v in c[:3]) + (255,))
    return img


def chip_column(body, stripe):
    """A row of chips lying in the tray, seen from above: edge stripes across it."""
    img = Image.new("RGBA", (16, 64), body + (255,))
    d = ImageDraw.Draw(img)
    for y in range(0, 64, 4):
        d.line([(0, y), (15, y)], fill=tuple(int(v * 0.7) for v in body) + (255,))
        d.rectangle([5, y + 1, 10, y + 2], fill=stripe + (255,))
    return img


def shoe_face():
    img = noise((110, 20, 26), 64, 6, 9)
    d = ImageDraw.Draw(img)
    d.rectangle([4, 4, 59, 59], outline=GOLD + (255,), width=2)
    return img


def card_back_top():
    img = Image.new("RGBA", (32, 32), (250, 250, 250, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([3, 3, 28, 28], fill=(150, 20, 30, 255))
    for i in range(3, 29, 4):
        d.line([(i, 3), (3, i)], fill=(190, 60, 70, 255))
    return img


def acrylic():
    img = Image.new("RGBA", (16, 16), (200, 225, 240, 90))
    for i in range(16):
        img.putpixel((i, 0), (255, 255, 255, 200))
        img.putpixel((0, i), (255, 255, 255, 200))
    return img


# --- Model ---------------------------------------------------------------------------------------------

def table_model():
    felt, used = felt_texture()
    t = {
        "felt": tex("bj_felt", felt),
        "rail": tex("bj_rail", leather()),
        "wood": tex("bj_wood", noise((92, 50, 26), 64, 8, 3, True)),
        "dark": tex("bj_wood_dark", noise((50, 28, 16), 64, 6, 4, True)),
        "brass": tex("bj_brass", noise((214, 172, 70), 16, 12, 5)),
        "shoe": tex("bj_shoe", shoe_face()),
        "back": tex("bj_card_top", card_back_top()),
        "acrylic": tex("bj_acrylic", acrylic()),
        "c0": tex("bj_chips_white", chip_column((232, 232, 226), (40, 80, 170))),
        "c1": tex("bj_chips_red", chip_column((186, 26, 32), (245, 245, 240))),
        "c2": tex("bj_chips_green", chip_column((24, 128, 58), (245, 245, 240))),
        "c3": tex("bj_chips_black", chip_column((30, 30, 34), (230, 190, 80))),
        "c4": tex("bj_chips_purple", chip_column((108, 40, 146), (245, 220, 120))),
    }
    e = []
    # Felt, cut to shape by its texture.
    e.append(box((X0, TOP, Z0), (X1, TOP, Z1), "felt", faces=("up",)))
    e[-1]["faces"]["up"]["uv"] = [0, 0, 16, round(16 * used, 4)]
    # The top under the felt, and the apron below it, in the same outline a little smaller.
    angles = [-90 + 22.5 * i for i in range(9)]
    for a in angles:
        if abs(a) == 90:
            side = 1 if a > 0 else -1
            zt = CZ + APOTHEM * math.tan(math.radians(11.25))
            e.append(box((0, TOP - 0.05, -DEPTH), (side * (APOTHEM - 0.03), TOP - 0.002, zt), "wood"))
            e.append(box((side * (APOTHEM - 0.3), 0.6, -DEPTH + 0.05), (side * (APOTHEM - 0.2), TOP - 0.05, zt), "dark"))
            # Rail along the straight sides.
            e.append(box((side * (APOTHEM - RAIL_W), TOP - 0.06, -DEPTH), (side * APOTHEM, TOP + 0.065, zt + 0.004), "rail"))
        else:
            e.append(edge_box(a, 0, APOTHEM - 0.03, TOP - 0.05, TOP - 0.002, "wood"))
            e.append(edge_box(a, APOTHEM - 0.3, APOTHEM - 0.2, 0.6, TOP - 0.05, "dark", half=(APOTHEM - 0.2) * 0.2))
            e.append(edge_box(a, APOTHEM - RAIL_W, APOTHEM, TOP - 0.06, TOP + 0.065, "rail"))
    # Dealer's edge: a wooden lip.
    e.append(box((-APOTHEM, TOP - 0.05, -DEPTH), (APOTHEM, TOP + 0.02, -DEPTH + 0.05), "wood"))
    # Pedestal and foot.
    e.append(box((-0.25, 0, CZ + 0.35), (0.25, 0.6, CZ + 0.75), "dark"))
    e.append(box((-0.55, 0, CZ + 0.2), (0.55, 0.06, CZ + 0.9), "dark"))
    # Chip tray: a brass frame sunk in front of the dealer, with rows of chips.
    tz0, tz1, tx = -DEPTH + 0.05, -DEPTH + 0.24, 0.5
    e.append(box((-tx, TOP - 0.02, tz0), (tx, TOP + 0.012, tz0 + 0.015), "brass"))
    e.append(box((-tx, TOP - 0.02, tz1 - 0.015), (tx, TOP + 0.012, tz1), "brass"))
    e.append(box((-tx, TOP - 0.02, tz0), (-tx + 0.015, TOP + 0.012, tz1), "brass"))
    e.append(box((tx - 0.015, TOP - 0.02, tz0), (tx, TOP + 0.012, tz1), "brass"))
    cols = 10
    w = (2 * tx - 0.03) / cols
    for i in range(cols):
        x = -tx + 0.015 + i * w
        e.append(box((x + 0.006, TOP - 0.01, tz0 + 0.02), (x + w - 0.006, TOP + 0.03, tz1 - 0.02), "c%d" % (i % 5),
                     faces=("up", "north", "south", "east", "west")))
    # Shoe: a box with a sloped front and the next card showing.
    sx, sz = SHOE
    e.append(box((sx - 0.11, TOP, sz - 0.2), (sx + 0.11, TOP + 0.13, sz + 0.12), "shoe"))
    e.append(box((sx - 0.1, TOP + 0.002, sz + 0.12), (sx + 0.1, TOP + 0.07, sz + 0.2), "shoe", angle=-22.5,
                 origin=(sx, TOP, sz + 0.12), axis="x"))
    e.append(box((sx - 0.08, TOP + 0.131, sz - 0.18), (sx + 0.08, TOP + 0.132, sz + 0.1), "back", faces=("up",)))
    # Discard holder: a clear box with used cards in it.
    dx, dz = DISCARD
    e.append(box((dx - 0.085, TOP + 0.002, dz - 0.12), (dx + 0.085, TOP + 0.06, dz + 0.12), "back",
                 faces=("up", "north", "south", "east", "west")))
    e.append(box((dx - 0.1, TOP, dz - 0.14), (dx + 0.1, TOP + 0.16, dz + 0.14), "acrylic"))
    model = {"textures": dict(t, particle=t["wood"]), "display": DISPLAY, "elements": e}
    with open(os.path.join(MODELS, "bj_table.json"), "w") as f:
        json.dump(model, f, separators=(",", ":"))
    print("bj_table: %d elements" % len(e))


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    table_model()


if __name__ == "__main__":
    main()
    # Faces in the same plane flicker; push them apart.
    import runpy
    runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "separate-faces.py"), run_name="__main__")
