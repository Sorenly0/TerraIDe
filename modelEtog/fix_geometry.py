import bpy
import json
import math
from pathlib import Path
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[1]
BLEND = ROOT / "modelEtog" / "ModelEtog.blend"
REPORT = ROOT / "modelEtog" / "geometry_fix_report.json"

scene = bpy.context.scene
bpy.context.view_layer.update()

def named(prefix):
    return [
        obj for obj in bpy.data.objects
        if obj.name == prefix or obj.name.startswith(prefix + "(")
    ]

def mesh_scale_about(obj, factors, anchor_z=None):
    mesh = obj.data
    xs = [v.co.x for v in mesh.vertices]
    ys = [v.co.y for v in mesh.vertices]
    cx = (min(xs) + max(xs)) * 0.5
    cy = (min(ys) + max(ys)) * 0.5
    top = max(v.co.z for v in mesh.vertices) if anchor_z is None else anchor_z
    fx, fy, fz = factors
    for v in mesh.vertices:
        v.co.x = cx + (v.co.x - cx) * fx
        v.co.y = cy + (v.co.y - cy) * fy
        v.co.z = top + (v.co.z - top) * fz
    mesh.update()

def world_bounds(obj):
    bpy.context.view_layer.update()
    points = [obj.matrix_world @ Vector(c) for c in obj.bound_box]
    return (
        [min(p[i] for p in points) for i in range(3)],
        [max(p[i] for p in points) for i in range(3)],
    )

def smoothstep(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3.0 - 2.0 * t)

# --- Table: larger, longer legs with matching feet and lower cross rails. ---
legs = named("ножка")
feet = [o for o in named("опора") if o.location.z < -1.0]
rails = named("царга")
assert len(legs) == 4, "Expected four table legs, found %d" % len(legs)
assert len(feet) == 4, "Expected four table feet, found %d" % len(feet)
assert len(rails) == 4, "Expected four table rails, found %d" % len(rails)

for leg in legs:
    if not leg.get("table_proportion_fix_v1"):
        mesh_scale_about(leg, (1.60, 1.60, 1.50))
        for mod in leg.modifiers:
            if mod.type == "BEVEL":
                mod.width = max(mod.width, 0.095)
        leg["table_proportion_fix_v1"] = True

bpy.context.view_layer.update()

for foot in feet:
    if not foot.get("table_proportion_fix_v1"):
        nearest = min(
            legs,
            key=lambda leg: (leg.location.x - foot.location.x) ** 2
                            + (leg.location.y - foot.location.y) ** 2
        )
        mesh_scale_about(foot, (1.50, 1.50, 1.25))
        leg_min, _ = world_bounds(nearest)
        foot.location.z = leg_min[2] + 0.08
        for mod in foot.modifiers:
            if mod.type == "BEVEL":
                mod.width = max(mod.width, 0.06)
        foot["table_proportion_fix_v1"] = True

for rail in rails:
    if not rail.get("table_proportion_fix_v1"):
        dims = rail.dimensions.copy()
        if dims.x >= dims.y:
            mesh_scale_about(rail, (1.0, 1.22, 1.20), anchor_z=0.0)
        else:
            mesh_scale_about(rail, (1.22, 1.0, 1.20), anchor_z=0.0)
        rail.location.z -= 0.30
        rail["table_proportion_fix_v1"] = True

# --- Water: remove coplanar contact with the tabletop and reconnect the fall. ---
def old_surface(x, y):
    wave = (
        0.027 * math.sin(4.8 * x + 3.0 * y + 0.58 * math.cos(6.0 * y)) * math.cos(3.0 * y - 2.0 * x)
        + 0.017 * math.sin(12.0 * x + 7.0 * y)
        + 0.009 * math.cos(24.0 * y - 3.0 * x + math.sin(5.0 * x))
    )
    return 0.14 + wave + 0.045 * math.exp(-((x - 3.83) ** 2 + (y + 1.44) ** 2) * 0.55)

def new_surface(x, y):
    # A shallow, gently undulating layer with a small air gap above the wood.
    return 0.008 + 0.62 * (old_surface(x, y) + 0.01)

def flow_values(x, y):
    k = max(0.0, min(1.0, (x + 3.17) / 1.55))
    sm = smoothstep(k)
    width = 1.78 + 0.12 * k + 0.022 * math.sin(6.0 * x)
    center_y = 0.55 - 0.29 * k
    u = max(-1.2, min(1.2, (y - center_y) / width))
    ripple = (
        0.04 * math.sin(14.0 * u + 2.0 * x)
        + 0.028 * math.cos(31.0 * u + 2.0 * x)
        + 0.022 * math.sin(7.0 * x + 5.0 * u)
    )
    old_base = 0.896 - 0.79 * sm
    old_z = old_base + ripple
    blend = smoothstep((k - 0.56) / 0.44)
    target = new_surface(x, y) + 0.012
    base = old_base * (1.0 - blend) + target * blend
    z = base + ripple * (0.32 * (1.0 - blend))
    return old_z, z, k, width, center_y

def set_world_z(obj, vertex, z):
    inv = obj.matrix_world.inverted()
    world = obj.matrix_world @ vertex.co
    vertex.co = inv @ Vector((world.x, world.y, z))

river = bpy.data.objects.get("река")
fall = bpy.data.objects.get("водопад")
assert river and fall, "River or waterfall object is missing"

if not river.get("water_contact_fix_v1"):
    inv = river.matrix_world.inverted()
    for vert in river.data.vertices:
        world = river.matrix_world @ vert.co
        top_old = old_surface(world.x, world.y)
        q = max(0.0, min(1.0, (world.z + 0.01) / (top_old + 0.01)))
        z_new = 0.006 + q * (new_surface(world.x, world.y) - 0.006)
        vert.co = inv @ Vector((world.x, world.y, z_new))
    river.data.update()
    for poly in river.data.polygons:
        poly.use_smooth = True
    river["water_contact_fix_v1"] = True

if not fall.get("water_contact_fix_v1"):
    inv = fall.matrix_world.inverted()
    for vert in fall.data.vertices:
        world = fall.matrix_world @ vert.co
        _, z_new, _, _, _ = flow_values(world.x, world.y)
        vert.co = inv @ Vector((world.x, world.y, z_new))
    fall.data.update()
    for poly in fall.data.polygons:
        poly.use_smooth = True
    for mod in fall.modifiers:
        if mod.type == "SOLIDIFY":
            mod.thickness = 0.04
            mod.offset = 0.0
            mod.use_even_offset = True
            mod.use_quality_normals = True
    fall["water_contact_fix_v1"] = True

# The two narrow waterfall-edge sheets are rebuilt to follow the revised fall
# and terminate just above the tabletop rather than passing through it.
banks = [o for o in named("вода") if o.type == "MESH" and len(o.data.vertices) == 1057]
assert len(banks) == 2, "Expected two waterfall edge sheets, found %d" % len(banks)
for bank in banks:
    if bank.get("water_contact_fix_v1"):
        continue
    side = -1.0 if sum(v.co.y for v in bank.data.vertices) / len(bank.data.vertices) < 0.55 else 1.0
    inv = bank.matrix_world.inverted()
    for i in range(151):
        t = i / 150.0
        x_nom = -7.58 + 6.06 * t
        k = max(0.0, min(1.0, (x_nom + 3.17) / 1.55))
        width = 1.78 + 0.12 * k + 0.022 * math.sin(6.0 * x_nom)
        center_y = 0.55 - 0.29 * k
        edge_y = center_y + side * width
        _, edge_z, _, _, _ = flow_values(x_nom, edge_y)
        for j in range(7):
            vert = bank.data.vertices[i * 7 + j]
            world = bank.matrix_world @ vert.co
            v = j / 6.0
            bottom_old = (0.17 + (world.y - 0.55) ** 2 * 0.17) * max(0.0, min(1.0, (-2.78 - x_nom) * 14.0))
            bottom = max(0.006, bottom_old) if x_nom < -2.78 else 0.006
            z_new = edge_z * (1.0 - v) + bottom * v
            vert.co = inv @ Vector((world.x, world.y, z_new))
    bank.data.update()
    for poly in bank.data.polygons:
        poly.use_smooth = True
    bank["water_contact_fix_v1"] = True

# Foam strands now sit on the revised water surface. Keep the natural curves,
# but remove their old vertical mismatch with the waterfall/river mesh.
foam_curves = named("пена")
for obj in foam_curves:
    if obj.type != "CURVE" or obj.get("water_contact_fix_v1"):
        continue
    inv = obj.matrix_world.inverted()
    for spline in obj.data.splines:
        if spline.type == "POLY":
            for point in spline.points:
                world = obj.matrix_world @ Vector(point.co[:3])
                z = flow_values(world.x, world.y)[1] + 0.010 if world.x < -1.35 else new_surface(world.x, world.y) + 0.009
                local = inv @ Vector((world.x, world.y, z))
                point.co = (local.x, local.y, local.z, 1.0)
        elif spline.type == "BEZIER":
            for point in spline.bezier_points:
                world = obj.matrix_world @ point.co
                z = flow_values(world.x, world.y)[1] + 0.010 if world.x < -1.35 else new_surface(world.x, world.y) + 0.009
                local = inv @ Vector((world.x, world.y, z))
                delta = local - point.co
                point.co = local
                point.handle_left += delta
                point.handle_right += delta
    obj.data.update_tag()
    obj["water_contact_fix_v1"] = True

# Droplets are anchored to the fall; ship wake foam is anchored to the river.
for prefix in ("брызги", "волна"):
    for obj in named(prefix):
        if obj.type != "MESH" or obj.get("water_contact_fix_v1"):
            continue
        world = obj.matrix_world.translation
        radius_z = max(0.004, obj.dimensions.z * 0.5)
        if prefix == "брызги":
            old_z, target_z, _, _, _ = flow_values(world.x, world.y)
            extra = max(0.0, world.z - old_z)
            z_new = target_z + radius_z * 0.34 + min(extra * 0.25, 0.055)
        else:
            z_new = new_surface(world.x, world.y) + radius_z * 0.22
        obj.location.z += z_new - world.z
        obj["water_contact_fix_v1"] = True

bpy.context.view_layer.update()

# Keep the editing-friendly viewport setup intact.
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type == "VIEW_3D":
            overlay = area.spaces.active.overlay
            overlay.show_overlays = True
            overlay.show_floor = True
            overlay.show_axis_x = True
            overlay.show_axis_y = True
            overlay.show_outline_selected = True

# Validate proportions and contact heights before saving.
leg_report = []
for leg in legs:
    low, high = world_bounds(leg)
    leg_report.append({
        "name": leg.name,
        "dimensions": [round(v, 4) for v in leg.dimensions],
        "bottom": round(low[2], 4),
        "top": round(high[2], 4),
    })
    assert leg.dimensions.x >= 0.65 and leg.dimensions.y >= 0.65 and leg.dimensions.z >= 2.45

foot_report = []
for foot in feet:
    foot_report.append({"name": foot.name, "dimensions": [round(v, 4) for v in foot.dimensions], "z": round(foot.location.z, 4)})
    assert foot.dimensions.x >= 0.80 and foot.dimensions.y >= 0.80

river_z = [v.co.z for v in river.data.vertices]
assert min(river_z) >= 0.005
assert max(river_z) < 0.18
solidify = next((m for m in fall.modifiers if m.type == "SOLIDIFY"), None)
assert solidify and solidify.thickness <= 0.045 and abs(solidify.offset) < 1e-6
assert all(min(v.co.z for v in bank.data.vertices) >= 0.005 for bank in banks)

report = {
    "blender_version": bpy.app.version_string,
    "objects": len(scene.objects),
    "table_legs": leg_report,
    "table_feet": foot_report,
    "cross_rails": [{"name":o.name,"z":round(o.location.z,4),"dimensions":[round(v,4) for v in o.dimensions]} for o in rails],
    "river_surface_z": [round(min(river_z),4), round(max(river_z),4)],
    "waterfall_solidify": {"thickness": round(solidify.thickness,4), "offset": round(solidify.offset,4)},
    "waterfall_edge_sheets": len(banks),
    "foam_curves_adjusted": len(foam_curves),
    "splash_droplets_adjusted": len(named("брызги")),
    "wake_foam_adjusted": len(named("волна")),
    "viewport_overlays_restored": sum(1 for screen in bpy.data.screens for area in screen.areas if area.type == "VIEW_3D"),
}
REPORT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

scene.render.filepath = str(ROOT / "modelEtog" / "Preview.png")
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND))
bpy.ops.render.render(write_still=True)
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND))
print(json.dumps(report, ensure_ascii=False, indent=2))
