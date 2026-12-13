"""Side view of the warning gesture. The original camera remains in the saved file."""

from pathlib import Path
import bpy
from mathutils import Vector
import os

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root / "ModelEtog.blend"))
scene = bpy.context.scene
camera = scene.camera
target = Vector((3.79, -2.79, 0.75))
camera.location = target + Vector((5.76, -4.95, 1.46))
camera.rotation_euler = (target - camera.location).to_track_quat("-Z", "Y").to_euler()
camera.data.lens = 79
camera.data.dof.use_dof = True
camera.data.dof.focus_distance = (camera.location - target).length
camera.data.dof.aperture_fstop = 1.8
scene.render.resolution_x = 1600
scene.render.resolution_y = 900
scene.cycles.samples = 10
scene.cycles.max_bounces = 4
scene.render.filepath = "//Encounter.png"
if os.getenv("COVE_DRAFT"):
    scene.render.resolution_percentage = 54
    scene.cycles.samples = 3
    scene.render.filepath = os.environ["COVE_DRAFT"]
bpy.ops.render.render(write_still=True)
