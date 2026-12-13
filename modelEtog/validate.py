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
        if -7.5 < x < -2.9 and (y - 0.55) ** 2 + (z - 2.54) ** 2 < (2.37 - 1e-5) ** 2:
            contents.add(obj.name)
            assert obj.active_material.name.startswith("Water |"), obj.name
            break
    obj.to_mesh_clear()
assert contents
checks = {}
for prefix in ("кружка", "река", "корабль"):
    obj = next(o for o in scene.objects if o.name.startswith(prefix))
    mesh = bmesh.new()
    mesh.from_mesh(obj.data)
    assert all(e.is_manifold and e.is_contiguous for e in mesh.edges), obj.name
    assert mesh.calc_volume(signed=True) > 0, obj.name
    checks[obj.name] = len(mesh.faces)
    mesh.free()
report = {
    "table_dimensions": [round(d, 3) for d in bpy.data.objects["столешница"].dimensions],
    "mug_dimensions": [round(d, 3) for d in bpy.data.objects["кружка"].dimensions],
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
        "mug": bool(bpy.data.objects.get("кружка")),
        "river": bool(bpy.data.objects.get("река")),
        "waterfall": bool(bpy.data.objects.get("водопад")),
        "ship": bool(bpy.data.objects.get("корабль")),
        "lighthouse": bool(bpy.data.objects.get("маяк")),
        "crew": sum(1 for o in scene.objects if o.name == "туловище" or o.name.startswith("туловище(")),
    },
}
# Inspect the saved geometry, not only the generator settings.
fins = [o for o in scene.objects if o.get("shark_id")]
islets = [o.name for o in scene.objects if o.get("island")]
assert len(fins) == 8 and len(islets) == 2
finger = scene.objects["Указательный палец"]
target = scene.objects[finger["points_at"]]
direction = (finger.matrix_world.to_3x3() @ Vector((0, 0, 1))).normalized()
from mathutils.bvhtree import BVHTree

deps = bpy.context.evaluated_depsgraph_get()
hit = BVHTree.FromObject(target, deps).ray_cast(finger.location, direction)[0]
assert hit is not None, "The pointing ray missed the shark"
heights = []
for idx in range(5):
    zs = [(o.matrix_world @ Vector(v)).z for o in scene.objects if o.get("sailor_id") == idx for v in o.bound_box]
    heights.append(round(max(zs) - min(zs), 4))
assert all(0.33 < h < 0.4 for h in heights), heights
water = BVHTree.FromObject(scene.objects["река"], deps)
for obj in fins:
    bounds = [obj.matrix_world @ Vector(v) for v in obj.bound_box]
    c = sum(bounds, Vector()) / 8
    z = water.ray_cast((c.x, c.y, 1), (0, 0, -1))[0].z
    assert min(v.z for v in bounds) < z < max(v.z for v in bounds)
report["shark_cove"] = {
    "sharks_at_surface": 1,
    "fin_only_sharks": len(fins),
    "additional_islands": len(islets),
    "crew_heights": heights,
    "finger_ray_hits": target.name,
}

viewports = []
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type == "VIEW_3D":
            overlay = area.spaces.active.overlay
            viewports.append(
                {
                    "screen": screen.name,
                    "grid": bool(
                        overlay.show_overlays
                        and overlay.show_floor
                        and overlay.show_axis_x
                        and overlay.show_axis_y
                    ),
                    "selection_outline": bool(overlay.show_overlays and overlay.show_outline_selected),
                }
            )
report["viewports"] = viewports
report["selectable_objects"] = sum(1 for obj in scene.objects if not obj.hide_select)
report["selectable_collections"] = sum(1 for collection in bpy.data.collections if not collection.hide_select)
assert all(report["main_elements"].values()) and report["main_elements"]["crew"] == 5
assert report["selectable_objects"] == len(scene.objects)
assert report["selectable_collections"] == len(bpy.data.collections)
assert viewports and all(v["grid"] and v["selection_outline"] for v in viewports)
(root / "validation.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
