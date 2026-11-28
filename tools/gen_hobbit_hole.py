"""Builds the hobbit holes and writes each one twice:

  run/config/worldedit/schematics/<layout>.schem                     Sponge schematic v2 for WorldEdit
  src/main/resources/data/hearthhollow/structures/hobbit_hole/<layout>_<door>.nbt   templates for world generation

Run from the project root:  python tools/gen_hobbit_hole.py

Modelled on the hobbit holes of Hobbiton, Bagshot Row and Bag End: a round door set into a grassy bank behind a
plaster, timber, brick or stone front, round and arched windows looking out of the front rooms, a fenced flower
garden with a flagstone path; inside, plaster walls curving up into the ceiling over wooden panelling, heavy dark
beams, round-topped doorways framed in timber or stone, chandeliers, and small rooms off a ribbed passage.
Five layouts - a tiny nook, a burrow, a Hobbiton family hole, a Bagshot Row terrace of three homes in one bank and a
Bag End-like smial with a cellar - each in several variants (front style, doors, furniture woods, floors, rugs,
chimney, garden).

Local coords: x across, z front to back, the front door faces north (-z) in the middle of the width (x = W // 2, which
HobbitHoleStructure relies on), the garden is z 0..3, the stone front z = 4. y = F is the floor; world generation
puts it level with the ground at the door, and layouts with a cellar dig it below that. Every connected block
(timber frames, chimneys, fences, sofas, windows) is given its joined-up state here, because neither WorldEdit nor
structure placement updates shapes. A walkability check fails the build if any room or doorway can't be reached.
"""
import gzip
import io
import math
import os
import random
import struct
from collections import deque

NS = "hearthhollow"
DATA_VERSION = 3465  # 1.20.1
FZ = 4                # the stone front; the garden is z 0..3
TIMBER = {"timber_frame", "timber_frame_cross", "timber_frame_upright", "timber_frame_beam", "timber_frame_brace_left",
          "timber_frame_brace_right"}
PARTITION = {1: "timber_frame_upright", 2: "timber_frame_cross", 3: "timber_frame_cross", 4: "timber_frame_beam"}
LOOT = {"_cupboard": "hobbit_pantry", "wooden_crate": "hobbit_pantry", "_dresser": "hobbit_bedroom", "_nightstand": "hobbit_bedroom"}
WOOD_FURNITURE = {"table", "round_table", "coffee_table", "writing_desk", "chair", "rocking_chair", "stool", "bench", "cupboard",
                  "dresser", "kitchen_counter", "nightstand", "bookshelf", "wall_shelf"}
WOODS = ["oak", "spruce", "dark_oak", "birch"]
CHANDELIER_ROOMS = {"entry", "parlour", "sitting", "dining", "library", "bedroom", "kitchen", "study", "guest"}
FLOORS = {"entry": "oak_herringbone_floor", "passage": "oak_herringbone_floor", "parlour": "oak_herringbone_floor",
          "sitting": "oak_herringbone_floor", "library": "oak_herringbone_floor", "study": "oak_herringbone_floor",
          "dining": "oak_herringbone_floor", "kitchen": "fieldstone", "pantry": "fieldstone", "larder": "fieldstone",
          "bath": "fieldstone", "bedroom": "spruce_herringbone_floor", "guest": "spruce_herringbone_floor", "cellar": "fieldstone"}
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
CROPS = {"carrots": 7, "potatoes": 7, "beetroots": 3}
WALK_THROUGH = ("_rug", "patchwork_quilt", "_carpet", "hobbit_door", "octagonal_door", "fence_gate", "chandelier")
PLANTS = {"grass", "fern", "poppy", "dandelion", "oxeye_daisy", "cornflower", "azure_bluet", "allium", "lily_of_the_valley"}


def mc(n):
    return "minecraft:" + n


class Hole:
    has_front = True       # the stone/plaster front at z = FZ (underground warren pieces have none)
    extra_foot = ()        # more cells the hill must cover besides the rooms
    min_height = {}        # (x, z) -> least hill height there (a stairwell's ceiling sinking into the ground)
    slope = 0.45           # how fast the cover over the rooms falls away, per block

    def __init__(self, layout, variant, seed):
        self.__dict__.update(layout)
        self.entrances = list(layout.get("entrances") or [layout["cx"]])
        # widen the plot by `pad` on both sides (keeping the door in the middle) so the hill has room to slope away
        p = self.pad
        self.W += 2 * p
        self.D += self.pad_back
        self.cx += p
        self.rooms = {n: dict(r, box=(r["box"][0] + p, r["box"][1] + p, r["box"][2], r["box"][3])) for n, r in self.rooms.items()}
        self.doorways = [(x0 + p, z0, x1 + p, z1) for (x0, z0, x1, z1) in self.doorways]
        self.windows = [(x + p, y, w, h) for (x, y, w, h) in self.windows]
        self.stairs = (self.stairs[0] + p, self.stairs[1]) if self.stairs else None
        self.entrances = [d + p for d in self.entrances]
        assert self.cx == self.W // 2 and self.cx in self.entrances, "a front door must sit in the middle of the plot"
        doors, self.style = variant
        self.doors = doors if isinstance(doors, list) else [doors]
        self.door = self.doors[0]
        self.rnd = random.Random(seed)
        # the variant's look, beyond its doors and front: furniture woods, floors, panelling, rugs, chairs, chimney
        self.wood, self.wood2 = self.rnd.sample(WOODS, 2)
        self.floor_wood = self.rnd.choice(["oak", "spruce"])
        self.panel = self.rnd.choice(["spruce_planks", "dark_oak_planks", "oak_planks"])
        rugs = ["red", "green", "blue"]
        self.rnd.shuffle(rugs)
        self.rugs = {"red_woven_rug": rugs[0] + "_woven_rug", "green_woven_rug": rugs[1] + "_woven_rug", "blue_woven_rug": rugs[2] + "_woven_rug"}
        self.c1, self.c2 = self.rnd.sample(["red", "green"], 2)
        self.chimney_block = "brick_chimney" if self.style == "brick" or self.rnd.random() < 0.35 else "stone_chimney"
        self.frames = "stone" if self.style == "stone" else self.rnd.choice(["wood", "wood", "stone"])
        self.blocks = {}
        self.reserved = set()  # (x, z, level) floor cells kept clear: doorway approaches, stairs, inside the front door

    # ------------------------------------------------------------------ basics
    def put(self, px, py, pz, block, **props):
        if not (0 <= px < self.W and 0 <= py < self.H and 0 <= pz < self.D):
            return
        if ":" not in block:
            block = NS + ":" + self.restyle(block)
        self.blocks[(px, py, pz)] = (block, {k: str(v).lower() for k, v in props.items()})

    def restyle(self, block):
        """Furnishing code names oak / spruce furniture, red and green chairs and rugs; the variant decides what they become."""
        for wood, to in (("oak_", self.wood), ("spruce_", self.wood2)):
            if block.startswith(wood) and block[len(wood):] in WOOD_FURNITURE:
                return to + "_" + block[len(wood):]
        if block == "oak_herringbone_floor":
            return self.floor_wood + "_herringbone_floor"
        if block in self.rugs:
            return self.rugs[block]
        for colour, to in (("red_", self.c1), ("green_", self.c2)):
            if block.startswith(colour) and block[len(colour):] in ("armchair", "sofa", "footstool"):
                return to + "_" + block[len(colour):]
        if block == "stone_chimney":
            return self.chimney_block
        return block

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def room_at(self, x, z, level="main"):
        for name, r in self.rooms.items():
            if r.get("level", "main") == level and r["box"][0] <= x <= r["box"][1] and r["box"][2] <= z <= r["box"][3]:
                return name
        return None

    def base(self, level):
        """Floor y of a level."""
        return self.F if level == "main" else 0

    def free(self, x, z, y, level="main"):
        return ((x, z, level) not in self.reserved and self.get(x, y, z) in (None, mc("air"))
                and self.room_at(x, z, level) is not None)

    def place(self, x, z, y, block, level="main", **props):
        if self.free(x, z, y, level):
            self.put(x, y, z, block, **props)
            return True
        return False

    def rug(self, x, z, block, level="main"):
        """Rugs can go anywhere on an empty floor, even where people walk."""
        y = self.base(level) + 1
        if self.room_at(x, z, level) and self.get(x, y, z) == mc("air"):
            self.put(x, y, z, block)

    def wall_cells(self, room, side):
        """Cells inside a room along one wall, with the facing that points away from that wall."""
        x0, x1, z0, z1 = self.rooms[room]["box"]
        if side == "back":
            return [(x, z1, "north") for x in range(x0, x1 + 1)]
        if side == "front":
            return [(x, z0, "south") for x in range(x0, x1 + 1)]
        if side == "west":
            return [(x0, z, "east") for z in range(z0, z1 + 1)]
        return [(x1, z, "west") for z in range(z0, z1 + 1)]

    def first_free(self, cells, y, level="main"):
        return next((c for c in cells if self.free(c[0], c[1], y, level)), None)

    def mid(self, name):
        x0, x1, z0, z1 = self.rooms[name]["box"]
        return (x0 + x1) // 2, (z0 + z1) // 2

    # ------------------------------------------------------------------ the hill
    def noise(self, x, z, cell, amp, salt):
        def g(i, j):
            return random.Random((i * 73856093) ^ (j * 19349663) ^ (salt * 83492791) ^ self.seed_noise).random()
        fx, fz = x / cell, z / cell
        i, j = math.floor(fx), math.floor(fz)
        tx, tz = fx - i, fz - j
        tx, tz = tx * tx * (3 - 2 * tx), tz * tz * (3 - 2 * tz)
        v = (g(i, j) * (1 - tx) + g(i + 1, j) * tx) * (1 - tz) + (g(i, j + 1) * (1 - tx) + g(i + 1, j + 1) * tx) * tz
        return (v - 0.5) * 2 * amp

    def build_hill(self):
        self.seed_noise = self.rnd.randrange(1 << 30)
        foot = set()
        for r in self.rooms.values():
            if r.get("level", "main") == "main":
                x0, x1, z0, z1 = r["box"]
                foot |= {(x, z) for x in range(x0 - 1, x1 + 2) for z in range(z0 - 1, z1 + 2)}
        foot |= set(self.extra_foot)
        front = [x for (x, z) in foot if z == FZ]
        self.gx0, self.gx1 = min(front), max(front)   # the garden runs the width of the stone front
        xs = [p[0] for p in foot]
        zs = [p[1] for p in foot]
        cx, cz = (min(xs) + max(xs)) / 2, (min(zs) + max(zs)) / 2
        rx, rz = (max(xs) - min(xs)) / 2 + 7, (max(zs) - min(zs)) / 2 + 6
        self.top = {}
        for x in range(self.W):
            for z in range(self.D):
                r = (abs(x - cx) / rx) ** 2.4 + (abs(z - cz) / rz) ** 2.4
                # a low, broad swell rather than a dome: steep enough to cover the rooms, gentle at the edges
                dome = self.hill_height * (1 - r) ** 0.8 if r < 1 else 0
                # rooms always get earth over their ceilings; the hill falls away gently round them
                cover = max([7.5 - self.slope * math.hypot(fx - x, fz - z) for (fx, fz) in foot] +
                            [m + 0.5 - self.slope * math.hypot(fx - x, fz - z) for (fx, fz), m in self.min_height.items()] + [0])
                h = max(dome, cover)
                if h > 0:
                    h += self.noise(x, z, 7, 0.6, 1) + self.noise(x, z, 13, 0.6, 2)
                # fade out toward the plot's edges (and the front) so the hill meets the terrain without a cliff
                edge = min(x, self.W - 1 - x, self.D - 1 - z, z + 1)
                h = min(h, 0.5 + 0.55 * edge)
                if (x, z) in foot:
                    h = max(h, 7)
                h = max(h, self.min_height.get((x, z), 0))
                if z < FZ and self.gx0 <= x <= self.gx1:
                    h = 0   # the garden is dug out of the hill's front
                self.top[(x, z)] = self.F + int(round(h)) if h >= 1 else self.F
        notch = {(x, z) for x in range(self.gx0, self.gx1 + 1) for z in range(FZ)}
        for (x, z), t in self.top.items():
            by_garden = any((x + dx, z + dz) in notch for dx, dz in SIDES.values()) and (x, z) not in notch
            for y in range(self.F, t):
                exposed = any(self.top.get((x + dx, z + dz), self.F) <= y for dx, dz in SIDES.values())
                if by_garden and exposed and y <= self.F + 2 and y < t - 1:
                    # low stone walls hold the bank back round the garden
                    self.put(x, y, z, "mossy_fieldstone" if self.rnd.random() < 0.35 else "fieldstone")
                elif y == t - 1:
                    self.put(x, y, z, mc("grass_block"), snowy="false")
                elif by_garden and exposed:
                    self.put(x, y, z, "turf")       # rooty turf above the garden walls
                else:
                    self.put(x, y, z, mc("dirt"))

    # ------------------------------------------------------------------ rooms
    def dig_rooms(self):
        for level in ("main", "cellar"):
            names = [n for n, r in self.rooms.items() if r.get("level", "main") == level]
            if not names:
                continue
            yb = self.base(level)
            ceil = yb + 5 if level == "main" else yb + 4
            cells = set()
            for n in names:
                x0, x1, z0, z1 = self.rooms[n]["box"]
                cells |= {(x, z) for x in range(x0 - 1, x1 + 2) for z in range(z0 - 1, z1 + 2)}
            for (x, z) in cells:
                room = self.room_at(x, z, level)
                if room:
                    self.put(x, yb, z, FLOORS[self.rooms[room]["kind"]])
                    for y in range(yb + 1, ceil):
                        self.put(x, y, z, mc("air"))
                    # a plaster ceiling crossed by heavy dark beams (boards in the cellar)
                    if (z - self.rooms[room]["box"][2]) % 3 == 0:
                        self.put(x, ceil, z, mc("stripped_dark_oak_log"), axis="x")
                    else:
                        self.put(x, ceil, z, "wattle_and_daub" if level == "main" else mc("spruce_planks"))
                    continue
                near = {self.room_at(x + dx, z + dz, level) for dx, dz in SIDES.values()} - {None}
                self.put(x, yb, z, "fieldstone")
                self.put(x, ceil, z, "turf" if (level == "main" and z == FZ and self.has_front) else mc("spruce_planks"))
                passage_rib = any(self.rooms[n]["kind"] == "passage" and (z - self.rooms[n]["box"][2]) % 3 == 0 for n in near)
                for y in range(yb + 1, ceil):
                    if level == "cellar":
                        self.put(x, y, z, "mossy_fieldstone" if self.rnd.random() < 0.3 else "fieldstone")
                    elif z == FZ and self.has_front:
                        b, props = self.front_block(x, y)
                        self.put(x, y, z, b, **props)
                    elif passage_rib:
                        self.put(x, y, z, mc("stripped_dark_oak_log"), axis="y")   # the passage's timber ribs
                    elif len(near) >= 2:
                        self.put(x, y, z, PARTITION[y - yb])
                    elif not near:
                        self.put(x, y, z, mc("stripped_dark_oak_log"), axis="y")   # corner posts
                    elif y == yb + 1:
                        self.put(x, y, z, mc(self.panel))                          # panelling
                    elif y == ceil - 1:
                        along_x = any(self.room_at(x, z + dz, level) for dz in (-1, 1))
                        self.put(x, y, z, mc("stripped_dark_oak_log"), axis="x" if along_x else "z")
                    else:
                        self.put(x, y, z, "wattle_and_daub")
        self.cove()
        self.cut_doorways()

    def front_block(self, x, y):
        """The front wall of the bank, by style: (block, props).

        stone  - mossy plinth, fieldstone round the doors and windows, rooty turf bank between
        tudor  - plaster panels in a timber frame, braces either side of each door, a dark lintel beam along the top
        brick  - plaster with a ring of brick round each door and brick round the windows, timber lintel
        porch  - plaster and timber like tudor; a gabled porch roof stands out over each door (build_porch)
        """
        F = self.F
        door = min(abs(x - d) for d in self.entrances)
        ring = door == 2 and y <= F + 4 or door <= 1 and y == F + 4
        win = any(wx - 1 <= x <= wx + ww and F + wy - 1 <= y <= F + wy + wh for (wx, wy, ww, wh) in self.windows)
        if self.style == "stone":
            if y == F + 1:
                return "mossy_fieldstone", {}
            if ring or win:
                return ("mossy_fieldstone" if self.rnd.random() < 0.2 else "fieldstone"), {}
            return "turf", {}
        if y == F + 1 and not ring:
            return "fieldstone", {}
        if y == F + 4:
            return mc("stripped_dark_oak_log"), {"axis": "x"}
        if self.style == "brick":
            if ring or win:
                return mc("bricks"), {}
            return "wattle_and_daub", {}
        if ring:
            return mc("stripped_dark_oak_log"), {"axis": "y"}
        if door == 3:
            return ("timber_frame_brace_left" if x < min(self.entrances, key=lambda d: abs(x - d)) else "timber_frame_brace_right"), {}
        return "timber_frame", {}

    def cove(self):
        """Curves the plaster walls up into the ceiling with upside-down stairs (sandstone reads as plaster); on the
        beam rows the curve is dark oak instead, so every beam comes down the wall as a rib, like Bag End's passages."""
        y = self.F + 4
        for name, r in self.rooms.items():
            if r.get("level", "main") != "main":
                continue
            x0, x1, z0, z1 = r["box"]
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    walls = [d for d, (dx, dz) in SIDES.items() if self.room_at(x + dx, z + dz) is None]
                    if not walls:
                        continue
                    rib = (z - z0) % 3 == 0
                    if len(walls) == 1:
                        self.put(x, y, z, mc("dark_oak_stairs" if rib else "smooth_sandstone_stairs"), facing=walls[0], half="top",
                                 shape="straight", waterlogged="false")
                    else:
                        self.put(x, y, z, mc("stripped_dark_oak_log") if rib else mc("smooth_sandstone"), **({"axis": "y"} if rib else {}))

    def cut_doorways(self):
        """Openings between rooms: two or three wide ones are three high with a rounded top, one wide ones two high.
        Each is framed - dark timber posts and a lintel, or stone pillars, depending on the variant."""
        F = self.F
        openings = {(x, z) for (x0, z0, x1, z1) in self.doorways for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)}
        for (x0, z0, x1, z1) in self.doorways:
            cells = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)]
            along_x = x1 > x0 or (x0 == x1 and z0 == z1 and self.room_at(x0, z0 - 1) is not None)
            h = 3 if len(cells) >= 2 else 2
            for (x, z) in cells:
                near = sorted({self.room_at(x + dx, z + dz) for dx, dz in SIDES.values()} - {None})
                for y in range(F + 1, F + 1 + h):
                    self.put(x, y, z, mc("air"))
                self.put(x, F, z, FLOORS[self.rooms[near[0]]["kind"]])
                self.reserved.add((x, z, "main"))
                for dx, dz in SIDES.values():
                    self.reserved.add((x + dx, z + dz, "main"))
                self.put(x, F + 1 + h, z, mc("stripped_dark_oak_log"), axis="x" if along_x else "z")   # lintel
            if h == 3:
                lo, hi = cells[0], cells[-1]
                self.put(lo[0], F + 3, lo[1], mc("dark_oak_stairs"), facing="west" if along_x else "north", half="top", shape="straight",
                         waterlogged="false")
                self.put(hi[0], F + 3, hi[1], mc("dark_oak_stairs"), facing="east" if along_x else "south", half="top", shape="straight",
                         waterlogged="false")
            ends = [(x0 - 1, z0), (x1 + 1, z1)] if along_x else [(x0, z0 - 1), (x1, z1 + 1)]
            for (x, z) in ends:
                if self.room_at(x, z) is None and (x, z) not in openings:
                    for y in range(F + 1, F + 2 + h):
                        if self.frames == "wood":
                            self.put(x, y, z, mc("stripped_dark_oak_log"), axis="y")
                        else:
                            self.put(x, y, z, "mossy_fieldstone" if self.rnd.random() < 0.3 else "fieldstone")

    # ------------------------------------------------------------------ front
    def build_front(self):
        F = self.F
        for d, (block, shape) in zip(self.entrances, self.doors * len(self.entrances)):
            hinge = self.rnd.choice(["left", "right"])
            for dx in range(3):
                for dy in range(3):
                    self.put(d - 1 + dx, F + 1 + dy, FZ, block, facing="north", x=dx, y=dy, open="false", powered="false", hinge=hinge)
            for dx in (-1, 0, 1):
                self.reserved.add((d + dx, FZ + 1, "main"))
                self.reserved.add((d + dx, FZ + 2, "main"))
        win = "round_window" if self.door[1] == "round" else "octagonal_window"
        for (wx, wy, ww, wh) in self.windows:
            for i in range(ww):
                for j in range(wh):
                    self.put(wx + i, F + wy + j, FZ, win, facing="north", gw=ww, gh=wh, gx=i, gy=j)
        g0, g1 = self.gx0, self.gx1
        for x in range(g0, g1 + 1):
            for z in range(0, FZ):
                self.put(x, F, z, mc("grass_block"), snowy="false")
                for y in range(F + 1, F + 8):
                    self.put(x, y, z, mc("air"))
        # flagstone paths from each gate to its door, widening at the step
        for d in self.entrances:
            for z in range(0, FZ):
                self.put(d, F, z, "garden_path", facing="north")
            self.put(d - 1, F, FZ - 1, "garden_path", facing="north")
            self.put(d + 1, F, FZ - 1, "garden_path", facing="north")
        if self.style == "porch":
            for d in self.entrances:
                self.build_porch(d)
        # flower beds along the front (some tall), flower boxes under windows that sit above the ground
        under = {wx + i for (wx, wy, ww, wh) in self.windows if wy >= 1 for i in range(ww)}
        beds = ["poppy", "allium", "oxeye_daisy", "cornflower", "azure_bluet", "lily_of_the_valley", "red_tulip", "pink_tulip"]
        tall = ["rose_bush", "peony", "lilac"]
        for x in range(g0 + 1, g1):
            if min(abs(x - d) for d in self.entrances) <= 1 or self.get(x, F + 1, FZ - 1) != mc("air"):
                continue
            if x in under:
                self.put(x, F + 1, FZ - 1, "flower_box", facing="north")
            elif min(abs(x - d) for d in self.entrances) == 2 and self.style != "porch":
                self.put(x, F + 1, FZ - 1, "potted_lavender", facing="north")
            elif self.rnd.random() < 0.3:
                t = self.rnd.choice(tall)
                self.put(x, F + 1, FZ - 1, mc(t), half="lower")
                self.put(x, F + 2, FZ - 1, mc(t), half="upper")
            else:
                self.put(x, F + 1, FZ - 1, mc(self.rnd.choice(beds)))
        # picket fence with a gate, lantern and mailbox for each home, and fences between neighbours' gardens
        fence = [(x, 0) for x in range(g0, g1 + 1)] + [(g0, z) for z in range(1, FZ)] + [(g1, z) for z in range(1, FZ)]
        for a, b in zip(self.entrances, self.entrances[1:]):
            fence += [((a + b) // 2, z) for z in range(1, FZ - 1)]
        for (x, z) in fence:
            if z == 0 and x in self.entrances:
                self.put(x, F + 1, z, mc("oak_fence_gate"), facing="north", open="false", in_wall="false", powered="false")
            else:
                self.put(x, F + 1, z, mc("oak_fence"))
        for x in {g0, g1} | {d - 1 for d in self.entrances}:
            self.put(x, F + 2, 0, mc("lantern"), hanging="false", waterlogged="false")
        for d in self.entrances:
            self.put(d + 2, F + 1, 1, mc("oak_fence"))
            self.put(d + 2, F + 2, 1, mc("barrel"), facing="north", open="false")   # the mailbox
        if self.sign:
            self.put(self.cx - 2, F + 1, 1, mc("oak_sign"), rotation="8", waterlogged="false")
            self.sign_pos = (self.cx - 2, F + 1, 1)
        spots = [(x, z) for x in range(g0 + 1, g1) for z in (1, 2)
                 if min(abs(x - d) for d in self.entrances) > 2 and self.get(x, F + 1, z) == mc("air")]
        self.rnd.shuffle(spots)
        if self.veg and len(self.entrances) == 1:
            # a little vegetable patch round a water hole
            vx = g0 + 2
            self.put(vx, F, 1, mc("water"), level="0")
            for (x, z) in ((vx - 1, 1), (vx + 1, 1), (vx - 1, 2), (vx, 2), (vx + 1, 2)):
                crop = self.rnd.choice(list(CROPS))
                self.put(x, F, z, mc("farmland"), moisture="7")
                self.put(x, F + 1, z, mc(crop), age=self.rnd.randint(1, CROPS[crop]))
            self.put(vx + 2, F + 1, 1, mc("composter"), level="4")
            spots = [p for p in spots if abs(p[0] - vx) > 2]
        # a pumpkin cart, a bench, an outdoor table, loose pumpkins
        extras = [("garden_cart", {"facing": "east"}), ("oak_bench", {"facing": "north"}), (mc("pumpkin"), {}), (mc("pumpkin"), {})]
        if self.rnd.random() < 0.6:
            extras.append(("oak_table", {"facing": "north"}))
        for (x, z), (b, props) in zip(spots, extras):
            if self.get(x, F, z) == mc("grass_block"):
                self.put(x, F + 1, z, b, **props)
        for x in range(g0 + 1, g1):
            for z in range(1, FZ - 1):
                if self.get(x, F, z) == mc("grass_block") and self.get(x, F + 1, z) == mc("air") \
                        and min(abs(x - d) for d in self.entrances) > 1 and self.rnd.random() < 0.22:
                    self.put(x, F + 1, z, mc(self.rnd.choice(["grass", "grass", "poppy", "dandelion", "oxeye_daisy", "cornflower"])))

    def build_porch(self, d):
        """A gabled timber porch roof over the door on two posts, with lanterns under the eaves."""
        F = self.F
        for z in (FZ - 2, FZ - 1):
            for dx in range(-3, 4):
                y = F + 4 + min(2, 3 - abs(dx))
                if dx == 0:
                    self.put(d, y, z, mc("dark_oak_planks"))
                else:
                    self.put(d + dx, y, z, mc("dark_oak_stairs"), facing="east" if dx < 0 else "west", half="bottom", shape="straight",
                             waterlogged="false")
        for dx in (-3, 3):
            for y in range(F + 1, F + 4):
                self.put(d + dx, y, FZ - 2, mc("dark_oak_fence"))
            self.put(d + dx, F + 1, FZ - 1, mc("air"))
        for dx in (-2, 2):
            self.put(d + dx, F + 4, FZ - 1, mc("lantern"), hanging="true", waterlogged="false")

    # ------------------------------------------------------------------ furnishing
    def furnish(self):
        for name, r in self.rooms.items():
            if r["kind"] in CHANDELIER_ROOMS and r.get("level", "main") == "main":
                x0, x1, z0, z1 = r["box"]
                if x1 - x0 >= 4 and z1 - z0 >= 4:
                    mx, mz = self.mid(name)
                    self.put(mx, self.F + 4, mz, "chandelier", facing="north")
            getattr(self, "room_" + r["kind"])(name, r)

    def candles(self, x, z, y):
        self.put(x, y, z, mc("candle"), candles=str(self.rnd.randint(2, 4)), lit="true", waterlogged="false")

    def sconce(self, name, side, index=None, level="main"):
        y = self.base(level) + 3
        cells = self.wall_cells(name, side)
        i = len(cells) // 2 if index is None else min(index, len(cells) - 1)
        for c in cells[i:] + cells[:i]:
            if self.place(c[0], c[1], y, "iron_sconce", level, facing=c[2]):
                return

    def herbs(self, name, n, level="main"):
        """Bundles hang just in from the walls (the coving fills the edge), never over a table or bed."""
        x0, x1, z0, z1 = self.rooms[name]["box"]
        y = self.base(level) + 4
        kitchen = self.rooms[name]["kind"] in ("kitchen", "larder")
        ring = [(x, z) for x in range(x0 + 1, x1) for z in range(z0 + 1, z1) if x in (x0 + 1, x1 - 1) or z in (z0 + 1, z1 - 1)]
        self.rnd.shuffle(ring)
        for (x, z) in ring:
            if n <= 0:
                return
            below = self.get(x, y - 3, z) or ""
            if below != mc("air") and "rug" not in below and "quilt" not in below:
                continue
            if self.place(x, z, y, self.rnd.choice(["dried_herbs", "hanging_pots"]) if kitchen else "dried_herbs", level, facing="north"):
                n -= 1

    def hearth(self, x, z, facing):
        y = self.F + 1
        self.put(x, y, z, "cottage_hearth", facing=facing, lit="true")
        self.chimney(x, z)

    def chimney(self, x, z):
        for yy in range(self.F + 2, self.top[(x, z)] + 2):
            self.put(x, yy, z, "stone_chimney")

    def room_entry(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        for z in range(z0, z1 + 1):
            for x in (self.cx - 1, self.cx, self.cx + 1):
                self.rug(x, z, "red_woven_rug")
        c = self.first_free(self.wall_cells(name, "west")[1:], y)
        if c:
            self.put(c[0], y, c[1], "oak_bench", facing="east")
        c = self.first_free(self.wall_cells(name, "east")[1:], y)
        if c:
            self.put(c[0], y, c[1], "oak_nightstand", facing="west")
            self.put(c[0], y + 1, c[1], "firefly_jar", facing="west")
        for (x, z) in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)):
            self.place(x, z, y, "potted_lavender", facing="south")
        self.sconce(name, "west")
        self.sconce(name, "east")
        self.herbs(name, 1)

    def room_passage(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx = (x0 + x1) // 2
        for z in range(z0, z1 + 1):
            self.rug(mx, z, "red_woven_rug")
        for i, z in enumerate(range(z0 + 1, z1, 3)):
            self.sconce(name, "west" if i % 2 == 0 else "east", z - z0)
        things = ["potted_lavender", "oak_nightstand", "potted_lavender", "oak_bench"]
        for i, z in enumerate(range(z0 + 2, z1, 4)):
            east = i % 2 == 0
            x, f = (x1, "west") if east else (x0, "east")
            choice = things[i % len(things)]
            if self.place(x, z, y, choice, facing=f) and choice == "oak_nightstand":
                self.put(x, y + 1, z, "candelabra", facing=f)

    def room_parlour(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx, _ = self.mid(name)
        self.hearth(mx, z1, "north")
        self.place(mx - 1, z1, y, "firewood_stack", facing="north")
        if self.place(mx + 1, z1, y, "oak_nightstand", facing="north"):
            self.put(mx + 1, y + 1, z1, "candelabra", facing="north")
        for x in range(mx - 1, mx + 2):
            self.rug(x, z1 - 1, "red_woven_rug")
            self.rug(x, z1 - 2, "red_woven_rug")
        self.place(mx - 1, z1 - 2, y, "red_armchair", facing="south")
        self.place(mx + 1, z1 - 2, y, "green_armchair", facing="south")
        self.place(mx, z1 - 3, y, "oak_coffee_table", facing="north") and self.put(mx, y + 1, z1 - 3, "teapot", facing="north")
        for c in self.wall_cells(name, "west")[1:3]:
            if self.place(c[0], c[1], y, "oak_bookshelf", facing=c[2]):
                self.put(c[0], y + 1, c[1], "oak_bookshelf", facing=c[2])
        for (x, z) in ((x0, z0), (x1, z0)):
            self.place(x, z, y, "potted_lavender", facing="south")
        self.sconce(name, "east")
        self.herbs(name, 1)

    def room_sitting(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx, _ = self.mid(name)
        for x, part in ((mx - 1, "left"), (mx, "middle"), (mx + 1, "right")):
            self.place(x, z1, y, "green_sofa", facing="north", part=part)
        for x in range(mx - 1, mx + 2):
            self.rug(x, z1 - 1, "green_woven_rug")
            self.rug(x, z1 - 2, "green_woven_rug")
        self.place(mx, z1 - 2, y, "oak_coffee_table", facing="north") and self.put(mx, y + 1, z1 - 2, "tankards", facing="north")
        self.place(mx - 2, z1 - 2, y, "red_armchair", facing="east")
        self.place(mx + 2, z1 - 2, y, "red_armchair", facing="west")
        for c in self.wall_cells(name, "east")[1:3]:
            if self.place(c[0], c[1], y, "spruce_bookshelf", facing=c[2]):
                self.put(c[0], y + 1, c[1], "spruce_bookshelf", facing=c[2])
        for (x, z) in ((x0, z0), (x1, z0)):
            self.place(x, z, y, "potted_lavender", facing="south")
        self.sconce(name, "west")
        self.herbs(name, 1)

    def room_library(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx, mz = self.mid(name)
        for side in ("back", "west", "east"):
            for c in self.wall_cells(name, side):
                if self.place(c[0], c[1], y, "oak_bookshelf", facing=c[2]):
                    self.put(c[0], y + 1, c[1], "oak_bookshelf", facing=c[2])
        for x in range(mx - 1, mx + 2):
            for z in range(mz - 1, mz + 1):
                self.rug(x, z, "blue_woven_rug")
        if self.place(mx, mz, y, "oak_writing_desk", facing="south"):
            self.put(mx, y + 1, mz, "candelabra", facing="south")
            self.place(mx, mz - 1, y, "oak_chair", facing="north")
        self.place(x0 + 1, z0, y, "red_armchair", facing="south")
        self.sconce(name, "front")

    def room_dining(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx, mz = self.mid(name)
        dishes = ["candles", "berry_pie", "bread_basket", "cheese_wheel", "candles", "teapot"]
        for i, z in enumerate(range(z0 + 1, z1)):
            if self.place(mx, z, y, "oak_table", facing="north"):
                if dishes[i % len(dishes)] == "candles":
                    self.candles(mx, z, y + 1)
                else:
                    self.put(mx, y + 1, z, dishes[i % len(dishes)], facing="north")
                self.place(mx - 1, z, y, "oak_chair", facing="east")
                self.place(mx + 1, z, y, "oak_chair", facing="west")
        c = self.first_free(self.wall_cells(name, "back"), y)
        if c:
            self.put(c[0], y, c[1], "oak_dresser", facing=c[2])
        self.sconce(name, "west")
        self.sconce(name, "east")

    def room_kitchen(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        back = [x for x in range(x0 + 1, x1) if (x, z1, "main") not in self.reserved]
        hx, sx = back[0], back[-1]
        self.hearth(hx, z1, "north")
        if sx - hx >= 2:
            self.put(sx, y, z1, "iron_stove", facing="north", lit="true")
            self.chimney(sx, z1)
        self.place(x0, z1, y, "firewood_stack", facing="east")
        food = ["teapot", "apple_basket", "stew_pot", "cheese_wheel", "berry_pie", "bread_basket"]
        k = 0
        for c in self.wall_cells(name, "west")[:-1]:
            if self.place(c[0], c[1], y, "oak_kitchen_counter", facing="east"):
                if k % 2 == 0:
                    self.put(c[0], y + 1, c[1], food[(k // 2) % len(food)], facing="east")
                k += 1
        for block in ("oak_cupboard", "keg"):
            c = self.first_free(list(reversed(self.wall_cells(name, "east"))), y)
            if c:
                self.put(c[0], y, c[1], block, facing="west")
        mx, mz = self.mid(name)
        if self.place(mx, mz, y, "oak_table", facing="north"):
            self.put(mx, y + 1, mz, "bread_basket", facing="north")
            self.place(mx, mz - 1, y, "oak_stool", facing="south")
        if self.place(mx + 1, mz, y, "oak_table", facing="north"):
            self.candles(mx + 1, mz, y + 1)
        self.sconce(name, "east")
        self.herbs(name, 2)

    def room_pantry(self, name, r):
        y = self.F + 1
        stocks = ["cheese_wheel", "apple_basket", "bread_basket", "berry_pie"]
        k = 0
        for c in self.wall_cells(name, "back"):
            if self.place(c[0], c[1], y, "wooden_crate", facing=c[2]):
                self.put(c[0], y + 1, c[1], stocks[k % 4], facing=c[2])
                k += 1
        for c in self.wall_cells(name, "west")[1:-1]:
            self.place(c[0], c[1], y, "oak_cupboard", facing=c[2])
        # shelves of jars two high on the side walls, a barrel and pumpkins
        for side in ("west", "east"):
            for c in self.wall_cells(name, side)[1:-1]:
                for yy in (y + 1, y + 2):
                    if self.get(c[0], yy, c[1]) == mc("air") and self.get(c[0], y, c[1]) != mc("air"):
                        self.put(c[0], yy, c[1], "oak_wall_shelf", facing=c[2])
        for c in self.wall_cells(name, "east")[1:-1]:
            if self.place(c[0], c[1], y, mc("barrel"), facing="up", open="false"):
                self.put(c[0], y + 1, c[1], mc("pumpkin"))
                break
        self.sconce(name, "east")
        self.herbs(name, 2)

    def room_larder(self, name, r):
        y = self.F + 1
        for c in self.wall_cells(name, "front"):
            if c[0] % 2:
                self.place(c[0], c[1], y, "keg", facing=c[2])
            else:
                self.place(c[0], c[1], y, mc("barrel"), facing="up", open="false")
        for c in self.wall_cells(name, "west")[1:-1]:
            if self.place(c[0], c[1], y, "wooden_crate", facing=c[2]):
                self.put(c[0], y + 1, c[1], "cheese_wheel", facing=c[2])
        self.sconce(name, "east", 1)
        self.herbs(name, 3)

    def bed(self, head, foot, facing):
        self.put(foot[0], self.F + 1, foot[1], mc("red_bed"), facing=facing, part="foot", occupied="false")
        self.put(head[0], self.F + 1, head[1], mc("red_bed"), facing=facing, part="head", occupied="false")
        for (x, z) in (head, foot):
            self.reserved.add((x, z, "main"))

    def room_bedroom(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx, _ = self.mid(name)
        # the bed's head against the back wall, a nightstand either side
        self.bed((mx, z1), (mx, z1 - 1), "south")
        if self.place(mx - 1, z1, y, "oak_nightstand", facing="north"):
            self.put(mx - 1, y + 1, z1, "candelabra", facing="north")
        if self.place(mx + 1, z1, y, "oak_nightstand", facing="north"):
            self.put(mx + 1, y + 1, z1, "firefly_jar", facing="north")
        for x in range(mx - 1, mx + 2):
            self.rug(x, z1 - 2, "patchwork_quilt")
        c = self.first_free(self.wall_cells(name, "east")[1:-1], y)
        if c:
            self.put(c[0], y, c[1], "oak_dresser", facing="west")
        for (x, z, f) in ((x0, z0, "east"), (x1, z0, "west"), (x0, z1, "east")):
            if self.place(x, z, y, "oak_rocking_chair", facing=f):
                break
        c = self.first_free(self.wall_cells(name, "west")[1:-1], y + 2)
        if c:
            self.put(c[0], y + 2, c[1], "oak_wall_shelf", facing="east")
        self.sconce(name, "east", 0)

    def room_guest(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        _, mz = self.mid(name)
        # a bed head-to-wall along the east side
        self.bed((x1, mz), (x1 - 1, mz), "east")
        if self.place(x1, mz - 1, y, "spruce_nightstand", facing="west"):
            self.put(x1, y + 1, mz - 1, "firefly_jar", facing="west")
        for z in range(mz - 1, mz + 2):
            self.rug(x1 - 2, z, "green_woven_rug")
        c = self.first_free(self.wall_cells(name, "back"), y)
        if c:
            self.put(c[0], y, c[1], "oak_dresser", facing="north")
        self.sconce(name, "west")

    def room_study(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        mx, _ = self.mid(name)
        if self.place(mx, z1, y, "oak_writing_desk", facing="north"):
            self.put(mx, y + 1, z1, "candelabra", facing="north")
            self.place(mx, z1 - 1, y, "oak_chair", facing="south")
        for side in ("west", "east"):
            for c in self.wall_cells(name, side)[1:-1]:
                if self.place(c[0], c[1], y, "spruce_bookshelf", facing=c[2]):
                    self.put(c[0], y + 1, c[1], "spruce_bookshelf", facing=c[2])
        for x in range(mx - 1, mx + 2):
            self.rug(x, z1 - 2, "blue_woven_rug")
        self.place(x0, z1, y, "red_armchair", facing="east")
        self.place(x1, z1, y, "potted_lavender", facing="west")
        c = self.first_free(self.wall_cells(name, "back"), y + 2)
        if c:
            self.put(c[0], y + 2, c[1], "oak_wall_shelf", facing="north")
        self.sconce(name, "front")

    def room_bath(self, name, r):
        y = self.F + 1
        x0, x1, z0, z1 = r["box"]
        # a wash tub of two water cauldrons in a back corner, a mat, a stool and towels on a shelf
        self.place(x1, z1, y, mc("water_cauldron"), level="3")
        self.place(x1 - 1, z1, y, mc("water_cauldron"), level="3")
        self.rug(x1 - 1, z1 - 1, mc("white_carpet"))
        self.rug(x1, z1 - 1, mc("white_carpet"))
        self.place(x0, z1, y, "oak_stool", facing="east")
        self.place(x0, z0, y, "potted_lavender", facing="south")
        c = self.first_free(self.wall_cells(name, "back"), y + 2)
        if c:
            self.put(c[0], y + 2, c[1], "oak_wall_shelf", facing="north")
        self.sconce(name, "west")
        self.herbs(name, 1)

    def room_cellar(self, name, r):
        y = 1
        for c in self.wall_cells(name, "west"):
            self.place(c[0], c[1], y, "keg", "cellar", facing=c[2])
        for c in self.wall_cells(name, "front"):
            if self.place(c[0], c[1], y, "wooden_crate", "cellar", facing=c[2]) and self.rnd.random() < 0.5:
                self.place(c[0], c[1], y + 1, mc("barrel"), "cellar", facing="up", open="false")
        for c in self.wall_cells(name, "east")[:4]:
            self.place(c[0], c[1], y, "firewood_stack", "cellar", facing=c[2])
        self.sconce(name, "back", 2, level="cellar")
        self.sconce(name, "front", 2, level="cellar")
        self.sconce(name, "east", 5, level="cellar")

    # ------------------------------------------------------------------ stairs down to the cellar
    def build_stairs(self):
        """Stairs descend toward -x from (xt, F, z) to the cellar floor, with a rail along the hole they leave."""
        if not self.stairs:
            return
        xt, z = self.stairs
        F = self.F
        for i in range(F):
            x, ys = xt - i, F - i
            for yy in range(ys + 1, ys + 4):
                self.put(x, yy, z, mc("air"))
            self.put(x, ys, z, mc("spruce_stairs"), facing="east", half="bottom", shape="straight", waterlogged="false")
            self.reserved.add((x, z, "main"))
            self.reserved.add((x, z, "cellar"))
        # keep a way to the top step clear, and room to step off at the bottom
        for (x, zz) in ((xt + 1, z), (xt + 1, z - 1), (xt, z - 1)):
            self.reserved.add((x, zz, "main"))
        for (x, zz) in ((xt - F, z), (xt - F - 1, z), (xt - F, z - 1)):
            self.reserved.add((x, zz, "cellar"))
        for x in range(xt - F + 2, xt):
            self.put(x, F + 1, z - 1, mc("oak_fence"))

    # ------------------------------------------------------------------ hilltop
    def hilltop(self):
        chim = {(x, z) for (x, y, z), b in self.blocks.items() if b[0].endswith("_chimney")}
        for (x, z), t in self.top.items():
            if t > self.F and self.get(x, t - 1, z) == mc("grass_block") and self.get(x, t, z) is None and (x, z) not in chim:
                roll = self.rnd.random()
                if roll < 0.025:
                    self.put(x, t, z, mc(self.rnd.choice(["poppy", "dandelion", "cornflower", "oxeye_daisy"])))
                elif roll < 0.14:
                    self.put(x, t, z, mc("grass"))

    # ------------------------------------------------------------------ joined-up states and loot
    def finish(self):
        solid = {mc("dirt"), mc("grass_block"), mc("spruce_planks"), mc("stripped_dark_oak_log"), mc("stripped_spruce_log"),
                 NS + ":fieldstone", NS + ":mossy_fieldstone", NS + ":wattle_and_daub", NS + ":turf"} | {NS + ":" + t for t in TIMBER}
        dirs = {"north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
        for (x, y, z), (b, props) in list(self.blocks.items()):
            name = b.split(":")[1]
            if b.startswith(NS) and name in TIMBER:
                for d, (dx, dy, dz) in dirs.items():
                    n = self.get(x + dx, y + dy, z + dz)
                    props[d] = "true" if n and n.startswith(NS) and n.split(":")[1] in TIMBER else "false"
            elif b.startswith(NS) and name.endswith("_chimney"):
                props["top"] = "false" if self.get(x, y + 1, z) == b else "true"
                for d in SIDES:
                    dx, dy, dz = dirs[d]
                    n = self.get(x + dx, y + dy, z + dz)
                    props[d] = "true" if n in solid or n == b else "false"
            elif b == mc("oak_fence"):
                for d in SIDES:
                    dx, dy, dz = dirs[d]
                    n = self.get(x + dx, y + dy, z + dz)
                    props[d] = "true" if n in (mc("oak_fence"), mc("oak_fence_gate")) or n in solid else "false"
                props["waterlogged"] = "false"
        self.nbt = {}
        for pos, (b, props) in self.blocks.items():
            name = b.split(":")[1]
            table = next((t for suffix, t in LOOT.items() if name.endswith(suffix)), None)
            if b.startswith(NS) and table:
                self.nbt[pos] = {"id": ("string", NS + ":cupboard"), "LootTable": ("string", "%s:chests/%s" % (NS, table))}
        if self.sign:
            lines = ['{"text":"No admittance"}', '{"text":"except on"}', '{"text":"party business"}', '{"text":""}']
            text = ("compound", {"messages": ("list", ("string", lines)), "color": ("string", "black"), "has_glowing_text": ("byte", 0)})
            self.nbt[self.sign_pos] = {"id": ("string", mc("sign")), "front_text": text, "back_text": text, "is_waxed": ("byte", 1)}

    # ------------------------------------------------------------------ can you get everywhere?
    def passable(self, x, y, z):
        b = self.blocks.get((x, y, z))
        if b is None:
            return z < FZ and y > self.F       # open air in front of the hill
        name = b[0].split(":")[1]
        return name == "air" or name in PLANTS or any(t in name for t in WALK_THROUGH)

    def standable(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return not self.passable(x, y, z) and not (b and ("fence" in b[0] and "gate" not in b[0]))

    def walkable(self, x, y, z):
        return self.passable(x, y, z) and self.passable(x, y + 1, z) and self.standable(x, y - 1, z)

    def reach(self):
        starts = [(d, self.F + 1, 1) for d in self.entrances]
        for start in starts:
            assert self.walkable(*start), "can't stand inside the garden gate at %s" % (start,)
        seen = set(starts)
        q = deque(starts)
        while q:
            x, y, z = q.popleft()
            for dx, dz in SIDES.values():
                for dy in (0, 1, -1):
                    n = (x + dx, y + dy, z + dz)
                    if n in seen or not (0 <= n[0] < self.W and 0 <= n[2] < self.D and 0 < n[1] < self.H - 1):
                        continue
                    if dy == 1 and not self.passable(x, y + 2, z):
                        continue
                    if self.walkable(*n):
                        seen.add(n)
                        q.append(n)
                        break
        return seen

    def check_reachable(self):
        seen = self.reach()
        # a dead-end nook of a cell or two behind furniture gets a pot plant rather than being left as a gap
        for name, r in self.rooms.items():
            level = r.get("level", "main")
            y = self.base(level) + 1
            x0, x1, z0, z1 = r["box"]
            stuck = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)
                     if self.walkable(x, y, z) and (x, y, z) not in seen]
            if 0 < len(stuck) <= 2:
                for (x, z) in stuck:
                    self.put(x, y, z, "potted_lavender", facing="north")
        seen = self.reach()
        problems = []
        for name, r in self.rooms.items():
            level = r.get("level", "main")
            y = self.base(level) + 1
            x0, x1, z0, z1 = r["box"]
            cells = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if self.walkable(x, y, z)]
            stuck = [(x, z) for (x, z) in cells if (x, y, z) not in seen]
            if not cells or len(stuck) == len(cells):
                problems.append("%s: can't get in" % name)
            elif stuck:
                problems.append("%s: cut-off floor at %s" % (name, stuck))
        for (x0, z0, x1, z1) in self.doorways:
            if (x0, self.F + 1, z0) not in seen:
                problems.append("doorway %s unreachable" % ((x0, z0, x1, z1),))
        if problems:
            raise SystemExit("%s / %s %s:\n  " % (self.name, self.door[0], self.style) + "\n  ".join(problems))

    def build(self):
        self.build_hill()
        self.dig_rooms()
        self.build_front()
        self.build_stairs()
        self.furnish()
        self.hilltop()
        self.finish()
        self.check_reachable()
        return self


# ---------------------------------------------------------------------------------------------------- layouts
# boxes are room interiors (x0, x1, z0, z1); doorways are wall segments (x0, z0, x1, z1); windows (x, y above floor, w, h)
G, R, B, Y = ("green_hobbit_door", "round"), ("red_hobbit_door", "round"), ("blue_hobbit_door", "round"), ("yellow_hobbit_door", "round")
O, SO = ("oak_hobbit_door", "round"), ("spruce_octagonal_door", "octagon")
DO, GO = ("dark_oak_octagonal_door", "octagon"), ("green_octagonal_door", "octagon")


def terrace_rooms():
    """Three small homes side by side in one bank, like Bagshot Row: each a front room with a door, two rooms behind."""
    rooms, doorways, windows = {}, [], []
    plan = [("parlour", "bedroom", "pantry"), ("kitchen", "bedroom", "bath"), ("sitting", "bedroom", "study")]
    for k, (d, (front, left, right)) in enumerate(zip((8, 20, 32), plan)):
        rooms["front%d" % k] = {"kind": front, "box": (d - 4, d + 4, 5, 9)}
        rooms["left%d" % k] = {"kind": left, "box": (d - 4, d - 1, 11, 15)}
        rooms["right%d" % k] = {"kind": right, "box": (d + 1, d + 4, 11, 15)}
        doorways += [(d - 3, 10, d - 2, 10), (d + 2, 10, d + 3, 10)]
        windows += [(d - 3, 2, 2, 2), (d + 2, 2, 2, 2)]
    return rooms, doorways, windows


_T_ROOMS, _T_DOORWAYS, _T_WINDOWS = terrace_rooms()

LAYOUTS = {
    "nook": dict(
        name="nook", W=17, H=15, D=16, F=0, pad=13, pad_back=12, cx=8, hill_height=6.5, veg=False, sign=False, stairs=None,
        rooms={"parlour": {"kind": "parlour", "box": (4, 12, 5, 9)},
               "bedroom": {"kind": "bedroom", "box": (4, 7, 11, 14)},
               "pantry": {"kind": "pantry", "box": (9, 12, 11, 14)}},
        doorways=[(5, 10, 6, 10), (10, 10, 11, 10)],
        windows=[(4, 2, 2, 2), (11, 1, 2, 3)],
        variants=[(G, "stone"), (R, "porch"), (Y, "tudor"), (B, "brick"), (SO, "porch"), (GO, "tudor")]),
    "terrace": dict(
        name="terrace", W=41, H=16, D=18, F=0, pad=11, pad_back=12, cx=20, entrances=[8, 20, 32], hill_height=8, veg=False,
        sign=False, stairs=None, rooms=_T_ROOMS, doorways=_T_DOORWAYS, windows=_T_WINDOWS,
        variants=[([R, G, Y], "tudor"), ([G, R, B], "brick"), ([Y, B, R], "porch"), ([O, G, R], "stone")]),
    "burrow": dict(
        name="burrow", W=21, H=17, D=18, F=0, pad=13, pad_back=12, cx=10, hill_height=7.5, veg=False, sign=False, stairs=None,
        rooms={"entry": {"kind": "entry", "box": (7, 13, 5, 9)},
               "kitchen": {"kind": "kitchen", "box": (1, 5, 5, 9)},
               "bedroom": {"kind": "bedroom", "box": (15, 19, 5, 9)},
               "parlour": {"kind": "parlour", "box": (8, 12, 11, 15)},
               "pantry": {"kind": "pantry", "box": (1, 5, 11, 14)}},
        doorways=[(6, 6, 6, 7), (14, 6, 14, 7), (9, 10, 11, 10), (2, 10, 3, 10)],
        windows=[(7, 2, 1, 2), (13, 2, 1, 2), (2, 2, 2, 2), (16, 2, 2, 2)],
        variants=[(O, "stone"), (R, "brick"), (SO, "tudor"), (GO, "porch"), (Y, "porch"), (B, "stone")]),
    "hobbit_hole": dict(
        name="hobbit_hole", W=33, H=18, D=33, F=0, pad=12, pad_back=11, cx=16, hill_height=9.5, veg=True, sign=False, stairs=None,
        rooms={"sitting": {"kind": "sitting", "box": (5, 11, 5, 10)},
               "entry": {"kind": "entry", "box": (13, 19, 5, 10)},
               "kitchen": {"kind": "kitchen", "box": (21, 27, 5, 10)},
               "passage": {"kind": "passage", "box": (15, 17, 11, 24)},
               "dining": {"kind": "dining", "box": (9, 13, 12, 16)},
               "bedroom": {"kind": "bedroom", "box": (9, 13, 18, 22)},
               "pantry": {"kind": "pantry", "box": (19, 23, 12, 15)},
               "bath": {"kind": "bath", "box": (19, 23, 17, 20)},
               "guest": {"kind": "guest", "box": (19, 23, 22, 26)},
               "study": {"kind": "study", "box": (13, 17, 26, 30)}},
        doorways=[(12, 7, 12, 8), (20, 7, 20, 8), (14, 13, 14, 14), (14, 19, 14, 20), (18, 13, 18, 14), (18, 18, 18, 19),
                  (18, 22, 18, 23), (15, 25, 16, 25), (22, 11, 23, 11)],
        windows=[(7, 1, 3, 3), (14, 2, 1, 2), (18, 2, 1, 2), (23, 2, 2, 2)],
        variants=[(G, "brick"), (R, "porch"), (B, "tudor"), (Y, "stone"), (O, "porch"), (GO, "brick")]),
    "smial": dict(
        name="smial", W=41, H=24, D=43, F=5, pad=11, pad_back=10, cx=20, hill_height=11, veg=True, sign=True, stairs=(10, 22),
        rooms={"parlour": {"kind": "parlour", "box": (8, 14, 5, 10)},
               "entry": {"kind": "entry", "box": (16, 24, 5, 10)},
               "sitting": {"kind": "sitting", "box": (26, 32, 5, 10)},
               "passage": {"kind": "passage", "box": (19, 21, 11, 34)},
               "dining": {"kind": "dining", "box": (13, 17, 12, 16)},
               "kitchen": {"kind": "kitchen", "box": (13, 17, 18, 22)},
               "pantry": {"kind": "pantry", "box": (13, 17, 24, 27)},
               "guest": {"kind": "guest", "box": (13, 17, 29, 33)},
               "study": {"kind": "study", "box": (23, 27, 12, 16)},
               "bedroom": {"kind": "bedroom", "box": (23, 27, 18, 22)},
               "bath": {"kind": "bath", "box": (23, 27, 24, 27)},
               "library": {"kind": "library", "box": (23, 27, 29, 33)},
               "larder": {"kind": "larder", "box": (7, 11, 18, 22)},
               "dressing": {"kind": "guest", "box": (29, 33, 18, 22)},
               "back_parlour": {"kind": "sitting", "box": (17, 23, 36, 40)},
               "cellar": {"kind": "cellar", "box": (4, 17, 18, 27), "level": "cellar"}},
        doorways=[(15, 7, 15, 8), (25, 7, 25, 8), (18, 13, 18, 14), (18, 19, 18, 20), (18, 25, 18, 26), (18, 30, 18, 31),
                  (22, 13, 22, 14), (22, 19, 22, 20), (22, 25, 22, 26), (22, 30, 22, 31), (12, 19, 12, 20), (28, 19, 28, 20),
                  (19, 35, 21, 35)],
        windows=[(10, 1, 3, 3), (17, 2, 1, 2), (23, 2, 1, 2), (28, 1, 3, 3)],
        variants=[(G, "brick"), (DO, "stone"), (B, "tudor"), (R, "porch")]),
}


def door_tag(door):
    return door[0].replace("_hobbit_door", "").replace("_door", "")


# ---------------------------------------------------------------------------------------------------- NBT
def state_str(b, props):
    return b + ("[" + ",".join("%s=%s" % kv for kv in sorted(props.items())) + "]" if props else "")


TAG = {"byte": 1, "short": 2, "int": 3, "long": 4, "float": 5, "double": 6, "bytes": 7, "string": 8, "list": 9, "compound": 10, "ints": 11}


def write_payload(o, kind, v):
    w = lambda fmt, *a: o.write(struct.pack(">" + fmt, *a))

    def s(t):
        b = t.encode("utf-8")
        w("H", len(b))
        o.write(b)
    if kind == "byte":
        w("b", v)
    elif kind == "short":
        w("h", v)
    elif kind == "int":
        w("i", v)
    elif kind == "string":
        s(v)
    elif kind == "bytes":
        w("i", len(v))
        o.write(bytes(b & 0xFF for b in v))
    elif kind == "ints":
        w("i", len(v))
        for i in v:
            w("i", i)
    elif kind == "list":
        elem_kind, items = v
        w("b", TAG[elem_kind] if items else 0)
        w("i", len(items))
        for it in items:
            write_payload(o, elem_kind, it)
    elif kind == "compound":
        for k, (kk, vv) in v.items():
            w("b", TAG[kk])
            s(k)
            write_payload(o, kk, vv)
        w("b", 0)


def save_nbt(path, root_name, root):
    o = io.BytesIO()
    o.write(struct.pack(">b", 10))
    b = root_name.encode()
    o.write(struct.pack(">H", len(b)) + b)
    write_payload(o, "compound", root)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.open(path, "wb") as f:
        f.write(o.getvalue())


def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return out


def sponge_schematic(h, path):
    """Unset cells paste as air above the floor (clearing the plot) and as dirt below it (so cellars leave no voids)."""
    palette = {mc("air"): 0}
    data = bytearray()
    for y in range(h.H):
        for z in range(h.D):
            for x in range(h.W):
                b = h.blocks.get((x, y, z))
                s = state_str(*b) if b else (mc("dirt") if y < h.F else mc("air"))
                if s not in palette:
                    palette[s] = len(palette)
                data += varint(palette[s])
    bes = []
    for (x, y, z), tag in sorted(h.nbt.items()):
        c = {"Pos": ("ints", [x, y, z]), "Id": tag["id"]}
        c.update({k: v for k, v in tag.items() if k != "id"})
        bes.append(c)
    root = {
        "Version": ("int", 2), "DataVersion": ("int", DATA_VERSION),
        "Width": ("short", h.W), "Height": ("short", h.H), "Length": ("short", h.D),
        "PaletteMax": ("int", len(palette)),
        "Palette": ("compound", {s: ("int", i) for s, i in palette.items()}),
        "BlockData": ("bytes", list(data)),
        "BlockEntities": ("list", ("compound", bes)),
        # stand on the ground just north of where the garden gate should go: the floor lands on your ground layer
        "Metadata": ("compound", {"WEOffsetX": ("int", -h.cx), "WEOffsetY": ("int", -(h.F + 1)), "WEOffsetZ": ("int", 1)}),
    }
    save_nbt(path, "Schematic", root)


def structure_template(h, path):
    """Cells never set are left out of the template, so the terrain around the hill is untouched."""
    palette, entries, blist = [], {}, []
    for (x, y, z), (b, props) in sorted(h.blocks.items(), key=lambda kv: (kv[0][1], kv[0][2], kv[0][0])):
        key = state_str(b, props)
        if key not in entries:
            entries[key] = len(palette)
            p = {"Name": ("string", b)}
            if props:
                p["Properties"] = ("compound", {k: ("string", v) for k, v in sorted(props.items())})
            palette.append(p)
        e = {"pos": ("list", ("int", [x, y, z])), "state": ("int", entries[key])}
        if (x, y, z) in h.nbt:
            e["nbt"] = ("compound", h.nbt[(x, y, z)])
        blist.append(e)
    root = {"DataVersion": ("int", DATA_VERSION), "size": ("list", ("int", [h.W, h.H, h.D])),
            "palette": ("list", ("compound", palette)), "blocks": ("list", ("compound", blist)),
            "entities": ("list", ("compound", []))}
    save_nbt(path, "", root)
    return len(blist)


def build_all():
    """Every variant of every layout, keyed (layout, number from 1)."""
    out = {}
    for li, (lname, layout) in enumerate(LAYOUTS.items()):
        for vi, variant in enumerate(layout["variants"]):
            out[(lname, vi + 1)] = Hole(layout, variant, seed=1000 * li + vi).build()
    return out


if __name__ == "__main__":
    import json
    tdir = os.path.join("src", "main", "resources", "data", NS, "structures", "hobbit_hole")
    sdir = os.path.join("run", "config", "worldedit", "schematics")
    for d in (tdir, sdir):
        if os.path.isdir(d):
            for f in os.listdir(d):
                if f.endswith(".nbt") or f.endswith(".schem"):
                    os.remove(os.path.join(d, f))
    templates = {}
    for (lname, n), h in build_all().items():
        count = structure_template(h, os.path.join(tdir, "%s_%d.nbt" % (lname, n)))
        sponge_schematic(h, os.path.join(sdir, "%s_%d.schem" % (lname, n)))
        templates.setdefault(lname, []).append("%s:hobbit_hole/%s_%d" % (NS, lname, n))
        print(lname, n, h.door[0], h.style, h.wood, count, "blocks")
    # one structure per layout, all its variants as templates; mixed by weight in one structure set
    wdir = os.path.join("src", "main", "resources", "data", NS, "worldgen")
    for lname, ids in templates.items():
        with open(os.path.join(wdir, "structure", lname + ".json"), "w", newline=chr(10)) as f:
            json.dump({"type": "%s:hobbit_hole" % NS, "biomes": "#%s:has_structure/hobbit_hole" % NS, "step": "surface_structures",
                       "spawn_overrides": {}, "terrain_adaptation": "none", "templates": ids, "floor": LAYOUTS[lname]["F"]}, f, indent=2)
            f.write(chr(10))
    weights = {"nook": 4, "burrow": 4, "hobbit_hole": 3, "terrace": 2, "smial": 1}
    with open(os.path.join(wdir, "structure_set", "hobbit_holes.json"), "w", newline=chr(10)) as f:
        json.dump({"structures": [{"structure": "%s:%s" % (NS, n), "weight": w} for n, w in weights.items()],
                   "placement": {"type": "minecraft:random_spread", "spacing": 26, "separation": 10, "salt": 736251}}, f, indent=2)
        f.write(chr(10))
