"""Builds the roulette models in the bundled resource pack: the wheel (a bowl that stays put and a head that
turns), the ball, the dolly that marks the winning number, the printed layout and the chips.

Run from the repository root: python3 tools/draw-roulette.py
Needs Pillow (10.1 or newer, for its built-in font).

Geometry here must match RouletteTable.java:
- The wheel model is 16 pixels across; the table shows it 1.25 blocks across.
- Pocket i (counted along Wheel.ORDER) is at angle -i * 360 / 37 degrees. A point at angle a and radius r is at
  x = 8 + r sin a, z = 8 + r cos a in the model, the same as rotationY(a) applied to (0, 0, r) in Java.
- The layout's cells sit where RouletteTable puts its clickable spots (CELL, X0, ROW_Z, DOZEN_Z, EVEN_Z), and the
  table's size matches its plain blocks.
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

ORDER = [0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18,
         29, 7, 28, 12, 35, 3, 26]
RED = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}

C_RED, C_BLACK, C_GREEN = (178, 22, 30), (20, 20, 24), (18, 120, 52)
GOLD, GOLD_DARK, SILVER = (222, 184, 92), (150, 112, 40), (210, 212, 218)
WOOD, WOOD_DARK, WOOD_LIGHT = (112, 58, 28), (64, 32, 16), (150, 88, 44)


def font(size):
    return ImageFont.load_default(size=size)


def colour(n):
    return C_GREEN if n == 0 else C_RED if n in RED else C_BLACK


def pocket_angle(i):
    return -i * 360 / 37


def tex(name, img):
    img.save(os.path.join(TEXTURES, name + ".png"))
    return "luckycasino:item/" + name


def model(name, textures, elements):
    textures = dict(textures)
    textures.setdefault("particle", next(iter(textures.values())))
    with open(os.path.join(MODELS, name + ".json"), "w") as f:
        json.dump({"textures": textures, "display": DISPLAY, "elements": elements}, f, separators=(",", ":"))


def face(t, uv=(0, 0, 16, 16), rotation=0):
    f = {"uv": list(uv), "texture": "#" + t}
    if rotation:
        f["rotation"] = rotation
    return f


def cube(frm, to, t, uv=(0, 0, 16, 16), faces=("north", "south", "east", "west", "up", "down"), angle=0, origin=(8, 0, 8)):
    e = {"from": list(frm), "to": list(to), "faces": {n: face(t, uv) for n in faces}}
    if angle:
        e["rotation"] = {"angle": angle, "axis": "y", "origin": list(origin)}
    return e


def ring_piece(theta, r_in, r_out, y0, y1, t, half):
    """A piece of a 16-sided ring facing theta degrees (a multiple of 22.5, measured from +z towards +x; an
    element turned by a turns +z towards +x by a): from r_in to r_out out of the centre, half wide each side."""
    base = round(theta / 90) * 90 % 360
    turn = ((theta - base + 180) % 360) - 180
    if base == 0:
        frm, to = [8 - half, y0, 8 + r_in], [8 + half, y1, 8 + r_out]
    elif base == 90:
        frm, to = [8 + r_in, y0, 8 - half], [8 + r_out, y1, 8 + half]
    elif base == 180:
        frm, to = [8 - half, y0, 8 - r_out], [8 + half, y1, 8 - r_in]
    else:
        frm, to = [8 - r_out, y0, 8 - half], [8 - r_in, y1, 8 + half]
    e = {"from": frm, "to": to, "faces": {n: face(t) for n in ("north", "south", "east", "west", "up", "down")}}
    if turn:
        e["rotation"] = {"angle": turn, "axis": "y", "origin": [8, 0, 8]}
    return e


def disc(r, y, t, both=False):
    """A flat round plane (the round shape comes from the texture's transparency)."""
    faces = {"up": face(t)}
    if both:
        faces["down"] = face(t)
    return {"from": [8 - r, y, 8 - r], "to": [8 + r, y, 8 + r], "faces": faces}


# --- Drawing helpers ----------------------------------------------------------------------------------

SIZE = 1024  # drawn this big, then halved for smooth edges


def canvas():
    return Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))


def done(img):
    return img.resize((SIZE // 2, SIZE // 2), Image.LANCZOS)


def at(r, a, extent):
    """Texture point for model radius r (pixels) at angle a (degrees), on a disc of radius extent."""
    k = SIZE / 2 / extent
    rad = math.radians(a)
    return SIZE / 2 + r * math.sin(rad) * k, SIZE / 2 + r * math.cos(rad) * k


def ring_mask(img, r_in, r_out, extent):
    """Clears everything outside the ring r_in..r_out."""
    k = SIZE / 2 / extent
    mask = Image.new("L", img.size, 0)
    d = ImageDraw.Draw(mask)
    c = SIZE / 2
    d.ellipse([c - r_out * k, c - r_out * k, c + r_out * k, c + r_out * k], fill=255)
    if r_in > 0:
        d.ellipse([c - r_in * k, c - r_in * k, c + r_in * k, c + r_in * k], fill=0)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def sector(d, r_in, r_out, a0, a1, extent, fill, steps=8):
    pts = [at(r_out, a0 + (a1 - a0) * s / steps, extent) for s in range(steps + 1)]
    pts += [at(r_in, a1 - (a1 - a0) * s / steps, extent) for s in range(steps + 1)]
    d.polygon(pts, fill=fill)


def grain(img, base, noise=10, seed=1, rings=False):
    """Wood: noise plus streaks (or rings round the centre)."""
    rnd = random.Random(seed)
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            if rings:
                rr = math.hypot(x - w / 2, y - h / 2)
                streak = 4 * math.sin(rr / 9 + math.sin(math.atan2(y - h / 2, x - w / 2) * 3))
            else:
                streak = 10 * math.sin(y / 5 + math.sin(x / 40) * 2)
            n = rnd.randint(-noise, noise) + streak
            px[x, y] = tuple(max(0, min(255, int(c + n))) for c in base) + (255,)
    return img


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)


# --- Wheel head (turns) --------------------------------------------------------------------------------

# Radii in model pixels.
R_NUM_OUT, R_NUM_IN = 5.9, 4.95      # number ring
R_POCKET_IN = 3.75                   # pockets from here to R_NUM_IN
HEAD_EXTENT = 6.0                    # textures for the head cover radius 6


def numbers_texture():
    img = canvas()
    d = ImageDraw.Draw(img)
    step = 360 / 37
    f = font(46)
    for i, n in enumerate(ORDER):
        a = pocket_angle(i)
        sector(d, R_NUM_IN, R_NUM_OUT, a - step / 2, a + step / 2, HEAD_EXTENT, colour(n) + (255,))
        # The number, reading from outside: its top points away from the centre.
        label = Image.new("RGBA", (120, 70), (0, 0, 0, 0))
        ld = ImageDraw.Draw(label)
        text = str(n)
        w = ld.textlength(text, font=f)
        ld.text(((120 - w) / 2, 8), text, font=f, fill=(250, 244, 226, 255), stroke_width=1, stroke_fill=(250, 244, 226, 255))
        label = label.rotate(a - 180, resample=Image.BICUBIC, expand=True)
        x, y = at((R_NUM_IN + R_NUM_OUT) / 2, a, HEAD_EXTENT)
        img.alpha_composite(label, (int(x - label.width / 2), int(y - label.height / 2)))
    # Gold lines between the numbers and round both edges.
    for i in range(37):
        a = pocket_angle(i) + step / 2
        d.line([at(R_NUM_IN, a, HEAD_EXTENT), at(R_NUM_OUT, a, HEAD_EXTENT)], fill=GOLD + (255,), width=4)
    k = SIZE / 2 / HEAD_EXTENT
    c = SIZE / 2
    for r in (R_NUM_IN, R_NUM_OUT):
        d.ellipse([c - r * k, c - r * k, c + r * k, c + r * k], outline=GOLD + (255,), width=6)
    return done(ring_mask(img, R_NUM_IN - 0.05, R_NUM_OUT + 0.05, HEAD_EXTENT))


def pockets_texture():
    """Pocket floors: the number's colour, darker towards the middle, like the inside of a cup."""
    img = canvas()
    d = ImageDraw.Draw(img)
    step = 360 / 37
    bands = 6
    for b in range(bands):
        r0 = R_POCKET_IN + (R_NUM_IN - R_POCKET_IN) * b / bands
        r1 = R_POCKET_IN + (R_NUM_IN - R_POCKET_IN) * (b + 1) / bands
        k = 0.55 + 0.45 * math.sin(math.pi * (b + 0.5) / bands)
        for i, n in enumerate(ORDER):
            a = pocket_angle(i)
            sector(d, r0, r1, a - step / 2, a + step / 2, HEAD_EXTENT, shade(colour(n), k) + (255,))
    return done(ring_mask(img, R_POCKET_IN, R_NUM_IN + 0.02, HEAD_EXTENT))


def cone_texture(r):
    """One step of the cone in the middle: polished wood with four gold spokes."""
    img = grain(Image.new("RGBA", (SIZE, SIZE)), WOOD_LIGHT, 8, seed=int(r * 10), rings=True)
    d = ImageDraw.Draw(img)
    for a in (45, 135, 225, 315):
        d.line([at(0.4, a, r), at(r, a, r)], fill=GOLD + (255,), width=14)
    k = SIZE / 2 / r
    c = SIZE / 2
    d.ellipse([c - r * k + 4, c - r * k + 4, c + r * k - 4, c + r * k - 4], outline=GOLD_DARK + (255,), width=8)
    return done(ring_mask(img, 0, r, r))


def metal_texture(base, seed):
    img = Image.new("RGBA", (64, 64))
    rnd = random.Random(seed)
    for y in range(64):
        for x in range(64):
            n = rnd.randint(-8, 8) + (30 if y < 10 else 0) - (25 if y > 52 else 0)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in base) + (255,))
    return img


def head_model():
    t = {
        "num": tex("rl_numbers", numbers_texture()),
        "pocket": tex("rl_pockets", pockets_texture()),
        "gold": tex("rl_gold", metal_texture(GOLD, 3)),
        "silver": tex("rl_silver", metal_texture(SILVER, 4)),
        "wood": "luckycasino:item/rl_wood_dark",
    }
    e = [disc(HEAD_EXTENT, 1.45, "num"), disc(HEAD_EXTENT, 0.9, "pocket")]
    # Real walls round the pockets: a silver rim inside, the number ring's edge outside, and the ring's
    # outer face in dark wood. The walls between pockets are the roulette_fret model, one per gap.
    for k in range(16):
        a = k * 22.5
        e.append(ring_piece(a, R_POCKET_IN - 0.2, R_POCKET_IN, 0.6, 1.32, "silver",
                            R_POCKET_IN * math.tan(math.radians(11.25)) + 0.01))
        e.append(ring_piece(a, R_NUM_IN, R_NUM_OUT - 0.12, 0.6, 1.43, "wood",
                            R_NUM_IN * math.tan(math.radians(11.25)) + 0.01))
    # The cone: steps getting smaller and higher.
    for i, (r, y) in enumerate(((3.8, 1.15), (3.1, 1.5), (2.4, 1.85), (1.7, 2.15), (1.05, 2.4))):
        name = "cone%d" % i
        t[name] = tex("rl_cone%d" % i, cone_texture(r))
        e.append(disc(r, y, name))
    # Turret: a post and a cross with knobs.
    e.append(cube([7.6, 2.4, 7.6], [8.4, 3.6, 8.4], "gold"))
    e.append(cube([5.6, 3.15, 7.8], [10.4, 3.5, 8.2], "gold"))
    e.append(cube([7.8, 3.15, 5.6], [8.2, 3.5, 10.4], "gold"))
    for x, z in ((5.3, 8), (10.7, 8), (8, 5.3), (8, 10.7)):
        e.append(cube([x - 0.35, 3.0, z - 0.35], [x + 0.35, 3.65, z + 0.35], "gold"))
    e.append(cube([7.45, 3.6, 7.45], [8.55, 4.2, 8.55], "gold"))
    model("roulette_head", t, e)
    # One fret: a thin wall from the inner rim to the number ring, along +z (the texture's angle 0).
    model("roulette_fret", {"silver": "luckycasino:item/rl_silver"},
          [cube([7.88, 0.9, 8 + R_POCKET_IN - 0.05], [8.12, 1.38, 8 + R_NUM_IN + 0.02], "silver")])


# --- Bowl (stays put) -----------------------------------------------------------------------------------

R_TRACK_IN, R_TRACK_OUT, R_BOWL = 5.85, 7.45, 8.0
TRACK_Y, RIM_Y = 1.75, 2.5


def track_texture():
    img = grain(Image.new("RGBA", (SIZE, SIZE)), (92, 50, 26), 6, seed=11, rings=True)
    d = ImageDraw.Draw(img)
    k = SIZE / 2 / R_BOWL
    c = SIZE / 2
    # Darker where it slopes down to the wheel, a lighter ball track by the rim.
    for r, col, w in ((R_TRACK_IN + 0.25, (40, 22, 12), 40), (R_TRACK_OUT - 0.35, (150, 96, 54), 30)):
        d.ellipse([c - r * k, c - r * k, c + r * k, c + r * k], outline=col + (255,), width=w)
    return done(ring_mask(img, R_TRACK_IN, R_TRACK_OUT + 0.1, R_BOWL))


def wood_texture(base, seed):
    img = Image.new("RGBA", (64, 64))
    return grain(img, base, 8, seed)


def bowl_model():
    t = {
        "wood": tex("rl_wood", wood_texture(WOOD, 21)),
        "dark": tex("rl_wood_dark", wood_texture(WOOD_DARK, 22)),
        "track": tex("rl_track", track_texture()),
        "gold": "luckycasino:item/rl_gold",
    }
    e = []
    apothem = R_BOWL - 0.15
    half = apothem * math.tan(math.radians(11.25)) + 0.02
    for k in range(16):
        a = k * 22.5
        e.append(ring_piece(a, 0, apothem, 0, 0.8, "dark", half))                       # base
        e.append(ring_piece(a, R_TRACK_OUT - 0.1, apothem, 0.8, RIM_Y, "wood", half))   # rim
    e.append(disc(R_BOWL, TRACK_Y, "track"))
    # Deflectors: eight small gold diamonds on the slope.
    for k in range(8):
        piece = ring_piece(k * 45, 6.35, 6.75, TRACK_Y, TRACK_Y + 0.35, "gold", 0.2)
        e.append(piece)
    model("roulette_bowl", t, e)


# --- Ball and dolly ------------------------------------------------------------------------------------

def ball_model():
    """Rounded out of three boxes, 4 pixels across, centred on (8, 8, 8)."""
    img = Image.new("RGBA", (16, 16), (245, 245, 240, 255))
    for x in range(16):
        img.putpixel((x, 0), (255, 255, 255, 255))
        img.putpixel((x, 15), (200, 200, 196, 255))
    t = {"ball": tex("rl_ball", img)}
    e = [cube([6, 6.6, 6.6], [10, 9.4, 9.4], "ball"), cube([6.6, 6, 6.6], [9.4, 10, 9.4], "ball"),
         cube([6.6, 6.6, 6], [9.4, 9.4, 10], "ball")]
    model("roulette_ball", t, e)


def dolly_model():
    """The marker on the winning number: a clear-looking post with a gold crown, 16 pixels tall."""
    glass = Image.new("RGBA", (16, 16), (220, 236, 255, 150))
    for y in range(16):
        glass.putpixel((0, y), (255, 255, 255, 220))
        glass.putpixel((15, y), (255, 255, 255, 220))
    t = {"glass": tex("rl_dolly", glass), "gold": "luckycasino:item/rl_gold"}
    e = [cube([5, 0, 5], [11, 2, 11], "gold"), cube([6, 2, 6], [10, 12, 10], "glass"), cube([5, 12, 5], [11, 13, 11], "gold"),
         cube([6.5, 13, 6.5], [9.5, 15, 9.5], "gold"), cube([5, 0, 5], [11, 2, 11], "gold", angle=45)]
    model("roulette_dolly", t, e)


# --- Layout --------------------------------------------------------------------------------------------

CELL, X0 = 0.16, -0.28
ROW_Z = [-0.08, -0.24, -0.40]
DOZEN_Z, EVEN_Z = 0.08, 0.24


# The table, in blocks: players at +z. The model is built at half size and shown twice as big.
TABLE_X, TABLE_Z, RAIL = (-2.0, 1.95), 0.72, 0.14
TOP = 0.955
FELT_X = (TABLE_X[0] + RAIL, TABLE_X[1] - RAIL)
FELT_Z = (-TABLE_Z + RAIL, TABLE_Z - RAIL)
FELT_PX = 4096  # drawn, then halved


def felt_texture():
    """The whole table top: green felt with the layout printed on it."""
    k = FELT_PX / (FELT_X[1] - FELT_X[0])
    h = int((FELT_Z[1] - FELT_Z[0]) * k)
    img = Image.new("RGBA", (FELT_PX, FELT_PX), (0, 0, 0, 0))
    rnd = random.Random(31)
    small = Image.new("RGBA", (FELT_PX // 4, h // 4 + 1))
    sp = small.load()
    for y in range(small.height):
        for x in range(small.width):
            n = rnd.randint(-5, 5)
            sp[x, y] = (24 + n, 100 + n, 54 + n, 255)
    img.paste(small.resize((FELT_PX, h), Image.BILINEAR), (0, 0))
    d = ImageDraw.Draw(img)
    line = (236, 226, 196, 255)
    lw = 10

    def p(x, z):
        return ((x - FELT_X[0]) * k, (z - FELT_Z[0]) * k)

    def rect(cx, cz, w, dd):
        x0, y0 = p(cx - w / 2, cz - dd / 2)
        x1, y1 = p(cx + w / 2, cz + dd / 2)
        return [x0, y0, x1, y1]

    def text(cx, cz, s, size, fill=line):
        f = font(size)
        tw = d.textlength(s, font=f)
        x, y = p(cx, cz)
        d.text((x - tw / 2, y - size * 0.62), s, font=f, fill=fill, stroke_width=2, stroke_fill=fill)

    sz = k / 868  # the font sizes below suit 868 texture pixels a block
    for n in range(1, 37):
        cx, cz = X0 + (n - 1) // 3 * CELL, ROW_Z[(n - 1) % 3]
        r = rect(cx, cz, CELL, CELL)
        d.rectangle(r, fill=line)
        inset = 12
        d.rounded_rectangle([r[0] + inset, r[1] + inset, r[2] - inset, r[3] - inset], radius=22, fill=colour(n) + (255,))
        text(cx, cz, str(n), int((92 if n >= 10 else 104) * sz), (250, 246, 236, 255))
    x_r, x_l = X0 - 0.5 * CELL, X0 - 1.5 * CELL
    zt, zb = ROW_Z[2] - CELL / 2, ROW_Z[0] + CELL / 2
    pts = [p(x_r, zt), p(x_r, zb), p(x_l + 0.25 * CELL, zb), p(x_l, (zt + zb) / 2), p(x_l + 0.25 * CELL, zt)]
    d.polygon(pts, fill=C_GREEN + (255,))
    d.line(pts + [pts[0]], fill=line, width=lw)
    text(X0 - CELL, ROW_Z[1], "0", int(150 * sz))
    for col in range(13):
        x = X0 + (col - 0.5) * CELL
        d.line([p(x, zt), p(x, zb)], fill=line, width=lw)
    for z in (zt, ROW_Z[1] - CELL / 2, ROW_Z[0] - CELL / 2, zb):
        d.line([p(X0 - 0.5 * CELL, z), p(X0 + 12.5 * CELL, z)], fill=line, width=lw)
    for z in ROW_Z:
        d.rectangle(rect(X0 + 12 * CELL, z, CELL, CELL), outline=line, width=lw)
        text(X0 + 12 * CELL, z, "2 to 1", int(40 * sz))
    for i, s_ in enumerate(("1st 12", "2nd 12", "3rd 12")):
        d.rectangle(rect(X0 + (1.5 + 4 * i) * CELL, DOZEN_Z, 4 * CELL, CELL), outline=line, width=lw)
        text(X0 + (1.5 + 4 * i) * CELL, DOZEN_Z, s_, int(92 * sz))
    for i, s_ in enumerate(("1-18", "EVEN", "red", "black", "ODD", "19-36")):
        cx = X0 + (0.5 + 2 * i) * CELL
        d.rectangle(rect(cx, EVEN_Z, 2 * CELL, CELL), outline=line, width=lw)
        if s_ in ("red", "black"):
            x, y = p(cx, EVEN_Z)
            hw, hh = 0.55 * CELL * k, 0.3 * CELL * k
            d.polygon([(x - hw, y), (x, y - hh), (x + hw, y), (x, y + hh)], fill=(C_RED if s_ == "red" else C_BLACK) + (255,))
            d.line([(x - hw, y), (x, y - hh), (x + hw, y), (x, y + hh), (x - hw, y)], fill=line, width=6)
        else:
            text(cx, EVEN_Z, s_, int(92 * sz))
    return img.resize((FELT_PX // 2, FELT_PX // 2), Image.LANCZOS), h / FELT_PX


def table_model():
    img, used = felt_texture()
    t = {"felt": tex("rl_felt", img), "rail": "luckycasino:item/bj_rail", "wood": "luckycasino:item/bj_wood",
         "dark": "luckycasino:item/bj_wood_dark"}

    def b(x0, y0, z0, x1, y1, z1, tt, faces=("north", "south", "east", "west", "up", "down")):
        e = {"from": [8 + 8 * x0, 8 * y0, 8 + 8 * z0], "to": [8 + 8 * x1, 8 * y1, 8 + 8 * z1],
             "faces": {n: face(tt) for n in faces}}
        e["from"] = [round(v, 4) for v in e["from"]]
        e["to"] = [round(v, 4) for v in e["to"]]
        for v in e["from"] + e["to"]:
            assert -16 <= v <= 32, e
        return e

    x0, x1, z = TABLE_X[0], TABLE_X[1], TABLE_Z
    e = [b(FELT_X[0], TOP, FELT_Z[0], FELT_X[1], TOP, FELT_Z[1], "felt", ("up",))]
    e[0]["faces"]["up"]["uv"] = [0, 0, 16, round(16 * used, 4)]
    e.append(b(x0, TOP - 0.06, -z, x1, TOP - 0.003, z, "wood"))
    e.append(b(x0, TOP - 0.05, z - RAIL, x1, TOP + 0.06, z, "rail"))
    e.append(b(x0, TOP - 0.05, -z, x1, TOP + 0.06, -z + RAIL, "rail"))
    e.append(b(x0, TOP - 0.05, -z + RAIL, x0 + RAIL, TOP + 0.06, z - RAIL, "rail"))
    e.append(b(x1 - RAIL, TOP - 0.05, -z + RAIL, x1, TOP + 0.06, z - RAIL, "rail"))
    e.append(b(x0 + 0.12, 0.62, -z + 0.12, x1 - 0.12, TOP - 0.06, z - 0.12, "dark"))
    for lx in (x0 + 0.2, x1 - 0.32):
        for lz in (-z + 0.2, z - 0.32):
            e.append(b(lx, 0, lz, lx + 0.12, 0.62, lz + 0.12, "dark"))
    model("roulette_table", t, e)


# --- Chips ---------------------------------------------------------------------------------------------

CHIPS = {"white": ((236, 236, 230), (40, 80, 170)), "red": ((190, 28, 34), (245, 245, 240)),
         "green": ((24, 130, 60), (245, 245, 240)), "black": ((28, 28, 32), (230, 190, 80)),
         "purple": ((110, 40, 150), (245, 220, 120)), "orange": ((226, 110, 24), (250, 240, 220)),
         "yellow": ((232, 190, 40), (40, 40, 44))}


def chip_texture(body, spots):
    s = 256
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse([4, 4, s - 4, s - 4], fill=body + (255,), outline=shade(body, 0.6) + (255,), width=6)
    for i in range(8):  # edge spots
        a = math.radians(i * 45 + 22.5)
        x, y = s / 2 + 104 * math.sin(a), s / 2 + 104 * math.cos(a)
        d.ellipse([x - 16, y - 16, x + 16, y + 16], fill=spots + (255,))
    d.ellipse([60, 60, s - 60, s - 60], outline=spots + (255,), width=6)
    d.ellipse([72, 72, s - 72, s - 72], fill=shade(body, 1.12) + (255,))
    return img.resize((64, 64), Image.LANCZOS)


def chips():
    for name, (body, spots) in CHIPS.items():
        tex("chip_" + name, chip_texture(body, spots))


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    head_model()
    bowl_model()
    ball_model()
    dolly_model()
    table_model()
    chips()
    print("wrote the roulette wheel, ball, dolly, table and chips")


if __name__ == "__main__":
    main()
    # Faces in the same plane flicker; push them apart.
    import runpy
    runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "separate-faces.py"), run_name="__main__")
