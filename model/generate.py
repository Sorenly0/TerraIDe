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
# Additional required modeling and presentation
gold=mat('Warm stone trim',(.55,.38,.16))
water=mat('Lake',(.06,.32,.5))
bark=mat('Tree bark',(.23,.12,.06))
snow=mat('Mountain snow',(.85,.91,.95))
for z,rad,depth in [(.27,.96,.08),(1.65,.96,.12),(1.89,.83,.12)]:
 cyl('Rotunda cornice',(-3,1.4,z),rad,depth,stone)
for i in range(8):
 t=i*math.tau/8
 for z in (.29,1.57):
  cyl('Column capital',(-3+.78*math.cos(t),1.4+.78*math.sin(t),z),.15,.12,stone)
bpy.ops.mesh.primitive_cone_add(vertices=64,radius1=.95,radius2=.12,depth=.48,location=(-3,1.4,2.13));finish('Rotunda roof cap',stone)
cyl('Flower pot',(0,1.4,.22),.32,.44,bark)
for sign in (-1,1):
 o=ball('Leaf',(sign*.22,1.4,.78),(.3,.1,.045),green);o.rotation_euler.y=sign*.5
 d=o.modifiers.new('Leaf twist','SIMPLE_DEFORM');d.deform_method='TWIST';d.deform_axis='X';d.angle=.6
# Low poly miniature with a separate lake and trees
cube('Diorama base',(3,1.5,.07),(2.65,2.65,.14),bark)
o=bpy.data.objects['Low Poly terrain'];o.data.materials.append(snow)
for f in o.data.polygons:
 if f.center.z>.85:f.material_index=1
for i in range(7):
 x=2.1+(i%4)*.5;y=.55+(i//4)*.5
 cyl('Low poly trunk',(x,y,.27),.045,.24,bark)
 bpy.ops.mesh.primitive_cone_add(vertices=5,radius1=.19,depth=.48,location=(x,y,.56));finish('Low poly pine',green)
cube('Low poly lake',(3.65,2.35,.18),(.85,.65,.045),water)
# Smooth sculptable candle with irregular wax surface and recessed top
old=bpy.data.objects['Candle'];bpy.data.objects.remove(old,do_unlink=True)
verts=[];faces=[];N=64;R=32
for j in range(R+1):
 z=j/R*.96
 for i in range(N):
  t=i*math.tau/N
  rr=.25+.012*math.sin(5*t+z*4)+.007*math.cos(9*t-z*6)
  zz=z+.045*math.sin(3*t)*(j/R)**8
  verts.append((rr*math.cos(t),rr*math.sin(t),zz))
for j in range(R):
 for i in range(N):
  k=j*N+i;l=j*N+(i+1)%N;faces.append((k,l,l+N,k+N))
for j in range(1,9):
 rad=.25*(1-j/9)
 for i in range(N):
  t=i*math.tau/N;verts.append((rad*math.cos(t),rad*math.sin(t),.96-.10*(j/9)+.045*math.sin(3*t)*(1-j/9)))
 start=(R+j)*N
 for i in range(N):
  k=start+i;l=start+(i+1)%N;faces.append((k-N,l-N,l,k))
faces.append(tuple(reversed(range(N))));faces.append(tuple(range(len(verts)-N,len(verts))))
me=bpy.data.meshes.new('Wax sculpt mesh');me.from_pydata(verts,[],faces);me.update();o=bpy.data.objects.new('Candle sculptable wax',me);bpy.context.collection.objects.link(o);o.location=(-3,-1.4,0);me.materials.append(wax)
for f in me.polygons:f.use_smooth=True
d=o.modifiers.new('Wax smoothing','SMOOTH');d.factor=.35;d.iterations=3
for i in range(5):
 t=i*math.tau/5;ball('Wax drip',(-3+.245*math.cos(t),-1.4+.245*math.sin(t),.72),(.035,.035,.15+.025*i),wax)
# Lemon shape and shader detail
o=bpy.data.objects['Lemon']
for v in o.data.vertices:
 v.co.y*=1-.23*abs(v.co.x)**5;v.co.z*=1-.23*abs(v.co.x)**5
for f in o.data.polygons:f.use_smooth=True
# Energy shader: animated noise plus wave interference
m=bpy.data.materials['Animated energy'];nt=m.node_tree;p=nt.nodes.get('Principled BSDF');r=next(n for n in nt.nodes if n.type=='VALTORGB');noise=next(n for n in nt.nodes if n.type=='TEX_NOISE')
wave=nt.nodes.new('ShaderNodeTexWave');wave.wave_type='RINGS';wave.inputs['Scale'].default_value=3;wave.inputs['Distortion'].default_value=8;wave.inputs['Phase Offset'].default_value=0;wave.inputs['Phase Offset'].keyframe_insert('default_value',frame=1);wave.inputs['Phase Offset'].default_value=math.tau;wave.inputs['Phase Offset'].keyframe_insert('default_value',frame=120)
mix=nt.nodes.new('ShaderNodeMath');mix.operation='MULTIPLY';nt.links.new(noise.outputs['Fac'],mix.inputs[0]);nt.links.new(wave.outputs['Color'],mix.inputs[1]);nt.links.new(mix.outputs[0],r.inputs[0]);r.color_ramp.elements[0].position=.08;r.color_ramp.elements[1].position=.5
# Studio environment
floor=mat('Studio floor',(.12,.15,.19));cube('Studio ground',(0,0,-2.91),(200,200,.1),floor)
s.world=bpy.data.worlds.new('Studio world');s.world.use_nodes=True;s.world.node_tree.nodes.get('Background').inputs[0].default_value=(.24,.28,.35,1);s.world.node_tree.nodes.get('Background').inputs[1].default_value=.35
s.use_nodes=True;nt=s.node_tree;nt.nodes.clear();rl=nt.nodes.new('CompositorNodeRLayers');gl=nt.nodes.new('CompositorNodeGlare');gl.glare_type='FOG_GLOW';out=nt.nodes.new('CompositorNodeComposite');nt.links.new(rl.outputs['Image'],gl.inputs['Image']);nt.links.new(gl.outputs['Image'],out.inputs['Image'])
for o in bpy.context.selected_objects:o.select_set(False)
for screen in bpy.data.screens:
 for area in screen.areas:
  if area.type=='VIEW_3D':area.spaces.active.region_3d.view_perspective='CAMERA'
bpy.ops.wm.save_as_mainfile(filepath='model/Labs.blend')
s.render.filepath='/tmp/labs-preview.png'
bpy.ops.render.render(write_still=True)

