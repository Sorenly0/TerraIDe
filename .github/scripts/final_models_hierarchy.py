import bpy, math, json
from pathlib import Path
from mathutils import Vector
s=bpy.context.scene
if bpy.context.object and bpy.context.object.mode!='OBJECT':bpy.ops.object.mode_set(mode='OBJECT')
bpy.context.view_layer.update()
def find(*prefixes):
 for p in prefixes:
  for o in s.objects:
   if o.name==p or o.name.startswith(p):return o
 raise RuntimeError('Missing: '+str(prefixes))
terrain=find('Terrain |','Low Poly')
grass=find('Grass_BasePlane','Участок травы')
chain=find('Chain |','Цепь')
land=find('Landscape_BasePlane','Ландшафт')
table=find('Стол')
main=table.users_collection[0]
root=bpy.data.collections.get('Laboratory projects')
def instance_count():
 bpy.context.view_layer.update()
 return sum(1 for i in bpy.context.evaluated_depsgraph_get().object_instances if i.is_instance and i.parent and i.parent.original==grass)
def weights():
 gi=grass.vertex_groups['GrassMask'].index
 return [next((g.weight for g in v.groups if g.group==gi),0) for v in grass.data.vertices]
def signature(o):
 return (tuple(tuple(row) for row in o.matrix_world),len(o.data.vertices) if o.type=='MESH' else None,tuple((m.name,m.type) for m in o.modifiers))
original=[o for o in s.objects if not root or o not in root.all_objects[:]]
if not root:
 original=[o for o in s.objects if o.name in ['Стол','Комод','Лампа','Снеговик','Ваза','ЯТарелка','Бокал']]
before={o.name:signature(o) for o in original}
count=instance_count();w=weights()
assert count>100,count
mod=next(m for m in grass.modifiers if m.type=='NODES')
ci=next(n for n in mod.node_group.nodes if n.bl_idname=='GeometryNodeCollectionInfo')
source=ci.inputs['Collection'].default_value
assert source
variants=list(source.all_objects)
assert len(variants)==3
def parent(o,p):
 if o.parent==p:return
 mw=o.matrix_world.copy();o.parent=p;o.matrix_world=mw
def empty(name,loc):
 o=bpy.data.objects.get(name)
 if not o:
  o=bpy.data.objects.new(name,None);main.objects.link(o);o.location=loc;o.empty_display_size=.25
 return o
def move_main(o):
 if main not in o.users_collection:main.objects.link(o)
 for c in list(o.users_collection):
  if c!=main and not (o in variants and c==source):c.objects.unlink(o)
def bounds(o):
 ev=o.evaluated_get(bpy.context.evaluated_depsgraph_get());v=[ev.matrix_world@Vector(c) for c in ev.bound_box]
 return Vector(tuple(min(p[i] for p in v) for i in range(3))),Vector(tuple(max(p[i] for p in v) for i in range(3)))
# Rename and flatten only the imported lab objects; preserve original world matrices.
if root:
 imported=list(root.all_objects)
 for o in imported:move_main(o)
 for c in list(root.children):
  root.children.unlink(c)
 for c in list(bpy.data.collections):
  if c!=main and root in c.children[:]:c.children.unlink(root)
 if root in s.collection.children[:]:s.collection.children.unlink(root)
 if root.users==0:bpy.data.collections.remove(root)
terrain.name='Low Poly';grass.name='Участок травы';chain.name='Цепь';land.name='Ландшафт'
for o in [terrain,grass,chain,land,*variants]:move_main(o)
# Unlink source collection from scene tree but preserve datablock and objects for Collection Info.
for c in list(bpy.data.collections):
 if source in c.children[:]:c.children.unlink(source)
if source in s.collection.children[:]:s.collection.children.unlink(source)
source.name='Формы травинок (Geometry Nodes)'
source.use_fake_user=True
ci.inputs['Separate Children'].default_value=True
ci.inputs['Reset Children'].default_value=True
# Terrain children grouped with object parenting, preserving their transforms.
trees=empty('Деревья',terrain.location);rocks=empty('Камни',terrain.location)
parent(trees,terrain);parent(rocks,terrain)
for o in list(s.objects):
 if o.name.startswith('Exposed soil edge'):o.name='Грунт';move_main(o);parent(o,terrain)
 elif o.name.startswith('Lake in valley'):o.name='Озеро';move_main(o);parent(o,terrain)
 elif o.name.startswith('Faceted stone'):o.name='Камень';move_main(o);parent(o,rocks)
 elif o.name.startswith('Pine trunk'):o.name='Ствол';move_main(o);parent(o,trees)
 elif o.name.startswith('Pine crown'):o.name='Крона';move_main(o);parent(o,trees)
# Position samples beside grass inside the unused corridor between lab groups.
bpy.context.view_layer.update()
lo,hi=bounds(grass)
gr=empty('Трава',grass.location);parent(grass,gr)
samples=empty('Образцы травинок',Vector((hi.x+.55,lo.y+.7,lo.z)));parent(samples,gr)
for k,o in enumerate(sorted(variants,key=lambda o:o.name)):
 o.name='Травинка '+str(k+1);parent(o,samples)
 mw=o.matrix_world.copy();mw.translation=Vector((hi.x+.55,lo.y+.7+k*.8,lo.z+.02));o.matrix_world=mw
# Preserve original geometry and all modifier graphs.
bpy.context.view_layer.update()
assert weights()==w
after=instance_count()
assert after==count,(count,after)
assert all(signature(bpy.data.objects[n])==sig for n,sig in before.items()),'Original object transform changed'
assert all(any(m.type=='NODES' for m in o.modifiers) for o in (grass,chain,land))
assert any(m.type=='DECIMATE' for m in terrain.modifiers)
# Remove empty old lab collections, leaving source collection for node references.
for c in list(bpy.data.collections):
 if c!=main and c!=source and c.users==0:bpy.data.collections.remove(c)
for sc in bpy.data.screens:
 for a in sc.areas:
  if a.type=='VIEW_3D':
   sp=a.spaces.active;sp.overlay.show_relationship_lines=False;sp.overlay.show_extras=False;sp.overlay.show_floor=False;sp.overlay.show_axis_x=False;sp.overlay.show_axis_y=False
bpy.ops.object.select_all(action='DESELECT')
report={'instances_before':count,'instances_after':after,'weights_unchanged':True,'original_objects_unchanged':len(before),'source_variants':[o.name for o in variants],'node_modifiers':[o.name for o in (grass,chain,land)],'hierarchy':'parented objects in original Collection'}
s['Final hierarchy verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=str(Path('model/Models.blend').resolve()),compress=True)
print('FINAL',json.dumps(report,ensure_ascii=False),flush=True)
