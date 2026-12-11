"""Builds the 3D models in the bundled resource pack: the dealer.
The slot machine is in draw-slot.py, the blackjack table in draw-blackjack.py, the roulette models in draw-roulette.py.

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
        part([4, 24, 4], [12, 32, 12], FACE, HEAD_SIDE, HEAD_BACK, HEAD_TOP, SKIN),
    ]
    save_model("dealer", "dealer", e)
    # An arm on its own, so the dealer can reach over the table: the shoulder is at the model's centre (8, 8, 8),
    # which is where an item display turns it about, and the arm hangs down from there.
    save_model("dealer_arm", "dealer", [part([6, -4, 6], [10, 8, 10], ARM, ARM, ARM, (40, 16, 47, 17), SKIN)])
    dealer_texture().save(os.path.join(TEXTURES, "dealer.png"))


def main():
    os.makedirs(MODELS, exist_ok=True)
    os.makedirs(TEXTURES, exist_ok=True)
    dealer_model()
    print("wrote dealer")


if __name__ == "__main__":
    main()
    # Faces in the same plane flicker; push them apart.
    import runpy
    runpy.run_path(os.path.join(os.path.dirname(os.path.abspath(__file__)), "separate-faces.py"), run_name="__main__")
