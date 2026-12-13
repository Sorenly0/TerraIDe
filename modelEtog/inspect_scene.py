import bpy
import json
from pathlib import Path
from mathutils import Vector

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root / "ModelEtog.blend"))
scene = bpy.context.scene

def bounds(o):
    pts = [o.matrix_world @ Vector(v) for v in o.bound_box]
    lo = [min(p[i] for p in pts) for i in range(3)]
    hi = [max(p[i] for p in pts) for i in range(3)]
    return lo, hi

def item(o):
    lo, hi = bounds(o)
    c = [(lo[i] + hi[i]) / 2 for i in range(3)]
    dims = [hi[i] - lo[i] for i in range(3)]
    props = {}
    for k in o.keys():
        if k != "_RNA_UI":
            try:
                v = o[k]
                if isinstance(v, (str, int, float, bool)):
                    props[k] = v
            except Exception:
                pass
    mats = [m.name for m in getattr(o.data, "materials", []) if m]
    return {
        "name": o.name,
        "type": o.type,
        "center": [round(v, 4) for v in c],
        "dimensions": [round(v, 4) for v in dims],
        "bounds_min": [round(v, 4) for v in lo],
        "bounds_max": [round(v, 4) for v in hi],
        "rotation": [round(v, 4) for v in o.rotation_euler],
        "materials": mats,
        "props": props,
    }

wanted = ("04 |", "05 |", "07 |", "08 |", "09 |", "10 |", "11 |", "12 |", "13 |", "14 |")
collections = {}
for col in scene.collection.children:
    if col.name.startswith(wanted):
        objs = list(col.objects)
        collections[col.name] = [item(o) for o in objs]

crew = {}
for o in scene.objects:
    if "sailor_id" in o:
        crew.setdefault(str(o["sailor_id"]), []).append(item(o))

heads = []
for o in scene.objects:
    n = o.name.lower()
    if any(k in n for k in ("шляп", "бандана", "косын", "треугол", "шапк", "берет", "голов", "туловище", "моряк", "капитан")):
        heads.append(item(o))

# Broad ship-area inventory, including objects linked to more than one collection.
ship_area = []
for o in scene.objects:
    lo, hi = bounds(o)
    c = [(lo[i] + hi[i]) / 2 for i in range(3)]
    if 1.6 <= c[0] <= 4.5 and -2.3 <= c[1] <= -0.45 and -0.2 <= c[2] <= 4.3:
        ship_area.append(item(o))

# Surface props on islands and the shoreline that may be floating.
island_props = []
for o in scene.objects:
    n = o.name.lower()
    if any(k in n for k in ("сундук", "свиток", "бочка", "лодка", "буй", "ящик", "камень", "скала")):
        island_props.append(item(o))

report = {
    "scene": scene.name,
    "blender": bpy.app.version_string,
    "objects": len(scene.objects),
    "collections": list(collections),
    "collection_objects": collections,
    "crew_by_id": crew,
    "head_and_crew_names": heads,
    "ship_area": ship_area,
    "island_props": island_props,
}
out = root / "scene_inventory.json"
out.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
print("SCENE_INVENTORY_BEGIN")
print(json.dumps({
    "scene": report["scene"],
    "blender": report["blender"],
    "objects": report["objects"],
    "collections": {k: len(v) for k, v in collections.items()},
    "crew_counts": {k: len(v) for k, v in crew.items()},
    "crew_summary": {
        k: [{"name": x["name"], "center": x["center"], "dimensions": x["dimensions"]} for x in v
            if any(t in x["name"].lower() for t in ("туловище", "голова", "шляп", "бандана", "косын", "треугол", "рука", "нога"))]
        for k, v in crew.items()
    },
    "ship_area": ship_area,
    "island_props": island_props,
}, ensure_ascii=False, indent=2))
print("SCENE_INVENTORY_END")
