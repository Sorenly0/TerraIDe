import bpy
import bmesh
from mathutils import Vector
import json
from pathlib import Path

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root / "ModelEtog.blend"))
scene = bpy.context.scene
assert "02 | Внутренний мир кружки" not in bpy.data.collections
from mathutils.bvhtree import BVHTree

# Check the actual vertices in world coordinates, including bevelled suckers.
kraken = bpy.data.collections["12 | Красный кракен"]
arms = [o for o in kraken.objects if o.get("arm")]
assert len(arms) == 8
max_radius = 0
front = -10
for obj in kraken.objects:
    if obj.type not in {"MESH", "CURVE"}:
        continue
    mesh = obj.to_mesh()
    for v in mesh.vertices:
        x, y, z = obj.matrix_world @ v.co
        max_radius = max(max_radius, ((y - 0.55) ** 2 + (z - 2.54) ** 2) ** 0.5)
        front = max(front, x)
    obj.to_mesh_clear()
assert max_radius < 2.37 and front < -2.9, (max_radius, front)
deps = bpy.context.evaluated_depsgraph_get()


def tree(name):
    ob = scene.objects[name]
    assert ob.matrix_world.is_identity
    return BVHTree.FromObject(ob, deps)


porcelain = tree("кружка")
assert not porcelain.overlap(tree("водопад"))
assert not porcelain.overlap(tree("река"))
surface = scene.objects["столешница"]
top = max((surface.matrix_world @ Vector(c)).z for c in surface.bound_box)
river = scene.objects["река"]
bottom = [p.co.z for p in river.data.vertices if p.index % 320 > 160]
assert top - 0.001 < min(bottom) <= max(bottom) <= top
assert not any(o.name.startswith("рябь") for o in scene.objects)
assert len([o for o in scene.objects if o.name.startswith("Ступень трапа")]) == 8
assert scene.objects["штурвал"].location.z > 1.245
bird = [o for o in scene.objects if o.get("perched")]
assert len(bird) == 8, [o.name for o in bird]
assert (scene.objects["попугай"].location - scene.objects["плечо(2)"].location).length < 0.09
contents = {"водопад", "красный кракен"}
checks = {}
for prefix in ("кружка", "река", "корабль", "водопад"):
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


deps = bpy.context.evaluated_depsgraph_get()
hit = BVHTree.FromObject(target, deps).ray_cast(finger.location, direction)[0]
assert hit is not None, "The pointing ray missed the shark"
heights = []
for idx in range(6):
    zs = [
        (o.matrix_world @ Vector(v)).z for o in scene.objects if o.get("sailor_id") == idx for v in o.bound_box
    ]
    heights.append(round(max(zs) - min(zs), 4))
assert all(0.33 < h < 0.42 for h in heights), heights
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

pointer = scene.objects["Палец дозорного"]
aim = (pointer.matrix_world.to_3x3() @ Vector((0, 0, 1))).normalized()
assert tree(pointer["points_at"]).ray_cast(pointer.location, aim)[0] is not None
report["update"] = {
    "kraken_arms": len(arms),
    "kraken_radial_clearance": round(2.37 - max_radius, 4),
    "kraken_lip_clearance": round(-2.81 - front, 4),
    "water_max_depth": round(max(v.co.z for v in river.data.vertices) - top, 4),
    "water_base": round(max(bottom), 5),
    "table_top": round(top, 5),
    "leg_dimensions": [round(d, 3) for d in scene.objects["ножка"].dimensions],
    "parrot_height": round(scene.objects["попугай"].dimensions.z, 4),
    "stairs": 8,
    "lookout_target": pointer["points_at"],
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
assert all(report["main_elements"].values()) and report["main_elements"]["crew"] == 6
assert report["selectable_objects"] == len(scene.objects)
assert report["selectable_collections"] == len(bpy.data.collections)
assert viewports and all(v["grid"] and v["selection_outline"] for v in viewports)
(root / "validation.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))
