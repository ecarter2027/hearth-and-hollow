"""Writes the mithril sword's Epic Fight moveset: animations keyframed from scratch on Epic Fight's biped skeleton.

Run from the project root:  python tools/gen_animations.py [preview]

Only the skeleton is read from the Epic Fight jar in devmods/ (its joint names, bind pose and hierarchy); every
movement is posed here, keyframe by keyframe. With "preview" it also draws each move as stick-figure contact sheets
(front, side and top views) into tools/anim_<move>.png, to check the poses without starting the game.

Posing: a pose gives joints [pitch, roll, yaw] in degrees, turned about the model's axes as if the joint's parents were
still in the bind pose (x = the character's right, y = forward, z = up), and the parents' turns carry the joint along.
In the bind pose the arms and legs hang straight down, so for an arm or leg: pitch swings it forward (+) / back (-),
roll swings it out to the left (+) / right (-), yaw turns it about the vertical. For the
body (root, Torso, Chest, Head) pitch leans it forward (+) and roll leans it to the right (+); yaw + turns left. Hand_R and Hand_L are the forearms
(bending at the elbow), Leg_R and Leg_L the shins (bending at the knee), Tool_R the wrist. "root" turns the whole body
the same way and "move" shifts it ([right, forward, up] metres; forward and sideways become root motion in game).
Angles are interpolated as numbers, so a root yaw of 360 is a whole turn.

Epic Fight's animation files are Blender exports: per joint, keyframe times and row-major 4x4 local transforms.

  mithril_auto1   Silver Feint     a high guard, then a cut from the right shoulder down across the body
  mithril_auto2   Moonrise         from low on the left, a rising backhand sweep up to the right
  mithril_auto3   Whirling Leaf    a full turn on the front foot, the blade flat and level, cutting all the way round
  mithril_auto4   Falling Star     a hop, the sword raised two-handed, and a cleave straight down (finisher)
  mithril_dash    Silver Comet     a long lunge, the sword drawn back and driven forward in a thrust
  mithril_air     Starfall         a forward somersault and a downward strike out of it
  mithril_tempest Mithril Tempest  the innate skill: a rising cut, a spinning back-cut and a leaping cleave
"""
import glob
import json
import math
import os
import sys
import zipfile

import numpy as np

NS = "hearthhollow"
OUT = os.path.join("src", "main", "resources", "assets", NS, "animmodels", "animations", "biped")
FPS = 40


# ---------------------------------------------------------------------------------------------------- the skeleton
def jar():
    found = sorted(glob.glob(os.path.join("devmods", "epicfight-*.jar")))
    if not found:
        raise SystemExit("put the Epic Fight jar in devmods/ first")
    return zipfile.ZipFile(found[-1])


ARM = json.loads(jar().read("assets/epicfight/animmodels/entity/biped.json"))["armature"]
JOINTS = ARM["joints"]
PARENT, BIND_LOCAL, BIND_WORLD = {}, {}, {}


def _walk(node, parent, pw):
    name = node["name"]
    local = np.array(node["transform"], float).reshape(4, 4)
    PARENT[name], BIND_LOCAL[name] = parent, local
    BIND_WORLD[name] = pw @ local
    for c in node["children"]:
        _walk(c, name, BIND_WORLD[name])


_walk(ARM["hierarchy"][0], None, np.eye(4))


def rx(d):
    c, s = math.cos(math.radians(d)), math.sin(math.radians(d))
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(d):
    c, s = math.cos(math.radians(d)), math.sin(math.radians(d))
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(d):
    c, s = math.cos(math.radians(d)), math.sin(math.radians(d))
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def turn(angles):
    pitch, roll, yaw = angles
    return rz(yaw) @ ry(roll) @ rx(pitch)


UPRIGHT = {"root", "Torso", "Chest", "Head"}


def locals_for(pose):
    """Local 4x4 transforms of every joint for a pose {joint: [pitch, roll, yaw], "move": [x, y, z]}."""
    out = {}
    for j in JOINTS:
        b = BIND_WORLD[j][:3, :3]
        m = BIND_LOCAL[j].copy()
        name = "root" if j == "Root" else j
        if name in pose:
            pitch, roll, yaw = pose[name]
            if name in UPRIGHT:
                pitch = -pitch      # so that for the body, as for the limbs, + pitch leans forward
            m[:3, :3] = BIND_LOCAL[j][:3, :3] @ (b.T @ turn([pitch, roll, yaw]) @ b)
        if j == "Root" and "move" in pose:
            m[:3, 3] = m[:3, 3] + np.array(pose["move"], float)
        out[j] = m
    return out


def world(locs):
    w = {}
    for j in JOINTS:
        p = PARENT[j]
        w[j] = locs[j] if p is None else w[p] @ locs[j]
    return w


BLADE = np.array([0, 0, -0.95, 1.0])    # the blade runs along Tool_R's -z (forward, with the arm hanging down)


# ---------------------------------------------------------------------------------------------------- keyframing
EASE = {"linear": lambda f: f, "in": lambda f: f * f, "out": lambda f: 1 - (1 - f) * (1 - f),
        "inout": lambda f: f * f * (3 - 2 * f)}


def blend(a, b, f):
    keys = set(a) | set(b)
    out = {}
    for k in keys:
        zero = [0, 0, 0]
        va, vb = np.array(a.get(k, zero), float), np.array(b.get(k, zero), float)
        out[k] = list(va + (vb - va) * f)
    return out


class Move:
    """keys: [(time, pose, ease into this key)]."""

    def __init__(self, name, keys):
        self.name, self.keys = name, keys
        self.duration = keys[-1][0]

    def pose(self, t):
        for (t0, a, _), (t1, b, e) in zip(self.keys, self.keys[1:]):
            if t <= t1:
                f = 0 if t1 == t0 else (t - t0) / (t1 - t0)
                return blend(a, b, EASE[e](min(1, max(0, f))))
        return self.keys[-1][1]

    def times(self):
        return sorted(set([round(i / FPS, 4) for i in range(int(self.duration * FPS) + 1)] + [round(k[0], 4) for k in self.keys]))

    def write(self):
        times = self.times()
        tracks = {j: [] for j in JOINTS}
        for t in times:
            locs = locals_for(self.pose(t))
            for j in JOINTS:
                tracks[j].append([round(float(v), 6) for v in locs[j].flatten()])
        data = {"animation": [{"name": j, "time": times, "transform": tracks[j]} for j in JOINTS]}
        path = os.path.join(OUT, "combat", self.name + ".json")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", newline="\n") as f:
            json.dump(data, f, separators=(",", ":"))
            f.write("\n")


def trail(name, windows):
    """windows: (start, end) for the sword hand, or (start, end, hand) with hand "main", "off" or "both"."""
    effects = []
    for w in windows:
        a, b, hand = w if len(w) == 3 else (w[0], w[1], "main")
        for h in (("main", "off") if hand == "both" else (hand,)):
            effects.append({"start_time": round(a, 3), "end_time": round(b, 3), "interpolations": 8, "lifetime": 5,
                            "joint": "Tool_R" if h == "main" else "Tool_L", "item_skin_hand": h + "_hand"})
    path = os.path.join(OUT, "combat", "data", name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", newline="\n") as f:
        json.dump({"trail_effects": effects}, f, indent=2)
        f.write("\n")


def P(base=None, **joints):
    """A pose: a copy of base with some joints set (keyword names as in the skeleton; root, move)."""
    out = {k: list(v) for k, v in (base or {}).items()}
    for k, v in joints.items():
        out[k] = list(v)
    return out


def with_(pose, **joints):
    return P(pose, **joints)


# ---------------------------------------------------------------------------------------------------- two hands on the hilt
GRIP_GAP = 0.11     # the left hand holds the hilt this far below the right (toward the pommel)


def grip(pose):
    """The pose with the left hand on the hilt: the left shoulder (pitch, roll, yaw) and elbow are solved so the left
    hand meets the grip just below the right hand, by coordinate descent from the right arm's mirror image (with a
    light pull toward that start, so the arm takes the natural of the ways it could get there)."""
    w = world(locals_for(pose))
    blade = (w["Tool_R"] @ BLADE)[:3] - w["Tool_R"][:3, 3]
    target = w["Tool_R"][:3, 3] - blade / np.linalg.norm(blade) * GRIP_GAP
    ar, hr = pose.get("Arm_R", [0, 0, 0]), pose.get("Hand_R", [0, 0, 0])
    # shoulder (pitch, roll, yaw), elbow, and the collarbone (Shoulder_L: pitch, yaw), which brings the arm's root
    # forward and in - a Minecraft arm is too short to cross the chest without it
    start = np.array([ar[0], -ar[1] + 25, -ar[2], max(hr[0], 30), 0, 0], float)
    x = start.copy()

    def cost(v):
        q = dict(pose)
        q["Arm_L"], q["Hand_L"] = [v[0], v[1], v[2]], [max(0.0, v[3]), 0, 0]
        q["Shoulder_L"] = [max(-25.0, min(25.0, v[4])), 0, max(-45.0, min(45.0, v[5]))]
        hand = world(locals_for(q))["Tool_L"][:3, 3]
        return float(np.sum((hand - target) ** 2)) + 1e-6 * float(np.sum((v - start) ** 2))

    best = cost(x)
    step = 24.0
    while step > 0.4:
        moved = False
        for i in range(6):
            for d in (step, -step):
                y = x.copy()
                y[i] += d
                c = cost(y)
                if c < best:
                    x, best, moved = y, c, True
        if not moved:
            step /= 2
    out = dict(pose)
    out["Arm_L"], out["Hand_L"] = [round(float(v), 2) for v in x[:3]], [round(max(0.0, float(x[3])), 2), 0, 0]
    out["Shoulder_L"] = [round(max(-25.0, min(25.0, float(x[4]))), 2), 0, round(max(-45.0, min(45.0, float(x[5]))), 2)]
    out["Tool_L"] = list(pose.get("Tool_R", [0, 0, 0]))
    return out


class TwoHanded(Move):
    """A move with both hands on the hilt in every frame written (solved frame by frame, so the hands stay together
    between keys too)."""

    def pose(self, t):
        return grip(super().pose(t))


def two_handed(move):
    return TwoHanded(move.name, move.keys)


# ---------------------------------------------------------------------------------------------------- the poses
# fencing stance: right foot forward, knees soft, the sword held out before the body with the point raised
STANCE = P(move=[0, 0, -0.05], root=[0, 0, -10],
           Thigh_R=[28, -4, 0], Leg_R=[-30, 0, 0], Thigh_L=[-18, 6, 0], Leg_L=[-24, 0, 0],
           Torso=[6, 0, 4], Head=[-6, 0, 0],
           Arm_R=[36, 26, 0], Hand_R=[62, 0, 0], Tool_R=[-40, 0, 0], Chest=[0, 0, 14],
           Arm_L=[12, 16, 0], Hand_L=[38, 0, 0])
LUNGE_LEGS = dict(Thigh_R=[50, -4, 0], Leg_R=[-55, 0, 0], Thigh_L=[-35, 8, 0], Leg_L=[-10, 0, 0])


def silver_feint():
    up = with_(STANCE, root=[0, 0, -32], Chest=[-6, 0, -18], Torso=[0, 0, -8],
               Arm_R=[140, 0, 0], Hand_R=[40, 0, 0], Tool_R=[-50, 0, -60], Arm_L=[40, 30, 0], Hand_L=[60, 0, 0])
    cut = with_(STANCE, move=[0, 0.12, -0.12], root=[0, 0, 28], Chest=[16, 0, 22], Torso=[10, 0, 10],
                Arm_R=[55, 32, 35], Hand_R=[8, 0, 0], Tool_R=[-85, 0, 0], Arm_L=[-10, 30, 0], Hand_L=[20, 0, 0], **LUNGE_LEGS)
    follow = with_(cut, root=[0, 0, 36], Chest=[18, 0, 28], Arm_R=[35, 40, 45], Hand_R=[10, 0, 0])
    return Move("mithril_auto1", [(0, STANCE, "linear"), (0.13, up, "inout"), (0.22, cut, "in"), (0.34, follow, "out"),
                                  (0.6, with_(STANCE, move=[0, 0.12, -0.05]), "inout")]), (0.13, 0.13, 0.22, 0.45)


def moonrise():
    low = with_(STANCE, move=[0, 0, -0.16], root=[0, 0, 22], Chest=[14, 0, 20], Torso=[10, 0, 10],
                Arm_R=[30, 45, 40], Hand_R=[30, 0, 0], Tool_R=[-80, 0, 0], Arm_L=[0, 25, 0], Hand_L=[30, 0, 0],
                Thigh_R=[45, -4, 0], Leg_R=[-60, 0, 0], Thigh_L=[-10, 8, 0], Leg_L=[-50, 0, 0])
    high = with_(STANCE, move=[0, 0.1, 0.02], root=[0, 0, -30], Chest=[-10, 0, -26], Torso=[-4, 0, -12],
                 Arm_R=[130, -60, -20], Hand_R=[10, 0, 0], Tool_R=[-80, 0, 0], Arm_L=[-20, 40, 0], Hand_L=[15, 0, 0])
    follow = with_(high, root=[0, 0, -38], Arm_R=[140, -75, -30])
    return Move("mithril_auto2", [(0, STANCE, "linear"), (0.12, low, "inout"), (0.21, high, "in"), (0.33, follow, "out"),
                                  (0.6, with_(STANCE, move=[0, 0.1, -0.05]), "inout")]), (0.12, 0.12, 0.21, 0.45)


def whirling_leaf():
    level = dict(Arm_R=[90, -5, 0], Hand_R=[5, 0, 0], Tool_R=[-88, 0, 0], Arm_L=[70, 60, 0], Hand_L=[10, 0, 0])
    wind = with_(STANCE, move=[0, 0, -0.1], root=[0, 0, 30], Chest=[0, 0, 25], Arm_R=[80, 40, 40], Hand_R=[20, 0, 0],
                 Tool_R=[-80, 0, 0], Thigh_R=[30, -4, 0], Leg_R=[-45, 0, 0], Thigh_L=[-10, 8, 0], Leg_L=[-40, 0, 0])
    keys = [(0, STANCE, "linear"), (0.12, wind, "inout")]
    # the whole body turns round clockwise (the sword arm swinging from the left across to the right, and on round)
    for i, yaw in enumerate((-60, -150, -240, -330)):
        keys.append((0.18 + 0.08 * i, with_(STANCE, move=[0, 0.05 * (i + 1), -0.08], root=[0, 0, yaw], Chest=[0, 0, -20],
                                             Thigh_R=[20, -4, 0], Leg_R=[-30, 0, 0], Thigh_L=[-5, 10, 0], Leg_L=[-30, 0, 0], **level),
                     "linear" if i else "in"))
    keys.append((0.58, with_(STANCE, move=[0, 0.25, -0.08], root=[0, 0, -370], Chest=[0, 0, -26], **level), "out"))
    keys.append((0.84, with_(STANCE, move=[0, 0.25, -0.05], root=[0, 0, -360]), "inout"))
    return Move("mithril_auto3", keys), (0.18, 0.2, 0.5, 0.7)


def falling_star():
    two = dict(Arm_L=[150, -25, 0], Hand_L=[40, 0, 0])
    crouch = with_(STANCE, move=[0, 0, -0.18], Thigh_R=[50, -4, 0], Leg_R=[-80, 0, 0], Thigh_L=[30, 6, 0], Leg_L=[-80, 0, 0],
                   Arm_R=[70, 25, 0], Hand_R=[60, 0, 0], Tool_R=[-30, 0, 0], Torso=[10, 0, 0], Chest=[-10, 0, 0], **two)
    air = with_(crouch, move=[0, 0.25, 0.45], root=[-8, 0, 0], Thigh_R=[40, -4, 0], Leg_R=[-60, 0, 0], Thigh_L=[20, 6, 0],
                Leg_L=[-70, 0, 0], Arm_R=[70, 25, 0], Hand_R=[60, 0, 0], Tool_R=[-30, 0, 0], Chest=[-18, 0, 0])
    strike = with_(STANCE, move=[0, 0.5, -0.2], root=[18, 0, 0], Torso=[22, 0, 0], Chest=[20, 0, 0], Head=[-20, 0, 0],
                   Arm_R=[100, 8, 0], Hand_R=[0, 0, 0], Tool_R=[-70, 0, 0], Arm_L=[60, -20, 0], Hand_L=[10, 0, 0], **LUNGE_LEGS)
    return Move("mithril_auto4", [(0, STANCE, "linear"), (0.12, crouch, "inout"), (0.28, air, "out"), (0.38, strike, "in"),
                                  (0.6, with_(strike, root=[12, 0, 0]), "out"), (0.95, with_(STANCE, move=[0, 0.5, -0.05]), "inout")]), \
        (0.28, 0.28, 0.4, 0.75)


def silver_comet():
    draw = with_(STANCE, move=[0, -0.1, -0.12], root=[0, 0, -40], Chest=[0, 0, -20], Arm_R=[10, 22, 0], Hand_R=[70, 0, 0],
                 Tool_R=[-80, 0, 0], Arm_L=[70, 20, 30], Hand_L=[10, 0, 0], Thigh_R=[35, -4, 0], Leg_R=[-45, 0, 0])
    thrust = with_(STANCE, move=[0, 1.6, -0.15], root=[8, 0, 15], Torso=[14, 0, 8], Chest=[8, 0, 10], Head=[-18, 0, 0],
                   Arm_R=[85, 0, 0], Hand_R=[0, 0, 0], Tool_R=[-45, 0, 0], Arm_L=[-30, 35, 0], Hand_L=[10, 0, 0], **LUNGE_LEGS)
    return Move("mithril_dash", [(0, STANCE, "linear"), (0.14, draw, "inout"), (0.26, thrust, "in"),
                                 (0.4, with_(thrust, move=[0, 1.8, -0.15]), "out"), (0.65, with_(STANCE, move=[0, 1.8, -0.05]), "inout")]), \
        (0.14, 0.18, 0.32, 0.5)


def starfall():
    tuck = with_(STANCE, move=[0, 0.1, 0.25], Thigh_R=[100, -4, 0], Leg_R=[-120, 0, 0], Thigh_L=[100, 4, 0], Leg_L=[-120, 0, 0],
                 Torso=[25, 0, 0], Chest=[20, 0, 0], Arm_R=[100, -10, 0], Hand_R=[80, 0, 0], Arm_L=[100, 10, 0], Hand_L=[80, 0, 0])
    keys = [(0, STANCE, "linear"), (0.08, with_(tuck, root=[40, 0, 0]), "in")]
    for i, p in enumerate((130, 220, 310)):
        keys.append((0.08 + 0.07 * (i + 1), with_(tuck, root=[p, 0, 0]), "linear"))
    raised = with_(STANCE, move=[0, 0.3, 0.2], root=[360, 0, 0], Torso=[-6, 0, 0], Chest=[-12, 0, 0], Arm_R=[70, 25, 0],
                   Hand_R=[60, 0, 0], Tool_R=[-30, 0, 0], Arm_L=[150, -20, 0], Hand_L=[40, 0, 0])
    strike = with_(STANCE, move=[0, 0.5, -0.15], root=[378, 0, 0], Torso=[20, 0, 0], Chest=[18, 0, 0], Head=[-25, 0, 0],
                   Arm_R=[95, 5, 0], Hand_R=[0, 0, 0], Tool_R=[-70, 0, 0], Arm_L=[40, -10, 0], Hand_L=[10, 0, 0], **LUNGE_LEGS)
    keys += [(0.36, raised, "out"), (0.46, strike, "in"), (0.62, with_(strike, root=[372, 0, 0]), "out"),
             (0.86, with_(STANCE, move=[0, 0.5, -0.05], root=[360, 0, -10]), "inout")]
    return Move("mithril_air", keys), (0.36, 0.36, 0.47, 0.7)


def tempest():
    f1, _ = moonrise()
    f2, _ = whirling_leaf()
    f3, _ = falling_star()
    keys = []
    # a rising cut (Moonrise's), a spinning back-cut (Whirling Leaf's turn) and the leaping cleave (Falling Star's)
    for t, pose, e in f1.keys[:-1]:
        keys.append((t, pose, e))
    o = keys[-1][0] + 0.04
    for t, pose, e in f2.keys[2:-1]:
        keys.append((o + t - f2.keys[2][0], pose, e))
    o2 = keys[-1][0] + 0.06
    for t, pose, e in f3.keys[1:]:
        p = dict(pose)
        p["root"] = list(np.array(p.get("root", [0, 0, 0])) + np.array([0, 0, -360]))
        keys.append((o2 + t - f3.keys[1][0], p, e))
    m = Move("mithril_tempest", keys)
    a = 0.12, 0.21
    b = o, o + f2.keys[-2][0] - f2.keys[2][0]
    c = o2 + 0.28 - 0.12, o2 + 0.4 - 0.12
    phases = [[0.0, a[0], a[1], o, o], [o, o, b[1], o2, o2], [o2, c[0], c[1], o2 + 0.75 - 0.12, m.duration]]
    return m, phases


# ---------------------------------------------------------------------------------------------------- two swords
SIDES = {"_R": "_L", "_L": "_R"}


def mirror(pose):
    """The same pose left for right: joints swap sides, and every roll, yaw and sideways shift changes sign."""
    out = {}
    for k, v in pose.items():
        if k == "move":
            out[k] = [-v[0], v[1], v[2]]
            continue
        name = k[:-2] + SIDES[k[-2:]] if k[-2:] in SIDES else k
        out[name] = [v[0], -v[1], -v[2]]
    return out


# both swords held out before the body, points raised, the off-hand blade a little lower
DUAL_STANCE = with_(STANCE, root=[0, 0, 0], Thigh_R=[20, -6, 0], Leg_R=[-26, 0, 0], Thigh_L=[-12, 8, 0], Leg_L=[-22, 0, 0],
                    Arm_R=[40, -10, 8], Hand_R=[50, 0, 0], Tool_R=[-40, 0, 0], Arm_L=[30, 10, -8], Hand_L=[55, 0, 0],
                    Tool_L=[-25, 0, 0])
GUARD_L = dict(Arm_L=[55, 15, -25], Hand_L=[70, 0, 0], Tool_L=[-30, 0, 0])


def restance(move, name, stance, keep):
    """A one-sword move danced from the dual stance: the other arm holds its guard (keep) throughout."""
    keys = []
    last = len(move.keys) - 1
    for i, (t, pose, e) in enumerate(move.keys):
        p = dict(stance) if i in (0, last) else dict(pose)
        if 0 < i < last:
            p.update({k: list(v) for k, v in keep.items()})
        if i == last:
            p["move"] = list(pose.get("move", [0, 0, 0]))
        keys.append((t, p, e))
    return Move(name, keys)


def twin_fang():
    m, timing = silver_feint()
    return restance(m, "mithril_dual_auto1", DUAL_STANCE, GUARD_L), timing


def left_crescent():
    # Moonrise danced from the mirrored stance with the left arm on guard, then mirrored whole: the left blade cuts
    m, timing = moonrise()
    m = restance(m, "x", mirror(DUAL_STANCE), GUARD_L)
    return Move("mithril_dual_auto2", [(t, mirror(p), e) for t, p, e in m.keys]), timing


def crossed_moons():
    crossed = with_(DUAL_STANCE, move=[0, 0, -0.06], Torso=[-6, 0, 0], Chest=[-10, 0, 0],
                    Arm_R=[160, 22, 0], Hand_R=[50, 0, 0], Tool_R=[-55, 0, 0], Arm_L=[160, -22, 0], Hand_L=[50, 0, 0], Tool_L=[-55, 0, 0])
    apart = with_(DUAL_STANCE, move=[0, 0.25, -0.16], Torso=[18, 0, 0], Chest=[12, 0, 0], Head=[-14, 0, 0],
                  Arm_R=[55, -50, -25], Hand_R=[5, 0, 0], Tool_R=[-85, 0, 0], Arm_L=[55, 50, 25], Hand_L=[5, 0, 0], Tool_L=[-85, 0, 0],
                  **LUNGE_LEGS)
    follow = with_(apart, Arm_R=[35, -65, -35], Arm_L=[35, 65, 35])
    return Move("mithril_dual_auto3", [(0, DUAL_STANCE, "linear"), (0.15, crossed, "inout"), (0.25, apart, "in"), (0.38, follow, "out"),
                                       (0.66, with_(DUAL_STANCE, move=[0, 0.25, -0.05]), "inout")]), (0.15, 0.15, 0.26, 0.5)


def cyclone():
    wings = dict(Arm_R=[0, -88, 0], Hand_R=[0, 0, 0], Tool_R=[-90, 0, 0], Arm_L=[0, 88, 0], Hand_L=[0, 0, 0], Tool_L=[-90, 0, 0],
                 Torso=[4, 0, 0], Thigh_R=[12, -8, 0], Leg_R=[-20, 0, 0], Thigh_L=[12, 8, 0], Leg_L=[-20, 0, 0])
    keys = [(0, DUAL_STANCE, "linear"), (0.12, with_(DUAL_STANCE, move=[0, 0, -0.1], root=[0, 0, 40], Chest=[0, 0, 30],
                                                       Arm_R=[20, -60, 30], Arm_L=[20, 60, 30]), "inout")]
    # two whole turns, clockwise, both blades out like the sails of a windmill
    for i in range(1, 8):
        keys.append((0.12 + 0.07 * i, with_(DUAL_STANCE, move=[0, 0.04 * i, -0.04], root=[0, 0, 40 - 100 * i], **wings),
                     "in" if i == 1 else "linear"))
    keys.append((0.75, with_(DUAL_STANCE, move=[0, 0.3, -0.06], root=[0, 0, -720], **wings), "out"))
    keys.append((1.0, with_(DUAL_STANCE, move=[0, 0.3, -0.05], root=[0, 0, -720]), "inout"))
    return Move("mithril_dual_auto4", keys), (0.19, 0.19, 0.68, 0.85)


def twin_comet():
    draw = with_(DUAL_STANCE, move=[0, -0.1, -0.14], Torso=[-4, 0, 0], Arm_R=[-25, -20, 0], Hand_R=[100, 0, 0], Tool_R=[-60, 0, 0],
                 Arm_L=[-25, 20, 0], Hand_L=[100, 0, 0], Tool_L=[-60, 0, 0], Thigh_R=[35, -4, 0], Leg_R=[-50, 0, 0])
    thrust = with_(DUAL_STANCE, move=[0, 1.7, -0.15], Torso=[16, 0, 0], Chest=[8, 0, 0], Head=[-18, 0, 0],
                   Arm_R=[85, -6, 4], Hand_R=[0, 0, 0], Tool_R=[-45, 0, 0], Arm_L=[85, 6, -4], Hand_L=[0, 0, 0], Tool_L=[-45, 0, 0],
                   **LUNGE_LEGS)
    return Move("mithril_dual_dash", [(0, DUAL_STANCE, "linear"), (0.14, draw, "inout"), (0.26, thrust, "in"),
                                      (0.4, with_(thrust, move=[0, 1.9, -0.15]), "out"),
                                      (0.68, with_(DUAL_STANCE, move=[0, 1.9, -0.05]), "inout")]), (0.14, 0.18, 0.32, 0.52)


def falling_stars():
    tuck = with_(DUAL_STANCE, move=[0, 0.1, 0.25], Thigh_R=[100, -4, 0], Leg_R=[-120, 0, 0], Thigh_L=[100, 4, 0], Leg_L=[-120, 0, 0],
                 Torso=[25, 0, 0], Chest=[20, 0, 0], Arm_R=[100, -20, 0], Hand_R=[80, 0, 0], Arm_L=[100, 20, 0], Hand_L=[80, 0, 0])
    keys = [(0, DUAL_STANCE, "linear"), (0.08, with_(tuck, root=[40, 0, 0]), "in")]
    for i, p in enumerate((130, 220, 310)):
        keys.append((0.08 + 0.07 * (i + 1), with_(tuck, root=[p, 0, 0]), "linear"))
    raised = with_(DUAL_STANCE, move=[0, 0.3, 0.2], root=[360, 0, 0], Torso=[-6, 0, 0], Chest=[-12, 0, 0],
                   Arm_R=[170, -12, 0], Hand_R=[60, 0, 0], Tool_R=[-50, 0, 0], Arm_L=[170, 12, 0], Hand_L=[60, 0, 0], Tool_L=[-50, 0, 0])
    strike = with_(DUAL_STANCE, move=[0, 0.5, -0.15], root=[378, 0, 0], Torso=[20, 0, 0], Chest=[18, 0, 0], Head=[-25, 0, 0],
                   Arm_R=[95, -12, 0], Hand_R=[0, 0, 0], Tool_R=[-70, 0, 0], Arm_L=[95, 12, 0], Hand_L=[0, 0, 0], Tool_L=[-70, 0, 0],
                   **LUNGE_LEGS)
    keys += [(0.36, raised, "out"), (0.46, strike, "in"), (0.62, with_(strike, root=[372, 0, 0]), "out"),
             (0.86, with_(DUAL_STANCE, move=[0, 0.5, -0.05], root=[360, 0, 0]), "inout")]
    return Move("mithril_dual_air", keys), (0.36, 0.36, 0.47, 0.7)


def chain(name, parts):
    """Moves danced one into the next: each part's own return to the stance is dropped (but for the last), and the
    whole turns it ended on carry into the next. Returns the move and the time each part's own clock starts at."""
    keys, offsets, t0, turns = [], [], 0.0, np.zeros(3)
    for n, m in enumerate(parts):
        ks = m.keys if n == 0 else m.keys[1:]
        if n < len(parts) - 1:
            ks = ks[:-1]
        base = 0.0 if n == 0 else m.keys[1][0]
        start = 0.0 if n == 0 else t0 + 0.05
        offsets.append(start - base)
        for t, pose, e in ks:
            p = dict(pose)
            p["root"] = list(np.array(p.get("root", [0, 0, 0]), float) + turns)
            keys.append((start + t - base, p, e))
        last = np.array(m.keys[-1][1].get("root", [0, 0, 0]), float)
        turns = turns + np.round(last / 360) * 360
        t0 = keys[-1][0]
    return Move(name, keys), offsets


def moonlit_dance():
    """The two-sword innate skill: Twin Fang, Left Crescent, the Cyclone and Crossed Moons, one into the next.
    Phases: [start, pre-delay, contact, recovery, end, hand]."""
    parts = [twin_fang(), left_crescent(), cyclone(), crossed_moons()]
    m, offsets = chain("mithril_moonlit_dance", [p[0] for p in parts])
    hands = ["main", "off", "both", "both"]
    phases = []
    for i, ((_, (antic, pre, contact, recovery)), off, hand) in enumerate(zip(parts, offsets, hands)):
        begin = 0.0 if i == 0 else phases[-1][4]
        end = offsets[i + 1] + parts[i + 1][0].keys[1][0] - 0.05 if i + 1 < len(parts) else m.duration
        phases.append([begin, off + pre, off + contact, min(end, off + recovery), end, hand])
    return m, phases


def hold_idle():
    """Standing ready: the guard, breathing slowly (loops)."""
    keys = []
    for i in range(5):
        t = 2.4 * i / 4
        b = math.sin(math.pi * i / 2)
        keys.append((t, with_(STANCE, Chest=[2 * b, 0, 6], Head=[-6 - b, 0, 0], move=[0, 0, -0.05 + 0.006 * b]), "inout"))
    return Move("mithril_idle", keys)


def hold_walk(name="mithril_walk", period=1.0, stride=26, lean=4, bob=0.025, sway=6):
    """Walking (or running) with the sword held in both hands before the body (loops). Legs swing in time, the body
    bobs twice a stride, the blade sways a little with the steps."""
    keys = []
    n = 8
    for i in range(n + 1):
        t = period * i / n
        a = 2 * math.pi * i / n
        sw = math.sin(a)
        knee_r = -10 - 30 * max(0.0, math.sin(a + math.pi / 2))
        knee_l = -10 - 30 * max(0.0, math.sin(a - math.pi / 2))
        keys.append((t, with_(STANCE, root=[lean, 0, 0], move=[0, 0, -0.04 + bob * abs(math.cos(a))],
                              Thigh_R=[stride * sw, -2, 0], Leg_R=[knee_r, 0, 0], Thigh_L=[-stride * sw, 2, 0], Leg_L=[knee_l, 0, 0],
                              Torso=[2, 0, -3 * sw], Chest=[0, 0, 6 + 3 * sw], Head=[-4 - lean, 0, 0],
                              Arm_R=[36 + sway * sw, 14, 0]), "linear"))
    return Move(name, keys)


def hold_run():
    return hold_walk("mithril_run", period=0.7, stride=42, lean=12, bob=0.05, sway=10)


def hold_guard():
    """Guarding: the blade held level across the body above the head, ready to take a blow (loops)."""
    guard = with_(STANCE, move=[0, 0, -0.08], root=[0, 0, -20], Chest=[0, 0, 15], Arm_R=[120, 10, 30], Hand_R=[60, 0, 0],
                  Tool_R=[-60, 0, 75], Thigh_R=[30, -4, 0], Leg_R=[-40, 0, 0], Thigh_L=[-15, 8, 0], Leg_L=[-30, 0, 0])
    return Move("mithril_guard", [(0, guard, "linear"), (1.0, with_(guard, move=[0, 0, -0.09]), "inout"), (2.0, guard, "inout")])


HOLDS = [hold_idle, hold_walk, hold_run, hold_guard]

MOVES = [silver_feint, moonrise, whirling_leaf, falling_star, silver_comet, starfall]
DUAL = [(twin_fang, "main"), (left_crescent, "off"), (crossed_moons, "both"), (cyclone, "both"), (twin_comet, "both"),
        (falling_stars, "both")]


# ---------------------------------------------------------------------------------------------------- preview
BONES = [("Root", "Torso"), ("Torso", "Chest"), ("Chest", "Head"), ("Chest", "Arm_R"), ("Arm_R", "Hand_R"), ("Hand_R", "Tool_R"),
         ("Chest", "Arm_L"), ("Arm_L", "Hand_L"), ("Hand_L", "Tool_L"), ("Root", "Thigh_R"), ("Thigh_R", "Leg_R"),
         ("Root", "Thigh_L"), ("Thigh_L", "Leg_L")]


def preview(move, path):
    from PIL import Image, ImageDraw
    times = [move.duration * i / 9 for i in range(10)]
    cell, s = 150, 55
    img = Image.new("RGB", (cell * len(times), cell * 3), (245, 245, 240))
    d = ImageDraw.Draw(img)
    for col, t in enumerate(times):
        w = world(locals_for(move.pose(t)))
        pos = {j: w[j][:3, 3] for j in JOINTS}
        foot = {"Leg_R": w["Leg_R"] @ np.array([0, 0.39, 0, 1]), "Leg_L": w["Leg_L"] @ np.array([0, 0.39, 0, 1])}
        tip = (w["Tool_R"] @ BLADE)[:3]
        head_top = (w["Head"] @ np.array([0, 0.3, 0, 1]))[:3]
        for row, (a, b) in enumerate(((0, 2), (1, 2), (0, 1))):    # front (x, z), side (y, z), top (x, y)
            ox, oy = col * cell + cell / 2, row * cell + (cell * 0.9 if row < 2 else cell / 2)
            pr = lambda v: (ox + v[a] * s if row != 1 else ox + v[a] * s - 20, oy - v[b] * s)
            segs = [(pos[i], pos[j]) for i, j in BONES] + [(pos["Leg_R"], foot["Leg_R"][:3]), (pos["Leg_L"], foot["Leg_L"][:3]),
                                                             (pos["Head"], head_top)]
            for p0, p1 in segs:
                d.line([pr(p0), pr(p1)], fill=(60, 60, 70), width=2)
            d.line([pr(pos["Tool_R"]), pr(tip)], fill=(60, 120, 230), width=3)
            d.line([pr(pos["Tool_L"]), pr((w["Tool_L"] @ BLADE)[:3])], fill=(40, 170, 90), width=2)
            d.line([pr(pos["Arm_R"]), pr(pos["Hand_R"]), pr(pos["Tool_R"])], fill=(200, 60, 60), width=2)
        d.text((col * cell + 4, 2), "%.2fs" % t, fill=(0, 0, 0))
    for row, label in enumerate(("front", "side (facing right)", "top (facing up)")):
        d.text((4, row * cell + 14), label, fill=(120, 0, 0))
    img.save(path)


# ---------------------------------------------------------------------------------------------------- main
def main():
    for f in glob.glob(os.path.join(OUT, "combat", "mithril_*.json")) + glob.glob(os.path.join(OUT, "combat", "data", "mithril_*.json")):
        os.remove(f)
    want_preview = "preview" in sys.argv[1:]
    for fn in HOLDS:
        m = two_handed(fn())
        m.write()
        print(m.name, "loop, length %.3f" % m.duration)
        if want_preview:
            preview(m, os.path.join("tools", "anim_%s.png" % m.name))
    for fn in MOVES:
        m, timing = fn()
        m = two_handed(m)
        m.write()
        trail(m.name, [(timing[1], timing[2])])
        print(m.name, "antic/pre/contact/recovery", timing, "length %.3f" % m.duration)
        if want_preview:
            preview(m, os.path.join("tools", "anim_%s.png" % m.name))
    for fn, hand in DUAL:
        m, timing = fn()
        m.write()
        trail(m.name, [(timing[1], timing[2], hand)])
        print(m.name, hand, "antic/pre/contact/recovery", [round(v, 3) for v in timing], "length %.3f" % m.duration)
        if want_preview:
            preview(m, os.path.join("tools", "anim_%s.png" % m.name))
    m, phases = moonlit_dance()
    m.write()
    trail(m.name, [(p[1], p[2], p[5]) for p in phases])
    print(m.name, "phases", [[round(v, 3) if isinstance(v, float) else v for v in p] for p in phases], "length %.3f" % m.duration)
    if want_preview:
        preview(m, os.path.join("tools", "anim_%s.png" % m.name))
    m, phases = tempest()
    m = two_handed(m)
    m.write()
    trail(m.name, [(p[1], p[2]) for p in phases])
    print(m.name, "phases", [[round(v, 3) for v in p] for p in phases], "length %.3f" % m.duration)
    if want_preview:
        preview(m, os.path.join("tools", "anim_%s.png" % m.name))


if __name__ == "__main__":
    main()
