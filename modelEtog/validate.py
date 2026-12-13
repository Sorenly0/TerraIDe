import bpy
import bmesh
import json
from pathlib import Path

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root/'ModelEtog.blend'))
scene = bpy.context.scene
inside = bpy.data.collections['02 | Внутренний мир кружки']
checks = {}
for prefix in ('Кружка | полая','Река | извилистая','Корабль | цельный'):
    obj = next(o for o in scene.objects if o.name.startswith(prefix))
    mesh = bmesh.new()
    mesh.from_mesh(obj.data)
    assert all(e.is_manifold and e.is_contiguous for e in mesh.edges), obj.name
    assert mesh.calc_volume(signed=True)>0, obj.name
    checks[obj.name] = len(mesh.faces)
    mesh.free()
report = {
    'closed_mesh_faces': checks,
    'mesh_faces': sum(len(o.data.polygons) for o in scene.objects if o.type == 'MESH'),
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
assert all(report['main_elements'].values()) and report['main_elements']['crew']==5
(root / 'validation.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
print(json.dumps(report, ensure_ascii=False, indent=2))
