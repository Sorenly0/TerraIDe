import bpy, math, random, os, json
from mathutils import Vector
from math import sin, cos, pi
bpy.ops.wm.read_factory_settings(use_empty=True)
root=bpy.context.scene
root.name='00 - All laboratories'
random.seed(26)
out=os.path.abspath('model')
os.makedirs(out,exist_ok=True)
groups={}
def group(n):
 c=bpy.data.collections.new(n);root.collection.children.link(c);groups[n]=c;return c
table=group('00 Table and studio')
rot=group('05 Saratov rotunda - Array')
flower=group('07 Flower - Simple Deform')
land=group('11 Low Poly - Edit Mode and Decimate')
candle=group('12 Candle - Sculpt and emission')
lemon=group('14 Lemon - Noise and ColorRamp')
energy=group('15 Energy sphere - animated nodes')
current=table
def move(o,c=None):
 c=c or current
 for old in list(o.users_collection):old.objects.unlink(o)
 c.objects.link(o);return o
def mat(n,col,rough=.55,metal=0):
 m=bpy.data.materials.new(n);m.diffuse_color=(*col,1);m.use_nodes=True;p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*col,1);p.inputs['Roughness'].default_value=rough;p.inputs['Metallic'].default_value=metal;return m
def finish(n,m):
 o=move(bpy.context.object);o.name=n
 if m:o.data.materials.append(m)
 return o
def active(o):
 bpy.ops.object.select_all(action='DESELECT');o.select_set(True);bpy.context.view_layer.objects.active=o
def scale(o):
 active(o);bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
def smooth(o):
 for p in o.data.polygons:p.use_smooth=True
def bevel(o,w=.025):
 b=o.modifiers.new('Edge bevel','BEVEL');b.width=w;b.segments=3
def cube(n,p,d,m,w=0):
 bpy.ops.mesh.primitive_cube_add(size=1,location=p);o=finish(n,m);o.dimensions=d;scale(o)
 if w:bevel(o,w)
 return o
def cyl(n,p,r,d,m,v=64,w=0):
 bpy.ops.mesh.primitive_cylinder_add(vertices=v,radius=r,depth=d,location=p);o=finish(n,m)
 if w:bevel(o,w)
 return o
def sphere(n,p,s,m,sm=True):
 bpy.ops.mesh.primitive_uv_sphere_add(segments=48,ring_count=24,location=p);o=finish(n,m);o.scale=s;scale(o)
 if sm:smooth(o)
 return o
def mesh(n,vs,fs,m,p=(0,0,0)):
 me=bpy.data.meshes.new(n);me.from_pydata(vs,[],fs);me.update();o=bpy.data.objects.new(n,me);current.objects.link(o);o.location=p
 if m:me.materials.append(m)
 return o
def lathe(n,p,profile,m,N=96):
 vs=[(r*cos(2*pi*i/N),r*sin(2*pi*i/N),z) for r,z in profile for i in range(N)]
 fs=[(j*N+i,j*N+(i+1)%N,(j+1)*N+(i+1)%N,(j+1)*N+i) for j in range(len(profile)-1) for i in range(N)]
 fs.extend([tuple(reversed(range(N))),tuple(range((len(profile)-1)*N,len(profile)*N))])
 o=mesh(n,vs,fs,m,p);smooth(o);return o
wood=mat('Warm oak',(.24,.105,.043),.43)
white=mat('Painted white plaster',(.86,.85,.79),.7)
stone=mat('Grey stone steps',(.36,.38,.38),.8)
roof=mat('Weathered grey dome',(.28,.31,.32),.73)
leaf=mat('Leaf green',(.045,.28,.075),.48)
soil=mat('Earth',(.17,.075,.025),.85)
pot=mat('Terracotta',(.45,.16,.075),.66)
pink=mat('Petal rose',(.83,.14,.27),.46)
yellow=mat('Pollen',(.98,.58,.035),.62)
wax=mat('Ivory wax',(.94,.77,.48),.36)
wax.node_tree.nodes.get('Principled BSDF').inputs['Subsurface Weight'].default_value=.08
black=mat('Charred wick',(.025,.014,.009))
floor=mat('Studio floor',(.085,.11,.14),.7)
top=cube('Tabletop',(0,0,-.12),(11.6,7.4,.24),wood,.035)
for x in (-5.35,5.35):
 for y in (-3.25,3.25):
  o=cube('Table leg',(x,y,-1.37),(.25,.25,2.5),wood,.025)
  o.parent=top;o.matrix_parent_inverse=top.matrix_world.inverted()
cube('Floor',(0,0,-2.66),(200,200,.1),floor)
current=rot
X,Y=-3.9,1.55
for z,r,h in [(.05,1.26,.1),(.14,1.17,.08),(.22,1.09,.08)]:
 cyl('Circular stone step',(X,Y,z),r,h,stone,w=.015)
cyl('Pavilion floor',(X,Y,.27),1.01,.07,white,w=.008)
col_profile=[(.19,0),(.19,.07),(.16,.09),(.145,.14),(.135,.18),(.132,.24),(.125,1.75),(.12,1.94),(.145,1.98),(.16,2.01),(.17,2.06),(.17,2.11)]
column=lathe('One Doric column - radial Array',(X,Y,.30),col_profile,white,64)
for v in column.data.vertices:v.co.x+=.81
bpy.ops.object.empty_add(type='PLAIN_AXES',location=column.location);pivot=move(bpy.context.object);pivot.name='Array offset - 60 degrees';pivot.rotation_euler.z=pi/3;pivot.hide_render=True
a=column.modifiers.new('Six columns - object offset','ARRAY');a.count=6;a.use_relative_offset=False;a.use_constant_offset=False;a.use_object_offset=True;a.offset_object=pivot
base= cube('Square column plinth - Array',(X,Y,.33),(.37,.37,.09),stone,.012)
for v in base.data.vertices:v.co.x+=.81
p2=pivot.copy();current.objects.link(p2);p2.location=base.location;p2.name='Plinth array offset'
a=base.modifiers.new('Six plinths','ARRAY');a.count=6;a.use_relative_offset=False;a.use_object_offset=True;a.offset_object=p2
lathe('Moulded circular entablature',(X,Y,2.39),[(1.00,0),(1.00,.035),(1.055,.035),(1.055,.075),(1.015,.095),(1.015,.15),(1.065,.16),(1.065,.45),(1.095,.46),(1.095,.50),(1.17,.52),(1.17,.57),(1.13,.61)],white)
lathe('Shallow grey cupola',(X,Y,3.0),[(1.07,0),(1.07,.025),(.98,.045),(.85,.09),(.68,.15),(.47,.19),(.25,.22),(.015,.23)],roof)
column['Reference']='https://saratovmer.ru/o_saratove/dostoprimechatelnosti/dostinfo/233/'
current=flower
X,Y=0,1.7
lathe('Terracotta pot',(X,Y,0),[(.25,0),(.30,.06),(.38,.47),(.42,.47),(.42,.54),(.36,.54),(.33,.10),(.01,.10)],pot)
cyl('Soil',(X,Y,.47),.34,.04,soil)
stem=cyl('Stem',(X,Y,1.12),.045,1.3,leaf,24);smooth(stem)
def petal(n,origin,angle,m,length=.53,width=.18):
 vs=[];fs=[];N=18;K=12
 for j in range(N+1):
  t=j/N;w=width*(.05+.95*sin(pi*t)**.68)
  for i in range(K):
   a=2*pi*i/K;vs.append((length*t,w*cos(a),.045*sin(pi*t)*sin(a)+.002*sin(a)))
 for j in range(N):
  for i in range(K):
   k=j*K+i;l=j*K+(i+1)%K;fs.append((k,l,l+K,k+K))
 fs.extend([tuple(reversed(range(K))),tuple(range(N*K,(N+1)*K))])
 o=mesh(n,vs,fs,m,origin);smooth(o);o.rotation_euler.z=angle;scale(o)
 for method,axis,amt in [('TAPER','X',.28),('TWIST','X',.25 if angle%2<1 else -.25),('BEND','Y',-.72)]:
  d=o.modifiers.new(method+' - Simple Deform','SIMPLE_DEFORM');d.deform_method=method;d.deform_axis=axis
  if method=='TAPER':d.factor=amt
  else:d.angle=amt
 return o
head=(X,Y,1.77)
for i in range(8):
 t=i*pi/4;petal('Outer petal %02d'%i,(X+.08*cos(t),Y+.08*sin(t),head[2]),t,pink)
for i in range(5):
 t=i*2*pi/5+.3;petal('Inner petal %02d'%i,(X,Y,1.81),t,pink,.36,.105)
sphere('Flower centre',head,(.18,.18,.11),yellow)
for i in range(18):
 t=i*2.39996;rad=.145*math.sqrt(i/18);sphere('Pollen grain',(X+rad*cos(t),Y+rad*sin(t),1.86),(.025,.025,.025),yellow)
for t,z in [(0.35,.86),(3.4,1.15)]:
 o=petal('Leaf with Simple Deform',(X,Y,z),t,leaf,.48,.12)
current=land
X,Y=3.65,1.5
grass=mat('Meadow',(.20,.39,.11),.85);grass2=mat('Dry hillside',(.39,.46,.17),.85);rock=mat('Rock',(.34,.32,.28),.85);snow=mat('Snow',(.88,.92,.95),.85);lake=mat('Lake',(.045,.31,.46),.28)
N=37;size=3.25
def terrain(x,y):
 h=.12+.80*math.exp(-((x+.66)**2/.42+(y-.53)**2/.55))+.68*math.exp(-((x-.65)**2/.23+(y-.58)**2/.45))+.27*math.exp(-((x+.1)**2/.7+(y+.2)**2/.45))
 h+=.05*sin(x*8+y*3)*cos(y*7-x*2)
 return h
vs=[]
for j in range(N):
 for i in range(N):
  x=(i/(N-1)-.5)*size;y=(j/(N-1)-.5)*size
  vs.append((x,y,terrain(x,y)))
fs=[]
for j in range(N-1):
 for i in range(N-1):
  k=j*N+i;fs.extend([(k,k+1,k+N+1),(k,k+N+1,k+N)] if (i+j)%2 else [(k,k+1,k+N),(k+1,k+N+1,k+N)])
o=mesh('Hills - editable triangulated terrain',vs,fs,grass,(X,Y,.1));o.data.materials.append(grass2);o.data.materials.append(rock);o.data.materials.append(snow)
active(o);bpy.ops.object.mode_set(mode='EDIT');bpy.ops.mesh.select_all(action='SELECT');bpy.ops.mesh.vertices_smooth(factor=.35,repeat=2);bpy.ops.object.mode_set(mode='OBJECT')
for f in o.data.polygons:
 z=f.center.z;f.use_smooth=False;f.material_index=3 if z>.87 else 2 if z>.64 else 1 if z>.36 else 0
d=o.modifiers.new('Reduce polygons - Decimate','DECIMATE');d.ratio=.22
cube('Terrain base',(X,Y,.04),(3.35,3.35,.08),soil,.01)
# lake sits over low front of valley
vs=[(0,0,0)]+[(.57*cos(i*2*pi/18)*(1+.12*sin(i)),.36*sin(i*2*pi/18),0) for i in range(18)]
fs=[(0,i+1,(i+1)%18+1) for i in range(18)]
mesh('Faceted lake',vs,fs,lake,(X+.45,Y-1.0,.30))
for i,(x,y) in enumerate([(-1.28,-.85),(-.98,-.53),(-1.2,.15),(-.75,-.9),(.98,-.25),(1.27,.1),(1.12,.52),(-.38,-1.22),(.07,-.98)]):
 z=.1+terrain(x,y);h=.28+.13*random.random()
 cyl('Pine trunk',(X+x,Y+y,z+.05),.035,.13,soil,6)
 for k in range(2):
  bpy.ops.mesh.primitive_cone_add(vertices=6,radius1=.15-k*.035,radius2=0,depth=h*.78,location=(X+x,Y+y,z+.12+h*.3+k*h*.4));finish('Faceted pine crown',grass if i%2 else leaf)
current=candle
X,Y=-3.85,-1.8
plate=mat('Dark ceramic',(.09,.12,.15),.34)
lathe('Candle saucer',(X,Y,0),[(.01,.035),(.54,.035),(.57,.06),(.56,.10),(.50,.12),(.45,.07),(.01,.07)],plate)
# closed, dense wax mesh suitable for Sculpt Mode
N=96;R=60;vs=[];fs=[]
for j in range(R+1):
 t=j/R
 for i in range(N):
  a=i*2*pi/N
  rr=.29+.013*sin(5*a+t*8)+.009*cos(11*a-t*4)+.018*max(0,cos(4*a+1))**12*sin(pi*t)
  z=.09+t*1.12+.06*sin(3*a+.5)*t**10+.02*sin(8*a)*t**9
  vs.append((rr*cos(a),rr*sin(a),z))
for j in range(R):
 for i in range(N):
  k=j*N+i;l=j*N+(i+1)%N;fs.append((k,l,l+N,k+N))
for j in range(1,16):
 t=j/16
 for i in range(N):
  a=i*2*pi/N;rr=.29*(1-t);z=1.21-.15*sin(t*pi/2)+.06*sin(3*a+.5)*(1-t)**3
  vs.append((rr*cos(a),rr*sin(a),z))
 start=(R+j)*N
 for i in range(N):
  k=start+i;l=start+(i+1)%N;fs.append((k-N,l-N,l,k))
fs.extend([tuple(reversed(range(N))),tuple(range(len(vs)-N,len(vs)))])
waxbody=mesh('Candle - dense sculpt wax',vs,fs,wax,(X,Y,0));smooth(waxbody)
for i in range(5):
 a=i*2*pi/5+.3;sphere('Melted wax drip',(X+.286*cos(a),Y+.286*sin(a),.92-.07*i),(.042,.042,.17+.025*i),wax)
# Voxel remesh is a genuine sculpt preparation operation; only record what succeeds.
sculpt_log={}
def sculpt_prepare(o):
 active(o)
 try:
  o.data.remesh_voxel_size=.018
  bpy.ops.object.mode_set(mode='SCULPT')
  if bpy.ops.object.voxel_remesh.poll():
   result=bpy.ops.object.voxel_remesh();sculpt_log[o.name]=str(result)
  else:sculpt_log[o.name]='voxel_remesh unavailable in background sculpt context'
 finally:
  if bpy.context.object and bpy.context.object.mode!='OBJECT':bpy.ops.object.mode_set(mode='OBJECT')
try:sculpt_prepare(waxbody)
except Exception as e:sculpt_log[waxbody.name]=str(e)
# Try real sculpt-mode mesh filtering with an explicit 3D viewport context.
def sculpt_filter(o, name, strength):
 active(o)
 key=o.name+' / sculpt '+name
 try:
  bpy.ops.object.mode_set(mode='SCULPT')
  screen=bpy.context.screen
  area=next((a for a in screen.areas if a.type=='VIEW_3D'),None) if screen else None
  region=next((r for r in area.regions if r.type=='WINDOW'),None) if area else None
  if area and region and region.width>1 and region.height>1:
   with bpy.context.temp_override(area=area,region=region):
    if bpy.ops.sculpt.mesh_filter.poll():
     result=bpy.ops.sculpt.mesh_filter(type=name,strength=strength)
     sculpt_log[key]=str(result)
    else:sculpt_log[key]='operator poll unavailable'
  else:sculpt_log[key]='no usable 3D viewport in background'
 except Exception as e:sculpt_log[key]=str(e)
 finally:
  if bpy.context.object and bpy.context.object.mode!='OBJECT':bpy.ops.object.mode_set(mode='OBJECT')
sculpt_filter(waxbody,'SMOOTH',.12)
terrain_object=bpy.data.objects['Hills - editable triangulated terrain']
sculpt_filter(terrain_object,'SMOOTH',.08)
for f in terrain_object.data.polygons:f.use_smooth=False
smooth(waxbody);d=waxbody.modifiers.new('Wax smoothing','SMOOTH');d.factor=.3;d.iterations=3
wick=cyl('Wick',(X,Y,1.14),.025,.18,black,16);wick.rotation_euler.y=.15
def glow(n,col,power):
 m=mat(n,col,.3);p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Emission Color'].default_value=(*col,1);p.inputs['Emission Strength'].default_value=power;return m
flame=glow('Amber flame',(1,.23,.015),3.2);core=glow('Yellow flame core',(1,.76,.14),4.5)
o=sphere('Tapered flame',(X,Y,1.38),(.10,.10,.26),flame)
for v in o.data.vertices:
 t=(v.co.z+.26)/.52;v.co.x+=.07*t*t;v.co.x*=1-.7*t*t;v.co.y*=1-.7*t*t
sphere('Hot inner flame',(X,Y,1.29),(.055,.055,.13),core)
def light(n,p,kind,power,col=(1,1,1),sz=4,target=None,c=None):
 bpy.ops.object.light_add(type=kind,location=p);o=move(bpy.context.object,c);o.name=n;o.data.energy=power;o.data.color=col
 if kind=='AREA':o.data.shape='DISK';o.data.size=sz
 else:o.data.shadow_soft_size=sz
 if target:o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler()
 return o
light('Candle warm point',(X,Y,1.43),'POINT',18,(1,.36,.08),.18)
current=lemon
X,Y=0,-1.85
m=mat('Lemon peel - Noise and ColorRamp',(.8,.58,.02),.44)
nt=m.node_tree;p=nt.nodes.get('Principled BSDF');tex=nt.nodes.new('ShaderNodeTexCoord');tex.location=(-750,0)
noise=nt.nodes.new('ShaderNodeTexNoise');noise.location=(-530,80);noise.inputs['Scale'].default_value=6;noise.inputs['Detail'].default_value=3
r=nt.nodes.new('ShaderNodeValToRGB');r.location=(-280,120);r.color_ramp.elements[0].position=.2;r.color_ramp.elements[0].color=(.45,.25,.005,1);r.color_ramp.elements[1].position=.78;r.color_ramp.elements[1].color=(1,.76,.035,1)
fine=nt.nodes.new('ShaderNodeTexNoise');fine.location=(-530,-180);fine.inputs['Scale'].default_value=95;fine.inputs['Detail'].default_value=2
b=nt.nodes.new('ShaderNodeBump');b.location=(-230,-150);b.inputs['Strength'].default_value=.35;b.inputs['Distance'].default_value=.025
for n in (noise,fine):nt.links.new(tex.outputs['Generated'],n.inputs['Vector'])
nt.links.new(noise.outputs['Fac'],r.inputs[0]);nt.links.new(r.outputs['Color'],p.inputs['Base Color']);nt.links.new(fine.outputs['Fac'],b.inputs['Height']);nt.links.new(b.outputs['Normal'],p.inputs['Normal']);p.location=(50,80)
o=sphere('Lemon - asymmetrical tapered fruit',(X,Y,.36),(.68,.36,.36),m)
for v in o.data.vertices:
 t=v.co.x/.68;v.co.y*=1-.38*abs(t)**6;v.co.z*=1-.38*abs(t)**6;v.co.x+=.065*t**7
cyl('Lemon stem scar',(X-.7,Y,.36),.035,.025,soil,16).rotation_euler.y=pi/2
current=energy
X,Y=3.6,-1.8
ped=mat('Graphite pedestal',(.055,.065,.09),.31,.5)
lathe('Energy stand',(X,Y,0),[(.56,0),(.56,.07),(.49,.11),(.43,.20),(.43,.24),(.40,.27),(.01,.27)],ped)
m=mat('Animated energy - procedural only',(.02,.07,.2),.27);nt=m.node_tree;p=nt.nodes.get('Principled BSDF');p.location=(600,50)
coord=nt.nodes.new('ShaderNodeTexCoord');coord.location=(-850,0)
noise=nt.nodes.new('ShaderNodeTexNoise');noise.noise_dimensions='4D';noise.location=(-630,90);noise.inputs['Scale'].default_value=3.5;noise.inputs['Detail'].default_value=5;noise.inputs['Roughness'].default_value=.65
nt.links.new(coord.outputs['Generated'],noise.inputs['Vector'])
for frame,val in [(1,0),(60,1.8),(120,3.6)]:
 noise.inputs['W'].default_value=val;noise.inputs['W'].keyframe_insert('default_value',frame=frame)
vor=nt.nodes.new('ShaderNodeTexVoronoi');vor.feature='DISTANCE_TO_EDGE';vor.location=(-380,30);vor.inputs['Scale'].default_value=5
nt.links.new(noise.outputs['Color'],vor.inputs['Vector'])
r=nt.nodes.new('ShaderNodeValToRGB');r.location=(-100,60);r.color_ramp.elements[0].position=.015;r.color_ramp.elements[0].color=(.16,.85,1,1);r.color_ramp.elements[1].position=.18;r.color_ramp.elements[1].color=(.003,.009,.045,1);mid=r.color_ramp.elements.new(.055);mid.color=(.015,.18,.7,1)
nt.links.new(vor.outputs['Distance'],r.inputs[0]);nt.links.new(r.outputs['Color'],p.inputs['Base Color']);nt.links.new(r.outputs['Color'],p.inputs['Emission Color']);p.inputs['Emission Strength'].default_value=4
sphere('Energy sphere - animated 4D noise',(X,Y,.94),(.66,.66,.66),m)
light('Energy point',(X,Y,.8),'POINT',10,(.03,.3,1),.3)
current=table
def world(n,col,strength):
 w=bpy.data.worlds.new(n);w.use_nodes=True;b=w.node_tree.nodes.get('Background');b.inputs[0].default_value=(*col,1);b.inputs[1].default_value=strength;return w
def setup(s,res=(1400,1000)):
 s.render.engine='CYCLES';s.cycles.samples=24;s.cycles.use_denoising=True;s.render.resolution_x=res[0];s.render.resolution_y=res[1];s.render.resolution_percentage=100;s.render.image_settings.file_format='PNG';s.frame_start=1;s.frame_end=120;s.frame_set(1);s.world=world(s.name+' world',(.28,.34,.45),.35)
 s.use_nodes=True;nt=s.node_tree;nt.nodes.clear();rl=nt.nodes.new('CompositorNodeRLayers');gl=nt.nodes.new('CompositorNodeGlare');gl.glare_type='FOG_GLOW';outn=nt.nodes.new('CompositorNodeComposite');nt.links.new(rl.outputs['Image'],gl.inputs['Image']);nt.links.new(gl.outputs['Image'],outn.inputs['Image'])
def camera(n,pos,target,ortho,c):
 data=bpy.data.cameras.new(n);o=bpy.data.objects.new(n,data);c.objects.link(o);o.location=pos;o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler();data.type='ORTHO';data.ortho_scale=ortho;return o
setup(root,(1600,1200));root.camera=camera('Overview camera',(9,-13,15),(0,0,.15),14.7,table)
light('Key',(0,-6,9),'AREA',2100,(1,.91,.80),7,(0,0,0));light('Fill',(-6,4,7),'AREA',1700,(.72,.84,1),6,(0,0,0));light('Rim',(5,5,8),'AREA',1900,(1,1,1),5,(0,0,0))
# Independent scenes link original editable collections, not exported meshes.
def detail_scene(name,c,target,offset,ortho,background,night=False):
 s=bpy.data.scenes.new(name);s.collection.children.link(c);studio=bpy.data.collections.new(name+' studio');s.collection.children.link(studio)
 setup(s,(900,900));s.world.node_tree.nodes.get('Background').inputs[0].default_value=(*background,1);s.world.node_tree.nodes.get('Background').inputs[1].default_value=.12 if night else .5
 s.camera=camera(name+' camera',Vector(target)+Vector(offset),target,ortho,studio)
 me=bpy.data.meshes.new(name+' ground');z=-.008;me.from_pydata([(-100,-100,z),(100,-100,z),(100,100,z),(-100,100,z)],[],[(0,1,2,3)]);me.update();o=bpy.data.objects.new(name+' ground',me);studio.objects.link(o);me.materials.append(wood if name=='12_Candle' else mat(name+' ground material',background,.7))
 for label,delta,power,col in [('Key',(-3,-4,6),40 if night else 520,(1,.88,.72)),('Fill',(3,3,5),18 if night else 430,(.69,.81,1))]:
  d=bpy.data.lights.new(label,'AREA');d.energy=power;d.color=col;d.shape='DISK';d.size=4;o=bpy.data.objects.new(label,d);studio.objects.link(o);o.location=Vector(target)+Vector(delta);o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler()
 return s
details=[
 ('05_Rotunda',rot,(-3.9,1.55,1.55),(5,-7,3),4.25,(.29,.34,.4),False),
 ('07_Flower',flower,(0,1.7,1.0),(3,-5,3.5),2.65,(.19,.24,.21),False),
 ('11_LowPoly',land,(3.65,1.5,.4),(4,-5,4),4.6,(.38,.55,.72),False),
 ('12_Candle',candle,(-3.85,-1.8,.75),(3,-5,2.5),2.1,(.13,.07,.035),True),
 ('14_Lemon',lemon,(0,-1.85,.32),(3,-5,3),1.85,(.19,.22,.15),False),
 ('15_Energy',energy,(3.6,-1.8,.8),(3,-5,2),1.95,(.025,.04,.07),True)]
scenes=[detail_scene(*d) for d in details]
bpy.context.window.scene=root
bpy.ops.object.select_all(action='DESELECT')
for screen in bpy.data.screens:
 for area in screen.areas:
  if area.type=='VIEW_3D':area.spaces.active.region_3d.view_perspective='CAMERA';area.spaces.active.shading.color_type='MATERIAL'
root['Sculpt preparation']=json.dumps(sculpt_log)
root['Requirements']='Six editable laboratory collections and independent detail scenes. Terrain faces flat. Sculpt operations attempted and recorded, manual brush strokes not claimed.'
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(out,'Labs.blend'),compress=True)
os.makedirs(os.path.join(out,'renders'),exist_ok=True)
root.render.filepath='/tmp/labs-preview.png';bpy.ops.render.render(write_still=True,scene=root.name)
for s in scenes:
 s.render.filepath=os.path.join(out,'renders',s.name+'.png');bpy.ops.render.render(write_still=True,scene=s.name)
print('SCULPT STATUS',sculpt_log)
