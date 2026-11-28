"""Paints every texture the mod uses (procedural, seeded so reruns are identical).

Run from the project root:  python tools/gen_textures.py <vanilla assets/minecraft dir>

The vanilla textures are only read for their palettes (planks, dirt, logs) so the mod's wood and earth sit right next
to vanilla blocks. Writes into src/main/resources/assets/hearthhollow/textures and a contact sheet to tools/preview.png.

  block/*            building blocks, furniture, decorations, cottage doors
  door_leaf/*        64x64 hobbit door leaves: the face in the top-left 48x48, brass swatch at (52,0), edge swatch at (56,0)
  item/*             flat item icons for the hobbit doors and cottage doors
"""
import math
import os
import sys

import numpy as np
from PIL import Image

ROOT = os.path.join("src", "main", "resources", "assets", "hearthhollow", "textures")
VANILLA = os.path.join(sys.argv[1] if len(sys.argv) > 1 else "vanilla", "textures", "block")
rng = np.random.default_rng(4471)
WRITTEN = []


def out(path, img):
    full = os.path.join(ROOT, path + ".png")
    os.makedirs(os.path.dirname(full), exist_ok=True)
    arr = np.clip(img, 0, 255).astype(np.uint8)
    if arr.shape[2] == 3:
        arr = np.concatenate([arr, np.full(arr.shape[:2] + (1,), 255, np.uint8)], -1)
    Image.fromarray(arr, "RGBA").save(full)
    WRITTEN.append((path, arr))


def vanilla(name):
    return np.array(Image.open(os.path.join(VANILLA, name + ".png")).convert("RGBA"), float)


def palette(name):
    """Dark, mid and light colours of a vanilla texture (by luminance quantiles)."""
    img = vanilla(name)
    px = img[img[..., 3] > 0][:, :3]
    lum = px @ [0.3, 0.59, 0.11]
    order = np.argsort(lum)
    q = lambda f: px[order[int(f * (len(order) - 1))]]
    return np.array([px[order[:len(order) // 8]].mean(0), px.mean(0), px[order[-len(order) // 8:]].mean(0)])


def hexc(h):
    return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], float)


def value_noise(w, h, cell, seed, wrap=True):
    r = np.random.default_rng(seed)
    gw, gh = max(1, w // cell), max(1, h // cell)
    grid = r.random((gh + 1, gw + 1))
    if wrap:
        grid[-1, :] = grid[0, :]
        grid[:, -1] = grid[:, 0]
    ys, xs = np.mgrid[0:h, 0:w]
    fx, fy = xs / cell, ys / cell
    x0, y0 = np.floor(fx).astype(int) % gw, np.floor(fy).astype(int) % gh
    tx, ty = fx - np.floor(fx), fy - np.floor(fy)
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a, b = grid[y0, x0], grid[y0, x0 + 1]
    c, d = grid[y0 + 1, x0], grid[y0 + 1, x0 + 1]
    return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty


def ramp(t, cols):
    """Maps t in 0..1 through a list of colours."""
    t = np.clip(t, 0, 1) * (len(cols) - 1)
    i = np.minimum(t.astype(int), len(cols) - 2)
    f = (t - i)[..., None]
    cols = np.array(cols, float)
    return cols[i] * (1 - f) + cols[i + 1] * f


def rgba(rgb, alpha=None):
    a = np.full(rgb.shape[:2] + (1,), 255.0) if alpha is None else np.asarray(alpha, float)[..., None] * np.ones(rgb.shape[:2] + (1,))
    return np.concatenate([rgb, a], -1)


def shade(img, amount):
    return img * amount


# ---------------------------------------------------------------------------------------------------- wood

def boards(w, h, pal, width=4, seed=0, vertical=True, seams=True, knots=True, offset=0):
    """Wood boards with grain running along them."""
    dark, mid, light = pal
    W, H = (w, h) if vertical else (h, w)
    r = np.random.default_rng(seed)
    img = np.zeros((H, W, 3))
    ys, xs = np.mgrid[0:H, 0:W]
    for b0 in range(-offset, W, width):
        x0, x1 = max(0, b0), min(W, b0 + width)
        if x1 <= x0:
            continue
        tone = 0.42 + r.random() * 0.25
        phase = r.random() * 10
        cols = slice(x0, x1)
        gx = xs[:, cols]
        gy = ys[:, cols]
        grain = 0.5 + 0.5 * np.sin(gx * 2.1 + phase + 1.6 * np.sin(gy * 0.35 + phase))
        t = tone + (grain - 0.5) * 0.22 + (r.random((H, x1 - x0)) - 0.5) * 0.08
        img[:, cols] = ramp(t, [dark, mid, light])
        if knots and r.random() < 0.35:
            ky, kx = r.integers(1, H - 1), r.integers(x0, x1)
            d = np.hypot(xs - kx, (ys - ky) * 0.7)
            m = (d < 1.3) & (xs >= x0) & (xs < x1)
            img[m] = dark * 0.85
        if seams:
            img[:, x0] = img[:, x0] * 0.62 + dark * 0.2
        # board ends
        if r.random() < 0.5:
            yb = r.integers(2, H - 2)
            img[yb, x0:x1] = img[yb, x0:x1] * 0.6 + dark * 0.25
    return img if vertical else img.transpose(1, 0, 2)


def painted(base, paint, wear_seed, amount=0.85):
    """Paint over wood, worn through in a few places so the grain shows."""
    h, w = base.shape[:2]
    lum = (base @ [0.3, 0.59, 0.11])[..., None] / 140.0
    col = paint[None, None, :] * (0.78 + 0.32 * lum)
    wear = value_noise(w, h, 4, wear_seed) + rng.random((h, w)) * 0.25
    m = (wear > 0.985)[..., None]
    return np.where(m, base * 0.6 + col * 0.4, col * amount + base * (1 - amount))


# ---------------------------------------------------------------------------------------------------- stone

def voronoi_stones(w, h, n, seed, cols, mortar, jitter=0.25):
    """Irregular rounded stones in mortar, tileable."""
    r = np.random.default_rng(seed)
    pts = r.random((n, 2)) * [w, h]
    tones = r.random(n)
    hue = r.integers(0, len(cols), n)
    ys, xs = np.mgrid[0:h, 0:w] + 0.5
    best = np.full((h, w), 1e9)
    second = np.full((h, w), 1e9)
    idx = np.zeros((h, w), int)
    for i, (px, py) in enumerate(pts):
        dx = np.abs(xs - px)
        dy = np.abs(ys - py)
        dx = np.minimum(dx, w - dx)
        dy = np.minimum(dy, h - dy)
        d = np.sqrt(dx * dx + dy * dy * 1.25)
        closer = d < best
        second = np.where(closer, best, np.minimum(second, d))
        idx = np.where(closer, i, idx)
        best = np.where(closer, d, best)
    edge = second - best
    img = np.zeros((h, w, 3))
    noise = value_noise(w, h, 2, seed + 3)
    for i in range(n):
        m = idx == i
        c = np.array(cols[hue[i]], float) * (0.8 + 0.35 * tones[i])
        img[m] = c
    img *= (0.88 + 0.22 * noise)[..., None]
    # light from the top-left: stones are brighter on the upper side of their cell
    cy = pts[idx][..., 1]
    cx = pts[idx][..., 0]
    up = np.clip((cy - ys) / 4 + (cx - xs) / 8, -1, 1)
    img *= (1 + 0.12 * up)[..., None]
    mort = edge < 1.05
    shadow = (edge >= 1.05) & (edge < 1.9)
    img[shadow] *= 0.82
    img[mort] = mortar * (0.9 + 0.2 * noise[mort][:, None])
    return img


# ---------------------------------------------------------------------------------------------------- textures

def tex_fieldstone():
    cols = [hexc("#8d8a83"), hexc("#7c7468"), hexc("#958b7a"), hexc("#6f6d6a")]
    img = voronoi_stones(16, 16, 7, 11, cols, hexc("#5a554c"))
    out("block/fieldstone", img)
    moss = value_noise(16, 16, 4, 77) + rng.random((16, 16)) * 0.25
    ys = np.mgrid[0:16, 0:16][0]
    m = moss > 0.78
    green = ramp(rng.random((16, 16)), [hexc("#3f5a24"), hexc("#5a7a30"), hexc("#6f8f3a")])
    mossy = np.where(m[..., None], green, img)
    out("block/mossy_fieldstone", mossy)
    return img


def tex_thatch():
    h, w = 16, 16
    cols = [hexc("#7a5d2a"), hexc("#a8853d"), hexc("#c9a552"), hexc("#e0c272")]
    img = np.zeros((h, w, 3))
    r = np.random.default_rng(5)
    for row in range(0, h, 4):
        # each course is a bundle of straws angled slightly, darker underneath the course above
        for x in range(w):
            for y in range(row, row + 4):
                t = 0.55 + 0.35 * math.sin(x * 2.7 + row) * 0.5 + r.random() * 0.35 - (y - row) * 0.08
                img[y, x] = ramp(np.array(t), cols)
        img[row] *= 0.62
        img[(row + 1) % h] *= 0.85
        for _ in range(5):
            x = r.integers(0, w)
            img[row + 1:row + 4, x] = img[row + 1:row + 4, x] * 0.8
            img[row + 2, (x + 1) % w] = cols[3]
    out("block/thatch", img)


def tex_plaster(seed=21):
    """Lime daub: warm cream, soft trowel sweeps, a little straw and grit."""
    h = w = 16
    ys, xs = np.mgrid[0:h, 0:w]
    n = value_noise(w, h, 8, seed) * 0.45 + value_noise(w, h, 4, seed + 1) * 0.35 + value_noise(w, h, 2, seed + 2) * 0.2
    sweep = 0.5 + 0.5 * np.sin((xs * 0.9 + ys * 0.35) + 3 * value_noise(w, h, 8, seed + 5))
    img = ramp(n * 0.75 + sweep * 0.15 + rng.random((h, w)) * 0.06,
               [hexc("#c9b48e"), hexc("#d9c8a4"), hexc("#e7dabb"), hexc("#f0e6cc")])
    r = np.random.default_rng(seed)
    for _ in range(5):
        x, y = r.integers(0, 16, 2)
        img[y, x] = img[y, x] * 0.55 + hexc("#a88a4a") * 0.45
        img[y, (x + 1) % 16] = img[y, (x + 1) % 16] * 0.75 + hexc("#a88a4a") * 0.25
    grit = r.random((h, w)) > 0.96
    img[grit] *= 0.86
    return img


BEAM_PAL = [hexc("#2a1c12"), hexc("#3e2a1b"), hexc("#55392a"), hexc("#6a4a34")]


def beam_wood(w, h, along_x, seed):
    """Dark oak timber with grain running along the beam."""
    ys, xs = np.mgrid[0:h, 0:w]
    a, b = (xs, ys) if along_x else (ys, xs)
    r = np.random.default_rng(seed)
    grain = 0.5 + 0.5 * np.sin(b * 2.3 + 1.4 * np.sin(a * 0.45 + r.random() * 6) + r.random() * 6)
    t = 0.45 + (grain - 0.5) * 0.35 + (r.random((h, w)) - 0.5) * 0.12 + value_noise(w, h, 4, seed) * 0.2 - 0.1
    return ramp(t, BEAM_PAL)


def timber(plaster, masks):
    """Plaster with timbers: masks is a list of (bool mask, grain along x?)."""
    img = plaster.copy()
    solid = np.zeros((16, 16), bool)
    for i, (m, along_x) in enumerate(masks):
        img[m] = beam_wood(16, 16, along_x, 50 + i)[m]
        solid |= m
    # plaster sits a little back from the timbers: shade the plaster just below / right of a beam
    sh = np.zeros_like(solid)
    sh[1:, :] |= solid[:-1, :] & ~solid[1:, :]
    sh[:, 1:] |= solid[:, :-1] & ~solid[:, 1:]
    img[sh] *= 0.84
    hi = np.zeros_like(solid)
    hi[:-1, :] |= solid[1:, :] & ~solid[:-1, :]
    img[hi & ~solid] *= 0.93
    return img


def tex_timber():
    plaster = tex_plaster()
    out("block/wattle_and_daub", plaster)
    ys, xs = np.mgrid[0:16, 0:16]
    xc, yc = xs + 0.5, ys + 0.5
    d1 = np.abs(xc - yc) < 1.5          # top-left to bottom-right
    d2 = np.abs(xc - (16 - yc)) < 1.5   # bottom-left to top-right
    up = (xs >= 6) & (xs < 10)
    mid = (ys >= 6) & (ys < 10)
    out("block/timber_frame", plaster)
    out("block/timber_frame_cross", timber(plaster, [(d1, False), (d2 & ~d1, False)]))
    out("block/timber_frame_upright", timber(plaster, [(up, False)]))
    out("block/timber_frame_beam", timber(plaster, [(mid, True)]))
    out("block/timber_frame_brace_left", timber(plaster, [(d2, False)]))
    out("block/timber_frame_brace_right", timber(plaster, [(d1, False)]))
    # border timbers, drawn by the blockstate only along edges with no frame block beyond them
    for edge in ("top", "bottom", "left", "right"):
        m = {"top": ys < 3, "bottom": ys >= 13, "left": xs < 3, "right": xs >= 13}[edge]
        along_x = edge in ("top", "bottom")
        img = np.zeros((16, 16, 4))
        wood = beam_wood(16, 16, along_x, {"top": 61, "bottom": 62, "left": 63, "right": 64}[edge])
        # a lighter arris on the beam's inner edge and two oak pegs
        inner = {"top": ys == 2, "bottom": ys == 13, "left": xs == 2, "right": xs == 13}[edge]
        wood[inner] = wood[inner] * 0.75
        outer = {"top": ys == 0, "bottom": ys == 15, "left": xs == 0, "right": xs == 15}[edge]
        wood[outer] = wood[outer] * 1.18
        img[m] = rgba(wood)[m]
        for t in (3, 12):
            py, px = {"top": (1, t), "bottom": (14, t), "left": (t, 1), "right": (t, 14)}[edge]
            img[py, px] = [118, 86, 56, 255]
        out("block/timber_edge_" + edge, img)


def tex_shingles(name, cols, seed):
    h = w = 16
    img = np.zeros((h, w, 3))
    r = np.random.default_rng(seed)
    ys, xs = np.mgrid[0:h, 0:w]
    for row in range(4):
        y0 = row * 4
        off = 0 if row % 2 == 0 else 2
        for t in range(-1, 5):
            x0 = t * 4 + off
            tone = r.random()
            c = ramp(np.array(0.3 + tone * 0.6), cols)
            for y in range(y0, y0 + 4):
                for x in range(x0, x0 + 4):
                    if 0 <= x < w:
                        # rounded tile bottoms
                        ly, lx = y - y0, x - x0
                        if ly == 3 and lx in (0, 3):
                            continue
                        img[y, x] = c * (1.08 - ly * 0.07)
            for y in range(y0, y0 + 4):
                if 0 <= x0 < w:
                    img[y, x0] *= 0.72
        img[y0] *= 0.6
    gaps = img.sum(-1) == 0
    img[gaps] = cols[0] * 0.55
    img *= (0.94 + 0.12 * value_noise(w, h, 2, seed + 1))[..., None]
    out("block/" + name, img)


def tex_turf():
    dirt = vanilla("dirt")[..., :3]
    side = dirt.copy()
    r = np.random.default_rng(31)
    # pale roots dangling through the soil
    for x0 in (2, 6, 9, 13):
        x = x0
        for y in range(3, 3 + r.integers(6, 12)):
            if y < 16:
                side[y, x % 16] = side[y, x % 16] * 0.4 + hexc("#b49a6a") * 0.6
            if r.random() < 0.35:
                x += r.choice([-1, 1])
    out("block/turf_side", side)
    # a grey grass fringe, tinted by the biome: longer and shaggier than a grass block's
    ov = np.zeros((16, 16, 4))
    for x in range(16):
        length = 3 + int(r.integers(0, 4)) + (2 if r.random() < 0.25 else 0)
        for y in range(length):
            g = 150 + r.random() * 60 - y * 8
            ov[y, x] = [g, g, g, 255]
    out("block/turf_side_overlay", ov)


def tex_path():
    top = vanilla("dirt_path_top")[..., :3]
    stones = voronoi_stones(16, 16, 5, 61, [hexc("#9a958b"), hexc("#8a8579"), hexc("#a39d90")], hexc("#77715f"))
    ys, xs = np.mgrid[0:16, 0:16]
    m = np.zeros((16, 16), bool)
    for (cx, cy, rx, ry) in [(4, 4, 3.2, 2.6), (11.5, 7.5, 3.0, 2.8), (5, 12, 3.3, 2.5)]:
        m |= ((xs + 0.5 - cx) / rx) ** 2 + ((ys + 0.5 - cy) / ry) ** 2 < 1
    img = np.where(m[..., None], stones, top)
    rim = np.zeros_like(m)
    rim[1:, :] |= m[:-1, :] & ~m[1:, :]
    img[rim] *= 0.75
    out("block/garden_path_top", img)


def tex_herringbone(name, plank):
    pal = palette(plank)
    h = w = 16
    img = np.zeros((h, w, 3))
    r = np.random.default_rng(len(name))
    ys, xs = np.mgrid[0:h, 0:w]
    # blocks 2 wide, 4 long, in zig-zag columns
    for y in range(h):
        for x in range(w):
            col = x // 4
            k = (y + (x % 4 if col % 2 == 0 else 3 - x % 4))
            plank_id = (k // 4) * 7 + col * 3
            tone = ((plank_id * 37) % 11) / 11
            along = (k % 4) / 4
            t = 0.35 + tone * 0.4 + 0.08 * math.sin((x + y) * 1.7)
            img[y, x] = ramp(np.array(t), list(pal))
            if k % 4 == 0:
                img[y, x] *= 0.68
        img[y, 0::4] *= 0.9
    for x in (4, 8, 12):
        img[:, x] *= 0.8
    out("block/" + name, img)


def tex_leaded_glass():
    h = w = 16
    ys, xs = np.mgrid[0:h, 0:w]
    glass = ramp(value_noise(w, h, 4, 3) * 0.6 + 0.2, [hexc("#9fb8a0"), hexc("#c9d8c0"), hexc("#e8efd8")])
    alpha = np.full((h, w), 95.0)
    streak = (np.abs((xs - ys) % 8 - 4) < 0.6)
    alpha[streak] = 140
    lead = ((xs + ys) % 8 == 0) | ((xs - ys) % 8 == 0)
    img = rgba(glass, alpha)
    img[lead] = [62, 62, 66, 255]
    out("block/leaded_glass", img)
    edge = np.zeros((h, w, 4))
    edge[:, 7:9] = [62, 62, 66, 255]
    out("block/leaded_glass_pane_top", edge)
    win = ramp(value_noise(w, h, 4, 9) * 0.5 + 0.3, [hexc("#a9c3c8"), hexc("#d6e4e4"), hexc("#f2f6f0")])
    a = np.full((h, w), 70.0)
    a[(np.abs((xs - ys) - 3) < 1)] = 150
    a[(np.abs((xs - ys) + 6) < 0.6)] = 120
    out("block/window_glass", rgba(win, a))


def tex_cupboard(name, plank):
    pal = palette(plank)
    base = boards(16, 16, pal, width=16, seed=2, seams=False)
    img = base * 0.9
    # frame, two doors with raised panels, little brass knobs
    img[0, :] = img[15, :] = pal[0]
    img[:, 0] = img[:, 15] = pal[0]
    for x0 in (1, 8):
        door = boards(7, 14, pal, width=7, seed=x0, seams=False)
        img[1:15, x0:x0 + 7] = door
        img[1:15, x0] *= 0.7
        img[14, x0:x0 + 7] *= 0.7
        img[3:12, x0 + 2:x0 + 5] = img[3:12, x0 + 2:x0 + 5] * 1.12
        img[3, x0 + 2:x0 + 5] *= 1.15
        img[11, x0 + 2:x0 + 5] *= 0.7
        img[3:12, x0 + 4] *= 0.8
    img[:, 7:9] = pal[0] * 0.95
    img[7:9, 6] = hexc("#d8b04a")
    img[7:9, 9] = hexc("#d8b04a")
    img[8, 6] = img[8, 9] = hexc("#8a6a22")
    out("block/" + name, img)


def wood_front(name, plank, kind):
    """Fronts for wooden storage: 'dresser' (three drawers), 'counter' (drawer over doors), 'nightstand', 'desk'."""
    pal = palette(plank)
    img = boards(16, 16, pal, width=16, seed=len(name), seams=False) * 0.92
    brass, brass_d = hexc("#d8b04a"), hexc("#7a5a1c")
    img[0, :] = img[15, :] = img[:, 0] = img[:, 15] = pal[0] * 0.9

    def drawer(y0, y1, x0=1, x1=15, pulls=2):
        d = boards(x1 - x0, y1 - y0, pal, width=x1 - x0, seed=y0 * 3 + x0, vertical=False, seams=False, knots=False)
        img[y0:y1, x0:x1] = d * 1.04
        img[y1 - 1, x0:x1] *= 0.68
        img[y0:y1, x1 - 1] *= 0.75
        img[y0, x0:x1] *= 1.1
        cy = (y0 + y1 - 1) // 2
        spots = [(x0 + x1) // 2] if pulls == 1 else [x0 + (x1 - x0) // 4, x1 - 1 - (x1 - x0) // 4]
        for x in spots:
            img[cy, x] = brass
            img[cy, x - 1 if pulls == 1 else x] = brass if pulls == 1 else brass
            img[cy + 1 if cy + 1 < y1 - 1 else cy, x] = brass_d

    if kind == "dresser":
        for y0 in (1, 6, 11):
            drawer(y0, y0 + 4)
    elif kind == "counter":
        drawer(1, 5)
        for x0 in (1, 8):
            door = boards(7, 10, pal, width=7, seed=x0 + 40, seams=False)
            img[5:15, x0:x0 + 7] = door
            img[5:15, x0] *= 0.7
            img[14, x0:x0 + 7] *= 0.7
            img[7:13, x0 + 2:x0 + 5] *= 1.1
            img[12, x0 + 2:x0 + 5] *= 0.75
        img[9:11, 6] = brass
        img[9:11, 9] = brass
    elif kind == "nightstand":
        drawer(1, 6, pulls=1)
        img[6:15, 1:15] = pal[0] * 0.55
        img[14, 1:15] = pal[1] * 0.8
    else:
        for y0 in (1, 5, 9):
            drawer(y0, y0 + 4, pulls=1)
        img[13:15, 1:15] = pal[0] * 0.8
    out("block/" + name, img)


def tex_more_bits():
    r = np.random.default_rng(77)
    ys, xs = np.mgrid[0:16, 0:16]
    # books: two rows of spines, each row 8 tall
    books = np.zeros((16, 16, 3))
    spine_cols = ["#7a2a22", "#2e4a6e", "#3c5e30", "#8a6a2a", "#5a3a5e", "#a8452a", "#2a5a5a", "#6e5a3a", "#3a3a4a"]
    for row in range(2):
        x = 0
        while x < 16:
            wdt = int(r.integers(1, 3)) + 1
            c = hexc(spine_cols[int(r.integers(0, len(spine_cols)))])
            for xx in range(x, min(16, x + wdt)):
                shade_ = 1.12 if xx == x else 0.88 if xx == x + wdt - 1 else 1.0
                books[row * 8:row * 8 + 8, xx] = c * shade_
            band = row * 8 + int(r.integers(1, 3))
            books[band, x:x + wdt] = hexc("#d8b04a")
            books[row * 8 + 6, x:x + wdt] = c * 0.7
            x += wdt
    out("block/books", books)

    # pantry jar: pale glass with preserves inside
    jar = ramp(value_noise(16, 16, 4, 3) * 0.4 + 0.3, [hexc("#a8452a"), hexc("#c95a34"), hexc("#e08048")])
    jar[:3] = hexc("#e8dcc0")
    jar[3, :] = hexc("#8a6a3a")
    jar[4:, 1] = jar[4:, 1] * 0.6 + 255 * 0.4
    out("block/pantry_jar", jar)

    # cast iron stove
    iron = lambda t: ramp(t, [hexc("#1a1a1c"), hexc("#2e2e32"), hexc("#48484e")])
    side = iron(value_noise(16, 16, 4, 5) * 0.5 + 0.25)
    side[0, :] = side[15, :] = hexc("#55555c")
    side[:, 0] = side[:, 15] = hexc("#3c3c42")
    out("block/stove_side", side)
    top = iron(value_noise(16, 16, 4, 6) * 0.4 + 0.35)
    for cx, cy in ((4.5, 4.5), (11.5, 11.5)):
        ring = np.abs(np.hypot(xs + 0.5 - cx, ys + 0.5 - cy) - 2.6) < 0.6
        top[ring] = hexc("#5a5a62")
    out("block/stove_top", top)
    for lit in (False, True):
        f = side.copy()
        win = (xs >= 4) & (xs < 12) & (ys >= 5) & (ys < 11)
        glow = ramp(value_noise(16, 16, 2, 9) * 0.7 + 0.2, [hexc("#8a2a08"), hexc("#e86a18"), hexc("#ffc44a")]) if lit \
            else ramp(value_noise(16, 16, 2, 9) * 0.4, [hexc("#121212"), hexc("#2a2420")])
        f[win] = glow[win]
        f[win & (xs % 3 == 1)] *= 0.35
        f[4, 3:13] = f[11, 3:13] = hexc("#6a6a72")
        f[4:12, 3] = f[4:12, 12] = hexc("#6a6a72")
        f[7:9, 13] = hexc("#d8b04a")
        f[13, 2:14] = hexc("#55555c")
        out("block/stove_front" + ("_lit" if lit else ""), f)

    # iron pot and stew
    out("block/iron_pot", iron(rng.random((16, 16)) * 0.35 + 0.3))
    stew = ramp(value_noise(16, 16, 3, 13) * 0.8 + rng.random((16, 16)) * 0.15,
                [hexc("#5a3018"), hexc("#7a4420"), hexc("#9a5a2a")])
    for (x, y, c) in [(3, 4, "#d88a3a"), (10, 6, "#e0a040"), (6, 11, "#5a7a30"), (12, 12, "#d88a3a"), (8, 3, "#5a7a30")]:
        stew[y:y + 2, x:x + 2] = hexc(c)
    out("block/stew", stew)

    # firewood end grain: packed rounds
    fe = np.zeros((16, 16, 3)) + hexc("#2e2216")
    for (cx, cy, rr) in [(3, 3, 3), (9, 2.6, 2.6), (14, 3.5, 2.4), (5.5, 8.5, 3), (12, 9, 3.2), (2.6, 13.4, 2.6), (8.5, 13.5, 2.8), (14, 14.3, 2.2)]:
        d = np.hypot(xs + 0.5 - cx, ys + 0.5 - cy)
        m = d < rr
        rings = 0.5 + 0.5 * np.sin(d * 3.2)
        fe[m] = ramp(0.35 + rings[m] * 0.4, [hexc("#8a6a42"), hexc("#b08a5a"), hexc("#c8a26e")])
        bark = (d >= rr - 0.8) & (d < rr)
        fe[bark] = hexc("#4a3420")
    out("block/firewood_end", fe)

    apple = ramp(value_noise(16, 16, 3, 21) * 0.6 + 0.2, [hexc("#7a1414"), hexc("#b82a22"), hexc("#e05a3a")])
    apple[2:4, 3:5] = hexc("#f0a080")
    out("block/apple", apple)

    tk = boards(16, 16, palette("spruce_planks"), width=3, seed=4, knots=False)
    tk[3:5, :] = hexc("#55555c")
    tk[11:13, :] = hexc("#55555c")
    tk[0:3, :] = ramp(rng.random((3, 16)) * 0.3 + 0.6, [hexc("#d8c8a0"), hexc("#f2ead6"), hexc("#ffffff")])
    out("block/tankard", tk)

    crust = ramp(value_noise(16, 16, 3, 31) * 0.6 + 0.2, [hexc("#a8682a"), hexc("#c98a3e"), hexc("#e0aa5a")])
    pie_top = crust.copy()
    filling = ~(((xs % 5) < 2) | ((ys % 5) < 2))
    pie_top[filling] = ramp(rng.random((16, 16)) * 0.5 + 0.2, [hexc("#3a1440"), hexc("#5a1e5a"), hexc("#7a2e6a")])[filling]
    out("block/pie_top", pie_top)
    pie_side = crust.copy()
    pie_side[::3, :] *= 0.85
    out("block/pie_side", pie_side)

    lav = np.zeros((16, 16, 4))
    for i, x in enumerate((3, 5, 7, 8, 10, 12)):
        top_y = 2 + (i * 3) % 4
        lav[top_y + 5:16, x] = [90, 120, 60, 255]
        for y in range(top_y, top_y + 6):
            c = hexc("#8a6ac0") if (y + i) % 2 else hexc("#a88ad8")
            lav[y, x, :3] = c
            lav[y, x, 3] = 255
            if y % 2 == 0 and x + 1 < 16:
                lav[y, x + 1] = [*hexc("#7a5ab0"), 255]
    out("block/lavender", lav)

    pal = palette("oak_planks")
    crate = boards(16, 16, pal, width=4, seed=12, vertical=False)
    frame = (xs < 2) | (xs >= 14) | (ys < 2) | (ys >= 14)
    diag = (np.abs((xs + 0.5) - (ys + 0.5)) < 1.3) & ~frame
    crate[frame | diag] = boards(16, 16, pal * [[0.85], [0.85], [0.85]], width=16, seed=13, seams=False)[frame | diag]
    crate[(ys == 2) & ~frame] *= 0.75
    out("block/crate", crate)
    ct = boards(16, 16, pal, width=4, seed=14)
    ct[frame] = pal[0] * 0.9 + pal[1] * 0.1
    out("block/crate_top", ct)

    q = np.zeros((16, 16, 3))
    patches = ["#b8423a", "#e0c070", "#5a8a4a", "#4a6a9a", "#e8e0d0", "#c97a8a", "#8a5a3a", "#6a9a9a"]
    for py in range(4):
        for px in range(4):
            c = hexc(patches[(px * 3 + py * 5) % len(patches)])
            block = np.zeros((4, 4, 3)) + c
            if (px + py) % 3 == 0:
                block[1:3, 1:3] = hexc(patches[(px + py + 3) % len(patches)])
            elif (px + py) % 3 == 1:
                block[::2, :] *= 0.85
            q[py * 4:py * 4 + 4, px * 4:px * 4 + 4] = block
    q[3::4, :] = q[3::4, :] * 0.75
    q[:, 3::4] = q[:, 3::4] * 0.75
    out("block/patchwork_quilt", q)

    # brass (top-left) and dark iron (top-right) for door knobs and knockers
    hw = np.zeros((16, 16, 3))
    hw[:8, :8] = ramp((1 - (xs[:8, :8] + ys[:8, :8]) / 14.0) * 0.8 + 0.1, [hexc("#6a4a14"), hexc("#b8902c"), hexc("#f2d27a")])
    hw[:8, 8:] = ramp((1 - (xs[:8, 8:] - 8 + ys[:8, 8:]) / 14.0) * 0.7 + 0.1, [hexc("#1c1b1c"), hexc("#3a3838"), hexc("#6a6664")])
    hw[8:, :] = hexc("#2a2a2c")
    out("block/hardware", hw)


def tex_small_bits():
    # sconce: iron (left half), wax (top right), wick (bottom right)
    s = np.zeros((16, 16, 3))
    s[:, :8] = ramp(value_noise(8, 16, 2, 4)[:, :8] if False else rng.random((16, 8)) * 0.4 + 0.3,
                    [hexc("#2a2a2e"), hexc("#45454b"), hexc("#6a6a72")])
    s[:8, 8:] = ramp(np.linspace(0.9, 0.4, 8)[:, None] * np.ones((8, 8)), [hexc("#cdbb92"), hexc("#ead9b0"), hexc("#fbf1d4")])
    s[8:, 8:] = hexc("#2b221a")
    out("block/sconce", s)

    # firefly jar glass, with warm specks
    ys, xs = np.mgrid[0:16, 0:16]
    g = ramp(value_noise(16, 16, 4, 12) * 0.5 + 0.3, [hexc("#b9cfc6"), hexc("#dce8e0"), hexc("#ffffff")])
    a = np.full((16, 16), 80.0)
    a[:, 0] = a[:, 15] = 150
    a[(xs == 3) & (ys > 2) & (ys < 12)] = 170
    img = rgba(g, a)
    for (x, y) in [(5, 4), (10, 7), (7, 11), (12, 12), (4, 9)]:
        img[y, x] = [255, 226, 110, 255]
    out("block/firefly_jar", img)

    # dried herbs hanging from twine
    h = np.zeros((16, 16, 4))
    h[0:3, 7:9] = [190, 160, 110, 255]
    h[3, 6:10] = [150, 120, 80, 255]
    r = np.random.default_rng(8)
    cols = [hexc("#5d6e3a"), hexc("#7c8c4a"), hexc("#98a466"), hexc("#8a7aa8"), hexc("#a08cc0")]
    for i in range(9):
        x = 8 + (i - 4) * 0.35
        dx = (i - 4) * 0.42
        c = cols[i % 3] if i not in (2, 6) else cols[3 + i % 2]
        for y in range(4, 15):
            xx = int(round(x + dx * (y - 4) * 0.55))
            if 0 <= xx < 16:
                h[y, xx, :3] = c * (0.85 + r.random() * 0.3)
                h[y, xx, 3] = 255
                if y > 8 and r.random() < 0.35 and 0 <= xx + 1 < 16:
                    h[y, xx + 1, :3] = c * 1.1
                    h[y, xx + 1, 3] = 255
    out("block/dried_herbs", h)

    # cheese
    top = ramp(value_noise(16, 16, 4, 2) * 0.4 + 0.5, [hexc("#d9a83a"), hexc("#efc85a"), hexc("#f8dc84")])
    side = top.copy()
    side[:, :] = ramp(rng.random((16, 16)) * 0.3 + 0.35, [hexc("#b8862a"), hexc("#d5a03a"), hexc("#e6b850")])
    for (x, y) in [(3, 3), (10, 5), (6, 10), (12, 11)]:
        top[y, x] *= 0.8
    out("block/cheese_top", top)
    out("block/cheese_side", side)

    # wicker and bread
    wk = np.zeros((16, 16, 3))
    for y in range(16):
        for x in range(16):
            over = ((x // 2) + (y // 2)) % 2 == 0
            wk[y, x] = hexc("#b48a4e") if over else hexc("#8d6a38")
            if (y % 2 == 1) == over:
                wk[y, x] *= 0.85
    out("block/wicker", wk)
    br = ramp(value_noise(16, 16, 3, 5) * 0.5 + 0.3, [hexc("#8a4f1e"), hexc("#b5742f"), hexc("#d79a4c")])
    br[3::5, :] *= 0.75
    out("block/bread_loaf", br)

    # teapot: glazed blue with little white flowers
    tp = ramp(value_noise(16, 16, 4, 7) * 0.4 + 0.35, [hexc("#2f5a8a"), hexc("#3f74a8"), hexc("#6a9ac8")])
    for (x, y) in [(3, 4), (10, 3), (6, 9), (13, 10), (2, 13), (9, 14)]:
        for dx, dy in [(0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)]:
            if 0 <= x + dx < 16 and 0 <= y + dy < 16:
                tp[y + dy, x + dx] = hexc("#f2efe4") if (dx or dy) else hexc("#e8c45a")
    out("block/teapot", tp)


def tex_rugs():
    for name, main, accent, border in [("red", "#8e2a24", "#d8b25a", "#4a1a18"), ("green", "#3c5e2c", "#d6c27a", "#22351a"),
                                       ("blue", "#2c4472", "#d8a85a", "#1a2440")]:
        h = w = 16
        ys, xs = np.mgrid[0:h, 0:w]
        img = np.zeros((h, w, 3)) + hexc(main)
        b = (xs < 1) | (xs > 14) | (ys < 1) | (ys > 14)
        stripe = ((xs == 2) | (xs == 13) | (ys == 2) | (ys == 13)) & ~b
        img[b] = hexc(border)
        img[stripe] = hexc(accent)
        d = np.abs(xs - 7.5) + np.abs(ys - 7.5)
        img[(d < 4.5) & (d > 3.4)] = hexc(accent)
        img[d < 1.6] = hexc(accent) * 0.9
        img[(d < 3.0) & (d > 2.2)] = hexc(border)
        weave = ((xs + ys) % 2 == 0)
        img[weave] *= 0.92
        out("block/%s_woven_rug" % name, img)


# ---------------------------------------------------------------------------------------------------- cottage doors

def door_tex(name, pal, style):
    """16x32 (top + bottom halves) door art; style 'cottage' | 'rustic' | 'studded'."""
    h, w = 32, 16
    ys, xs = np.mgrid[0:h, 0:w]
    img = rgba(boards(w, h, pal, width=4, seed=len(name), offset=1))
    iron = np.array([52, 50, 52, 255.0])
    dark = np.append(pal[0] * 0.6, 255)
    if style == "cottage":
        # frame, a four-pane window up top, a cross brace below
        img[:, :, :3] = img[:, :, :3] * 1.0
        img[0, :] = img[:, 0] = img[:, 15] = dark
        for (y0, y1, x0, x1) in [(3, 7, 3, 7), (3, 7, 9, 13), (9, 13, 3, 7), (9, 13, 9, 13)]:
            img[y0:y1, x0:x1] = 0
        img[2, 2:14] = img[13, 2:14] = dark
        img[2:14, 2] = img[2:14, 13] = dark
        img[7:9, 2:14] = dark * 0.95
        img[2:14, 7:9] = dark * 0.95
        img[16, 1:15, :3] *= 0.65
        for t in range(13):
            y, x = 18 + t, 2 + t
            if y < 31 and x < 15:
                img[y, x, :3] = img[y, x, :3] * 0.7 + pal[2] * 0.25
                img[y, x + 1 if x + 1 < 15 else x, :3] *= 0.85
        img[19, 1:15, :3] *= 0.8
        img[29, 1:15, :3] *= 0.8
    elif style == "rustic":
        # rounded top, Z brace
        arch = (ys < 6) & (((xs + 0.5 - 8) / 8) ** 2 + ((ys + 0.5 - 6) / 6) ** 2 > 1)
        img[arch] = 0
        for y in (5, 26):
            img[y:y + 2, 1:15, :3] = img[y:y + 2, 1:15, :3] * 0.6 + pal[1] * 0.3
            img[y + 2, 1:15, :3] *= 0.7
        for t in range(19):
            y, x = 7 + t, 2 + int(t * 11 / 18)
            img[y, x:x + 2, :3] = img[y, x:x + 2, :3] * 0.6 + pal[1] * 0.3
    else:
        # round arch, iron straps with studs
        arch = (ys < 8) & (((xs + 0.5 - 8) / 8) ** 2 + ((ys + 0.5 - 8) / 8) ** 2 > 1)
        img[arch] = 0
        for y in (9, 24):
            img[y:y + 2, 1:14] = iron
            img[y + 2, 1:14, :3] = img[y + 2, 1:14, :3] * 0.7
            for x in (2, 6, 10):
                img[y, x] = iron * [1.6, 1.6, 1.6, 1]
        for y in range(3, 30, 4):
            for x in (1, 14):
                if not arch[y, x]:
                    img[y, x] = iron * [1.4, 1.4, 1.4, 1]
    out("block/%s_top" % name, img[:16])
    out("block/%s_bottom" % name, img[16:])
    # item icon: the door at half width
    icon = np.zeros((16, 16, 4))
    small = np.array(Image.fromarray(img.astype(np.uint8), "RGBA").resize((8, 16), Image.NEAREST), float)
    icon[:, 4:12] = small
    icon[8, 10] = [226, 188, 82, 255]
    out("item/" + name, icon)


def tex_shutter():
    pal = palette("oak_planks")
    green = hexc("#4e6e3a")
    img = np.zeros((16, 16, 4))
    ys, xs = np.mgrid[0:16, 0:16]
    for y in range(16):
        slat = y % 3
        c = green * (1.1 - slat * 0.12)
        img[y, :, :3] = c
        img[y, :, 3] = 255
    img[:, :2, :3] = green * 0.8
    img[:, 14:, :3] = green * 0.8
    img[:2, :, :3] = green * 0.8
    img[14:, :, :3] = green * 0.8
    # a little heart cut out of the middle
    heart = (((xs + 0.5 - 6.2) ** 2 + (ys + 0.5 - 6.2) ** 2) < 4.6) | (((xs + 0.5 - 9.8) ** 2 + (ys + 0.5 - 6.2) ** 2) < 4.6) | \
            ((ys + 0.5 >= 6.5) & (np.abs(xs + 0.5 - 8) < (11.8 - ys - 0.5) * 0.95))
    img[heart] = 0
    out("block/cottage_shutter", img)


# ---------------------------------------------------------------------------------------------------- hobbit doors

S = 48
C = 24


def metric(shape, dx, dy):
    dx, dy = np.abs(dx), np.abs(dy)
    if shape == "round":
        return np.sqrt(dx * dx + dy * dy)
    return np.maximum(np.maximum(dx, dy), (dx + dy) / math.sqrt(2))


def leaf(name, shape, wood, paint=None, design="boards"):
    pal = palette(wood + "_planks")
    ys, xs = np.mgrid[0:S, 0:S]
    d = metric(shape, xs + 0.5 - C, (S - 1 - ys) + 0.5 - C)
    if design == "chevron":
        a = boards(S, S, pal, width=4, seed=hash(name) % 1000)
        b = boards(S, S, pal, width=4, seed=hash(name) % 1000 + 1, vertical=False)
        img = np.where((xs < C)[..., None], a, b)
    else:
        img = boards(S, S, pal, width=6, seed=len(name) * 7, offset=3)
    if paint is not None:
        img = painted(img, hexc(paint), len(name))
    trim = pal[0] * 0.7 if paint is None else hexc(paint) * 0.62
    # rim and an inset moulding line following the door's outline
    rim = d > 18.2
    img[rim] = img[rim] * 0.55 + trim * 0.45
    mould = (d > 14.6) & (d < 15.7)
    img[mould] = img[mould] * 0.6 + trim * 0.35
    img[(d > 15.7) & (d < 16.6)] *= 1.12
    iron = hexc("#3a3836")
    if design in ("bands",):
        for v in (13, 33):
            band = (ys >= S - 1 - v - 1) & (ys <= S - 1 - v + 1) & (d < 19.5)
            img[band] = iron * (0.9 + 0.2 * rng.random((band.sum(), 1)))
            for x in range(6, 44, 6):
                y = S - 1 - v
                if d[y, x] < 18:
                    img[y, x] = hexc("#7a7672")
    # studs around the rim
    n = 16 if shape == "round" else 8
    for i in range(n):
        ang = 2 * math.pi * (i + 0.5) / n
        rr = 17.3 if shape == "round" else 17.0
        if shape == "octagon":
            ang = 2 * math.pi * i / 8
            rr = 17.3 / math.cos(math.pi / 8)
        x = int(round(C - 0.5 + rr * math.cos(ang)))
        y = int(round(C - 0.5 - rr * math.sin(ang)))
        if 0 <= x < S - 1 and 0 <= y < S - 1:
            img[y:y + 2, x:x + 2] = hexc("#6e6a64")
            img[y, x] = hexc("#a29c92")
    full = np.zeros((64, 64, 4))
    full[:S, :S, :3] = img
    full[:S, :S, 3] = 255
    # swatches the renderer uses: brass knob, then the leaf's edge
    knob = ramp(np.array([[0.9, 0.8, 0.7, 0.55], [0.8, 0.7, 0.55, 0.45], [0.7, 0.55, 0.45, 0.35], [0.55, 0.45, 0.35, 0.25]]),
                [hexc("#6a4a14"), hexc("#b8902c"), hexc("#f2d27a")])
    full[0:4, 52:56, :3] = knob
    full[0:4, 52:56, 3] = 255
    full[4:8, 52:56, :3] = ramp(np.array([[0.8, 0.7, 0.6, 0.5], [0.7, 0.6, 0.5, 0.4], [0.6, 0.5, 0.4, 0.3], [0.5, 0.4, 0.3, 0.2]]),
                                [hexc("#1c1b1c"), hexc("#3a3838"), hexc("#6a6664")])
    full[4:8, 52:56, 3] = 255
    edge = img[C - 2:C + 2, 1:5] * 0.85
    full[0:4, 56:60, :3] = edge
    full[0:4, 56:60, 3] = 255
    out("door_leaf/" + name, full)
    return img, d


def hobbit_icon(name, shape, leaf_img, ring_tex, fill_tex):
    """16x16 icon: the whole door (frame + leaf) shrunk 3:1."""
    ys, xs = np.mgrid[0:S, 0:S]
    d = metric(shape, xs + 0.5 - C, (S - 1 - ys) + 0.5 - C)
    ring = np.tile(vanilla(ring_tex)[..., :3], (3, 3, 1))
    fill = np.tile(fill_tex, (3, 3, 1))
    big = np.where((d < 20)[..., None], leaf_img, np.where((d < 24)[..., None], ring * 0.9, fill))
    knob = (np.abs(xs + 0.5 - C) < 2.5) & (np.abs(ys + 0.5 - C) < 2.5)
    big[knob] = hexc("#e2bc52")
    small = big.reshape(16, 3, 16, 3, 3).mean((1, 3))
    alpha = np.full((16, 16), 255.0)
    # round the icon's corners off so it reads as a door in a hillside, not a square block
    sd = metric(shape, np.mgrid[0:16, 0:16][1] + 0.5 - 8, np.mgrid[0:16, 0:16][0] + 0.5 - 8)
    alpha[sd > 8.6] = 0
    small[(sd > 7.2) & (sd <= 8.6)] *= 0.85
    out("item/" + name, rgba(small, alpha))


def main():
    fieldstone = tex_fieldstone()
    tex_thatch()
    tex_timber()
    tex_shingles("clay_shingles", [hexc("#7a2e1e"), hexc("#a8452a"), hexc("#c96a3e")], 41)
    tex_shingles("slate_shingles", [hexc("#2e3238"), hexc("#454b54"), hexc("#626a74")], 42)
    tex_turf()
    tex_path()
    tex_herringbone("oak_herringbone_floor", "oak_planks")
    tex_herringbone("spruce_herringbone_floor", "spruce_planks")
    tex_leaded_glass()
    for wood in ("oak", "spruce", "birch", "dark_oak"):
        tex_cupboard(wood + "_cupboard_front", wood + "_planks")
        for kind in ("dresser", "counter", "nightstand", "desk"):
            wood_front("%s_%s_front" % (wood, kind), wood + "_planks", kind)
    tex_more_bits()
    tex_small_bits()
    tex_rugs()
    door_tex("cottage_door", palette("oak_planks"), "cottage")
    door_tex("rustic_door", palette("spruce_planks"), "rustic")
    door_tex("studded_door", palette("dark_oak_planks"), "studded")
    tex_shutter()
    import gen_mithril
    gen_mithril.textures(sys.modules[__name__])

    plaster = np.array(Image.open(os.path.join(ROOT, "block", "wattle_and_daub.png")).convert("RGB"), float)
    doors = [
        ("green_hobbit_door", "round", "oak", "#3f6b34", "boards", "stripped_oak_log", fieldstone),
        ("red_hobbit_door", "round", "oak", "#8e2d25", "boards", "stripped_oak_log", fieldstone),
        ("blue_hobbit_door", "round", "oak", "#2f5384", "boards", "stripped_oak_log", fieldstone),
        ("yellow_hobbit_door", "round", "oak", "#c9a234", "boards", "stripped_oak_log", fieldstone),
        ("oak_hobbit_door", "round", "oak", None, "bands", "stripped_oak_log", fieldstone),
        ("spruce_octagonal_door", "octagon", "spruce", None, "bands", "stripped_spruce_log", plaster),
        ("dark_oak_octagonal_door", "octagon", "dark_oak", None, "chevron", "stripped_dark_oak_log", plaster),
        ("green_octagonal_door", "octagon", "spruce", "#4a6e3c", "boards", "stripped_spruce_log", plaster),
    ]
    for name, shape, wood, paint, design, ring, fill in doors:
        img, _ = leaf(name, shape, wood, paint, design)
        hobbit_icon(name, shape, img, ring, fill)

    # contact sheet, 4x scale
    cell = 72
    cols = 10
    rows = (len(WRITTEN) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * cell, rows * cell), (40, 40, 40, 255))
    for i, (path, arr) in enumerate(WRITTEN):
        im = Image.fromarray(arr, "RGBA")
        scale = 64 / max(im.size)
        im = im.resize((max(1, int(im.size[0] * scale)), max(1, int(im.size[1] * scale))), Image.NEAREST)
        bg = Image.new("RGBA", im.size, (200, 60, 200, 255) if False else (90, 90, 90, 255))
        bg.alpha_composite(im)
        sheet.paste(bg, ((i % cols) * cell + 4, (i // cols) * cell + 4))
    sheet.save(os.path.join("tools", "preview.png"))
    print("wrote", len(WRITTEN), "textures")


if __name__ == "__main__":
    main()
