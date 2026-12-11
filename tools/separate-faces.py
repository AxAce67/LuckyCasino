"""
Moves apart faces of a model that lie in the same plane, face the same way and overlap. Two such faces fight over
which one is drawn and flicker as the player moves. The later element (usually the detail on top: a rail, a cap)
is pushed out by a hair so it always wins.

Run after the draw-*.py scripts: python3 tools/separate-faces.py
"""
import glob
import json
import os

MODELS = os.path.join(os.path.dirname(__file__), "..", "paper", "src", "main", "resources", "pack", "assets", "luckycasino", "models", "item")
FACES = {"west": (0, 0), "east": (0, 1), "down": (1, 0), "up": (1, 1), "north": (2, 0), "south": (2, 1)}
EPS = 0.03


def flat(e):
    return "rotation" not in e or e["rotation"].get("angle", 0) == 0


def same_frame(a, b):
    """Both unturned, or turned the same way about the same point."""
    return (flat(a) and flat(b)) or a.get("rotation") == b.get("rotation")


def clash(a, b):
    """A face of b that sits on a face of a, facing the same way and overlapping it."""
    for name in b["faces"]:
        if name not in a["faces"]:
            continue
        axis, side = FACES[name]
        ca = (a["to"] if side else a["from"])[axis]
        cb = (b["to"] if side else b["from"])[axis]
        if abs(ca - cb) > 1e-6:
            continue
        if all(min(a["to"][k], b["to"][k]) - max(a["from"][k], b["from"][k]) > 1e-4 for k in range(3) if k != axis):
            return axis, side
    return None


def separate(elements):
    moved = 0
    for _ in range(20):
        changed = False
        for i, a in enumerate(elements):
            for b in elements[i + 1:]:
                if not same_frame(a, b):
                    continue
                c = clash(a, b)
                if c is None:
                    continue
                axis, side = c
                if side:
                    b["to"][axis] = round(b["to"][axis] + EPS, 4)
                else:
                    b["from"][axis] = round(b["from"][axis] - EPS, 4)
                changed = True
                moved += 1
        if not changed:
            break
    return moved


def main():
    for path in sorted(glob.glob(os.path.join(MODELS, "*.json"))):
        with open(path) as f:
            model = json.load(f)
        elements = model.get("elements")
        if not elements:
            continue
        moved = separate(elements)
        if moved:
            with open(path, "w") as f:
                json.dump(model, f, separators=(",", ":"))
            print("%s: moved %d faces" % (os.path.basename(path), moved))


if __name__ == "__main__":
    main()
