import bpy
from pathlib import Path

ROOT = Path(__file__).resolve().parent
BLEND = ROOT / "ModelEtog.blend"
bpy.ops.wm.open_mainfile(filepath=str(BLEND))
scene = bpy.context.scene
scene.render.resolution_x = 1920
scene.render.resolution_y = 1080
scene.render.resolution_percentage = 100
scene.cycles.samples = 12
scene.cycles.max_bounces = 4
scene.cycles.use_denoising = True
scene.render.filepath = str(ROOT / "Preview.png")
bpy.ops.render.render(write_still=True)
