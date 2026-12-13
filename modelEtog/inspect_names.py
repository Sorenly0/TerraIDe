import bpy, json
from pathlib import Path
root = Path(__file__).resolve().parent
data = {
    "blend": bpy.data.filepath,
    "objects": [
        {
            "name": obj.name,
            "type": obj.type,
            "data": obj.data.name if obj.data else None,
            "collections": [c.name for c in obj.users_collection],
            "hide_viewport": obj.hide_viewport,
            "hide_select": obj.hide_select,
            "hide_render": obj.hide_render,
        }
        for obj in sorted(bpy.data.objects, key=lambda x: (x.type, x.name.casefold()))
    ],
    "collections": [
        {"name": c.name, "hide_viewport": c.hide_viewport, "hide_select": c.hide_select}
        for c in bpy.data.collections
    ],
    "viewports": [],
    "workspace_tools": []
}
for workspace in bpy.data.workspaces:
    for mode in ("OBJECT", "EDIT_MESH", "SCULPT"):
        try:
            tool = workspace.tools.from_space_view3d_mode(mode, create=True)
            if tool and mode == "OBJECT" and hasattr(tool, "setup"):
                try:
                    tool.setup("builtin.select_box")
                except Exception as setup_error:
                    data["workspace_tools"].append({"workspace": workspace.name, "mode": mode, "setup_error": str(setup_error)})
            data["workspace_tools"].append({
                "workspace": workspace.name,
                "mode": mode,
                "tool": tool.idname if tool else None
            })
        except Exception as exc:
            data["workspace_tools"].append({
                "workspace": workspace.name,
                "mode": mode,
                "error": str(exc)
            })
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type == "VIEW_3D":
            space = area.spaces.active
            overlay = space.overlay
            data["viewports"].append({
                "screen": screen.name,
                "show_overlays": overlay.show_overlays,
                "show_floor": overlay.show_floor,
                "show_axis_x": overlay.show_axis_x,
                "show_axis_y": overlay.show_axis_y,
                "show_outline_selected": overlay.show_outline_selected,
                "show_ortho_grid": overlay.show_ortho_grid,
            })
(root / "object_inventory.json").write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding="utf-8")
print("objects", len(data["objects"]), "viewports", len(data["viewports"]), "tools", len(data["workspace_tools"]))
