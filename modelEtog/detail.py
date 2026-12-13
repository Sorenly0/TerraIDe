"""Render a second view without changing the saved camera in ModelEtog.blend."""

from pathlib import Path
import bpy
from mathutils import Vector

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root / "ModelEtog.blend"))
scene = bpy.context.scene
camera = scene.camera
target = Vector((3.77, -1.44, 1.82))
camera.location = target + Vector((4.6, -10, 3.0))
camera.rotation_euler = (target - camera.location).to_track_quat("-Z", "Y").to_euler()
camera.data.type = "PERSP"
camera.data.lens = 68
camera.data.dof.use_dof = True
camera.data.dof.focus_distance = (camera.location - target).length
camera.data.dof.aperture_fstop = 1.2
scene.render.resolution_x = 1440
scene.render.resolution_y = 1080
scene.cycles.samples = 10
scene.cycles.max_bounces = 4
scene.render.filepath = "//Ship.png"
bpy.ops.render.render(write_still=True)
