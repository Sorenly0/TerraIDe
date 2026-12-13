import bpy
import json
import math
from collections import defaultdict
from pathlib import Path
from mathutils import Matrix, Vector

ROOT = Path(__file__).resolve().parent
BLEND = ROOT / "ModelEtog.blend"
REPORT = ROOT / "enhancement_report.json"

bpy.ops.wm.open_mainfile(filepath=str(BLEND))
scene = bpy.context.scene
bpy.context.view_layer.update()

# Replace only this enhancement pass; the original scene and its existing
# collections, objects, materials, camera and water geometry remain untouched.
detail_collection_name = "07 | Детали мира"
old_collection = bpy.data.collections.get(detail_collection_name)
if old_collection:
    for obj in list(old_collection.objects):
        bpy.data.objects.remove(obj, do_unlink=True)
    bpy.data.collections.remove(old_collection)
details = bpy.data.collections.new(detail_collection_name)
scene.collection.children.link(details)
details.hide_select = False

used_names = {obj.name for obj in bpy.data.objects}

def unique_name(label):
    if label not in used_names:
        used_names.add(label)
        return label
    index = 1
    while f"{label}({index})" in used_names:
        index += 1
    result = f"{label}({index})"
    used_names.add(result)
    return result

def link_detail(obj, label):
    obj.name = unique_name(label)
    for collection in list(obj.users_collection):
        collection.objects.unlink(obj)
    details.objects.link(obj)
    obj.hide_select = False
    return obj

def get_material(name, color, roughness=0.55, metallic=0.0, emission=None, strength=0.0):
    mat = bpy.data.materials.get(name)
    if mat:
        return mat
    mat = bpy.data.materials.new(name)
    mat.diffuse_color = (*color, 1.0)
    mat.use_nodes = True
    bs = mat.node_tree.nodes.get("Principled BSDF")
    if bs:
        bs.inputs["Base Color"].default_value = (*color, 1.0)
        bs.inputs["Roughness"].default_value = roughness
        bs.inputs["Metallic"].default_value = metallic
        if emission:
            emission_input = bs.inputs.get("Emission Color") or bs.inputs.get("Emission")
            if emission_input:
                emission_input.default_value = (*emission, 1.0)
            strength_input = bs.inputs.get("Emission Strength")
            if strength_input:
                strength_input.default_value = strength
    return mat

def existing_material(fragment):
    result = next((m for m in bpy.data.materials if fragment.lower() in m.name.lower()), None)
    if result is None:
        raise RuntimeError("Required material not found: " + fragment)
    return result

wood = existing_material("тёплый орех")
wood_light = existing_material("светлая текстура")
wood_dark = existing_material("тёмные прожилки")
gold = existing_material("декоративная латунь")
stone = existing_material("старый известняк")
rock = existing_material("серый камень")
grass = existing_material("сочная зелень")
leaf = existing_material("тёмные листья")
leaf_light = existing_material("светлые листья")
sand = existing_material("тёплый песок")
rope = existing_material("канаты")
red = existing_material("алый флаг")
white = existing_material("рубашка")
black = existing_material("чёрный")
skin = existing_material("лица")
lantern = existing_material("тёплое свечение")
foam = existing_material("морская пена")
hull_mat = existing_material("красно-коричневый корпус")
window = existing_material("тёмное стекло")

coral = get_material("Detail | коралл", (0.78, 0.17, 0.12), 0.42)
flower_pink = get_material("Detail | цветы коралловые", (0.92, 0.24, 0.33), 0.48)
flower_yellow = get_material("Detail | цветы золотистые", (1.0, 0.61, 0.12), 0.5)
fish_mat = get_material("Detail | серебристая рыба", (0.48, 0.72, 0.76), 0.24, 0.28)
smoke_mat = get_material("Detail | дым", (0.64, 0.69, 0.71), 0.9)
fire_mat = get_material("Detail | огонь", (0.95, 0.23, 0.035), 0.35, 0.0, (1.0, 0.12, 0.015), 2.1)
fire_inner = get_material("Detail | жар", (1.0, 0.66, 0.12), 0.28, 0.0, (1.0, 0.31, 0.035), 2.8)
parrot_green = get_material("Detail | перья", (0.045, 0.43, 0.19), 0.52)
parrot_blue = get_material("Detail | перья синие", (0.025, 0.23, 0.55), 0.48)
beam_mat = bpy.data.materials.new("Detail | луч маяка")
beam_mat.use_nodes = True
nodes = beam_mat.node_tree.nodes
nodes.clear()
out = nodes.new("ShaderNodeOutputMaterial")
transparent = nodes.new("ShaderNodeBsdfTransparent")
emission = nodes.new("ShaderNodeEmission")
emission.inputs["Color"].default_value = (1.0, 0.69, 0.28, 1.0)
emission.inputs["Strength"].default_value = 0.34
mix = nodes.new("ShaderNodeMixShader")
mix.inputs[0].default_value = 0.055
beam_mat.node_tree.links.new(transparent.outputs[0], mix.inputs[1])
beam_mat.node_tree.links.new(emission.outputs[0], mix.inputs[2])
beam_mat.node_tree.links.new(mix.outputs[0], out.inputs["Surface"])

def cube(label, loc, dims, mat, bevel=0.0):
    bpy.ops.mesh.primitive_cube_add(size=1.0, location=loc)
    obj = bpy.context.object
    obj.dimensions = dims
    bpy.context.view_layer.objects.active = obj
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if mat:
        obj.data.materials.append(mat)
    if bevel:
        mod = obj.modifiers.new("Мягкие грани", "BEVEL")
        mod.width = bevel
        mod.segments = 3
        obj.modifiers.new("Нормали", "WEIGHTED_NORMAL")
    return link_detail(obj, label)

def sphere(label, loc, scale, mat, segments=16, rings=10):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=segments, ring_count=rings, radius=1.0, location=loc)
    obj = bpy.context.object
    obj.scale = scale
    if mat:
        obj.data.materials.append(mat)
    for poly in obj.data.polygons:
        poly.use_smooth = True
    return link_detail(obj, label)

def cylinder(label, loc, radius, depth, mat, vertices=16, rotation=None, bevel=0.0):
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=depth, location=loc)
    obj = bpy.context.object
    if rotation is not None:
        obj.rotation_euler = rotation
    if mat:
        obj.data.materials.append(mat)
    if bevel:
        mod = obj.modifiers.new("Мягкие грани", "BEVEL")
        mod.width = bevel
        mod.segments = 2
        obj.modifiers.new("Нормали", "WEIGHTED_NORMAL")
    return link_detail(obj, label)

def cone(label, loc, radius1, radius2, depth, mat, vertices=16, rotation=None):
    bpy.ops.mesh.primitive_cone_add(vertices=vertices, radius1=radius1, radius2=radius2, depth=depth, location=loc)
    obj = bpy.context.object
    if rotation is not None:
        obj.rotation_euler = rotation
    if mat:
        obj.data.materials.append(mat)
    return link_detail(obj, label)

def torus(label, loc, major, minor, mat, rotation=(0.0, 0.0, 0.0), segments=32):
    bpy.ops.mesh.primitive_torus_add(
        major_segments=segments, minor_segments=8,
        major_radius=major, minor_radius=minor, location=loc, rotation=rotation
    )
    obj = bpy.context.object
    if mat:
        obj.data.materials.append(mat)
    for poly in obj.data.polygons:
        poly.use_smooth = True
    return link_detail(obj, label)

def curve(label, points, radius, mat, cyclic=False):
    data = bpy.data.curves.new(label + " | кривая", "CURVE")
    data.dimensions = "3D"
    data.resolution_u = 12
    data.bevel_depth = radius
    data.bevel_resolution = 3
    spline = data.splines.new("POLY")
    spline.points.add(len(points) - 1)
    for point, coord in zip(spline.points, points):
        point.co = (coord[0], coord[1], coord[2], 1.0)
    spline.use_cyclic_u = cyclic
    obj = bpy.data.objects.new(label, data)
    if mat:
        data.materials.append(mat)
    return link_detail(obj, label)

def between(label, a, b, radius, mat, vertices=12):
    a, b = Vector(a), Vector(b)
    delta = b - a
    obj = cylinder(label, (a + b) * 0.5, radius, delta.length, mat, vertices)
    obj.rotation_mode = "QUATERNION"
    obj.rotation_quaternion = delta.to_track_quat("Z", "Y")
    return obj

def mesh_obj(label, vertices, faces, mat):
    mesh = bpy.data.meshes.new(label + " | сетка")
    mesh.from_pydata(vertices, [], faces)
    mesh.materials.append(mat)
    mesh.update()
    obj = bpy.data.objects.new(label, mesh)
    details.objects.link(obj)
    obj.hide_select = False
    obj.name = unique_name(label)
    return obj

def add_flower(x, y, z, scale=1.0, petal_mat=None):
    petal_mat = petal_mat or flower_pink
    between("стебель", (x, y, z - 0.03), (x, y, z + 0.075 * scale), 0.008 * scale, leaf, 8)
    for i in range(5):
        a = math.tau * i / 5
        sphere("лепесток", (x + 0.035 * scale * math.cos(a), y + 0.035 * scale * math.sin(a), z + 0.09 * scale),
               (0.027 * scale, 0.019 * scale, 0.014 * scale), petal_mat, 10, 6)
    sphere("сердцевина", (x, y, z + 0.10 * scale), (0.018 * scale,) * 3, flower_yellow, 10, 6)

def grass_tuft(x, y, z, scale=1.0):
    for i in range(4):
        a = math.tau * i / 4 + 0.3
        end = (x + 0.055 * scale * math.cos(a), y + 0.055 * scale * math.sin(a), z + (0.13 + 0.035 * (i % 2)) * scale)
        between("трава", (x, y, z), end, 0.012 * scale, leaf if i % 2 else leaf_light, 7)

def shell(x, y, z, scale=1.0):
    sphere("ракушка", (x, y, z), (0.055 * scale, 0.036 * scale, 0.018 * scale), foam, 12, 8)
    for i in range(4):
        dx = (i - 1.5) * 0.018 * scale
        curve("ребро ракушки", [(x + dx, y - 0.02 * scale, z + 0.012 * scale),
                                (x + dx * 0.65, y, z + 0.021 * scale),
                                (x + dx * 0.25, y + 0.02 * scale, z + 0.012 * scale)],
              0.0035 * scale, sand)

def starfish(x, y, z, scale=1.0):
    verts = []
    for i in range(10):
        a = math.pi * 0.5 + i * math.pi / 5
        r = (0.09 if i % 2 == 0 else 0.038) * scale
        verts.append((x + r * math.cos(a), y + r * math.sin(a), z + (0.004 if i % 2 else 0.012) * scale))
    verts.append((x, y, z + 0.016 * scale))
    faces = [(10, i, (i + 1) % 10) for i in range(10)]
    mesh_obj("морская звезда", verts, faces, coral)

def fish(x, y, z, scale=1.0, direction=1.0):
    sphere("рыба", (x, y, z), (0.135 * scale, 0.055 * scale, 0.055 * scale), fish_mat, 16, 10)
    tail = [
        (x - direction * 0.11 * scale, y, z),
        (x - direction * 0.24 * scale, y - 0.085 * scale, z),
        (x - direction * 0.24 * scale, y + 0.085 * scale, z),
    ]
    mesh_obj("хвост", tail, [(0, 1, 2)], parrot_blue)
    sphere("глаз", (x + direction * 0.09 * scale, y - 0.041 * scale, z + 0.012 * scale),
           (0.012 * scale, 0.009 * scale, 0.012 * scale), black, 10, 6)
    torus("рябь", (x, y, z - 0.09 * scale), 0.19 * scale, 0.006 * scale, foam)

def boat_hull(cx, cy, z):
    stations = [(-0.52, 0.008), (-0.39, 0.13), (0.0, 0.18), (0.39, 0.13), (0.52, 0.008)]
    section = [
        (0.0, 0.015), (-0.62, 0.075), (-1.0, 0.205),
        (1.0, 0.205), (0.62, 0.075)
    ]
    verts = []
    for x, width in stations:
        for y_factor, z_offset in section:
            verts.append((cx + x, cy + y_factor * width, z + z_offset))
    faces = []
    for i in range(len(stations) - 1):
        for j in range(5):
            if j == 2:
                continue
            a = i * 5 + j
            b = i * 5 + (j + 1) % 5
            faces.append((a, b, b + 5, a + 5))
    faces.extend([(0, 5, 10, 15, 20), (4, 9, 14, 19, 24)])
    mesh_obj("лодка", verts, faces, hull_mat)
    # Inner floor and benches remain separate, editable pieces.
    cube("днище лодки", (cx, cy, z + 0.095), (0.72, 0.19, 0.035), wood_dark, 0.008)
    for dx in [-0.19, 0.19]:
        cube("скамья", (cx + dx, cy, z + 0.215), (0.075, 0.30, 0.035), wood_light, 0.008)
    for side in [-1, 1]:
        between("весло", (cx - 0.12, cy + side * 0.10, z + 0.22),
                (cx + 0.37, cy + side * 0.40, z + 0.13), 0.012, wood_light, 10)
        sphere("уключина", (cx + 0.06, cy + side * 0.18, z + 0.22), (0.025, 0.025, 0.025), gold, 10, 6)
    torus("швартовочное кольцо", (cx + 0.49, cy, z + 0.22), 0.045, 0.009, gold, (math.pi / 2, 0, 0))
    return (cx, cy, z)

# --- Scale the five sailors down as a single coherent visual group per person. ---
# The new height is close to the cottage height, while remaining readable on deck.
ship_x, ship_y, ship_z = 3.83, -1.44, 0.018
def sheer(x):
    return 0.22 * (x / 1.68) ** 4

anchors = {
    "капитан": Vector((ship_x + 1.12, ship_y - 0.118, ship_z + 0.7 + sheer(1.12))),
    "рулевой": Vector((ship_x - 1.24, ship_y + 0.055, ship_z + 0.7 + sheer(-1.24))),
    "картограф": Vector((ship_x - 0.38, ship_y - 0.309, ship_z + 0.7 + sheer(-0.38))),
    "боцман": Vector((ship_x + 0.42, ship_y - 0.294, ship_z + 0.7 + sheer(0.42))),
    "юнга": Vector((ship_x - 0.72, ship_y + 0.29, ship_z + 0.7 + sheer(-0.72))),
}
crew_prefixes = (
    "сапог", "ботинок", "бриджи", "манжета", "туловище", "камзол", "кушак",
    "пряжка", "лацкан", "рукав", "плечо", "обшлаг", "кисть", "локоть",
    "шея", "лицо", "волосы", "глаз", "нос", "борода", "шляпа",
    "поле шляпы", "галун", "бандана", "косынка", "труба", "объектив",
)
def is_crew_piece(name):
    return any(name == prefix or name.startswith(prefix + "(") for prefix in crew_prefixes)

def bounds_points(obj):
    try:
        return [obj.matrix_world @ Vector(corner) for corner in obj.bound_box]
    except Exception:
        return [obj.matrix_world.translation.copy()]

def bbox_center(obj):
    pts = bounds_points(obj)
    return sum(pts, Vector()) / len(pts)

def z_extent(objects):
    pts = [p for obj in objects for p in bounds_points(obj)]
    return [min(p.z for p in pts), max(p.z for p in pts)]

crew_groups = defaultdict(list)
crew_part_report = defaultdict(list)
scale_factor = 0.62
for obj in list(scene.objects):
    if obj.get("crew_scale_v2") or not is_crew_piece(obj.name):
        continue
    center = bbox_center(obj)
    sailor_name, anchor = min(
        anchors.items(),
        key=lambda item: (center.x - item[1].x) ** 2 + (center.y - item[1].y) ** 2
    )
    distance = math.hypot(center.x - anchor.x, center.y - anchor.y)
    if distance > 0.78:
        continue
    before = bounds_points(obj)
    transform = Matrix.Translation(anchor) @ Matrix.Scale(scale_factor, 4) @ Matrix.Translation(-anchor)
    obj.matrix_world = transform @ obj.matrix_world
    bpy.context.view_layer.update()
    after = bounds_points(obj)
    crew_part_report[sailor_name].append({
        "name": obj.name,
        "distance": round(distance, 4),
        "center_z": round(center.z, 4),
        "min_z_after": round(min(p.z for p in after), 4),
        "max_z_after": round(max(p.z for p in after), 4),
        "height_before": round(max(p.z for p in before) - min(p.z for p in before), 4),
        "height_after": round(max(p.z for p in after) - min(p.z for p in after), 4),
    })
    obj["crew_scale_v2"] = True
    crew_groups[sailor_name].append(obj)

crew_report = {}
for sailor_name, objects in crew_groups.items():
    crew_report[sailor_name] = {
        "parts": len(objects),
        "height_after": round(z_extent(objects)[1] - z_extent(objects)[0], 4),
        "z_range": [round(v, 4) for v in z_extent(objects)],
        "tallest_parts": sorted(crew_part_report[sailor_name], key=lambda p: p["height_after"], reverse=True)[:6],
        "all_parts": crew_part_report[sailor_name] if sailor_name == "боцман" else [],
    }
if set(crew_groups) != set(anchors):
    raise RuntimeError("Not all five sailors were scaled: " + repr({k: len(v) for k, v in crew_groups.items()}))
if any(len(v) < 12 for v in crew_groups.values()):
    raise RuntimeError("A sailor group is incomplete: " + repr({k: len(v) for k, v in crew_groups.items()}))
if any(not (0.36 < data["height_after"] < 0.56) for data in crew_report.values()):
    raise RuntimeError("Unexpected sailor height after scaling: " + json.dumps(crew_report, ensure_ascii=False))

# --- A tiny working harbour beside the lighthouse. ---
boat = boat_hull(3.55, 0.88, 0.015)
curve("швартов", [(4.02, 0.88, 0.23), (4.12, 1.12, 0.36), (4.18, 1.48, 0.55), (4.18, 1.72, 0.62)], 0.012, rope)

# Stepping stones connect the existing pier to the lighthouse keeper's cottage.
for i in range(7):
    t = i / 6.0
    x = 3.77 + 0.48 * t
    y = 1.67 + 0.23 * t + 0.025 * math.sin(i * 1.7)
    obj = cube("плита", (x, y, 0.755 + 0.008 * math.sin(i)), (0.16, 0.13, 0.045), stone, 0.018)
    obj.rotation_euler.z = 0.12 * math.sin(i * 1.3)

# A drying rack, net, baskets and supplies make the island feel inhabited.
for x in [5.43, 5.78]:
    cylinder("стойка сети", (x, 2.68, 1.04), 0.025, 0.58, wood_dark, 10)
between("перекладина сети", (5.43, 2.68, 1.31), (5.78, 2.68, 1.31), 0.022, wood_light, 10)
for i in range(9):
    x = 5.45 + 0.32 * i / 8.0
    curve("ячейка сети", [(x, 2.675, 0.79), (x, 2.675, 1.29)], 0.0045, rope)
for i in range(8):
    z = 0.81 + 0.46 * i / 7.0
    curve("ячейка сети", [(5.45, 2.675, z), (5.75, 2.675, z)], 0.0045, rope)
for i in range(3):
    x = 5.50 + i * 0.10
    sphere("рыба на сушке", (x, 2.64, 1.06 + 0.025 * (i % 2)), (0.035, 0.018, 0.085), fish_mat, 10, 6)
    cone("хвост", (x, 2.64, 1.15 + 0.025 * (i % 2)), 0.045, 0.004, 0.06, parrot_blue, 8)
cube("ящик", (5.52, 1.98, 0.83), (0.24, 0.20, 0.18), wood, 0.018)
for x in [5.43, 5.61]:
    line_obj = curve("доска ящика", [(x, 1.875, 0.83), (x, 2.085, 0.83)], 0.006, wood_light)
cylinder("бочка", (5.78, 1.88, 0.88), 0.095, 0.24, wood, 14, bevel=0.008)
for z in [0.80, 0.94]:
    torus("обруч", (5.78, 1.88, z), 0.096, 0.009, gold)
# Cottage fittings: chimney, shutters, latch and a little wisp of smoke.
cube("труба дома", (4.17, 2.05, 1.22), (0.10, 0.10, 0.28), stone, 0.012)
cube("козырёк трубы", (4.17, 2.05, 1.37), (0.14, 0.13, 0.035), wood_dark, 0.008)
sphere("дым", (4.16, 2.05, 1.51), (0.045, 0.045, 0.06), smoke_mat, 12, 8)
sphere("дым", (4.20, 2.06, 1.62), (0.052, 0.048, 0.065), smoke_mat, 12, 8)
sphere("дым", (4.12, 2.08, 1.72), (0.038, 0.04, 0.05), smoke_mat, 12, 8)
sphere("ручка двери", (4.40, 1.835, 0.84), (0.018, 0.012, 0.018), gold, 12, 8)
for x in [4.265, 4.435]:
    for z in [0.89, 0.96]:
        cube("ставня", (x, 1.842, z), (0.035, 0.018, 0.10), wood_light, 0.005)
# A low fence follows the outer edge without blocking the lighthouse silhouette.
for x in [5.72, 5.90]:
    cylinder("столбик", (x, 1.66, 0.88), 0.022, 0.22, wood_dark, 10)
curve("перила", [(5.72, 1.66, 0.98), (5.81, 1.66, 0.98), (5.90, 1.66, 0.98)], 0.014, wood_light)

# --- The old ruin island gets a treasure cache and a small campfire. ---
cube("сундук", (-0.78, -4.52, 0.91), (0.31, 0.23, 0.16), wood, 0.025)
sphere("крышка сундука", (-0.78, -4.52, 1.005), (0.16, 0.12, 0.075), wood_light, 16, 10)
for x in [-0.90, -0.78, -0.66]:
    cube("пояс сундука", (x, -4.637, 0.91), (0.018, 0.012, 0.16), gold, 0.004)
cube("замок сундука", (-0.78, -4.646, 0.95), (0.052, 0.018, 0.06), gold, 0.006)
for i in range(7):
    a = i * 2.4
    sphere("монета", (-0.60 + 0.12 * math.cos(a), -4.36 + 0.10 * math.sin(a), 0.84 + 0.015 * (i % 2)),
           (0.035, 0.035, 0.009), gold, 12, 6)
# A small campfire and two cut-log seats on the far side of the ruins.
for i in range(7):
    a = math.tau * i / 7
    sphere("камень очага", (1.04 + 0.18 * math.cos(a), -5.52 + 0.15 * math.sin(a), 0.84),
           (0.055, 0.045, 0.035), stone, 10, 6)
between("полено", (0.96, -5.52, 0.86), (1.15, -5.52, 0.86), 0.026, wood_dark, 10)
between("полено", (1.04, -5.61, 0.86), (1.04, -5.43, 0.86), 0.026, wood_dark, 10)
cone("пламя", (1.04, -5.52, 0.98), 0.075, 0.008, 0.22, fire_mat, 10)
cone("жар", (1.04, -5.52, 0.95), 0.042, 0.004, 0.14, fire_inner, 10)
for x in [0.62, 1.43]:
    cylinder("бревно", (x, -5.52, 0.87), 0.045, 0.24, wood_light, 10, rotation=(0, math.pi / 2, 0))
# A tiny rolled map beside the treasure.
cylinder("свиток", (-1.02, -4.48, 0.86), 0.026, 0.20, sand, 12, rotation=(0, math.pi / 2, 0))
curve("лента свитка", [(-1.12, -4.48, 0.89), (-1.02, -4.48, 0.91), (-0.92, -4.48, 0.89)], 0.006, red)

# Beach details: shells, starfish, grasses and small flowers on both islands.
left_shore = []
for i, a in enumerate([0.2, 0.85, 1.55, 2.25, 3.0, 3.75, 4.55, 5.35]):
    x = 0.32 + 1.37 * math.cos(a)
    y = -4.96 + 0.98 * math.sin(a)
    left_shore.append((x, y))
    shell(x, y, 0.145, 0.8 if i % 2 else 1.0)
starfish(1.45, -5.25, 0.15, 0.8)
starfish(-0.82, -5.18, 0.15, 0.72)
for x, y in [(-0.95, -4.95), (-0.55, -5.62), (0.62, -4.22), (1.25, -5.75), (0.25, -5.82)]:
    grass_tuft(x, y, 0.79, 0.7)
for x, y in [(5.68, 2.45), (4.02, 2.46), (5.34, 1.58), (4.82, 2.95)]:
    grass_tuft(x, y, 0.76, 0.7)
for x, y, z in [(5.64, 2.55, 0.80), (4.02, 2.46, 0.80), (5.33, 1.58, 0.80), (4.78, 2.95, 0.80)]:
    add_flower(x, y, z, 0.75, flower_pink if x > 5 else flower_yellow)

# Tiny water life: two jumping fish, floating markers and lily pads.
fish(1.55, -2.85, 0.27, 0.8, 1.0)
fish(5.92, -2.10, 0.25, 0.72, -1.0)
for x, y in [(0.25, -1.65), (6.15, -0.88), (2.25, 3.15)]:
    sphere("буй", (x, y, 0.19), (0.075, 0.075, 0.07), red, 12, 8)
    sphere("полоса буя", (x, y, 0.23), (0.068, 0.068, 0.025), white, 12, 8)
    cylinder("мачта буя", (x, y, 0.32), 0.009, 0.17, gold, 8)
    cone("флажок буя", (x + 0.04, y, 0.37), 0.035, 0.004, 0.06, red, 3, rotation=(0, math.pi / 2, 0))
for x, y in [(1.72, -4.18), (5.92, 1.95)]:
    sphere("лист кувшинки", (x, y, 0.15), (0.16, 0.12, 0.018), grass, 16, 8)
    sphere("цветок кувшинки", (x + 0.025, y, 0.18), (0.045, 0.045, 0.025), flower_yellow, 12, 8)

# Ship details: visible cannon muzzles, an anchor and a colourful lookout parrot.
for xoff in [-0.78, 0.18, 0.92]:
    x = ship_x + xoff
    y = ship_y - 0.48
    z = ship_z + 0.43 + sheer(xoff)
    torus("порт", (x, y - 0.018, z), 0.061, 0.012, gold, (math.pi / 2, 0, 0), 20)
    sphere("порт", (x, y - 0.022, z), (0.047, 0.018, 0.047), black, 12, 8)
    between("пушка", (x, y - 0.02, z), (x, y - 0.24, z), 0.035, wood_dark, 12)
    torus("дуло", (x, y - 0.24, z), 0.041, 0.008, gold, (math.pi / 2, 0, 0), 16)
# A hanging anchor on the near bow.
anchor_x, anchor_y, anchor_z = ship_x + 1.50, ship_y - 0.63, 0.40
torus("якорь", (anchor_x, anchor_y, anchor_z + 0.16), 0.085, 0.014, gold, (math.pi / 2, 0, 0), 24)
between("якорь", (anchor_x, anchor_y, anchor_z + 0.07), (anchor_x, anchor_y, anchor_z - 0.20), 0.018, gold)
between("якорь", (anchor_x - 0.15, anchor_y, anchor_z - 0.12), (anchor_x + 0.15, anchor_y, anchor_z - 0.12), 0.018, gold)
between("якорь", (anchor_x - 0.15, anchor_y, anchor_z - 0.12), (anchor_x - 0.23, anchor_y, anchor_z - 0.25), 0.025, gold)
between("якорь", (anchor_x + 0.15, anchor_y, anchor_z - 0.12), (anchor_x + 0.23, anchor_y, anchor_z - 0.25), 0.025, gold)
curve("цепь", [(anchor_x, anchor_y, anchor_z + 0.22), (anchor_x - 0.04, anchor_y, 0.77),
               (anchor_x - 0.08, anchor_y, 0.94)], 0.012, rope)
# A small parrot perched on the stern rail.
px, py, pz = 2.67, -1.83, 1.06
sphere("попугай", (px, py, pz + 0.10), (0.085, 0.065, 0.13), parrot_green, 14, 10)
sphere("голова", (px + 0.035, py - 0.01, pz + 0.23), (0.075, 0.065, 0.07), red, 14, 10)
sphere("крыло", (px - 0.04, py - 0.055, pz + 0.11), (0.045, 0.018, 0.09), parrot_blue, 12, 8)
cone("клюв", (px + 0.105, py - 0.04, pz + 0.22), 0.035, 0.004, 0.07, flower_yellow, 8, rotation=(0, math.pi / 2, 0))
sphere("глаз", (px + 0.075, py - 0.068, pz + 0.25), (0.012, 0.009, 0.012), black, 10, 6)
for dx in [-0.035, 0.035]:
    between("лапка", (px + dx, py, pz + 0.02), (px + dx, py - 0.025, pz - 0.025), 0.009, gold, 8)
curve("хвост", [(px - 0.08, py, pz + 0.06), (px - 0.16, py, pz - 0.04), (px - 0.20, py, pz - 0.09)], 0.014, red)

# A very soft lantern ray gives the lighthouse a readable focal point without
# replacing the daylight composition.
lamp = Vector((4.89, 2.28, 1.88))
target = Vector((4.05, -1.35, 0.20))
direction = lamp - target
midpoint = (lamp + target) * 0.5
bpy.ops.mesh.primitive_cone_add(vertices=40, radius1=0.055, radius2=0.38, depth=direction.length, location=midpoint)
beam = bpy.context.object
beam.rotation_mode = "QUATERNION"
beam.rotation_quaternion = direction.to_track_quat("Z", "Y")
beam.data.materials.append(beam_mat)
link_detail(beam, "луч")
for poly in beam.data.polygons:
    poly.use_smooth = True
bpy.ops.object.light_add(type="SPOT", location=lamp)
spot = bpy.context.object
spot.name = unique_name("луч")
spot.data.energy = 42.0
spot.data.color = (1.0, 0.70, 0.36)
spot.data.spot_size = math.radians(34.0)
spot.data.spot_blend = 0.82
spot.data.shadow_soft_size = 0.22
spot.rotation_euler = (target - lamp).to_track_quat("-Z", "Y").to_euler()
link_detail(spot, "луч")

# Preserve the editable viewport grid, object selection outline and camera.
for obj in scene.objects:
    obj.hide_select = False
for collection in bpy.data.collections:
    collection.hide_select = False
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type == "VIEW_3D":
            overlay = area.spaces.active.overlay
            overlay.show_overlays = True
            overlay.show_floor = True
            overlay.show_axis_x = True
            overlay.show_axis_y = True
            overlay.show_ortho_grid = True
            overlay.show_outline_selected = True
            if hasattr(overlay, "show_extras"):
                overlay.show_extras = True
            if hasattr(area.spaces.active, "show_gizmo"):
                area.spaces.active.show_gizmo = True

scene["Enhancement"] = "Mini harbour, rowboat, treasure, campfire, fish, flowers, ship cannons, anchor and parrot"
scene["Crew scale"] = scale_factor
scene.render.resolution_x = 1920
scene.render.resolution_y = 1080
scene.render.resolution_percentage = 100
scene.cycles.samples = max(scene.cycles.samples, 24)
scene.render.filepath = str(ROOT / "Preview.png")

bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND))
bpy.ops.render.render(write_still=True)
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND))

report = {
    "blender_version": bpy.app.version_string,
    "crew_scale_factor": scale_factor,
    "crew": crew_report,
    "crew_parts_scaled": sum(len(v) for v in crew_groups.values()),
    "new_details": len(details.objects),
    "new_collection": detail_collection_name,
    "features": [
        "rowboat with oars and mooring rope",
        "fishing net rack and drying fish",
        "cottage chimney, smoke, shutters and door handle",
        "stone path and low fence",
        "treasure chest, coins and scroll",
        "campfire and log seats",
        "shells, starfish, flowers and grass",
        "jumping fish, buoys and lily pads",
        "ship cannons, anchor and parrot",
        "subtle lighthouse beam and spot light",
    ],
    "total_objects": len(scene.objects),
    "selectable_objects": sum(not obj.hide_select for obj in scene.objects),
    "collections": [collection.name for collection in scene.collection.children],
}
REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
