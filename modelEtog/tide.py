"""Upgrade the edited scene from 74f05ec in place."""

import os
import math
import random
from math import sin, cos, pi, tau, sqrt
from pathlib import Path
import bpy
import bmesh
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

root = Path(__file__).resolve().parent
source = os.getenv("KRAKEN_BASE", str(root / "ModelEtog.blend"))
bpy.ops.wm.open_mainfile(filepath=source)
scene = bpy.context.scene
if scene.get("kraken"):
    print("Scene already upgraded")
    raise SystemExit(0)
assert scene.get("shark_cove")
rng = random.Random(159)


def collection(num):
    return next(c for c in scene.collection.children if c.name.startswith(num + " |"))


def kind(o):
    return o.name.split("(")[0].split(".")[0]


def center(o):
    return sum((o.matrix_world @ Vector(v) for v in o.bound_box), Vector()) / 8


def move(o, v):
    o.matrix_world = Matrix.Translation(v) @ o.matrix_world


def drop(objs):
    bpy.data.batch_remove(ids=list(objs))


def group(name):
    col = bpy.data.collections.new(name)
    scene.collection.children.link(col)
    return col


def mat(prefix):
    return next(m for m in bpy.data.materials if m.name.startswith(prefix))


def paint(label, rgb, rough=0.4, metal=0):
    m = bpy.data.materials.new(label)
    m.use_nodes = True
    m.diffuse_color = (*rgb, 1)
    bs = m.node_tree.nodes.get("Principled BSDF")
    bs.inputs["Base Color"].default_value = m.diffuse_color
    bs.inputs["Roughness"].default_value = rough
    bs.inputs["Metallic"].default_value = metal
    return m


def link(label, data, material, smooth=False):
    o = bpy.data.objects.new(label, data)
    col.objects.link(o)
    data.materials.append(material)
    if smooth:
        for p in data.polygons:
            p.use_smooth = True
    return o


def mesh(label, pts, faces, m, smooth=True):
    data = bpy.data.meshes.new(label)
    data.from_pydata(pts, [], faces)
    data.update()
    return link(label, data, m, smooth)


def primitive(label, center, m, fn, smooth=False, **kw):
    bm = bmesh.new()
    fn(bm, **kw)
    data = bpy.data.meshes.new(label)
    bm.to_mesh(data)
    bm.free()
    o = link(label, data, m, smooth)
    o.location = center
    return o


def sphere(label, center, radii, m, n=16):
    o = primitive(
        label, center, m, bmesh.ops.create_uvsphere, True, u_segments=n, v_segments=max(6, n // 2), radius=1
    )
    o.scale = radii
    return o


def box(label, center, dims, m, bevel=0.004):
    o = primitive(label, center, m, bmesh.ops.create_cube, size=1, matrix=Matrix.Diagonal((*dims, 1)))
    if bevel:
        mod = o.modifiers.new("Фаска", "BEVEL")
        mod.width, mod.segments = bevel, 2
    return o


def bar(label, a, b, r, m, r2=None, n=14):
    a, b = Vector(a), Vector(b)
    o = primitive(
        label,
        (a + b) / 2,
        m,
        bmesh.ops.create_cone,
        radius1=r,
        radius2=r if r2 is None else r2,
        depth=(b - a).length,
        segments=n,
        cap_ends=True,
    )
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = (b - a).to_track_quat("Z", "Y")
    return o


def cord(label, points, r, m, loop=False):
    data = bpy.data.curves.new(label, "CURVE")
    data.dimensions = "3D"
    data.bevel_depth = r
    data.bevel_resolution = 2
    sp = data.splines.new("POLY")
    sp.points.add(len(points) - 1)
    for p, v in zip(sp.points, points):
        p.co = (*v, 1)
    sp.use_cyclic_u = loop
    return link(label, data, m)


def loft(label, rings, m, smooth=True):
    n = len(rings[0])
    end = n * (len(rings) - 1)
    faces = []
    for i in range(0, end, n):
        for j in range(n):
            a, b = i + j, i + (j + 1) % n
            faces.append((a, b, b + n, a + n))
    faces.extend([tuple(reversed(range(n))), tuple(range(end, end + n))])
    return mesh(label, [v for ring in rings for v in ring], faces, m, smooth)


foam, brass, rope, oak, tar, red, cream, skin, black = [
    mat(k)
    for k in (
        "Foam",
        "Gold",
        "Rope",
        "Wood | свет",
        "Wood | тём",
        "Fabric | алый",
        "Fabric | руб",
        "Skin",
        "Cloth",
    )
]
teal = mat("Бирюзовая эмаль")
glass = mat("Lantern")
water = mat("Water")
# Increase the furniture proportions without moving the top contact plane.
col = collection("00")
table = bpy.data.objects["столешница"]
top = -0.01


def resize(o, loc, dims):
    for v in o.data.vertices:
        v.co = Vector([math.copysign(d / 2, c) for c, d in zip(v.co, dims)])
    o.location = loc
    o.scale = (1, 1, 1)
    o.data.update()


resize(table, (3, -2, top - 0.34), (35, 25, 0.68))
for o in list(col.objects):
    x, y, z = o.location
    X = 3 + math.copysign(16.19, x)
    Y = -2 + math.copysign(11.16, y)
    if kind(o) == "ножка":
        resize(o, (X, Y, -6.62), (1.28, 1.28, 12))
        box("Капитель ножки", (X, Y, -1.47), (1.57, 1.57, 1.61), oak, 0.08)
        for h in [-2.34, -11.83]:
            box("Поясок ножки", (X, Y, h), (1.395, 1.395, 0.144), tar, 0.025)
    if kind(o) == "опора":
        resize(o, (X, Y, -12.67), (1.52, 1.52, 0.39))
    if kind(o) == "царга":
        if abs(x) > 1:
            resize(o, (X, -2, -1.38), (0.39, 22.32, 1.42))
        else:
            resize(o, (3, Y, -1.38), (32.38, 0.39, 1.42))
drop(o for o in col.objects if kind(o) == "шов")
for y in range(-14, 11, 2):
    cord("Стык досок", [(-14.29, y, top - 0.013), (20.29, y, top - 0.013)], 0.014, tar)
# A thin puddle with a flat underside, tapered meniscus and small travelling ripples.
col = collection("03")
river = bpy.data.objects["река"]
old = BVHTree.FromObject(river, bpy.context.evaluated_depsgraph_get())
assert len(river.data.vertices) == 361 * 320
for v in river.data.vertices:
    i, j = divmod(v.index, 320)
    x, y, z = v.co
    edge = min(1, min(i, 360 - i) / 12, max(0, min(j, 160 - j)) / 14)
    wave = 0.006 * sin(7 * x + 4 * y + sin(6 * y)) + 0.004 * cos(14 * x - 9 * y) + 0.002 * cos(26 * y - 4 * x)
    # Intersect the wood by half a thousandth to avoid coplanar flicker.
    v.co.z = (
        top - 0.0005
        if j > 160
        else top
        + 0.003
        + edge**0.72 * (0.047 + wave + 0.014 * math.exp(-0.63 * ((x - 3.83) ** 2 + (y + 1.44) ** 2)))
    )
    if x < -2.76:
        v.co.x = -2.76 + (x + 2.76) * 0.045
river.data.update()
bpy.context.view_layer.update()
tree = BVHTree.FromObject(river, bpy.context.evaluated_depsgraph_get())


def level(x, y, model=tree):
    pt = model.ray_cast((x, y, 2), (0, 0, -1))[0]
    return pt.z if pt else top


# Colour varies on broad scales. Fine ripples affect highlights separately.
nt = water.node_tree
nodes = nt.nodes
bs = nodes.get("Principled BSDF")
tex = next(n for n in nodes if n.type == "TEX_NOISE")
ramp = next(n for n in nodes if n.type == "VALTORGB")
tex.inputs["Scale"].default_value = 0.67
tex.inputs["Detail"].default_value = 4
els = ramp.color_ramp.elements
while len(els) > 1:
    els.remove(els[-1])
for i, (p, c) in enumerate(
    [
        (0.18, (0.002, 0.055, 0.12)),
        (0.405, (0.004, 0.166, 0.255)),
        (0.575, (0.005, 0.33, 0.369)),
        (0.744, (0.065, 0.53, 0.466)),
        (0.86, (0.24, 0.7, 0.61)),
    ]
):
    e = els.new(p) if i else els[0]
    e.position, e.color = p, (*c, 1)
micro = nodes.new("ShaderNodeTexNoise")
micro.inputs["Scale"].default_value = 7.5
micro.inputs["Detail"].default_value = 3
micro.inputs["Distortion"].default_value = 0.36
nt.links.new(tex.inputs[0].links[0].from_socket, micro.inputs[0])
bump = next(n for n in nodes if n.type == "BUMP")
nt.links.new(micro.outputs[0], bump.inputs["Height"])
bump.inputs["Strength"].default_value = 0.19
bump.inputs["Distance"].default_value = 0.017
bs.inputs["Roughness"].default_value = 0.134
bs.inputs["Transmission Weight"].default_value = 0.21
bs.inputs["Metallic"].default_value = 0.018
water.diffuse_color = (0.009, 0.265, 0.33, 1)

# One closed stream. The underside follows a circular segment inside the cup.
# Beyond the lip it turns into a curved, narrowing sheet with rounded sides.
drop(
    o
    for o in col.objects
    if kind(o) in ("вода", "водопад", "брызги") or (kind(o) == "пена" and center(o).x < -1.28)
)


def smooth(t):
    t = max(0, min(1, t))
    return t * t * (3 - 2 * t)


def section(x, u, upper):
    q = max(0, min(1, (x + 2.79) / 1.46))
    a = smooth((x + 2.79) / 0.68)
    b = smooth((x + 2.05) / 0.65)
    y = 0.55 + u * (1.49 - 0.19 * a + 0.46 * b + 0.034 * a * sin(12 * x + 4 * u)) - 0.20 * q * q
    inside = 2.54 - sqrt(2.352**2 - (1.49 * u) ** 2)
    crest = 0.755 + 0.021 * sin(9 * u + 3 * x) + 0.015 * sin(24 * u - 4 * x) + 0.008 * cos(42 * u + x)
    thickness = max(0.007, crest - inside)
    z = inside + thickness * 0.5
    z = (1 - a) * z + a * (
        0.704 - 0.684 * smooth((x + 2.77) / 1.39) + 0.024 * sin(17 * u + 4 * x) + 0.017 * cos(32 * u + x)
    )
    half = (1 - a) * thickness * 0.5 + a * (0.082 - 0.066 * b + 0.009 * sin(15 * u + 3 * x))
    z += upper * half * max(0, 1 - u * u) ** (0.18 + 0.13 * a)
    return x, y, max(0.003, z)


rings = []
for i in range(221):
    x = -7.47 + 6.13 * i / 220
    rings.append([section(x, cos(tau * j / 224), 1 if j <= 112 else -1) for j in range(224)])
fall = loft("водопад", rings, water)
for i in range(62):
    start = rng.uniform(-2.78, -1.78)
    u = rng.uniform(-0.965, 0.965)
    pts = [section(start + j * 0.011, u + 0.003 * sin(j * 0.37 + i), 1) for j in range(rng.randint(5, 22))]
    cord("Струя", pts, rng.uniform(0.003, 0.009), foam)
for i in range(255):
    x, y = rng.gauss(-1.58, 0.113), rng.uniform(-1.22, 1.95)
    r = rng.uniform(0.004, 0.026)
    sphere("Брызги", (x, y, level(x, y) + 0.012 + rng.random() ** 4 * 0.154), (r, r, r * 1.39), foam, 8)
for o in col.objects:
    if kind(o) == "пена":
        for sp in o.data.splines:
            for p in sp.points:
                x, y = p.co.xy
                p.co.z = level(x, y) + 0.003
        o.data.bevel_depth *= 0.62
    if kind(o) == "волна":
        x, y = o.location.xy
        o.location.z = level(x, y) + o.dimensions.z * 0.145
        o.scale *= 0.81
# Keep the crew, hull and marine life at the new waterline.
draft = -0.051
for num in ["05", "09"]:
    for o in collection(num).objects:
        move(o, (0, 0, draft))
for o in collection("08").objects:
    if o.type == "CURVE":
        for sp in o.data.splines:
            for p in sp.points:
                p.co.z = level(*p.co.xy) + 0.003
        o.data.bevel_depth *= 0.72
    elif o.get("shark_id"):
        for v in o.data.vertices:
            v.co.z += level(*v.co.xy) - level(*v.co.xy, old)
    elif kind(o) == "Капля":
        x, y = o.location.xy
        o.location.z += level(x, y) - level(x, y, old)
    elif o.location.length < 0.0001:
        for v in o.data.vertices:
            v.co.z = max(0.002, v.co.z + draft)
        o.data.update()
    else:
        move(o, (0, 0, draft))
col = collection("07")
drop(o for o in col.objects if kind(o) == "рябь")
fish = [center(o) for o in col.objects if kind(o) == "рыба"]
for o in col.objects:
    c = center(o)
    if kind(o) in ("буй", "полоса буя", "мачта буя", "флажок буя", "лист кувшинки", "цветок кувшинки"):
        move(o, (0, 0, level(c.x, c.y) - level(c.x, c.y, old) - 0.032))
    if kind(o) in ("рыба", "глаз", "хвост") and any((p - c).length < 0.23 for p in fish):
        move(o, (0, 0, -0.134))
for i, p in enumerate(fish):
    for s in [-1, 1]:
        pts = []
        for j in range(17):
            t = j / 16
            x = p.x + (2 * i - 1) * (0.078 + t * 0.169)
            y = p.y + s * (0.034 + 0.079 * t + 0.012 * sin(t * 4))
            pts.append((x, y, level(x, y) + 0.002))
        cord("След рыбки", pts, 0.004, foam)

# The octopus looks out along the axis of the mug. All eight arms curl inside the lip.
col = group("12 | Красный кракен")
ruby = paint("Кракен | киноварь", (0.69, 0.016, 0.013), 0.27)
scarlet = paint("Кракен | коралловый", (0.91, 0.069, 0.027), 0.29)
peach = paint("Кракен | присоски", (1, 0.345, 0.163), 0.34)
deep = paint("Кракен | винный", (0.283, 0.008, 0.006), 0.36)
amber = paint("Кракен | янтарь", (1, 0.451, 0.024), 0.19)
jet = mat("Обсидиан")


def catmull(ctrl, n):
    pts = [Vector(ctrl[0])] + [Vector(v) for v in ctrl] + [Vector(ctrl[-1])]
    out = []
    for i in range(1, len(pts) - 2):
        a, b, c, d = pts[i - 1 : i + 3]
        for j in range(n):
            t = j / n
            out.append(
                0.5
                * (
                    2 * b
                    + (c - a) * t
                    + (2 * a - 5 * b + 4 * c - d) * t * t
                    + (3 * b - a - 3 * c + d) * t * t * t
                )
            )
    return out + [pts[-1]]


def ring(label, p, axis, r, t, m):
    axis = Vector(axis).normalized()
    u = axis.orthogonal().normalized()
    v = axis.cross(u)
    return cord(
        label, [Vector(p) + r * (u * cos(j * tau / 20) + v * sin(j * tau / 20)) for j in range(20)], t, m, True
    )


def tube(label, ctrl, r0, r1, m, cups=False):
    path = catmull(ctrl, 12)
    sections = []
    axis = Vector((1, -0.23, 0.04))
    for j, p in enumerate(path):
        t = j / (len(path) - 1)
        tangent = (path[min(j + 1, len(path) - 1)] - path[max(j - 1, 0)]).normalized()
        axis = (axis - tangent * axis.dot(tangent)).normalized()
        side = tangent.cross(axis)
        r = r1 + (r0 - r1) * (1 - t) ** 0.87
        sections.append([p + r * (axis * cos(a) + side * sin(a)) for a in (tau * i / 22 for i in range(22))])
        if cups and j % 5 == 2 and 0.14 < t < 0.92:
            for s in (-1, 1):
                normal = (axis + 0.368 * s * side).normalized()
                c = p + normal * r * 0.977
                ring("Венчик присоски", c, normal, r * 0.186, r * 0.071, peach)
                bar("Сердцевина присоски", c - normal * 0.015, c + normal * 0.002, r * 0.157, deep, n=12)
    return loft(label, sections, m)


# Coordinates measured in the circular YZ section of the porcelain.
arms = [
    [
        (-0.18, 2.13),
        (-0.66, 1.96),
        (-1.04, 2.16),
        (-1.21, 2.82),
        (-1.06, 3.27),
        (-0.81, 3.25),
        (-0.8, 3.07),
        (-0.91, 3.06),
    ],
    [(-0.15, 2.09), (-0.56, 1.79), (-1.11, 1.73), (-1.39, 2.01), (-1.44, 2.4), (-1.36, 2.65)],
    [(0.05, 2.07), (-0.29, 1.71), (-0.61, 1.36), (-0.41, 0.856), (-0.15, 1.12), (-0.21, 1.27)],
    [(0.23, 2.13), (0.39, 1.66), (0.21, 1.22), (0.37, 0.686), (0.68, 0.744), (0.78, 1.12)],
    [(0.46, 2.15), (0.78, 1.76), (0.91, 1.29), (1.26, 0.749), (1.49, 1.22), (1.31, 1.38)],
    [(0.62, 2.13), (1.16, 1.92), (1.58, 1.58), (2.02, 1.52), (2.18, 1.8), (2.05, 1.96), (1.90, 1.87)],
    [
        (0.63, 2.21),
        (1.22, 2.17),
        (1.59, 2.51),
        (1.68, 3.12),
        (1.97, 3.48),
        (2.28, 3.31),
        (2.18, 3.02),
        (2.04, 3.13),
    ],
    [(0.68, 2.15), (1.21, 1.92), (1.89, 2.19), (2.19, 2.64), (2.48, 2.55), (2.53, 2.32)],
]
for i, arm in enumerate(arms):
    coords = [
        (-3.94 + 0.69 * sin(min(1, j / 3) * pi / 2) + 0.117 * sin(2 * i + j * 0.74), y, z)
        for j, (y, z) in enumerate(arm)
    ]
    tube("Щупальце", coords, 0.229, 0.023, ruby if i % 2 else scarlet, True)["arm"] = i + 1
sphere("Кракен | мантия", (-4.12, 0.26, 2.996), (0.91, 0.974, 1.184), ruby, 80)
sphere("Кракен | голова", (-3.931, 0.244, 2.43), (0.79, 0.85, 0.675), ruby, 72)
for s in [-1, 1]:
    y = 0.176 + s * 0.375
    for name, x, z, r, m in [
        ("Веко", -3.304, 2.647, 0.318, scarlet),
        ("Белок", -3.218, 2.645, 0.265, cream),
        ("Янтарный глаз", -3.064, 2.623, 0.178, amber),
        ("Зрачок", -3.007, 2.622, 0.128, jet),
    ]:
        sphere(name, (x, y - 0.021, z), (r * 0.68, r, r * 1.045), m, 48)
    sphere("Отблеск", (-2.932, y - 0.073, 2.681), (0.024,) * 3, foam, 16)
    sphere("Искорка", (-2.925, y - 0.029, 2.65), (0.009,) * 3, foam, 12)
    tube(
        "Надбровная дуга",
        [
            (-3.161, y + s * 0.268, 2.84),
            (-3.114, y + s * 0.12, 2.957),
            (-3.118, y - s * 0.09, 2.963),
            (-3.148, y - s * 0.216, 2.886),
        ],
        0.059,
        0.026,
        deep,
    )
    for j in range(4):
        sphere(
            "Веснушка",
            (-3.36 + 0.019 * j, y + s * (0.238 + 0.042 * j), 2.361 + 0.038 * sin(j * 3)),
            (0.034,) * 3,
            peach,
        )
tube(
    "Улыбка",
    [(-3.21, -0.025, 2.316), (-3.156, 0.141, 2.245), (-3.143, 0.291, 2.253), (-3.175, 0.43, 2.347)],
    0.026,
    0.016,
    deep,
)
for j in range(54):
    a = rng.uniform(-1.49, 1.29)
    b = rng.uniform(0.258, 1.325)
    r = rng.uniform(0.023, 0.073)
    sphere(
        "Пятна мантии",
        (-4.12 + 0.895 * cos(a) * cos(b), 0.26 + 0.96 * sin(a) * cos(b), 2.996 + 1.168 * sin(b)),
        (r,) * 3,
        scarlet,
        14,
    )
bpy.ops.object.light_add(type="AREA", location=(-2.15, -0.1, 3.18))
lamp = bpy.context.object
lamp.name = "Кракен | отражённый свет"
for c in list(lamp.users_collection):
    c.objects.unlink(lamp)
col.objects.link(lamp)
lamp.rotation_euler = (Vector((-3.9, 0.22, 2.54)) - lamp.location).to_track_quat("-Z", "Y").to_euler()
lamp.data.energy = 56
lamp.data.color = (1, 0.87, 0.745)
lamp.data.size = 2
# Raised quarterdeck and walk-in stern cabin.
col = group("13 | Каюта и квартердек")
bpy.context.view_layer.update()


def transform_about(o, src, dst, angle=0, scale=1):
    o.matrix_world = (
        Matrix.Translation(dst)
        @ Matrix.Rotation(angle, 4, "Z")
        @ Matrix.Scale(scale, 4)
        @ Matrix.Translation(-Vector(src))
        @ o.matrix_world
    )


def fit(o, p, q):
    p, q = Vector(p), Vector(q)
    o.location = (p + q) * 0.5
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = (q - p).to_track_quat("Z", "Y")
    o.scale.z = (p - q).length / (max(v.co.z for v in o.data.vertices) - min(v.co.z for v in o.data.vertices))


ship = collection("05")
watch = collection("09")
deck_z = 1.245
wheel = (2.716, -1.507, 1.434)
for o in list(ship.objects) + list(watch.objects):
    name = kind(o)
    if name in ["штурвал", "спица", "Рукоятка штурвала", "Ступица штурвала", "опора"]:
        transform_about(o, (2.81, -1.44, 1.068 + draft), wheel, pi / 2, 0.672)
        o["helm"] = True
    if o.get("sailor_id") == 1:
        transform_about(o, (2.59, -1.385, 0.782 + draft), (2.594, -1.507, deck_z), pi / 2)
    if name in ["бочка", "обруч", "крышка"] and center(o).x < 3.2:
        move(o, (0.98, 0.548, -0.019))
    if o.get("sailor_id") == 4:
        move(o, (0.058, 0.055, 0.0))
    if o.get("sailor_id") == 2:
        move(o, (0.058, -0.062, 0))
    if name in ["фонарь", "свет", "подвес"] and center(o).x < 3:
        move(o, (-0.578, 0.107, 0.42))
    if name in ["ванта", "верёвка", "Талреп"]:
        for sp in o.data.splines:
            for p in sp.points:
                p.co.x += max(0, (2.85 - p.co.z) / 1.85) * 0.19
    if name in ["Блок ванты", "Отверстие блока"]:
        move(o, (0.19, 0, 0))
# Shift the cargo clear of the stair landing.
for o in ship.objects:
    if kind(o) == "ящик":
        move(o, (0.693, 0.17, -0.017))
# A pair of lit galleries, framed in dark timber.
box("Пол каюты", (2.605, -1.44, 0.823), (0.839, 0.746, 0.08), tar)
for i in range(11):
    box("Палубная доска", (2.605, -1.44 + (i - 5) * 0.076, deck_z - 0.033), (0.948, 0.075, 0.066), oak)
for s in [-1, 1]:
    y = -1.44 + s * 0.348
    for i in range(6):
        box("Обшивка каюты", (2.60, y, 0.831 + i * 0.063), (0.8, 0.055, 0.062), teal)
    for z in [0.859, 1.153, 1.208]:
        box("Карниз", (2.6, y + s * 0.038, z), (0.894, 0.073, 0.025), brass)
    for x in [2.337, 2.598, 2.859]:
        box("Рама", (x, y + s * 0.037, 1.006), (0.199, 0.035, 0.205), tar)
        for dx in [-0.04, 0.04]:
            for dz in [-0.043, 0.043]:
                box("Свет в окне", (x + dx, y + s * 0.059, 1.006 + dz), (0.067, 0.014, 0.077), glass, 0.002)
        box("Подоконник", (x, y + s * 0.069, 0.897), (0.226, 0.045, 0.016), brass)
    for x in [2.213, 2.995]:
        box("Стойка каюты", (x, y, 0.99), (0.048, 0.091, 0.439), tar)
    box("Переборка", (2.988, -1.44 + s * 0.233, 0.946), (0.038, 0.232, 0.497), teal)
    for i in range(6 if s == 1 else 5):
        x = 2.166 + i * 0.166
        bar("Стойка кормы", (x, y, deck_z), (x, y, 1.387), 0.015, tar)
        sphere("Кноп", (x, y, 1.389), (0.021,) * 3, brass, 12)
    bar("Поручень кормы", (2.155, y, 1.39), (3.023 if s == 1 else 2.837, y, 1.39), 0.017, brass)
for j in range(8):
    box("Транец", (2.214, -1.44, 0.845 + 0.045 * j), (0.056, 0.72, 0.046), tar)
for j in range(6):
    box("Дверь каюты", (3.01, -1.44 + (j - 2.5) * 0.039, 0.91), (0.029, 0.037, 0.415), oak, 0.0015)
for z in [0.766, 1.064]:
    box("Накладка", (3.03, -1.44, z), (0.017, 0.215, 0.026), tar)
sphere("Дверная ручка", (3.048, -1.513, 0.893), (0.019,) * 3, brass)
box("Притолока", (3.01, -1.44, 1.157), (0.067, 0.32, 0.065), tar)
for j in range(5):
    y = -1.44 + 0.174 * (j - 2)
    bar("Кормовой леер", (2.163, y, deck_z), (2.163, y, 1.389), 0.014, tar)
bar("Поручень", (2.163, -1.788, 1.39), (2.163, -1.092, 1.39), 0.017, brass)
# Eight open steps, two stringers, and a handrail on the outer side.
for i in range(8):
    x, z = 3.388 - i * 0.049, 0.739 + i * 0.072
    box("Ступень трапа", (x, -1.683, z - 0.014), (0.065, 0.2, 0.028), oak, 0.003)
    box("Кант ступени", (x + 0.028, -1.683, z - 0.007), (0.009, 0.205, 0.013), brass, 0.002)
    if i in [0, 4, 7]:
        bar("Стойка трапа", (x, -1.786, z), (x, -1.786, z + 0.146), 0.011, tar)
for y in [-1.59, -1.776]:
    bar("Тетива трапа", (3.407, y, 0.667), (3.016, y, 1.214), 0.016, tar)
bar("Перила трапа", (3.388, -1.786, 0.885), (3.045, -1.786, 1.389), 0.014, brass)
bar("Переход", (3.045, -1.786, 1.389), (2.832, -1.786, 1.39), 0.014, brass)
bpy.context.view_layer.update()
D = bpy.data.objects
# Hands grip the upper rim, facing the bow.
for i, sign in [(2, -1), (3, 1)]:
    shoulder = D[f"плечо({i})"].location.copy()
    elbow = Vector((2.643, -1.507 + sign * 0.084, 1.427))
    hand = Vector((2.722, -1.507 + sign * 0.105, 1.505))
    fit(D[f"рукав({i})"], shoulder, elbow)
    fit(D[f"обшлаг({i})"], elbow, hand)
    D[f"локоть({i})"].location = elbow
    D[f"кисть({i})"].location = hand
# Keep the original multicoloured parrot and place its feet on the shoulder seam.
perch = D["плечо(2)"].location + Vector((0.001, -0.016, 0.028))
for o in collection("07").objects:
    if (center(o) - Vector((2.67, -1.83, 1.16))).length < 0.32 and kind(o) in [
        "попугай",
        "голова",
        "крыло",
        "клюв",
        "глаз",
        "лапка",
        "хвост",
    ]:
        transform_about(o, (2.67, -1.849, 1.035), perch, 0, 0.295)
        o["perched"] = True
# Seated lookout. The legs bend at the rail, with boots hanging outside the basket.
col = group("14 | Вперёдсмотрящий")
seat = Vector((3.744, -1.637, 3.112))


def wp(x, y, z):
    return seat + Vector((x, y, z))


def mark(o):
    o["sailor_id"] = 5
    return o


mark(bar("туловище(5)", wp(0, 0, 0.028), wp(0, -0.014, 0.168), 0.049, teal, 0.067, 20))
mark(sphere("Бриджи вахтенного", wp(0, 0, 0.024), (0.057, 0.047, 0.035), tar))
mark(bar("Кушак", wp(0, 0, 0.052), wp(0, 0, 0.074), 0.054, red))
box("Пряжка вахтенного", wp(0, -0.055, 0.063), (0.034, 0.007, 0.018), brass)
for s in [-1, 1]:
    knee = wp(0.047 * s, -0.084, 0.014)
    foot = wp(0.053 * s, -0.098, -0.086)
    mark(bar("Бриджи", wp(s * 0.026, 0, 0.027), knee, 0.027, tar, 0.023))
    mark(sphere("Колено", knee, (0.024,) * 3, tar))
    mark(bar("Сапог", knee, foot, 0.023, black, 0.018))
    mark(sphere("Носок сапога", foot + Vector((0, -0.017, 0)), (0.022, 0.034, 0.018), black))
    bar("Отворот", knee - Vector((0, 0, 0.033)), knee - Vector((0, 0, 0.009)), 0.025, oak)
    bar("Перевязь", wp(0.046 * s, -0.048, 0.161), wp(0, -0.055, 0.111), 0.006, cream)
mark(bar("Шея", wp(0, -0.014, 0.154), wp(0, -0.017, 0.211), 0.022, skin))
mark(sphere("Голова дозорного", wp(0, -0.018, 0.212), (0.044, 0.044, 0.052), skin, 28))
mark(sphere("Бандана дозорного", wp(0, -0.012, 0.247), (0.051, 0.051, 0.033), red, 24))
mark(sphere("Узел", wp(0.045, 0.013, 0.244), (0.019,) * 3, red))
bar("Хвост банданы", wp(0.045, 0.013, 0.244), wp(0.113, 0.02, 0.21), 0.016, red, 0.004)
for x in [-0.03, 0.003]:
    sphere("Глаз дозорного", wp(x, -0.058, 0.218), (0.005,) * 3, jet)
sphere("Нос дозорного", wp(-0.017, -0.062, 0.204), (0.009,) * 3, skin)
# Extend the actual index finger along a line to an exposed dorsal fin.
fin = next(o for o in scene.objects if o.get("shark_id") == 1)
fin_target = sum((v.co for v in list(fin.data.vertices)[24 * 19 : 24 * 20]), Vector()) / 24
for side in [-1, 1]:
    p = wp(0.056 * side, -0.022, 0.154)
    if side < 0:
        direction = (fin_target - p).normalized()
        elbow = p + direction * 0.091 + Vector((0, -0.013, 0.005))
        wrist = p + direction * 0.177
        mark(bar("Палец дозорного", wrist + direction * 0.014, wrist + direction * 0.084, 0.009, skin, 0.006))[
            "points_at"
        ] = fin.name
        sphere("Большой палец дозорного", wrist + Vector((-0.009, -0.015, 0.002)), (0.009,) * 3, skin)
    else:
        elbow = wp(0.098, -0.012, 0.092)
        wrist = wp(0.095, 0.018, 0.008)
    mark(sphere("Плечо", p, (0.027,) * 3, teal))
    mark(bar("Рукав", p, elbow, 0.027, teal, 0.023))
    mark(sphere("Локоть", elbow, (0.023,) * 3, cream))
    mark(bar("Рубашка", elbow, wrist, 0.022, cream, 0.016))
    mark(sphere("Ладонь", wrist, (0.021,) * 3, skin))


# Bundle the aft corner of the sail above the helm. Move the hems with the cloth.
def reef(p):
    lift = 0.564 * smooth((3.41 - p.x) / 0.72) * smooth((2.66 - p.z) / 1.16)
    p.x += 0.26 * lift
    p.z += lift


for v in D["парус"].data.vertices:
    reef(v.co)
for o in ship.objects:
    if kind(o) == "шов" or o.name in ("канат", "канат(7)"):
        pts = o.data.splines[0].points
        for p in pts:
            if p.co.z > 1.28:
                reef(p.co)
        if o.name == "канат(7)":
            pts[-1].co = (2.17, -1.785, 1.44, 1)
    if o.name == "канат(9)":
        o.data.splines[0].points[-1].co = (2.164, -1.115, 1.44, 1)
    if o.name in ("флаг", "оковка(4)", "навершие"):
        move(o, (0, 0, 0.163))
bar("Флагшток марса", (3.69, -1.44, 3.44), (3.69, -1.44, 3.676), 0.03, tar)
for o in list(ship.objects) + list(watch.objects):
    if kind(o) in ("балясина", "Точёная стойка", "Кольцо балясины") and center(o).x < 3.01:
        bpy.data.objects.remove(o, do_unlink=True)
for name in ("отделка(5)", "отделка(11)"):
    o = D[name]
    points = [o.matrix_world @ Vector(p.co[:3]) for p in o.data.splines[0].points if p.co.x > 2.99]
    points[0].y = -1.44 + math.copysign(0.36, points[0].y + 1.44)
    cord("Планширь у каюты", points, 0.026, brass)
    bpy.data.objects.remove(o, do_unlink=True)
for o in collection("10").objects:
    move(o, (-0.37, -0.685, 0))
# Span the lower edge of the cabin where the old deck curves downward.
for s in (-1, 1):
    for x in (2.32, 2.91):
        bar("Подкос", (x, -1.44 + s * 0.23, 0.628), (x, -1.44 + s * 0.34, 0.838), 0.037, tar)
for o in collection("07").objects:
    if o.get("perched"):
        move(o, (0, -0.009, 0))
bpy.context.view_layer.update()
scene["kraken"] = True
scene.render.filepath = "//Preview.png"
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.object.select_all(action="DESELECT")
bpy.ops.wm.save_as_mainfile(filepath=str(root / "ModelEtog.blend"), compress=True)
