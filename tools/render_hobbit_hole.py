"""Isometric preview of the generated hobbit holes (a design aid, not part of the mod).

Run from the project root:  python tools/render_hobbit_hole.py <vanilla assets/minecraft dir>
Writes tools/render_<layout>.png: the outside seen from the front-left, and a cutaway of the rooms with the hill and
ceilings lifted off. Blocks are drawn as cubes in their texture's average colour; furniture is drawn smaller.
"""
import hashlib
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, "tools")
import gen_hobbit_hole as g  # noqa: E402

VAN = os.path.join(sys.argv[1] if len(sys.argv) > 1 else "vanilla", "textures", "block")
MOD = os.path.join("src", "main", "resources", "assets", "hearthhollow", "textures")
FULL = {"dirt", "grass_block", "turf", "fieldstone", "mossy_fieldstone", "wattle_and_daub", "spruce_planks", "stripped_dark_oak_log",
        "stripped_spruce_log", "oak_herringbone_floor", "spruce_herringbone_floor", "oak_log", "oak_leaves", "coarse_dirt", "farmland",
        "water", "garden_path", "round_window", "octagonal_window", "barrel", "wooden_crate", "firewood_stack"} | g.TIMBER
TINT = {"grass_block": (124, 189, 107), "oak_leaves": (95, 160, 60), "grass": (110, 170, 90), "fern": (100, 160, 80), "water": (63, 118, 228)}
_cache = {}


def avg(path):
    im = np.array(Image.open(path).convert("RGBA"), float)[:16, :16]
    m = im[..., 3] > 0
    return tuple(int(c) for c in im[m][:, :3].mean(0)) if m.any() else None


def color(block):
    name = block.split(":")[1]
    if name in _cache:
        return _cache[name]
    c = None
    wood = next((w for w in ("dark_oak", "spruce", "birch", "oak") if name.startswith(w + "_")), None)
    cands = [os.path.join(MOD, "block", name + "_side.png"), os.path.join(MOD, "block", name + ".png"), os.path.join(MOD, "door_leaf", name + ".png"),
             os.path.join(VAN, name + "_top.png"), os.path.join(VAN, name + ".png")]
    if name.endswith("_bed"):
        cands.insert(0, os.path.join(VAN, name.replace("_bed", "_wool") + ".png"))
    if name.endswith("_armchair") or name.endswith("_sofa") or name.endswith("_footstool"):
        cands.insert(0, os.path.join(VAN, name.split("_")[0] + "_wool.png"))
    if name.endswith("_rug") or name == "patchwork_quilt":
        cands.insert(0, os.path.join(MOD, "block", name + ".png"))
    for p in cands:
        if os.path.exists(p):
            c = avg(p)
            if c:
                break
    if (c is None or name.endswith("_cupboard") or name.endswith("_counter")) and wood:
        c = avg(os.path.join(VAN, wood + "_planks.png"))
    if name in TINT:
        c = TINT[name]
    if c is None:
        h = hashlib.md5(name.encode()).digest()
        c = (h[0] // 2 + 90, h[1] // 2 + 90, h[2] // 2 + 90)
    _cache[name] = c
    return c


def render(hole, cut, scale=7):
    a, cdepth, b = scale, scale / 2, scale
    W, H, D = hole.W, hole.H, hole.D
    ox, oy = D * a + 10, H * b + (W + D) * cdepth + 10
    img = Image.new("RGB", (int((W + D) * a + 20), int(H * b + (W + D) * cdepth + 20)), (225, 235, 245))
    dr = ImageDraw.Draw(img)

    def proj(x, y, z):
        return (ox + (x - z) * a, oy - y * b - (x + z) * cdepth)

    # draw back to front: larger x+z is farther from a camera at (-x, +y, -z)... so draw it first
    for (x, y, z), (blk, props) in sorted(hole.blocks.items(), key=lambda kv: (-(kv[0][0] + kv[0][2]), kv[0][1])):
        name = blk.split(":")[1]
        if name == "air" or (cut and y > hole.F + 4):
            continue
        col = np.array(color(blk), float)
        s = 1.0 if name in FULL or "hobbit_door" in name or "octagonal_door" in name or name.startswith("stone_chimney") else 0.6
        if name.endswith("_rug") or name == "patchwork_quilt":
            s = None
        x0, x1 = x + (1 - (s or 1)) / 2, x + 1 - (1 - (s or 1)) / 2
        z0, z1 = z + (1 - (s or 1)) / 2, z + 1 - (1 - (s or 1)) / 2
        y0, y1 = y, y + (s if s else 0.08)
        top = [proj(x0, y1, z0), proj(x1, y1, z0), proj(x1, y1, z1), proj(x0, y1, z1)]
        north = [proj(x0, y0, z0), proj(x1, y0, z0), proj(x1, y1, z0), proj(x0, y1, z0)]
        west = [proj(x0, y0, z0), proj(x0, y0, z1), proj(x0, y1, z1), proj(x0, y1, z0)]
        for poly, shade in ((west, 0.62), (north, 0.8), (top, 1.0)):
            dr.polygon(poly, fill=tuple(int(v) for v in np.clip(col * shade, 0, 255)), outline=tuple(int(v) for v in col * shade * 0.85))
    return img


if __name__ == "__main__":
    holes = g.build_all()
    for lname, layout in g.LAYOUTS.items():
        h = holes[(lname, g.door_tag(layout["doors"][0]))]
        a, b = render(h, False), render(h, True)
        out = Image.new("RGB", (a.width + b.width + 10, max(a.height, b.height)), (255, 255, 255))
        out.paste(a, (0, 0))
        out.paste(b, (a.width + 10, 0))
        out.save(os.path.join("tools", "render_%s.png" % lname))
