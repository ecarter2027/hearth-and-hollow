"""Writes every blockstate, block/item model, loot table, recipe, tag and the en_us lang file.

Run from the project root:  python tools/gen_models.py <vanilla assets/minecraft dir>

The vanilla dir is read for the door / trapdoor / wall / pane blockstate layouts, which are copied with our model
names. Furniture is modelled facing north (front towards -z); shapes in ModBlocks.java match these boxes.
The hobbit door cells classify pixels exactly like HobbitDoorShape.java.
"""
import json
import math
import os
import shutil
import sys

NS = "hearthhollow"
RES = os.path.join("src", "main", "resources")
ASSETS = os.path.join(RES, "assets", NS)
DATA = os.path.join(RES, "data", NS)
VANILLA = sys.argv[1] if len(sys.argv) > 1 else "vanilla"

LANG = {"itemGroup.hearthhollow": "Hearth & Hollow", "container.hearthhollow.cupboard": "Cupboard",
        "entity.hearthhollow.seat": "Seat",
        "container.hearthhollow.iron_stove": "Iron Stove",
        "container.hearthhollow.writing_desk": "Writing Desk",
        "block.hearthhollow.keg.empty": "The keg is empty",
        "block.hearthhollow.keg.contents": "Keg: %s of %s bottles of %s",
        "block.hearthhollow.keg.refused": "That won't go in - the keg holds %s of %s bottles of %s",
        "block.hearthhollow.keg.water": "water",
        "block.hearthhollow.keg.milk": "milk",
        "block.hearthhollow.keg.honey": "honey"}
TAGS = {}
FACINGS = {"north": 0, "east": 90, "south": 180, "west": 270}


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def blockstate(name, obj):
    write(os.path.join(ASSETS, "blockstates", name + ".json"), obj)


def model(name, obj):
    write(os.path.join(ASSETS, "models", "block", name + ".json"), obj)


def item_model(name, obj):
    write(os.path.join(ASSETS, "models", "item", name + ".json"), obj)


def block_item(name, model_name=None):
    item_model(name, {"parent": "%s:block/%s" % (NS, model_name or name)})


def flat_item(name, texture=None):
    item_model(name, {"parent": "minecraft:item/generated", "textures": {"layer0": texture or "%s:item/%s" % (NS, name)}})


def tag(path, *values):
    TAGS.setdefault(path, []).extend(values)


def title(name):
    return " ".join(w.capitalize() if w not in ("and", "of") else w for w in name.split("_"))


def lang(name, text=None):
    LANG["block.%s.%s" % (NS, name)] = text or title(name)


def tex(path):
    return path if ":" in path else "%s:block/%s" % (NS, path)


def mc(path):
    return "minecraft:block/" + path


# ---------------------------------------------------------------------------------------------------- loot

def loot_self(name, extra_conditions=None):
    entry = {"type": "minecraft:item", "name": "%s:%s" % (NS, name)}
    pool = {"rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}
    if extra_conditions:
        pool["conditions"] += extra_conditions
    write(os.path.join(DATA, "loot_tables", "blocks", name + ".json"),
          {"type": "minecraft:block", "pools": [pool], "random_sequence": "%s:blocks/%s" % (NS, name)})


def loot_slab(name):
    write(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
        "type": "minecraft:block", "random_sequence": "%s:blocks/%s" % (NS, name),
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "%s:%s" % (NS, name), "functions": [
            {"function": "minecraft:set_count", "count": 2, "add": False, "conditions": [
                {"condition": "minecraft:block_state_property", "block": "%s:%s" % (NS, name), "properties": {"type": "double"}}]},
            {"function": "minecraft:explosion_decay"}]}]}]})


def loot_state(name, props):
    loot_self(name, [{"condition": "minecraft:block_state_property", "block": "%s:%s" % (NS, name), "properties": props}])


# ---------------------------------------------------------------------------------------------------- recipes

def shaped(name, pattern, keys, count=1, suffix=""):
    key = {k: ({"tag": v[1:]} if v.startswith("#") else {"item": v}) for k, v in keys.items()}
    write(os.path.join(DATA, "recipes", name + suffix + ".json"), {
        "type": "minecraft:crafting_shaped", "category": "building", "pattern": pattern, "key": key,
        "result": {"item": "%s:%s" % (NS, name), "count": count}})


def shapeless(name, items, count=1, suffix=""):
    write(os.path.join(DATA, "recipes", name + suffix + ".json"), {
        "type": "minecraft:crafting_shapeless", "category": "building",
        "ingredients": [{"tag": i[1:]} if i.startswith("#") else {"item": i} for i in items],
        "result": {"item": "%s:%s" % (NS, name), "count": count}})


def stonecut(name, source, count=1):
    write(os.path.join(DATA, "recipes", "%s_from_%s_stonecutting.json" % (name, source.split(":")[1])), {
        "type": "minecraft:stonecutting", "ingredient": {"item": source}, "result": "%s:%s" % (NS, name), "count": count})


def me(name):
    return "%s:%s" % (NS, name)


# ---------------------------------------------------------------------------------------------------- elements

def _fix(a, b):
    """Keeps a uv span inside 0..16 (shifting, or squashing spans longer than a texture)."""
    if b - a > 16:
        return 0, 16
    while a < 0:
        a, b = a + 16, b + 16
    while b > 16:
        a, b = a - 16, b - 16
        if a < 0:
            return 0, b - a
    return a, b


def face_uv(d, f, t):
    x1, y1, z1 = f
    x2, y2, z2 = t
    if d == "down":
        u, v = (x1, x2), (16 - z2, 16 - z1)
    elif d == "up":
        u, v = (x1, x2), (z1, z2)
    elif d == "north":
        u, v = (16 - x2, 16 - x1), (16 - y2, 16 - y1)
    elif d == "south":
        u, v = (x1, x2), (16 - y2, 16 - y1)
    elif d == "west":
        u, v = (z1, z2), (16 - y2, 16 - y1)
    else:
        u, v = (16 - z2, 16 - z1), (16 - y2, 16 - y1)
    u, v = _fix(*u), _fix(*v)
    return [round(u[0], 4), round(v[0], 4), round(u[1], 4), round(v[1], 4)]


CULL_AT = {"down": (1, 0), "up": (1, 16), "north": (2, 0), "south": (2, 16), "west": (0, 0), "east": (0, 16)}


def box(f, t, texture, faces=None, cull=True, tint=None, rotation=None, uvs=None):
    """A cuboid; texture is one '#var' or a dict per face; faces limits which faces exist."""
    el = {"from": list(f), "to": list(t), "faces": {}}
    for d in faces or ("down", "up", "north", "south", "west", "east"):
        tx = texture[d] if isinstance(texture, dict) else texture
        if tx is None:
            continue
        fc = {"uv": (uvs or {}).get(d) or face_uv(d, f, t), "texture": tx}
        axis, at = CULL_AT[d]
        if cull and (t if at == 16 else f)[axis] == at:
            fc["cullface"] = d
        if tint is not None:
            fc["tintindex"] = tint
        el["faces"][d] = fc
    if rotation:
        el["rotation"] = rotation
    return el


def element_model(name, textures, elements, render_type=None, parent="minecraft:block/block", ao=True):
    m = {"parent": parent, "textures": textures, "elements": elements}
    if render_type:
        m["render_type"] = render_type
    if not ao:
        m["ambientocclusion"] = False
    model(name, m)


def facing_variants(model_name, extra=""):
    return {("facing=%s" % f) + extra: ({"model": model_name, "y": r} if r else {"model": model_name}) for f, r in FACINGS.items()}


def simple_facing(name, textures, elements, render_type=None, ao=True):
    element_model(name, textures, elements, render_type, ao=ao)
    blockstate(name, {"variants": facing_variants("%s:block/%s" % (NS, name))})
    block_item(name)
    loot_self(name)


# ---------------------------------------------------------------------------------------------------- hobbit doors

SIZE, CENTER, LEAF_R, RING_R = 48, 24.0, 20.0, 24.0
OPENING, RING, FILL = 0, 1, 2


def metric(shape, dx, dy):
    dx, dy = abs(dx), abs(dy)
    if shape == "round":
        return math.sqrt(dx * dx + dy * dy)
    return max(max(dx, dy), (dx + dy) / math.sqrt(2))


def region(shape, u, v):
    d = metric(shape, u + 0.5 - CENTER, v + 0.5 - CENTER)
    return OPENING if d < LEAF_R else RING if d < RING_R else FILL


def rects(shape, cx, cy, want):
    """Rectangles (u1, v1, u2, v2) in cell-local pixels covering the pixels of one region: row runs merged upward."""
    done, open_ = [], []
    for v in range(17):
        runs = []
        if v < 16:
            u = 0
            while u < 16:
                if region(shape, cx * 16 + u, cy * 16 + v) != want:
                    u += 1
                    continue
                s = u
                while u < 16 and region(shape, cx * 16 + u, cy * 16 + v) == want:
                    u += 1
                runs.append((s, u))
        nxt = []
        for s, e in runs:
            m = next((o for o in open_ if o[0] == s and o[2] == e), None)
            if m:
                open_.remove(m)
                m[3] = v + 1
                nxt.append(m)
            else:
                nxt.append([s, v, e, v + 1])
        done += open_
        open_ = nxt
    return done + open_


def hobbit_door(name, shape, ring_tex, fill_tex, recipe):
    textures = {"particle": ring_tex, "ring": ring_tex, "fill": fill_tex}
    variants = {}
    for cx in range(3):
        for cy in range(3):
            els = []
            for (u1, v1, u2, v2) in rects(shape, cx, cy, RING):
                els.append(box((u1, v1, -2), (u2, v2, 16), "#ring"))
            for (u1, v1, u2, v2) in rects(shape, cx, cy, FILL):
                els.append(box((u1, v1, 0), (u2, v2, 16), "#fill"))
            cell = "%s/cell_%d_%d" % (name, cx, cy)
            element_model(cell, textures, els)
            for f, r in FACINGS.items():
                v = {"model": "%s:block/%s" % (NS, cell)}
                if r:
                    v["y"] = r
                variants["facing=%s,x=%d,y=%d" % (f, cx, cy)] = v
    blockstate(name, {"variants": variants})
    flat_item(name)
    loot_state(name, {"x": "1", "y": "0"})
    tag("blocks/mineable/axe", me(name))
    shaped(name, *recipe)


# ---------------------------------------------------------------------------------------------------- connected windows

def merge_rects(fn):
    """Rectangles (u1, v1, u2, v2) covering the pixels of a 16x16 cell where fn(u, v): row runs merged upward."""
    done, open_ = [], []
    for v in range(17):
        runs = []
        if v < 16:
            u = 0
            while u < 16:
                if not fn(u, v):
                    u += 1
                    continue
                st = u
                while u < 16 and fn(u, v):
                    u += 1
                runs.append((st, u))
        nxt = []
        for a, b in runs:
            m = next((o for o in open_ if o[0] == a and o[2] == b), None)
            if m:
                open_.remove(m)
                m[3] = v + 1
                nxt.append(m)
            else:
                nxt.append([a, v, b, v + 1])
        done += open_
        open_ = nxt
    return done + open_


def window_shape(shape, gw, gh):
    """Classifies a pixel of a gw x gh window face: 'fill' (outside it), 'ring' (its frame), 'bar' (glazing bar) or 'glass'.
    Square groups are round (or octagonal); tall ones arched with a flat sill; wide ones a stadium with rounded ends."""
    U, V = 16 * gw, 16 * gh
    cx, cy = U / 2, V / 2
    ring = 2 if max(gw, gh) == 1 else 3

    def inside(px, py):
        if gw == gh:
            return U / 2 - metric(shape, px - cx, py - cy)
        if gh > gw:
            R = U / 2
            if py <= V - R:
                return min(R - abs(px - cx), py)
            return R - metric(shape, px - cx, py - (V - R))
        R = V / 2
        if R <= px <= U - R:
            return R - abs(py - cy)
        end = R if px < R else U - R
        return R - metric(shape, px - end, py - cy)

    def bar(px, py):
        if gw == gh:
            dx, dy = px - cx, py - cy
            r = math.hypot(dx, dy)
            if gw == 1:
                return abs(dx) < 1 or abs(dy) < 1
            if abs(r - 3.5) < 1:
                return True     # the hub
            if r < 3.5:
                return False
            for k in range(4):  # eight spokes
                a = math.pi * k / 4
                if abs(dx * math.sin(a) - dy * math.cos(a)) < 0.9:
                    return True
            return abs(r - (U / 2 - ring) * 0.58) < 0.8
        if gh > gw:
            R = U / 2
            if py > V - R and gw > 1:
                dx, dy = px - cx, py - (V - R)
                if any(abs(dx * math.sin(a) - dy * math.cos(a)) < 0.9 and dy > 0 for a in (math.pi / 4, math.pi / 2, 3 * math.pi / 4)):
                    return True
            return abs(px - cx) < 1 or any(abs(py - 16 * k) < 1 for k in range(1, gh))
        return abs(py - cy) < 1 or any(abs(px - 16 * k) < 1 for k in range(1, gw))

    def classify(u, v):
        px, py = u + 0.5, v + 0.5
        e = inside(px, py)
        if e < 0:
            return "fill"
        if e < ring:
            return "ring"
        return "bar" if bar(px, py) else "glass"
    return classify


def window(name, shape, frame, fill):
    """A ConnectedWindowBlock: one model per cell of every group size up to 3x3."""
    textures = {"particle": fill, "frame": frame, "fill": fill, "glass": tex("window_glass")}
    variants = {}
    for gw in range(1, 4):
        for gh in range(1, 4):
            cls = window_shape(shape, gw, gh)
            for gx in range(gw):
                for gy in range(gh):
                    def k(want):
                        return lambda u, v: cls(gx * 16 + u, gy * 16 + v) == want
                    els = []
                    for (u1, v1, u2, v2) in merge_rects(k("fill")):
                        els.append(box((u1, v1, 0), (u2, v2, 16), "#fill"))
                    for (u1, v1, u2, v2) in merge_rects(k("ring")):
                        els.append(box((u1, v1, -1), (u2, v2, 17), "#frame"))
                    for (u1, v1, u2, v2) in merge_rects(k("bar")):
                        els.append(box((u1, v1, 7), (u2, v2, 9), "#frame"))
                    for (u1, v1, u2, v2) in merge_rects(k("glass")):
                        els.append(box((u1, v1, 7.5), (u2, v2, 8.5), "#glass", faces=("north", "south")))
                    mname = "%s/%dx%d_%d_%d" % (name, gw, gh, gx, gy)
                    element_model(mname, textures, els, render_type="minecraft:translucent")
                    for f, r in FACINGS.items():
                        v = {"model": me("block/" + mname)}
                        if r:
                            v["y"] = r
                        variants["facing=%s,gw=%d,gh=%d,gx=%d,gy=%d" % (f, gw, gh, gx, gy)] = v
    # states a real group never reaches (a column past the group's width) still need a model
    for gw in range(1, 4):
        for gh in range(1, 4):
            for gx in range(3):
                for gy in range(3):
                    for f, r in FACINGS.items():
                        key = "facing=%s,gw=%d,gh=%d,gx=%d,gy=%d" % (f, gw, gh, gx, gy)
                        if key not in variants:
                            variants[key] = {"model": me("block/%s/1x1_0_0" % name), **({"y": r} if r else {})}
    blockstate(name, {"variants": variants})
    block_item(name, name + "/1x1_0_0")
    loot_self(name)
    lang(name)
    tag("blocks/mineable/axe", me(name))


# ---------------------------------------------------------------------------------------------------- vanilla-shaped blocks

def copy_blockstate(vanilla_name, name, renames):
    with open(os.path.join(VANILLA, "blockstates", vanilla_name + ".json")) as f:
        text = f.read()
    for a, b in renames.items():
        text = text.replace('"minecraft:block/%s' % a, '"%s:block/%s' % (NS, b))
    blockstate(name, json.loads(text))


def cube(name, texture=None, render_type=None):
    m = {"parent": "minecraft:block/cube_all", "textures": {"all": tex(texture or name)}}
    if render_type:
        m["render_type"] = render_type
    model(name, m)
    blockstate(name, {"variants": {"": {"model": "%s:block/%s" % (NS, name)}}})
    block_item(name)
    loot_self(name)


def stairs(name, texture):
    t = {"bottom": texture, "top": texture, "side": texture}
    for suffix, parent in [("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")]:
        model(name + suffix, {"parent": "minecraft:block/" + parent, "textures": t})
    variants = {}
    to_y = {"south": 0, "west": 90, "north": 180, "east": 270}
    clockwise = {"north": "east", "east": "south", "south": "west", "west": "north"}
    for facing in ("east", "north", "south", "west"):
        for half in ("bottom", "top"):
            for shape in ("inner_left", "inner_right", "outer_left", "outer_right", "straight"):
                y = to_y[clockwise[facing]]
                if shape in ("inner_left", "outer_left"):
                    y += 270
                if shape != "straight" and half == "top":
                    y += 90
                y %= 360
                m = name + ("" if shape == "straight" else "_inner" if shape.startswith("inner") else "_outer")
                v = {"model": "%s:block/%s" % (NS, m)}
                if half == "top":
                    v["x"] = 180
                if y:
                    v["y"] = y
                if y or half == "top":
                    v["uvlock"] = True
                variants["facing=%s,half=%s,shape=%s" % (facing, half, shape)] = v
    blockstate(name, {"variants": variants})
    block_item(name)
    loot_self(name)
    tag("blocks/minecraft/stairs", me(name))
    tag("items/minecraft/stairs", me(name))


def slab(name, texture, full_model):
    t = {"bottom": texture, "top": texture, "side": texture}
    model(name, {"parent": "minecraft:block/slab", "textures": t})
    model(name + "_top", {"parent": "minecraft:block/slab_top", "textures": t})
    blockstate(name, {"variants": {
        "type=bottom": {"model": "%s:block/%s" % (NS, name)},
        "type=top": {"model": "%s:block/%s_top" % (NS, name)},
        "type=double": {"model": "%s:block/%s" % (NS, full_model)}}})
    block_item(name)
    loot_slab(name)
    tag("blocks/minecraft/slabs", me(name))
    tag("items/minecraft/slabs", me(name))


def wall(name, texture):
    for suffix, parent in [("_post", "template_wall_post"), ("_side", "template_wall_side"), ("_side_tall", "template_wall_side_tall")]:
        model(name + suffix, {"parent": "minecraft:block/" + parent, "textures": {"wall": texture}})
    model(name + "_inventory", {"parent": "minecraft:block/wall_inventory", "textures": {"wall": texture}})
    copy_blockstate("cobblestone_wall", name, {"cobblestone_wall_post": name + "_post", "cobblestone_wall_side_tall": name + "_side_tall",
                                               "cobblestone_wall_side": name + "_side"})
    block_item(name, name + "_inventory")
    loot_self(name)
    tag("blocks/minecraft/walls", me(name))
    tag("items/minecraft/walls", me(name))


HW_UV = {"brass": [1, 1, 3, 3], "iron": [9, 1, 11, 3]}


def proud(face_x, a, b):
    """x range from a to b pixels out of a door face at x = 0 (outward is -x) or x = 3 (outward is +x)."""
    return (-b, -a) if face_x == 0 else (3 + a, 3 + b)


def hw_box(face_x, a, b, y1, y2, z1, z2, metal):
    x1, x2 = proud(face_x, a, b)
    return box((x1, y1, z1), (x2, y2, z2), "#hw", cull=False, uvs={d: HW_UV[metal] for d in ("down", "up", "north", "south", "west", "east")})


def knob(face_x, ky, kz):
    return [hw_box(face_x, 0, 0.4, ky - 1, ky + 1, kz - 1, kz + 1, "brass"),
            hw_box(face_x, 0.4, 1.0, ky - 0.5, ky + 0.5, kz - 0.5, kz + 0.5, "brass"),
            hw_box(face_x, 1.0, 2.2, ky - 0.8, ky + 0.8, kz - 0.8, kz + 0.8, "brass")]


def knocker(face_x, ky):
    """A hanging iron ring knocker centred across the door, mount at height ky."""
    return [hw_box(face_x, 0, 0.8, ky, ky + 1.5, 7, 9, "iron"),
            hw_box(face_x, 0, 0.5, ky - 0.6, ky, 7.6, 8.4, "iron"),
            hw_box(face_x, 0.15, 0.65, ky - 1.2, ky - 0.6, 6.25, 9.75, "iron"),
            hw_box(face_x, 0.15, 0.65, ky - 4.5, ky - 3.9, 6.25, 9.75, "iron"),
            hw_box(face_x, 0.15, 0.65, ky - 3.9, ky - 1.2, 6.25, 6.85, "iron"),
            hw_box(face_x, 0.15, 0.65, ky - 3.9, ky - 1.2, 9.15, 9.75, "iron")]


def door(name, recipe, knocker_half="top", knocker_y=7):
    """Vanilla door geometry plus a brass knob on both faces and an iron knocker on the outside.

    In every door model the slab is x 0..3. The outside (the face whoever placed the door looked at) is x = 0 in
    the closed models and x = 3 in the open ones; the knob sits away from the hinge: z 13 for left / right_open,
    z 3 for left_open / right.
    """
    t = {"particle": tex(name + "_bottom"), "bottom": tex(name + "_bottom"), "top": tex(name + "_top"), "hw": tex("hardware")}
    renames = {}
    for half in ("bottom", "top"):
        for side in ("left", "right"):
            for op in ("", "_open"):
                part = "%s_%s%s" % (half, side, op)
                with open(os.path.join(VANILLA, "models", "block", "door_" + part + ".json")) as f:
                    base = json.load(f)
                els = base["elements"]
                outside = 3 if op else 0
                kz = 13 if (side == "left") != bool(op) else 3
                if half == "bottom":
                    els = els + knob(0, 14, kz) + knob(3, 14, kz)
                if half == knocker_half:
                    els = els + knocker(outside, knocker_y)
                model("%s_%s" % (name, part), {"ambientocclusion": False, "textures": t, "elements": els,
                                               "render_type": "minecraft:cutout"})
                renames["oak_door_" + part] = "%s_%s" % (name, part)
    # longest names first so "_open" variants are not half-replaced
    copy_blockstate("oak_door", name, dict(sorted(renames.items(), key=lambda kv: -len(kv[0]))))
    flat_item(name)
    write(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
        "type": "minecraft:block", "random_sequence": "%s:blocks/%s" % (NS, name),
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}], "entries": [{
            "type": "minecraft:item", "name": me(name), "conditions": [{"condition": "minecraft:block_state_property",
                                                                        "block": me(name), "properties": {"half": "lower"}}]}]}]})
    tag("blocks/minecraft/wooden_doors", me(name))
    tag("items/minecraft/wooden_doors", me(name))
    shaped(name, *recipe)


def trapdoor(name, recipe):
    for part in ("bottom", "top", "open"):
        model("%s_%s" % (name, part), {"parent": "minecraft:block/template_orientable_trapdoor_" + part,
                                       "textures": {"texture": tex(name)}, "render_type": "minecraft:cutout"})
    copy_blockstate("oak_trapdoor", name, {"oak_trapdoor_bottom": name + "_bottom", "oak_trapdoor_top": name + "_top",
                                           "oak_trapdoor_open": name + "_open"})
    block_item(name, name + "_bottom")
    loot_self(name)
    tag("blocks/minecraft/wooden_trapdoors", me(name))
    tag("items/minecraft/wooden_trapdoors", me(name))
    shaped(name, *recipe)


def pane(name, pane_tex, edge_tex):
    t = {"pane": pane_tex, "edge": edge_tex}
    for part in ("post", "side", "side_alt", "noside", "noside_alt"):
        model("%s_%s" % (name, part), {"parent": "minecraft:block/template_glass_pane_" + part, "textures": t,
                                       "render_type": "minecraft:translucent"})
    copy_blockstate("glass_pane", name, dict(sorted({"glass_pane_" + p: "%s_%s" % (name, p) for p in
                                                     ("post", "side", "side_alt", "noside", "noside_alt")}.items(), key=lambda kv: -len(kv[0]))))
    flat_item(name, pane_tex)
    loot_self(name, [{"condition": "minecraft:match_tool", "predicate": {"enchantments": [
        {"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}}])


# ---------------------------------------------------------------------------------------------------- furniture

def table(wood):
    name = wood + "_table"
    t = {"particle": mc(wood + "_planks"), "top": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood)}
    els = [box((0, 13, 0), (16, 16, 16), "#top")]
    for x, z in [(1, 1), (13, 1), (1, 13), (13, 13)]:
        els.append(box((x, 0, z), (x + 2, 13, z + 2), "#leg"))
    els += [box((3, 11, 1.5), (13, 13, 2.5), "#leg"), box((3, 11, 13.5), (13, 13, 14.5), "#leg"),
            box((1.5, 11, 3), (2.5, 13, 13), "#leg"), box((13.5, 11, 3), (14.5, 13, 13), "#leg")]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "L L", "L L"], {"S": "minecraft:%s_slab" % wood, "L": "minecraft:stripped_%s_log" % wood}, 2)


CUSHION = {"oak": "red_wool", "spruce": "green_wool", "birch": "yellow_wool", "dark_oak": "blue_wool"}


def chair(wood):
    name = wood + "_chair"
    t = {"particle": mc(wood + "_planks"), "seat": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood), "cushion": mc(CUSHION[wood])}
    els = []
    for x, z in [(1, 1), (12.5, 1), (1, 12.5), (12.5, 12.5)]:
        els.append(box((x, 0, z), (x + 2.5, 8, z + 2.5), "#leg"))
    els += [box((3.5, 3, 1.5), (12.5, 4, 2.5), "#leg"), box((1.5, 3, 3.5), (2.5, 4, 12.5), "#leg"), box((13.5, 3, 3.5), (14.5, 4, 12.5), "#leg"),
            box((1, 8, 1), (15, 10.5, 15), "#seat"),
            box((2, 10.5, 2), (14, 12, 12.5), "#cushion"),
            box((1, 10.5, 12.5), (3.5, 28, 15), "#leg"), box((12.5, 10.5, 12.5), (15, 28, 15), "#leg"),
            box((1.25, 28, 12.75), (3.25, 29, 14.75), "#leg"), box((12.75, 28, 12.75), (14.75, 29, 14.75), "#leg"),
            box((3.5, 24.5, 13), (12.5, 27.5, 14.5), "#seat"), box((3.5, 17, 13), (12.5, 18.5, 14.5), "#seat")]
    for x in (5.25, 7.375, 9.5):
        els.append(box((x, 18.5, 13.25), (x + 1.25, 24.5, 14.25), "#seat"))
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["P  ", "PWP", "L L"], {"P": "minecraft:%s_planks" % wood, "W": "minecraft:" + CUSHION[wood],
                                         "L": "minecraft:stripped_%s_log" % wood}, 2)


def rocking_chair(wood):
    name = wood + "_rocking_chair"
    t = {"particle": mc(wood + "_planks"), "seat": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood), "cushion": mc(CUSHION[wood])}
    els = []
    for x in (2, 12.5):
        els += [box((x, 0, 3), (x + 1.5, 1.5, 13), "#leg"), box((x, 0.75, 0.5), (x + 1.5, 2.25, 3), "#leg"),
                box((x, 1.5, -1), (x + 1.5, 3, 0.5), "#leg"), box((x, 0.75, 13), (x + 1.5, 2.25, 15.5), "#leg"),
                box((x, 1.5, 15.5), (x + 1.5, 3, 17), "#leg")]
        for z in (2.5, 12):
            els.append(box((x, 1.5, z), (x + 1.5, 8, z + 1.5), "#leg"))
        els += [box((x, 10, 12.5), (x + 1.5, 27, 14.5), "#leg"),
                box((x - 0.5, 14, 3), (x + 2, 15.5, 13), "#seat"), box((x + 0.25, 10, 3.5), (x + 1.25, 14, 4.5), "#leg")]
    els += [box((1.5, 8, 1.5), (14.5, 10, 14.5), "#seat"), box((2.5, 10, 2.5), (13.5, 11, 12.5), "#cushion"),
            box((3.5, 24, 12.75), (12.5, 26.5, 14.5), "#seat")]
    for x in (5, 7, 9, 11):
        els.append(box((x - 0.5, 11, 13.25), (x + 0.5, 24, 14), "#leg"))
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["P  ", "PWP", "LSL"], {"P": "minecraft:%s_planks" % wood, "W": "minecraft:" + CUSHION[wood],
                                         "L": "minecraft:stripped_%s_log" % wood, "S": "minecraft:stick"})


def round_table(wood):
    name = wood + "_round_table"
    t = {"particle": mc(wood + "_planks"), "top": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood)}
    els = [box((2, 13, 0), (14, 16, 16), "#top"), box((0, 13, 2), (16, 16, 14), "#top"), box((1, 13, 1), (15, 16, 15), "#top"),
           box((6, 0, 6), (10, 13, 10), "#leg"), box((2, 0, 6.5), (14, 2, 9.5), "#leg"), box((6.5, 0, 2), (9.5, 2, 14), "#leg"),
           box((5, 11, 5), (11, 13, 11), "#leg")]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", " L ", " S "], {"S": "minecraft:%s_slab" % wood, "L": "minecraft:stripped_%s_log" % wood})


def coffee_table(wood):
    name = wood + "_coffee_table"
    t = {"particle": mc(wood + "_planks"), "top": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood)}
    els = [box((0, 7, 1), (16, 9, 15), "#top"), box((2, 2, 3), (14, 3, 13), "#top")]
    for x, z in [(1, 2), (13, 2), (1, 12), (13, 12)]:
        els.append(box((x, 0, z), (x + 2, 7, z + 2), "#leg"))
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "S S"], {"S": "minecraft:%s_slab" % wood}, 2)


def writing_desk(wood):
    name = wood + "_writing_desk"
    front = tex(wood + "_desk_front")
    t = {"particle": mc(wood + "_planks"), "top": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood), "front": front,
         "books": tex("books"), "hw": tex("hardware"), "wax": tex("sconce")}
    drawer = {"down": "#top", "up": "#top", "north": "#front", "south": "#top", "west": "#top", "east": "#top"}
    els = [box((0, 13, 0), (16, 16, 16), "#top"),
           box((9, 0, 1), (15, 13, 15), drawer, uvs={"north": [1, 3, 7, 16]}),
           box((1, 0, 1), (3, 13, 3), "#leg"), box((1, 0, 13), (3, 13, 15), "#leg"),
           box((3, 4, 14), (9, 13, 15), "#top"),
           box((2, 16, 9), (6.5, 17.5, 14), "#books", uvs={d: [0, 1, 4, 3] for d in ("down", "up", "north", "south", "west", "east")}),
           box((2.5, 17.5, 9.5), (6, 18.5, 13), "#books", uvs={d: [6, 9, 10, 11] for d in ("down", "up", "north", "south", "west", "east")}),
           box((11, 16, 10), (12.5, 17.5, 11.5), "#hw", uvs={d: [9, 9, 11, 11] for d in ("down", "up", "north", "south", "west", "east")}),
           box((12, 16, 4), (13, 18.5, 5), "#wax", uvs={d: [9, 1, 10, 4] for d in ("down", "up", "north", "south", "west", "east")})]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "LBC"], {"S": "minecraft:%s_slab" % wood, "L": "minecraft:stripped_%s_log" % wood, "B": "minecraft:book",
                                  "C": "minecraft:chest"})


def storage_cube(name, front, side, top, recipe):
    model(name, {"parent": "minecraft:block/orientable", "textures": {"front": front, "side": side, "top": top}})
    blockstate(name, {"variants": facing_variants("%s:block/%s" % (NS, name))})
    block_item(name)
    loot_self(name)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, *recipe)


ALL_FACES = ("down", "up", "north", "south", "west", "east")


def food_block(name, textures, servings, elements_for, keeps_when_empty, empty_drop=None, render_type=None):
    """A FoodBlock: one model per servings eaten (bites), item = the full one. Drops itself only while untouched."""
    variants = {}
    last = servings if keeps_when_empty else servings - 1
    for bites in range(5):
        b = min(bites, last)
        model_name = "%s_bites%d" % (name, b)
        if bites == b:
            element_model(model_name, textures, elements_for(b), render_type)
        for f, r in FACINGS.items():
            v = {"model": me("block/" + model_name)}
            if r:
                v["y"] = r
            variants["facing=%s,bites=%d" % (f, bites)] = v
    blockstate(name, {"variants": variants})
    block_item(name, name + "_bites0")
    entries = [{"type": "minecraft:item", "name": me(name), "conditions": [
        {"condition": "minecraft:block_state_property", "block": me(name), "properties": {"bites": "0"}}]}]
    if empty_drop:
        entries.append({"type": "minecraft:item", "name": empty_drop})
    write(os.path.join(DATA, "loot_tables", "blocks", name + ".json"), {
        "type": "minecraft:block", "random_sequence": "%s:blocks/%s" % (NS, name),
        "pools": [{"rolls": 1, "conditions": [{"condition": "minecraft:survives_explosion"}],
                   "entries": [{"type": "minecraft:alternatives", "children": entries}]}]})
    lang(name)


def quarters(bites, f, y1, y2, x0=2, x1=14, z0=2, z1=14):
    """A round-ish wheel/pie as four quarter boxes; `bites` quarters are already eaten (cut faces show #top)."""
    mx, mz = (x0 + x1) / 2, (z0 + z1) / 2
    quads = [(x0, mx, z0, mz), (mx, x1, z0, mz), (mx, x1, mz, z1), (x0, mx, mz, z1)]
    els = []
    for q, (a, b, c, d) in enumerate(quads):
        if q < bites:
            continue
        faces = dict(f)
        if a == mx:
            faces["west"] = "#top"
        if b == mx:
            faces["east"] = "#top"
        if c == mz:
            faces["north"] = "#top"
        if d == mz:
            faces["south"] = "#top"
        els.append(box((a, y1, c), (b, y2, d), faces))
    return els


def chimney_block(name, stone, recipe):
    """A chimney stack: capped on top, reaching out to whatever stands beside it (ChimneyBlock's multipart)."""
    ch_t = {"particle": stone, "stone": stone, "soot": mc("blackstone_top")}
    stack = [box((2, 0, 2), (14, 16, 14), {"down": "#stone", "up": "#soot", "north": "#stone", "south": "#stone", "west": "#stone", "east": "#stone"})]
    # the cap is a rim around the flue, so the top shows soot in the middle
    cap = [box((1, 12, 1), (15, 15, 3), "#stone"), box((1, 12, 13), (15, 15, 15), "#stone"),
           box((1, 12, 3), (3, 15, 13), "#stone"), box((13, 12, 3), (15, 15, 13), "#stone")]
    element_model(name, ch_t, stack)
    element_model(name + "_top", ch_t, stack + cap)
    element_model(name + "_side", ch_t, [box((2, 0, 0), (14, 16, 2), "#stone")])
    element_model(name + "_side_top", ch_t, [box((2, 0, 0), (14, 12, 2), "#stone"), box((1, 12, 0), (15, 15, 1), "#stone")])
    parts = [{"when": {"top": "false"}, "apply": {"model": me("block/" + name)}},
             {"when": {"top": "true"}, "apply": {"model": me("block/%s_top" % name)}}]
    for f, r in FACINGS.items():
        for top, m in (("false", name + "_side"), ("true", name + "_side_top")):
            a = {"model": me("block/" + m)}
            if r:
                a["y"] = r
            parts.append({"when": {f: "true", "top": top}, "apply": a})
    blockstate(name, {"multipart": parts})
    block_item(name, name + "_top")
    loot_self(name)
    lang(name)
    tag("blocks/mineable/pickaxe", me(name))
    shaped(name, *recipe)


def nightstand(wood):
    name = wood + "_nightstand"
    body = {"down": "#side", "up": "#side", "north": "#front", "south": "#side", "west": "#side", "east": "#side"}
    simple_facing(name, {"particle": mc(wood + "_planks"), "side": mc(wood + "_planks"), "front": tex(wood + "_nightstand_front")}, [
        box((1, 0, 1), (15, 14, 15), body, uvs={"north": [1, 2, 15, 16]}),
        box((0.5, 14, 0.5), (15.5, 15, 15.5), "#side")])
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "PCP"], {"S": "minecraft:%s_slab" % wood, "P": "minecraft:%s_planks" % wood, "C": "minecraft:chest"})


def bookshelf(wood):
    name = wood + "_bookshelf"
    t = {"particle": mc(wood + "_planks"), "wood": mc(wood + "_planks"), "books": tex("books")}
    lower = {d: [0, 0, 16, 8] for d in ("north", "south")}
    upper = {d: [0, 8, 16, 16] for d in ("north", "south")}
    for d in ("down", "up", "west", "east"):
        lower[d] = [0, 6, 16, 7]
        upper[d] = [0, 14, 16, 15]
    els = [box((0, 0, 0), (1.5, 16, 16), "#wood"), box((14.5, 0, 0), (16, 16, 16), "#wood"),
           box((1.5, 14.5, 0), (14.5, 16, 16), "#wood"), box((1.5, 0, 0), (14.5, 1.5, 16), "#wood"),
           box((1.5, 1.5, 15), (14.5, 14.5, 16), "#wood"), box((1.5, 7, 0.5), (14.5, 8.5, 15), "#wood"),
           box((1.5, 1.5, 3), (12.5, 6.5, 15), "#books", uvs=lower), box((12.5, 1.5, 4), (14.5, 5.5, 15), "#books", uvs=lower),
           box((3, 8.5, 3), (14.5, 13.5, 15), "#books", uvs=upper), box((1.5, 8.5, 4), (3, 12, 15), "#books", uvs=upper)]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "BBB", "SSS"], {"S": "minecraft:%s_slab" % wood, "B": "minecraft:book"})


def wall_shelf(wood):
    name = wood + "_wall_shelf"
    t = {"particle": mc(wood + "_planks"), "wood": mc(wood + "_planks"), "jar": tex("pantry_jar"), "pot": mc("terracotta"),
         "books": tex("books")}
    jar_uv = {d: [2, 0, 6, 6] for d in ("north", "south", "west", "east")}
    jar_uv.update({"up": [6, 0, 9, 3], "down": [6, 0, 9, 3]})
    els = [box((0, 8, 9), (16, 9.5, 16), "#wood"),
           box((2, 4, 14), (3.5, 8, 16), "#wood"), box((12.5, 4, 14), (14, 8, 16), "#wood"),
           box((2, 6.5, 12), (3.5, 8, 14), "#wood"), box((12.5, 6.5, 12), (14, 8, 14), "#wood"),
           box((2.5, 9.5, 11), (5.5, 13.5, 14), "#jar", uvs=jar_uv), box((2.25, 13.5, 10.75), (5.75, 14, 14.25), "#wood"),
           box((7, 9.5, 11), (10, 12, 14), "#pot"), box((7.5, 12, 11.5), (9.5, 13, 13.5), "#pot"),
           box((11, 9.5, 10.5), (14.5, 11, 14.5), "#books", uvs={d: [0, 2, 4, 4] for d in ("down", "up", "north", "south", "west", "east")}),
           box((11.5, 11, 11), (14, 12, 14), "#books", uvs={d: [8, 10, 12, 12] for d in ("down", "up", "north", "south", "west", "east")})]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "T T"], {"S": "minecraft:%s_slab" % wood, "T": "minecraft:stick"}, 2)


def stool(wood):
    name = wood + "_stool"
    t = {"particle": mc(wood + "_planks"), "seat": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood), "cushion": mc(CUSHION[wood])}
    els = [box((3, 8, 3), (13, 10, 13), "#seat"), box((3.5, 10, 3.5), (12.5, 11, 12.5), "#cushion")]
    for x, z in [(3.5, 3.5), (10.5, 3.5), (3.5, 10.5), (10.5, 10.5)]:
        els.append(box((x, 0, z), (x + 2, 8, z + 2), "#leg"))
    els += [box((5.5, 3, 4), (10.5, 4, 5), "#leg"), box((5.5, 3, 11), (10.5, 4, 12), "#leg")]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SWS", "L L"], {"S": "minecraft:%s_slab" % wood, "W": "minecraft:" + CUSHION[wood], "L": "minecraft:stick"}, 2)


def bench(wood):
    name = wood + "_bench"
    t = {"particle": mc(wood + "_planks"), "seat": mc(wood + "_planks"), "leg": mc("stripped_%s_log" % wood)}
    els = [box((0, 7, 3), (16, 9, 13), "#seat"), box((1, 0, 4), (3, 7, 12), "#leg"), box((13, 0, 4), (15, 7, 12), "#leg"),
           box((3, 2, 7), (13, 4, 9), "#leg")]
    simple_facing(name, t, els)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["SSS", "L L"], {"S": "minecraft:%s_slab" % wood, "L": "minecraft:stripped_%s_log" % wood}, 2)


def armchair(color):
    name = color + "_armchair"
    t = {"particle": mc(color + "_wool"), "fabric": mc(color + "_wool"), "foot": mc("dark_oak_planks")}
    els = [box((x, 0, z), (x + 2, 2, z + 2), "#foot") for x, z in [(1, 1), (13, 1), (1, 13), (13, 13)]]
    els += [box((0, 2, 0), (16, 8, 16), "#fabric"),
            box((2.5, 8, 0.5), (13.5, 10.5, 12.5), "#fabric"),
            box((0, 8, 12.5), (16, 26, 16), "#fabric"),
            box((0.5, 26, 13), (15.5, 27.5, 15.5), "#fabric"),
            box((0, 8, 0), (2.5, 15, 12.5), "#fabric"), box((13.5, 8, 0), (16, 15, 12.5), "#fabric"),
            box((-0.5, 15, -0.5), (3, 16.5, 12.5), "#fabric"), box((13, 15, -0.5), (16.5, 16.5, 12.5), "#fabric")]
    simple_facing(name, t, els)
    lang(name)
    shaped(name, ["W  ", "WWW", "P P"], {"W": "minecraft:%s_wool" % color, "P": "minecraft:dark_oak_planks"})


def sofa(color):
    """Four models by which ends keep their arms; arms on the model's -x side for LEFT, +x for RIGHT."""
    name = color + "_sofa"
    t = {"particle": mc(color + "_wool"), "fabric": mc(color + "_wool"), "foot": mc("dark_oak_planks")}

    def arm(x0):
        return [box((x0, 8, 1), (x0 + 2.5, 14.5, 12.5), "#fabric"), box((x0 - 0.25, 14.5, 0.75), (x0 + 2.75, 16, 12.5), "#fabric")]

    variants = {}
    for part, minus_arm, plus_arm in [("single", True, True), ("left", True, False), ("middle", False, False), ("right", False, True)]:
        c0 = 2.5 if minus_arm else 0
        c1 = 13.5 if plus_arm else 16
        els = [box((0, 2, 1), (16, 8, 16), "#fabric"), box((c0, 8, 1.5), (c1, 10.5, 12.5), "#fabric"),
               box((0, 8, 12.5), (16, 22, 16), "#fabric"), box((0, 22, 13), (16, 23.5, 15.5), "#fabric")]
        if minus_arm:
            els += arm(0) + [box((1, 0, 2), (3, 2, 4), "#foot"), box((1, 0, 13), (3, 2, 15), "#foot")]
        if plus_arm:
            els += arm(13.5) + [box((13, 0, 2), (15, 2, 4), "#foot"), box((13, 0, 13), (15, 2, 15), "#foot")]
        element_model("%s_%s" % (name, part), t, els)
        for f, r in FACINGS.items():
            v = {"model": me("block/%s_%s" % (name, part))}
            if r:
                v["y"] = r
            variants["facing=%s,part=%s" % (f, part)] = v
    blockstate(name, {"variants": variants})
    block_item(name, name + "_single")
    loot_self(name)
    lang(name)
    shaped(name, ["WWW", "WWW", "P P"], {"W": "minecraft:%s_wool" % color, "P": "minecraft:dark_oak_planks"}, 2)


def footstool(color):
    name = color + "_footstool"
    t = {"particle": mc(color + "_wool"), "fabric": mc(color + "_wool"), "foot": mc("dark_oak_planks")}
    els = [box((2, 3, 2), (14, 8, 14), "#fabric"), box((2.5, 8, 2.5), (13.5, 8.5, 13.5), "#fabric")]
    for x, z in [(2.5, 2.5), (11.5, 2.5), (2.5, 11.5), (11.5, 11.5)]:
        els.append(box((x, 0, z), (x + 2, 3, z + 2), "#foot"))
    simple_facing(name, t, els)
    lang(name)
    shaped(name, ["WW", "PP"], {"W": "minecraft:%s_wool" % color, "P": "minecraft:dark_oak_planks"}, 2)


def cupboard(wood):
    name = wood + "_cupboard"
    model(name, {"parent": "minecraft:block/orientable", "textures": {
        "front": tex(name + "_front"), "side": mc(wood + "_planks"), "top": mc(wood + "_planks")}})
    blockstate(name, {"variants": facing_variants("%s:block/%s" % (NS, name))})
    block_item(name)
    loot_self(name)
    lang(name)
    tag("blocks/mineable/axe", me(name))
    shaped(name, ["PPP", "D D", "PPP"], {"P": "minecraft:%s_planks" % wood, "D": "minecraft:%s_trapdoor" % wood})


# ---------------------------------------------------------------------------------------------------- main

def main():
    for d in ("blockstates", "models"):
        shutil.rmtree(os.path.join(ASSETS, d), ignore_errors=True)
    for d in (os.path.join("loot_tables", "blocks"), "recipes"):
        shutil.rmtree(os.path.join(DATA, d), ignore_errors=True)
    shutil.rmtree(os.path.join(RES, "data", "minecraft", "tags"), ignore_errors=True)
    shutil.rmtree(os.path.join(RES, "data", "forge", "tags"), ignore_errors=True)

    # ---- hobbit doors ----
    fs = tex("fieldstone")
    daub = tex("wattle_and_daub")
    doors = [
        ("green_hobbit_door", "round", mc("stripped_oak_log"), fs, "Green Hobbit Door", "oak", "minecraft:green_dye"),
        ("red_hobbit_door", "round", mc("stripped_oak_log"), fs, "Red Hobbit Door", "oak", "minecraft:red_dye"),
        ("blue_hobbit_door", "round", mc("stripped_oak_log"), fs, "Blue Hobbit Door", "oak", "minecraft:blue_dye"),
        ("yellow_hobbit_door", "round", mc("stripped_oak_log"), fs, "Yellow Hobbit Door", "oak", "minecraft:yellow_dye"),
        ("oak_hobbit_door", "round", mc("stripped_oak_log"), fs, "Oak Hobbit Door", "oak", "minecraft:iron_ingot"),
        ("spruce_octagonal_door", "octagon", mc("stripped_spruce_log"), daub, "Spruce Octagonal Door", "spruce", "minecraft:iron_ingot"),
        ("dark_oak_octagonal_door", "octagon", mc("stripped_dark_oak_log"), daub, "Dark Oak Octagonal Door", "dark_oak", "minecraft:iron_ingot"),
        ("green_octagonal_door", "octagon", mc("stripped_spruce_log"), daub, "Green Octagonal Door", "spruce", "minecraft:green_dye"),
    ]
    for name, shape, ring, fill, label, wood, mid in doors:
        if shape == "round":
            recipe = (["PPP", "PDP", "SGS"], {"P": "minecraft:%s_planks" % wood, "D": mid, "G": "minecraft:gold_nugget",
                                              "S": "minecraft:stripped_%s_log" % wood})
        else:
            recipe = ([" P ", "PDP", "SGS"], {"P": "minecraft:%s_planks" % wood, "D": mid, "G": "minecraft:gold_nugget",
                                              "S": "minecraft:stripped_%s_log" % wood})
        hobbit_door(name, shape, ring, fill, recipe)
        lang(name, label)
    write(os.path.join(RES, "assets", "minecraft", "atlases", "blocks.json"),
          {"sources": [{"type": "directory", "source": "door_leaf", "prefix": "door_leaf/"}]})

    # ---- cottage doors ----
    # the cottage door's top half is mostly window, so its knocker hangs on the bottom half
    door("cottage_door", (["PP", "GG", "PP"], {"P": "minecraft:oak_planks", "G": "minecraft:glass_pane"}, 3), "bottom", 11)
    door("rustic_door", (["PP", "PP", "PI"], {"P": "minecraft:spruce_planks", "I": "minecraft:iron_nugget"}, 3))
    door("studded_door", (["PI", "PP", "PI"], {"P": "minecraft:dark_oak_planks", "I": "minecraft:iron_ingot"}, 3))
    trapdoor("cottage_shutter", (["PSP", "PSP"], {"P": "minecraft:oak_planks", "S": "minecraft:green_dye"}, 2))
    for n in ("cottage_door", "rustic_door", "studded_door", "cottage_shutter"):
        lang(n)
        tag("blocks/mineable/axe", me(n))

    # ---- windows ----
    window("round_window", "round", mc("stripped_oak_log"), mc("oak_planks"))
    window("octagonal_window", "octagon", mc("stripped_spruce_log"), mc("spruce_planks"))
    shaped("round_window", [" P ", "PGP", " P "], {"P": "minecraft:oak_planks", "G": "minecraft:glass_pane"}, 2)
    shaped("octagonal_window", [" P ", "PGP", " P "], {"P": "minecraft:spruce_planks", "G": "minecraft:glass_pane"}, 2)
    cube("leaded_glass", render_type="minecraft:translucent")
    lang("leaded_glass")
    pane("leaded_glass_pane", tex("leaded_glass"), tex("leaded_glass_pane_top"))
    lang("leaded_glass_pane")
    shaped("leaded_glass", ["IGI", "GIG", "IGI"], {"I": "minecraft:iron_nugget", "G": "minecraft:glass"}, 4)
    shaped("leaded_glass_pane", ["GGG", "GGG"], {"G": me("leaded_glass")}, 16)
    for n in ("leaded_glass", "leaded_glass_pane"):
        tag("blocks/forge/glass" if n == "leaded_glass" else "blocks/forge/glass_panes", me(n))

    # ---- thatch ----
    cube("thatch")
    stairs("thatch_stairs", tex("thatch"))
    slab("thatch_slab", tex("thatch"), "thatch")
    for n in ("thatch", "thatch_stairs", "thatch_slab"):
        lang(n)
        tag("blocks/mineable/hoe", me(n))
    shaped("thatch", ["WW", "WW"], {"W": "minecraft:wheat"})
    shaped("thatch_stairs", ["T  ", "TT ", "TTT"], {"T": me("thatch")}, 4)
    shaped("thatch_slab", ["TTT"], {"T": me("thatch")}, 6)

    # ---- timber framing ----
    cube("wattle_and_daub")
    lang("wattle_and_daub", "Wattle and Daub")
    shaped("wattle_and_daub", ["SC", "CS"], {"S": "minecraft:stick", "C": "minecraft:clay_ball"}, 4)
    frames = ["timber_frame", "timber_frame_cross", "timber_frame_upright", "timber_frame_beam", "timber_frame_brace_left",
              "timber_frame_brace_right"]
    # A border timber lies along each edge of each face; the edge is drawn only while no frame block sits beyond it.
    # (face, texture edge) -> the neighbour direction that hides it. Texture left/right follow vanilla's face uvs.
    edges = {"north": {"top": "up", "bottom": "down", "left": "east", "right": "west"},
             "south": {"top": "up", "bottom": "down", "left": "west", "right": "east"},
             "west": {"top": "up", "bottom": "down", "left": "north", "right": "south"},
             "east": {"top": "up", "bottom": "down", "left": "south", "right": "north"},
             "up": {"top": "north", "bottom": "south", "left": "west", "right": "east"},
             "down": {"top": "south", "bottom": "north", "left": "west", "right": "east"}}
    for face, by_edge in edges.items():
        for edge in by_edge:
            model("timber_edge/%s_%s" % (face, edge), {"textures": {"particle": tex("timber_edge_" + edge), "e": tex("timber_edge_" + edge)},
                                                       "render_type": "minecraft:cutout",
                                                       "elements": [box((0, 0, 0), (16, 16, 16), "#e", faces=(face,), uvs={face: [0, 0, 16, 16]})]})
    for n in frames:
        model(n, {"parent": "minecraft:block/cube_all", "textures": {"all": tex(n)}})
        parts = [{"apply": {"model": me("block/" + n)}}]
        for face, by_edge in edges.items():
            for edge, nb in by_edge.items():
                parts.append({"when": {nb: "false"}, "apply": {"model": me("block/timber_edge/%s_%s" % (face, edge))}})
        blockstate(n, {"multipart": parts})
        model(n + "_inventory", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                 "textures": {"particle": tex(n), "all": tex(n), "t": tex("timber_edge_top"), "b": tex("timber_edge_bottom"),
                                              "l": tex("timber_edge_left"), "r": tex("timber_edge_right")},
                                 "elements": [box((0, 0, 0), (16, 16, 16), "#all", uvs={d: [0, 0, 16, 16] for d in edges})] +
                                             [box((0, 0, 0), (16, 16, 16), "#" + k, uvs={d: [0, 0, 16, 16] for d in edges}) for k in "tblr"]})
        block_item(n, n + "_inventory")
        loot_self(n)
        tag("blocks/mineable/pickaxe", me(n))
        tag("blocks/mineable/axe", me(n))
    tag("blocks/mineable/pickaxe", me("wattle_and_daub"))
    lang("timber_frame", "Timber Frame")
    lang("timber_frame_cross", "Timber Frame (Cross)")
    lang("timber_frame_upright", "Timber Frame (Upright)")
    lang("timber_frame_beam", "Timber Frame (Beam)")
    lang("timber_frame_brace_left", "Timber Frame (Left Brace)")
    lang("timber_frame_brace_right", "Timber Frame (Right Brace)")
    shaped("timber_frame", ["SSS", "SDS", "SSS"], {"S": "minecraft:stick", "D": me("wattle_and_daub")}, 1)
    # cycle the frame patterns in a crafting grid
    for a, b in zip(frames, frames[1:] + frames[:1]):
        shapeless(b, [me(a)], 1, "_from_" + a)

    # ---- fieldstone ----
    for base in ("fieldstone", "mossy_fieldstone"):
        cube(base)
        stairs(base + "_stairs", tex(base))
        slab(base + "_slab", tex(base), base)
        wall(base + "_wall", tex(base))
        for n in (base, base + "_stairs", base + "_slab", base + "_wall"):
            lang(n)
            tag("blocks/mineable/pickaxe", me(n))
        shaped(base + "_stairs", ["T  ", "TT ", "TTT"], {"T": me(base)}, 4)
        shaped(base + "_slab", ["TTT"], {"T": me(base)}, 6)
        shaped(base + "_wall", ["TTT", "TTT"], {"T": me(base)}, 6)
        stonecut(base + "_stairs", me(base))
        stonecut(base + "_slab", me(base), 2)
        stonecut(base + "_wall", me(base))
    shaped("fieldstone", ["CG", "GC"], {"C": "minecraft:cobblestone", "G": "minecraft:gravel"}, 4)
    shapeless("mossy_fieldstone", [me("fieldstone"), "minecraft:vine"], 1, "_from_vine")
    shapeless("mossy_fieldstone", [me("fieldstone"), "minecraft:moss_block"], 1, "_from_moss_block")

    # ---- roof shingles ----
    for base, stair, sl, src in [("clay_shingles", "clay_shingle_stairs", "clay_shingle_slab", "minecraft:brick"),
                                 ("slate_shingles", "slate_shingle_stairs", "slate_shingle_slab", "minecraft:cobbled_deepslate")]:
        cube(base)
        stairs(stair, tex(base))
        slab(sl, tex(base), base)
        for n in (base, stair, sl):
            lang(n)
            tag("blocks/mineable/pickaxe", me(n))
        shaped(stair, ["T  ", "TT ", "TTT"], {"T": me(base)}, 4)
        shaped(sl, ["TTT"], {"T": me(base)}, 6)
        stonecut(stair, me(base))
        stonecut(sl, me(base), 2)
    shaped("clay_shingles", ["BB", "BB"], {"B": "minecraft:brick"}, 2)
    shaped("slate_shingles", ["BB", "BB"], {"B": "minecraft:cobbled_deepslate"}, 4)

    # ---- earth ----
    model("turf", {"parent": "minecraft:block/block", "textures": {
        "particle": mc("dirt"), "bottom": mc("dirt"), "top": mc("grass_block_top"), "side": tex("turf_side"), "overlay": tex("turf_side_overlay")},
        "render_type": "minecraft:cutout_mipped",
        "elements": [box((0, 0, 0), (16, 16, 16), {"down": "#bottom", "up": "#top", "north": "#side", "south": "#side", "west": "#side", "east": "#side"}),
                     box((0, 0, 0), (16, 16, 16), {"down": None, "up": None, "north": "#overlay", "south": "#overlay", "west": "#overlay",
                                                   "east": "#overlay"}, tint=0)]})
    # only the top and the fringe are tinted
    m = json.load(open(os.path.join(ASSETS, "models", "block", "turf.json")))
    m["elements"][0]["faces"]["up"]["tintindex"] = 0
    model("turf", m)
    blockstate("turf", {"variants": {"": [{"model": me("block/turf")}, {"model": me("block/turf"), "y": 90},
                                         {"model": me("block/turf"), "y": 180}, {"model": me("block/turf"), "y": 270}]}})
    block_item("turf")
    loot_self("turf")
    lang("turf")
    tag("blocks/mineable/shovel", me("turf"))
    tag("blocks/minecraft/dirt", me("turf"))
    shapeless("turf", ["minecraft:dirt", "minecraft:grass", "minecraft:wheat_seeds"], 2)

    simple_facing("garden_path", {"particle": mc("dirt"), "top": tex("garden_path_top"), "side": mc("dirt_path_side"), "bottom": mc("dirt")},
                  [box((0, 0, 0), (16, 15, 16), {"down": "#bottom", "up": "#top", "north": "#side", "south": "#side", "west": "#side", "east": "#side"},
                       uvs={d: [0, 1, 16, 16] for d in ("north", "south", "west", "east")})])
    lang("garden_path")
    tag("blocks/mineable/shovel", me("garden_path"))
    shapeless("garden_path", ["minecraft:dirt", "minecraft:cobblestone"], 2)

    for wood in ("oak", "spruce"):
        n = wood + "_herringbone_floor"
        cube(n)
        lang(n)
        tag("blocks/mineable/axe", me(n))
        shaped(n, ["SS", "SS"], {"S": "minecraft:%s_slab" % wood}, 2)

    # ---- furniture ----
    woods = ("oak", "spruce", "birch", "dark_oak")
    for wood in woods:
        table(wood)
    for wood in woods:
        round_table(wood)
    for wood in woods:
        coffee_table(wood)
    for wood in woods:
        writing_desk(wood)
    for wood in woods:
        chair(wood)
    for wood in woods:
        rocking_chair(wood)
    for wood in woods:
        stool(wood)
    for wood in woods:
        bench(wood)
    armchair("red")
    armchair("green")
    sofa("red")
    sofa("green")
    footstool("red")
    footstool("green")
    for wood in woods:
        cupboard(wood)
    for wood in woods:
        storage_cube(wood + "_dresser", tex(wood + "_dresser_front"), mc(wood + "_planks"), mc(wood + "_planks"),
                     (["PPP", "PCP", "PPP"], {"P": "minecraft:%s_planks" % wood, "C": "minecraft:chest"}))
    for wood in woods:
        storage_cube(wood + "_kitchen_counter", tex(wood + "_counter_front"), mc(wood + "_planks"), mc("smooth_stone"),
                     (["SSS", "PCP", "PPP"], {"S": "minecraft:smooth_stone_slab", "P": "minecraft:%s_planks" % wood, "C": "minecraft:chest"}))
    for wood in woods:
        nightstand(wood)
    for wood in woods:
        bookshelf(wood)
    for wood in woods:
        wall_shelf(wood)
    storage_cube("wooden_crate", tex("crate"), tex("crate"), tex("crate_top"),
                 (["SPS", "P P", "SPS"], {"S": "minecraft:stick", "P": "minecraft:oak_planks"}))

    # ---- hearth & light ----
    hearth_t = {"particle": tex("fieldstone"), "stone": tex("fieldstone"), "mantel": mc("stripped_dark_oak_log"), "log": mc("oak_log"),
                "fire": mc("campfire_fire")}
    hearth = [box((0, 0, 0), (16, 2, 16), "#stone"), box((0, 2, 12), (16, 16, 16), "#stone"),
              box((0, 2, 0), (3, 12, 12), "#stone"), box((13, 2, 0), (16, 12, 12), "#stone"),
              box((0, 12, 0), (16, 16, 12), "#stone"),
              box((-0.5, 11, -1.5), (16.5, 12.5, 2), "#mantel"),
              box((4, 2, 5), (12, 4, 7), "#log"), box((5, 2, 8), (11, 3.5, 10), "#log")]
    fire = [box((3.5, 2.5, 8), (12.5, 11, 8), "#fire", faces=("north", "south"), cull=False,
                rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": False}, uvs={"north": [0, 0, 16, 16], "south": [0, 0, 16, 16]}),
            box((3.5, 2.5, 8), (12.5, 11, 8), "#fire", faces=("north", "south"), cull=False,
                rotation={"origin": [8, 8, 8], "axis": "y", "angle": -45, "rescale": False}, uvs={"north": [0, 0, 16, 16], "south": [0, 0, 16, 16]})]
    element_model("cottage_hearth", hearth_t, hearth + fire, render_type="minecraft:cutout")
    element_model("cottage_hearth_unlit", hearth_t, hearth)
    variants = {}
    for f, r in FACINGS.items():
        for lit in ("true", "false"):
            v = {"model": me("block/cottage_hearth" + ("" if lit == "true" else "_unlit"))}
            if r:
                v["y"] = r
            variants["facing=%s,lit=%s" % (f, lit)] = v
    blockstate("cottage_hearth", {"variants": variants})
    block_item("cottage_hearth")
    loot_self("cottage_hearth")
    lang("cottage_hearth")
    tag("blocks/mineable/pickaxe", me("cottage_hearth"))
    shaped("cottage_hearth", ["FFF", "FCF", "FFF"], {"F": me("fieldstone"), "C": "minecraft:campfire"})

    chimney_block("stone_chimney", tex("fieldstone"), (["F F", "F F", "F F"], {"F": me("fieldstone")}, 3))
    chimney_block("brick_chimney", mc("bricks"), (["B B", "B B", "B B"], {"B": "minecraft:bricks"}, 3))

    # an iron candle chandelier on a chain: a ring with four candles and one in the middle
    cuv = {"iron": {d: [0, 0, 4, 4] for d in ALL_FACES}, "wax": {d: [9, 1, 11, 5] for d in ALL_FACES},
           "wick": {d: [9, 9, 10, 10] for d in ALL_FACES}}
    ch = [box((7.5, 10, 7.5), (8.5, 16, 8.5), "#s", uvs=cuv["iron"]),
          box((7, 5, 7), (9, 10, 9), "#s", uvs=cuv["iron"]),
          box((2.5, 5, 7.5), (13.5, 6, 8.5), "#s", uvs=cuv["iron"]), box((7.5, 5, 2.5), (8.5, 6, 13.5), "#s", uvs=cuv["iron"]),
          box((2, 6, 2), (14, 6.5, 3), "#s", uvs=cuv["iron"]), box((2, 6, 13), (14, 6.5, 14), "#s", uvs=cuv["iron"]),
          box((2, 6, 3), (3, 6.5, 13), "#s", uvs=cuv["iron"]), box((13, 6, 3), (14, 6.5, 13), "#s", uvs=cuv["iron"])]
    for (x, z, y0, y1) in ((3, 8, 6, 7.5), (13, 8, 6, 7.5), (8, 3, 6, 7.5), (8, 13, 6, 7.5), (8, 8, 10, 9.5)):
        if y1 < y0:
            continue
        ch.append(box((x - 0.5, y0, z - 0.5), (x + 0.5, y1, z + 0.5), "#s", uvs=cuv["wax"]))
        ch.append(box((x - 0.25, y1, z - 0.25), (x + 0.25, y1 + 0.5, z + 0.25), "#s", uvs=cuv["wick"]))
    ch.append(box((7.5, 10, 7.5), (8.5, 10, 8.5), "#s", uvs=cuv["iron"]))
    simple_facing("chandelier", {"particle": tex("sconce"), "s": tex("sconce")}, ch, render_type="minecraft:cutout")
    lang("chandelier")
    tag("blocks/mineable/pickaxe", me("chandelier"))
    shaped("chandelier", [" N ", "CIC", " C "], {"N": "minecraft:chain", "C": "minecraft:candle", "I": "minecraft:iron_ingot"})

    # a wooden garden cart heaped with pumpkins
    gc = {"particle": mc("spruce_planks"), "wood": mc("spruce_planks"), "dark": mc("stripped_dark_oak_log"),
          "pside": mc("pumpkin_side"), "ptop": mc("pumpkin_top")}
    pf = {"down": "#ptop", "up": "#ptop", "north": "#pside", "south": "#pside", "west": "#pside", "east": "#pside"}
    simple_facing("garden_cart", gc, [
        box((2, 3, 3), (14, 4, 13), "#wood"), box((2, 4, 3), (14, 7, 4), "#wood"), box((2, 4, 12), (14, 7, 13), "#wood"),
        box((2, 4, 4), (3, 7, 12), "#wood"), box((13, 4, 4), (14, 7, 12), "#wood"),
        box((1, 0, 5.5), (2, 5, 10.5), "#dark"), box((14, 0, 5.5), (15, 5, 10.5), "#dark"),
        box((1, 1, 4.5), (2, 4, 11.5), "#dark"), box((14, 1, 4.5), (15, 4, 11.5), "#dark"),
        box((4, 4, 13), (5, 5, 17), "#dark"), box((11, 4, 13), (12, 5, 17), "#dark"),
        box((3.5, 4, 4.5), (8.5, 9, 9.5), pf), box((8, 4, 6), (12.5, 8, 10.5), pf), box((5, 6.5, 8.5), (9, 10, 12), pf)])
    lang("garden_cart")
    tag("blocks/mineable/axe", me("garden_cart"))
    shaped("garden_cart", ["PPP", "S S"], {"P": "minecraft:pumpkin", "S": "minecraft:spruce_slab"})

    # cast iron stove: lit and unlit (the door window glows)
    for lit in (True, False):
        body = {"down": "#side", "up": "#top", "north": "#front", "south": "#side", "west": "#side", "east": "#side"}
        els = [box((x, 0, z), (x + 1.5, 2, z + 1.5), "#side") for x, z in [(2.5, 2.5), (12, 2.5), (2.5, 12), (12, 12)]]
        els += [box((2, 2, 2), (14, 13, 14), body, uvs={"north": [2, 2, 14, 13], "south": [2, 3, 14, 14], "west": [2, 3, 14, 14],
                                                        "east": [2, 3, 14, 14]}),
                box((1.5, 12.5, 1.5), (14.5, 13.5, 14.5), "#side"),
                box((6.5, 13.5, 6.5), (9.5, 16, 9.5), "#side")]
        element_model("iron_stove" + ("" if lit else "_unlit"), {"particle": tex("stove_side"), "side": tex("stove_side"), "top": tex("stove_top"),
                                                               "front": tex("stove_front_lit" if lit else "stove_front")}, els)
    variants = {}
    for f, r in FACINGS.items():
        for lit in ("true", "false"):
            v = {"model": me("block/iron_stove" + ("" if lit == "true" else "_unlit"))}
            if r:
                v["y"] = r
            variants["facing=%s,lit=%s" % (f, lit)] = v
    blockstate("iron_stove", {"variants": variants})
    block_item("iron_stove")
    loot_self("iron_stove")
    lang("iron_stove")
    tag("blocks/mineable/pickaxe", me("iron_stove"))
    shaped("iron_stove", ["III", "IFI", "I I"], {"I": "minecraft:iron_ingot", "F": "minecraft:furnace"})

    sc = {"particle": tex("sconce"), "s": tex("sconce")}
    iron_uv = {d: [0, 0, 4, 4] for d in ("down", "up", "north", "south", "west", "east")}
    wax_uv = {d: [9, 1, 11, 5] for d in ("down", "up", "north", "south", "west", "east")}
    wick_uv = {d: [9, 9, 10, 10] for d in ("down", "up", "north", "south", "west", "east")}
    simple_facing("iron_sconce", sc, [
        box((6, 4, 15), (10, 10, 16), "#s", uvs=iron_uv),
        box((7.5, 5, 11), (8.5, 6, 15), "#s", uvs=iron_uv),
        box((7.5, 6, 11), (8.5, 7, 12), "#s", uvs=iron_uv),
        box((6, 7, 9), (10, 8, 13), "#s", uvs=iron_uv),
        box((7, 8, 10), (9, 12, 12), "#s", uvs=wax_uv),
        box((7.75, 12, 10.75), (8.25, 13, 11.25), "#s", uvs=wick_uv)], render_type="minecraft:cutout")
    lang("iron_sconce")
    tag("blocks/mineable/pickaxe", me("iron_sconce"))
    shaped("iron_sconce", ["C", "N", "I"], {"C": "minecraft:candle", "N": "minecraft:iron_nugget", "I": "minecraft:iron_ingot"}, 2)

    cuv = {"iron": {d: [0, 0, 4, 4] for d in ("down", "up", "north", "south", "west", "east")},
           "wax": {d: [9, 1, 11, 5] for d in ("down", "up", "north", "south", "west", "east")},
           "wick": {d: [9, 9, 10, 10] for d in ("down", "up", "north", "south", "west", "east")}}
    cel = [box((5.5, 0, 6.5), (10.5, 1, 9.5), "#s", uvs=cuv["iron"]), box((7.5, 1, 7.5), (8.5, 10, 8.5), "#s", uvs=cuv["iron"]),
           box((3, 8, 7.5), (13, 9, 8.5), "#s", uvs=cuv["iron"]),
           box((2.5, 9, 7), (4.5, 9.5, 9), "#s", uvs=cuv["iron"]), box((11.5, 9, 7), (13.5, 9.5, 9), "#s", uvs=cuv["iron"]),
           box((7, 10, 7), (9, 10.5, 9), "#s", uvs=cuv["iron"]),
           box((3, 9.5, 7.5), (4, 13, 8.5), "#s", uvs=cuv["wax"]), box((12, 9.5, 7.5), (13, 13, 8.5), "#s", uvs=cuv["wax"]),
           box((7.5, 10.5, 7.5), (8.5, 15, 8.5), "#s", uvs=cuv["wax"]),
           box((3.25, 13, 7.75), (3.75, 13.5, 8.25), "#s", uvs=cuv["wick"]), box((12.25, 13, 7.75), (12.75, 13.5, 8.25), "#s", uvs=cuv["wick"]),
           box((7.75, 15, 7.75), (8.25, 15.5, 8.25), "#s", uvs=cuv["wick"])]
    simple_facing("candelabra", {"particle": tex("sconce"), "s": tex("sconce")}, cel, render_type="minecraft:cutout")
    lang("candelabra")
    tag("blocks/mineable/pickaxe", me("candelabra"))
    shaped("candelabra", ["CCC", "NIN", " N "], {"C": "minecraft:candle", "N": "minecraft:iron_nugget", "I": "minecraft:iron_ingot"})

    jar_uv = {d: [0, 0, 16, 16] for d in ("north", "south", "west", "east")}
    jar_uv.update({"up": [4, 4, 12, 12], "down": [4, 4, 12, 12]})
    simple_facing("firefly_jar", {"particle": tex("firefly_jar"), "glass": tex("firefly_jar"), "lid": mc("spruce_planks")}, [
        box((5, 0, 5), (11, 8, 11), "#glass", uvs=jar_uv),
        box((4.5, 8, 4.5), (11.5, 9, 11.5), "#lid"),
        box((6, 9, 6), (10, 10, 10), "#lid")], render_type="minecraft:translucent")
    lang("firefly_jar")
    shaped("firefly_jar", [" P ", "GLG", " G "], {"P": "minecraft:spruce_planks", "G": "minecraft:glass", "L": "minecraft:glow_berries"})

    # ---- homely bits ----
    cross = {"north": [0, 0, 16, 16], "south": [0, 0, 16, 16]}
    simple_facing("dried_herbs", {"particle": tex("dried_herbs"), "h": tex("dried_herbs")}, [
        box((0.8, 0, 8), (15.2, 16, 8), "#h", faces=("north", "south"), cull=False, uvs=cross,
            rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}),
        box((0.8, 0, 8), (15.2, 16, 8), "#h", faces=("north", "south"), cull=False, uvs=cross,
            rotation={"origin": [8, 8, 8], "axis": "y", "angle": -45, "rescale": True})], render_type="minecraft:cutout", ao=False)
    lang("dried_herbs")
    shapeless("dried_herbs", ["minecraft:string", "minecraft:grass", "minecraft:fern", "#minecraft:small_flowers"], 2)

    shaped("cheese_wheel", ["MM", "MM"], {"M": "minecraft:milk_bucket"})

    shaped("bread_basket", ["BBB", "SSS"], {"B": "minecraft:bread", "S": "minecraft:sugar_cane"})

    simple_facing("teapot", {"particle": tex("teapot"), "t": tex("teapot")}, [
        box((5, 0, 5), (11, 5, 11), "#t"), box((5.5, 5, 5.5), (10.5, 5.5, 10.5), "#t"), box((6.5, 5.5, 6.5), (9.5, 6, 9.5), "#t"),
        box((7.5, 6, 7.5), (8.5, 7, 8.5), "#t"),
        box((7.5, 1, 3.5), (8.5, 2.5, 5), "#t"), box((7.5, 2, 2.5), (8.5, 4, 3.5), "#t"),
        box((7.5, 4, 11), (8.5, 5, 13), "#t"), box((7.5, 1, 12), (8.5, 4, 13), "#t"), box((7.5, 1, 11), (8.5, 2, 12), "#t")],
        render_type="minecraft:cutout")
    lang("teapot")
    shaped("teapot", ["C C", "CDC", " C "], {"C": "minecraft:clay_ball", "D": "minecraft:blue_dye"})

    flowers = ["poppy", "cornflower", "oxeye_daisy", "dandelion", "allium"]
    fbt = {"particle": mc("dark_oak_planks"), "wood": mc("dark_oak_planks"), "soil": mc("rooted_dirt")}
    fb = [box((0, 0, 9), (16, 1, 16), "#wood"), box((0, 1, 9), (16, 6, 10), "#wood"), box((0, 1, 15), (16, 6, 16), "#wood"),
          box((0, 1, 10), (1, 6, 15), "#wood"), box((15, 1, 10), (16, 6, 15), "#wood"),
          box((1, 1, 10), (15, 5, 15), {"up": "#soil"}, faces=("up",))]
    for i, (x, fl) in enumerate(zip((1, 4, 7, 10, 13), flowers)):
        fbt["f%d" % i] = mc(fl)
        for ang in (45, -45):
            fb.append(box((x - 1.5, 5, 12.5), (x + 3.5, 13, 12.5), "#f%d" % i, faces=("north", "south"), cull=False,
                          uvs={"north": [3, 3, 13, 16], "south": [3, 3, 13, 16]},
                          rotation={"origin": [x + 1, 8, 12.5], "axis": "y", "angle": ang, "rescale": False}))
    simple_facing("flower_box", fbt, fb, render_type="minecraft:cutout")
    lang("flower_box")
    shaped("flower_box", ["FFF", "PDP"], {"F": "#minecraft:small_flowers", "P": "minecraft:dark_oak_planks", "D": "minecraft:dirt"})

    shapeless("stew_pot", ["minecraft:cauldron", "minecraft:bowl", "minecraft:carrot", "minecraft:potato"])

    # keg on a cradle, lying along z with its tap at the front
    kt = {"particle": mc("barrel_side"), "side": mc("barrel_side"), "end": mc("barrel_top"), "wood": mc("spruce_planks"), "hw": tex("hardware")}
    barrel = {"down": "#side", "up": "#side", "north": "#end", "south": "#end", "west": "#side", "east": "#side"}
    keg = box((2, 2, 1), (14, 14, 15), barrel, uvs={"north": [2, 2, 14, 14], "south": [2, 2, 14, 14], "up": [2, 1, 14, 15], "down": [2, 1, 14, 15],
                                                    "west": [1, 2, 15, 14], "east": [1, 2, 15, 14]})
    keg["faces"]["west"]["rotation"] = 90
    keg["faces"]["east"]["rotation"] = 90
    simple_facing("keg", kt, [box((1, 0, 2), (15, 3, 4), "#wood"), box((1, 0, 12), (15, 3, 14), "#wood"), keg,
                              box((7, 4, 0), (9, 6, 1), "#hw", uvs={d: [9, 1, 11, 3] for d in barrel}),
                              box((7.5, 3, -1), (8.5, 6, 0), "#hw", uvs={d: [1, 1, 3, 3] for d in barrel})])
    lang("keg")
    tag("blocks/mineable/axe", me("keg"))
    shaped("keg", ["N", "B", "S"], {"N": "minecraft:iron_nugget", "B": "minecraft:barrel", "S": "minecraft:spruce_slab"})

    # firewood stacked with its ends to the front
    fw = box((0, 0, 0), (16, 16, 16), {"down": "#bark", "up": "#bark", "north": "#end", "south": "#end", "west": "#bark", "east": "#bark"})
    fw["faces"]["west"]["rotation"] = 90
    fw["faces"]["east"]["rotation"] = 90
    simple_facing("firewood_stack", {"particle": mc("oak_log"), "bark": mc("oak_log"), "end": tex("firewood_end")}, [fw])
    lang("firewood_stack")
    tag("blocks/mineable/axe", me("firewood_stack"))
    shaped("firewood_stack", ["LLL"], {"L": "#minecraft:logs_that_burn"})

    shaped("apple_basket", ["AAA", "SSS"], {"A": "minecraft:apple", "S": "minecraft:sugar_cane"})

    tk_uv = {"north": [0, 0, 4, 5], "south": [4, 0, 8, 5], "west": [8, 0, 12, 5], "east": [12, 0, 16, 5], "up": [0, 0, 4, 2], "down": [4, 14, 8, 16]}
    simple_facing("tankards", {"particle": tex("tankard"), "t": tex("tankard")}, [
        box((3, 0, 4), (7, 5, 8), "#t", uvs=tk_uv), box((7, 1, 5.5), (8, 4, 6.5), "#t", uvs={d: [0, 6, 1, 9] for d in tk_uv}),
        box((9, 0, 8), (13, 5, 12), "#t", uvs=tk_uv), box((8, 1, 9.5), (9, 4, 10.5), "#t", uvs={d: [0, 6, 1, 9] for d in tk_uv})])
    lang("tankards")
    shapeless("tankards", ["minecraft:spruce_planks", "minecraft:spruce_planks", "minecraft:iron_nugget"])

    shapeless("berry_pie", ["minecraft:sweet_berries", "minecraft:sweet_berries", "minecraft:sugar", "minecraft:egg", "minecraft:wheat"])

    lv = {"particle": mc("terracotta"), "pot": mc("terracotta"), "soil": mc("rooted_dirt"), "plant": tex("lavender")}
    cross2 = {"north": [0, 0, 16, 16], "south": [0, 0, 16, 16]}
    simple_facing("potted_lavender", lv, [
        box((4, 0, 4), (12, 6, 12), {"down": "#pot", "up": "#soil", "north": "#pot", "south": "#pot", "west": "#pot", "east": "#pot"}),
        box((3.5, 6, 3.5), (12.5, 7, 4.5), "#pot"), box((3.5, 6, 11.5), (12.5, 7, 12.5), "#pot"),
        box((3.5, 6, 4.5), (4.5, 7, 11.5), "#pot"), box((11.5, 6, 4.5), (12.5, 7, 11.5), "#pot"),
        box((1.5, 6, 8), (14.5, 16, 8), "#plant", faces=("north", "south"), cull=False, uvs=cross2,
            rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": False}),
        box((1.5, 6, 8), (14.5, 16, 8), "#plant", faces=("north", "south"), cull=False, uvs=cross2,
            rotation={"origin": [8, 8, 8], "axis": "y", "angle": -45, "rescale": False})], render_type="minecraft:cutout")
    lang("potted_lavender")
    shapeless("potted_lavender", ["minecraft:terracotta", "minecraft:lilac"])

    hp = {"particle": mc("copper_block"), "copper": mc("copper_block"), "cut": mc("cut_copper"), "hw": tex("hardware")}
    iron_uv = {d: [9, 1, 11, 3] for d in ("down", "up", "north", "south", "west", "east")}
    simple_facing("hanging_pots", hp, [
        box((1, 14, 7.5), (15, 15, 8.5), "#hw", uvs=iron_uv), box((1, 15, 7.5), (2, 16, 8.5), "#hw", uvs=iron_uv),
        box((14, 15, 7.5), (15, 16, 8.5), "#hw", uvs=iron_uv),
        box((3.75, 11, 7.75), (4.25, 14, 8.25), "#hw", uvs=iron_uv), box((11.75, 10, 7.75), (12.25, 14, 8.25), "#hw", uvs=iron_uv),
        box((3.5, 8, 7.75), (4.5, 11, 8.25), "#cut"), box((1.5, 3, 7.5), (6.5, 8, 8.5), "#copper"),
        box((9.5, 5, 6), (14.5, 9, 10), "#copper"), box((9.25, 9, 5.75), (14.75, 9.5, 10.25), "#cut"),
        box((11.5, 9.5, 7.75), (12.5, 10, 8.25), "#cut")], render_type="minecraft:cutout")
    lang("hanging_pots")
    tag("blocks/mineable/pickaxe", me("hanging_pots"))
    shaped("hanging_pots", ["NNN", "C C"], {"N": "minecraft:iron_nugget", "C": "minecraft:copper_ingot"})

    # ---- food you can eat off the block ----
    cf = {"down": "#side", "up": "#top", "north": "#side", "south": "#side", "west": "#side", "east": "#side"}
    food_block("cheese_wheel", {"particle": tex("cheese_side"), "top": tex("cheese_top"), "side": tex("cheese_side")}, 4,
               lambda b: quarters(b, cf, 0, 5), False)
    food_block("berry_pie", {"particle": tex("pie_side"), "dish": mc("terracotta"), "top": tex("pie_top"), "side": tex("pie_side")}, 4,
               lambda b: [box((3, 0, 3), (13, 1, 13), "#dish")] + quarters(b, cf, 1, 3, 3.5, 12.5, 3.5, 12.5), False)

    def basket(contents):
        return [box((3, 0, 4), (13, 1, 12), "#w"), box((3, 1, 4), (13, 4, 5), "#w"), box((3, 1, 11), (13, 4, 12), "#w"),
                box((3, 1, 5), (4, 4, 11), "#w"), box((12, 1, 5), (13, 4, 11), "#w")] + contents

    loaves = [box((4.5, 1, 5.5), (8, 5.5, 10.5), "#b"), box((8.5, 1, 6), (11.5, 5, 10), "#b")]
    handle = [box((7.5, 4, 3.5), (8.5, 7, 4.5), "#w"), box((7.5, 4, 11.5), (8.5, 7, 12.5), "#w"), box((7.5, 7, 3.5), (8.5, 8, 12.5), "#w")]
    food_block("bread_basket", {"particle": tex("wicker"), "w": tex("wicker"), "b": tex("bread_loaf")}, 2,
               lambda b: basket(loaves[:2 - b] + handle), True)
    apples = [box((4.5, 3.5, 5.5), (7, 6, 8), "#a"), box((8, 3.5, 6), (10.5, 6, 8.5), "#a"), box((5.5, 3.5, 8.5), (8, 6, 10.5), "#a"),
              box((9, 3.5, 8.5), (11.5, 5.5, 10.5), "#a"), box((6.5, 5.5, 7), (9, 8, 9.5), "#a")]
    food_block("apple_basket", {"particle": tex("wicker"), "w": tex("wicker"), "a": tex("apple")}, 3,
               lambda b: basket(([box((4, 1, 5), (12, 3.5, 11), "#a")] if b < 3 else []) + apples[:[5, 3, 0, 0][b]]), True)

    pt = {"particle": tex("iron_pot"), "pot": tex("iron_pot"), "stew": tex("stew")}

    def pot(b):
        els = [box((4, 0, 4), (5, 3, 5), "#pot"), box((11, 0, 4), (12, 3, 5), "#pot"), box((4, 0, 11), (5, 3, 12), "#pot"),
               box((11, 0, 11), (12, 3, 12), "#pot"), box((3, 3, 3), (13, 4, 13), "#pot"),
               box((3, 4, 3), (13, 10, 4), "#pot"), box((3, 4, 12), (13, 10, 13), "#pot"), box((3, 4, 4), (4, 10, 12), "#pot"),
               box((12, 4, 4), (13, 10, 12), "#pot"),
               box((2, 8, 7.5), (3, 13, 8.5), "#pot"), box((13, 8, 7.5), (14, 13, 8.5), "#pot"), box((2, 13, 7.5), (14, 14, 8.5), "#pot")]
        if b < 4:
            # the stew sinks a pixel per serving ladled out
            els.append(box((4, 4, 4), (12, 9 - b, 12), {"down": None, "up": "#stew", "north": None, "south": None, "west": None, "east": None}))
        return els
    food_block("stew_pot", pt, 4, pot, True, empty_drop="minecraft:cauldron")
    tag("blocks/mineable/pickaxe", me("stew_pot"))

    model("patchwork_quilt", {"parent": "minecraft:block/carpet", "textures": {"wool": tex("patchwork_quilt")}})
    blockstate("patchwork_quilt", {"variants": {"": {"model": me("block/patchwork_quilt")}}})
    block_item("patchwork_quilt")
    loot_self("patchwork_quilt")
    lang("patchwork_quilt")
    shapeless("patchwork_quilt", ["minecraft:white_carpet", "minecraft:red_carpet", "minecraft:yellow_carpet", "minecraft:blue_carpet"], 2)

    for color in ("red", "green", "blue"):
        n = color + "_woven_rug"
        model(n, {"parent": "minecraft:block/carpet", "textures": {"wool": tex(n)}})
        blockstate(n, {"variants": {"": {"model": me("block/" + n)}}})
        block_item(n)
        loot_self(n)
        lang(n)
        shaped(n, ["CYC"], {"C": "minecraft:%s_carpet" % color, "Y": "minecraft:yellow_carpet"}, 3)

    tag("blocks/mineable/axe", me("flower_box"))
    tag("blocks/mineable/pickaxe", me("teapot"))

    import gen_mithril
    gen_mithril.models(sys.modules[__name__])

    # ---- tags & lang ----
    for path, values in TAGS.items():
        ns, rest = path.split("/", 1)
        if rest.startswith("minecraft/") or rest.startswith("forge/"):
            owner, rest = rest.split("/", 1)
        else:
            owner = "minecraft"
        write(os.path.join(RES, "data", owner, "tags", ns, rest + ".json"), {"replace": False, "values": sorted(set(values))})
    write(os.path.join(ASSETS, "lang", "en_us.json"), dict(sorted(LANG.items())))
    print("blocks:", sum(1 for k in LANG if k.startswith("block.")))


if __name__ == "__main__":
    main()
