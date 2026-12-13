import bpy
import math
import json
from pathlib import Path
from mathutils import Vector

ROOT = Path(__file__).resolve().parent
scene = bpy.context.scene
inside = bpy.data.collections.get('02 | Внутренний мир кружки')
ship = bpy.data.collections.get('05 | Пиратский корабль')
cup = bpy.data.collections.get('01 | Керамическая кружка')

# Bring the miniature mountains and castle closer to the mouth so the inner world reads clearly.
if inside:
    for obj in inside.objects:
        obj.location.x += 0.58
        obj.location.z += 0.10

def move_to_collection(obj, collection):
    for old in list(obj.users_collection):
        old.objects.unlink(obj)
    collection.objects.link(obj)
    return obj

stone = bpy.data.materials.get('Stone | старый известняк')
rock = bpy.data.materials.get('Rock | серый камень')
rock_light = bpy.data.materials.get('Rock | светлые грани')
grass = bpy.data.materials.get('Grass | сочная зелень')
snow = bpy.data.materials.get('Snow | вершины')
roof = bpy.data.materials.get('Roof | красная черепица')
window = bpy.data.materials.get('Window | тёмное стекло')

# A foreground island and castle are placed just inside the opening.
bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=2, radius=1, location=(-3.62, 0.22, 1.43))
land = bpy.context.object
land.name = 'Внутри кружки | остров у самого горизонта'
land.scale = (0.48, 0.47, 0.20)
land.data.materials.append(grass)
move_to_collection(land, inside)

for i, (loc, scale) in enumerate([
    ((-3.92, 0.20, 1.78), (0.22, 0.25, 0.42)),
    ((-3.60, 0.42, 1.69), (0.18, 0.20, 0.32)),
    ((-3.38, 0.02, 1.63), (0.15, 0.18, 0.27)),
]):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=2, radius=1, location=loc)
    obj = bpy.context.object
    obj.name = 'Внутри кружки | дальняя горная вершина ' + str(i+1)
    obj.scale = scale
    obj.data.materials.append(rock if i % 2 == 0 else rock_light)
    move_to_collection(obj, inside)
    if i == 0:
        bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=1, radius=1, location=(loc[0], loc[1], loc[2] + 0.27))
        cap = bpy.context.object
        cap.name = 'Внутри кружки | снежная вершина'
        cap.scale = (0.12, 0.14, 0.12)
        cap.data.materials.append(snow)
        move_to_collection(cap, inside)

bpy.ops.mesh.primitive_cube_add(size=1, location=(-3.42, 0.24, 1.54))
platform = bpy.context.object
platform.name = 'Внутри кружки | замковая терраса'
platform.dimensions = (0.48, 0.40, 0.12)
bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
platform.data.materials.append(stone)
bev = platform.modifiers.new('Скругление каменной террасы', 'BEVEL')
bev.width = 0.025
bev.segments = 2
move_to_collection(platform, inside)

for i, (x, y, h) in enumerate([(-3.60, 0.12, 0.42), (-3.39, 0.34, 0.52), (-3.22, 0.16, 0.34)]):
    bpy.ops.mesh.primitive_cylinder_add(vertices=12, radius=0.065, depth=h, location=(x, y, 1.60 + h/2))
    tower = bpy.context.object
    tower.name = 'Внутри кружки | башня замка ' + str(i+1)
    tower.data.materials.append(stone)
    move_to_collection(tower, inside)
    bpy.ops.mesh.primitive_cone_add(vertices=12, radius1=0.10, radius2=0.0, depth=0.16, location=(x, y, 1.60 + h + 0.08))
    cap = bpy.context.object
    cap.name = 'Внутри кружки | крыша башни ' + str(i+1)
    cap.data.materials.append(roof)
    move_to_collection(cap, inside)
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y-0.064, 1.69 + h*0.32))
    win = bpy.context.object
    win.name = 'Внутри кружки | окно замка ' + str(i+1)
    win.dimensions = (0.025, 0.012, 0.065)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    win.data.materials.append(window)
    move_to_collection(win, inside)

# Seat the pirate hull at the waterline.
if ship:
    for obj in ship.objects:
        obj.location.z -= 0.18

# Correct the handle orientation and its two ceramic attachment collars.
handle = bpy.data.objects.get('Большая ручка кружки')
if handle:
    handle.rotation_euler = (0, math.pi/2, 0)
if cup:
    for obj in cup.objects:
        if 'Крепление ручки' in obj.name:
            obj.location.z = 2.10
            obj.rotation_euler = (0, math.pi/2, 0)

# A more frontal angle makes the miniature landscape inside the cup visible.
cam = scene.camera
if cam:
    cam.location = (15.5, -10.5, 12.2)
    cam.rotation_euler = (Vector((0.0, 0.0, 0.95)) - cam.location).to_track_quat('-Z', 'Y').to_euler()
    cam.data.ortho_scale = 18.2

# Remove Blender's unused default collection.
for col in list(bpy.data.collections):
    if col.name == 'Collection' and len(col.objects) == 0 and len(col.children) == 0:
        bpy.data.collections.remove(col)

bpy.context.preferences.filepaths.save_version = 0
scene['Refinement'] = 'Interior world moved into view; castle added; ship seated at waterline; camera and handle refined.'
scene.render.filepath = str(ROOT / 'Preview.png')
blend_path = ROOT / 'ModelEtog.blend'
bpy.ops.wm.save_as_mainfile(filepath=str(blend_path))
bpy.ops.render.render(write_still=True)
bpy.ops.wm.save_as_mainfile(filepath=str(blend_path))

report = {
    'project': scene.name,
    'blender_version': bpy.app.version_string,
    'objects': len(scene.objects),
    'mesh_objects': sum(1 for o in scene.objects if o.type == 'MESH'),
    'curve_objects': sum(1 for o in scene.objects if o.type == 'CURVE'),
    'collections': [c.name for c in scene.collection.children],
    'camera': scene.camera.name if scene.camera else None,
    'render_resolution': [scene.render.resolution_x, scene.render.resolution_y],
    'render_engine': scene.render.engine,
    'main_elements': {
        'mug': bool(bpy.data.objects.get('Кружка | полая керамика с толщиной стенок')),
        'interior_world': sum(1 for o in inside.objects if 'Внутри кружки' in o.name) if inside else 0,
        'river': bool(bpy.data.objects.get('Река | извилистая бирюзовая поверхность')),
        'waterfall': bool(bpy.data.objects.get('Водопад | поток из кружки')),
        'ship': bool(bpy.data.objects.get('Корабль | цельный скульптурный корпус')),
        'lighthouse': bool(bpy.data.objects.get('Маяк | каменная башня')),
        'crew': sum(1 for o in scene.objects if o.name.endswith('| туловище')),
    },
}
(ROOT / 'validation.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps(report, ensure_ascii=False, indent=2))
