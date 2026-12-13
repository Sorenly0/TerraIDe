"""Render additional angles from the saved Blender scene without overwriting its camera."""

from pathlib import Path
import bpy
from mathutils import Vector

root = Path(__file__).resolve().parent
bpy.ops.wm.open_mainfile(filepath=str(root / "ModelEtog.blend"))
scene = bpy.context.scene
scene.render.resolution_percentage = 100
scene.cycles.samples = 8
scene.cycles.max_bounces = 4
scene.cycles.use_denoising = True
camera = scene.camera
camera.data.dof.use_dof = False


def render(file, size, target, position, lens):
    scene.render.resolution_x, scene.render.resolution_y = size
    camera.location = position
    camera.rotation_euler = (Vector(target) - camera.location).to_track_quat("-Z", "Y").to_euler()
    camera.data.lens = lens
    scene.render.filepath = str(root / (file + ".png"))
    bpy.ops.render.render(write_still=True)


render("Kraken", (1120, 924), (-3.5, 0.25, 2.2), (4, -4.15, 3.4), 48)
render("Helm", (1080, 720), (2.8, -1.46, 1.19), (5.25, -4.74, 2.64), 71)
render("Lookout", (640, 704), (3.69, -1.44, 3.2), (4.11, -4.1, 3.73), 79)
render("Table", (1080, 684), (3, -2, -6.3), (33, -42, 19), 29)
