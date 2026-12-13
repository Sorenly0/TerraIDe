import bpy
import bmesh
from mathutils import Vector
import json
from pathlib import Path

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root / "ModelEtog.blend"))
scene = bpy.context.scene
assert "02 | Внутренний мир кружки" not in bpy.data.collections
# Check the cavity independently of object names. Use the inner cylinder
# up to the lip and omit its rounded fillets.
contents = set()
for obj in scene.objects:
    if obj.type not in {"MESH", "CURVE", "FONT"}:
        continue
    world = obj.matrix_world
    if min((world @ Vector(p)).x for p in obj.bound_box) >= -2.9:
        continue
    mesh = obj.to_mesh()
    for v in mesh.vertices:
        x, y, z = world @ v.co
        if -7.5 < x < -2.9 and (y - 0.55) ** 2 + (z - 2.54) ** 2 < (2.37 - 1e-5)**2:
            contents.add(obj.name)
            assert obj.active_material.name.startswith("Water |"), obj.name
            break
    obj.to_mesh_clear()
assert contents
checks = {}
for prefix in ("Кружка | полая", "Река | извилистая", "Корабль | цельный"):
    obj = next(o for o in scene.objects if o.name.startswith(prefix))
    mesh = bmesh.new()
    mesh.from_mesh(obj.data)
    assert all(e.is_manifold and e.is_contiguous for e in mesh.edges), obj.name
    assert mesh.calc_volume(signed=True) > 0, obj.name
    checks[obj.name] = len(mesh.faces)
    mesh.free()
report = {
    "table_dimensions": [round(d, 3) for d in bpy.data.objects["Столешница | массив ореха"].dimensions],
    "mug_dimensions": [
        round(d, 3) for d in bpy.data.objects["Кружка | полая керамика с толщиной стенок"].dimensions
    ],
    "mug_contents": sorted(contents),
    "closed_mesh_faces": checks,
    "mesh_faces": sum(len(o.data.polygons) for o in scene.objects if o.type == "MESH"),
    "project": scene.name,
    "blender_version": bpy.app.version_string,
    "objects": len(scene.objects),
    "mesh_objects": sum(1 for o in scene.objects if o.type == "MESH"),
    "curve_objects": sum(1 for o in scene.objects if o.type == "CURVE"),
    "collections": [c.name for c in scene.collection.children],
    "camera": scene.camera.name if scene.camera else None,
    "render_resolution": [scene.render.resolution_x, scene.render.resolution_y],
    "render_engine": scene.render.engine,
    "main_elements": {
        "mug": bool(bpy.data.objects.get("Кружка | полая керамика с толщиной стенок")),
        "river": bool(bpy.data.objects.get("Река | извилистая бирюзовая поверхность")),
        "waterfall": bool(bpy.data.objects.get("Водопад | поток из кружки")),
        "ship": bool(bpy.data.objects.get("Корабль | цельный скульптурный корпус")),
        "lighthouse": bool(bpy.data.objects.get("Маяк | каменная башня")),
        "crew": sum(1 for o in scene.objects if o.name.endswith("| туловище")),
    },
}
assert all(report["main_elements"].values()) and report["main_elements"]["crew"] == 5
(root / "validation.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
