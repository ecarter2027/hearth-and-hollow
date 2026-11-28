"""Mithril: the ore, ingots and block, the tools (3D item models) and the armour (a 3D model, see
client/MithrilArmorModel.java), plus the Epic Fight data for the sword.

Not run on its own: gen_textures.py calls textures() and gen_models.py calls models(), so the usual two commands
regenerate mithril with everything else.

Mithril here is elven work: pale silver with a cold blue sheen, leaf-shaped blades, fine scale and plate, small blue
gems set in pommels, guards and sockets.
"""
import math
import os

import numpy as np
from PIL import Image

NS = "hearthhollow"
SILVER = ["#323b49", "#5d6b7f", "#8e9db2", "#bcc8d7", "#e2e9f2", "#fbfdff"]
TOOLS = ["sword", "pickaxe", "axe", "shovel", "hoe"]
ARMOR = ["helmet", "chestplate", "leggings", "boots"]


# ---------------------------------------------------------------------------------------------------- textures
def textures(gt):
    """gt is the gen_textures module (its out/value_noise/ramp/hexc helpers and vanilla texture folder)."""
    cols = [gt.hexc(c) for c in SILVER]
    item_dir = os.path.join(os.path.dirname(gt.VANILLA), "item")

    def vanilla_item(name):
        return np.array(Image.open(os.path.join(item_dir, name + ".png")).convert("RGBA"), float)

    def recolour(img, lift=0.0):
        """Vanilla iron icons re-tinted silver-blue by their own brightness (shapes and shading kept)."""
        lum = img[..., :3] @ [0.3, 0.59, 0.11] / 255
        lo, hi = lum[img[..., 3] > 0].min(), lum[img[..., 3] > 0].max()
        t = np.clip((lum - lo) / max(1e-6, hi - lo) * 0.9 + 0.08 + lift, 0, 1)
        return gt.rgba(gt.ramp(t, cols), img[..., 3])

    def metal(seed, base=0.62, streak=0.12, w=16, h=16, vertical=True):
        n = gt.value_noise(w, h, 4, seed) * 0.5 + gt.value_noise(w, h, 2, seed + 1) * 0.5
        lines = gt.value_noise(1 if vertical else w, h if vertical else 1, 2, seed + 2, wrap=False)
        t = base + (n - 0.5) * 0.18 + (np.broadcast_to(lines, (h, w)) - 0.5) * streak
        return t

    # ---- ore, ingots, block ----
    for name, host in (("mithril_ore", "stone"), ("deepslate_mithril_ore", "deepslate")):
        img = gt.vanilla(host).copy()
        r = np.random.default_rng(301 if host == "stone" else 302)
        flecks = [(3, 4), (4, 4), (4, 5), (10, 2), (11, 3), (11, 2), (12, 9), (13, 10), (12, 10), (5, 11), (6, 12), (6, 11), (9, 13),
                  (2, 8), (8, 7), (9, 7)]
        for i, (x, y) in enumerate(flecks):
            t = 0.55 + 0.4 * r.random()
            img[y, x, :3] = gt.ramp(np.array([t]), cols)[0]
        for (x, y) in ((4, 4), (11, 2), (12, 10), (6, 12), (8, 7)):
            img[y, x, :3] = [238, 246, 255]       # glints
            img[y, x + 1 if x < 15 else x, :3] = [200, 222, 245]
        gt.out("block/" + name, img)
    t = metal(311, 0.66, 0.06)
    tiles = np.zeros((16, 16))
    for y in range(16):
        for x in range(16):
            u, v = x % 8, y % 8
            tiles[y, x] = 0.14 if u == 0 or v == 0 else (-0.1 if u == 7 or v == 7 else 0)
            if abs(u - 3.5) + abs(v - 3.5) <= 1.5:
                tiles[y, x] += 0.12             # a star at the heart of each panel
    gt.out("block/mithril_block", gt.rgba(gt.ramp(np.clip(t + tiles, 0, 1), cols)))

    gt.out("item/raw_mithril", recolour(vanilla_item("raw_iron"), -0.05))
    gt.out("item/mithril_ingot", recolour(vanilla_item("iron_ingot"), 0.05))
    gt.out("item/mithril_nugget", recolour(vanilla_item("iron_nugget"), 0.05))
    for piece in ARMOR:
        gt.out("item/mithril_" + piece, recolour(vanilla_item("iron_" + piece), 0.05))

    # ---- parts of the 3D tools ----
    steel = metal(321, 0.7, 0.14)
    edge = np.zeros((16, 16))
    edge[:, 0] = edge[:, 15] = 0.18
    edge[:, 1] = edge[:, 14] = 0.08
    gt.out("item/mithril_steel", gt.rgba(gt.ramp(np.clip(steel + edge, 0, 1), cols)))
    gt.out("item/mithril_edge", gt.rgba(gt.ramp(np.clip(metal(322, 0.86, 0.06), 0, 1), cols)))
    fuller = metal(323, 0.42, 0.06)
    for y in range(1, 16, 3):                    # faint runes running down the fuller
        fuller[y, 6:10] += 0.25
        fuller[y + 1 if y < 15 else y, 7] += 0.2
    rune = gt.ramp(np.clip(fuller, 0, 1), cols)
    rune[..., 2] = np.clip(rune[..., 2] + 30 * (fuller > 0.55), 0, 255)
    gt.out("item/mithril_fuller", gt.rgba(rune))
    grip = np.zeros((16, 16, 3))
    for y in range(16):
        for x in range(16):
            band = (x + y) % 4
            c = [32, 44, 74] if band < 2 else [52, 70, 112]
            if band == 3:
                c = [24, 32, 55]
            grip[y, x] = c
    gt.out("item/mithril_grip", gt.rgba(grip))
    gem = np.zeros((16, 16, 3))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 5.5, y - 5.5) / 16
            gem[y, x] = np.array([120, 200, 255]) * (1.15 - d) + np.array([20, 30, 60]) * d
    gem[2:4, 2:4] = [235, 250, 255]
    gt.out("item/mithril_gem", gt.rgba(np.clip(gem, 0, 255)))
    haft = gt.ramp(np.clip(gt.value_noise(16, 16, 3, 331) * 0.25 + np.linspace(0.3, 0.6, 16)[None, :] * 0 + 0.45, 0, 1),
                   [gt.hexc("#5c4a36"), gt.hexc("#8c7457"), gt.hexc("#c4ab86"), gt.hexc("#e3d2b0")])
    haft[::5, :] = haft[::5, :] * 0.0 + gt.ramp(np.full((1, 16), 0.8), cols)   # silver bands
    gt.out("item/mithril_haft", gt.rgba(haft))

    # ---- the armour (128 x 64: vanilla's 64 x 32 layout, extra plates in the right half) ----
    def scale_mail(w, h, seed):
        """Fine overlapping scales."""
        t = np.zeros((h, w))
        for y in range(h):
            for x in range(w):
                ox = (x + (2 if (y // 3) % 2 else 0)) % 4
                oy = y % 3
                t[y, x] = 0.72 - 0.12 * oy + (0.1 if ox in (1, 2) and oy == 0 else 0) - (0.2 if ox == 0 and oy == 2 else 0)
        t += (gt.value_noise(w, h, 4, seed) - 0.5) * 0.1
        return np.clip(t, 0, 1)

    def plate(w, h, seed):
        t = metal(seed, 0.72, 0.08, w, h)
        return np.clip(t, 0, 1)

    def paint(img, x0, y0, w, h, t, alpha=255):
        img[y0:y0 + h, x0:x0 + w] = gt.rgba(gt.ramp(t, cols), alpha)

    def border(img, x0, y0, w, h, lift=0.14):
        for (x, y) in [(x, y0) for x in range(x0, x0 + w)] + [(x, y0 + h - 1) for x in range(x0, x0 + w)] + \
                      [(x0, y) for y in range(y0, y0 + h)] + [(x0 + w - 1, y) for y in range(y0, y0 + h)]:
            if img[y, x, 3] > 0:
                img[y, x, :3] = np.clip(img[y, x, :3] * (1 + lift), 0, 255)

    def leaf(img, cx, cy, size, tint=(150, 205, 255), even=False):
        """A small engraved leaf (pale blue inlay); even centres it on the line between cx - 1 and cx, for faces an
        even number of pixels wide."""
        for i in range(-size, size + 1):
            wv = int(round((size - abs(i)) * 0.6))
            for j in range(-wv, wv + 1):
                for x in ((cx - 1 - j, cx + j) if even else (cx + j,)):
                    y = cy + i
                    if img[y, x, 3] > 0 and (abs(j) == wv or j == 0):
                        img[y, x, :3] = tint

    def box_regions(u, v, w, h, d):
        """(x, y, w, h) of a model box's six faces in a texture: top, bottom, right, front, left, back."""
        return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
                "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}

    l1 = np.zeros((64, 128, 4))
    l2 = np.zeros((64, 128, 4))
    for img in (l1, l2):
        paint(img, 64, 0, 64, 64, plate(64, 64, 341))      # every extra plate samples from here
        for x in range(64, 128, 8):
            border(img, x, 0, 8, 64, 0.08)
    # helmet: plate all round, an open face, a leaf on the brow
    head = box_regions(0, 0, 8, 8, 8)
    for f, (x, y, w, h) in head.items():
        paint(l1, x, y, w, h, plate(w, h, 342 + x))
        border(l1, x, y, w, h)
    fx, fy = head["front"][:2]
    l1[fy + 3:fy + 8, fx + 1:fx + 7, 3] = 0       # the face shows through
    leaf(l1, fx + 4, fy + 1, 1, even=True)
    # chestplate: scale mail with a breastplate and backplate; arms in scale with plated forearms
    body = box_regions(16, 16, 8, 12, 4)
    for f, (x, y, w, h) in body.items():
        paint(l1, x, y, w, h, scale_mail(w, h, 351 + x))
    for f in ("front", "back"):
        x, y, w, h = body[f]
        paint(l1, x, y, w, 7, plate(w, 7, 353 + x))
        border(l1, x, y, w, 7)
    leaf(l1, body["front"][0] + 4, body["front"][1] + 3, 2, even=True)
    arm = box_regions(40, 16, 4, 12, 4)
    for f, (x, y, w, h) in arm.items():
        paint(l1, x, y, w, h, scale_mail(w, h, 361 + x))
        if f in ("right", "front", "left", "back"):
            paint(l1, x, y + 7, w, 5, plate(w, 5, 362 + x))
            border(l1, x, y + 7, w, 5)
    # boots (layer 1's legs): plated from the ankle down
    leg = box_regions(0, 16, 4, 12, 4)
    for f, (x, y, w, h) in leg.items():
        if f in ("right", "front", "left", "back"):
            paint(l1, x, y + 7, w, 5, plate(w, 5, 371 + x))
            border(l1, x, y + 7, w, 5)
        elif f == "bottom":
            paint(l1, x, y, w, h, plate(w, h, 372))
    # leggings (layer 2): scale mail legs with plated thighs, a belt round the waist
    for f, (x, y, w, h) in leg.items():
        paint(l2, x, y, w, h, scale_mail(w, h, 381 + x))
        if f in ("right", "front", "left", "back"):
            paint(l2, x, y, w, 5, plate(w, 5, 382 + x))
            border(l2, x, y, w, 5)
    for f, (x, y, w, h) in body.items():
        if f in ("right", "front", "left", "back"):
            paint(l2, x, y + h - 3, w, 3, plate(w, 3, 391 + x))
            border(l2, x, y + h - 3, w, 3)
    gt.out("models/armor/mithril_layer_1", l1)
    gt.out("models/armor/mithril_layer_2", l2)

    # ---- the Epic Fight skill icon: a silver crescent and a leaf ----
    icon = np.zeros((32, 32, 4))
    for y in range(32):
        for x in range(32):
            r1, r2 = math.hypot(x - 15.5, y - 15.5), math.hypot(x - 19, y - 12.5)
            if r1 < 13 and r2 > 11:
                t = 0.5 + 0.4 * (1 - r1 / 13)
                icon[y, x] = list(gt.ramp(np.array([t]), cols)[0]) + [255]
    leaf(icon, 16, 15, 5, (150, 210, 255))
    for y in range(32):
        for x in range(32):
            if icon[y, x, 3] == 0 and abs(x - 16) + abs(y - 15) * 0.6 < 3:
                icon[y, x] = [150, 210, 255, 255]
    gt.out("gui/skills/weapon_innate/mithril_tempest", icon)
    # the two-sword skill: two crescents back to back
    icon = np.zeros((32, 32, 4))
    for y in range(32):
        for x in range(32):
            for cx, ox in ((11, 15), (21, 17)):
                r1, r2 = math.hypot(x - cx, y - 15.5), math.hypot(x - ox, y - 15.5)
                if r1 < 9 and r2 > 8:
                    t = 0.5 + 0.4 * (1 - r1 / 9)
                    icon[y, x] = list(gt.ramp(np.array([t]), cols)[0]) + [255]
    for (x, y) in ((16, 5), (16, 26), (15, 15), (16, 15), (16, 16), (15, 16)):
        icon[y, x] = [150, 210, 255, 255]
    gt.out("gui/skills/weapon_innate/mithril_moonlit_dance", icon)


# ---------------------------------------------------------------------------------------------------- models & data
def models(gm):
    """gm is the gen_models module (write/box/lang/tag/... helpers and its LANG table)."""
    me = gm.me
    item = lambda n: "%s:item/%s" % (NS, n)
    DATA, ASSETS = gm.DATA, gm.ASSETS

    def item_lang(n, text=None):
        gm.LANG["item.%s.%s" % (NS, n)] = text or gm.title(n)

    def recipe(path, obj):
        gm.write(os.path.join(DATA, "recipes", path + ".json"), obj)

    def shaped(n, pattern, keys, count=1, suffix="", category="equipment"):
        recipe(n + suffix, {"type": "minecraft:crafting_shaped", "category": category, "pattern": pattern,
                            "key": {k: ({"tag": v[1:]} if v.startswith("#") else {"item": v}) for k, v in keys.items()},
                            "result": {"item": me(n), "count": count}})

    def cook(n, source, suffix, xp=1.0):
        for kind, time in (("smelting", 200), ("blasting", 100)):
            recipe("%s_from_%s_%s" % (n, suffix, kind), {"type": "minecraft:" + kind, "category": "misc", "ingredient": source,
                                                         "result": me(n), "experience": xp, "cookingtime": time})

    # ---- ore, raw, ingot, nugget, block ----
    for b in ("mithril_ore", "deepslate_mithril_ore", "mithril_block"):
        gm.model(b, {"parent": "minecraft:block/cube_all", "textures": {"all": gm.tex(b)}})
        gm.blockstate(b, {"variants": {"": {"model": me("block/" + b)}}})
        gm.block_item(b)
        gm.lang(b)
        gm.tag("blocks/mineable/pickaxe", me(b))
        gm.tag("blocks/needs_diamond_tool", me(b))
    for b in ("mithril_ore", "deepslate_mithril_ore"):
        gm.write(os.path.join(DATA, "loot_tables", "blocks", b + ".json"), {
            "type": "minecraft:block", "random_sequence": "%s:blocks/%s" % (NS, b),
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
                {"type": "minecraft:item", "name": me(b), "conditions": [{"condition": "minecraft:match_tool", "predicate": {
                    "enchantments": [{"enchantment": "minecraft:silk_touch", "levels": {"min": 1}}]}}]},
                {"type": "minecraft:item", "name": me("raw_mithril"), "functions": [
                    {"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"},
                    {"function": "minecraft:explosion_decay"}]}]}]}]})
        gm.tag("blocks/forge/ores/mithril", me(b))
        gm.tag("items/forge/ores/mithril", me(b))
    gm.loot_self("mithril_block")
    gm.tag("blocks/forge/storage_blocks/mithril", me("mithril_block"))
    gm.tag("blocks/minecraft/beacon_base_blocks", me("mithril_block"))
    for n in ("raw_mithril", "mithril_ingot", "mithril_nugget"):
        gm.flat_item(n)
        item_lang(n)
    gm.tag("items/forge/raw_materials/mithril", me("raw_mithril"))
    gm.tag("items/forge/ingots/mithril", me("mithril_ingot"))
    gm.tag("items/forge/nuggets/mithril", me("mithril_nugget"))
    gm.tag("items/minecraft/beacon_payment_items", me("mithril_ingot"))
    cook("mithril_ingot", {"item": me("raw_mithril")}, "raw_mithril")
    cook("mithril_ingot", {"tag": "forge:ores/mithril"}, "mithril_ore")
    shaped("mithril_block", ["III", "III", "III"], {"I": me("mithril_ingot")}, category="building")
    recipe("mithril_ingot_from_mithril_block", {"type": "minecraft:crafting_shapeless", "category": "misc",
                                                "ingredients": [{"item": me("mithril_block")}], "result": {"item": me("mithril_ingot"), "count": 9}})
    recipe("mithril_ingot_from_nuggets", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["NNN", "NNN", "NNN"],
                                          "key": {"N": {"item": me("mithril_nugget")}}, "result": {"item": me("mithril_ingot")}})
    recipe("mithril_nugget", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [{"item": me("mithril_ingot")}],
                              "result": {"item": me("mithril_nugget"), "count": 9}})

    # ---- world generation: small, rare veins deep down ----
    wg = os.path.join(DATA, "worldgen")
    gm.write(os.path.join(wg, "configured_feature", "mithril_ore.json"), {"type": "minecraft:ore", "config": {
        "size": 4, "discard_chance_on_air_exposure": 0.5, "targets": [
            {"target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:stone_ore_replaceables"},
             "state": {"Name": me("mithril_ore")}},
            {"target": {"predicate_type": "minecraft:tag_match", "tag": "minecraft:deepslate_ore_replaceables"},
             "state": {"Name": me("deepslate_mithril_ore")}}]}})
    gm.write(os.path.join(wg, "placed_feature", "mithril_ore.json"), {"feature": me("mithril_ore"), "placement": [
        {"type": "minecraft:count", "count": 3}, {"type": "minecraft:in_square"},
        {"type": "minecraft:height_range", "height": {"type": "minecraft:trapezoid", "min_inclusive": {"above_bottom": 0},
                                                       "max_inclusive": {"absolute": 24}}},
        {"type": "minecraft:biome"}]})
    gm.write(os.path.join(gm.RES, "data", NS, "forge", "biome_modifier", "mithril_ore.json"), {
        "type": "forge:add_features", "biomes": "#minecraft:is_overworld", "features": me("mithril_ore"), "step": "underground_ores"})

    # ---- tools: 3D models, built upright and turned 45 degrees like a held sprite ----
    T = {"steel": item("mithril_steel"), "edge": item("mithril_edge"), "fuller": item("mithril_fuller"), "grip": item("mithril_grip"),
         "gem": item("mithril_gem"), "haft": item("mithril_haft"), "particle": item("mithril_steel")}
    turn = {"angle": -45, "axis": "z", "origin": [8, 8, 8]}
    # vanilla's handheld transforms (and generated's ground/head/fixed), spelled out
    HELD = {"thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4, 0.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}

    def part(f, t, tex):
        return gm.box(f, t, "#" + tex, cull=False, rotation=dict(turn))

    def haft(top, wrap=4.0):
        return [part((7.45, -1, 7.45), (8.55, top, 8.55), "haft"), part((7.35, -1, 7.35), (8.65, -1 + wrap, 8.65), "grip"),
                part((7.2, -1.8, 7.2), (8.8, -1, 8.8), "steel")]

    shapes = {
        "sword": [
            part((7, -1.5, 7.25), (9, 0, 8.75), "steel"), part((7.4, -1.15, 7.1), (8.6, -0.35, 8.9), "gem"),
            part((7.45, 0, 7.45), (8.55, 4, 8.55), "grip"),
            part((6.5, 4, 7.2), (9.5, 5, 8.8), "steel"), part((4.5, 4.4, 7.35), (6.5, 5.15, 8.65), "steel"),
            part((9.5, 4.4, 7.35), (11.5, 5.15, 8.65), "steel"), part((4, 4.9, 7.4), (4.9, 6.2, 8.6), "edge"),
            part((11.1, 4.9, 7.4), (12, 6.2, 8.6), "edge"), part((7.5, 4.15, 7.1), (8.5, 4.85, 8.9), "gem"),
            # a long leaf-shaped blade: narrow at the guard, swelling past the middle, drawn out to a fine point
            part((7.05, 5, 7.6), (8.95, 10, 8.4), "steel"), part((6.8, 10, 7.62), (9.2, 16, 8.38), "steel"),
            part((7.15, 16, 7.64), (8.85, 19.5, 8.36), "steel"), part((7.5, 19.5, 7.66), (8.5, 21, 8.34), "edge"),
            part((7.8, 21, 7.7), (8.2, 22, 8.3), "edge"), part((7.8, 5.4, 7.56), (8.2, 18.2, 8.44), "fuller")],
        "pickaxe": haft(13) + [
            part((6.75, 11, 7.0), (9.25, 14.25, 9.0), "steel"), part((3, 11.75, 7.3), (6.75, 13.5, 8.7), "steel"),
            part((9.25, 11.75, 7.3), (13, 13.5, 8.7), "steel"), part((1.25, 10.75, 7.45), (3, 12.75, 8.55), "edge"),
            part((13, 10.75, 7.45), (14.75, 12.75, 8.55), "edge"), part((0.5, 10, 7.6), (1.25, 11.25, 8.4), "edge"),
            part((14.75, 10, 7.6), (15.5, 11.25, 8.4), "edge"), part((7.5, 12, 6.9), (8.5, 13, 9.1), "gem")],
        "axe": haft(15) + [
            part((7.25, 15, 7.25), (8.75, 15.75, 8.75), "steel"), part((6.9, 11, 7.1), (9.1, 14.5, 8.9), "steel"),
            part((5, 11.5, 7.4), (6.9, 14, 8.6), "steel"), part((2.5, 9.5, 7.55), (5, 15.5, 8.45), "steel"),
            part((1.75, 10, 7.6), (2.5, 15, 8.4), "edge"), part((2.25, 15.5, 7.6), (3.5, 16.5, 8.4), "edge"),
            part((2.25, 8.75, 7.6), (3.5, 9.5, 8.4), "edge"), part((9.1, 12, 7.5), (11, 13.25, 8.5), "steel"),
            part((11, 12.25, 7.6), (12, 13, 8.4), "edge"), part((7.5, 12.25, 7.0), (8.5, 13.25, 9.0), "gem")],
        "shovel": haft(10.5) + [
            part((7.1, 10, 7.1), (8.9, 11.5, 8.9), "steel"), part((5.75, 11.5, 7.5), (10.25, 15.5, 8.5), "steel"),
            part((6.5, 15.5, 7.55), (9.5, 16.75, 8.45), "edge"), part((7.25, 16.75, 7.6), (8.75, 17.25, 8.4), "edge"),
            part((7.5, 10.25, 7.0), (8.5, 11.25, 9.0), "gem")],
        "hoe": haft(14.5) + [
            part((5, 13, 7.35), (9.25, 14.75, 8.65), "steel"), part((3.5, 10.5, 7.5), (5, 14.75, 8.5), "steel"),
            part((3.25, 10, 7.55), (5.25, 10.75, 8.45), "edge"), part((9.25, 13.25, 7.5), (10.5, 14.5, 8.5), "steel"),
            part((7.5, 13.4, 7.2), (8.5, 14.4, 8.8), "gem")],
    }
    # the sword is half as big again in the hand (grown about its grip, at (8, 2, 8) before the turn); in the inventory, item frames and on the ground it
    # is shrunk back to fit its square
    shapes["sword"] = [gm.box(*[[8 + (v[0] - 8) * 1.5, 2 + (v[1] - 2) * 1.5, 8 + (v[2] - 8) * 1.5] for v in (e["from"], e["to"])],
                              "#" + list(e["faces"].values())[0]["texture"][1:], cull=False, rotation=dict(turn)) for e in shapes["sword"]]
    small = dict(HELD)
    small["gui"] = {"rotation": [0, 0, 0], "translation": [-2.4, -2.4, 0], "scale": [0.6, 0.6, 0.6]}
    small["fixed"] = {"rotation": [0, 180, 0], "translation": [2.4, -2.4, 0], "scale": [0.6, 0.6, 0.6]}
    small["ground"] = {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.3, 0.3, 0.3]}
    for tool, elements in shapes.items():
        n = "mithril_" + tool
        # no parent: anything built on item/generated (handheld included) ignores elements and draws only layer0
        gm.item_model(n, {"gui_light": "front", "textures": T, "elements": elements, "display": small if tool == "sword" else HELD})
        item_lang(n)
    tool_recipes = {"sword": ([" I ", " I ", " S "]), "pickaxe": (["III", " S ", " S "]), "axe": (["II ", "IS ", " S "]),
                    "shovel": ([" I ", " S ", " S "]), "hoe": (["II ", " S ", " S "])}
    for tool, pattern in tool_recipes.items():
        shaped("mithril_" + tool, pattern, {"I": me("mithril_ingot"), "S": "minecraft:stick"})
    for piece, pattern in (("helmet", ["III", "I I"]), ("chestplate", ["I I", "III", "III"]), ("leggings", ["III", "I I", "I I"]),
                           ("boots", ["I I", "I I"])):
        n = "mithril_" + piece
        gm.flat_item(n)
        item_lang(n)
        shaped(n, pattern, {"I": me("mithril_ingot")})
        gm.tag("items/minecraft/trimmable_armor", me(n))
    item_lang("mithril_sword", "Mithril Sword")
    gm.tag("items/minecraft/swords", me("mithril_sword"))
    for t in ("pickaxe", "axe", "shovel", "hoe"):
        gm.tag("items/minecraft/%ss" % t if t != "axe" else "items/minecraft/axes", me("mithril_" + t))
        gm.tag("items/minecraft/tools", me("mithril_" + t))
    gm.tag("items/minecraft/tools", me("mithril_sword"))

    # ---- Epic Fight: the sword's moveset, its swing trail and its innate skill ----
    gm.write(os.path.join(DATA, "capabilities", "weapons", "mithril_sword.json"), {
        "type": me("mithril_sword"),
        "attributes": {"one_hand": {"armor_negation": 15.0, "max_strikes": 1, "impact": 0.9},
                       "two_hand": {"armor_negation": 15.0, "max_strikes": 2, "impact": 0.9}}})
    gm.write(os.path.join(ASSETS, "item_skins", "mithril_sword.json"), {"trail": {
        "color": [170, 215, 255], "begin_pos": [0.0, 0.0, -0.4], "end_pos": [0.0, 0.0, -1.9], "lifetime": 5, "interpolations": 6,
        "texture_path": "epicfight:textures/particle/swing_trail.png", "particle_type": "epicfight:swing_trail"}})
    gm.write(os.path.join(DATA, "skill_parameters", "mithril_tempest.json"), {"consumption": 30.0})
    gm.LANG["skill.%s.mithril_tempest" % NS] = "Mithril Tempest"
    gm.LANG["skill.%s.mithril_tempest.tooltip" % NS] = "A sweeping cut, a whirling back-cut and a leaping cleave that strikes hard."
    gm.write(os.path.join(DATA, "skill_parameters", "mithril_moonlit_dance.json"), {"consumption": 34.0})
    gm.LANG["skill.%s.mithril_moonlit_dance" % NS] = "Moonlit Dance"
    gm.LANG["skill.%s.mithril_moonlit_dance.tooltip" % NS] = \
        "With two mithril swords: a cut from each blade, two whirling turns that strike all around, and a crossing finish."
