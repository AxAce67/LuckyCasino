"""Draws the playing cards (32x32), the card back and a chip into the bundled resource pack.

Run from the repository root: python3 tools/draw-cards.py
Needs Pillow. Replace the PNGs with your own art at any time; this is only the starting set.
"""
import os
from PIL import Image

OUT = "paper/src/main/resources/pack/assets/luckycasino/textures/item"

WHITE = (250, 250, 246, 255)
EDGE = (150, 150, 160, 255)
RED = (205, 30, 40, 255)
BLACK = (28, 28, 34, 255)
BACK = (170, 28, 38, 255)
BACK_LINE = (230, 190, 120, 255)

FONT = {
    "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "2": [".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"],
    "3": ["####.", "....#", "....#", ".###.", "....#", "....#", "####."],
    "4": ["...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
    "5": ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    "6": [".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."],
    "7": ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
    "8": [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    "9": [".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."],
    "10": [".#..##.", "##.#..#", ".#.#..#", ".#.#..#", ".#.#..#", ".#.#..#", ".#..##."],
    "J": ["..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."],
    "Q": [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
    "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
}

BIG = {
    "h": [".##...##.", "####.####", "#########", "#########", ".#######.", "..#####..", "...###...", "....#....", "........."],
    "s": ["....#....", "...###...", "..#####..", ".#######.", "#########", "#########", ".##.#.##.", "....#....", "...###..."],
    "d": ["....#....", "...###...", "..#####..", ".#######.", "#########", ".#######.", "..#####..", "...###...", "....#...."],
    "c": ["...###...", "..#####..", "...###...", ".##.#.##.", "#########", ".##.#.##.", "....#....", "...###...", "........."],
}

SMALL = {
    "h": [".#.#.", "#####", "#####", ".###.", "..#.."],
    "s": ["..#..", ".###.", "#####", "..#..", ".###."],
    "d": ["..#..", ".###.", "#####", ".###.", "..#.."],
    "c": [".###.", "#####", "#.#.#", "..#..", ".###."],
}

RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"]


def blank_card(fill, edge):
    img = Image.new("RGBA", (32, 32))
    x0, y0, x1, y1 = 5, 1, 26, 30
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            corner = (x in (x0, x1)) and (y in (y0, y1))
            if corner:
                continue
            border = x in (x0, x1) or y in (y0, y1)
            img.putpixel((x, y), edge if border else fill)
    return img


def stamp(img, bitmap, x, y, color, flip=False):
    rows = bitmap[::-1] if flip else bitmap
    for dy, row in enumerate(rows):
        row = row[::-1] if flip else row
        for dx, c in enumerate(row):
            if c == "#":
                img.putpixel((x + dx, y + dy), color)


def face(rank, suit):
    img = blank_card(WHITE, EDGE)
    color = RED if suit in "hd" else BLACK
    glyph = FONT[rank]
    stamp(img, glyph, 7, 3, color)
    stamp(img, SMALL[suit], 7, 11, color)
    stamp(img, BIG[suit], 14, 13, color)
    stamp(img, glyph, 25 - len(glyph[0]), 22, color, flip=True)
    return img


def back():
    img = blank_card(BACK, EDGE)
    for y in range(3, 29):
        for x in range(7, 25):
            if x in (7, 24) or y in (3, 28) or (x + y) % 4 == 0 or (x - y) % 4 == 0:
                img.putpixel((x, y), BACK_LINE)
    return img


def chip():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = (dx * dx + dy * dy) ** 0.5
            if d > 7.6:
                continue
            if d > 6.6:
                img.putpixel((x, y), (120, 16, 24, 255))
            elif d > 4.6:
                stripe = (abs(dx) < 1.2) or (abs(dy) < 1.2)
                img.putpixel((x, y), (245, 245, 245, 255) if stripe else (200, 30, 40, 255))
            elif d > 3.8:
                img.putpixel((x, y), (245, 245, 245, 255))
            else:
                img.putpixel((x, y), (220, 50, 55, 255))
    return img


def card_id(rank, suit):
    return rank.lower() + suit


def main():
    os.makedirs(OUT, exist_ok=True)
    n = 0
    for suit in "shdc":
        for rank in RANKS:
            face(rank, suit).save(os.path.join(OUT, "card_" + card_id(rank, suit) + ".png"))
            n += 1
    back().save(os.path.join(OUT, "card_back.png"))
    chip().save(os.path.join(OUT, "chip.png"))
    print("wrote", n, "cards, the back and the chip")


if __name__ == "__main__":
    main()
