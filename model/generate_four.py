import bpy, math, random, os, sys, json
from mathutils import Vector
from math import sin, cos, pi, exp, sqrt
random.seed(37)
kind=sys.argv[sys.argv.index('--')+1]
out=os.path.abspath('model')
names={'lowpoly':'01_LowPolyScene','grass':'02_Grass','chain':'03_Chain','landscape':'04_Landscape'}
name=names[kind]
bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene;s.name=name
def collection(n):
 c=bpy.data.collections.new(n);s.collection.children.link(c);return c
main=collection('01 | Model');studio=collection('90 | Camera and lighting')
def move(o,c):
 for old in list(o.users_collection):old.objects.unlink(o)
 c.objects.link(o);return o
def active(o):
 bpy.ops.object.select_all(action='DESELECT');o.select_set(True);bpy.context.view_layer.objects.active=o
def mesh(n,v,f,mat=None,c=None):
 me=bpy.data.meshes.new(n);me.from_pydata(v,[],f);me.update();o=bpy.data.objects.new(n,me);(c or main).objects.link(o)
 if mat:me.materials.append(mat)
 return o
def mat(n,col,rough=.65,metal=0):
 m=bpy.data.materials.new(n);m.diffuse_color=(*col,1);m.use_nodes=True;p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*col,1);p.inputs['Roughness'].default_value=rough;p.inputs['Metallic'].default_value=metal;return m
def primitive(n,loc,m,typ='cone',radius=.2,depth=.5,vertices=6,c=None):
 if typ=='cone':bpy.ops.mesh.primitive_cone_add(vertices=vertices,radius1=radius,radius2=0,depth=depth,location=loc)
 elif typ=='cylinder':bpy.ops.mesh.primitive_cylinder_add(vertices=vertices,radius=radius,depth=depth,location=loc)
 else:bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=1,radius=radius,location=loc)
 o=move(bpy.context.object,c or main);o.name=n;o.data.materials.append(m);return o
def floor(n,z,m,size=200,c=None):
 d=size/2;return mesh(n,[(-d,-d,z),(d,-d,z),(d,d,z),(-d,d,z)],[(0,1,2,3)],m,c or studio)
def aim(o,target):o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler()
def setup(pos,target,ortho,bg=(.15,.23,.32),res=(1400,1000),lights=1):
 s.render.engine='CYCLES';s.cycles.samples=32;s.cycles.use_denoising=True;s.render.resolution_x=res[0];s.render.resolution_y=res[1];s.render.resolution_percentage=100
 w=bpy.data.worlds.new('World | procedural background');w.use_nodes=True;nt=w.node_tree;nt.nodes.get('Background').inputs[0].default_value=(*bg,1);nt.nodes.get('Background').inputs[1].default_value=.45;s.world=w
 d=bpy.data.cameras.new('Camera');cam=bpy.data.objects.new('Camera',d);studio.objects.link(cam);cam.location=pos;aim(cam,target);d.type='ORTHO';d.ortho_scale=ortho;s.camera=cam
 for n,loc,power,color,sz in [('Key',(-5,-7,11),1800,(1,.88,.7),7),('Fill',(7,-1,8),1000,(.7,.84,1),6),('Rim',(-2,8,10),1700,(1,.98,.9),5)]:
  d=bpy.data.lights.new(n,'AREA');d.energy=power*lights;d.color=color;d.shape='DISK';d.size=sz;o=bpy.data.objects.new(n,d);studio.objects.link(o);o.location=loc;aim(o,target)
def grid(n,side,size,height):
 v=[];f=[]
 for j in range(side):
  for i in range(side):
   x=size*(i/(side-1)-.5);y=size*(j/(side-1)-.5);v.append((x,y,height(x,y)))
 for j in range(side-1):
  for i in range(side-1):
   k=j*side+i;f.append((k,k+1,k+side+1,k+side))
 return mesh(n,v,f)
def gn(o,n,extra=None):
 g=bpy.data.node_groups.new(n,'GeometryNodeTree');g.interface.new_socket(name='Geometry',in_out='INPUT',socket_type='NodeSocketGeometry');g.interface.new_socket(name='Geometry',in_out='OUTPUT',socket_type='NodeSocketGeometry')
 if extra:extra(g)
 mod=o.modifiers.new(n,'NODES');mod.node_group=g
 return g,mod
def node(g,t,n,x,y):
 o=g.nodes.new(t);o.label=n;o.name=n;o.location=(x,y);o.width=190;return o
def socket(s,k):
 if isinstance(k,int):return s[k]
 candidates=[x for x in s if x.name==k and x.enabled and not getattr(x,'is_unavailable',False)]
 return candidates[0] if candidates else s[k]
def link(g,a,output,b,inp):g.links.new(socket(a.outputs,output),socket(b.inputs,inp))
def val(n,k,v):socket(n.inputs,k).default_value=v
def label(o,requirements):o['Assignment']=requirements
def mixmath(g,op,n,x,y,a=None,b=None):
 o=node(g,'ShaderNodeMath',n,x,y);o.operation=op
 if a is not None:val(o,0,a)
 if b is not None:val(o,1,b)
 return o
def save(o,info):
 active(o)
 for screen in bpy.data.screens:
  for a in screen.areas:
   if a.type=='VIEW_3D':
    a.spaces.active.region_3d.view_perspective='CAMERA';a.spaces.active.shading.color_type='MATERIAL'
 s['Assignment']=info
 bpy.ops.wm.save_as_mainfile(filepath=os.path.join(out,name+'.blend'),compress=True)
 print('SAVED',name,flush=True)
if kind=='lowpoly':
 green=mat('01 Meadow',(.18,.38,.085));dark=mat('02 Forest green',(.065,.23,.09));gold=mat('03 Dry grass',(.42,.46,.16));rock=mat('04 Granite',(.34,.32,.29));snow=mat('05 Snow',(.84,.90,.94));earth=mat('06 Cut earth',(.20,.11,.065));water=mat('07 Lake',(.035,.29,.39),.22)
 def h(x,y):
  return .12+2.65*exp(-((x+2.3)**2/2.4+(y-1.8)**2/3.6))+1.9*exp(-((x-1.4)**2/2.1+(y-2.2)**2/2.8))+.65*exp(-((x-2.9)**2/2.8+(y+.2)**2/2.0))+.28*exp(-((x+2.7)**2/3+(y+1.4)**2/3))+.075*sin(x*5+y*2)*cos(y*4-x*2)
 N=43;size=9
 terrain=grid('Terrain | editable hills',N,size,h)
 for m in [green,dark,gold,rock,snow,earth]:terrain.data.materials.append(m)
 active(terrain);bpy.ops.object.mode_set(mode='EDIT');bpy.ops.mesh.select_all(action='SELECT');bpy.ops.mesh.vertices_smooth(factor=.32,repeat=2);bpy.ops.mesh.quads_convert_to_tris(quad_method='BEAUTY',ngon_method='BEAUTY');bpy.ops.object.mode_set(mode='OBJECT')
 sculpt_status='Sculpt mode not yet tested'
 # Exercise Sculpt Mode without claiming manual brush strokes. Surface shape is generated from hills.
 try:
  bpy.ops.object.mode_set(mode='SCULPT');sculpt_status='Entered Sculpt Mode; hills formed by procedural vertices and Edit Mode smoothing; no interactive brush strokes'
  bpy.ops.object.mode_set(mode='OBJECT')
 except Exception as e:
  sculpt_status=str(e)
  if terrain.mode!='OBJECT':bpy.ops.object.mode_set(mode='OBJECT')
 for p in terrain.data.polygons:
  z=p.center.z;p.use_smooth=False;p.material_index=4 if z>2.25 else 3 if z>1.48 else 2 if z>.68 else (1 if random.random()<.18 else 0)
 d=terrain.modifiers.new('Decimate | retain 32 percent','DECIMATE');d.ratio=.32
 # Flat cut-edge base, independent of decimated upper mesh
 vs=[];fs=[];edge=[(i,0) for i in range(N)]+[(N-1,j) for j in range(1,N)]+[(i,N-1) for i in reversed(range(N-1))]+[(0,j) for j in reversed(range(1,N-1))]
 for i,j in edge:
  x=size*(i/(N-1)-.5);y=size*(j/(N-1)-.5);vs.extend([(x,y,h(x,y)),(x,y,-.30)])
 for i in range(len(edge)):
  a=i*2;b=((i+1)%len(edge))*2;fs.append((a,a+1,b+1,b))
 mesh('Exposed soil edge',vs,fs,earth)
 # Water covers naturally low valley in front; polygon contour
 cx,cy=.5,-2.2;v=[(cx,cy,.34)]
 for i in range(48):
  a=2*pi*i/48;r=1+.08*sin(5*a)+.06*cos(3*a);v.append((cx+1.8*r*cos(a),cy+1.14*r*sin(a),.34))
 mesh('Lake in valley',v,[(0,i+1,(i+1)%48+1) for i in range(48)],water)
 props=collection('02 | Faceted forest and stones')
 points=[]
 for i in range(160):
  x=random.uniform(-4.1,4.1);y=random.uniform(-4.1,4.1);z=h(x,y)
  if ((x-cx)/2)**2+((y-cy)/1.35)**2<1.15 or z>1.35 or any((x-a)**2+(y-b)**2<.36**2 for a,b in points):continue
  points.append((x,y));ht=random.uniform(.34,.66);primitive('Pine trunk',(x,y,z+.10),earth,'cylinder',.045,.23,5,props)
  for k in range(3):primitive('Pine crown',(x,y,z+.19+ht*(.35+k*.28)),dark if k==0 else green,'cone',ht*(.42-.085*k),ht*.67,5,props)
  if len(points)>=40:break
 for i in range(14):
  x=random.uniform(-4,4);y=random.uniform(.1,4);o=primitive('Faceted stone',(x,y,h(x,y)+.03),rock,'ico',random.uniform(.10,.23),c=props);o.scale.z=.65
 floor('Studio background',-.32,mat('Background slate',(.12,.18,.23)))
 setup((10,-13,12),(0,0,.65),13.5)
 terrain['Sculpt status']=sculpt_status;terrain['Original triangles']=len(terrain.data.polygons);label(terrain,'Edit Mode; flat shading; Decimate; World nodes; render; Sculpt Mode attempted')
 save(terrain,'Low Poly hills with flat materials, Edit Mode, Decimate, World and render. '+sculpt_status)
elif kind=='grass':
 ground=grid('Grass_BasePlane | painted density',65,8,lambda x,y:.09*sin(x*1.2)*cos(y*.9))
 soil=mat('Soil | moss',(.14,.18,.06));ground.data.materials.append(soil)
 vg=ground.vertex_groups.new(name='GrassMask')
 for v in ground.data.vertices:
  x,y,z=v.co;path=abs(x-.65*sin(y*1.25));w=max(0,min(1,(path-.35)/.85));w*=max(0,min(1,(4-max(abs(x),abs(y)))/.35));w*=.68+.32*(.5+.5*sin(x*1.9+y*.8));vg.add([v.index],w,'REPLACE')
 ground.vertex_groups.active_index=vg.index
 sources=collection('02 | Three blade variants (instance sources)')
 # Source mesh positions outside the camera; Collection Info resets children.
 for k,(color,ht) in enumerate([((.08,.29,.035),.37),((.21,.42,.055),.49),((.36,.48,.09),.29)]):
  m=mat('Blade variant %d'%(k+1),color,.68);verts=[];faces=[]
  for j in range(5+k):
   a=2*pi*j/(5+k)+k*.5;h=ht*random.uniform(.65,1.2);w=.026+random.random()*.018;start=len(verts)
   for t in (0,.23,.48,.72,.91,1):
    bend=h*.50*t*t;x=bend*cos(a);y=bend*sin(a);half=w*(1-t)**.72+.001
    verts.extend([(x-half*sin(a),y+half*cos(a),h*t),(x+half*sin(a),y-half*cos(a),h*t)])
   for j2 in range(5):
    b=start+j2*2;faces.append((b,b+1,b+3,b+2))
  o=mesh('Variant %d | bent blade tuft'%(k+1),verts,faces,m,sources);o.location=(30+k*2,0,0)
 g,mod=gn(ground,'GN | Weighted grass distribution')
 i=node(g,'NodeGroupInput','Base plane',-900,200);outn=node(g,'NodeGroupOutput','Ground and grass',1000,180)
 attr=node(g,'GeometryNodeInputNamedAttribute','GrassMask vertex weights',-900,-100);attr.data_type='FLOAT';val(attr,'Name','GrassMask')
 mul=mixmath(g,'MULTIPLY','Weight x density',-660,-100,b=130);link(g,attr,'Attribute',mul,0)
 dist=node(g,'GeometryNodeDistributePointsOnFaces','Distribute Points on Faces',-410,180);dist.distribute_method='RANDOM';link(g,i,'Geometry',dist,'Mesh');link(g,mul,0,dist,'Density')
 coll=node(g,'GeometryNodeCollectionInfo','Three distinct grass tufts',-430,-130);val(coll,'Collection',sources);val(coll,'Separate Children',True);val(coll,'Reset Children',True)
 rand=node(g,'FunctionNodeRandomValue','Choose variant 0-2',-420,-400);rand.data_type='INT';val(rand,'Min',0);val(rand,'Max',2)
 inst=node(g,'GeometryNodeInstanceOnPoints','Instance grass on points',-100,180);val(inst,'Pick Instance',True);link(g,dist,'Points',inst,'Points');link(g,dist,'Rotation',inst,'Rotation');link(g,coll,'Instances',inst,'Instance');link(g,rand,'Value',inst,'Instance Index')
 randscale=node(g,'FunctionNodeRandomValue','Vary size',-100,-260);randscale.data_type='FLOAT';val(randscale,'Min',.65);val(randscale,'Max',1.25);link(g,randscale,'Value',inst,'Scale')
 rz=node(g,'FunctionNodeRandomValue','Random local Z rotation',-100,-520);rz.data_type='FLOAT';val(rz,'Min',0);val(rz,'Max',2*pi)
 comb=node(g,'ShaderNodeCombineXYZ','Z rotation',140,-240);link(g,rz,'Value',comb,'Z')
 rotate=node(g,'GeometryNodeRotateInstances','Rotate each tuft',350,180);val(rotate,'Local Space',True);link(g,inst,'Instances',rotate,'Instances');link(g,comb,'Vector',rotate,'Rotation')
 join=node(g,'GeometryNodeJoinGeometry','Keep base visible',730,180);link(g,i,'Geometry',join,'Geometry');link(g,rotate,'Instances',join,'Geometry');link(g,join,'Geometry',outn,'Geometry')
 active(ground)
 wp='Vertex weights authored programmatically; inspect GrassMask in Weight Paint'
 try:
  bpy.ops.object.mode_set(mode='WEIGHT_PAINT');bpy.ops.object.mode_set(mode='OBJECT');wp+='; entered Weight Paint mode'
 except Exception as e:
  wp+='; mode error: '+str(e)
  if ground.mode!='OBJECT':bpy.ops.object.mode_set(mode='OBJECT')
 ground['Weight Paint status']=wp
 floor('Background',-.15,mat('Neutral studio',(.095,.12,.13)))
 setup((8,-10,10),(0,0,.1),11.7)
 label(ground,'Distribute Points on Faces reads GrassMask; three variant meshes; randomized scale and orientation')
 save(ground,wp)
elif kind=='chain':
 metal=mat('Chain | brushed steel',(.23,.29,.34),.29,.82)
 cu=bpy.data.curves.new('Bezier path','CURVE');cu.dimensions='3D';cu.resolution_u=32
 sp=cu.splines.new('BEZIER');pts=[(-4,-1,.15),(-2.5,1.15,.25),(-.6,1.15,.8),(1,-.6,.6),(2.9,-1,.22),(4,.7,.25)];sp.bezier_points.add(len(pts)-1)
 for p,co in zip(sp.bezier_points,pts):p.co=co;p.handle_left_type='AUTO';p.handle_right_type='AUTO'
 o=bpy.data.objects.new('Chain | Bezier generator',cu);main.objects.link(o)
 g,mod=gn(o,'GN | Chain links from Bezier')
 i=node(g,'NodeGroupInput','Original editable Bezier',-900,380)
 points=node(g,'GeometryNodeCurveToPoints','Even distance along path',-650,380);points.mode='LENGTH';val(points,'Length',.43);link(g,i,'Geometry',points,'Curve')
 circle=node(g,'GeometryNodeCurvePrimitiveCircle','Link centerline',-900,-30);circle.mode='RADIUS';val(circle,'Resolution',48);val(circle,'Radius',1)
 tr=node(g,'GeometryNodeTransform','Ellipse in local XZ plane',-650,-30);val(tr,'Scale',(.205,.345,1));val(tr,'Rotation',(pi/2,0,0));link(g,circle,'Curve',tr,'Geometry')
 profile=node(g,'GeometryNodeCurvePrimitiveCircle','Round metal wire',-650,-320);profile.mode='RADIUS';val(profile,'Resolution',12);val(profile,'Radius',.052)
 ct=node(g,'GeometryNodeCurveToMesh','Link tube made in nodes',-380,-30);link(g,tr,'Geometry',ct,'Curve');link(g,profile,'Curve',ct,'Profile Curve')
 sm=node(g,'GeometryNodeSetShadeSmooth','Smooth metal tube',-130,-30);link(g,ct,'Mesh',sm,'Geometry')
 material=node(g,'GeometryNodeSetMaterial','Steel',110,-30);val(material,'Material',metal);link(g,sm,'Geometry',material,'Geometry')
 inst=node(g,'GeometryNodeInstanceOnPoints','Place links along tangent',110,380);link(g,points,'Points',inst,'Points');link(g,points,'Rotation',inst,'Rotation');link(g,material,'Geometry',inst,'Instance')
 index=node(g,'GeometryNodeInputIndex','Link index',-380,-360);modulo=mixmath(g,'MODULO','Even / odd',-130,-360,b=2);link(g,index,'Index',modulo,0);angle=mixmath(g,'MULTIPLY','Alternate 90 degrees',110,-360,b=pi/2);link(g,modulo,0,angle,0)
 combine=node(g,'ShaderNodeCombineXYZ','Around tangent (local Z)',350,-260);link(g,angle,0,combine,'Z')
 rotate=node(g,'GeometryNodeRotateInstances','Interlock adjacent links',380,380);val(rotate,'Local Space',True);link(g,inst,'Instances',rotate,'Instances');link(g,combine,'Vector',rotate,'Rotation')
 realize=node(g,'GeometryNodeRealizeInstances','Final chain geometry',650,380);link(g,rotate,'Instances',realize,'Geometry')
 outn=node(g,'NodeGroupOutput','Only generated links',900,380);link(g,realize,'Geometry',outn,'Geometry')
 # No external mesh, ground, collection-info or secondary modifier; only camera and lighting.
 setup((1,-8,11),(0,0,.3),10.5,bg=(.19,.23,.29),res=(1500,950),lights=1.4)
 label(o,'Bezier source; Curve to Points; link from Curve Circle and Curve to Mesh; alternating 90 degree rotation; only Geometry Nodes')
 save(o,'Chain generated entirely in one Geometry Nodes modifier on an editable Bezier. No auxiliary geometry objects.')
elif kind=='landscape':
 o=grid('Landscape_BasePlane',121,10,lambda x,y:0)
 m=mat('Terrain | height attribute',(.28,.38,.13),.82)
 nt=m.node_tree;p=nt.nodes.get('Principled BSDF');p.location=(350,120)
 a=nt.nodes.new('ShaderNodeAttribute');a.attribute_name='terrain_height';a.label='Geometry Nodes output attribute';a.location=(-550,120)
 ramp=nt.nodes.new('ShaderNodeValToRGB');ramp.location=(-240,120);ramp.label='Height bands'
 cr=ramp.color_ramp;cr.elements[0].position=0;cr.elements[0].color=(.035,.13,.055,1);cr.elements[1].position=1;cr.elements[1].color=(.93,.95,1,1)
 for t,c in [(.23,(.10,.29,.075,1)),(.42,(.35,.47,.14,1)),(.59,(.45,.34,.19,1)),(.74,(.34,.34,.35,1)),(.88,(.76,.78,.81,1))]:cr.elements.new(t).color=c
 nt.links.new(a.outputs['Fac'],ramp.inputs['Fac']);nt.links.new(ramp.outputs['Color'],p.inputs['Base Color'])
 o.data.materials.append(m)
 def extra(g):
  sock=g.interface.new_socket(name='Terrain Height',in_out='OUTPUT',socket_type='NodeSocketFloat');sock.attribute_domain='POINT'
 g,mod=gn(o,'GN | Texture displacement and height output',extra)
 i=node(g,'NodeGroupInput','Subdivided base plane',-950,350)
 pos=node(g,'GeometryNodeInputPosition','Vertex coordinates',-950,0)
 noise=node(g,'ShaderNodeTexNoise','Procedural terrain texture',-700,0);val(noise,'Scale',.37);val(noise,'Detail',4);val(noise,'Roughness',.58);link(g,pos,'Position',noise,'Vector')
 remap=node(g,'ShaderNodeMapRange','Noise to elevation 0-3.6',-430,0);val(remap,'From Min',.2);val(remap,'From Max',.8);val(remap,'To Min',0);val(remap,'To Max',3.6);link(g,noise,'Fac',remap,'Value')
 combine=node(g,'ShaderNodeCombineXYZ','Vertical offset only',-150,0);link(g,remap,'Result',combine,'Z')
 dis=node(g,'GeometryNodeSetPosition','Displace plane vertices',100,350);link(g,combine,'Vector',dis,'Offset')
 norm=node(g,'ShaderNodeMapRange','Elevation to color attribute',-150,-300);val(norm,'From Min',0);val(norm,'From Max',3.6);val(norm,'To Min',0);val(norm,'To Max',1);link(g,remap,'Result',norm,'Value')
 store=node(g,'GeometryNodeStoreNamedAttribute','Named height for shader',350,350);store.data_type='FLOAT';store.domain='POINT';val(store,'Name','terrain_height');link(g,i,'Geometry',store,'Geometry');link(g,norm,'Result',store,'Value')
 sm=node(g,'GeometryNodeSetShadeSmooth','Smooth surface normals',590,350);link(g,store,'Geometry',dis,'Geometry');link(g,dis,'Geometry',sm,'Geometry')
 setmat=node(g,'GeometryNodeSetMaterial','Material reads attribute',830,350);val(setmat,'Material',m);link(g,sm,'Geometry',setmat,'Geometry')
 outn=node(g,'NodeGroupOutput','Geometry + output height field',1080,350);link(g,setmat,'Geometry',outn,'Geometry');height_attr=node(g,'GeometryNodeInputNamedAttribute','Read stored original elevation',830,-100);height_attr.data_type='FLOAT';val(height_attr,'Name','terrain_height');link(g,height_attr,'Attribute',outn,'Terrain Height')
 for item in g.interface.items_tree:
  if item.item_type=='SOCKET' and item.in_out=='OUTPUT' and item.name=='Terrain Height':mod[item.identifier+'_attribute_name']='terrain_height'
 floor('Studio ground',-.03,mat('Neutral ground',(.12,.16,.19)))
 setup((10,-13,12),(0,0,1.1),14)
 label(o,'Noise -> Map Range -> Set Position; normalized height output and Store Named Attribute; Shader Attribute -> ColorRamp')
 save(o,'Procedural geometry displacement and transfer of height to shader through output attribute.')
