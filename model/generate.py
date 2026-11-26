import bpy, math, random
from mathutils import Vector
bpy.ops.wm.read_factory_settings(use_empty=True)
def mat(n,c,em=0):
 m=bpy.data.materials.new(n); m.diffuse_color=(*c,1); m.use_nodes=True
 p=m.node_tree.nodes.get('Principled BSDF'); p.inputs['Base Color'].default_value=(*c,1); p.inputs['Emission Color'].default_value=(*c,1); p.inputs['Emission Strength'].default_value=em
 return m
wood=mat('Wood',(.25,.12,.06)); stone=mat('Stone',(.8,.77,.65)); green=mat('Leaves',(.08,.4,.12)); pink=mat('Petals',(.8,.12,.3)); wax=mat('Wax',(.95,.8,.55)); fire=mat('Flame',(1,.35,.04),5); blue=mat('Energy',(.03,.4,1),3)
def finish(n,m):
 o=bpy.context.object;o.name=n;o.data.materials.append(m);return o
def cube(n,p,s,m):
 bpy.ops.mesh.primitive_cube_add(size=1,location=p);o=finish(n,m);o.dimensions=s;return o
def cyl(n,p,r,d,m):
 bpy.ops.mesh.primitive_cylinder_add(vertices=32,radius=r,depth=d,location=p);return finish(n,m)
def ball(n,p,s,m):
 bpy.ops.mesh.primitive_uv_sphere_add(location=p);o=finish(n,m);o.scale=s;return o
cube('Table',(0,0,-.15),(10,6,.3),wood)
for x in (-4.5,4.5):
 for y in (-2.5,2.5):cube('Leg',(x,y,-1.5),(.25,.25,2.7),wood)
# Rotunda: radial array around an empty
x,y=-3,1.4
cyl('Rotunda base',(x,y,.12),1,.24,stone)
cyl('Rotunda roof',(x,y,1.75),1,.22,stone)
o=cyl('Rotunda columns',(x,y,.94),.09,1.4,stone)
for v in o.data.vertices:v.co.x+=.78
bpy.ops.object.empty_add(location=o.location);e=bpy.context.object;e.rotation_euler.z=math.tau/8
a=o.modifiers.new('Radial columns','ARRAY');a.count=8;a.use_relative_offset=False;a.use_object_offset=True;a.offset_object=e
# Flower
x,y=0,1.4
cyl('Stem',(x,y,.65),.055,1.3,green)
ball('Flower center',(x,y,1.3),(.19,.19,.19),wax)
for i in range(6):
 t=i*math.tau/6;o=ball('Petal',(x+.32*math.cos(t),y+.32*math.sin(t),1.3),(.32,.14,.08),pink);o.rotation_euler.z=t
 d=o.modifiers.new('Petal bend','SIMPLE_DEFORM');d.deform_method='BEND';d.deform_axis='Y';d.angle=.45
# Low poly terrain
random.seed(4)
verts=[(2+i*.22,.4+j*.22,.15+max(0,1-((i-5)**2+(j-5)**2)/35)*random.uniform(.4,1.1)) for j in range(11) for i in range(11)]
faces=[]
for j in range(10):
 for i in range(10):
  k=j*11+i;faces.extend([(k,k+1,k+11),(k+1,k+12,k+11)])
me=bpy.data.meshes.new('Terrain');me.from_pydata(verts,[],faces);me.update();o=bpy.data.objects.new('Low Poly terrain',me);bpy.context.collection.objects.link(o);me.materials.append(green);d=o.modifiers.new('Decimate','DECIMATE');d.ratio=.55
# Candle
o=cyl('Candle',(-3,-1.4,.48),.25,.96,wax)
for v in o.data.vertices:
 if v.co.z>0:v.co.z+=.035*math.sin(v.co.x*35)
cyl('Wick',(-3,-1.4,1),.025,.15,wood)
ball('Flame',(-3,-1.4,1.2),(.09,.09,.22),fire)
bpy.ops.object.light_add(type='POINT',location=(-3,-1.4,1.3));bpy.context.object.data.energy=25
def noise_material(n,c1,c2,scale,energy=False):
 m=mat(n,c1);nt=m.node_tree;p=nt.nodes.get('Principled BSDF');tex=nt.nodes.new('ShaderNodeTexNoise');tex.inputs['Scale'].default_value=scale;r=nt.nodes.new('ShaderNodeValToRGB');r.color_ramp.elements[0].color=(*c1,1);r.color_ramp.elements[1].color=(*c2,1);nt.links.new(tex.outputs['Fac'],r.inputs[0]);nt.links.new(r.outputs[0],p.inputs['Base Color'])
 if energy:
  tex.noise_dimensions='4D';tex.inputs['W'].default_value=0;tex.inputs['W'].keyframe_insert('default_value',frame=1);tex.inputs['W'].default_value=4;tex.inputs['W'].keyframe_insert('default_value',frame=120);nt.links.new(r.outputs[0],p.inputs['Emission Color']);p.inputs['Emission Strength'].default_value=3
 else:
  b=nt.nodes.new('ShaderNodeBump');b.inputs['Strength'].default_value=.22;nt.links.new(tex.outputs['Fac'],b.inputs['Height']);nt.links.new(b.outputs[0],p.inputs['Normal'])
 return m
ball('Lemon',(0,-1.4,.4),(.58,.34,.36),noise_material('Lemon peel',(.5,.3,.01),(1,.85,.04),65))
cyl('Energy pedestal',(3,-1.4,.12),.55,.24,stone)
ball('Energy sphere',(3,-1.4,.85),(.6,.6,.6),noise_material('Animated energy',(.01,.02,.15),(.05,.7,1),5,True))
def aim(o,p):o.rotation_euler=(Vector(p)-o.location).to_track_quat('-Z','Y').to_euler()
bpy.ops.object.camera_add(location=(10,-15,12));o=bpy.context.object;aim(o,(0,0,.4));o.data.type='ORTHO';o.data.ortho_scale=13;bpy.context.scene.camera=o
for p,power in [((0,-4,8),1800),((-5,4,6),1300)]:
 bpy.ops.object.light_add(type='AREA',location=p);o=bpy.context.object;o.data.energy=power;o.data.shape='DISK';o.data.size=6;aim(o,(0,0,0))
s=bpy.context.scene;s.render.engine='CYCLES';s.cycles.samples=32;s.render.resolution_x=1400;s.render.resolution_y=900;s.frame_end=120;s.frame_set(1)
bpy.ops.wm.save_as_mainfile(filepath='model/Labs.blend')
