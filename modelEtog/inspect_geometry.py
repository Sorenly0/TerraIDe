import bpy, json
from pathlib import Path
from mathutils import Vector

root = Path(__file__).resolve().parents[1]
wanted = ("ножка", "опора", "столешница", "река", "водопад", "вода", "брызги", "пена", "волна", "прибой", "поток", "берег")
rows = []
for obj in bpy.data.objects:
    if not any(obj.name == p or obj.name.startswith(p + "(") for p in wanted):
        continue
    bpy.context.view_layer.update()
    corners = [obj.matrix_world @ Vector(c) for c in obj.bound_box]
    bbox = {
        "min": [min(v[i] for v in corners) for i in range(3)],
        "max": [max(v[i] for v in corners) for i in range(3)]
    }
    row = {
        "name": obj.name,
        "type": obj.type,
        "location": list(obj.location),
        "dimensions": list(obj.dimensions),
        "scale": list(obj.scale),
        "rotation": list(obj.rotation_euler),
        "bbox": bbox,
        "vertices": len(obj.data.vertices) if obj.type == "MESH" else None,
        "polygons": len(obj.data.polygons) if obj.type == "MESH" else None,
        "mods": [{"name":m.name,"type":m.type,"show_viewport":m.show_viewport,"show_render":m.show_render} for m in obj.modifiers],
        "materials": [m.name if m else None for m in obj.data.materials] if hasattr(obj.data,"materials") else [],
        "collection": [c.name for c in obj.users_collection],
        "hide_select": obj.hide_select,
    }
    rows.append(row)
data = {"blend":bpy.data.filepath, "object_count":len(bpy.data.objects), "objects":sorted(rows,key=lambda x:x["name"])}
out = root / "modelEtog" / "geometry_inspection.json"
out.write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding="utf-8")
print(json.dumps(data,ensure_ascii=False,indent=2))
