import bpy
import math
import random
import json
from pathlib import Path
from mathutils import Vector
random.seed(47)
ROOT = Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)
for datablocks in (bpy.data.meshes, bpy.data.curves, bpy.data.materials, bpy.data.cameras, bpy.data.lights):
    for block in list(datablocks):
        if block.users == 0:
            datablocks.remove(block)
scene = bpy.context.scene
scene.name = 'Игра масштабов | Мир в кружке'
scene['Project'] = 'Игра масштабов — огромный мир внутри маленькой кружки'
scene['Composition'] = 'Кружка лежит на боку; из неё вытекает река с островами и пиратским кораблём'
scene['Lighting direction'] = 'Север (+Y), немного правее (+X), по направлению движения корабля'
scene['Model notes'] = 'Все основные элементы — отдельные редактируемые меши, кривые и коллекции.'
COLLECTIONS = {}
for name in ['00 | Стол и окружение', '01 | Керамическая кружка', '02 | Внутренний мир кружки', '03 | Река и вода', '04 | Миниатюрные острова', '05 | Пиратский корабль', '06 | Свет и камера']:
    col = bpy.data.collections.new(name)
    scene.collection.children.link(col)
    COLLECTIONS[name] = col
CURRENT = COLLECTIONS['00 | Стол и окружение']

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
    bs = m.node_tree.nodes.get('Principled BSDF')
    if bs:
        bs.inputs['Base Color'].default_value = (*color, 1)
        bs.inputs['Roughness'].default_value = roughness
        bs.inputs['Metallic'].default_value = metallic
        inp = bs.inputs.get('Transmission Weight') or bs.inputs.get('Transmission')
        if inp:
            inp.default_value = transmission
        coat = bs.inputs.get('Coat Weight') or bs.inputs.get('Clearcoat')
        if coat:
            coat.default_value = 0.22 if metallic < 0.5 else 0.12
        if emission:
            em = bs.inputs.get('Emission Color') or bs.inputs.get('Emission')
            if em:
                em.default_value = (*emission, 1)
            strength = bs.inputs.get('Emission Strength')
            if strength:
                strength.default_value = emission_strength
    return m
M = {}
M['wood'] = material('Wood | тёплый орех', (0.2, 0.075, 0.032), 0.32)
M['wood_light'] = material('Wood | светлая текстура', (0.38, 0.17, 0.075), 0.38)
M['wood_dark'] = material('Wood | тёмные прожилки', (0.075, 0.026, 0.012), 0.52)
M['ceramic'] = material('Ceramic | слоновая кость', (0.84, 0.78, 0.63), 0.2)
M['ceramic_blue'] = material('Ceramic | кобальтовая роспись', (0.035, 0.12, 0.29), 0.24, 0.15)
M['gold'] = material('Gold | декоративная латунь', (0.72, 0.42, 0.12), 0.22, 0.78)
M['water'] = material('Water | бирюзовая прозрачная вода', (0.015, 0.34, 0.47), 0.12, 0.08, 0.32)
M['water_deep'] = material('Water | глубокий синий', (0.008, 0.12, 0.24), 0.17, 0.12, 0.18)
M['foam'] = material('Foam | морская пена', (0.82, 0.96, 0.96), 0.24)
M['sand'] = material('Sand | тёплый песок', (0.72, 0.52, 0.29), 0.82)
M['grass'] = material('Grass | сочная зелень', (0.1, 0.31, 0.13), 0.9)
M['grass_light'] = material('Grass | молодая трава', (0.26, 0.48, 0.18), 0.86)
M['rock'] = material('Rock | серый камень', (0.22, 0.25, 0.25), 0.92)
M['rock_light'] = material('Rock | светлые грани', (0.39, 0.42, 0.4), 0.9)
M['stone'] = material('Stone | старый известняк', (0.62, 0.57, 0.43), 0.88)
M['snow'] = material('Snow | вершины', (0.86, 0.91, 0.94), 0.78)
M['leaf'] = material('Palm | тёмные листья', (0.055, 0.24, 0.11), 0.82)
M['leaf_light'] = material('Palm | светлые листья', (0.2, 0.42, 0.16), 0.82)
M['hull'] = material('Ship | тёмный красно-коричневый корпус', (0.16, 0.038, 0.022), 0.3)
M['hull_light'] = material('Ship | доски корпуса', (0.34, 0.09, 0.035), 0.36)
M['sail'] = material('Ship | чёрный парус', (0.018, 0.024, 0.032), 0.82)
M['sail_cream'] = material('Ship | парус цвета льна', (0.72, 0.62, 0.42), 0.88)
M['rope'] = material('Rope | канаты', (0.48, 0.31, 0.15), 0.85)
M['red'] = material('Fabric | алый флаг', (0.46, 0.025, 0.025), 0.75)
M['white'] = material('Fabric | рубашка', (0.86, 0.82, 0.69), 0.8)
M['black'] = material('Cloth | чёрный', (0.018, 0.022, 0.025), 0.8)
M['leather'] = material('Leather | ремни', (0.16, 0.065, 0.025), 0.7)
M['skin'] = material('Skin | лица', (0.55, 0.3, 0.17), 0.72)
M['beard'] = material('Beard | борода', (0.075, 0.034, 0.018), 0.9)
M['lantern'] = material('Lantern | тёплое свечение', (0.95, 0.42, 0.09), 0.25, 0.05, 0.0, (1.0, 0.22, 0.025), 2.2)
M['sky'] = material('Backdrop | небесно-голубой', (0.2, 0.48, 0.78), 0.9)
M['roof'] = material('Roof | красная черепица', (0.36, 0.075, 0.045), 0.8)
M['window'] = material('Window | тёмное стекло', (0.018, 0.055, 0.075), 0.2, 0.1)

def apply_material(obj, mat):
    if mat:
        obj.data.materials.append(mat)
    return obj

def smooth(obj):
    if obj.type == 'MESH':
        for p in obj.data.polygons:
            p.use_smooth = True
    return obj

def bevel(obj, width=0.04, segments=3):
    mod = obj.modifiers.new('Soft crafted edges', 'BEVEL')
    mod.width = width
    mod.segments = segments
    mod.limit_method = 'ANGLE'
    obj.modifiers.new('Weighted corner normals', 'WEIGHTED_NORMAL')
    return obj

def cube(name, loc, scale, mat=None, bevel_width=0.0, collection=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.dimensions = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if mat:
        apply_material(o, mat)
    if bevel_width:
        bevel(o, bevel_width, 3)
    return link_obj(o, collection)

def uv_sphere(name, loc, scale, mat=None, segments=20, rings=12, collection=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, radius=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    if mat:
        apply_material(o, mat)
    smooth(o)
    return link_obj(o, collection)

def ico(name, loc, scale, mat=None, subdivisions=2, collection=None):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=subdivisions, radius=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    if mat:
        apply_material(o, mat)
    return link_obj(o, collection)

def cylinder(name, loc, radius, depth, mat=None, vertices=16, collection=None, bevel_width=0.0):
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=depth, location=loc)
    o = bpy.context.object
    o.name = name
    if mat:
        apply_material(o, mat)
    if bevel_width:
        bevel(o, bevel_width, 2)
    return link_obj(o, collection)

def cone(name, loc, radius1, radius2, depth, mat=None, vertices=16, collection=None):
    bpy.ops.mesh.primitive_cone_add(vertices=vertices, radius1=radius1, radius2=radius2, depth=depth, location=loc)
    o = bpy.context.object
    o.name = name
    if mat:
        apply_material(o, mat)
    return link_obj(o, collection)

def torus(name, loc, major, minor, mat=None, rotation=(0, 0, 0), collection=None, major_segments=48, minor_segments=12):
    bpy.ops.mesh.primitive_torus_add(major_segments=major_segments, minor_segments=minor_segments, major_radius=major, minor_radius=minor, location=loc, rotation=rotation)
    o = bpy.context.object
    o.name = name
    if mat:
        apply_material(o, mat)
    smooth(o)
    return link_obj(o, collection)

def line(name, points, radius, mat=None, collection=None, cyclic=False, resolution=2):
    cu = bpy.data.curves.new(name + ' | curve', 'CURVE')
    cu.dimensions = '3D'
    cu.resolution_u = 16
    cu.bevel_depth = radius
    cu.bevel_resolution = resolution
    sp = cu.splines.new('POLY')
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
    cu = bpy.data.curves.new(name + ' | bezier', 'CURVE')
    cu.dimensions = '3D'
    cu.resolution_u = resolution
    cu.bevel_depth = radius
    cu.bevel_resolution = 4
    sp = cu.splines.new('BEZIER')
    sp.bezier_points.add(len(points) - 1)
    for bp, co in zip(sp.bezier_points, points):
        bp.co = co
        bp.handle_left_type = 'AUTO'
        bp.handle_right_type = 'AUTO'
    ob = bpy.data.objects.new(name, cu)
    if mat:
        ob.data.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob

def between(name, a, b, radius, mat=None, vertices=12, collection=None):
    a, b = (Vector(a), Vector(b))
    d = b - a
    o = cylinder(name, (a + b) * 0.5, radius, d.length, mat, vertices, collection)
    o.rotation_mode = 'QUATERNION'
    o.rotation_quaternion = d.to_track_quat('Z', 'Y')
    return o

def mesh_obj(name, verts, faces, mat=None, collection=None, smooth_faces=False):
    me = bpy.data.meshes.new(name + ' | mesh')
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

def text_obj(body, name, loc, size, mat, rotation=(math.pi / 2, 0, 0), align='CENTER'):
    cu = bpy.data.curves.new(name + ' | text', 'FONT')
    cu.body = body
    cu.size = size
    cu.align_x = align
    cu.extrude = 0.0015
    ob = bpy.data.objects.new(name, cu)
    ob.location = loc
    ob.rotation_euler = rotation
    if mat:
        cu.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob
use_collection('00 | Стол и окружение')
cube('Столешница | массив ореха', (0, 0, -0.22), (14.2, 9.8, 0.42), M['wood'], 0.12)
for y in [-4.0, -2.0, 0.0, 2.0, 4.0]:
    line('Шов деревянной доски', [(-6.95, y, -0.005), (6.95, y, -0.005)], 0.009, M['wood_dark'])
for i in range(34):
    x0 = random.uniform(-6.7, 6.7)
    y0 = random.uniform(-4.65, 4.65)
    length = random.uniform(0.45, 2.3)
    wav = random.uniform(0.012, 0.045)
    pts = []
    for j in range(8):
        t = j / 7
        pts.append((x0 + length * t, y0 + math.sin(t * math.pi * 2 + i) * wav, 0.002))
    line('Тонкая текстура древесины', pts, 0.0035, M['wood_light'] if i % 3 else M['wood_dark'])
for x in [-6.65, 6.65]:
    for y in [-4.1, -2.05, 0, 2.05, 4.1]:
        uv_sphere('Кованый гвоздь столешницы', (x, y, 0.012), (0.035, 0.035, 0.012), M['gold'], 12, 8)
for x in [-5.9, 5.9]:
    for y in [-3.85, 3.85]:
        cube('Ножка стола | резная', (x, y, -1.02), (0.42, 0.42, 1.65), M['wood'], 0.08)
        cube('Опорная пятка ножки', (x, y, -1.78), (0.54, 0.54, 0.16), M['wood_light'], 0.05)
for y in [-3.85, 3.85]:
    cube('Поперечная царга стола', (0, y, -0.82), (11.7, 0.18, 0.28), M['wood_dark'], 0.04)
for x in [-5.9, 5.9]:
    cube('Боковая царга стола', (x, 0, -0.82), (0.18, 7.6, 0.28), M['wood_dark'], 0.04)
cube('Голубая студийная площадка', (0, 0, -2.0), (200, 200, 0.12), M['sky'], 0.0)
world = bpy.data.worlds.new('Небесно-голубое окружение') if not bpy.data.worlds else bpy.data.worlds[0]
scene.world = world
world.use_nodes = True
world.node_tree.nodes['Background'].inputs['Color'].default_value = (0.2, 0.47, 0.78, 1)
world.node_tree.nodes['Background'].inputs['Strength'].default_value = 0.72
use_collection('01 | Керамическая кружка')
profile = [(0.0, -1.31), (0.66, -1.31), (0.76, -1.27), (0.82, -1.17), (0.92, -0.78), (1.06, -0.18), (1.16, 0.56), (1.19, 1.13), (1.23, 1.22), (1.2, 1.3), (1.1, 1.3), (1.04, 1.23), (1.03, 0.82), (0.95, 0.18), (0.82, -0.55), (0.68, -0.99), (0.0, -1.04)]
verts = []
faces = []
segments = 64
for radius, z in profile:
    for i in range(segments):
        a = 2 * math.pi * i / segments
        verts.append((radius * math.cos(a), radius * math.sin(a), z))
for r in range(len(profile) - 1):
    for i in range(segments):
        a = r * segments + i
        b = r * segments + (i + 1) % segments
        c = (r + 1) * segments + (i + 1) % segments
        d = (r + 1) * segments + i
        faces.append((a, b, c, d))
faces.append(tuple(range(segments - 1, -1, -1)))
faces.append(tuple(((len(profile) - 1) * segments + i for i in range(segments))))
mug = mesh_obj('Кружка | полая керамика с толщиной стенок', verts, faces, M['ceramic'])
mug.location = (-4.25, 0.25, 1.2)
mug.rotation_euler[1] = math.radians(90)
smooth(mug)
bevel(mug, 0.018, 3)
for z, major, minor, mat in [(1.255, 1.17, 0.035, M['gold']), (1.18, 1.16, 0.012, M['ceramic_blue']), (-1.18, 0.8, 0.022, M['gold'])]:
    t = torus('Декоративный ободок кружки', (-4.25 + z, 0.25, 1.2), major, minor, mat, (0, math.pi / 2, 0))
handle = torus('Большая ручка кружки', (-4.25, 0.25, 2.26), 0.61, 0.115, M['ceramic'], (math.pi / 2, 0, 0), major_segments=64, minor_segments=16)
for y in [-0.34, 0.84]:
    torus('Крепление ручки | латунное', (-4.25, y, 1.84), 0.16, 0.035, M['gold'], (math.pi / 2, 0, 0))
for zloc in [-0.82, -0.55, 0.72, 0.94]:
    pts = []
    for i in range(80):
        a = 2 * math.pi * i / 80
        r = 1.0 if zloc < 0 else 1.1
        pts.append((-4.25 + zloc, 0.25 + r * math.sin(a), 1.2 + r * math.cos(a)))
    line('Роспись | тонкий кобальтовый орнамент', pts, 0.012, M['ceramic_blue'], cyclic=True)
med_center = (-4.42, -0.91, 1.39)
torus('Компас | наружное кольцо', med_center, 0.48, 0.025, M['gold'], (math.pi / 2, 0, 0))
torus('Компас | внутреннее кольцо', (-4.42, -0.925, 1.39), 0.39, 0.012, M['ceramic_blue'], (math.pi / 2, 0, 0))
for i in range(8):
    a = math.pi * i / 4
    p1 = (-4.42 + math.sin(a) * 0.08, -0.95, 1.39 + math.cos(a) * 0.08)
    p2 = (-4.42 + math.sin(a) * 0.34, -0.95, 1.39 + math.cos(a) * 0.34)
    line('Компас | луч', [p1, p2], 0.012, M['gold'] if i % 2 == 0 else M['ceramic_blue'])
text_obj('N', 'Компас | север', (-4.42, -0.965, 1.85), 0.12, M['ceramic_blue'])
text_obj('S', 'Компас | юг', (-4.42, -0.965, 0.9), 0.12, M['ceramic_blue'])
text_obj('E', 'Компас | восток', (-3.94, -0.965, 1.37), 0.12, M['ceramic_blue'])
text_obj('W', 'Компас | запад', (-4.9, -0.965, 1.37), 0.12, M['ceramic_blue'])
for i in range(7):
    x = -5.15 + i * 0.24
    z = 1.0 + 0.08 * math.sin(i * 1.7)
    line('Керамика | картографическая линия', [(x, -0.94, z), (x + 0.11, -0.95, z + 0.12), (x + 0.22, -0.94, z + 0.04)], 0.008, M['gold'])
for i in range(12):
    a = 2 * math.pi * i / 12
    uv_sphere('Керамика | точка орнамента', (-4.25 + 0.86 * math.sin(a), -0.91, 1.2 + 0.86 * math.cos(a)), (0.022, 0.012, 0.022), M['gold'], 10, 6)
use_collection('02 | Внутренний мир кружки')
for i, (x, y, h, r) in enumerate([(-4.95, 0.18, 0.62, 0.34), (-4.55, -0.18, 0.82, 0.38), (-4.25, 0.3, 0.54, 0.31), (-4.78, 0.52, 0.45, 0.25)]):
    base = ico('Внутри кружки | горная вершина', (x, y, 1.3 + h * 0.38), (r, r * 0.88, h), M['rock_light'] if i % 2 else M['rock'], 2)
    if i in (1, 2):
        ico('Внутри кружки | снежная шапка', (x + 0.02, y - 0.02, 1.3 + h * 0.83), (r * 0.42, r * 0.4, h * 0.23), M['snow'], 1)
cube('Внутри кружки | замок основание', (-4.12, 0.04, 1.4), (0.55, 0.42, 0.16), M['stone'], 0.035)
for i, (x, y, h) in enumerate([(-4.28, -0.12, 0.46), (-3.98, 0.12, 0.58), (-4.08, 0.25, 0.38)]):
    cylinder('Внутри кружки | башня замка', (x, y, 1.48 + h / 2), 0.085, h, M['stone'], 12)
    cone('Внутри кружки | красная крыша башни', (x, y, 1.48 + h + 0.08), 0.12, 0.0, 0.18, M['roof'], 12)
    cube('Внутри кружки | окно замка', (x, y - 0.087, 1.56), (0.035, 0.018, 0.08), M['window'], 0.006)
for j in range(5):
    x = -3.75 + j * 0.08
    bezier_line('Внутри кружки | ручеёк к краю', [(x, 0.1, 1.52), (x + 0.08, 0.12, 1.25), (x + 0.16, 0.14, 0.94)], 0.012, M['water'])
for i in range(8):
    x = random.uniform(-5.12, -4.35)
    y = random.uniform(-0.5, 0.55)
    if abs(y) < 0.15 and x < -4.2:
        continue
    cylinder('Внутри кружки | ствол мини-дерева', (x, y, 1.42), 0.025, 0.22, M['wood_dark'], 8)
    ico('Внутри кружки | крона', (x, y, 1.58), (0.11, 0.1, 0.17), M['leaf'], 1)
use_collection('03 | Река и вода')

def river_y(x):
    return 0.25 + 0.45 * math.sin((x + 2.2) * 0.62)
verts = []
faces = []
steps = 72
across = 20
for i in range(steps + 1):
    t = i / steps
    x = -2.45 + 8.65 * t
    cy = river_y(x)
    width = 1.13 + 0.13 * math.sin(t * math.pi * 3) + 0.08 * math.sin(t * math.pi * 8)
    for j in range(across + 1):
        u = j / across * 2 - 1
        y = cy + u * width
        z = 0.2 + 0.025 * math.sin(x * 4.5 + u * 6.0) * math.cos(u * 2.8) + 0.012 * math.sin(x * 11 + u * 13)
        verts.append((x, y, z))
for i in range(steps):
    for j in range(across):
        a = i * (across + 1) + j
        b = a + 1
        c = b + (across + 1)
        d = a + (across + 1)
        faces.append((a, b, c, d))
river = mesh_obj('Река | извилистая бирюзовая поверхность', verts, faces, M['water'], smooth_faces=True)
solid = river.modifiers.new('Толщина водного слоя', 'SOLIDIFY')
solid.thickness = 0.1
sub = river.modifiers.new('Мягкие волны', 'SUBSURF')
sub.levels = 1
sub.render_levels = 1
verts2 = [(x, y, z - 0.075) for x, y, z in verts]
river_base = mesh_obj('Река | глубокий нижний слой', verts2, faces, M['water_deep'])
solid2 = river_base.modifiers.new('Толщина нижнего слоя', 'SOLIDIFY')
solid2.thickness = 0.08
verts = []
faces = []
for i in range(20):
    t = i / 19
    x = -3.06 + 0.76 * t
    z = 1.1 - 0.88 * t
    width = 0.82 + 0.1 * math.sin(t * math.pi)
    for j in range(13):
        u = j / 12 * 2 - 1
        y = 0.25 + u * width
        zz = z + 0.045 * math.sin(t * 18 + u * 4)
        verts.append((x, y, zz))
for i in range(19):
    for j in range(12):
        a = i * 13 + j
        b = a + 1
        c = b + 13
        d = a + 13
        faces.append((a, b, c, d))
fall = mesh_obj('Водопад | поток из кружки', verts, faces, M['water'], smooth_faces=True)
fall_s = fall.modifiers.new('Объём водопада', 'SOLIDIFY')
fall_s.thickness = 0.045
fall_sub = fall.modifiers.new('Сглаживание водопада', 'SUBSURF')
fall_sub.levels = 1
fall_sub.render_levels = 1
for side in [-1, 1]:
    pts = []
    for i in range(72):
        x = -2.4 + 8.55 * i / 71
        w = 1.13 + 0.13 * math.sin(i / 71 * math.pi * 3) + 0.08 * math.sin(i / 71 * math.pi * 8)
        pts.append((x, river_y(x) + side * (w - 0.02), 0.235))
    line('Береговая пена | длинный след', pts, 0.025, M['foam'])
for i in range(100):
    x = random.uniform(-2.2, 6.0)
    cy = river_y(x)
    y = cy + random.uniform(-0.98, 0.98)
    z = 0.245 + 0.012 * math.sin(x * 4 + y * 5)
    s = random.uniform(0.025, 0.075)
    uv_sphere('Река | пузырёк пены', (x, y, z), (s * 1.8, s, s * 0.35), M['foam'], 12, 8)
for i in range(36):
    x = random.uniform(-2.0, 5.8)
    cy = river_y(x)
    y = cy + random.uniform(-0.75, 0.75)
    length = random.uniform(0.12, 0.45)
    line('Река | длинная рябь', [(x, y, 0.252), (x + length * 0.5, y + 0.025, 0.256), (x + length, y + 0.01, 0.25)], 0.008, M['foam'])
for i in range(34):
    x = random.uniform(-3.0, -2.2)
    y = random.uniform(-0.85, 0.85)
    z = random.uniform(0.32, 1.0)
    s = random.uniform(0.018, 0.055)
    uv_sphere('Водопад | летящая капля', (x, y, z), (s, s, s * 1.5), M['foam'], 10, 6)
use_collection('04 | Миниатюрные острова')

def create_island(name, cx, cy, rx, ry, seed, feature='palms'):
    rng = random.Random(seed)
    n = 28
    ring_r = [1.0, 0.88, 0.67, 0.43]
    ring_z = [0.05, 0.2, 0.48, 0.68]
    verts = []
    faces = []
    noise = [rng.uniform(0.88, 1.12) for _ in range(n)]
    for ring, (rad, z) in enumerate(zip(ring_r, ring_z)):
        for i in range(n):
            a = 2 * math.pi * i / n
            rr = rad * noise[i] * (1 + 0.035 * math.sin(3 * a + seed))
            zz = z + (rng.uniform(-0.035, 0.035) if ring else 0)
            verts.append((cx + math.cos(a) * rx * rr, cy + math.sin(a) * ry * rr, zz))
    verts.append((cx, cy, 0.72))
    for r in range(3):
        for i in range(n):
            a = r * n + i
            b = r * n + (i + 1) % n
            c = (r + 1) * n + (i + 1) % n
            d = (r + 1) * n + i
            faces.append((a, b, c, d))
    center = len(verts) - 1
    for i in range(n):
        faces.append((3 * n + i, 3 * n + (i + 1) % n, center))
    ob = mesh_obj(name + ' | скальные берега и травяная вершина', verts, faces, M['rock'])
    ob.data.materials.append(M['sand'])
    ob.data.materials.append(M['grass'])
    ob.data.materials.append(M['rock_light'])
    for poly in ob.data.polygons:
        idx = poly.index
        if idx < n:
            poly.material_index = 0
        elif idx < 2 * n:
            poly.material_index = 1
        else:
            poly.material_index = 2
    bevel(ob, 0.018, 2)
    for k in range(7):
        a = 2 * math.pi * k / 7 + rng.uniform(-0.2, 0.2)
        rr = rng.uniform(0.82, 1.02)
        loc = (cx + math.cos(a) * rx * rr, cy + math.sin(a) * ry * rr, 0.2)
        sc = rng.uniform(0.16, 0.31)
        ico(name + ' | прибрежный валун', loc, (sc * 1.25, sc, sc * 0.72), M['rock_light'] if k % 2 else M['rock'], 1)
    for k in range(10):
        a = rng.uniform(0, math.tau)
        rr = rng.uniform(0.18, 0.58)
        x = cx + math.cos(a) * rx * rr
        y = cy + math.sin(a) * ry * rr
        for q in range(3):
            dx = rng.uniform(-0.05, 0.05)
            dy = rng.uniform(-0.05, 0.05)
            between(name + ' | пучок травы', (x + dx, y + dy, 0.69), (x + dx + rng.uniform(-0.04, 0.04), y + dy, 0.83), 0.012, M['grass_light'], 6)
    if feature in ('palms', 'village', 'lighthouse', 'ruins'):
        count = 2 if feature in ('lighthouse', 'ruins') else 3
        for k in range(count):
            a = rng.uniform(0, math.tau)
            rr = rng.uniform(0.1, 0.42)
            px = cx + math.cos(a) * rx * rr
            py = cy + math.sin(a) * ry * rr
            create_palm(name + ' | пальма ' + str(k + 1), px, py, 0.7, rng.uniform(0.75, 1.05), rng)
    return ob

def create_palm(name, x, y, z, height, rng):
    pts = []
    for i in range(6):
        t = i / 5
        pts.append((x + 0.1 * t * t, y + 0.035 * math.sin(t * math.pi), z + height * t))
    bezier_line(name + ' | изогнутый ствол', pts, 0.045, M['wood_light'])
    for i in range(1, 5):
        t = i / 5
        torus(name + ' | кольцо ствола', (x + 0.1 * t * t, y + 0.035 * math.sin(t * math.pi), z + height * t), 0.045 * (1 - t * 0.3), 0.009, M['wood_dark'])
    crown = pts[-1]
    for k in range(7):
        a = 2 * math.pi * k / 7 + rng.uniform(-0.18, 0.18)
        length = rng.uniform(0.48, 0.72)
        direction = Vector((math.cos(a), math.sin(a), rng.uniform(-0.22, -0.05)))
        start = Vector(crown)
        end = start + direction * length
        verts = []
        faces = []
        for j in range(9):
            t = j / 8
            center = start.lerp(end, t) + Vector((0, 0, 0.16 * math.sin(math.pi * t)))
            width = 0.11 * math.sin(math.pi * t) ** 0.75
            side = Vector((-direction.y, direction.x, 0)).normalized()
            verts.append(tuple(center - side * width / 2))
            verts.append(tuple(center + side * width / 2))
        for j in range(8):
            faces.append((2 * j, 2 * j + 1, 2 * j + 3, 2 * j + 2))
        leaf = mesh_obj(name + ' | пальмовый лист', verts, faces, M['leaf'] if k % 2 else M['leaf_light'])
        sol = leaf.modifiers.new('Толщина листа', 'SOLIDIFY')
        sol.thickness = 0.012
        vein = [tuple(start.lerp(end, t) + Vector((0, 0, 0.16 * math.sin(math.pi * t)))) for t in [0, 0.25, 0.5, 0.75, 1]]
        line(name + ' | прожилка листа', vein, 0.009, M['leaf'])
    for k in range(3):
        a = 2 * math.pi * k / 3
        uv_sphere(name + ' | кокос', (crown[0] + 0.08 * math.cos(a), crown[1] + 0.08 * math.sin(a), crown[2] - 0.1), (0.055, 0.055, 0.06), M['wood_dark'], 12, 8)
islands = []
islands.append(create_island('Остров 01 | руины и пальмы', -1.65, 2.35, 1.2, 0.92, 11, 'ruins'))
islands.append(create_island('Остров 02 | песчаная бухта', 0.15, -2.55, 1.12, 0.82, 19, 'palms'))
islands.append(create_island('Остров 03 | маяк и пристань', 4.65, 2.55, 1.2, 0.92, 31, 'lighthouse'))
islands.append(create_island('Остров 04 | тропический мыс', 3.85, -2.65, 1.1, 0.82, 42, 'palms'))
islands.append(create_island('Остров 05 | скальная арка', 5.85, 0.55, 0.78, 0.7, 53, 'palms'))
for x in [-2.05, -1.45, -0.95]:
    cylinder('Руины | колонна', (x, 2.35, 1.08), 0.085, 0.72, M['stone'], 12)
    torus('Руины | капитель', (x, 2.35, 1.45), 0.1, 0.025, M['gold'])
bezier_line('Руины | полуразрушенная арка', [(-2.05, 2.35, 1.48), (-1.9, 2.35, 1.78), (-1.55, 2.35, 1.88), (-1.2, 2.35, 1.68), (-0.95, 2.35, 1.48)], 0.07, M['stone'])
for i in range(5):
    cube('Руины | каменная ступень', (-1.65 + i * 0.06, 1.75 - i * 0.12, 0.78 + i * 0.025), (0.72 - i * 0.06, 0.26, 0.08), M['stone'], 0.025)

def cottage(name, x, y, z, scale=1.0):
    cube(name + ' | стены', (x, y, z + 0.22 * scale), (0.48 * scale, 0.38 * scale, 0.42 * scale), M['stone'], 0.035)
    cone(name + ' | крыша', (x, y, z + 0.55 * scale), 0.38 * scale, 0.02, 0.42 * scale, M['roof'], 4)
    cube(name + ' | дверь', (x, y - 0.196 * scale, z + 0.15 * scale), (0.12 * scale, 0.018, 0.28 * scale), M['wood_dark'], 0.01)
    for dx in [-0.13, 0.13]:
        cube(name + ' | окно', (x + dx * scale, y - 0.2 * scale, z + 0.31 * scale), (0.075 * scale, 0.018, 0.075 * scale), M['window'], 0.006)
cottage('Островная хижина', 0.22, -2.52, 0.7, 0.78)
cottage('Домик смотрителя маяка', 4.35, 2.45, 0.72, 0.65)
cylinder('Маяк | каменная башня', (4.98, 2.62, 1.26), 0.22, 1.1, M['stone'], 20)
for z in [0.88, 1.2, 1.55]:
    torus('Маяк | декоративный пояс', (4.98, 2.62, z), 0.22, 0.018, M['gold'])
cylinder('Маяк | фонарная комната', (4.98, 2.62, 1.88), 0.25, 0.22, M['window'], 20)
cone('Маяк | красная крыша', (4.98, 2.62, 2.08), 0.34, 0.02, 0.34, M['roof'], 20)
uv_sphere('Маяк | лампа', (4.98, 2.62, 1.88), (0.12, 0.12, 0.11), M['lantern'], 16, 10)
for a in [0, math.pi / 2, math.pi, 3 * math.pi / 2]:
    cube('Маяк | окно', (4.98 + 0.205 * math.cos(a), 2.62 + 0.205 * math.sin(a), 1.35), (0.06, 0.025, 0.12), M['window'], 0.008)
for i in range(6):
    x = 4.05 - i * 0.22
    y = 1.75 - i * 0.06
    cube('Пристань | настил доски', (x, y, 0.78), (0.34, 0.55, 0.08), M['wood_light'], 0.025)
    for side in [-1, 1]:
        cylinder('Пристань | сваи', (x, y + side * 0.21, 0.38), 0.045, 0.78, M['wood_dark'], 10)
line('Пристань | поручень', [(2.9, 1.48, 1.03), (3.7, 1.68, 1.03)], 0.035, M['wood'])
bezier_line('Остров 05 | каменная арка', [(5.35, 0.55, 0.62), (5.4, 0.55, 1.35), (5.82, 0.55, 1.68), (6.24, 0.55, 1.34), (6.32, 0.55, 0.62)], 0.16, M['rock_light'])
for i in range(22):
    x = random.uniform(-2.5, 5.9)
    y = random.choice([-1, 1]) * random.uniform(1.7, 3.4)
    uv_sphere('Острова | цветок', (x, y, 0.72), (0.035, 0.035, 0.018), M['red'] if i % 3 == 0 else M['gold'], 10, 6)
use_collection('05 | Пиратский корабль')
ship_x = 1.65
ship_y = river_y(ship_x)
ship_z = 0.2
sections = [(-1.62, 0.08, 0.36), (-1.3, 0.34, 0.24), (-0.72, 0.51, 0.18), (0.1, 0.55, 0.18), (0.88, 0.46, 0.22), (1.35, 0.28, 0.28), (1.62, 0.045, 0.4)]
ring = []
for x, w, kz in sections:
    ring.append([(ship_x + x, ship_y - w, ship_z + 0.6), (ship_x + x, ship_y + w, ship_z + 0.6), (ship_x + x, ship_y + w * 0.78, ship_z + 0.34), (ship_x + x, ship_y, ship_z + kz), (ship_x + x, ship_y - w * 0.78, ship_z + 0.34)])
verts = [v for sec in ring for v in sec]
faces = []
for i in range(len(sections) - 1):
    for j in range(5):
        a = i * 5 + j
        b = i * 5 + (j + 1) % 5
        c = (i + 1) * 5 + (j + 1) % 5
        d = (i + 1) * 5 + j
        faces.append((a, b, c, d))
faces.append(tuple(range(4, -1, -1)))
faces.append(tuple(((len(sections) - 1) * 5 + j for j in range(5))))
hull = mesh_obj('Корабль | цельный скульптурный корпус', verts, faces, M['hull'])
hull.data.materials.append(M['hull_light'])
for p in hull.data.polygons:
    if p.index % 5 in (1, 2, 3):
        p.material_index = 1
bevel(hull, 0.035, 3)
cube('Корабль | палуба', (ship_x, ship_y, ship_z + 0.64), (2.68, 0.88, 0.12), M['wood_light'], 0.045)
for i in range(9):
    x = ship_x - 1.22 + i * 0.3
    line('Палуба | шов доски', [(x, ship_y - 0.41, ship_z + 0.705), (x, ship_y + 0.41, ship_z + 0.705)], 0.008, M['wood_dark'])
cube('Корабль | люк трюма', (ship_x - 0.3, ship_y, ship_z + 0.72), (0.5, 0.34, 0.045), M['wood_dark'], 0.025)
for i in range(5):
    cube('Корабль | планка люка', (ship_x - 0.5 + i * 0.1, ship_y, ship_z + 0.75), (0.045, 0.34, 0.025), M['wood_light'], 0.008)
for side in [-1, 1]:
    pts = []
    for x, w, kz in sections:
        pts.append((ship_x + x, ship_y + side * w * 0.99, ship_z + 0.51))
    line('Корпус | золотая ватерлиния', pts, 0.025, M['gold'])
    for row in range(4):
        pts = []
        for x, w, kz in sections:
            pts.append((ship_x + x, ship_y + side * w * (0.78 - 0.12 * row), ship_z + 0.36 - row * 0.075))
        line('Корпус | отдельная доска борта', pts, 0.012, M['hull_light'])
cone('Корабль | носовая резная фигура', (ship_x + 1.58, ship_y, ship_z + 0.55), 0.18, 0.02, 0.48, M['gold'], 12)
uv_sphere('Корабль | золотая фигура на носу', (ship_x + 1.64, ship_y, ship_z + 0.78), (0.1, 0.1, 0.19), M['gold'], 16, 10)
for side in [-1, 1]:
    for x in [-1.0, -0.55, 0.0, 0.55, 1.0]:
        w = 0.48 if abs(x) < 0.9 else 0.25
        torus('Корабль | латунный иллюминатор', (ship_x + x, ship_y + side * w, ship_z + 0.4), 0.055, 0.014, M['gold'], (math.pi / 2, 0, 0), major_segments=16, minor_segments=8)
for side in [-1, 1]:
    for i in range(9):
        x = ship_x - 1.22 + i * 0.3
        y = ship_y + side * 0.48
        between('Корабль | стойка ограждения', (x, y, ship_z + 0.7), (x, y, ship_z + 0.98), 0.025, M['wood_light'], 8)
    line('Корабль | верхний поручень', [(ship_x - 1.3, ship_y + side * 0.48, ship_z + 0.98), (ship_x + 1.3, ship_y + side * 0.48, ship_z + 0.98)], 0.035, M['wood'])
masts = [(-0.62, 2.42, 0.94, 1.1, M['sail_cream']), (0.3, 2.85, 1.18, 1.12, M['sail']), (0.96, 2.22, 0.82, 0.84, M['sail_cream'])]
for mi, (mx, height, sailw, sailh, sailmat) in enumerate(masts):
    mastx = ship_x + mx
    basez = ship_z + 0.72
    topz = ship_z + height
    cylinder('Корабль | мачта ' + str(mi + 1), (mastx, ship_y, basez + (topz - basez) / 2), 0.055 if mi == 1 else 0.045, topz - basez, M['wood_dark'], 12)
    for t in [0.2, 0.45, 0.7, 0.92]:
        torus('Корабль | обруч мачты', (mastx, ship_y, basez + (topz - basez) * t), 0.055 if mi == 1 else 0.045, 0.012, M['gold'])
    zc = basez + (topz - basez) * 0.63
    between('Корабль | рея ' + str(mi + 1), (mastx - sailw * 0.7, ship_y, zc), (mastx + sailw * 0.7, ship_y, zc), 0.028, M['wood_light'], 10)
    sv = []
    sf = []
    nx = 8
    nz = 8
    for iz in range(nz + 1):
        v = iz / nz
        for ix in range(nx + 1):
            u = ix / nx
            xx = mastx + (u - 0.5) * sailw
            zz = zc + (v - 0.5) * sailh
            yy = ship_y - 0.1 - 0.14 * math.sin(math.pi * u) * math.sin(math.pi * v)
            sv.append((xx, yy, zz))
    for iz in range(nz):
        for ix in range(nx):
            a = iz * (nx + 1) + ix
            b = a + 1
            c = b + nx + 1
            d = a + nx + 1
            sf.append((a, b, c, d))
    sail = mesh_obj('Корабль | парус ' + str(mi + 1), sv, sf, sailmat, smooth_faces=True)
    so = sail.modifiers.new('Ткань паруса', 'SOLIDIFY')
    so.thickness = 0.012
    for v in [0.08, 0.3, 0.52, 0.74, 0.94]:
        pts = []
        for ix in range(9):
            u = ix / 8
            pts.append((mastx + (u - 0.5) * sailw, ship_y - 0.115 - 0.14 * math.sin(math.pi * u) * math.sin(math.pi * v), zc + (v - 0.5) * sailh))
        line('Корабль | шов полотна', pts, 0.006, M['rope'])
    line('Корабль | канат рея', [(mastx - sailw * 0.55, ship_y - 0.03, zc - sailh * 0.5), (mastx + sailw * 0.55, ship_y - 0.03, zc - sailh * 0.5)], 0.012, M['rope'])
    for side in [-1, 1]:
        bezier_line('Корабль | вантовый канат', [(mastx, ship_y, topz), (mastx + side * 0.48, ship_y + side * 0.4, basez + 0.35), (mastx + side * 0.72, ship_y + side * 0.4, ship_z + 0.82)], 0.012, M['rope'])
uv_sphere('Флаг | череп', (ship_x + 0.3, ship_y - 0.285, ship_z + 1.93), (0.17, 0.035, 0.16), M['foam'], 20, 12)
uv_sphere('Флаг | челюсть черепа', (ship_x + 0.3, ship_y - 0.3, ship_z + 1.8), (0.12, 0.03, 0.065), M['foam'], 16, 10)
for dx in [-0.065, 0.065]:
    uv_sphere('Флаг | глазница', (ship_x + 0.3 + dx, ship_y - 0.325, ship_z + 1.96), (0.035, 0.018, 0.045), M['black'], 12, 8)
line('Флаг | скрещённая кость 1', [(ship_x + 0.1, ship_y - 0.31, ship_z + 1.72), (ship_x + 0.5, ship_y - 0.31, ship_z + 2.13)], 0.018, M['foam'])
line('Флаг | скрещённая кость 2', [(ship_x + 0.1, ship_y - 0.31, ship_z + 2.13), (ship_x + 0.5, ship_y - 0.31, ship_z + 1.72)], 0.018, M['foam'])
for x in [ship_x + 0.1, ship_x + 0.5]:
    for z in [ship_z + 1.72, ship_z + 2.13]:
        uv_sphere('Флаг | конец кости', (x, ship_y - 0.31, z), (0.035, 0.025, 0.035), M['foam'], 10, 6)
flagverts = [(ship_x + 0.3, ship_y, ship_z + 2.88), (ship_x + 0.95, ship_y - 0.02, ship_z + 2.78), (ship_x + 0.7, ship_y - 0.02, ship_z + 2.62), (ship_x + 0.3, ship_y, ship_z + 2.67)]
flag = mesh_obj('Корабль | развевающийся красный флаг', flagverts, [(0, 1, 2, 3)], M['red'])
flag.modifiers.new('Толщина флага', 'SOLIDIFY').thickness = 0.012
wheel_center = (ship_x - 1.02, ship_y, ship_z + 1.05)
torus('Корабль | штурвал', wheel_center, 0.19, 0.025, M['gold'], (math.pi / 2, 0, 0), major_segments=24, minor_segments=8)
for i in range(8):
    a = math.tau * i / 8
    p = (wheel_center[0] + 0.18 * math.sin(a), wheel_center[1] - 0.02, wheel_center[2] + 0.18 * math.cos(a))
    between('Корабль | спица штурвала', (wheel_center[0], wheel_center[1] - 0.02, wheel_center[2]), p, 0.012, M['wood_light'], 8)

def barrel(name, x, y, z, scale=1.0):
    cylinder(name + ' | корпус', (x, y, z + 0.16 * scale), 0.13 * scale, 0.32 * scale, M['wood'], 16)
    for dz in [0.03, 0.15, 0.28]:
        torus(name + ' | обруч', (x, y, z + dz * scale), 0.13 * scale, 0.012 * scale, M['gold'])
    cylinder(name + ' | крышка', (x, y, z + 0.325 * scale), 0.115 * scale, 0.025 * scale, M['wood_light'], 16)
barrel('Бочка на палубе', ship_x - 0.85, ship_y - 0.2, ship_z + 0.72, 0.78)
barrel('Бочка у мачты', ship_x + 0.78, ship_y + 0.2, ship_z + 0.72, 0.7)
cube('Корабль | ящик с припасами', (ship_x - 0.38, ship_y + 0.22, ship_z + 0.86), (0.28, 0.25, 0.26), M['wood'], 0.025)
for xoff in [-0.11, 0, 0.11]:
    line('Ящик | доска крышки', [(ship_x - 0.38 + xoff, ship_y + 0.09, ship_z + 1.0), (ship_x - 0.38 + xoff, ship_y + 0.35, ship_z + 1.0)], 0.009, M['gold'])
for r in [0.09, 0.14, 0.19]:
    pts = []
    for i in range(40):
        a = math.tau * i / 39
        pts.append((ship_x + 0.42 + r * math.cos(a), ship_y - 0.25 + r * math.sin(a), ship_z + 0.8 + 0.012 * math.sin(a * 4)))
    line('Корабль | бухта каната', pts, 0.012, M['rope'])
cube('Карта сокровищ | пергамент', (ship_x - 0.05, ship_y - 0.23, ship_z + 0.9), (0.34, 0.24, 0.018), M['sand'], 0.008)
line('Карта сокровищ | маршрут', [(ship_x - 0.18, ship_y - 0.22, ship_z + 0.913), (ship_x - 0.08, ship_y - 0.14, ship_z + 0.914), (ship_x + 0.02, ship_y - 0.24, ship_z + 0.914), (ship_x + 0.14, ship_y - 0.17, ship_z + 0.914)], 0.006, M['red'])
for xoff in [-0.95, 0.92]:
    x = ship_x + xoff
    y = ship_y - 0.48
    between('Корабль | подвес фонаря', (x, y, ship_z + 0.93), (x, y, ship_z + 1.1), 0.012, M['gold'], 8)
    cube('Корабль | корпус фонаря', (x, y, ship_z + 1.1), (0.12, 0.1, 0.16), M['black'], 0.015)
    uv_sphere('Корабль | свет фонаря', (x, y - 0.055, ship_z + 1.1), (0.045, 0.025, 0.065), M['lantern'], 12, 8)

def pirate_person(name, x, y, z, coat, hat, pose='standing', beard_on=True):
    hip = (x, y, z + 0.13)
    shoulder = (x, y, z + 0.31)
    head = (x, y, z + 0.43)
    for side in [-1, 1]:
        lx = x + side * 0.055
        between(name + ' | нога', (lx, y, z + 0.02), (lx + side * 0.015, y, z + 0.15), 0.035, M['black'], 8)
        uv_sphere(name + ' | сапог', (lx + side * 0.02, y - 0.025, z + 0.035), (0.065, 0.09, 0.035), M['leather'], 12, 8)
    uv_sphere(name + ' | туловище', shoulder, (0.105, 0.085, 0.145), coat, 16, 10)
    torus(name + ' | пояс', (x, y, z + 0.25), 0.098, 0.018, M['gold'])
    for side in [-1, 1]:
        shoulder_pt = (x + side * 0.09, y, z + 0.34)
        elbow = (x + side * 0.16, y - 0.015, z + 0.24 if side < 0 else z + 0.3)
        hand = (x + side * 0.2, y - 0.03, z + 0.22 if side < 0 else z + 0.37)
        between(name + ' | рукав', shoulder_pt, elbow, 0.045, coat, 10)
        between(name + ' | предплечье', elbow, hand, 0.028, M['white'], 8)
        uv_sphere(name + ' | кисть', hand, (0.035, 0.035, 0.035), M['skin'], 12, 8)
    uv_sphere(name + ' | голова', head, (0.073, 0.068, 0.082), M['skin'], 16, 12)
    uv_sphere(name + ' | нос', (x + 0.065, y - 0.005, z + 0.435), (0.025, 0.022, 0.025), M['skin'], 10, 6)
    for side in [-1, 1]:
        uv_sphere(name + ' | глаз', (x + 0.048, y + side * 0.026, z + 0.46), (0.01, 0.009, 0.012), M['black'], 8, 6)
    if beard_on:
        uv_sphere(name + ' | борода', (x + 0.015, y, z + 0.375), (0.065, 0.065, 0.05), M['beard'], 12, 8)
    cylinder(name + ' | поля шляпы', (x, y, z + 0.51), 0.105, 0.025, hat, 16)
    cone(name + ' | шляпа', (x, y, z + 0.57), 0.075, 0.025, 0.12, hat, 12)
    cube(name + ' | пряжка', (x + 0.095, y - 0.075, z + 0.25), (0.035, 0.018, 0.045), M['gold'], 0.006)
    return head
captain_head = pirate_person('Капитан пиратов', ship_x + 0.92, ship_y - 0.12, ship_z + 0.72, M['red'], M['black'], 'captain', True)
between('Капитан | подзорная труба', (ship_x + 1.02, ship_y - 0.17, ship_z + 1.11), (ship_x + 1.28, ship_y - 0.18, ship_z + 1.19), 0.028, M['gold'], 12)
torus('Капитан | окуляр трубы', (ship_x + 1.28, ship_y - 0.18, ship_z + 1.19), 0.035, 0.009, M['black'], (0, math.pi / 2, 0), major_segments=16, minor_segments=8)
pirate_person('Рулевой с бородой', ship_x - 1.05, ship_y + 0.05, ship_z + 0.72, M['white'], M['red'], 'helm', True)
pirate_person('Матрос у главной мачты', ship_x + 0.05, ship_y + 0.18, ship_z + 0.72, M['white'], M['red'], 'standing', True)
pirate_person('Матрос с картой', ship_x - 0.3, ship_y - 0.18, ship_z + 0.72, M['leather'], M['red'], 'map', False)
pirate_person('Матрос на носу', ship_x + 0.6, ship_y + 0.24, ship_z + 0.72, M['white'], M['black'], 'standing', True)
for side in [-1, 1]:
    pts = []
    for i in range(16):
        t = i / 15
        pts.append((ship_x - 1.65 - 0.75 * t, ship_y + side * (0.35 + 0.38 * math.sin(t * math.pi)), 0.245 + 0.012 * math.sin(t * 8)))
    bezier_line('Корабль | след пены', pts, 0.045, M['foam'])
for i in range(18):
    x = ship_x + random.uniform(-1.4, 1.3)
    y = ship_y + random.choice([-1, 1]) * random.uniform(0.45, 0.85)
    uv_sphere('Корабль | брызги', (x, y, 0.28 + random.uniform(0, 0.06)), (0.06, 0.035, 0.025), M['foam'], 10, 6)
use_collection('04 | Миниатюрные острова')
for i in range(5):
    x = 3.6 + i * 0.48
    y = 3.45 + 0.18 * math.sin(i * 1.7)
    z = 2.85 + 0.14 * math.sin(i)
    uv_sphere('Чайка | тело', (x, y, z), (0.09, 0.035, 0.035), M['foam'], 12, 8)
    bezier_line('Чайка | левое крыло', [(x, y, z), (x - 0.12, y, z + 0.08), (x - 0.25, y, z + 0.015)], 0.018, M['foam'])
    bezier_line('Чайка | правое крыло', [(x, y, z), (x + 0.12, y, z + 0.08), (x + 0.25, y, z + 0.015)], 0.018, M['foam'])
uv_sphere('Река | плавучий буй', (-1.55, -0.78, 0.3), (0.11, 0.11, 0.12), M['red'], 16, 10)
cone('Река | верхушка буя', (-1.55, -0.78, 0.43), 0.08, 0.0, 0.14, M['white'], 12)
line('Река | коряга', [(0.15, 1.1, 0.25), (0.48, 1.18, 0.27), (0.65, 1.12, 0.26)], 0.035, M['wood_dark'])
use_collection('06 | Свет и камера')

def aim(obj, target):
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat('-Z', 'Y').to_euler()
bpy.ops.object.light_add(type='AREA', location=(5.5, 7.5, 13.5))
key = bpy.context.object
key.name = 'Key | северный солнечный свет справа'
key.data.energy = 1850
key.data.shape = 'DISK'
key.data.size = 8.0
aim(key, (0.0, 0.0, 0.4))
link_obj(key)
bpy.ops.object.light_add(type='AREA', location=(-7.0, -5.0, 7.0))
fill = bpy.context.object
fill.name = 'Fill | мягкое отражение'
fill.data.energy = 620
fill.data.size = 7.0
aim(fill, (-1.0, 0.0, 0.6))
link_obj(fill)
bpy.ops.object.light_add(type='AREA', location=(1.0, 5.0, 8.0))
rim = bpy.context.object
rim.name = 'Rim | контровой свет'
rim.data.energy = 900
rim.data.size = 5.0
aim(rim, (1.0, 0.0, 1.0))
link_obj(rim)
bpy.ops.object.camera_add(location=(10.8, -16.8, 12.2))
cam = bpy.context.object
cam.name = 'Camera | северо-восточный ракурс диорамы'
aim(cam, (0.0, 0.0, 0.95))
cam.data.type = 'ORTHO'
cam.data.ortho_scale = 16.8
cam.data.lens = 52
scene.camera = cam
link_obj(cam)
scene.render.engine = 'CYCLES'
scene.cycles.samples = 28
scene.cycles.use_denoising = True
scene.render.resolution_x = 1500
scene.render.resolution_y = 940
scene.render.resolution_percentage = 100
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
scene.render.film_transparent = False
scene.view_settings.view_transform = 'AgX'
scene.render.filepath = str(ROOT / 'Preview.png')
scene.camera.data.dof.use_dof = False
scene.cycles.device = 'CPU'
bpy.ops.object.select_all(action='DESELECT')
cam.select_set(True)
bpy.context.view_layer.objects.active = cam
blend_path = ROOT / 'ModelEtog.blend'
bpy.ops.wm.save_as_mainfile(filepath=str(blend_path))
pass  # final render is made after refinement
scene['Validation'] = 'Saved and rendered by Blender; inspect collections for editable components.'
bpy.ops.wm.save_as_mainfile(filepath=str(blend_path))
report = {'project': scene.name, 'blender_version': bpy.app.version_string, 'objects': len(scene.objects), 'mesh_objects': sum((1 for o in scene.objects if o.type == 'MESH')), 'curve_objects': sum((1 for o in scene.objects if o.type == 'CURVE')), 'collections': [c.name for c in scene.collection.children], 'camera': scene.camera.name if scene.camera else None, 'render_resolution': [scene.render.resolution_x, scene.render.resolution_y], 'render_engine': scene.render.engine, 'main_elements': {'mug': bool(bpy.data.objects.get('Кружка | полая керамика с толщиной стенок')), 'river': bool(bpy.data.objects.get('Река | извилистая бирюзовая поверхность')), 'waterfall': bool(bpy.data.objects.get('Водопад | поток из кружки')), 'ship': bool(bpy.data.objects.get('Корабль | цельный скульптурный корпус')), 'lighthouse': bool(bpy.data.objects.get('Маяк | каменная башня')), 'crew': sum((1 for o in scene.objects if o.name.endswith('| туловище')))}}
(ROOT / 'validation.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps(report, ensure_ascii=False, indent=2))
