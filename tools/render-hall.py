#!/usr/bin/env python3
"""Draws the casino hall's design (from tools/DumpHall.java) to look at without a server.

    python3 tools/render-hall.py hall.json outdir

Writes outside.png (from the front left, above), inside.png (ceiling and front taken off) and plan.png (from
above, the tables as boxes). Colours are rough averages of the block textures.
"""
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

COLOURS = {
    'air': None, 'keep': None, 'light': None, 'chain': (60, 60, 70), 'end_rod': (240, 235, 220),
    'smooth_quartz': (236, 230, 223), 'quartz_bricks': (232, 226, 218), 'quartz_pillar': (234, 229, 221),
    'chiseled_quartz_block': (226, 220, 210), 'smooth_quartz_slab': (236, 230, 223), 'smooth_quartz_stairs': (236, 230, 223),
    'gold_block': (246, 208, 61), 'ochre_froglight': (250, 240, 170), 'sea_lantern': (200, 230, 225),
    'polished_blackstone_bricks': (48, 43, 52), 'polished_blackstone': (53, 48, 56), 'polished_blackstone_wall': (50, 45, 54),
    'polished_blackstone_brick_slab': (48, 43, 52), 'black_concrete': (8, 10, 15), 'black_stained_glass': (25, 25, 30),
    'orange_stained_glass': (216, 127, 51), 'glass': (200, 225, 235), 'light_blue_stained_glass': (120, 170, 220), 'red_terracotta': (143, 61, 46),
    'dark_oak_planks': (66, 43, 20), 'stripped_dark_oak_wood': (72, 56, 36), 'dark_oak_stairs': (66, 43, 20),
    'dark_oak_slab': (66, 43, 20), 'dark_oak_fence': (66, 43, 20), 'barrel': (110, 80, 45), 'iron_bars': (150, 150, 150),
    'red_wool': (160, 39, 34), 'black_wool': (20, 21, 25), 'yellow_wool': (248, 197, 39), 'orange_wool': (240, 118, 19),
    'red_carpet': (160, 39, 34), 'smooth_stone': (158, 158, 158), 'polished_andesite': (132, 134, 133),
    'water': (60, 90, 200), 'moss_block': (89, 109, 45), 'flowering_azalea': (110, 130, 60), 'azalea_leaves': (90, 115, 45),
    'potted_azalea_bush': (90, 115, 45), 'lantern': (230, 170, 80), 'lightning_rod': (200, 120, 90),
}
TABLES = {  # half width, z from, z to, height, colour (front of the table towards +z)
    'slot': (0.45, -0.35, 0.35, 2.0, (170, 60, 200)), 'blackjack': (1.45, -0.8, 0.3, 1.0, (30, 120, 60)),
    'roulette': (2.0, -0.72, 0.72, 1.0, (30, 120, 60)), 'baccarat': (1.5, -0.7, 0.7, 1.0, (30, 110, 70)),
    'sicbo': (1.2, -0.7, 0.7, 1.0, (40, 90, 140)), 'bigsix': (1.0, -1.2, 0.45, 3.0, (200, 150, 40)),
    'holdem': (1.85, -1.05, 0.75, 1.0, (30, 120, 60)), 'craps': (2.7, -1.2, 0.8, 1.0, (30, 120, 60)),
    'race': (1.8, -1.0, 0.7, 1.0, (60, 140, 60)), 'keno': (1.4, -1.0, 0.3, 4.5, (30, 30, 40)), 'top': (1.0, -0.2, 0.2, 3.0, (90, 90, 120)),
}
DEALT = {'blackjack', 'roulette', 'baccarat', 'sicbo', 'bigsix', 'holdem', 'craps', 'race'}


def colour(name):
    base = name.split('[')[0]
    if base in COLOURS:
        return COLOURS[base]
    return (255, 0, 255)


def load(path):
    d = json.load(open(path))
    (x0, y0, z0), (x1, y1, z1) = d['min'], d['max']
    cells = np.array(d['cells'], dtype=np.int32).reshape(y1 - y0 + 1, z1 - z0 + 1, x1 - x0 + 1)
    return d, (x0, y0, z0), cells


def table_boxes(spots):
    """Boxes (x0, x1, z0, z1, height, colour) in hall coordinates, block centres at +0.5."""
    out = []
    for game, x, z, dx, dz in spots:
        hw, za, zb, h, c = TABLES[game]
        parts = [(-hw, hw, za, zb, h, c)]
        if game in DEALT:
            parts.append((-0.3, 0.3, -1.85, -1.45, 1.8, (240, 240, 240)))
        for (a0, a1, b0, b1, hh, cc) in parts:
            pts = []
            for (lx, lz) in ((a0, b0), (a1, b1)):
                # Table +z points along (dx, dz), table +x along (dz, -dx).
                wx = lx * dz + lz * dx
                wz = -lx * dx + lz * dz
                pts.append((x + 0.5 + wx, z + 0.5 + wz))
            (ax, az), (bx, bz) = pts
            out.append((min(ax, bx), max(ax, bx), min(az, bz), max(az, bz), hh, cc))
    return out


def iso(d, origin, cells, path, cut=None, scale=7):
    x0, y0, z0 = origin
    names = d['palette']
    cols = [colour(n) for n in names]
    ny, nz, nx = cells.shape
    solid = np.array([c is not None for c in cols])[cells]
    if cut is not None:
        ys, zs, xs = np.meshgrid(np.arange(ny) + y0, np.arange(nz) + z0, np.arange(nx) + x0, indexing='ij')
        solid &= ~cut(xs, ys, zs)
    # View from the front left: X = -x, Z = -z, the viewer at +X +Z.
    c, s, v = 0.866 * scale, 0.5 * scale, scale

    def P(X, Y, Z):
        return ((X - Z) * c, (X + Z) * s - Y * v)

    faces = []
    for yi in range(ny):
        for zi in range(nz):
            for xi in range(nx):
                if not solid[yi, zi, xi]:
                    continue
                up = yi + 1 >= ny or not solid[yi + 1, zi, xi]
                left = xi == 0 or not solid[yi, zi, xi - 1]
                front = zi == 0 or not solid[yi, zi - 1, xi]
                if not (up or left or front):
                    continue
                X, Y, Z = -(xi + x0) - 1, yi + y0, -(zi + z0) - 1
                faces.append((X + Y + Z, X, Y, Z, up, left, front, cols[cells[yi, zi, xi]]))
    for (bx0, bx1, bz0, bz1, h, col) in (table_boxes(d['spots']) if cut is not None else []):
        X, Z = -bx1, -bz1
        faces.append((X + Z + 0.5, ('box', X, Z, bx1 - bx0, bz1 - bz0, h), 0, 0, 0, 0, 0, col))
    faces.sort(key=lambda f: f[0])
    pts = [P(f[1], f[2], f[3]) for f in faces if not isinstance(f[1], tuple)]
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    minx, maxx, miny, maxy = min(xs) - 40, max(xs) + 40, min(ys) - 60, max(ys) + 40
    img = Image.new('RGB', (int(maxx - minx), int(maxy - miny)), (135, 170, 220))
    dr = ImageDraw.Draw(img)

    def Q(X, Y, Z):
        a, b = P(X, Y, Z)
        return (a - minx, b - miny)

    def shade(col, k):
        return tuple(int(ch * k) for ch in col)

    for f in faces:
        if isinstance(f[1], tuple):
            _, X, Z, w, dz, h = f[1]
            col = f[7]
            Y = 0
            dr.polygon([Q(X, Y + h, Z), Q(X + w, Y + h, Z), Q(X + w, Y + h, Z + dz), Q(X, Y + h, Z + dz)], fill=col)
            dr.polygon([Q(X + w, Y, Z), Q(X + w, Y + h, Z), Q(X + w, Y + h, Z + dz), Q(X + w, Y, Z + dz)], fill=shade(col, 0.8))
            dr.polygon([Q(X, Y, Z + dz), Q(X + w, Y, Z + dz), Q(X + w, Y + h, Z + dz), Q(X, Y + h, Z + dz)], fill=shade(col, 0.65))
            continue
        _, X, Y, Z, up, left, front, col = f
        if up:
            dr.polygon([Q(X, Y + 1, Z), Q(X + 1, Y + 1, Z), Q(X + 1, Y + 1, Z + 1), Q(X, Y + 1, Z + 1)], fill=col)
        if left:
            dr.polygon([Q(X + 1, Y, Z), Q(X + 1, Y + 1, Z), Q(X + 1, Y + 1, Z + 1), Q(X + 1, Y, Z + 1)], fill=shade(col, 0.8))
        if front:
            dr.polygon([Q(X, Y, Z + 1), Q(X + 1, Y, Z + 1), Q(X + 1, Y + 1, Z + 1), Q(X, Y + 1, Z + 1)], fill=shade(col, 0.65))
    img.save(path)


def plan(d, origin, cells, path, k=7):
    x0, y0, z0 = origin
    names = d['palette']
    cols = [colour(n) for n in names]
    ny, nz, nx = cells.shape
    img = Image.new('RGB', (nx * k, nz * k), (0, 0, 0))
    dr = ImageDraw.Draw(img)
    for zi in range(nz):
        for xi in range(nx):
            col = (0, 0, 0)
            for yi in range(min(ny - 1, 7 - y0), -1, -1):
                cc = cols[cells[yi, zi, xi]]
                if cc is not None:
                    col = cc
                    break
            # x to the right, the entrance (low z) at the bottom.
            px, pz = xi * k, (nz - 1 - zi) * k
            dr.rectangle([px, pz, px + k - 1, pz + k - 1], fill=col)
    for (bx0, bx1, bz0, bz1, h, col) in table_boxes(d['spots']):
        X0, X1 = (bx0 - x0) * k, (bx1 - x0) * k
        Z0, Z1 = (nz - (bz1 - z0)) * k, (nz - (bz0 - z0)) * k
        dr.rectangle([X0, Z0, X1, Z1], fill=col, outline=(255, 255, 255))
    img.save(path)


def main():
    d, origin, cells = load(sys.argv[1])
    out = sys.argv[2]
    os.makedirs(out, exist_ok=True)
    unknown = sorted({n.split('[')[0] for n in d['palette'] if n.split('[')[0] not in COLOURS})
    if unknown:
        print('no colour for', unknown)
    iso(d, origin, cells, os.path.join(out, 'outside.png'))
    iso(d, origin, cells, os.path.join(out, 'inside.png'), cut=lambda x, y, z: (y >= 8) | ((z <= 1) & (y >= 1)) | ((x <= -38) & (y >= 1)))
    plan(d, origin, cells, os.path.join(out, 'plan.png'))


if __name__ == '__main__':
    main()
