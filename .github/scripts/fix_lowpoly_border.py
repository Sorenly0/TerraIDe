import bpy, math, json
from mathutils import Vector, Quaternion
from mathutils.bvhtree import BVHTree
from collections import Counter
s=bpy.context.scene;t=s.objects['Low Poly'];grass=s.objects['Участок травы']
def dg():
 bpy.context.view_layer.update();return bpy.context.evaluated_depsgraph_get()
def count():return sum(1 for i in dg().object_instances if i.is_instance and i.parent and i.parent.original==grass)
num=count();assert num>100,num
ci=next(n for m in grass.modifiers if m.type=='NODES' for n in m.node_group.nodes if n.bl_idname=='GeometryNodeCollectionInfo')
source=ci.inputs['Collection'].default_value;assert len(source.all_objects)==3
for o in list(source.all_objects):
 o.hide_set(True);o.hide_render=True
assert count()==num,(num,count())
d=next(m for m in t.modifiers if m.type=='DECIMATE');d.decimate_type='UNSUBDIV';d.iterations=2
for m in list(t.modifiers):
 if m.type=='NODES' and m.name.startswith('Ровная сетка'):t.modifiers.remove(m)
original_count=len(t.data.polygons);ev=t.evaluated_get(dg());me=ev.to_mesh();reduced_count=len(me.polygons);ev.to_mesh_clear();assert reduced_count<original_count
materials=list(t.data.materials)
g=bpy.data.node_groups.new('Low Poly — ровная сетка после Decimate','GeometryNodeTree')
g.interface.new_socket(name='Geometry',in_out='INPUT',socket_type='NodeSocketGeometry');g.interface.new_socket(name='Geometry',in_out='OUTPUT',socket_type='NodeSocketGeometry')
def node(typ,label,x,y):
 n=g.nodes.new(typ);n.label=label;n.location=(x,y);n.width=190;return n
def link(a,k,b,j):g.links.new(a.outputs[k],b.inputs[j])
gi=node('NodeGroupInput','Рельеф после Decimate',-1040,440)
grid=node('GeometryNodeMeshGrid','Ровные квадраты 21 × 21',-1040,30)
grid.inputs['Size X'].default_value=8.84;grid.inputs['Size Y'].default_value=8.84;grid.inputs['Vertices X'].default_value=22;grid.inputs['Vertices Y'].default_value=22
pos=node('GeometryNodeInputPosition','Координаты сетки',-1040,-300)
vm=node('ShaderNodeVectorMath','Небольшой отступ для лучей',-790,-300);vm.operation='SCALE';vm.inputs['Scale'].default_value=.97;link(pos,'Position',vm,0)
add=node('ShaderNodeVectorMath','Начало луча над рельефом',-540,-300);add.operation='ADD';add.inputs[1].default_value=(0,0,20);link(vm,'Vector',add,0)
ray=node('GeometryNodeRaycast','Высота и материал рельефа',-290,120);ray.data_type='INT';ray.inputs['Interpolation'].default_value='Nearest';link(gi,'Geometry',ray,'Target Geometry');link(add,'Vector',ray,'Source Position');ray.inputs['Ray Direction'].default_value=(0,0,-1);ray.inputs['Ray Length'].default_value=100
mi=node('GeometryNodeInputMaterialIndex','Материал исходной грани',-540,410);link(mi,'Material Index',ray,'Attribute')
sep=node('ShaderNodeSeparateXYZ','Высота Z',-40,-180);link(ray,'Hit Position',sep,'Vector')
comb=node('ShaderNodeCombineXYZ','Смещение только по Z',200,-180);link(sep,'Z',comb,'Z')
prev=grid;outkey='Mesh'
for k,mat in enumerate(materials):
 if mat is None:continue
 cmp=node('FunctionNodeCompare','Индекс материала '+str(k),k*240,720);cmp.data_type='INT';cmp.operation='EQUAL';g.links.new(ray.outputs['Attribute'],next(x for x in cmp.inputs if x.identifier=='A_INT'));next(x for x in cmp.inputs if x.identifier=='B_INT').default_value=k
 sm=node('GeometryNodeSetMaterial',mat.name,k*240,360);sm.inputs['Material'].default_value=mat;link(prev,outkey,sm,'Geometry');link(cmp,'Result',sm,'Selection');prev=sm;outkey='Geometry'
setp=node('GeometryNodeSetPosition','Перенос высоты на квадраты',len(materials)*240+40,360);link(prev,outkey,setp,'Geometry');link(comb,'Vector',setp,'Offset')
go=node('NodeGroupOutput','Ровный край без треугольников',len(materials)*240+310,360);link(setp,'Geometry',go,'Geometry')
mod=t.modifiers.new('Ровная сетка после Decimate','NODES');mod.node_group=g
try:t.modifiers.active=mod
except Exception:pass
ev=t.evaluated_get(dg());me=ev.to_mesh();v=[x.co.copy() for x in me.vertices];f=[tuple(p.vertices) for p in me.polygons];matids=[p.material_index for p in me.polygons];ev.to_mesh_clear()
assert len(f)==441 and all(len(p)==4 for p in f),len(f)
areas=[abs(sum(v[a].x*v[b].y-v[b].x*v[a].y for a,b in zip(p,p[1:]+p[:1])))*.5 for p in f];assert min(areas)>.15 and max(areas)/min(areas)<1.01
assert max(p.z for p in v)-min(p.z for p in v)>1 and min(p.z for p in v)>-.15
world=ev.matrix_world.copy();inv=world.inverted();cnt=Counter(tuple(sorted((a,b))) for p in f for a,b in zip(p,p[1:]+p[:1]));boundary=[e for e,c in cnt.items() if c==1];assert len(boundary)==84
edge=s.objects['Грунт'];old=edge.data;bottom=min((edge.matrix_world@vv.co).z for vv in old.vertices);einv=edge.matrix_world.inverted();vs=[];fs=[];ids={}
def vertex(i,lower):
 key=(i,lower)
 if key not in ids:
  p=world@v[i]
  if lower:p.z=bottom
  ids[key]=len(vs);vs.append(einv@p)
 return ids[key]
for p in f:
 for a,b in zip(p,p[1:]+p[:1]):
  if cnt[tuple(sorted((a,b)))]==1:fs.append((vertex(b,False),vertex(a,False),vertex(a,True),vertex(b,True)))
mesh=bpy.data.meshes.new('Грунт — ровный контур');mesh.from_pydata(vs,[],fs);mesh.update()
for m in old.materials:mesh.materials.append(m)
edge.data=mesh
bvh=BVHTree.FromPolygons(v,f,all_triangles=False)
def surface(x,y):
 p,n,idx,dist=bvh.ray_cast(inv@Vector((x,y,100)),inv.to_3x3()@Vector((0,0,-1)),200)
 if p is None:return None
 return world@p,(world.to_3x3().inverted().transposed()@n).normalized()
rocks=[o for o in s.objects if o.type=='MESH' and o.name.startswith('Камень')];trunks=[o for o in s.objects if o.type=='MESH' and o.name.startswith('Ствол')];crowns=[o for o in s.objects if o.type=='MESH' and o.name.startswith('Крона')]
for k,o in enumerate(rocks):
 mw=o.matrix_world.copy();p=mw.translation;hit=surface(p.x,p.y)
 if hit:
  loc,n=hit;q=n.to_track_quat('Z','Y')@Quaternion((0,0,1),k*2.399963);scale=mw.to_scale();mw=q.to_matrix().to_4x4()
  for i in range(3):
   for j in range(3):mw[j][i]*=scale[i]
  mw.translation=loc-n*(min(x.co.z for x in o.data.vertices)*scale.z+.015);o.matrix_world=mw
for o in trunks:
 mw=o.matrix_world.copy();p=mw.translation.copy();hit=surface(p.x,p.y)
 if hit:
  dz=hit[0].z-min((mw@x.co).z for x in o.data.vertices)-.01;mw.translation.z+=dz;o.matrix_world=mw
  for c in crowns:
   cm=c.matrix_world.copy()
   if abs(cm.translation.x-p.x)<.001 and abs(cm.translation.y-p.y)<.001:cm.translation.z+=dz;c.matrix_world=cm
bpy.context.view_layer.update();assert count()==num
bpy.ops.object.select_all(action='DESELECT');t.select_set(True);bpy.context.view_layer.objects.active=t
report={'quads':len(f),'evaluated_faces':len(f),'border_segments':len(boundary),'area_ratio':max(areas)/min(areas),'decimate_input':original_count,'decimate_output':reduced_count,'grass_instances':num,'hidden_sources':len(source.all_objects),'node_group':g.name,'height_range':[min(p.z for p in v),max(p.z for p in v)],'material_indices':sorted(set(matids))}
s['Low Poly border verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True);print('FINAL',json.dumps(report,ensure_ascii=False),flush=True)
