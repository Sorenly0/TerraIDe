"""Add Shark Cove to the edited ModelEtog scene. Run on the version from c3a698f."""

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
source = os.getenv("COVE_SOURCE", str(root / "ModelEtog.blend"))
bpy.ops.wm.open_mainfile(filepath=source)
scene = bpy.context.scene
if scene.get("shark_cove"):
    print("Shark Cove is already installed.")
    raise SystemExit(0)
rng = random.Random(298)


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


# Sample the edited river itself, including the earlier changes to its height.
river = bpy.data.objects["река"]
tree = BVHTree.FromObject(river, bpy.context.evaluated_depsgraph_get())


def level(x, y):
    hit = tree.ray_cast((x, y, 2), (0, 0, -1))[0]
    if hit is None:
        raise ValueError((x, y, "outside the river"))
    return hit.z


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
blue = paint("Мокрая кожа | индиго", (0.029, 0.091, 0.154), 0.235, 0.11)
sidegray = paint("Акула | голубовато-серая спина", (0.084, 0.186, 0.255), 0.255, 0.08)
belly = paint("Акула | серебристое брюхо", (0.66, 0.77, 0.76), 0.245)
mouth = paint("Пасть", (0.059, 0.005, 0.011), 0.42)
eye = paint("Обсидиан", (0.002, 0.004, 0.007), 0.105)
teal = paint("Бирюзовая эмаль", (0.008, 0.134, 0.137), 0.29, 0.14)
col = group("08 | Акулья бухта")


def surf(x, y, a, b, count):
    for i in range(count):
        t = rng.random() * tau
        u, v = x + a * cos(t), y + b * sin(t)
        r = rng.uniform(0.005, 0.022)
        sphere("Капля", (u, v, level(u, v) + rng.random() ** 3 * b * 0.65), (r, r, r * 1.45), foam, 8)
    for j in range(3):
        start = tau * j / 3
        pts = []
        for i in range(45):
            t = start + i * 0.042
            u = x + a * cos(t) * (1 + 0.04 * sin(12 * t))
            v = y + b * sin(t) * (1 + 0.06 * cos(9 * t))
            pts.append((u, v, level(u, v) + 0.006))
        cord("Водоворот", pts, 0.008, foam)


# A swept leading edge and a concave trailing edge distinguish the fins from cones.
def dorsal(fn, size, label):
    rings = []
    for i in range(25):
        t = i / 24
        w = size * (0.52 * (1 - t) ** 0.88 + 0.009)
        x = size * (-0.53 * t + 0.12 * sin(pi * t))
        rings.append(
            [fn(x + w * cos(a), w * 0.27 * sin(a), size * (t - 0.085)) for a in (tau * j / 24 for j in range(24))]
        )
    return loft(label, rings, blue)


fins = [
    (1.42, -1.41, 0.28),
    (2.66, -2.55, 0.238),
    (4.35, -3.03, 0.27),
    (5.35, -3.49, 0.302),
    (6.05, -2.29, 0.26),
    (5.74, -1.08, 0.224),
    (0.98, -0.415, 0.235),
    (1.16, 1.08, 0.25),
]
for idx, (x, y, size) in enumerate(fins):
    a = math.atan2(y + 1.44, x - 3.83) + pi / 2

    def local(u, v, z):
        return (x + cos(a) * u - sin(a) * v, y + sin(a) * u + cos(a) * v, level(x, y) + z)

    f = dorsal(local, size, "Спинной плавник")
    f["shark_id"] = idx + 1
    for sign in [-1, 1]:
        wake = []
        for j in range(32):
            t = j / 31
            u, v, _ = local(size * (0.58 - 1.7 * t), sign * size * (0.035 + 0.44 * t + 0.021 * sin(13 * t)), 0)
            wake.append((u, v, level(u, v) + 0.005))
        cord("След плавника", wake, 0.009, foam)
    surf(x, y, size * 0.58, size * 0.24, 7)

# Rising head, split colouring, gills and two rows of teeth, modelled in local coordinates.
sx, sy = 3.42, -3.88
base = Vector((sx, sy, level(sx, sy)))
rotation = Matrix.Rotation(-0.10, 3, "Z") @ Matrix.Rotation(-0.62, 3, "Y")


def shark(x, y, z):
    p = base + rotation @ Vector((x, y, z))
    p.z = max(0.015, p.z)
    return p


profile = [
    (-0.42, 0.035, 0.03),
    (-0.32, 0.175, 0.13),
    (-0.18, 0.267, 0.233),
    (0, 0.303, 0.29),
    (0.22, 0.302, 0.30),
    (0.42, 0.267, 0.264),
    (0.55, 0.217, 0.216),
    (0.69, 0.144, 0.152),
    (0.79, 0.073, 0.079),
    (0.817, 0.012, 0.018),
]
rings = [[shark(x, w * cos(i * tau / 64), h * sin(i * tau / 64)) for i in range(64)] for x, w, h in profile]
body = loft("Акула | голова и спина", rings, sidegray)
body.data.materials.append(belly)
body.data.materials.append(blue)
for face in body.data.polygons:
    t = sin((face.index % 64 + 0.5) * tau / 64)
    face.material_index = 1 if t < -0.24 else 2 if t > 0.7 else 0
sub = body.modifiers.new("Обводы", "SUBSURF")
sub.levels = sub.render_levels = 2
dorsal(lambda u, v, z: shark(u - 0.06, v, z + 0.268), 0.294, "Акула | спинной плавник")
for s in [-1, 1]:
    # Eyes and gill slits on both cheeks.
    c = shark(0.562, s * 0.194, 0.058)
    sphere("Акула | радужка", c, (0.044,) * 3, brass, 24)
    sphere("Акула | зрачок", c + Vector((0.006, 0.014 * s, 0.002)), (0.039,) * 3, eye, 24)
    sphere("Блик", c + Vector((0.024, 0.044 * s, 0.017)), (0.008,) * 3, foam, 12)
    sphere("Ноздря", shark(0.748, s * 0.1, 0.015), (0.014, 0.009, 0.013), eye)
    for k in range(5):
        pts = []
        for i in range(15):
            t = i / 14
            x = 0.125 + k * 0.045 - 0.029 * sin(t * pi)
            z = 0.099 - t * 0.166
            w = 0.302 - max(0, x - 0.217) * 0.18
            pts.append(shark(x, s * w * sqrt(1 - (z / w) ** 2), z))
        cord("Жабры", pts, 0.0065, black)
    wing = []
    for i in range(21):
        t = i / 20
        wing.append(
            [
                shark(
                    0.095 - 0.35 * t + 0.148 * (1 - t + 0.015) * cos(a),
                    s * (0.24 + 0.39 * t),
                    -0.045 + 0.039 * (1 - t) * sin(a) + 0.14 * t,
                )
                for a in (j * tau / 20 for j in range(20))
            ]
        )
    loft("Акула | грудной плавник", wing, sidegray)


# A continuous mouth wrapped around the tapered, pale underside of the snout.
def lip(t, h):
    a = t * 1.31
    u = cos(t * pi / 2)
    x = 0.377 + (0.258 + 0.116 * h) * u
    for (x1, w1, h1), (x2, w2, h2) in zip(profile, profile[1:]):
        if x1 <= x <= x2:
            f = (x - x1) / (x2 - x1)
            w = w1 + f * (w2 - w1)
            d = h1 + f * (h2 - h1)
            break
    return shark(x + 0.003, (w + 0.006) * sin(a), -(d + 0.008) * cos(a))


pts = [lip(i / 60, j / 10) for i in range(-60, 61) for j in range(-10, 11)]
mesh("Пасть", pts, [(i, i + 1, i + 22, i + 21) for i in range(120 * 21) if i % 21 != 20], mouth)
for h in [-1, 1]:
    cord("Контур челюсти", [lip(i / 60, h) for i in range(-60, 61)], 0.008, sidegray)
    for j in range(-10, 11):
        t = j * 0.089
        a = lip(t, h * 0.91)
        b = lip(t, h * (0.91 - 0.33 * (1 - abs(t) * 0.37)))
        bar("Зуб", a, b, 0.013, foam, 0.0008, 10)
surf(sx + 0.09, sy, 0.465, 0.335, 72)

# Each existing crew member is scaled around their own boots, including the hats and accessories.
col = group("09 | Вахта и оснастка")


def sheer(x):
    return 0.22 * (x / 1.68) ** 4


anchors = [
    Vector((3.83 + x, -1.44 + y, 0.718 + sheer(x)))
    for x, y in [(1.12, -0.118), (-1.24, 0.055), (-0.38, -0.309), (0.42, -0.294), (-0.72, 0.29)]
]


def center(o):
    return sum((o.matrix_world @ Vector(p) for p in o.bound_box), Vector()) / 8


lookout = Vector((4.12, -1.837, 0.918))
for obj in list(scene.objects):
    if not obj.get("crew_scale_v2"):
        continue
    p = center(obj)
    idx = min(range(5), key=lambda i: (p.xy - anchors[i].xy).length)
    anchor = anchors[idx]
    target = lookout if idx == 3 else anchor
    turn = Matrix.Rotation(-0.76 if idx == 3 else 0, 4, "Z")
    obj.matrix_world = (
        Matrix.Translation(target) @ turn @ Matrix.Scale(0.75, 4) @ Matrix.Translation(-anchor) @ obj.matrix_world
    )
    obj["sailor_id"] = idx
bpy.context.view_layer.update()
box("Ступень вахтенного", (4.12, -1.837, 0.818), (0.31, 0.224, 0.2), oak, 0.008)
for x in [4.007, 4.233]:
    box("Лента ящика", (x, -1.837, 0.818), (0.016, 0.227, 0.202), brass)
shoulder = bpy.data.objects["плечо(6)"].location.copy()
aim = shark(0.56, -0.194, 0.058)
direction = (aim - shoulder).normalized()
elbow = shoulder + direction * 0.092 + Vector((0.008, 0, -0.006))
wrist = shoulder + direction * 0.181


def fit(name, p, q):
    ob = bpy.data.objects[name]
    ob.location = (p + q) / 2
    ob.rotation_mode = "QUATERNION"
    ob.rotation_quaternion = (q - p).to_track_quat("Z", "Y")
    ob.scale.z = (q - p).length / (max(v.co.z for v in ob.data.vertices) - min(v.co.z for v in ob.data.vertices))


fit("рукав(6)", shoulder, elbow)
fit("обшлаг(6)", elbow, wrist)
bpy.data.objects["локоть(6)"].location = elbow
bpy.data.objects["кисть(6)"].location = wrist + direction * 0.013
bar("Манжета боцмана", wrist - direction * 0.022, wrist, 0.023, red)
tip = wrist + direction * 0.09
finger = bar("Указательный палец", wrist + direction * 0.02, tip, 0.0103, skin, 0.0073)
finger["points_at"] = body.name
sphere("Подушечка пальца", tip, (0.0074,) * 3, skin)
sphere("Большой палец", wrist + direction * 0.023 + Vector((0.01, 0, 0.012)), (0.009, 0.014, 0.011), skin)


# Brass trim, hand-laid strakes and turned rail posts follow the original hull.
def rail(u, s, z, extra=0):
    w = 0.62 * (1 - (u / 1.69) ** 2) ** 0.69 * (1 - 0.085 * u)
    f = sqrt(1 - ((0.58 - z) / 0.54) ** 2) if z < 0.58 else (0.914 if z >= 0.7 else 1)
    return (3.83 + u, -1.44 + s * (w * f + extra), 0.018 + z + sheer(u))


for s in [-1, 1]:
    for z in [0.21, 0.298, 0.372, 0.487, 0.575, 0.637]:
        cord("Стык обшивки", [rail(i / 50, s, z, 0.002) for i in range(-83, 84)], 0.006, tar)
    for i in range(-12, 13):
        for z in [0.299, 0.571]:
            sphere("Латунная заклёпка", rail(i * 0.126, s, z, 0.006), (0.011,) * 3, brass, 10)
    for i in range(-7, 8):
        u = 0.24 * i
        bar("Точёная стойка", rail(u, s, 0.706), rail(u, s, 0.772), 0.034, tar, 0.021)
        bar("Точёная стойка", rail(u, s, 0.89), rail(u, s, 0.952), 0.023, tar, 0.035)
        for z in [0.775, 0.893]:
            bar("Кольцо балясины", rail(u, s, z - 0.008), rail(u, s, z + 0.008), 0.026, brass)
    for i in range(4):
        u = -1.1 + 0.173 * i
        x, y, z = rail(u, s, 0.706, 0.026)
        sphere("Блок ванты", (x, y, z + 0.067), (0.041, 0.023, 0.058), oak)
        for k in [-1, 1]:
            sphere("Отверстие блока", (x + k * 0.014, y + s * 0.021, z + 0.067), (0.008,) * 3, tar, 10)
        cord("Талреп", [(x, y, z + 0.106), (x, y, z + 0.21), (3.69 - 0.074, -1.44 + 0.09 * s, 2.85)], 0.006, rope)
    # Raised gold scrolls along the narrowing bow.
    for j in range(2):
        pts = []
        for k in range(70):
            t = k / 69
            a = 2.6 * pi * t
            pts.append(
                rail(1.419 + j * 0.126 + 0.093 * (1 - t) * cos(a), s, 0.436 + 0.085 * (1 - t) * sin(a), 0.011)
            )
        cord("Завиток на носу", pts, 0.008, brass)
    # Blocks suspended under either end of the yard.
    x = 3.69 + s * 1.015
    sphere("Шкив", (x, -1.52, 2.689), (0.043, 0.031, 0.062), oak)
    cord("Строп блока", [(x - 0.033, -1.52, 2.68), (x, -1.52, 2.815), (x + 0.033, -1.52, 2.68)], 0.009, rope)
    for shift in [-0.012, 0.012]:
        cord("Брас", [(x + shift, -1.52, 2.654), (3.69 + 1.32 * s + shift, -1.33, 1.05)], 0.0065, rope)
for i in range(8):
    a = tau * i / 8
    bar(
        "Рукоятка штурвала",
        (2.81 + 0.184 * cos(a), -1.46, 1.068 + 0.184 * sin(a)),
        (2.81 + 0.239 * cos(a), -1.46, 1.068 + 0.239 * sin(a)),
        0.012,
        oak,
        0.018,
    )
bar("Ступица штурвала", (2.81, -1.51, 1.068), (2.81, -1.402, 1.068), 0.042, brass)
for i in range(6):
    z = 1.355 + i * 0.032
    cord(
        "Виток троса",
        [(3.69 + 0.069 * cos(tau * j / 32), -1.44 + 0.069 * sin(tau * j / 32), z) for j in range(32)],
        0.013,
        rope,
        True,
    )
for i in range(17):
    a = tau * i / 17
    bar(
        "Марс | поручень",
        (3.69 + 0.21 * cos(a), -1.44 + 0.21 * sin(a), 3.045),
        (3.69 + 0.21 * cos(a), -1.44 + 0.21 * sin(a), 3.155),
        0.009,
        oak,
    )
cord(
    "Марс | планширь",
    [(3.69 + 0.21 * cos(tau * j / 64), -1.44 + 0.21 * sin(tau * j / 64), 3.155) for j in range(64)],
    0.012,
    brass,
    True,
)
# Compass and chart table.
for x in [3.67, 3.89]:
    for y in [-1.76, -1.585]:
        bar("Ножка стола", (x, y, 0.71), (x, y, 0.904), 0.016, tar)
box("Штурманский стол", (3.78, -1.67, 0.89), (0.348, 0.243, 0.038), oak)
bar("Компас", (3.899, -1.728, 0.928), (3.899, -1.728, 0.953), 0.039, brass)
bar("Циферблат", (3.899, -1.728, 0.953), (3.899, -1.728, 0.956), 0.031, cream)
bar("Стрелка", (3.882, -1.746, 0.957), (3.916, -1.71, 0.957), 0.004, red)

# The first islet carries a survey beacon. The second shelters a palm grove and a landing.
rock, grass, sand, leaf, lime, roof = [
    mat(k) for k in ("Rock", "Grass", "Sand", "Palm | тём", "Palm | свет", "Roof")
]


def island(x, y, r, h):
    n = 64
    rings = []
    for radius, z in [
        (1.0, 0.011),
        (0.97, 0.125),
        (0.863, 0.169),
        (0.704, h - 0.045),
        (0.61, h),
        (0.37, h + 0.008),
    ]:
        ring = []
        for i in range(n):
            a = tau * i / n
            d = radius * r * (1 + 0.074 * sin(5 * a) + 0.051 * cos(9 * a + 0.82))
            ring.append((x + d * cos(a), y + d * 0.76 * sin(a), z + 0.012 * sin(7 * a)))
        rings.append(ring)
    o = loft("Остров | береговая линия", rings, sand)
    o["island"] = True
    o.data.materials.append(rock)
    o.data.materials.append(grass)
    for p in o.data.polygons:
        if p.index >= 3 * n:
            p.material_index = 2
        elif p.index >= 2 * n:
            p.material_index = 1
    for i in range(30):
        a = tau * i / 30
        radius = r * rng.uniform(0.63, 0.84)
        u, v = x + radius * cos(a), y + 0.76 * radius * sin(a)
        b = primitive("Базальт", (u, v, 0.135), rock, bmesh.ops.create_icosphere, subdivisions=2, radius=1)
        b.scale = (r * 0.145, r * rng.uniform(0.084, 0.175), (h - 0.12) * rng.uniform(0.65, 1.21))
        b.rotation_euler.z = a
        for p in b.data.vertices:
            p.co *= rng.uniform(0.86, 1.14)
        if i % 2:
            sphere("Мох", (u, v, 0.14 + b.scale.z * 0.83), (0.087, 0.067, 0.051), grass, 10)
    for i in range(31):
        a = rng.random() * tau
        u, v = x + 0.52 * r * cos(a), y + r * 0.384 * sin(a)
        for j in range(3):
            bar(
                "Трава",
                (u, v, h - 0.02),
                (u + 0.038 * cos(j * 2), v + 0.038 * sin(j * 2), h + rng.uniform(0.048, 0.106)),
                0.012,
                lime,
                0,
                6,
            )
        if i % 3 == 0:
            sphere("Цветок", (u, v, h + 0.055), (0.023,) * 3, mat("Detail | цветы золотистые"), 8)


col = group("10 | Сигнальный остров")
island(0.04, 1.29, 0.72, 0.396)
for s in [-1, 1]:
    for k in [-1, 1]:
        bar(
            "Свая",
            (0.04 + s * 0.19, 1.29 + k * 0.146, 0.36),
            (0.04 + s * 0.133, 1.29 + k * 0.105, 0.75),
            0.028,
            tar,
        )
    bar("Распорка", (0.04 + s * 0.18, 1.15, 0.417), (0.04 - s * 0.127, 1.15, 0.706), 0.012, oak)
for j in range(7):
    box("Настил", (0.04 + 0.066 * (j - 3), 1.29, 0.758), (0.063, 0.414, 0.039), oak)
box("Сигнальная будка", (0.04, 1.29, 0.926), (0.344, 0.31, 0.315), cream)
for i in [-1, 0, 1]:
    box("Смотровое окно", (0.04 + 0.109 * i, 1.131, 0.964), (0.076, 0.016, 0.128), teal)
for i in [-1, 1]:
    box("Окно", (0.219, 1.29 + 0.073 * i, 0.964), (0.019, 0.11, 0.128), teal)
    box("Скат крыши", (0.04 + 0.112 * i, 1.29, 1.135), (0.263, 0.44, 0.042), roof).rotation_euler.y = i * 0.5
bar("Флагшток", (0.04, 1.29, 1.17), (0.04, 1.29, 1.56), 0.013, tar)
for i, m in enumerate([red, cream]):
    z = 1.545 - i * 0.078
    mesh(
        "Сигнальный флажок", [(0.04, 1.29, z), (-0.242, 1.25, z - 0.039), (0.04, 1.29, z - 0.078)], [(0, 1, 2)], m
    )
for s in [-1, 1]:
    bar("Тетива лестницы", (0.04 + s * 0.076, 0.947, 0.28), (0.04 + s * 0.076, 1.109, 0.79), 0.012, tar)
for j in range(7):
    bar(
        "Ступень",
        (-0.04, 0.958 + 0.023 * j, 0.315 + 0.072 * j),
        (0.12, 0.958 + 0.023 * j, 0.315 + 0.072 * j),
        0.011,
        oak,
    )
col = group("11 | Пальмовая отмель")
ix, iy = 3.25, -5.705
island(ix, iy, 0.685, 0.301)
for dx, dy, h in [(-0.2, 0.04, 0.58), (0.057, 0.12, 0.81), (0.224, -0.036, 0.464)]:

    def stem(t):
        return Vector((ix + dx * (1 + 0.67 * t * t), iy + dy + 0.067 * sin(t * pi), 0.27 + h * t))

    for i in range(11):
        bar("Ствол", stem(i / 11), stem((i + 1.07) / 11), 0.033 - i * 0.0016, oak, 0.028 - i * 0.0016, 9)
    for k in range(12):
        a = k * 2.399
        length = rng.uniform(0.244, 0.397)
        drop = rng.uniform(0.099, 0.258)
        pts = []
        for i in range(25):
            t = i / 24
            for j in [-1, 0, 1]:
                v = j * 0.052 * sin(pi * t) ** 0.62 * (0.59 if i % 3 == 0 else 1)
                pts.append(
                    stem(1)
                    + Vector(
                        (
                            t * length * cos(a) - v * sin(a),
                            t * length * sin(a) + v * cos(a),
                            0.134 * sin(pi * t) - drop * t - 0.53 * abs(v),
                        )
                    )
                )
        mesh(
            "Перо пальмы",
            pts,
            [(i, i + 3, i + 4, i + 1) for i in range(72) if i % 3 != 2],
            leaf if k % 2 else lime,
        )
    for k in range(4):
        sphere(
            "Кокос",
            stem(1) + Vector((0.04 * cos(k * 1.57), 0.04 * sin(k * 1.57), -0.045)),
            (0.032, 0.032, 0.039),
            tar,
            10,
        )
for i in range(9):
    box("Мостки", (ix + 0.42 + 0.086 * i, iy, 0.308), (0.082, 0.257, 0.029), oak)
    if i % 4 == 0:
        for sign in [-1, 1]:
            u, v = ix + 0.42 + 0.086 * i, iy + sign * 0.096
            bar("Кнехт", (u, v, 0.013), (u, v, 0.387), 0.024, tar)
            bar("Обмотка", (u, v, 0.33), (u, v, 0.364), 0.026, rope)
scene["shark_cove"] = True
scene.render.filepath = "//Preview.png"
bpy.context.preferences.filepaths.save_version = 0
if os.getenv("COVE_DRAFT"):
    scene.render.resolution_percentage = 52
    scene.cycles.samples = 3
    scene.render.filepath = os.environ["COVE_DRAFT"]
    bpy.ops.render.render(write_still=True)
else:
    bpy.ops.wm.save_as_mainfile(filepath=str(root / "ModelEtog.blend"), compress=True)
