import bpy
import math
import random
from pathlib import Path
from mathutils import Vector, Matrix
import os
import bmesh
from math import sin, cos, tau, pi, exp, sqrt

random.seed(47)
ROOT = Path(__file__).resolve().parent
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete(use_global=False)
for datablocks in (bpy.data.meshes, bpy.data.curves, bpy.data.materials, bpy.data.cameras, bpy.data.lights):
    for block in list(datablocks):
        if block.users == 0:
            datablocks.remove(block)
scene = bpy.context.scene
scene.name = "Игра масштабов | Мир в кружке"
scene["Project"] = "Игра масштабов — море из кружки"
scene["Composition"] = "Кружка лежит на боку; из неё вытекает река с островами и пиратским кораблём"
scene["Lighting direction"] = "Север (+Y), немного правее (+X), по направлению движения корабля"
scene["Model notes"] = "Все основные элементы — отдельные редактируемые меши, кривые и коллекции."
COLLECTIONS = {}
for name in [
    "00 | Стол и окружение",
    "01 | Керамическая кружка",
    "03 | Река и вода",
    "04 | Миниатюрные острова",
    "05 | Пиратский корабль",
    "06 | Свет и камера",
]:
    col = bpy.data.collections.new(name)
    scene.collection.children.link(col)
    COLLECTIONS[name] = col
CURRENT = COLLECTIONS["00 | Стол и окружение"]


def use_collection(name):
    global CURRENT
    CURRENT = COLLECTIONS[name]


def link_obj(obj, collection=None):
    collection = collection or CURRENT
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    collection.objects.link(obj)
    return obj


def material(name, color, roughness=0.5, metallic=0.0, transmission=0.0, emission=None, emission_strength=0.0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*color, 1)
    m.use_nodes = True
    bs = m.node_tree.nodes.get("Principled BSDF")
    if bs:
        bs.inputs["Base Color"].default_value = (*color, 1)
        bs.inputs["Roughness"].default_value = roughness
        bs.inputs["Metallic"].default_value = metallic
        inp = bs.inputs.get("Transmission Weight") or bs.inputs.get("Transmission")
        if inp:
            inp.default_value = transmission
        coat = bs.inputs.get("Coat Weight") or bs.inputs.get("Clearcoat")
        if coat:
            coat.default_value = 0.22 if metallic < 0.5 else 0.12
        if emission:
            em = bs.inputs.get("Emission Color") or bs.inputs.get("Emission")
            if em:
                em.default_value = (*emission, 1)
            strength = bs.inputs.get("Emission Strength")
            if strength:
                strength.default_value = emission_strength
    return m


M = {}
M["wood"] = material("Wood | тёплый орех", (0.2, 0.075, 0.032), 0.245)
M["wood_light"] = material("Wood | светлая текстура", (0.38, 0.17, 0.075), 0.38)
M["wood_dark"] = material("Wood | тёмные прожилки", (0.075, 0.026, 0.012), 0.52)
M["ceramic"] = material("Ceramic | слоновая кость", (0.84, 0.78, 0.63), 0.2)
M["ceramic_blue"] = material("Ceramic | кобальтовая роспись", (0.035, 0.12, 0.29), 0.24, 0.15)
M["gold"] = material("Gold | декоративная латунь", (0.72, 0.42, 0.12), 0.22, 0.78)
M["water"] = material("Water | бирюзовая прозрачная вода", (0.006, 0.44, 0.57), 0.17, 0.08, 0.16)
M["water_deep"] = material("Water | глубокий синий", (0.008, 0.12, 0.24), 0.17, 0.12, 0.18)
M["foam"] = material("Foam | морская пена", (0.82, 0.96, 0.96), 0.24)
M["sand"] = material("Sand | тёплый песок", (0.72, 0.52, 0.29), 0.82)
M["grass"] = material("Grass | сочная зелень", (0.1, 0.31, 0.13), 0.9)
M["grass_light"] = material("Grass | молодая трава", (0.26, 0.48, 0.18), 0.86)
M["rock"] = material("Rock | серый камень", (0.22, 0.25, 0.25), 0.92)
M["rock_light"] = material("Rock | светлые грани", (0.39, 0.42, 0.4), 0.9)
M["stone"] = material("Stone | старый известняк", (0.62, 0.57, 0.43), 0.88)
M["snow"] = material("Snow | вершины", (0.86, 0.91, 0.94), 0.78)
M["leaf"] = material("Palm | тёмные листья", (0.055, 0.24, 0.11), 0.82)
M["leaf_light"] = material("Palm | светлые листья", (0.2, 0.42, 0.16), 0.82)
M["hull"] = material("Ship | тёмный красно-коричневый корпус", (0.16, 0.038, 0.022), 0.3)
M["hull_light"] = material("Ship | доски корпуса", (0.34, 0.09, 0.035), 0.36)
M["sail"] = material("Ship | чёрный парус", (0.018, 0.024, 0.032), 0.82)
M["sail_cream"] = material("Ship | парус цвета льна", (0.72, 0.62, 0.42), 0.88)
M["rope"] = material("Rope | канаты", (0.48, 0.31, 0.15), 0.85)
M["red"] = material("Fabric | алый флаг", (0.46, 0.025, 0.025), 0.75)
M["white"] = material("Fabric | рубашка", (0.86, 0.82, 0.69), 0.8)
M["black"] = material("Cloth | чёрный", (0.018, 0.022, 0.025), 0.8)
M["leather"] = material("Leather | ремни", (0.16, 0.065, 0.025), 0.7)
M["skin"] = material("Skin | лица", (0.55, 0.3, 0.17), 0.72)
M["beard"] = material("Beard | борода", (0.075, 0.034, 0.018), 0.9)
M["lantern"] = material("Lantern | тёплое свечение", (0.95, 0.42, 0.09), 0.25, 0.05, 0.0, (1.0, 0.22, 0.025), 2.2)
M["sky"] = material("Backdrop | небесно-голубой", (0.2, 0.48, 0.78), 0.9)
M["roof"] = material("Roof | красная черепица", (0.36, 0.075, 0.045), 0.8)
M["window"] = material("Window | тёмное стекло", (0.018, 0.055, 0.075), 0.2, 0.1)


def smooth(obj):
    if obj.type == "MESH":
        for p in obj.data.polygons:
            p.use_smooth = True
    return obj


def bevel(obj, width=0.04, segments=3):
    mod = obj.modifiers.new("Soft crafted edges", "BEVEL")
    mod.width = width
    mod.segments = segments
    mod.limit_method = "ANGLE"
    obj.modifiers.new("Weighted corner normals", "WEIGHTED_NORMAL")
    return obj


def primitive(name, loc, mat, func, **kw):
    bm = bmesh.new()
    func(bm, **kw)
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    obj.location = loc
    mesh.materials.append(mat)
    CURRENT.objects.link(obj)
    return obj


def cube(name, loc, scale, mat, bevel_width=0):
    o = primitive(name, loc, mat, bmesh.ops.create_cube, size=1, matrix=Matrix.Diagonal((*scale, 1)))
    if bevel_width:
        bevel(o, bevel_width, 3)
    return o


def uv_sphere(name, loc, scale, mat, segments=20, rings=12):
    o = primitive(name, loc, mat, bmesh.ops.create_uvsphere, u_segments=segments, v_segments=rings, radius=1)
    o.scale = scale
    smooth(o)
    return o


def cone(name, loc, radius1, radius2, depth, mat, vertices=24):
    return primitive(
        name,
        loc,
        mat,
        bmesh.ops.create_cone,
        segments=vertices,
        radius1=radius1,
        radius2=radius2,
        depth=depth,
        cap_ends=True,
    )


def cylinder(name, loc, radius, depth, mat, vertices=24, collection=None, bevel_width=0):
    o = cone(name, loc, radius, radius, depth, mat, vertices)
    if bevel_width:
        bevel(o, bevel_width, 2)
    return o


def torus(name, loc, major, minor, mat, rotation=(0, 0, 0), collection=None, major_segments=48, minor_segments=10):
    n, m = major_segments, minor_segments
    verts = []
    faces = []
    for i in range(n):
        for j in range(m):
            a, b = tau * i / n, tau * j / m
            r = major + minor * cos(b)
            verts.append((r * cos(a), r * sin(a), minor * sin(b)))
            k, l = i * m, ((i + 1) % n) * m
            faces.append((k + j, l + j, l + (j + 1) % m, k + (j + 1) % m))
    o = mesh_obj(name, verts, faces, mat, smooth_faces=True)
    o.location, o.rotation_euler = loc, rotation
    return o


def line(name, points, radius, mat=None, collection=None, cyclic=False, resolution=2):
    cu = bpy.data.curves.new(name + " | curve", "CURVE")
    cu.dimensions = "3D"
    cu.resolution_u = 16
    cu.bevel_depth = radius
    cu.bevel_resolution = resolution
    sp = cu.splines.new("POLY")
    sp.points.add(len(points) - 1)
    for p, co in zip(sp.points, points):
        p.co = (co[0], co[1], co[2], 1)
    sp.use_cyclic_u = cyclic
    ob = bpy.data.objects.new(name, cu)
    if mat:
        ob.data.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob


def bezier_line(name, points, radius, mat=None, collection=None, resolution=16):
    cu = bpy.data.curves.new(name + " | bezier", "CURVE")
    cu.dimensions = "3D"
    cu.resolution_u = resolution
    cu.bevel_depth = radius
    cu.bevel_resolution = 4
    sp = cu.splines.new("BEZIER")
    sp.bezier_points.add(len(points) - 1)
    for bp, co in zip(sp.bezier_points, points):
        bp.co = co
        bp.handle_left_type = "AUTO"
        bp.handle_right_type = "AUTO"
    ob = bpy.data.objects.new(name, cu)
    if mat:
        ob.data.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob


def between(name, a, b, radius, mat=None, vertices=12, collection=None):
    a, b = (Vector(a), Vector(b))
    d = b - a
    o = cylinder(name, (a + b) * 0.5, radius, d.length, mat, vertices, collection)
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = d.to_track_quat("Z", "Y")
    return o


def mesh_obj(name, verts, faces, mat=None, collection=None, smooth_faces=False):
    me = bpy.data.meshes.new(name + " | mesh")
    me.from_pydata(verts, [], faces)
    me.materials.clear()
    if mat:
        me.materials.append(mat)
    me.update()
    ob = bpy.data.objects.new(name, me)
    (collection or CURRENT).objects.link(ob)
    if smooth_faces:
        smooth(ob)
    return ob


use_collection("00 | Стол и окружение")
cube("Столешница | массив ореха", (0, 0, -0.22), (23.0, 18.0, 0.42), M["wood"], 0.12)
for y in range(-8, 9, 2):
    line("Шов доски", [(-11.4, y, -0.01), (11.4, y, -0.01)], 0.015, M["wood_dark"])
tree = M["wood"].node_tree
coords = tree.nodes.new("ShaderNodeTexCoord")
stretch = tree.nodes.new("ShaderNodeVectorMath")
stretch.operation = "MULTIPLY"
stretch.inputs[1].default_value = (6, 238, 8)
noise = tree.nodes.new("ShaderNodeTexNoise")
noise.inputs["Scale"].default_value = 1.4
noise.inputs["Distortion"].default_value = 0.38
grain = tree.nodes.new("ShaderNodeValToRGB")
grain.color_ramp.elements[0].color = (0.026, 0.006, 0.002, 1)
grain.color_ramp.elements[1].color = (0.35, 0.115, 0.033, 1)
tree.links.new(coords.outputs["Generated"], stretch.inputs[0])
tree.links.new(stretch.outputs[0], noise.inputs[0])
tree.links.new(noise.outputs[0], grain.inputs[0])
tree.links.new(grain.outputs[0], tree.nodes["Principled BSDF"].inputs[0])
for x in [-10.5, 10.5]:
    for y in [-8.1, 8.1]:
        cube("Ножка стола | резная", (x, y, -1.02), (0.42, 0.42, 1.65), M["wood"], 0.08)
        cube("Опорная пятка ножки", (x, y, -1.78), (0.54, 0.54, 0.16), M["wood_light"], 0.05)
for y in [-8.1, 8.1]:
    cube("Поперечная царга стола", (0, y, -0.82), (21.0, 0.18, 0.28), M["wood_dark"], 0.04)
for x in [-10.5, 10.5]:
    cube("Боковая царга стола", (x, 0, -0.82), (0.18, 16.2, 0.28), M["wood_dark"], 0.04)
world = bpy.data.worlds.new("Небесно-голубое окружение") if not bpy.data.worlds else bpy.data.worlds[0]
scene.world = world
world.use_nodes = True
world.node_tree.nodes["Background"].inputs["Color"].default_value = (0.32, 0.57, 0.93, 1)
world.node_tree.nodes["Background"].inputs["Strength"].default_value = 0.72
use_collection("01 | Керамическая кружка")


# Closed lathe with flat end caps and rounded lip. The axis is parallel to X.
def loft(name, rings, mat):
    n = len(rings[0])
    faces = []
    for k in range(len(rings) - 1):
        for j in range(n):
            a = k * n + j
            b = k * n + (j + 1) % n
            faces.append((a, b, b + n, a + n))
    last = (len(rings) - 1) * n
    faces.extend([tuple(reversed(range(n))), tuple(range(last, last + n))])
    obj = mesh_obj(name, [p for ring in rings for p in ring], faces, mat, smooth_faces=True)
    for poly in list(obj.data.polygons)[-2:]:
        poly.use_smooth = False
    return obj


# World-space marbling and relief. All textures travel in the .blend.
def texture(mat, scale, stops, relief):
    tree = mat.node_tree
    bs = tree.nodes["Principled BSDF"]
    coord = tree.nodes.new("ShaderNodeTexCoord")
    tex = tree.nodes.new("ShaderNodeTexNoise")
    tex.inputs["Scale"].default_value = scale
    tex.inputs["Detail"].default_value = 6
    tex.inputs["Roughness"].default_value = 0.63
    tree.links.new(coord.outputs["Object"], tex.inputs[0])
    ramp = tree.nodes.new("ShaderNodeValToRGB")
    els = ramp.color_ramp.elements
    els.remove(els[1])
    for j, (p, col) in enumerate(stops):
        e = els.new(p) if j else els[0]
        e.position, e.color = p, (*col, 1)
    tree.links.new(tex.outputs[0], ramp.inputs[0])
    tree.links.new(ramp.outputs[0], bs.inputs[0])
    bump = tree.nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = 0.35
    bump.inputs["Distance"].default_value = relief
    tree.links.new(tex.outputs[0], bump.inputs["Height"])
    tree.links.new(bump.outputs[0], bs.inputs["Normal"])


ink = material("Сепия", (0.083, 0.029, 0.009), 0.4)
atlas = material("Морской атлас", (0.87, 0.74, 0.55), 0.24)
ivory = (0.9, 0.78, 0.61)
texture(
    atlas,
    0.94,
    [
        (0.22, (0.32, 0.15, 0.05)),
        (0.399, (0.71, 0.5, 0.3)),
        (0.407, (0.16, 0.06, 0.015)),
        (0.418, ivory),
        (0.569, ivory),
        (0.576, (0.24, 0.09, 0.018)),
        (0.59, (0.79, 0.62, 0.4)),
        (0.74, (0.42, 0.24, 0.1)),
    ],
    0.006,
)
texture(M["rock"], 6, [(0.25, (0.09, 0.07, 0.055)), (0.65, (0.55, 0.43, 0.31))], 0.095)
texture(M["grass"], 9, [(0.28, (0.02, 0.072, 0.008)), (0.7, (0.45, 0.53, 0.048))], 0.045)
texture(M["hull"], 12, [(0.22, (0.038, 0.011, 0.005)), (0.74, (0.35, 0.102, 0.032))], 0.007)
texture(M["sail"], 26, [(0.25, (0.005, 0.007, 0.01)), (0.72, (0.046, 0.053, 0.059))], 0.003)
texture(
    M["water"],
    2.8,
    [
        (0.28, (0.002, 0.061, 0.15)),
        (0.5, (0.005, 0.245, 0.31)),
        (0.69, (0.026, 0.59, 0.55)),
        (0.77, (0.64, 0.85, 0.8)),
    ],
    0.032,
)
bs = M["water"].node_tree.nodes["Principled BSDF"]
bs.inputs["IOR"].default_value = 1.333
bs.inputs["Roughness"].default_value = 0.11
bs.inputs["Transmission Weight"].default_value = 0.25

R = 2.55
Y = 0.55


def circle(x, r):
    return [(x, Y + r * cos(i * tau / 256), R - 0.01 + r * sin(i * tau / 256)) for i in range(256)]


profile = [(-7.95, 2.22), (-7.95, 2.33)]
profile += [(-7.73 - 0.22 * cos(i * pi / 32), 2.33 + 0.22 * sin(i * pi / 32)) for i in range(1, 17)]
profile += [(-2.9 + 0.09 * sin(i * pi / 32), 2.46 + 0.09 * cos(i * pi / 32)) for i in range(33)]
profile += [(-7.5, 2.37), (-7.64, 2.33), (-7.7, 2.2)]
mug = loft("Кружка | полая керамика с толщиной стенок", [circle(*p) for p in profile], M["ceramic"])
mug.data.materials.append(atlas)
for f in mug.data.polygons:
    if 1 <= f.index // 256 <= 17:
        f.material_index = 1
for x, r in [(-7.65, 0.023), (-7.53, 0.013), (-3.12, 0.014), (-3.03, 0.029), (-2.835, 0.023)]:
    torus(
        "Золочёный ободок",
        (x, Y, R - 0.01),
        2.51 if x > -2.9 else R,
        r,
        M["gold"],
        (0, pi / 2, 0),
        major_segments=256,
    )
handle = bezier_line(
    "Большая ручка кружки",
    [
        (-7.04, -1.81, 1.72),
        (-7.08, -2.62, 1.27),
        (-6.5, -3.32, 0.65),
        (-5.55, -3.54, 0.31),
        (-4.57, -3.31, 0.67),
        (-4.13, -2.64, 1.23),
        (-4.16, -1.81, 1.72),
    ],
    0.305,
    atlas,
    resolution=32,
)
handle.data.bevel_resolution = 10
for x in [-7.04, -4.16]:
    uv_sphere("Керамический наплыв", (x, -1.84, 1.68), (0.43, 0.13, 0.41), atlas, 48, 24).rotation_euler.x = 0.345


def glaze(u, v):
    t = v / R
    return (u, Y - 2.558 * cos(t), R - 0.01 + 2.558 * sin(t))


def dial(a, r):
    return glaze(-4.43 + r * sin(a), 0.96 + r * cos(a))


for r, w, key in [(0.86, 0.013, ink), (0.8, 0.008, M["gold"]), (0.62, 0.009, ink)]:
    line("Компас | шкала", [dial(i * tau / 160, r) for i in range(160)], w, key, cyclic=True)
for i in range(64):
    a = i * tau / 64
    line("Компас | деление", [dial(a, 0.64 if i % 4 == 0 else 0.73), dial(a, 0.8)], 0.006, ink)
for i in range(8):
    a = i * pi / 4
    for side in [-1, 1]:
        pts = []
        for k in range(33):
            t = k / 32
            r = (0.99 if i % 2 == 0 else 0.61) * t
            pts.extend([dial(a, r), dial(a + side * 0.36 * (1 - t), r + 0.16 * (1 - t))])
        mesh_obj(
            "Компас | роза ветров",
            pts,
            [(j, j + 1, j + 3, j + 2) for j in range(0, 64, 2)],
            M["gold"] if side == 1 else ink,
        )
for j, c in enumerate("NESW"):
    a = j * pi / 2
    font = bpy.data.curves.new("Румб", "FONT")
    font.body, font.size, font.align_x, font.align_y = c, 0.28, "CENTER", "CENTER"
    o = bpy.data.objects.new("Румб " + c, font)
    CURRENT.objects.link(o)
    o.location = dial(a, 1.13)
    o.rotation_euler.x = pi / 2 - (0.96 + 1.13 * cos(a)) / R
    font.materials.append(ink)
for v in [-1.86, -0.37, 2.36]:
    for j in range(4):
        line(
            "Гравировка | волны",
            [
                glaze(-7.53 + i * 0.022, v + j * 0.043 + (0.09 + 0.012 * j) * sin(i * 0.245) + 0.05 * sin(i * 0.49))
                for i in range(201)
            ],
            0.009,
            ink,
        )
# Engraved three-master on the outside.
for u, h in [(-7.03, 1.6), (-6.54, 1.94), (-6, 1.56)]:
    line("Гравюра | рангоут", [glaze(u, 0.28), glaze(u, h)], 0.017, ink)
    for j in range(3):
        v = 0.45 + (h - 0.55) * j / 3
        for k in range(6):
            line(
                "Гравюра | парус",
                [
                    glaze(u - 0.2 + 0.08 * k + 0.068 * sin(i * pi / 16), v + i * (h - 0.6) / 48 + 0.04 * cos(k))
                    for i in range(17)
                ],
                0.014 if k in (0, 5) else 0.005,
                ink,
            )
        line("Гравюра | рея", [glaze(u - 0.24, v), glaze(u + 0.25, v)], 0.014, ink)
    for x in [-7.42, -5.57]:
        line(
            "Гравюра | снасти",
            [glaze(u + (x - u) * i / 32, h + (0.32 - h) * i / 32) for i in range(33)],
            0.007,
            ink,
        )
for i in range(10):
    line(
        "Гравюра | корпус",
        [glaze(-6.52 + j * (0.039 + 0.0012 * i), 0.035 + i * 0.026 + 0.00076 * j * j) for j in range(-18, 19)],
        0.012,
        ink,
    )
use_collection("03 | Река и вода")
ship_x, ship_y, ship_z = 3.83, -1.44, 0.018


def surface(x, y):
    wave = (
        0.027 * sin(4.8 * x + 3 * y + 0.58 * cos(6 * y)) * cos(3 * y - 2 * x)
        + 0.017 * sin(12 * x + 7 * y)
        + 0.009 * cos(24 * y - 3 * x + sin(5 * x))
    )
    return 0.14 + wave + 0.045 * exp(-((x - ship_x) ** 2 + (y - ship_y) ** 2) * 0.55)


# The sheet is closed under the tabletop contact line.
rings = []
for i in range(361):
    a = pi * (0.001 + 0.998 * i / 360)
    y = 0.35 - 7.56 * cos(a)
    left = (
        -2.88
        + 1.88 * (1 - exp(-(((y - 0.55) / 3.1) ** 4)))
        - 0.43 * exp(-((y + 1.5) ** 2))
        - 0.92 * exp(-((y - 5.6) ** 2))
        + 0.22 * sin(2.2 * y)
        + 0.08 * cos(7 * y)
    )
    right = 7.48 - 0.29 * y - 0.049 * y * y + 0.34 * cos(1.8 * y) + 0.1 * sin(7 * y)
    mid = (left + right) * 0.5
    w = max(0.08, (right - left) * 0.5) * sin(a) ** 0.44
    ring = []
    for j in range(320):
        b = tau * j / 320
        x = mid - w * cos(b)
        z = -0.01 + (surface(x, y) + 0.01) * (
            0.5 + 0.5 * math.copysign(abs(sin(b)) ** 0.28, sin(b)) * sin(a) ** 0.25
        )
        ring.append((x, y, z))
    rings.append(ring)
river = loft("Река | извилистая бирюзовая поверхность", rings, M["water"])


def grid(name, nu, nv, point, mat, thickness=0):
    v = [point(i / nu, j / nv) for i in range(nu + 1) for j in range(nv + 1)]
    f = [(a, a + nv + 1, a + nv + 2, a + 1) for a in range(nu * (nv + 1)) if a % (nv + 1) != nv]
    o = mesh_obj(name, v, f, mat, smooth_faces=True)
    if thickness:
        o.modifiers.new("Толщина", "SOLIDIFY").thickness = thickness
    return o


def flow(t, s):
    u = s * 2 - 1
    x = -7.58 + t * 6.06
    k = max(0, min(1, (x + 3.17) / 1.55))
    w = 1.78 + 0.12 * k + 0.022 * sin(6 * x)
    y = Y + u * w - 0.29 * k
    z = (
        0.896
        - 0.79 * (3 * k * k - 2 * k**3)
        + 0.04 * sin(14 * u + 2 * x)
        + 0.028 * cos(31 * u + 2 * x)
        + 0.022 * sin(7 * x + 5 * u)
    )
    return x, y, z


fall = grid("Водопад | поток из кружки", 180, 144, flow, M["water"], 0.13)
for s in [0, 1]:

    def bank(t, v):
        x, y, z = flow(t, s)
        bottom = max(0.001, (0.17 + (y - Y) ** 2 * 0.17) * max(0, min(1, (-2.78 - x) * 14)))
        return x, y + (s - 0.5) * v * 0.02, z * (1 - v) + bottom * v

    grid("Поток | кромка", 150, 6, bank, M["water"])
for i in range(76):
    s = random.random()
    t = random.uniform(0.785, 0.958)
    line(
        "Бурун",
        [flow(t + 0.002 * k, s + 0.002 * sin(i + k * 0.5)) for k in range(random.randint(4, 21))],
        random.uniform(0.004, 0.017),
        M["foam"],
    )
for i in range(295):
    x, y = random.gauss(-1.8, 0.26), random.uniform(-1.44, 2.04)
    r = random.uniform(0.005, 0.029)
    uv_sphere(
        "Брызги", (x, y, surface(x, y) + 0.035 + random.random() ** 5 * 0.24), (r, r, r * 1.4), M["foam"], 8, 5
    )
for side in [-1, 1]:
    for k in range(82):
        x0 = random.uniform(-2.85, 1.64)
        offset = random.uniform(0.01, 0.22 + max(0, -x0) * 0.19)
        pts = []
        for j in range(random.randint(6, 28)):
            u = x0 - 0.018 * j
            x = ship_x + u
            y = ship_y + side * (
                0.54 * sqrt(max(0, 1 - (max(u, 0) / 1.7) ** 2))
                + offset
                + 0.035 * sin(11 * u + k)
                + 0.018 * cos(25 * u)
            )
            pts.append((x, y, surface(x, y) + 0.009))
        line("Пена на волне", pts, random.uniform(0.005, 0.019), M["foam"])
for i in range(340):
    u = random.uniform(-1.6, 1.7)
    x = ship_x + u
    y = ship_y + random.choice([-1, 1]) * (0.54 * sqrt(max(0, 1 - (u / 1.71) ** 2)) + random.uniform(-0.04, 0.14))
    r = random.uniform(0.009, 0.039)
    uv_sphere("Прибой", (x, y, surface(x, y) + random.random() ** 3 * 0.109), (r * 1.4, r, r), M["foam"], 8, 5)


def sheer(x):
    return 0.22 * (x / 1.68) ** 4


use_collection("04 | Миниатюрные острова")


def crag(x, y, z, r, h, mat):
    o = primitive("Сланец", (x, y, z), mat, bmesh.ops.create_icosphere, subdivisions=2, radius=1)
    a = random.random() * tau
    for v in o.data.vertices:
        p = v.co
        p.x += 0.19 * p.z
        p.z = min(0.72, p.z)
        p *= random.uniform(0.88, 1.16)
    o.rotation_euler.z = a
    o.scale = (r, r * 0.73, h)
    bevel(o, 0.026, 2)
    return o


def island(cx, cy, rx, ry, h):
    n = 96
    rings = []
    for rr, z in [
        (1.06, -0.02),
        (1, 0.15),
        (0.92, 0.23),
        (0.74, h * 0.69),
        (0.65, h - 0.03),
        (0.53, h),
        (0.15, h + 0.008),
    ]:
        ring = []
        for i in range(n):
            a = tau * i / n
            r = rr * (1 + 0.078 * sin(5 * a + cx) + 0.04 * cos(8 * a) + 0.034 * sin(17 * a + cy))
            ring.append((cx + rx * r * cos(a), cy + ry * r * sin(a), z + 0.032 * sin(13 * a) * rr))
        rings.append(ring)
    o = loft("Остров | уступы", rings, M["rock"])
    o.data.materials.append(M["grass"])
    o.data.materials.append(M["sand"])
    for f in o.data.polygons:
        if f.index >= 4 * n:
            f.material_index = 1
        elif f.index < 2 * n:
            f.material_index = 2
    for i in range(46):
        a = i * tau / 46
        r = random.uniform(0.63, 0.91)
        x, y = cx + r * rx * cos(a), cy + r * ry * sin(a)
        if cy < 0 and x > 0.83 and abs(y + 5.23) < 0.25:
            continue
        crag(x, y, 0.19, rx * random.uniform(0.066, 0.186), (h - 0.12) * random.uniform(0.54, 1.22), M["rock"])
        if i % 3 == 0:
            crag(x, y, h - 0.133, rx * 0.11, 0.159, M["grass"])
    for i in range(54):
        a = random.random() * tau
        r = random.uniform(0.38, 0.64)
        x, y = cx + r * rx * cos(a), cy + r * ry * sin(a)
        crag(x, y, h - 0.021, 0.068, 0.089, M["grass"])
        if i % 3 == 0:
            uv_sphere("Цветы", (x, y, h + 0.056), (0.026, 0.028, 0.024), M["red" if i % 2 else "gold"], 8, 5)


def palm(x, y, z, h, a):
    def stem(t):
        return Vector((x + 0.2 * cos(a) * t * t, y + 0.2 * sin(a) * t * t, z + h * t))

    for i in range(12):
        between("Пальма | ствол", stem(i / 12), stem((i + 1.06) / 12), 0.045 - 0.0018 * i, M["wood_light"], 9)
    top = stem(1)
    for i in range(12):
        b = i * 2.4
        length = random.uniform(0.3, 0.54)
        drop = random.uniform(0.05, 0.31)

        def frond(t, v):
            d = length * t
            w = (v - 0.5) * 0.15 * sin(pi * t) ** 0.65 * (0.57 if int(t * 32) % 4 == 0 else 1)
            return top + Vector(
                (cos(b) * d - sin(b) * w, sin(b) * d + cos(b) * w, 0.15 * sin(t * pi) - t * drop - 0.55 * abs(w))
            )

        grid("Пальма | перистый лист", 32, 2, frond, M["leaf" if i % 2 else "leaf_light"], 0.004)


island(0.32, -4.96, 1.52, 1.09, 0.78)
for x, y, h, a in [(-0.35, -5.11, 0.58, 4), (0.83, -4.65, 0.72, 1), (0.1, -4.57, 0.83, 2)]:
    palm(x, y, 0.72, h, a)
for x in [-0.04, 0.4]:
    cylinder("Руины | колонна", (x, -5.08, 1.01), 0.069, 0.5, M["stone"], 12)
    for z in [0.8, 1.23]:
        cube("Капитель", (x, -5.08, z), (0.19, 0.19, 0.07), M["stone"], 0.008)
for i in range(11):
    a = pi * (i + 0.5) / 11
    o = cube(
        "Руины | клин арки",
        (0.18 + 0.22 * cos(a), -5.08, 1.25 + 0.22 * sin(a)),
        (0.11, 0.14, 0.061),
        M["stone"],
        0.006,
    )
    o.rotation_euler.y = -a
for i in range(10):
    cube("Тропа | ступень", (0.88 + 0.11 * i, -5.23, 0.842 - i * 0.071), (0.14, 0.28, 0.102), M["stone"], 0.007)
island(4.79, 2.25, 1.15, 1.05, 0.73)
palm(4.36, 2.51, 0.66, 0.77, 2)
palm(5.18, 2.31, 0.66, 0.67, 1)


def cottage(name, x, y, z, scale=1.0):
    cube(name + " | стены", (x, y, z + 0.22 * scale), (0.48 * scale, 0.38 * scale, 0.42 * scale), M["stone"], 0.035)
    cone(name + " | крыша", (x, y, z + 0.55 * scale), 0.38 * scale, 0.02, 0.42 * scale, M["roof"], 4)
    cube(
        name + " | дверь",
        (x, y - 0.196 * scale, z + 0.15 * scale),
        (0.12 * scale, 0.018, 0.28 * scale),
        M["wood_dark"],
        0.01,
    )
    for dx in [-0.13, 0.13]:
        cube(
            name + " | окно",
            (x + dx * scale, y - 0.2 * scale, z + 0.31 * scale),
            (0.075 * scale, 0.018, 0.075 * scale),
            M["window"],
            0.006,
        )


cottage("Домик смотрителя маяка", 4.35, 1.98, 0.72, 0.65)
cone("Маяк | каменная башня", (4.89, 2.28, 1.24), 0.27, 0.19, 1.1, M["stone"], 20)
for z in [0.88, 1.2, 1.55]:
    torus("Маяк | декоративный пояс", (4.89, 2.28, z), 0.22, 0.018, M["gold"])
cylinder("Маяк | фонарная комната", (4.89, 2.28, 1.88), 0.20, 0.22, M["lantern"], 20)
cone("Маяк | красная крыша", (4.89, 2.28, 2.08), 0.34, 0.02, 0.34, M["roof"], 20)
uv_sphere("Маяк | лампа", (4.89, 2.28, 1.88), (0.12, 0.12, 0.11), M["lantern"], 16, 10)
for a in [0, math.pi / 2, math.pi, 3 * math.pi / 2]:
    cube(
        "Маяк | окно",
        (4.89 + 0.205 * math.cos(a), 2.28 + 0.205 * math.sin(a), 1.35),
        (0.06, 0.025, 0.12),
        M["window"],
        0.008,
    )
for i in range(6):
    x = 4.37 - i * 0.22
    y = 1.75 - i * 0.06
    cube("Пристань | настил доски", (x, y, 0.48), (0.21, 0.55, 0.08), M["wood_light"], 0.025)
    for side in [-1, 1]:
        cylinder("Пристань | сваи", (x, y + side * 0.21, 0.23), 0.036, 0.49, M["wood_dark"], 10)
for z in [0.94, 1.43]:
    cylinder("Маяк | сигнальная полоса", (4.89, 2.28, z), 0.222, 0.15, M["red"], 48)
cylinder("Маяк | балкон", (4.89, 2.28, 1.77), 0.34, 0.055, M["black"], 48)
torus("Маяк | перила", (4.89, 2.28, 1.92), 0.31, 0.015, M["black"])
for i in range(12):
    a = tau * i / 12
    cylinder("Маяк | стойка", (4.89 + 0.31 * cos(a), 2.28 + 0.31 * sin(a), 1.84), 0.011, 0.16, M["black"])
for i in [0, 2, 5]:
    cylinder("Пристань | стойка", (4.37 - i * 0.22, 1.96 - i * 0.06, 0.62), 0.021, 0.28, M["wood_dark"])
line("Пристань | поручень", [(4.37, 1.96, 0.75), (3.27, 1.66, 0.75)], 0.025, M["wood"])
for side in [-1, 1]:
    for i in range(18):
        a = tau * i / 18
        crag(1.03 + side * 1.22 + 0.4 * cos(a), 6.11 + side * 0.89 + 0.38 * sin(a), 0.12, 0.26, 0.49, M["rock"])
for i in range(38):
    a = pi * i / 37
    x, y = 1.03 + 1.22 * cos(a), 6.11 + 0.89 * cos(a)
    crag(x, y, 0.15 + 0.93 * sin(a) ** 0.68, 0.38, 0.45, M["rock"])
    crag(x, y, 0.41 + 0.93 * sin(a) ** 0.68, 0.28, 0.15, M["grass"])
for x, y in [(2.37, -4.91), (5.9, -0.06), (3.7, 4.1), (0.85, -3.64), (5.43, -4.92)]:
    for i in range(9):
        crag(
            x + random.uniform(-0.29, 0.29),
            y + random.uniform(-0.26, 0.26),
            0.14,
            random.uniform(0.1, 0.26),
            random.uniform(0.13, 0.44),
            M["rock"],
        )
    crag(x, y, 0.39, 0.21, 0.12, M["grass"])
use_collection("05 | Пиратский корабль")


def beam(x):
    return 0.62 * (1 - (x / 1.69) ** 2) ** 0.69 * (1 - 0.085 * x)


# A common set of frames keeps deck planking, railings and trim aligned.
stations = [-1.68 + 3.36 * i / 112 for i in range(113)]
profile = [
    (1, 0.58),
    (1, 0.625),
    (0.99, 0.66),
    (0.955, 0.69),
    (0.91, 0.7),
    (-0.91, 0.7),
    (-0.955, 0.69),
    (-0.99, 0.66),
    (-1, 0.625),
    (-1, 0.58),
]
profile += [(-cos(a * pi / 32), 0.58 - 0.54 * sin(a * pi / 32)) for a in range(1, 32)]
rings = [[(ship_x + x, ship_y + beam(x) * w, ship_z + z + sheer(x)) for w, z in profile] for x in stations]
hull = loft("Корабль | цельный скульптурный корпус", rings, M["hull"])
hull.data.materials.append(M["wood_light"])
for p in hull.data.polygons:
    if p.index % len(profile) == 4:
        p.material_index = 1
for i in range(-5, 6):
    pts = [
        (ship_x + x, ship_y + i * 0.09, ship_z + 0.701 + sheer(x))
        for x in stations
        if abs(i * 0.09) < beam(x) * 0.91
    ]
    line("Палуба | настил", pts, 0.005, M["wood_dark"])
for side in [-1, 1]:

    def board(x, z):
        ratio = sqrt(1 - ((0.58 - z) / 0.54) ** 2) if z < 0.58 else 0.91
        return ship_x + x, ship_y + side * beam(x) * ratio, ship_z + z + sheer(x)

    for z in [0.26, 0.33, 0.53, 0.61, 0.68, 0.96]:
        line(
            "Корпус | отделка",
            [board(x, z) for x in stations],
            0.019 if z < 0.9 else 0.03,
            M["gold" if z in [0.26, 0.53, 0.96] else "hull_light"],
        )
    for x in stations[::8]:
        between("Поручень | балясина", board(x, 0.68), board(x, 0.96), 0.018, M["wood_light"])
    for x in [-1.12, -0.74, -0.37, 0, 0.37, 0.74, 1.12]:
        xyz = board(x, 0.43)
        torus("Иллюминатор | оправа", xyz, 0.059, 0.014, M["gold"], (pi / 2, 0, 0))
        uv_sphere("Иллюминатор | стекло", xyz, (0.057, 0.027, 0.057), M["window"])
# A single square sail with a curved foot, stitched panels and a raised emblem.
X, Y0 = ship_x - 0.14, ship_y


def deck(x, y, z):
    return X + x, Y0 + y, z


cone("Грот-мачта", deck(0, 0, 2.13), 0.067, 0.031, 2.85, M["wood_dark"], 32)
between("Рея", deck(-1.05, -0.08, 2.79), deck(1.05, -0.08, 2.79), 0.033, M["wood_light"])
for h in (1.08, 1.38, 2.77, 3.04, 3.55):
    torus("Оковка", deck(0, 0, h), 0.055, 0.012, M["gold"])
cone("Марс", deck(0, 0, 2.97), 0.114, 0.215, 0.17, M["wood"], 32)
for h in (2.925, 3.055):
    torus("Марс | обруч", deck(0, 0, h), 0.164 if h < 3 else 0.213, 0.014, M["gold"])
for i in range(16):
    a = tau * i / 16
    between(
        "Марс | планка",
        deck(0.115 * cos(a), 0.115 * sin(a), 2.89),
        deck(0.22 * cos(a), 0.22 * sin(a), 3.065),
        0.009,
        M["wood_light"],
    )


def canvas(u, v):
    a = 2 * u - 1
    x = a * (1.08 - 0.22 * v) + 0.17 * sin(v * pi)
    y = -0.091 - 0.405 * (1 - 0.79 * a * a) * sin(v * pi) - 0.017 * cos(10 * pi * u) * sin(v * pi) - 0.12 * (1 - v)
    z = 2.78 * v + (1 - v) * (1.69 - 0.29 * a * a + 0.022 * sin(43 * u))
    return deck(x, y, z)


grid("Грот | просмолённая парусина", 112, 56, canvas, M["sail"], 0.012)
for i in range(11):
    line("Грот | шов", [canvas(i / 10, j / 48) for j in range(49)], 0.01 if i in [0, 10] else 0.004, M["leather"])
for v in [0, 1]:
    line("Грот | ликтрос", [canvas(i / 110, v) for i in range(111)], 0.011, M["rope"])
for s in [-1, 1]:
    line("Топенант", [deck(0, 0, 3.29), deck(s * 1.03, -0.08, 2.79)], 0.011, M["rope"])
    line("Шкот", [canvas((s + 1) / 2, 0), deck(s * 1.34, -0.24, 1.02)], 0.011, M["rope"])
    line("Штаг", [deck(0, 0, 3.26), deck(1.62 * s, 0.02, 1.12)], 0.008, M["rope"])

    def shroud(t, f):
        return deck(-0.04 * t + (-0.95 + f * 0.51) * (1 - t), s * (0.5 - 0.44 * t), 1 + 1.94 * t)

    for f in [0, 0.5, 1]:
        line("Ванты", [shroud(0, f), shroud(1, f)], 0.011, M["wood_dark"])
    for i in range(19):
        line("Выбленки", [shroud(i / 21, 0), shroud(i / 21, 1)], 0.006, M["rope"])
for i in range(13):
    torus(
        "Рея | найтов",
        deck((i - 6) * 0.145, -0.08, 2.79),
        0.038,
        0.009,
        M["rope"],
        (0, pi / 2, 0),
        major_segments=16,
    )


def pennant(u, v):
    return deck(
        -u * (0.98 - 0.25 * sin(pi * v)),
        0.1 * sin(u * 9),
        3.54 - 0.26 * v - 0.24 * u + 0.054 * sin(u * 12) + 0.021 * sin(u * 22) * v,
    )


grid("Алый вымпел", 64, 12, pennant, M["red"], 0.008)
uv_sphere("Навершие", deck(0, 0, 3.57), (0.052, 0.052, 0.078), M["gold"])


def emblem(a, b):
    p = Vector(canvas(0.5 + a, 0.5 + b))
    p.y -= 0.019
    return p


for s in [-1, 1]:
    line(
        "Весёлый Роджер | кости",
        [emblem(0.255 * t, s * 0.108 * t - 0.208) for t in [i / 20 for i in range(-20, 21)]],
        0.017,
        M["white"],
    )
    for j in [-1, 1]:
        for k in [-1, 1]:
            uv_sphere(
                "Кости",
                emblem(j * 0.255, j * s * 0.108 - 0.208 + 0.017 * k),
                (0.03, 0.017, 0.025),
                M["white"],
                12,
                8,
            )
uv_sphere("Весёлый Роджер | череп", emblem(0, 0.114), (0.227, 0.071, 0.178), M["white"], 40, 20)
for s in [-1, 1]:
    o = uv_sphere("Глазница", emblem(0.045 * s, 0.093) + Vector((0, -0.072, 0)), (0.066, 0.022, 0.059), M["black"])
    o.rotation_euler.y = -0.38 * s
uv_sphere("Нос", emblem(0, 0.044) + Vector((0, -0.059, 0)), (0.025, 0.019, 0.035), M["black"])
for i in range(-2, 3):
    cube("Челюсть", emblem(0.021 * i, -0.031) + Vector((0, -0.017, 0)), (0.037, 0.045, 0.092), M["white"], 0.009)
for s in [-1, 1]:
    for k in range(3):
        bezier_line(
            "Форштевень | позолота",
            [
                (ship_x + 1.19, Y0 + s * 0.35, 0.63 + k * 0.04),
                (ship_x + 1.55, Y0 + s * 0.16, 0.78 + k * 0.046),
                (ship_x + 1.75, Y0 + s * 0.043, 1.14 + k * 0.04),
            ],
            0.018,
            M["gold"],
        )
    for x in [-1.36, 1.37]:
        uv_sphere("Планширь | набалдашник", (ship_x + x, Y0 + s * beam(x) * 0.91, 1.08), (0.041,) * 3, M["gold"])
bezier_line(
    "Резной нос",
    [deck(1.76, 0, 0.45), deck(1.84, 0, 0.92), deck(1.96, 0, 1.22), deck(2, 0, 1.12)],
    0.064,
    M["gold"],
)
cylinder("Штурвал | опора", (ship_x - 1.02, ship_y, ship_z + 0.86), 0.04, 0.38, M["wood"])
wheel_center = (ship_x - 1.02, ship_y, ship_z + 1.05)
torus(
    "Корабль | штурвал",
    wheel_center,
    0.19,
    0.025,
    M["gold"],
    (math.pi / 2, 0, 0),
    major_segments=24,
    minor_segments=8,
)
for i in range(8):
    a = math.tau * i / 8
    p = (wheel_center[0] + 0.18 * math.sin(a), wheel_center[1] - 0.02, wheel_center[2] + 0.18 * math.cos(a))
    between(
        "Корабль | спица штурвала",
        (wheel_center[0], wheel_center[1] - 0.02, wheel_center[2]),
        p,
        0.012,
        M["wood_light"],
        8,
    )


def barrel(name, x, y, z, scale=1.0):
    cylinder(name + " | корпус", (x, y, z + 0.16 * scale), 0.13 * scale, 0.32 * scale, M["wood"], 16)
    for dz in [0.03, 0.15, 0.28]:
        torus(name + " | обруч", (x, y, z + dz * scale), 0.13 * scale, 0.012 * scale, M["gold"])
    cylinder(name + " | крышка", (x, y, z + 0.29 * scale), 0.115 * scale, 0.025 * scale, M["wood_light"], 16)


barrel("Бочка на палубе", ship_x - 0.85, ship_y - 0.2, ship_z + 0.72, 0.78)
barrel("Бочка у мачты", ship_x + 0.96, ship_y + 0.24, ship_z + 0.72, 0.7)
cube(
    "Корабль | ящик с припасами",
    (ship_x - 0.38, ship_y + 0.22, ship_z + 0.86),
    (0.28, 0.25, 0.26),
    M["wood"],
    0.025,
)
for xoff in [-0.11, 0, 0.11]:
    line(
        "Ящик | доска крышки",
        [(ship_x - 0.38 + xoff, ship_y + 0.09, ship_z + 1.0), (ship_x - 0.38 + xoff, ship_y + 0.35, ship_z + 1.0)],
        0.009,
        M["gold"],
    )
for r in [0.09, 0.14, 0.19]:
    pts = []
    for i in range(40):
        a = math.tau * i / 39
        pts.append(
            (
                ship_x + 0.42 + r * math.cos(a),
                ship_y - 0.25 + r * math.sin(a),
                ship_z + 0.716 + 0.005 * math.sin(a * 4),
            )
        )
    line("Корабль | бухта каната", pts, 0.012, M["rope"])
cube(
    "Карта сокровищ | пергамент",
    (ship_x - 0.05, ship_y - 0.23, ship_z + 0.9),
    (0.34, 0.24, 0.018),
    M["sand"],
    0.008,
)
line(
    "Карта сокровищ | маршрут",
    [
        (ship_x - 0.18, ship_y - 0.22, ship_z + 0.913),
        (ship_x - 0.08, ship_y - 0.14, ship_z + 0.914),
        (ship_x + 0.02, ship_y - 0.24, ship_z + 0.914),
        (ship_x + 0.14, ship_y - 0.17, ship_z + 0.914),
    ],
    0.006,
    M["red"],
)
for xoff in [-0.95, 0.92]:
    x = ship_x + xoff
    y = ship_y - 0.48
    between("Корабль | подвес фонаря", (x, y, ship_z + 0.93), (x, y, ship_z + 1.1), 0.012, M["gold"], 8)
    cube("Корабль | корпус фонаря", (x, y, ship_z + 1.1), (0.12, 0.1, 0.16), M["black"], 0.015)
    uv_sphere("Корабль | свет фонаря", (x, y - 0.055, ship_z + 1.1), (0.045, 0.025, 0.065), M["lantern"], 12, 8)


def sailor(name, u, v, coat, captain=False):
    x, y, z = ship_x + u, ship_y + v, ship_z + 0.7 + sheer(u)

    def p(a, b, h):
        return x + a, y + b, z + h

    for s in [-1, 1]:
        foot = p(s * 0.099, s * 0.03, 0.053)
        knee = p(s * 0.08, -0.017, 0.209)
        between("Сапог", foot, knee, 0.046, M["leather"])
        between("Бриджи", knee, p(0.052 * s, 0, 0.355), 0.055, M["black"])
        uv_sphere("Ботинок", foot, (0.059, 0.089, 0.048), M["leather"])
        between("Манжета", knee, p(s * 0.08, -0.017, 0.185), 0.056, M["wood_dark"])
    cone(name + " | туловище", p(0, 0, 0.449), 0.093, 0.133, 0.254, coat, 12)
    cone("Полы камзола", p(0, 0, 0.34), 0.143, 0.099, 0.127, coat, 12)
    cylinder("Кушак", p(0, 0, 0.4), 0.112, 0.051, M["red" if not captain else "black"])
    cube("Пряжка", p(0, -0.11, 0.405), (0.061, 0.016, 0.041), M["gold"], 0.006)
    for s in [-1, 1]:
        between(
            "Лацкан",
            p(s * 0.094, -0.083, 0.564),
            p(0.017 * s, -0.109, 0.436),
            0.014,
            M["gold" if captain else "white"],
        )
        shoulder = p(0.103 * s, 0, 0.539)
        elbow = p(0.171 * s, -0.055, 0.409 if s < 0 else 0.474)
        hand = p(0.196 * s, -0.139, 0.346 if s < 0 else 0.473)
        if captain and s == 1:
            hand, elbow = p(0.154, -0.056, 0.635), p(0.193, -0.034, 0.506)
        between("Рукав", shoulder, elbow, 0.058, coat)
        uv_sphere("Плечо", shoulder, (0.058,) * 3, coat)
        between("Обшлаг", elbow, hand, 0.042, coat)
        uv_sphere("Кисть", hand, (0.039,) * 3, M["skin"])
        uv_sphere("Локоть", elbow, (0.048,) * 3, coat)
    cylinder("Шея", p(0, 0, 0.59), 0.043, 0.093, M["skin"])
    uv_sphere("Лицо", p(0, 0, 0.651), (0.079, 0.079, 0.103), M["skin"])
    uv_sphere("Волосы", p(-0.025, 0.035, 0.649), (0.088, 0.073, 0.119), M["beard"])
    for s in [-1, 1]:
        uv_sphere("Глаз", p(0.027 + 0.029 * s, -0.065 + 0.012 * s, 0.668), (0.01,) * 3, M["black"])
    uv_sphere("Нос", p(0.038, -0.07, 0.645), (0.014, 0.018, 0.025), M["skin"])
    if captain or u < -0.7:
        uv_sphere("Борода", p(0.024, -0.043, 0.6), (0.076, 0.055, 0.069), M["beard"])
        cylinder("Треуголка", p(0, 0, 0.751), 0.102, 0.094, M["black"])

        def brim(t, k):
            r = 0.096 + 0.069 * k
            return p(r * cos(t * tau), r * sin(t * tau), 0.702 + k * (0.047 + 0.048 * sin(3 * t * tau)))

        grid("Треуголка | поля", 60, 5, brim, M["black"], 0.012)
        line("Галун", [brim(i / 60, 1) for i in range(61)], 0.008, M["gold"])
    else:
        uv_sphere("Бандана", p(0, 0, 0.72), (0.099, 0.091, 0.061), M["red"])
        between("Косынка", p(-0.07, 0.031, 0.716), p(-0.17, 0.079, 0.586), 0.025, M["red"])
    if captain:
        between("Подзорная труба", p(0.065, -0.063, 0.674), p(0.38, -0.06, 0.692), 0.029, M["gold"])
        torus("Объектив", p(0.38, -0.06, 0.692), 0.034, 0.009, M["black"], (0, pi / 2, 0))


sailor("Капитан", 1.12, -0.118, M["red"], True)
sailor("Рулевой", -1.24, 0.055, M["leather"])
sailor("Картограф", -0.38, -0.309, M["leather"])
sailor("Боцман", 0.42, -0.294, M["white"])
sailor("Юнга", -0.72, 0.29, M["white"])
use_collection("04 | Миниатюрные острова")
for i in range(5):
    x = 1.1 + i * 0.48
    y = 5.2 + 0.48 * math.sin(i * 1.7)
    z = 2.46 + 0.19 * math.sin(i * 2.6)
    uv_sphere("Чайка | тело", (x, y, z), (0.09, 0.035, 0.035), M["foam"], 12, 8)
    bezier_line(
        "Чайка | левое крыло", [(x, y, z), (x - 0.12, y, z + 0.08), (x - 0.25, y, z + 0.015)], 0.018, M["foam"]
    )
    bezier_line(
        "Чайка | правое крыло", [(x, y, z), (x + 0.12, y, z + 0.08), (x + 0.25, y, z + 0.015)], 0.018, M["foam"]
    )
use_collection("06 | Свет и камера")


def aim(obj, target):
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat("-Z", "Y").to_euler()


bpy.ops.object.light_add(type="AREA", location=(5.5, 7.5, 13.5))
key = bpy.context.object
key.name = "Key | северный солнечный свет справа"
key.data.energy = 15.0
key.data.shape = "DISK"
key.data.size = 5.0
aim(key, (0.0, 0.0, 0.4))
link_obj(key)
bpy.ops.object.light_add(type="AREA", location=(-7.0, -5.0, 7.0))
fill = bpy.context.object
fill.name = "Fill | мягкое отражение"
fill.data.energy = 620
fill.data.size = 7.0
aim(fill, (-1.0, 0.0, 0.6))
link_obj(fill)
bpy.ops.object.light_add(type="AREA", location=(1.0, 5.0, 8.0))
rim = bpy.context.object
rim.name = "Rim | контровой свет"
rim.data.energy = 900
rim.data.size = 5.0
aim(rim, (1.0, 0.0, 1.0))
link_obj(rim)
bpy.ops.object.camera_add(location=(11.7, -13.68, 4.68))
cam = bpy.context.object
cam.name = "Камера | Над волнами"
aim(cam, (0, 0, 1.59))
cam.data.lens = 46.5
# Independent sky for the camera and soft fill for the shaded porcelain.
nodes, links = world.node_tree.nodes, world.node_tree.links
path = nodes.new("ShaderNodeLightPath")
mix = nodes.new("ShaderNodeMixShader")
sky = nodes.new("ShaderNodeBackground")
sky.inputs[0].default_value = (0.087, 0.394, 1, 1)
sky.inputs[1].default_value = 1.56
xyz = nodes.new("ShaderNodeSeparateXYZ")
coords = nodes.new("ShaderNodeTexCoord")
gradient = nodes.new("ShaderNodeMapRange")
gradient.inputs["From Min"].default_value = -0.07
gradient.inputs["From Max"].default_value = 0.19
color = nodes.new("ShaderNodeValToRGB")
color.color_ramp.elements[0].color = (0.041, 0.215, 0.77, 1)
color.color_ramp.elements[1].color = (0.195, 0.55, 1, 1)
links.new(coords.outputs["Normal"], xyz.inputs[0])
links.new(xyz.outputs[2], gradient.inputs[0])
links.new(gradient.outputs[0], color.inputs[0])
links.new(color.outputs[0], sky.inputs[0])
links.new(path.outputs["Is Camera Ray"], mix.inputs[0])
links.new(nodes["Background"].outputs[0], mix.inputs[1])
links.new(sky.outputs[0], mix.inputs[2])
links.new(mix.outputs[0], nodes["World Output"].inputs[0])
bpy.ops.object.light_add(type="SUN", location=(7, 6, 9))
sun = bpy.context.object
sun.name = "Солнце | северо-восток"
sun.data.energy = 2.25
sun.data.angle = 0.094
sun.data.color = (1, 0.78, 0.51)
aim(sun, (0, 0, 0))
link_obj(sun)
scene.camera = cam
link_obj(cam)
scene.render.engine = "CYCLES"
scene.cycles.samples = 16
scene.cycles.max_bounces = 6
scene.cycles.use_denoising = True
scene.render.resolution_x = 1920
scene.render.resolution_y = 1080
scene.render.resolution_percentage = 100
scene.render.image_settings.file_format = "PNG"
scene.render.image_settings.color_mode = "RGBA"
scene.render.film_transparent = False
scene.view_settings.view_transform = "AgX"
scene.view_settings.look = "AgX - Medium High Contrast"
key.data.color = (1, 0.85, 0.67)
fill.data.energy = 1080
scene.render.filepath = "//Preview.png"
bpy.ops.object.select_all(action="DESELECT")
for area in bpy.context.screen.areas:
    if area.type == "VIEW_3D":
        area.spaces.active.region_3d.view_perspective = "CAMERA"
        area.spaces.active.overlay.show_overlays = False
        area.spaces.active.shading.color_type = "MATERIAL"

for col in list(bpy.data.collections):
    if col.name == "Collection" and not col.objects and not col.children:
        bpy.data.collections.remove(col)
bpy.context.preferences.filepaths.save_version = 0
if os.getenv("MODELETOG_DRAFT"):
    scene.render.resolution_percentage = 42
    scene.cycles.samples = 3
    scene.render.filepath = os.getenv("MODELETOG_DRAFT")
else:
    bpy.ops.wm.save_as_mainfile(filepath=str(ROOT / "ModelEtog.blend"), compress=True)
bpy.ops.render.render(write_still=True)
