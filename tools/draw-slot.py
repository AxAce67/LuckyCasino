"""Builds the slot machine cabinet in the bundled resource pack.

Run from the repository root: python3 tools/draw-slot.py
Needs Pillow (10.1 or newer, for its built-in font).

Units: model pixels, 16 to a block; the model's bottom centre (8, 0, 8) is the machine's origin and players stand
at +z. Must match SlotTable.java: the reels are drums round an axis at z = AXIS_Z, y = REEL_Y, radius REEL_R, the
symbols at REEL_X, and the window is open in front of them.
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

# Blocks, as in SlotTable.java.
REEL_Y, REEL_R, AXIS_Z = 0.96, 0.34, -0.01
WINDOW_LO, WINDOW_HI, WINDOW_X = 0.69, 1.23, 0.325
FRONT = 0.36          # front of the cabinet's frame
BACK = -0.34
HALF_W = 0.45

GOLD = (232, 186, 70)


def font(size):
    return ImageFont.load_default(size=size)


def P(v):  # blocks to model pixels, round to keep the JSON short
    return round(v * 16, 3)


def X(x):
    return P(x) + 8


def Z(z):
    return P(z) + 8


def tex(name, img):
    img.save(os.path.join(TEXTURES, name + ".png"))
    return "luckycasino:item/" + name


def box(x0, y0, z0, x1, y1, z1, t, south=None, up=None, sides=None, faces=None, south_uv=None):
    """A cuboid in blocks; each face gets texture t unless south, up or sides say otherwise."""
    names = faces or ("north", "south", "east", "west", "up", "down")
    out = {}
    for n in names:
        tt = t
        if n == "south" and south:
            tt = south
        elif n == "up" and up:
            tt = up
        elif n in ("east", "west") and sides:
            tt = sides
        out[n] = {"uv": list(south_uv) if (n == "south" and south_uv) else [0, 0, 16, 16], "texture": "#" + tt}
    e = {"from": [X(x0), P(y0), Z(z0)], "to": [X(x1), P(y1), Z(z1)], "faces": out}
    for v in e["from"] + e["to"]:
        assert -16 <= v <= 32, e
    return e


def wide(img):
    """Puts a wide picture at the top of a square texture; returns it and the part of the height it uses."""
    w, h = img.size
    out = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    out.paste(img, (0, 0))
    return out, h / w


# --- Textures ------------------------------------------------------------------------------------------

def gloss(base, size=64, seed=1, vertical=True):
    """Lacquered paint: a soft highlight band and a little noise."""
    img = Image.new("RGBA", (size, size))
    rnd = random.Random(seed)
    for y in range(size):
        for x in range(size):
            t = (x if not vertical else y) / (size - 1)
            k = 0.82 + 0.35 * math.exp(-((t - 0.3) ** 2) / 0.02)
            n = rnd.randint(-4, 4)
            img.putpixel((x, y), tuple(max(0, min(255, int(c * k + n))) for c in base) + (255,))
    return img


def chrome(size=32):
    img = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            t = x / (size - 1)
            v = int(150 + 95 * abs(math.sin(t * math.pi * 1.5)))
            img.putpixel((x, y), (v, v, min(255, v + 8), 255))
    return img


def side_art():
    return gloss((34, 34, 40), 64, 2)


def belly():
    """The glass on the lower cabinet: dark, with the name in gold and a thin line round it."""
    W, H = 512, 296
    img = Image.new("RGBA", (W, H), (22, 20, 26, 255))
    d = ImageDraw.Draw(img)
    for y in range(H):  # soft light from above
        k = 1.25 - 0.5 * y / H
        d.line([(0, y), (W, y)], fill=(int(22 * k), int(20 * k), int(30 * k), 255))
    d.rectangle([18, 18, W - 19, H - 19], outline=(120, 104, 64, 255), width=2)
    f2 = font(30)
    t = "LUCKY CASINO"
    w = d.textlength(t, font=f2)
    d.text(((W - w) / 2, H / 2 - 18), t, font=f2, fill=(170, 150, 100, 255))
    return wide(img)


def deck():
    return gloss((24, 22, 28), 32, 5, vertical=False)


def button(colour, text):
    s = 64
    img = Image.new("RGBA", (s, s), (20, 20, 24, 255))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([3, 3, s - 4, s - 4], radius=12, fill=colour + (255,), outline=(255, 255, 255, 255), width=3)
    d.rounded_rectangle([8, 8, s - 9, 24], radius=6, fill=tuple(min(255, c + 60) for c in colour) + (255,))
    f = font(16 if len(text) > 3 else 20)
    w = d.textlength(text, font=f)
    d.text(((s - w) / 2, s / 2 - 8), text, font=f, fill=(20, 20, 20, 255))
    return img


def led():
    """The display over the reels: red lights on black."""
    W, H = 512, 92
    img = Image.new("RGBA", (W, H), (10, 8, 8, 255))
    d = ImageDraw.Draw(img)
    for y in range(0, H, 6):
        for x in range(0, W, 6):
            d.point((x + 2, y + 2), fill=(45, 12, 12, 255))
    f = font(36)
    t = "GOOD LUCK"
    w = d.textlength(t, font=f)
    d.text(((W - w) / 2, (H - 36) / 2 - 3), t, font=f, fill=(220, 90, 50, 255))
    d.rectangle([2, 2, W - 3, H - 3], outline=(120, 120, 130, 255), width=5)
    return wide(img)


def topper():
    """The sign on top: gold letters on a dark panel."""
    W, H = 512, 145
    img = Image.new("RGBA", (W, H), (18, 16, 22, 255))
    d = ImageDraw.Draw(img)
    for y in range(H):
        k = 0.8 + 0.5 * math.sin(math.pi * y / H)
        d.line([(0, y), (W, y)], fill=(int(18 * k), int(16 * k), int(26 * k), 255))
    d.rectangle([10, 10, W - 11, H - 11], outline=(120, 104, 64, 255), width=2)
    f = font(48)
    t = "SLOTS"
    w = d.textlength(t, font=f)
    d.text(((W - w) / 2, (H - 48) / 2 - 4), t, font=f, fill=(200, 176, 110, 255))
    return wide(img)


def glass_red():
    img = Image.new("RGBA", (16, 16), (230, 40, 40, 210))
    for y in range(16):
        img.putpixel((5, y), (255, 160, 160, 230))
    return img


def black():
    return Image.new("RGBA", (16, 16), (12, 12, 14, 255))


def payline():
    return Image.new("RGBA", (16, 16), (230, 30, 30, 255))


# --- Model ---------------------------------------------------------------------------------------------

def slot_model():
    t = {
        "red": tex("slot_red", gloss((34, 34, 40), 64, 1)),
        "side": tex("slot_side", side_art()),
        "chrome": tex("slot_chrome", chrome()),
        "gold": tex("slot_gold", gloss(GOLD, 32, 3)),
        "belly": tex("slot_belly", belly()[0]),
        "deck": tex("slot_deck", deck()),
        "led": tex("slot_led", led()[0]),
        "topper": tex("slot_topper", topper()[0]),
        "glass": tex("slot_glass", glass_red()),
        "black": tex("slot_black", black()),
        "line": tex("slot_payline", payline()),
    }
    hw = HALF_W
    e = []
    # Plinth and lower cabinet with its glass.
    e.append(box(-hw - 0.02, 0, BACK - 0.02, hw + 0.02, 0.1, FRONT - 0.02, "chrome"))
    e.append(box(-hw, 0.1, BACK, hw, 0.62, FRONT - 0.04, "red", south="belly", sides="side",
                 south_uv=(0, 0, 16, round(16 * belly()[1], 3))))
    # Coin tray.
    e.append(box(-0.24, 0.14, FRONT - 0.04, 0.24, 0.25, FRONT + 0.06, "chrome", up="black"))
    # Button deck sticking out, buttons on top.
    e.append(box(-hw - 0.01, 0.62, BACK, hw + 0.01, 0.68, FRONT + 0.14, "deck", sides="chrome"))
    # The buttons are models of their own (slot_button_*), so they can be pressed.
    # Upper cabinet: a back, pillars either side of the window, a sill and a header, all leaving room for the drums.
    e.append(box(-hw, 0.68, BACK, hw, 1.36, -0.22, "red", sides="side"))
    e.append(box(-WINDOW_X - 0.02, WINDOW_LO, -0.22, WINDOW_X + 0.02, WINDOW_HI, -0.2, "black"))
    for sx in (-1, 1):
        x0, x1 = sorted((sx * WINDOW_X, sx * hw))
        e.append(box(x0, 0.68, -0.22, x1, 1.36, FRONT, "red", sides="side", south="chrome"))
    e.append(box(-WINDOW_X, 0.68, -0.2, WINDOW_X, WINDOW_LO, FRONT, "chrome"))
    e.append(box(-WINDOW_X, WINDOW_HI, -0.2, WINDOW_X, 1.36, FRONT, "chrome", south="gold"))
    # Thin dividers between the drums, and the payline marks either side.
    for dx in (-0.11, 0.11):
        e.append(box(dx - 0.006, WINDOW_LO, -0.2, dx + 0.006, WINDOW_HI, 0.30, "black"))
    for sx in (-1, 1):
        x0, x1 = sorted((sx * (WINDOW_X - 0.03), sx * WINDOW_X))
        e.append(box(x0, REEL_Y - 0.015, 0.30, x1, REEL_Y + 0.015, FRONT + 0.005, "line"))
    # Light panel and the sign.
    e.append(box(-hw, 1.36, BACK, hw, 1.52, FRONT - 0.02, "black", south="led", sides="chrome",
                 south_uv=(0, 0, 16, round(16 * led()[1], 3))))
    e.append(box(-hw - 0.01, 1.52, BACK, hw + 0.01, 1.78, FRONT - 0.03, "red", south="topper", sides="side",
                 south_uv=(0, 0, 16, round(16 * topper()[1], 3))))
    e.append(box(-hw - 0.02, 1.78, BACK - 0.01, hw + 0.02, 1.8, FRONT - 0.02, "chrome"))
    # Chrome strips up the front corners.
    for sx in (-1, 1):
        x0, x1 = sorted((sx * (hw - 0.03), sx * (hw + 0.01)))
        e.append(box(x0, 0.1, FRONT - 0.05, x1, 1.52, FRONT + 0.005, "chrome"))
    model = {"textures": dict(t, particle=t["red"]), "display": DISPLAY, "elements": e}
    with open(os.path.join(MODELS, "slot_machine.json"), "w") as f:
        json.dump(model, f, separators=(",", ":"))
    print("slot_machine: %d elements" % len(e))


def button_models():
    """One button each: a 16 pixel cap, shown at the size SlotTable gives it."""
    for name, colour, text in (("bet", (196, 168, 80), "BET"), ("max", (186, 112, 56), "MAX"), ("spin", (72, 150, 92), "SPIN")):
        t = tex("slot_btn_" + name, button(colour, text))
        faces = {n: {"uv": [0, 0, 16, 16], "texture": "#cap"} for n in ("up",)}
        faces.update({n: {"uv": [0, 0, 16, 3], "texture": "#rim"} for n in ("north", "south", "east", "west")})
        faces["down"] = {"uv": [0, 0, 16, 16], "texture": "#rim"}
        m = {"textures": {"cap": t, "rim": "luckycasino:item/slot_black", "particle": t}, "display": DISPLAY,
             "elements": [{"from": [0, 6.5, 0], "to": [16, 9.5, 16], "faces": faces}]}
        with open(os.path.join(MODELS, "slot_button_%s.json" % name), "w") as f:
            json.dump(m, f, separators=(",", ":"))


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    slot_model()
    button_models()


if __name__ == "__main__":
    main()
    # Faces in the same plane flicker; push them apart.
    import runpy
    runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "separate-faces.py"), run_name="__main__")
