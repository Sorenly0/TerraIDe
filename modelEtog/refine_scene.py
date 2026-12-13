import bpy
import bmesh
import json
import math
import random
from pathlib import Path
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

ROOT = Path(__file__).resolve().parent
BLEND = ROOT / "ModelEtog.blend"
bpy.ops.wm.open_mainfile(filepath=str(BLEND))
scene = bpy.context.scene
assert scene.get("kraken") or bpy.data.collections.get("12 | Красный кракен")
if scene.get("refined_v2"):
    print("Scene already refined")
    raise SystemExit(0)
assert not scene.get("refined_v1"), "Use unrefined scene as input"
bpy.context.view_layer.update()

DETAILS_NAME = "15 | Доработки сцены"
old_details = bpy.data.collections.get(DETAILS_NAME)
if old_details:
    for obj in list(old_details.objects):
        bpy.data.objects.remove(obj, do_unlink=True)
    bpy.data.collections.remove(old_details)
details = bpy.data.collections.new(DETAILS_NAME)
scene.collection.children.link(details)
details.hide_select = False

def collection(prefix):
    return next(c for c in scene.collection.children if c.name.startswith(prefix + " |"))

def get_mat(prefix, color=(0.3, 0.2, 0.1), rough=0.75, metallic=0.0):
    found = next((m for m in bpy.data.materials if m.name.startswith(prefix)), None)
    if found:
        return found
    m = bpy.data.materials.new(prefix)
    m.diffuse_color = (*color, 1)
    m.use_nodes = True
    bs = m.node_tree.nodes.get("Principled BSDF")
    bs.inputs["Base Color"].default_value = (*color, 1)
    bs.inputs["Roughness"].default_value = rough
    bs.inputs["Metallic"].default_value = metallic
    return m

wood = get_mat("Wood | тёплый орех", (0.25, 0.105, 0.045))
wood_dark = get_mat("Wood | тёмные прожилки", (0.12, 0.045, 0.022))
wood_light = get_mat("Wood | светлая текстура", (0.48, 0.28, 0.13))
gold = get_mat("Gold | декоративная латунь", (0.72, 0.43, 0.12), 0.3, 0.65)
rope = get_mat("Rope | канаты", (0.39, 0.23, 0.10))
red = get_mat("Fabric | алый флаг", (0.42, 0.018, 0.025))
shirt = get_mat("Fabric | рубашка", (0.78, 0.73, 0.60))
leather = get_mat("Leather | ремни", (0.17, 0.065, 0.028))
skin = get_mat("Skin | лица", (0.55, 0.30, 0.17))
beard = get_mat("Beard | борода", (0.07, 0.032, 0.018))
rock_mat = get_mat("Rock | серый камень", (0.28, 0.32, 0.34), 0.92)
navy = get_mat("Fabric | морской синий", (0.018, 0.075, 0.13), 0.88)
sick_skin = get_mat("Skin | бледный моряк", (0.48, 0.43, 0.31), 0.82)
sick_green = get_mat("Skin | тошнота", (0.37, 0.48, 0.29), 0.85)
tea_paper = get_mat("Чайный пакетик | бумага", (0.56, 0.39, 0.22), 0.95)
tea_dark = get_mat("Чайный пакетик | шов", (0.28, 0.16, 0.08), 0.9)
tea_leaf = get_mat("Чайный пакетик | чай", (0.16, 0.075, 0.025), 0.95)
water_green = get_mat("Вода | чай", (0.10, 0.20, 0.12), 0.35)

def move_to(obj, target_collection=details):
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    target_collection.objects.link(obj)
    obj.hide_select = False
    return obj

def tag_ship(obj):
    obj["ship_part"] = True
    return obj

def tag_crew(obj, sid):
    obj["sailor_id"] = sid
    obj["crew_scale_v2"] = True
    obj["ship_part"] = True
    return obj

def add_box(name, loc, dims, material, bevel=0.008, rotation=None, ship=False, crew_id=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    obj = bpy.context.object
    obj.name = name
    obj.dimensions = dims
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if rotation is not None:
        obj.rotation_euler = rotation
    if material:
        obj.data.materials.append(material)
    if bevel:
        mod = obj.modifiers.new("Скруглённые кромки", "BEVEL")
        mod.width = bevel
        mod.segments = 3
        mod.profile = 0.5
        obj.modifiers.new("Нормали", "WEIGHTED_NORMAL")
    move_to(obj)
    if ship:
        tag_ship(obj)
    if crew_id is not None:
        tag_crew(obj, crew_id)
    return obj

def add_sphere(name, loc, radii, material, segments=20, rings=12, rotation=None, ship=False, crew_id=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, radius=1, location=loc)
    obj = bpy.context.object
    obj.name = name
    obj.scale = radii
    if rotation is not None:
        obj.rotation_euler = rotation
    if material:
        obj.data.materials.append(material)
    for p in obj.data.polygons:
        p.use_smooth = True
    move_to(obj)
    if ship:
        tag_ship(obj)
    if crew_id is not None:
        tag_crew(obj, crew_id)
    return obj

def add_ico(name, loc, radii, material, subdivisions=2):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=subdivisions, radius=1, location=loc)
    obj = bpy.context.object
    obj.name = name
    obj.scale = radii
    if material:
        obj.data.materials.append(material)
    move_to(obj)
    return obj

def add_bar(name, a, b, radius, material, vertices=12, ship=False, crew_id=None):
    a, b = Vector(a), Vector(b)
    direction = b - a
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=direction.length, location=(a+b)*0.5)
    obj = bpy.context.object
    obj.name = name
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = direction.to_track_quat("Z", "Y")
    if material:
        obj.data.materials.append(material)
    bevel = obj.modifiers.new("Мягкие края", "BEVEL")
    bevel.width = min(radius * 0.25, 0.006)
    bevel.segments = 2
    obj.modifiers.new("Нормали", "WEIGHTED_NORMAL")
    move_to(obj)
    if ship:
        tag_ship(obj)
    if crew_id is not None:
        tag_crew(obj, crew_id)
    return obj

def add_curve(name, points, radius, material, cyclic=False, ship=False, crew_id=None):
    data = bpy.data.curves.new(name, "CURVE")
    data.dimensions = "3D"
    data.resolution_u = 16
    data.bevel_depth = radius
    data.bevel_resolution = 3
    spline = data.splines.new("POLY")
    spline.points.add(len(points)-1)
    for p, co in zip(spline.points, points):
        p.co = (*Vector(co), 1)
    spline.use_cyclic_u = cyclic
    obj = bpy.data.objects.new(name, data)
    details.objects.link(obj)
    if material:
        data.materials.append(material)
    if ship:
        tag_ship(obj)
    if crew_id is not None:
        tag_crew(obj, crew_id)
    return obj

def world_bounds(obj):
    pts = [obj.matrix_world @ Vector(v) for v in obj.bound_box]
    lo = Vector((min(p.x for p in pts), min(p.y for p in pts), min(p.z for p in pts)))
    hi = Vector((max(p.x for p in pts), max(p.y for p in pts), max(p.z for p in pts)))
    return lo, hi

def world_center(obj):
    lo, hi = world_bounds(obj)
    return (lo + hi) * 0.5

def group_height(objects):
    pts = [obj.matrix_world @ Vector(v) for obj in objects for v in obj.bound_box]
    return max(p.z for p in pts) - min(p.z for p in pts)

def fit_between(obj, a, b):
    a, b = Vector(a), Vector(b)
    obj.location = (a+b)*0.5
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = (b-a).to_track_quat("Z", "Y")
    if obj.type == "MESH" and obj.data.vertices:
        extent = max(v.co.z for v in obj.data.vertices) - min(v.co.z for v in obj.data.vertices)
        if extent > 1e-7:
            obj.scale.z = (b-a).length / extent

def remove_objects(objects):
    for obj in list(objects):
        if obj and obj.name in bpy.data.objects:
            bpy.data.objects.remove(obj, do_unlink=True)

def remove_prefixes(col, prefixes):
    remove_objects([o for o in list(col.objects) if any(o.name.startswith(p) for p in prefixes)])

# --- 1. Give the wheel to the captain and give the other crew distinct headwear. ---
crew0 = [o for o in scene.objects if o.get("sailor_id") == 0]
crew1 = [o for o in scene.objects if o.get("sailor_id") == 1]
assert len(crew0) > 20 and len(crew1) > 20
old_parrot_anchor = scene.objects["плечо(2)"].location.copy() + Vector((0.001, -0.0194, 0.0649))

def transform_crew(objects, source, target, angle):
    transform = Matrix.Translation(Vector(target)) @ Matrix.Rotation(angle, 4, "Z") @ Matrix.Translation(-Vector(source))
    for obj in objects:
        obj.matrix_world = transform @ obj.matrix_world
    bpy.context.view_layer.update()

captain_anchor = Vector((4.95, -1.558, 0.713))
helm_anchor = Vector((2.594, -1.507, 1.245))
transform_crew(crew0, captain_anchor, helm_anchor, math.pi/2)
transform_crew(crew1, helm_anchor, captain_anchor, -math.pi/2)

# The telescope is no longer in the captain's hands.
remove_objects([o for o in scene.objects if o.get("sailor_id") == 0 and o.name in {"труба", "объектив"}])

# Repose both captain's arms so his hands rest on the wheel.
captain_arms = [
    ("рукав", "обшлаг", "плечо", "локоть", "кисть", -1),
    ("рукав(1)", "обшлаг(1)", "плечо(1)", "локоть(1)", "кисть(1)", 1),
]
for sleeve_name, cuff_name, shoulder_name, elbow_name, hand_name, side in captain_arms:
    shoulder = Vector((2.594, -1.507 + side*0.052, 1.497))
    elbow = Vector((2.650, -1.507 + side*0.085, 1.474))
    hand = Vector((2.722, -1.507 + side*0.105, 1.505))
    scene.objects[shoulder_name].location = shoulder
    scene.objects[elbow_name].location = elbow
    scene.objects[hand_name].location = hand
    fit_between(scene.objects[sleeve_name], shoulder, elbow)
    fit_between(scene.objects[cuff_name], elbow, hand)

# The former helmsman now stands clear of the wheel, with relaxed arms.
relaxed_arms = [
    ("рукав(2)", "обшлаг(2)", "плечо(2)", "локоть(2)", "кисть(2)", -1),
    ("рукав(3)", "обшлаг(3)", "плечо(3)", "локоть(3)", "кисть(3)", 1),
]
for sleeve_name, cuff_name, shoulder_name, elbow_name, hand_name, side in relaxed_arms:
    shoulder = Vector((4.95 + side*0.052, -1.558, 0.961))
    elbow = Vector((4.95 + side*0.112, -1.585, 0.866))
    hand = Vector((4.95 + side*0.135, -1.595, 0.813))
    scene.objects[shoulder_name].location = shoulder
    scene.objects[elbow_name].location = elbow
    scene.objects[hand_name].location = hand
    fit_between(scene.objects[sleeve_name], shoulder, elbow)
    fit_between(scene.objects[cuff_name], elbow, hand)

# Move the parrot from the old helmsman's shoulder to the captain's shoulder.
captain_shoulder = scene.objects["плечо"].location.copy()
new_parrot_anchor = captain_shoulder + Vector((0.001, -0.0194, 0.0649))
parrot_delta = new_parrot_anchor - old_parrot_anchor
for obj in [o for o in scene.objects if o.get("perched")]:
    obj.matrix_world = Matrix.Translation(parrot_delta) @ obj.matrix_world

# Remove the former helmsman's tricorn and replace it with a simple navy kerchief.
remove_objects([o for o in scene.objects if o.get("sailor_id") == 1 and o.name.lower().startswith(("шляпа","поле шляпы","галун"))])
head1 = scene.objects["лицо(1)"].location.copy()
cap_center = head1 + Vector((0, 0, 0.053))
cap = add_sphere("Кепка", cap_center, (0.061, 0.060, 0.027), navy, 24, 12, ship=True, crew_id=1)
band = add_curve("Лента кепки", [
    cap_center + Vector((0.052*math.cos(t*math.tau/24), 0.052*math.sin(t*math.tau/24), -0.012))
    for t in range(24)
], 0.006, gold, True, ship=True, crew_id=1)
add_curve("Хвост кепки", [
    head1 + Vector((-0.012, 0.045, 0.026)),
    head1 + Vector((-0.025, 0.075, 0.012)),
    head1 + Vector((-0.018, 0.096, -0.018)),
], 0.008, navy, False, ship=True, crew_id=1)

# --- 2. Replace one standing sailor with a seasick pirate sitting on the deck. ---
remove_objects([o for o in scene.objects if o.get("sailor_id") == 2])

def sick_part(obj):
    return tag_crew(obj, 2)

sx, sy, deck = 4.55, -1.64, 0.68
hull = scene.objects.get("корабль")
if hull:
    inv = hull.matrix_world.inverted()
    ok, hit, _, _ = hull.ray_cast(inv @ Vector((sx,sy,2)), (inv.to_3x3() @ Vector((0,0,-1))).normalized())
    if ok:
        deck = (hull.matrix_world @ hit).z
pelvis = add_sphere("Туловище(2)", (sx, sy, deck+0.045), (0.092, 0.075, 0.052), leather, ship=True, crew_id=2)
torso = add_sphere("Камзол(2)", (sx, sy+0.035, deck+0.145), (0.088, 0.071, 0.095), shirt, ship=True, crew_id=2, rotation=(math.radians(14), 0, 0))
head = add_sphere("Лицо(2)", (sx, sy+0.045, deck+0.295), (0.057, 0.055, 0.061), sick_skin, ship=True, crew_id=2)
add_sphere("Щёка(2)", (sx-0.041, sy-0.006, deck+0.282), (0.018, 0.012, 0.018), sick_green, ship=True, crew_id=2)
add_sphere("Щёка(3)", (sx+0.041, sy-0.006, deck+0.282), (0.018, 0.012, 0.018), sick_green, ship=True, crew_id=2)
add_sphere("Глаз(моряк)", (sx-0.021, sy-0.005, deck+0.307), (0.007, 0.006, 0.006), wood_dark, ship=True, crew_id=2)
add_sphere("Глаз(моряк)(1)", (sx+0.021, sy-0.005, deck+0.307), (0.007, 0.006, 0.006), wood_dark, ship=True, crew_id=2)
add_curve("Рот(моряк)", [
    (sx-0.018, sy-0.008, deck+0.268),
    (sx, sy-0.012, deck+0.260),
    (sx+0.018, sy-0.008, deck+0.268),
], 0.004, wood_dark, False, ship=True, crew_id=2)
add_sphere("Бандана(моряк)", (sx, sy+0.044, deck+0.345), (0.063, 0.061, 0.022), red, ship=True, crew_id=2)
add_curve("Хвост банданы(моряк)", [
    (sx+0.04, sy+0.06, deck+0.34),
    (sx+0.085, sy+0.09, deck+0.32),
    (sx+0.09, sy+0.12, deck+0.29),
], 0.009, red, False, ship=True, crew_id=2)

# Spread legs, with boots resting on the planks.
for side in (-1, 1):
    hip = Vector((sx+side*0.055, sy-0.005, deck+0.035))
    knee = Vector((sx+side*0.145, sy-0.115, deck+0.025))
    ankle = Vector((sx+side*0.205, sy-0.215, deck+0.012))
    add_sphere("Бриджи(2)", hip, (0.053, 0.065, 0.045), wood_dark, ship=True, crew_id=2)
    add_bar("Нога(2)", hip, knee, 0.035, leather, ship=True, crew_id=2)
    add_bar("Голень(2)", knee, ankle, 0.028, leather, ship=True, crew_id=2)
    add_sphere("Ботинок(моряк)", (ankle.x, ankle.y-0.035, deck+0.012), (0.045, 0.068, 0.026), wood_dark, ship=True, crew_id=2)
    shoulder = Vector((sx+side*0.055, sy+0.02, deck+0.19))
    elbow = Vector((sx+side*0.16, sy+0.12, deck+0.075))
    hand = Vector((sx+side*0.22, sy+0.18, deck+0.008))
    add_sphere("Плечо(моряк)", shoulder, (0.032, 0.032, 0.032), leather, ship=True, crew_id=2)
    add_bar("Рукав(моряк)", shoulder, elbow, 0.028, shirt, ship=True, crew_id=2)
    add_bar("Предплечье(моряк)", elbow, hand, 0.021, leather, ship=True, crew_id=2)
    add_sphere("Кисть(моряк)", hand, (0.024, 0.022, 0.016), skin, ship=True, crew_id=2)

# A small bucket and rag make the seasickness readable without cluttering the deck.
bucket = add_bar("Ведро", (4.27, -1.48, deck+0.02), (4.27, -1.48, deck+0.12), 0.052, wood, ship=True)
add_curve("Обруч ведра", [
    (4.27+0.053*math.cos(t*math.tau/24), -1.48+0.053*math.sin(t*math.tau/24), deck+0.10)
    for t in range(24)
], 0.005, gold, True, ship=True)
add_sphere("Тряпка", (sx+0.04, sy+0.015, deck+0.345), (0.028, 0.012, 0.012), shirt, ship=True, crew_id=2)

# --- 3. Replace the spare tricorn sailor with a climber on a rope ladder. ---
remove_objects([o for o in scene.objects if o.get("sailor_id") == 4])

ladder_y = -1.61
ladder_left, ladder_right = 3.55, 3.83
ladder_bottom, ladder_top = 0.70, 3.06
for x in (ladder_left, ladder_right):
    add_curve("Крепление лестницы", [(x,ladder_y,ladder_top),(x,-1.47,3.04),(3.83,-1.44,2.94)], 0.012, rope, False, ship=True)
    add_curve("Верёвка", [
        (x + 0.012*math.sin(i*0.55), ladder_y, ladder_bottom + (ladder_top-ladder_bottom)*i/32)
        for i in range(33)
    ], 0.011, rope, False, ship=True)
for i in range(17):
    z = 0.80 + i*0.137
    add_bar("Перекладина", (ladder_left, ladder_y-0.006, z), (ladder_right, ladder_y-0.006, z), 0.008, wood_light, ship=True)
    for x in (ladder_left, ladder_right):
        add_sphere("Узел", (x, ladder_y-0.006, z), (0.014, 0.014, 0.014), rope, 12, 8, ship=True)

cx, cy = 3.69, -1.68
# The climber is small and compact, with one knee raised and both hands on separate rungs.
add_sphere("Туловище(4)", (cx, cy, 2.015), (0.073, 0.058, 0.083), red, ship=True, crew_id=4, rotation=(math.radians(-12), 0, math.radians(-8)))
add_sphere("Бриджи(4)", (cx, cy+0.008, 1.925), (0.064, 0.055, 0.045), wood_dark, ship=True, crew_id=4)
add_sphere("Лицо(4)", (cx, cy-0.005, 2.145), (0.052, 0.050, 0.055), skin, ship=True, crew_id=4)
add_sphere("Кепка(4)", (cx, cy-0.002, 2.187), (0.058, 0.057, 0.023), leather, ship=True, crew_id=4)
add_sphere("Глаз(4)", (cx-0.018, cy-0.052, 2.15), (0.006, 0.005, 0.006), wood_dark, ship=True, crew_id=4)
add_sphere("Глаз(4)(1)", (cx+0.018, cy-0.052, 2.15), (0.006, 0.005, 0.006), wood_dark, ship=True, crew_id=4)
# Left arm reaches higher; right arm holds a lower rung.
for side, hand_z in [(-1, 2.29), (1, 2.16)]:
    shoulder = Vector((cx+side*0.047, cy-0.005, 2.06))
    elbow = Vector((cx+side*0.105, ladder_y-0.015, hand_z-0.06))
    hand = Vector((ladder_left if side < 0 else ladder_right, ladder_y-0.02, hand_z))
    add_sphere("Плечо(4)", shoulder, (0.028, 0.028, 0.028), red, ship=True, crew_id=4)
    add_bar("Рукав(4)", shoulder, elbow, 0.024, red, ship=True, crew_id=4)
    add_bar("Предплечье(4)", elbow, hand, 0.018, shirt, ship=True, crew_id=4)
    add_sphere("Кисть(4)", hand, (0.019, 0.018, 0.018), skin, ship=True, crew_id=4)
# One boot is planted on a rung; the other leg is bent.
hip = Vector((cx-0.028, cy+0.005, 1.94))
knee = Vector((cx-0.095, ladder_y-0.02, 1.88))
foot = Vector((ladder_left+0.02, ladder_y-0.025, 1.84))
add_bar("Нога(4)", hip, knee, 0.029, wood_dark, ship=True, crew_id=4)
add_bar("Голень(4)", knee, foot, 0.023, leather, ship=True, crew_id=4)
add_sphere("Ботинок(4)", foot, (0.035, 0.047, 0.022), wood_dark, ship=True, crew_id=4)
hip2 = Vector((cx+0.03, cy+0.01, 1.94))
knee2 = Vector((cx+0.105, ladder_y-0.015, 2.015))
foot2 = Vector((ladder_right-0.015, ladder_y-0.02, 1.99))
add_bar("Нога(4)(1)", hip2, knee2, 0.029, wood_dark, ship=True, crew_id=4)
add_bar("Голень(4)(1)", knee2, foot2, 0.023, leather, ship=True, crew_id=4)
add_sphere("Ботинок(4)(1)", foot2, (0.035, 0.047, 0.022), wood_dark, ship=True, crew_id=4)

# --- 4. Rebuild the cabin door and its visible hand-built supports. ---
cabin = collection("13")
remove_prefixes(cabin, (
    "Дверь каюты", "Накладка", "Дверная ручка",
    "Поручень кормы", "Перила трапа", "Переход", "Поручень"
))

# A solid framed door with three broad boards, a diagonal brace and proper hinges.
add_box("Дверь", (3.045, -1.44, 0.986), (0.038, 0.225, 0.224), wood, 0.012, ship=True)
for z in (0.914, 0.986, 1.058):
    add_box("Доска двери", (3.068, -1.44, z), (0.012, 0.211, 0.021), wood_light, 0.004, ship=True)
add_bar("Раскос двери", (3.079, -1.535, 0.895), (3.079, -1.345, 1.075), 0.009, wood_dark, ship=True)
for y in (-1.565, -1.315):
    add_box("Косяк", (3.032, y, 0.99), (0.075, 0.035, 0.285), wood_dark, 0.007, ship=True)
add_box("Притолока двери", (3.032, -1.44, 1.132), (0.075, 0.285, 0.035), wood_dark, 0.007, ship=True)
for z in (0.93, 1.055):
    add_box("Петля", (3.088, -1.548, z), (0.012, 0.045, 0.018), gold, 0.003, ship=True)
    add_sphere("Заклёпка двери", (3.097, -1.548, z), (0.008, 0.008, 0.008), wood_dark, 12, 8, ship=True)
add_bar("Ручка двери", (3.095, -1.355, 0.985), (3.115, -1.355, 0.985), 0.009, gold, ship=True)
for y in (-1.52, -1.44, -1.36):
    for z in (0.92, 1.06):
        add_sphere("Гвоздь двери", (3.079, y, z), (0.005, 0.005, 0.005), gold, 10, 6, ship=True)

# Cross-beams, diagonal braces and rope lashings make the cabin look built into the hull.
add_box("Балка под каютой", (2.605, -1.44, 0.694), (0.91, 0.095, 0.075), wood_dark, 0.012, ship=True)
add_box("Поперечина", (2.605, -1.75, 0.665), (0.10, 0.69, 0.075), wood, 0.012, ship=True)
add_box("Поперечина(1)", (2.605, -1.13, 0.665), (0.10, 0.69, 0.075), wood, 0.012, ship=True)
for x, sign in ((2.25, -1), (2.95, 1)):
    for y in (-1.73, -1.15):
        add_bar("Укосина", (x, y, 0.61), (x + sign*0.18, y, 0.84), 0.034, wood_dark, ship=True)
        add_bar("Крепёж укосины", (x + sign*0.16, y, 0.80), (x + sign*0.20, y, 0.86), 0.010, gold, ship=True)
        # Two rope turns around the joint.
        for k in range(2):
            z = 0.81 + k*0.018
            add_curve("Обвязка", [
                (x+sign*0.16, y-0.04, z),
                (x+sign*0.20, y-0.04, z+0.012),
                (x+sign*0.20, y+0.04, z+0.012),
                (x+sign*0.16, y+0.04, z),
            ], 0.006, rope, True, ship=True)

# A few rough patch boards and visible nails give the cabin a hand-built character.
for i, (x, z, length) in enumerate(((2.34, 0.91, 0.20), (2.72, 1.04, 0.15), (2.48, 1.12, 0.12))):
    add_box("Заплатка", (x, -1.826, z), (length, 0.018, 0.045), wood_light if i != 1 else wood, 0.006, rotation=(0, 0, math.radians((-1)**i*3)), ship=True)
    for dx in (-length*0.34, length*0.34):
        add_sphere("Гвоздь", (x+dx, -1.84, z), (0.006, 0.004, 0.006), gold, 10, 6, ship=True)

# Replace the three crossing bars with handrails that follow the stair slope.
for side_y in (-1.82, -1.54):
    add_bar("Перила лестницы", (3.42, side_y, 0.83), (3.04, side_y, 1.34), 0.016, wood_light, ship=True)
    for t in (0.12, 0.48, 0.84):
        x = 3.42 - 0.38*t
        z = 0.83 + 0.51*t
        add_bar("Стойка перил", (x, side_y, z-0.10), (x, side_y, z), 0.012, wood_dark, ship=True)

# --- 5. Fix the rowboat hull, place the cargo on terrain and settle the buoys into the water. ---
world_deps = bpy.context.evaluated_depsgraph_get()
terrain_objects = [
    o for o in scene.objects
    if o.type == "MESH" and (
        o.name.startswith("скала")
        or o.name.startswith("Остров | береговая линия")
    )
]
terrain_trees = [(o, BVHTree.FromObject(o, world_deps)) for o in terrain_objects]

def surface_height(x, y, candidates=None, origin_z=6.0):
    hits = []
    source = candidates if candidates is not None else terrain_trees
    for obj, tree in source:
        inv = obj.matrix_world.inverted()
        origin = inv @ Vector((x, y, origin_z))
        direction = (inv.to_3x3() @ Vector((0, 0, -1))).normalized()
        hit = tree.ray_cast(origin, direction)[0]
        if hit is not None:
            hits.append((obj.matrix_world @ hit).z)
    return max(hits) if hits else None

def settle_group(objects, x, y, ground_z, margin=0.006):
    if ground_z is None or not objects:
        return 0.0
    bottoms = [world_bounds(o)[0].z for o in objects]
    dz = ground_z + margin - min(bottoms)
    for obj in objects:
        obj.matrix_world = Matrix.Translation((0, 0, dz)) @ obj.matrix_world
    bpy.context.view_layer.update()
    return dz

# Treasure chest and scroll on the first island.
chest_names = {"сундук", "крышка сундука", "пояс сундука", "пояс сундука(1)", "пояс сундука(2)", "замок сундука"}
chest_group = [o for o in scene.objects if o.name in chest_names]
chest_ground = surface_height(-0.78, -4.52)
chest_delta = settle_group(chest_group, -0.78, -4.52, chest_ground)
scroll = scene.objects.get("свиток")
scroll_ground = surface_height(-1.02, -4.48)
scroll_group = [o for o in scene.objects if o.name.startswith(("свиток","лента свитка"))]
scroll_delta = settle_group(scroll_group, -1.02, -4.48, scroll_ground)

# Crate and barrel cluster on the second island.
cargo_col = collection("07")
crate_group = [o for o in cargo_col.objects if o.name.startswith(("ящик","доска ящика")) and (world_center(o).xy-Vector((5.52,1.98))).length < 0.25]
barrel_group = [
    o for o in cargo_col.objects
    if (world_center(o) - Vector((5.78, 1.88, world_center(o).z))).length < 0.20
    and world_center(o).z < 1.2 and o.name.startswith(("бочка","обруч","крышка"))
]
crate_ground = surface_height(5.52, 1.98)
barrel_ground = surface_height(5.78, 1.88)
crate_delta = settle_group(crate_group, 5.52, 1.98, crate_ground)
barrel_delta = settle_group(barrel_group, 5.78, 1.88, barrel_ground)

# Thicken the skiff's hull so the water cannot show through its thin shell.
boat = scene.objects.get("лодка")
if boat and boat.type == "MESH":
    material=boat.data.materials[0]
    stations=[(-.52,.012),(-.39,.13),(-.20,.173),(0,.18),(.20,.173),(.39,.13),(.52,.012)]
    verts=[]
    for inner in (False,True):
        for x,w in stations:
            h=.205+.035*(abs(x)/.52)**3
            for y,z in [(-1,h),(-.62,.085),(0,.025),(.62,.085),(1,h)]:
                verts.append((3.55+x,.88+y*w*(.83 if inner else 1),.015+z+(.046 if inner and abs(y)<.99 else 0)))
    n=len(stations)*5
    faces=[]
    for j in range(len(stations)-1):
        for k in range(4):
            a=j*5+k; b=a+5
            faces.extend([(a,b,b+1,a+1),(n+a,n+a+1,n+b+1,n+b)])
        for k in (0,4):
            a=j*5+k; b=a+5
            faces.append((a,n+a,n+b,b))
    for j in (0,len(stations)-1):
        for k in range(4):
            a=j*5+k
            faces.append((a,a+1,n+a+1,n+a))
    data=bpy.data.meshes.new("Замкнутый корпус лодки")
    data.from_pydata(verts,[],faces); data.update()
    bm=bmesh.new(); bm.from_mesh(data); bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces)); bm.to_mesh(data); bm.free()
    data.materials.append(material)
    boat.data=data; boat.matrix_world=Matrix.Identity(4)
    for mod in list(boat.modifiers):
        if mod.type=="SOLIDIFY": boat.modifiers.remove(mod)
    if not any(m.type == "BEVEL" for m in boat.modifiers):
        bevel = boat.modifiers.new("Скругление корпуса", "BEVEL")
        bevel.width = 0.008
        bevel.segments = 2
    boat["solid_hull"] = True
keel = scene.objects.get("днище лодки")
if keel:
    keel.dimensions.z = max(keel.dimensions.z, 0.055)
    keel.location.z -= 0.008

# Float buoys lower in the water and let each one lean independently.
river = scene.objects.get("река")
river_tree = BVHTree.FromObject(river, world_deps) if river else None
water_angles = [(7, -5), (-6, 8), (5, 9)]
buoy_names = ["буй", "буй(1)", "буй(2)"]
for i, base_name in enumerate(buoy_names):
    base = scene.objects.get(base_name)
    if not base:
        continue
    c = world_center(base)
    members = [
        o for o in list(cargo_col.objects)
        if any(o.name.startswith(p) for p in ("буй", "полоса буя", "мачта буя", "флажок буя"))
        and (world_center(o) - c).length < 0.24
    ]
    empty = bpy.data.objects.new("Качание буя", None)
    details.objects.link(empty)
    empty.location = c
    bpy.context.view_layer.update()
    empty.empty_display_type = "CIRCLE"
    empty.empty_display_size = 0.09
    for obj in members:
        world = obj.matrix_world.copy()
        obj.parent = empty
        obj.matrix_parent_inverse = empty.matrix_world.inverted()
        obj.matrix_world = world
    water_z = None
    if river_tree:
        inv = river.matrix_world.inverted()
        hit = river_tree.ray_cast(inv @ Vector((c.x, c.y, 4.0)), (inv.to_3x3() @ Vector((0,0,-1))).normalized())[0]
        if hit is not None:
            water_z = (river.matrix_world @ hit).z
    if water_z is None:
        water_z = 0.045
    empty.location.z += (water_z + 0.006) - c.z
    empty.rotation_euler = (math.radians(water_angles[i][0]), math.radians(water_angles[i][1]), math.radians((i-1)*3))
    empty["buoy_group"] = i

# --- 6. Make the shark match the smaller fins around it. ---
shark_col = collection("08")
shark_center = Vector((3.42, -3.88, 0.045))
main_shark = [
    o for o in shark_col.objects
    if o.name.startswith(("Акула |","Пасть","Зуб","Блик","Ноздря","Жабры","Контур челюсти"))
]
shrink = Matrix.Translation(shark_center) @ Matrix.Diagonal((0.74, 0.74, 0.74, 1)) @ Matrix.Translation(-shark_center)
for obj in main_shark:
    obj.matrix_world = shrink @ obj.matrix_world

fins = [o for o in shark_col.objects if o.get("shark_id") and o.type == "MESH"]
for fin in fins:
    c = world_center(fin)
    transform = Matrix.Translation((c.x, c.y, 0)) @ Matrix.Diagonal((0.86, 0.86, 0.86, 1)) @ Matrix.Translation((-c.x, -c.y, 0))
    fin.matrix_world = transform @ fin.matrix_world
    for wake in [o for o in shark_col.objects if o.name.startswith("След плавника")]:
        wc = world_center(wake)
        if (wc.xy - c.xy).length < 0.42:
            wake.matrix_world = transform @ wake.matrix_world

# --- 7. Make the kraken's two front arms curl over the mug lip and grip it. ---
kraken_col = collection("12")
old_arms = [o for o in kraken_col.objects if o.get("arm")]
assert len(old_arms) == 8
selected_arm_ids = {1, 8}
selected_arms = [o for o in old_arms if o.get("arm") in selected_arm_ids]
all_trees = [(o, BVHTree.FromObject(o, world_deps)) for o in old_arms]
selected_trees = [(o, tree) for o, tree in all_trees if o.get("arm") in selected_arm_ids]

def nearest_arm_distance(obj, point):
    inv = obj.matrix_world.inverted()
    tree = dict((id(o), t) for o, t in all_trees)[id(obj)]
    hit = tree.find_nearest(inv @ point)
    if hit[0] is None:
        return 1e6
    return (obj.matrix_world @ hit[0] - point).length

cups_to_remove = []
for obj in list(kraken_col.objects):
    if not (obj.name.startswith("Венчик присоски") or obj.name.startswith("Сердцевина присоски")):
        continue
    c = world_center(obj)
    all_dist = [(nearest_arm_distance(arm, c), arm) for arm in old_arms]
    sel_dist = [(dist, arm) for dist, arm in all_dist if arm.get("arm") in selected_arm_ids]
    nearest_all = min(all_dist, key=lambda x:x[0])
    nearest_sel = min(sel_dist, key=lambda x:x[0])
    if nearest_sel[0] < 0.10 and nearest_sel[0] <= nearest_all[0] + 0.002:
        cups_to_remove.append(obj)
remove_objects(cups_to_remove)
remove_objects(selected_arms)

def catmull(points, n=12):
    pts = [Vector(points[0])] + [Vector(v) for v in points] + [Vector(points[-1])]
    out = []
    for i in range(1, len(pts)-2):
        a,b,c,d = pts[i-1:i+3]
        for j in range(n):
            t=j/n
            out.append(0.5*(2*b+(c-a)*t+(2*a-5*b+4*c-d)*t*t+(3*b-a-3*c+d)*t*t*t))
    return out+[pts[-1]]

def kraken_link_mesh(name, verts, faces, material):
    data=bpy.data.meshes.new(name)
    data.from_pydata(verts, [], faces)
    data.update()
    obj=bpy.data.objects.new(name,data)
    kraken_col.objects.link(obj)
    data.materials.append(material)
    for p in data.polygons:
        p.use_smooth=True
    return obj

def kraken_curve_ring(name, p, axis, radius, thickness, material, arm_id):
    axis=Vector(axis).normalized()
    u=axis.orthogonal().normalized()
    v=axis.cross(u)
    pts=[Vector(p)+radius*(u*math.cos(j*math.tau/20)+v*math.sin(j*math.tau/20)) for j in range(20)]
    data=bpy.data.curves.new(name,"CURVE")
    data.dimensions="3D"
    data.bevel_depth=thickness
    data.bevel_resolution=2
    sp=data.splines.new("POLY")
    sp.points.add(len(pts)-1)
    for q,co in zip(sp.points,pts):
        q.co=(*co,1)
    sp.use_cyclic_u=True
    obj=bpy.data.objects.new(name,data)
    kraken_col.objects.link(obj)
    data.materials.append(material)
    obj["arm_sucker_for"]=arm_id
    return obj

def kraken_bar(name, a, b, radius, material, arm_id):
    a,b=Vector(a),Vector(b)
    bpy.ops.mesh.primitive_cylinder_add(vertices=12,radius=radius,depth=(b-a).length,location=(a+b)*0.5)
    obj=bpy.context.object
    obj.name=name
    obj.rotation_mode="QUATERNION"
    obj.rotation_quaternion=(b-a).to_track_quat("Z","Y")
    obj.data.materials.append(material)
    move_to(obj,kraken_col)
    obj["arm_sucker_for"]=arm_id
    return obj

def kraken_loft(name, rings, material):
    n=len(rings[0])
    faces=[]
    end=n*(len(rings)-1)
    for i in range(0,end,n):
        for j in range(n):
            a,b=i+j,i+(j+1)%n
            faces.append((a,b,b+n,a+n))
    faces.extend([tuple(reversed(range(n))),tuple(range(end,end+n))])
    return kraken_link_mesh(name,[v for r in rings for v in r],faces,material)

ruby = get_mat("Кракен | киноварь", (0.69,0.016,0.013), 0.27)
scarlet = get_mat("Кракен | коралловый", (0.91,0.069,0.027), 0.29)
peach = get_mat("Кракен | присоски", (1,0.345,0.163), 0.34)
deep = get_mat("Кракен | винный", (0.283,0.008,0.006), 0.36)

def create_kraken_arm(arm_id, ctrl, material):
    path=catmull(ctrl,12)
    sections=[]
    axis=Vector((1,-0.23,0.04))
    for j,p in enumerate(path):
        t=j/(len(path)-1)
        tangent=(path[min(j+1,len(path)-1)]-path[max(j-1,0)]).normalized()
        axis=(axis-tangent*axis.dot(tangent)).normalized()
        side=tangent.cross(axis)
        radius=0.023+(0.229-0.023)*(1-t)**0.87
        sections.append([p+radius*(axis*math.cos(a)+side*math.sin(a)) for a in (math.tau*i/22 for i in range(22))])
        if j%5==2 and 0.14<t<0.92:
            for sign in (-1,1):
                normal=(axis+0.368*sign*side).normalized()
                c=p+normal*radius*0.977
                kraken_curve_ring("Венчик присоски",c,normal,radius*0.186,radius*0.071,peach,arm_id)
                kraken_bar("Сердцевина присоски",c-normal*0.015,c+normal*0.002,radius*0.157,deep,arm_id)
    obj=kraken_loft("Щупальце",sections,material)
    obj["arm"]=arm_id
    return obj

# These arms now pass the lip and curl back over the rim instead of ending inside the cup.
create_kraken_arm(1, [
    (-3.94,-0.18,2.13),(-3.72,-0.62,2.03),(-3.46,-1.04,2.19),
    (-3.18,-1.39,2.52),(-2.96,-1.70,2.91),(-2.77,-1.87,3.20),
    (-2.66,-1.68,3.37),(-2.80,-1.46,3.27)
], scarlet)
create_kraken_arm(8, [
    (-3.94,0.68,2.15),(-3.71,1.12,1.96),(-3.45,1.56,1.67),
    (-3.18,1.94,1.37),(-2.96,2.25,1.22),(-2.76,2.47,1.35),
    (-2.66,2.41,1.58),(-2.82,2.17,1.73)
], ruby)

# --- 8. Put a large tea bag and string inside the fallen mug. ---
bag_center = Vector((-4.55, -0.56, 1.03))
bag = add_box("Чайный пакетик", bag_center, (0.94, 0.64, 0.19), tea_paper, 0.055, rotation=(math.radians(5), math.radians(-7), math.radians(-12)))
bag["inside_mug"] = True
# Folded top seam and small stitched edges.
add_curve("Шов пакетика", [
    bag_center+Vector((-0.21,-0.13,0.075)),
    bag_center+Vector((-0.12,-0.17,0.082)),
    bag_center+Vector((0.02,-0.17,0.083)),
    bag_center+Vector((0.19,-0.13,0.075)),
], 0.006, tea_dark)
for i in range(7):
    x=bag_center.x-0.16+i*0.052
    add_sphere("Чайный лист", (x, bag_center.y+0.02*math.sin(i), bag_center.z+0.075), (0.012,0.009,0.006), tea_leaf, 10, 6)
string_points=[
    (-4.12,-0.56,1.12),(-3.82,-0.49,0.88),(-3.42,-0.37,0.79),
    (-3.10,-0.24,0.72),(-2.83,-0.13,0.63),(-2.67,-0.02,0.57)
]
add_curve("Нитка пакетика", string_points, 0.008, rope)
tag_center=Vector((-2.63,-0.02,0.57))
tag=add_box("Ярлык чая", tag_center, (0.10,0.075,0.012), shirt, 0.008, rotation=(0,0,math.radians(-12)))
add_curve("Рамка ярлыка", [
    tag_center+Vector((-0.04,-0.028,0.009)),tag_center+Vector((0.04,-0.028,0.009)),
    tag_center+Vector((0.04,0.028,0.009)),tag_center+Vector((-0.04,0.028,0.009))
],0.002,tea_dark,True)

# --- 9. Attach pennant and flatten emblem against the sail. ---
ship_col=collection("05")
mast=scene.objects.get("мачта")
flag=scene.objects.get("флаг")
bpy.context.view_layer.update()
if mast and flag and flag.type=="MESH":
    c=world_center(mast)
    hi=world_bounds(flag)[1]
    flag.matrix_world=Matrix.Translation((c.x-hi.x,c.y-world_center(flag).y,0)) @ flag.matrix_world
    bpy.context.view_layer.update()
    lo,hi=world_bounds(flag)
    for z in (lo.z+.06,hi.z-.025):
        add_curve("Крепление вымпела",[(c.x+.028*math.cos(j*math.tau/24),c.y+.028*math.sin(j*math.tau/24),z) for j in range(24)],.006,rope,True,ship=True)
sail=scene.objects.get("парус")
if sail:
    for obj in list(ship_col.objects):
        c=world_center(obj)
        if obj.get("sailor_id") is not None or not obj.name.lower().startswith(("череп","глазница","нос","челюсть","кость","кости")) or not (1.55<c.z<2.8) or obj.type!="MESH":
            continue
        inv=sail.matrix_world.inverted()
        ok,p,_,_=sail.ray_cast(inv @ Vector((c.x,-4,c.z)), (inv.to_3x3() @ Vector((0,1,0))).normalized())
        if ok:
            surface=(sail.matrix_world @ p).y
            obj.matrix_world=Matrix.Translation((0,surface-.012,0)) @ Matrix.Diagonal((1,.18,1,1)) @ Matrix.Translation((0,-c.y,0)) @ obj.matrix_world

# --- 10. Add more low-poly rocks around the island shorelines. ---
rng=random.Random(20261213)
rock_points=[
    (-1.08,-4.18),(0.18,-3.92),(1.38,-4.25),(1.55,-5.18),(0.95,-5.78),(-0.18,-5.91),(-1.12,-5.35),
    (3.68,1.48),(4.40,1.18),(5.82,1.43),(5.88,2.86),(4.93,3.23),(3.70,2.86),
    (-0.84,0.52),(0.10,1.03),(2.84,-5.42),(3.73,-5.88)
]
rock_count=0
for x,y in rock_points:
    z=surface_height(x,y)
    if z is None:
        continue
    rx=rng.uniform(0.13,0.25)
    ry=rng.uniform(0.12,0.23)
    rz=rng.uniform(0.13,0.28)
    obj=add_ico("Камень", (x,y,z+rz*0.18), (rx,ry,rz), rock_mat, 2)
    obj.rotation_euler=(rng.uniform(-0.25,0.25),rng.uniform(-0.25,0.25),rng.uniform(-math.pi,math.pi))
    obj["shore_rock"]=True
    rock_count+=1

# --- 11. Give the whole ship a subtle list, preserving all original object transforms. ---
ship_objects=set()
for prefix in ("05","09","13","14"):
    ship_objects.update(collection(prefix).objects)
ship_objects.update(o for o in scene.objects if o.get("perched") or o.get("ship_part"))
ship_root=bpy.data.objects.new("Крен корабля",None)
details.objects.link(ship_root)
ship_root.location=(3.80,-1.44,0.82)
bpy.context.view_layer.update()
ship_root.empty_display_type="CIRCLE"
ship_root.empty_display_size=0.18
for obj in list(ship_objects):
    if obj == ship_root:
        continue
    if obj.parent not in ship_objects:
        world=obj.matrix_world.copy()
        obj.parent=ship_root
        obj.matrix_parent_inverse=ship_root.matrix_world.inverted()
        obj.matrix_world=world
ship_root.rotation_mode="XYZ"
ship_root.rotation_euler=(math.radians(1.0),math.radians(-1.4),math.radians(0.25))
ship_root["ship_list_degrees"]=[1.0,-1.4,0.25]

# Keep the main camera, overlays, grid and selection behavior intact.
for obj in scene.objects:
    obj.hide_select=False
for col in bpy.data.collections:
    col.hide_select=False
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=="VIEW_3D":
            overlay=area.spaces.active.overlay
            overlay.show_overlays=True
            overlay.show_floor=True
            overlay.show_axis_x=True
            overlay.show_axis_y=True
            overlay.show_outline_selected=True

bpy.context.view_layer.update()
scene["refined_v1"]=True
scene["refined_v2"]=True
scene["refinement_summary"]="Captain at helm; distinct crew hats; seasick sailor; mast climber; rebuilt cabin door/supports; kraken over mug lip; tea bag; settled cargo and buoys; smaller shark; thicker skiff; extra rocks; slight ship list."

def crew_report(sid):
    objs=[o for o in scene.objects if o.get("sailor_id")==sid]
    return {"parts":len(objs),"height":round(group_height(objs),4) if objs else 0}

report={
    "crew":{str(i):crew_report(i) for i in range(6)},
    "captain_at_wheel":round((world_center(next(o for o in scene.objects if o.get("sailor_id")==0 and o.name.lower().startswith("туловище")))-Vector((2.594,-1.507,1.455))).length,4),
    "parrot_to_captain":round((world_center(scene.objects["попугай"])-world_center(scene.objects["плечо"])).length,4),
    "kraken_arms":len([o for o in kraken_col.objects if o.get("arm")]),
    "new_rocks":rock_count,
    "chest_ground_z":chest_ground,
    "chest_delta":round(chest_delta,4),
    "scroll_ground_z":scroll_ground,
    "scroll_delta":round(scroll_delta,4),
    "crate_ground_z":crate_ground,
    "crate_delta":round(crate_delta,4),
    "barrel_ground_z":barrel_ground,
    "barrel_delta":round(barrel_delta,4),
    "boat_closed_hull":bool(boat and boat.get("solid_hull")),
    "buoys":3,
    "ship_list_degrees":[1.0,-1.4,0.25],
    "captain_tricorns":sum(1 for o in scene.objects if o.get("sailor_id")==0 and o.name.startswith("шляпа")),
    "tea_bag":bool(scene.objects.get("Чайный пакетик")),
}
bpy.context.preferences.filepaths.save_version=0
assert report["captain_tricorns"] == 1, report
assert report["kraken_arms"] == 8, report
assert report["tea_bag"] and report["boat_closed_hull"], report
assert report["captain_at_wheel"] < .25, report
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND), compress=True)
(ROOT/"refinement_report.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
print(json.dumps(report,ensure_ascii=False,indent=2))
