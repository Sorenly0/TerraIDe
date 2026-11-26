import bpy, math, sys, os
from pathlib import Path
from mathutils import Vector
argv=sys.argv[sys.argv.index('--')+1:] if '--' in sys.argv else []
folder=Path(argv[0]).resolve() if argv else Path('model').resolve()
output=Path(argv[1]).resolve() if len(argv)>1 else folder/'Combined_Labs.blend'
base=Path(argv[2]).resolve() if len(argv)>2 else None
if base:bpy.ops.wm.open_mainfile(filepath=str(base))
else:bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene
def bounds(obs):
 dg=bpy.context.evaluated_depsgraph_get();coords=[]
 for o in obs:
  if o.type not in {'MESH','CURVE','SURFACE','FONT','META'}:continue
  ev=o.evaluated_get(dg)
  if max(ev.dimensions)>100:continue
  coords.extend(ev.matrix_world@Vector(c) for c in ev.bound_box)
 if not coords:return Vector((0,0,0)),Vector((0,0,0))
 return Vector(tuple(min(p[i] for p in coords) for i in range(3))),Vector(tuple(max(p[i] for p in coords) for i in range(3)))
original=list(s.objects)
bmin,bmax=bounds(original)
# Four self-contained groups, laid out in a 2x2 grid beside the original models.
spec=[('01_LowPolyScene','01 | Low Poly',(-6,6)),('02_Grass','02 | Grass',(6,6)),('03_Chain','03 | Chain',(-6,-6)),('04_Landscape','04 | Landscape',(6,-6))]
root=bpy.data.collections.new('Laboratory projects');s.collection.children.link(root)
offset_x=(bmax.x+8 if base else 0)+6 if base else 0
offset_y=(bmin.y+bmax.y)/2 if base else 0
created=[]
for stem,title,(x,y) in spec:
 path=folder/(stem+'.blend')
 with bpy.data.libraries.load(str(path),link=False) as (src,dst):
  dst.collections=[n for n in src.collections if n.startswith(('01 |','02 |'))]
 collections=[c for c in dst.collections if c]
 assert collections,stem
 wrapper=bpy.data.collections.new(title);root.children.link(wrapper)
 for c in collections:wrapper.children.link(c)
 objects=list(wrapper.all_objects)
 visible=[o for o in objects if not o.name.startswith('Variant ')]
 bpy.context.view_layer.update()
 lo,hi=bounds(visible);center=(lo+hi)/2
 shift=Vector((offset_x+x-center.x,offset_y+y-center.y,-lo.z))
 for o in objects:
  if o.parent not in objects:o.location+=shift
 # Geometry Nodes source collection remains in the file for editing; its meshes
 # stay far outside the visible area and do not affect the grass base transform.
 if stem=='03_Chain':
  chain=next(o for o in objects if o.type=='CURVE')
  metal=bpy.data.materials.new('Chain | brushed stainless steel')
  metal.diffuse_color=(.32,.39,.47,1);metal.use_nodes=True
  nt=metal.node_tree;p=nt.nodes.get('Principled BSDF')
  p.inputs['Base Color'].default_value=(.32,.39,.47,1)
  p.inputs['Metallic'].default_value=1;p.inputs['Roughness'].default_value=.26
  if 'Anisotropic IOR Level' in p.inputs:p.inputs['Anisotropic IOR Level'].default_value=.28
  tex=nt.nodes.new('ShaderNodeTexNoise');tex.label='Fine metal roughness';tex.location=(-530,0);tex.inputs['Scale'].default_value=95;tex.inputs['Detail'].default_value=2
  remap=nt.nodes.new('ShaderNodeMapRange');remap.location=(-280,0);remap.inputs['To Min'].default_value=.20;remap.inputs['To Max'].default_value=.33
  nt.links.new(tex.outputs['Fac'],remap.inputs['Value']);nt.links.new(remap.outputs['Result'],p.inputs['Roughness'])
  chain.data.materials.clear();chain.data.materials.append(metal)
  for m in chain.modifiers:
   if m.type=='NODES':
    for n in m.node_group.nodes:
     if n.bl_idname=='GeometryNodeSetMaterial':n.inputs['Material'].default_value=metal
 created.extend(visible)
 bpy.context.view_layer.update()
# Keep the original project's cameras and lights; add an overview camera separately.
studio=bpy.data.collections.new('Laboratories | overview camera and light');s.collection.children.link(studio)
lo,hi=bounds(created+original);center=(lo+hi)/2;span=max(hi.x-lo.x,hi.y-lo.y,10)
def aim(o,target):o.rotation_euler=(target-o.location).to_track_quat('-Z','Y').to_euler()
d=bpy.data.cameras.new('Laboratory overview');o=bpy.data.objects.new('Laboratory overview',d);studio.objects.link(o);o.location=center+Vector((span*.7,-span,span*.95));aim(o,center);d.type='ORTHO';d.ortho_scale=span*1.5;s.camera=o
for n,delta,power,col in [('Key',(-.5,-.7,1),2500,(1,.91,.78)),('Fill',(.7,.1,.8),1600,(.72,.84,1)),('Rim',(0,.8,1),2300,(1,1,1))]:
 d=bpy.data.lights.new('Lab '+n,'AREA');d.energy=power*(span/12)**2;d.color=col;d.shape='DISK';d.size=span*.65;o=bpy.data.objects.new('Lab '+n,d);studio.objects.link(o);o.location=center+Vector(delta)*span;aim(o,center)
if not base:
 w=bpy.data.worlds.new('Studio World');w.use_nodes=True;w.node_tree.nodes.get('Background').inputs[0].default_value=(.20,.26,.34,1);w.node_tree.nodes.get('Background').inputs[1].default_value=.45;s.world=w
 me=bpy.data.meshes.new('Overview floor');me.from_pydata([(-100,-100,-.035),(100,-100,-.035),(100,100,-.035),(-100,100,-.035)],[],[(0,1,2,3)]);me.update();o=bpy.data.objects.new('Overview floor',me);studio.objects.link(o)
 m=bpy.data.materials.new('Neutral studio floor');m.diffuse_color=(.095,.12,.15,1);m.use_nodes=True;m.node_tree.nodes.get('Principled BSDF').inputs['Base Color'].default_value=(.095,.12,.15,1);me.materials.append(m)
s.render.engine='CYCLES';s.cycles.samples=32;s.cycles.use_denoising=True;s.render.resolution_x=1600;s.render.resolution_y=1200;s.render.resolution_percentage=100
bpy.ops.object.select_all(action='DESELECT')
for sc in bpy.data.screens:
 for a in sc.areas:
  if a.type=='VIEW_3D':
   sp=a.spaces.active;sp.overlay.show_relationship_lines=False;sp.overlay.show_extras=False;sp.overlay.show_floor=False;sp.overlay.show_axis_x=False;sp.overlay.show_axis_y=False;sp.shading.color_type='MATERIAL';sp.region_3d.view_perspective='CAMERA'
bpy.context.view_layer.update()
assert all(any(c.name.startswith(title) for c in root.children) for _,title,_ in spec)
chain=next(o for o in root.all_objects if o.type=='CURVE' and o.name.startswith('Chain |'))
ev=chain.evaluated_get(bpy.context.evaluated_depsgraph_get());me=ev.to_mesh();assert len(me.vertices)>1000;assert any(m and m.name.startswith('Chain | brushed stainless steel') for m in me.materials);ev.to_mesh_clear()
s['Merged laboratory projects']='Four independently editable collections; chain stainless steel assigned in Geometry Nodes.'
bpy.ops.wm.save_as_mainfile(filepath=str(output),compress=True)
print('COMBINED',str(output),'original objects',len(original),'laboratory objects',len(created),flush=True)
