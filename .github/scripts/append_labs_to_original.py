import bpy, sys, json
from pathlib import Path
from mathutils import Vector, Quaternion
args=sys.argv[sys.argv.index('--')+1:]
base, labs, output=map(lambda p:Path(p).resolve(),args)
bpy.ops.wm.open_mainfile(filepath=str(base))
scene=bpy.context.scene
if bpy.context.object and bpy.context.object.mode!='OBJECT':
 bpy.ops.object.mode_set(mode='OBJECT')
original=list(scene.objects)
original_names={o.name for o in original}
def snapshot(objects):
 return {o.name: {'matrix':[[float(x) for x in row] for row in o.matrix_world],
                  'type':o.type,'data':o.data.name if o.data else None,
                  'vertices':len(o.data.vertices) if o.type=='MESH' else None,
                  'modifiers':[(m.name,m.type) for m in o.modifiers]} for o in objects}
bpy.context.view_layer.update()
before=snapshot(original)
def bounds(objects, excluded=()):
 dg=bpy.context.evaluated_depsgraph_get()
 coords=[]
 for o in objects:
  if o.type not in {'MESH','CURVE','SURFACE','FONT','META','POINTCLOUD','VOLUME'} or o.name in excluded:continue
  ev=o.evaluated_get(dg)
  if all(tuple(c)==(-1,-1,-1) for c in ev.bound_box):continue
  coords.extend(ev.matrix_world@Vector(c) for c in ev.bound_box)
 if not coords: return Vector((0,0,0)),Vector((0,0,0))
 return Vector(tuple(min(p[i] for p in coords) for i in range(3))),Vector(tuple(max(p[i] for p in coords) for i in range(3)))
orig_min,orig_max=bounds(original)
assert 'Laboratory projects' not in {c.name for c in scene.collection.children},'Base already contains merged labs'
with bpy.data.libraries.load(str(labs),link=False) as (src,dst):
 assert 'Laboratory projects' in src.collections
 dst.collections=['Laboratory projects']
root=dst.collections[0]
scene.collection.children.link(root)
all_imported=list(root.all_objects)
sources={o.name for o in all_imported if o.name.startswith('Variant ')}
bpy.context.view_layer.update()
lab_min,lab_max=bounds(all_imported,sources)
gap=3.0
shift=Vector((orig_max.x+gap-lab_min.x,(orig_min.y+orig_max.y-lab_min.y-lab_max.y)/2,orig_min.z-lab_min.z))
for o in all_imported:
 if o.parent not in all_imported:
  matrix=o.matrix_world.copy();matrix.translation+=shift;o.matrix_world=matrix
bpy.context.view_layer.update()
new_min,new_max=bounds(all_imported,sources)
assert new_min.x >= orig_max.x+gap-1e-3,(list(new_min),list(orig_max))
assert snapshot(original)==before,'Original object data or transform changed'
assert len(root.children)==4
chain=next(o for o in all_imported if o.type=='CURVE' and o.name.startswith('Chain |'))
ev=chain.evaluated_get(bpy.context.evaluated_depsgraph_get());me=ev.to_mesh()
assert len(me.vertices)>1000
assert any(m and m.name.startswith('Chain | brushed stainless steel') for m in me.materials)
ev.to_mesh_clear()
# Preserve original cameras, lights and materials; only adjust the opening viewport.
lo=Vector(tuple(min(orig_min[i],new_min[i]) for i in range(3)))
hi=Vector(tuple(max(orig_max[i],new_max[i]) for i in range(3)))
center=(lo+hi)/2
span=max((hi-lo).length,10)
bpy.ops.object.select_all(action='DESELECT')
for sc in bpy.data.screens:
 for a in sc.areas:
  if a.type=='VIEW_3D':
   sp=a.spaces.active;sp.overlay.show_relationship_lines=False;sp.overlay.show_extras=False;sp.overlay.show_floor=False;sp.overlay.show_axis_x=False;sp.overlay.show_axis_y=False
   sp.region_3d.view_perspective='ORTHO';sp.region_3d.view_location=center;sp.region_3d.view_distance=span*1.2
   sp.region_3d.view_rotation=Quaternion((.8205,.4247,.1759,.3399)).normalized()
   sp.shading.color_type='MATERIAL'
report={'original_count':len(original),'imported_count':len(all_imported),'original_names':sorted(original_names),'original_max_x':orig_max.x,'laboratory_min_x':new_min.x,'gap':new_min.x-orig_max.x,'collections':[c.name for c in root.children],'original_objects_unchanged':True}
scene['Laboratory merge verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=str(output),compress=True)
print(json.dumps(report,ensure_ascii=False),flush=True)
