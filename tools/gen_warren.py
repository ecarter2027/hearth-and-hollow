"""Builds the pieces of the underground hobbit warrens (assembled in-game by world/HobbitHoleStructure).

Run from the project root:  python tools/gen_warren.py

Only a warren's entrance shows above ground: a round door in a little grassy knoll with its front garden, an entry
hall and a staircase going down into the earth. Everything else is underground and branches like a stronghold: ribbed
passages, corners, junctions, hub halls, stairways to deeper levels and rooms of every sort; openings nobody built
onto are closed with bookshelf, barrel or stone alcoves.

Each piece is a structure template furnished in its warren's look. Its openings are 3 wide and 3 high through its
outer wall, each marked by a minecraft:jigsaw at the opening's middle one block above the floor, facing out of the
piece. The assembler joins pieces opening to opening (the two walls back to back) and each jigsaw becomes its
final_state: air, or the alcove's filling for a cap. Underground pieces have their floor at y = 0.

Writes  src/main/resources/data/hearthhollow/structures/warren/<warren>/<piece>.nbt  and WorldEdit schematics of the
entrances, plus the worldgen structure files (one structure per warren, mixed in one structure set). Every piece is
checked: each of its openings must lead to the others and to all of its floor.
"""
import json
import os
import random
import shutil
import sys
from collections import deque

sys.path.insert(0, os.path.dirname(__file__))
import gen_hobbit_hole as g  # noqa: E402

NS = g.NS
mc = g.mc
FACE = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
SHORT = {"N": "north", "S": "south", "W": "west", "E": "east"}
H = 6   # underground pieces: floor 0, rooms 1..4, ceiling 5
g.FLOORS.update({"hub": "oak_herringbone_floor", "enchanting": "spruce_herringbone_floor"})


# ---------------------------------------------------------------------------------------------------- the warrens
WARRENS = {
    # name: its look, how far it grows, and its entrances (door, front style)
    "burrow": dict(look=dict(wood="spruce", wood2="birch", floor="spruce", panel="spruce_planks", rugs=("green", "red", "blue"),
                             chairs=("green", "red"), frames="stone", chimney="stone_chimney"),
                   max_pieces=12, max_depth=5, weight=4,
                   entrances=[(g.O, "stone"), (g.SO, "porch"), (g.GO, "tudor"), (g.Y, "porch")]),
    "hobbit_hole": dict(look=dict(wood="oak", wood2="spruce", floor="oak", panel="dark_oak_planks", rugs=("red", "green", "blue"),
                                  chairs=("red", "green"), frames="wood", chimney="stone_chimney"),
                        max_pieces=22, max_depth=7, weight=3,
                        entrances=[(g.G, "brick"), (g.Y, "tudor"), (g.B, "porch"), (g.R, "stone")]),
    "smial": dict(look=dict(wood="dark_oak", wood2="oak", floor="oak", panel="oak_planks", rugs=("red", "blue", "green"),
                            chairs=("green", "red"), frames="wood", chimney="brick_chimney"),
                  max_pieces=34, max_depth=9, weight=2,
                  entrances=[(g.G, "brick"), (g.DO, "tudor"), (g.R, "porch"), (g.B, "brick")]),
}

# the pieces every warren has: (name, kind, weight, {room: (room kind, interior box x0, x1, z0, z1)}, [(room, face)])
# walls sit one cell outside the boxes, so a piece's outer layer is all wall. The assembler grows the warren from
# corridors, junctions and stairs, and ends branches in rooms (rooms with more openings carry on through)
PIECES = [
    ("passage", "corridor", 6, {"p": ("passage", (1, 3, 1, 6))}, [("p", "N"), ("p", "S")]),
    ("long_passage", "corridor", 4, {"p": ("passage", (1, 3, 1, 10))}, [("p", "N"), ("p", "S"), ("p", "E")]),
    ("corner", "corridor", 3, {"p": ("passage", (1, 3, 1, 3))}, [("p", "N"), ("p", "E")]),
    ("corner_left", "corridor", 3, {"p": ("passage", (1, 3, 1, 3))}, [("p", "N"), ("p", "W")]),
    ("tee", "junction", 4, {"p": ("passage", (1, 3, 1, 3))}, [("p", "N"), ("p", "E"), ("p", "W")]),
    ("crossroads", "junction", 3, {"p": ("passage", (1, 3, 1, 3))}, [("p", "N"), ("p", "S"), ("p", "E"), ("p", "W")]),
    ("hub", "junction", 2, {"h": ("hub", (1, 7, 1, 7))}, [("h", "N"), ("h", "S"), ("h", "E"), ("h", "W")]),
    ("kitchen", "room", 5, {"r": ("kitchen", (1, 7, 1, 6))}, [("r", "N"), ("r", "E")]),
    ("dining", "room", 4, {"r": ("dining", (1, 5, 1, 7))}, [("r", "N"), ("r", "S")]),
    ("parlour", "room", 5, {"r": ("parlour", (1, 7, 1, 6))}, [("r", "N")]),
    ("sitting", "room", 4, {"r": ("sitting", (1, 7, 1, 6))}, [("r", "N"), ("r", "W")]),
    ("bedroom", "room", 6, {"r": ("bedroom", (1, 6, 1, 6))}, [("r", "N")]),
    ("guest", "room", 4, {"r": ("guest", (1, 6, 1, 5))}, [("r", "N")]),
    ("study", "room", 4, {"r": ("study", (1, 5, 1, 6))}, [("r", "N")]),
    ("library", "room", 3, {"r": ("library", (1, 7, 1, 7))}, [("r", "N"), ("r", "E")]),
    ("pantry", "room", 4, {"r": ("pantry", (1, 5, 1, 5))}, [("r", "N")]),
    ("larder", "room", 3, {"r": ("larder", (1, 5, 1, 6))}, [("r", "N")]),
    ("bath", "room", 3, {"r": ("bath", (1, 5, 1, 5))}, [("r", "N")]),
    ("great_hall", "room", 2, {"r": ("dining", (1, 9, 1, 9))}, [("r", "N"), ("r", "S"), ("r", "E"), ("r", "W")]),
    ("cellar", "room", 3, {"r": ("cellar", (1, 7, 1, 7))}, [("r", "N")]),
    ("enchanting", "room", 3, {"r": ("enchanting", (1, 7, 1, 7))}, [("r", "N")]),
]
# every warren gets at least these (the assembler keeps trying to fit them, and gives up on a spot that has no room)
REQUIRED = {"bedroom", "kitchen", "cellar", "pantry"}
CAPS = {"cap_books": "oak_bookshelf", "cap_barrels": mc("barrel"), "cap_stone": "fieldstone"}
STAIRS_DROP = 5   # a stairway goes down this far between its openings


def apply_look(h, look):
    h.wood, h.wood2, h.floor_wood, h.panel = look["wood"], look["wood2"], look["floor"], look["panel"]
    r = look["rugs"]
    h.rugs = {"red_woven_rug": r[0] + "_woven_rug", "green_woven_rug": r[1] + "_woven_rug", "blue_woven_rug": r[2] + "_woven_rug"}
    h.c1, h.c2 = look["chairs"]
    h.chimney_block = look["chimney"]
    h.frames = look["frames"]


def put_marker(h, pos, facing, final=mc("air")):
    h.put(*pos, mc("jigsaw"), orientation=facing + "_up")
    h.nbt[pos] = {"id": ("string", mc("jigsaw")), "name": ("string", mc("empty")), "target": ("string", mc("empty")),
                  "pool": ("string", mc("empty")), "joint": ("string", "aligned"), "final_state": ("string", final)}


class Piece(g.Hole):
    """One underground piece: rooms dug, panelled, coved and furnished like a hobbit hole's, with openings out."""
    has_front = False

    def __init__(self, name, look, seed, rooms, openings):
        self.name = name
        self.F, self.cx = 0, 0
        self.entrances, self.windows, self.stairs = [], [], None
        self.door, self.doors, self.style, self.sign, self.veg = ("piece", ""), [], "piece", False, False
        self.rnd = random.Random(seed)
        self.blocks, self.reserved, self.nbt = {}, set(), {}
        apply_look(self, look)
        self.rooms = {n: {"kind": k, "box": b} for n, (k, b) in rooms.items()}
        self.W = max(b[1] for _, b in rooms.values()) + 2
        self.D = max(b[3] for _, b in rooms.values()) + 2
        self.H = H
        self.doorways, self.markers = [], []
        for room, face in openings:
            x0, x1, z0, z1 = self.rooms[room]["box"]
            facing = SHORT[face]
            if face in "NS":
                z = z0 - 1 if face == "N" else z1 + 1
                c = (x0 + x1) // 2
                self.doorways.append((c - 1, z, c + 1, z))
                self.markers.append(((c, 1, z), facing))
            else:
                x = x0 - 1 if face == "W" else x1 + 1
                c = (z0 + z1) // 2
                self.doorways.append((x, c - 1, x, c + 1))
                self.markers.append(((x, 1, c), facing))

    def chimney(self, x, z):
        pass   # nothing pokes out of the ground: the hearths and stoves down here keep their smoke to themselves

    def build(self):
        self.dig_rooms()
        self.furnish()
        self.finish()
        self.check_openings()
        for pos, facing in self.markers:
            put_marker(self, pos, facing)
        return self

    # ---- can you get everywhere from every opening?
    @staticmethod
    def outside(pos, facing):
        dx, dz = FACE[facing]
        return pos[0] + dx, pos[1], pos[2] + dz

    def passable(self, x, y, z):
        if (x, y, z) not in self.blocks:
            # in front of an opening is open (the next piece's doorway); everything else not set is earth
            return any((x, z) == (o[0], o[2]) and p[1] <= y <= p[1] + 2 for p, f in self.markers for o in [self.outside(p, f)])
        return super().passable(x, y, z)

    def standable(self, x, y, z):
        if (x, y, z) not in self.blocks:
            return any((x, z) == (o[0], o[2]) and y == p[1] - 1 for p, f in self.markers for o in [self.outside(p, f)])
        return super().standable(x, y, z)

    def walk(self, start):
        seen = {start}
        q = deque([start])
        while q:
            x, y, z = q.popleft()
            for dx, dz in FACE.values():
                for dy in (0, 1, -1):
                    n = (x + dx, y + dy, z + dz)
                    if n in seen or not (-1 <= n[0] <= self.W and -1 <= n[2] <= self.D and 0 < n[1] < self.H + 1):
                        continue
                    if dy == 1 and not self.passable(x, y + 2, z):
                        continue
                    if self.walkable(*n):
                        seen.add(n)
                        q.append(n)
                        break
        return seen

    def check_openings(self):
        starts = [self.outside(p, f) for p, f in self.markers]
        for s in starts:
            assert self.walkable(*s), "%s: can't stand outside the opening at %s" % (self.name, s)
        seen = self.walk(starts[0])
        problems = ["opening %s doesn't connect" % (s,) for s in starts if s not in seen]
        for name, r in self.rooms.items():
            x0, x1, z0, z1 = r["box"]
            stuck = [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if self.walkable(x, 1, z) and (x, 1, z) not in seen]
            if 0 < len(stuck) <= 2:
                for (x, z) in stuck:     # a nook behind furniture gets a pot plant
                    self.put(x, 1, z, "potted_lavender", facing="north")
            elif stuck:
                problems.append("%s: cut-off floor %s" % (name, stuck))
        if problems:
            raise SystemExit("%s:\n  %s" % (self.name, "\n  ".join(problems)))

    # ---- rooms only warrens have
    def room_hub(self, name, r):
        """A hall where passages meet: a rug, a table with candles under a chandelier, benches, lamps, pot plants."""
        y = 1
        x0, x1, z0, z1 = r["box"]
        mx, mz = self.mid(name)
        for x in range(mx - 1, mx + 2):
            for z in range(mz - 1, mz + 2):
                self.rug(x, z, "red_woven_rug")
        self.put(mx, 4, mz, "chandelier", facing="north")
        if self.place(mx, mz, y, "oak_round_table", facing="north"):
            self.candles(mx, mz, y + 1)
        for (x, z) in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)):
            self.place(x, z, y, "potted_lavender", facing="north")
        for (x, z, f) in ((x0, z0 + 1, "east"), (x1, z1 - 1, "west")):
            self.place(x, z, y, "oak_bench", facing=f)
        for (x, z, f) in ((x0 + 1, z0, "south"), (x1 - 1, z1, "north")):
            if self.place(x, z, y, "oak_nightstand", facing=f):
                self.put(x, y + 1, z, "candelabra", facing=f)
        self.sconce(name, "west", 1)
        self.sconce(name, "east", 5)

    def room_cellar(self, name, r):
        """Kegs and barrels along the walls, crates of food, firewood, a lantern-lit stone floor."""
        y = 1
        x0, x1, z0, z1 = r["box"]
        for c in self.wall_cells(name, "back"):
            if c[0] % 2:
                self.place(c[0], c[1], y, "keg", facing=c[2])
            elif self.place(c[0], c[1], y, mc("barrel"), facing="up", open="false"):
                self.put(c[0], y + 1, c[1], mc("barrel"), facing="up", open="false")
        for c in self.wall_cells(name, "west")[1:-1]:
            if self.place(c[0], c[1], y, "wooden_crate", facing=c[2]):
                self.put(c[0], y + 1, c[1], self.rnd.choice(["cheese_wheel", "apple_basket", "bread_basket"]), facing=c[2])
        for c in self.wall_cells(name, "east")[1:-1]:
            self.place(c[0], c[1], y, "firewood_stack", facing=c[2])
        mx, mz = self.mid(name)
        self.put(mx, 4, mz, mc("lantern"), hanging="true", waterlogged="false")
        self.sconce(name, "west", 0)
        self.sconce(name, "east", 0)
        self.herbs(name, 2)

    def room_enchanting(self, name, r):
        """An enchanting table in a ring of bookshelves two high (fifteen and more: full power), open toward the door;
        a lectern, candles on the shelves, a chandelier above."""
        y = 1
        x0, x1, z0, z1 = r["box"]
        mx, mz = self.mid(name)
        self.put(mx, y, mz, mc("enchanting_table"))
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if max(abs(dx), abs(dz)) != 2 or (dz == -2 and abs(dx) <= 1):
                    continue
                if self.place(mx + dx, mz + dz, y, mc("bookshelf")):
                    self.put(mx + dx, y + 1, mz + dz, mc("bookshelf"))
                    if (dx + dz) % 2 == 0 and abs(dx) + abs(dz) == 4:
                        self.candles(mx + dx, mz + dz, y + 2)    # on the ring's corners
        # (no rug inside the ring: a shelf only lends the table power across empty air)
        self.put(mx, 4, mz, "chandelier", facing="north")
        self.place(x1, z1, y, mc("lectern"), facing="north", has_book="false", powered="false")
        self.place(x0, z1, y, "potted_lavender", facing="north")
        self.place(x0, z0, y, "potted_lavender", facing="south")
        self.place(x1, z0, y, "potted_lavender", facing="south")
        self.sconce(name, "west", 1)
        self.sconce(name, "east", 1)

    def room_passage(self, name, r):
        y = 1
        x0, x1, z0, z1 = r["box"]
        mx, mz = self.mid(name)
        for z in range(z0, z1 + 1):
            self.rug(mx, z, "red_woven_rug")
        if z1 - z0 >= 4:
            for i, z in enumerate(range(z0 + 1, z1, 3)):
                self.sconce(name, "west" if i % 2 == 0 else "east", z - z0)
            things = ["potted_lavender", "oak_nightstand", "oak_bench", "potted_lavender"]
            for i, z in enumerate(range(z0 + 2, z1 - 1, 4)):
                x, f = (x1, "west") if i % 2 == 0 else (x0, "east")
                choice = things[i % len(things)]
                if self.place(x, z, y, choice, facing=f) and choice == "oak_nightstand":
                    self.put(x, y + 1, z, "candelabra", facing=f)
        else:
            self.put(mx, 4, mz, mc("lantern"), hanging="true", waterlogged="false")


class Stairway(Piece):
    """A passage down a level: the upper opening in its north wall, the lower one in its south wall."""

    def __init__(self, name, look, seed):
        super().__init__(name, look, seed, {"p": ("passage", (1, 3, 1, 1))}, [])
        self.drop = STAIRS_DROP
        self.W, self.D, self.H = 5, self.drop + 6, self.drop + 7

    def build(self):
        top = self.drop
        wood = mc(self.wood + "_stairs")
        floor = NS + ":" + self.floor_wood + "_herringbone_floor"
        for z in range(self.D):
            # the top step is a stair at the upper floor's own level (its back flush with the floor), one down per block
            fy = top if z == 0 else max(0, top - (z - 1))
            end = z in (0, self.D - 1)
            rib = z % 3 == 0 and not end
            for x in range(5):
                for y in range(0, fy):
                    self.put(x, y, z, "fieldstone")       # solid underneath, whatever the ground is like
                if x in (0, 4) or end:
                    for y in range(fy, fy + 7):
                        if y == fy + 1:
                            self.put(x, y, z, mc(self.panel))
                        elif rib and fy < y < fy + 6:
                            self.put(x, y, z, mc("stripped_dark_oak_log"), axis="y")
                        else:
                            self.put(x, y, z, "wattle_and_daub")
                    continue
                if z > 0 and fy > 0:
                    self.put(x, fy, z, wood, facing="north", half="bottom", shape="straight", waterlogged="false")
                else:
                    self.put(x, fy, z, floor)
                for y in range(fy + 1, fy + 6):
                    self.put(x, y, z, mc("air"))
                self.put(x, fy + 6, z, mc("stripped_dark_oak_log") if rib else "wattle_and_daub", **({"axis": "x"} if rib else {}))
            if not end and fy == 0:
                self.put(2, fy + 1, z, NS + ":" + self.rugs["red_woven_rug"])
        for (z, fy) in ((0, top), (self.D - 1, 0)):
            for x in (1, 2, 3):
                for y in range(fy + 1, fy + 4):
                    self.put(x, y, z, mc("air"))
            self.put(1, fy + 3, z, mc("dark_oak_stairs"), facing="west", half="top", shape="straight", waterlogged="false")
            self.put(3, fy + 3, z, mc("dark_oak_stairs"), facing="east", half="top", shape="straight", waterlogged="false")
            self.put(2, fy + 4, z, mc("stripped_dark_oak_log"), axis="x")
        for z in range(2, self.D - 2, 3):
            fy = max(0, top - (z - 1))
            self.put(1, fy + 3, z, "iron_sconce", facing="east")
        self.markers = [((2, top + 1, 0), "north"), ((2, 1, self.D - 1), "south")]
        self.finish()
        a, b = self.outside(*self.markers[0]), self.outside(*self.markers[1])
        if b not in self.walk(a) or a not in self.walk(b):
            raise SystemExit(self.name + ": the stairs don't connect")
        for pos, facing in self.markers:
            put_marker(self, pos, facing)
        return self


class Cap(Piece):
    """Closes an opening nobody built onto: the far side of the doorway is filled with bookshelves, barrels or stone."""

    def __init__(self, name, look, seed):
        super().__init__(name, look, seed, {"c": ("passage", (1, 3, 0, 0))}, [])
        self.W, self.D, self.H = 5, 1, H

    def build(self):
        fill = CAPS[self.name]
        props = {"facing": "north"} if fill == "oak_bookshelf" else {"facing": "north", "open": "false"} if fill == mc("barrel") else {}
        for x in range(5):
            for y in range(H):
                if 1 <= x <= 3 and 1 <= y <= 3:
                    f = "mossy_fieldstone" if fill == "fieldstone" and self.rnd.random() < 0.3 else fill
                    self.put(x, y, 0, f, **props)
                else:
                    self.put(x, y, 0, mc(self.panel) if y == 1 else "wattle_and_daub")
        self.finish()
        b, p = self.blocks[(2, 1, 0)]
        put_marker(self, (2, 1, 0), "north", g.state_str(b, p))
        return self


class Entrance(g.Hole):
    """The only part above ground: front garden, door and front in a small knoll, an entry hall, and a stairwell down
    to the warren's first level (its opening at the bottom)."""
    DEPTH = 11  # the first underground level's floor is this far below the entry hall's (deep enough to stay buried
                # where the land behind the door is no higher than the garden)

    def __init__(self, name, look, door, style, seed):
        F = self.DEPTH
        layout = dict(name=name, W=17, H=F + 13, D=10 + self.DEPTH + 3, F=F, pad=12, pad_back=12, cx=8, hill_height=5, veg=False,
                      sign=False, stairs=None, rooms={"entry": {"kind": "entry", "box": (3, 13, 5, 9)}},
                      doorways=[(7, 10, 9, 10)], windows=[(4, 1, 2, 3), (11, 1, 2, 3)], variants=[])
        cx = 8 + 12
        # the hill covers the stairwell only as deep as its ceiling still reaches up toward the surface, so it tapers
        # down over the stairs into the land behind instead of ending in a square ridge; the plot runs on past the
        # opening (the warren's first piece goes underneath it) so the back of the hill can slope away gently
        self.slope = 0.36
        self.min_height = {(x, z): 18 - z for x in range(cx - 2, cx + 3) for z in range(11, 18)}
        super().__init__(layout, (door, style), seed)
        apply_look(self, look)
        self.frames = "stone" if style == "stone" else look["frames"]

    def chimney(self, x, z):
        pass

    def build_hill(self):
        """The knoll, and the land round the garden, are shaped in the game to the ground they land on
        (HobbitHolePiece, from cover()), so none of the hill stays in the template."""
        super().build_hill()
        for pos, (b, _) in list(self.blocks.items()):
            if b in (mc("dirt"), mc("grass_block"), NS + ":turf", NS + ":fieldstone", NS + ":mossy_fieldstone"):
                del self.blocks[pos]

    def cover(self):
        """Per column (x + z * W): the least ground height over it, relative to the floor (its top block's y - F), so
        everything the template builds there is under at least two blocks of earth; -1 for the garden, which stays
        level with the floor; -99 where the template builds nothing and the ground may be anything."""
        tops = {}
        for (x, y, z), (b, _) in self.blocks.items():
            if b != mc("air"):
                tops[(x, z)] = max(tops.get((x, z), -99), y - self.F)
        out = []
        for z in range(self.D):
            for x in range(self.W):
                if z < g.FZ and self.gx0 <= x <= self.gx1:
                    out.append(-1)
                elif (x, z) in tops:
                    out.append(max(0, tops[(x, z)] + 2))
                else:
                    out.append(-99)
        return out

    def build(self):
        self.build_hill()
        self.dig_rooms()
        self.build_front()
        self.build_descent()
        self.furnish()
        self.hilltop()
        self.finish()
        self.check_reachable()
        put_marker(self, *self.marker)
        return self

    def build_descent(self):
        """A straight stairwell from the hall's back doorway down DEPTH blocks, a landing and the opening."""
        F, cx = self.F, self.cx
        bottom = F - self.DEPTH
        first, last = 11, 11 + self.DEPTH + 2      # stairs from z `first`, then a landing to z `last`
        wood = mc(self.wood + "_stairs")
        floor = NS + ":" + self.floor_wood + "_herringbone_floor"
        for z in range(first, last + 2):
            fy = max(bottom, F - (z - first + 1))
            end = z == last + 1
            rib = (z - first) % 3 == 0 and not end
            for x in range(cx - 2, cx + 3):
                for y in range(max(0, fy - 2), fy):
                    self.put(x, y, z, "fieldstone")
                if x in (cx - 2, cx + 2) or end:
                    for y in range(fy, fy + 7):
                        if y == fy + 1:
                            self.put(x, y, z, mc(self.panel))
                        elif rib and fy < y < fy + 6:
                            self.put(x, y, z, mc("stripped_dark_oak_log"), axis="y")
                        else:
                            self.put(x, y, z, "wattle_and_daub")
                    continue
                if fy > bottom:
                    self.put(x, fy, z, wood, facing="north", half="bottom", shape="straight", waterlogged="false")
                else:
                    self.put(x, fy, z, floor)
                for y in range(fy + 1, fy + 5):
                    self.put(x, y, z, mc("air"))
                self.put(x, fy + 5, z, mc("stripped_dark_oak_log") if rib else "wattle_and_daub", **({"axis": "x"} if rib else {}))
                self.put(x, fy + 6, z, "wattle_and_daub")
        for z in range(first + 1, last, 3):
            fy = max(bottom, F - (z - first + 1))
            self.put(cx - 1, fy + 3, z, "iron_sconce", facing="east")
        zc = last + 1
        for x in (cx - 1, cx, cx + 1):
            for y in range(bottom + 1, bottom + 4):
                self.put(x, y, zc, mc("air"))
        self.put(cx - 1, bottom + 3, zc, mc("dark_oak_stairs"), facing="west", half="top", shape="straight", waterlogged="false")
        self.put(cx + 1, bottom + 3, zc, mc("dark_oak_stairs"), facing="east", half="top", shape="straight", waterlogged="false")
        self.put(cx, bottom + 4, zc, mc("stripped_dark_oak_log"), axis="x")
        for z in range(last - 1, last + 1):
            self.put(cx, bottom + 1, z, NS + ":" + self.rugs["red_woven_rug"])
        # the top step is a stair in the hall's back doorway, level with the hall floor, so the way down starts with a step
        for x in (cx - 1, cx, cx + 1):
            self.put(x, F, first - 1, wood, facing="north", half="bottom", shape="straight", waterlogged="false")
        self.marker = ((cx, bottom + 1, zc), "south")

    def reach(self):
        (x, y, z), _ = self.marker
        self.blocks[(x, y, z)] = (mc("air"), {})
        seen = super().reach()
        self.ok_down = (x, y, z - 1) in seen
        return seen

    def check_reachable(self):
        super().check_reachable()
        if not self.ok_down:
            raise SystemExit(self.name + ": can't get from the gate down to the warren")


# ---------------------------------------------------------------------------------------------------- writing it all
def build_warren(wname, spec, wi):
    look = spec["look"]
    pieces = {}
    for pi, (pname, kind, weight, rooms, openings) in enumerate(PIECES):
        pieces[pname] = (kind, weight, Piece(pname, look, 100 * wi + pi, rooms, openings).build())
    pieces["stairs_down"] = ("stairs", 3, Stairway("stairs_down", look, 100 * wi + 90).build())
    for ci, c in enumerate(CAPS):
        pieces[c] = ("cap", 1, Cap(c, look, 100 * wi + 95 + ci).build())
    entrances = {}
    for ei, (door, style) in enumerate(spec["entrances"]):
        entrances["entrance_%d" % (ei + 1)] = Entrance("%s_entrance_%d" % (wname, ei + 1), look, door, style, 100 * wi + 80 + ei).build()
    return pieces, entrances


def main():
    res = os.path.join("src", "main", "resources", "data", NS)
    sdir = os.path.join(res, "structures", "warren")
    schem = os.path.join("run", "config", "worldedit", "schematics")
    built = {wname: build_warren(wname, spec, wi) for wi, (wname, spec) in enumerate(WARRENS.items())}
    shutil.rmtree(sdir, ignore_errors=True)
    # the old one-piece hobbit holes go, with their worldgen files and schematics
    shutil.rmtree(os.path.join(res, "structures", "hobbit_hole"), ignore_errors=True)
    for f in os.listdir(os.path.join(res, "worldgen", "structure")):
        if f[:-5] in WARRENS or f in ("nook.json", "terrace.json"):    # only the warrens' own (castles and pit mines stay)
            os.remove(os.path.join(res, "worldgen", "structure", f))
    if os.path.isdir(schem):
        for f in os.listdir(schem):
            if f.endswith(".schem"):
                os.remove(os.path.join(schem, f))
    for wname, (pieces, entrances) in built.items():
        spec = WARRENS[wname]
        for pname, (kind, weight, p) in pieces.items():
            g.structure_template(p, os.path.join(sdir, wname, pname + ".nbt"))
        for ename, e in entrances.items():
            g.structure_template(e, os.path.join(sdir, wname, ename + ".nbt"))
            g.sponge_schematic(e, os.path.join(schem, "%s_%s.schem" % (wname, ename)))
        with open(os.path.join(res, "worldgen", "structure", wname + ".json"), "w", newline="\n") as f:
            json.dump({"type": "%s:hobbit_hole" % NS, "biomes": "#%s:has_structure/hobbit_hole" % NS, "step": "surface_structures",
                       "spawn_overrides": {}, "terrain_adaptation": "none",
                       "entrances": ["%s:warren/%s/%s" % (NS, wname, e) for e in entrances],
                       "pieces": [{"id": "%s:warren/%s/%s" % (NS, wname, n), "kind": k, "weight": w, "required": n in REQUIRED}
                                  for n, (k, w, _) in pieces.items()],
                       "covers": [e.cover() for e in entrances.values()],
                       "floor": Entrance.DEPTH, "max_pieces": spec["max_pieces"], "max_depth": spec["max_depth"]}, f, indent=2)
            f.write("\n")
        print(wname, len(pieces), "pieces,", len(entrances), "entrances:",
              ", ".join("%s %dx%dx%d" % (n, p.W, p.H, p.D) for n, (k, w, p) in pieces.items()))
    with open(os.path.join(res, "worldgen", "structure_set", "hobbit_holes.json"), "w", newline="\n") as f:
        json.dump({"structures": [{"structure": "%s:%s" % (NS, n), "weight": s["weight"]} for n, s in WARRENS.items()],
                   "placement": {"type": "minecraft:random_spread", "spacing": 28, "separation": 12, "salt": 736251}}, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    main()
