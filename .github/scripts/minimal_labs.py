import bpy, json
from pathlib import Path
s=bpy.context.scene
terrain=s.objects['Low Poly'];grass=s.objects['Участок травы'];chain=s.objects['Цепь'];land=s.objects['Ландшафт']
bpy.context.view_layer.update()
def descendants(o):
 return [x for c in o.children for x in descendants(c)+[c]]
def signature(o):
 return {'matrix':[list(row) for row in o.matrix_world],'type':o.type,'mesh':[len(o.data.vertices),len(o.data.polygons)] if o.type=='MESH' else None,'mods':[(m.name,m.type) for m in o.modifiers]}
def meshinfo(o):
 ev=o.evaluated_get(bpy.context.evaluated_depsgraph_get());me=ev.to_mesh()
 try:return {'vertices':len(me.vertices),'faces':len(me.polygons),'quads':sum(len(p.vertices)==4 for p in me.polygons),'flat':all(not p.use_smooth for p in me.polygons),'attributes':[a.name for a in me.attributes]}
 finally:ev.to_mesh_clear()
def instances():
 bpy.context.view_layer.update()
 return sum(1 for i in bpy.context.evaluated_depsgraph_get().object_instances if i.is_instance and i.parent and i.parent.original==grass)
def weights():
 idx=grass.vertex_groups['GrassMask'].index
 return tuple(next((g.weight for g in v.groups if g.group==idx),0) for v in grass.data.vertices)
# Remove decorative scenery, keep only the required hill surface and its original modifiers.
remove=descendants(terrain)
allowed=('Грунт','Озеро','Деревья','Камни','Ствол','Крона','Камень','Дерево')
assert all(o.name.startswith(allowed) for o in remove),[o.name for o in remove if not o.name.startswith(allowed)]
names=[o.name for o in remove]
preserve={o.name:signature(o) for o in s.objects if o not in remove}
terrain_before=meshinfo(terrain);grass_before=instances();weights_before=weights();chain_before=meshinfo(chain);land_before=meshinfo(land)
assert grass_before>100 and terrain_before['faces']==441 and terrain_before['flat']
ci=next(n for m in grass.modifiers if m.type=='NODES' for n in m.node_group.nodes if n.bl_idname=='GeometryNodeCollectionInfo')
source=ci.inputs['Collection'].default_value
variants=sorted(source.all_objects,key=lambda o:o.name);assert len(variants)==3
# Subtle variation only on the three grass blade materials, never on shared old models.
colors=[(.075,.24,.035),(.15,.32,.055),(.25,.40,.085)]
for o,color in zip(variants,colors):
 for i,m in enumerate(list(o.data.materials)):
  if not m:continue
  if any(other not in variants and other.type=='MESH' and m in list(other.data.materials) for other in s.objects):
   m=m.copy();o.data.materials[i]=m
  m.diffuse_color=(*color,1);m.use_nodes=True
  nt=m.node_tree;p=next(n for n in nt.nodes if n.type=='BSDF_PRINCIPLED')
  for n in list(nt.nodes):
   if n.name in ('Оттенок травы','Неоднородность травы'):nt.nodes.remove(n)
  noise=nt.nodes.new('ShaderNodeTexNoise');noise.name='Неоднородность травы';noise.label='Неоднородность травы';noise.location=(p.location.x-560,p.location.y+40);noise.inputs['Scale'].default_value=5;noise.inputs['Detail'].default_value=2
  ramp=nt.nodes.new('ShaderNodeValToRGB');ramp.name='Оттенок травы';ramp.label='Оттенок травы';ramp.location=(p.location.x-310,p.location.y+40)
  ramp.color_ramp.elements[0].position=.12;ramp.color_ramp.elements[0].color=(*(v*.80 for v in color),1)
  ramp.color_ramp.elements[1].position=.88;ramp.color_ramp.elements[1].color=(*(v*1.12 for v in color),1)
  nt.links.new(noise.outputs['Fac'],ramp.inputs['Fac']);nt.links.new(ramp.outputs['Color'],p.inputs['Base Color'])
  p.inputs['Roughness'].default_value=.72
 o.hide_set(True);o.hide_render=True
for o in remove:bpy.data.objects.remove(o,do_unlink=True)
bpy.context.view_layer.update()
assert all(signature(s.objects[n])==sig for n,sig in preserve.items())
assert meshinfo(terrain)==terrain_before
assert meshinfo(chain)==chain_before and meshinfo(land)==land_before
assert instances()==grass_before and weights()==weights_before
assert len(source.all_objects)==3 and all(o.hide_get() and o.hide_render for o in source.all_objects)
assert any(m.type=='DECIMATE' for m in terrain.modifiers)
assert all(any(m.type=='NODES' for m in o.modifiers) for o in (grass,chain,land))
report={'removed':names,'removed_count':len(names),'terrain':terrain_before,'grass_instances':grass_before,'grass_weights_unchanged':True,'chain':chain_before,'landscape':land_before,'preserved_objects':len(preserve),'grass_materials':[m.name for o in variants for m in o.data.materials if m]}
s['Minimal lab verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
print('MINIMAL',json.dumps(report,ensure_ascii=False),flush=True)
