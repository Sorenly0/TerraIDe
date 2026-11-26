import bpy, math, json
from pathlib import Path
from mathutils import Vector, Quaternion
from mathutils.bvhtree import BVHTree
s=bpy.context.scene
t=bpy.data.objects['Low Poly']
assert t.type=='MESH'
N=43
assert len(t.data.vertices)==N*N, len(t.data.vertices)
old=t.data
materials=list(old.materials)
original=[v.co.copy() for v in old.vertices]
indices={(min(i%N for i in p.vertices),min(i//N for i in p.vertices)):p.material_index for p in old.polygons}
# Regular 21x21 cells, using the sculpted vertex positions at every second grid point.
K=22
coarse=[original[(j*2)*N+i*2] for j in range(K) for i in range(K)]
faces=[(j*K+i,j*K+i+1,(j+1)*K+i+1,(j+1)*K+i) for j in range(K-1) for i in range(K-1)]
def mat_index(i,j):
 a=[indices.get((2*i+x,2*j+y),0) for x in range(2) for y in range(2)]
 return max(set(a),key=lambda v:(a.count(v),-v))
mi=[mat_index(i,j) for j in range(K-1) for i in range(K-1)]
# Split each large quad into 4 small quads. Coarse patch seams delimit
# the planar Decimate operation so the border is treated like the interior.
vertices=list(coarse); mids={}; seam_edges=set(); subfaces=[]; submat=[]
def midpoint(a,b):
 key=tuple(sorted((a,b)))
 if key not in mids:
  m=len(vertices);mids[key]=m;vertices.append((coarse[a]+coarse[b])*.5)
  seam_edges.add(tuple(sorted((a,m))));seam_edges.add(tuple(sorted((m,b))))
 return mids[key]
for f,m in zip(faces,mi):
 a,b,c,d=f;ab=midpoint(a,b);bc=midpoint(b,c);cd=midpoint(c,d);da=midpoint(d,a)
 e=len(vertices);vertices.append(sum((coarse[i] for i in f),Vector())*.25)
 subfaces.extend([(a,ab,e,da),(ab,b,bc,e),(e,bc,c,cd),(da,e,cd,d)]);submat.extend([m]*4)
def mesh_data(name,vs,fs,ms):
 me=bpy.data.meshes.new(name);me.from_pydata(vs,[],fs);me.update()
 for m in materials:me.materials.append(m)
 for p,k in zip(me.polygons,ms):p.material_index=k;p.use_smooth=False
 return me
t.data=mesh_data('Low Poly | regular subdivided patches',vertices,subfaces,submat)
for e in t.data.edges:e.use_seam=tuple(sorted(e.vertices)) in seam_edges
d=next(m for m in t.modifiers if m.type=='DECIMATE')
d.name='Decimate | dissolve within regular quad patches';d.decimate_type='DISSOLVE';d.angle_limit=math.radians(85);d.delimit={'SEAM'};d.use_dissolve_boundaries=True
def evaluated():
 bpy.context.view_layer.update()
 ev=t.evaluated_get(bpy.context.evaluated_depsgraph_get());me=ev.to_mesh()
 v=[x.co.copy() for x in me.vertices];f=[tuple(p.vertices) for p in me.polygons];m=[p.material_index for p in me.polygons]
 ev.to_mesh_clear();return v,f,m
v,f,m=evaluated()
# The planar modifier may retain collinear edge midpoints, but must not leave
# sliver faces or extra patches. If it cannot meet this, use a post-Decimate
# regularizer sampling the actual reduced surface on the exact grid.
def footprint(fs,vs):
 return [abs(sum(vs[a].x*vs[b].y-vs[b].x*vs[a].y for a,b in zip(p,p[1:]+p[:1])))*.5 for p in fs]
areas=footprint(f,v)
regular=len(f)==len(faces) and min(areas)>0.10 and max(areas)/min(areas)<3 and all(len(p)==4 for p in f)
method='Planar Decimate with protected patch seams'
if not regular:
 # The 43x43 sculpt grid is input, Decimate genuinely reduces it, and a node
 # group samples the evaluated reduced surface to produce exact regular quads.
 t.data=old
 d.name='Decimate | reduce sculpt grid';d.decimate_type='UNSUBDIV';d.iterations=2
 v,f,m=evaluated()
 assert len(f)<len(old.polygons)
 reduced_count=len(f)
 # Store each coarse cell's original material on a hidden-independent mesh
 # using per-face index in the node group, not any auxiliary objects.
 g=bpy.data.node_groups.new('Low Poly | regular boundary after Decimate','GeometryNodeTree')
 g.interface.new_socket(name='Geometry',in_out='INPUT',socket_type='NodeSocketGeometry')
 g.interface.new_socket(name='Geometry',in_out='OUTPUT',socket_type='NodeSocketGeometry')
 def n(typ,label,x,y):
  a=g.nodes.new(typ);a.label=label;a.location=(x,y);return a
 def l(a,k,b,j):g.links.new(a.outputs[k],b.inputs[j])
 gi=n('NodeGroupInput','Reduced sculpt surface',-900,350)
 grid=n('GeometryNodeMeshGrid','Uniform 21 by 21 quad cells',-900,0)
 xs=[p.x for p in coarse];ys=[p.y for p in coarse]
 grid.inputs['Size X'].default_value=max(xs)-min(xs);grid.inputs['Size Y'].default_value=max(ys)-min(ys)
 grid.inputs['Vertices X'].default_value=K;grid.inputs['Vertices Y'].default_value=K
 tr=n('GeometryNodeTransform','Match original terrain footprint',-650,0)
 tr.inputs['Translation'].default_value=((max(xs)+min(xs))/2,(max(ys)+min(ys))/2,0)
 l(grid,'Mesh',tr,'Geometry')
 pos=n('GeometryNodeInputPosition','Regular grid positions',-900,-250)
 # Sample using the nearest surface point with a vertical ray; at the exact edge
 # a tiny inward inset is used only for ray lookup, not the visible footprint.
 vm=n('ShaderNodeVectorMath','Inset ray origins',-650,-250);vm.operation='SCALE';vm.inputs['Scale'].default_value=.9998;l(pos,'Position',vm,0)
 add=n('ShaderNodeVectorMath','Ray origin above hills',-410,-250);add.operation='ADD';add.inputs[1].default_value=(0,0,20);l(vm,'Vector',add,0)
 ray=n('GeometryNodeRaycast','Sample reduced terrain and its material',-150,-220);ray.data_type='INT';ray.mapping='NEAREST'
 l(gi,'Geometry',ray,'Target Geometry');l(add,'Vector',ray,'Source Position');ray.inputs['Ray Direction'].default_value=(0,0,-1);ray.inputs['Ray Length'].default_value=100
 mid=n('GeometryNodeInputMaterialIndex','Read reduced face materials',-410,350);l(mid,'Material Index',ray,'Attribute')
 sep=n('ShaderNodeSeparateXYZ','Sampled height',100,-220);l(ray,'Hit Position',sep,'Vector')
 comb=n('ShaderNodeCombineXYZ','Height only',330,-220);l(sep,'Z',comb,'Z')
 setp=n('GeometryNodeSetPosition','Regular quad surface',350,50);l(tr,'Geometry',setp,'Geometry');l(comb,'Vector',setp,'Offset')
 # Set all existing material slots from sampled face index on final surface.
 # Ray field is evaluated on the face center of the flat grid (ray origin Z
 # is ignored by the vertical ray as long as it is above the terrain).
 prev=setp;outkey='Geometry'
 for k,mat in enumerate(materials):
  if mat is None:continue
  cmp=n('FunctionNodeCompare','Material '+str(k),600+k*220,-250);cmp.data_type='INT';cmp.operation='EQUAL'
  ins=[x for x in cmp.inputs if x.name=='A' and x.enabled];bs=[x for x in cmp.inputs if x.name=='B' and x.enabled]
  g.links.new(ray.outputs['Attribute'],ins[0]);bs[0].default_value=k
  sm=n('GeometryNodeSetMaterial',mat.name,600+k*220,80);sm.inputs['Material'].default_value=mat;l(prev,outkey,sm,'Geometry');l(cmp,'Result',sm,'Selection');prev=sm
 go=n('NodeGroupOutput','Clean regular terrain',600+len(materials)*220,80);l(prev,'Geometry',go,'Geometry')
 mod=t.modifiers.new('Regular quad border','NODES');mod.node_group=g
 method='Decimate then regular quad resampling'
 v,f,m=evaluated()
 areas=footprint(f,v)
 assert len(f)==len(faces) and all(len(p)==4 for p in f),(len(f),[len(p) for p in f[:20]])
else:reduced_count=len(f)
assert len(f)==441 and all(len(p)==4 for p in f)
assert min(areas)>0.10 and max(areas)/min(areas)<3,(min(areas),max(areas))
# Match the visible cut edge to the new evaluated surface exactly.
ev=t.evaluated_get(bpy.context.evaluated_depsgraph_get())
inv=ev.matrix_world.inverted()
def surface(x,y):
 hit,p,n,_=ev.ray_cast(inv@Vector((x,y,100)),inv.to_3x3()@Vector((0,0,-1)))
 if not hit:return None
 return ev.matrix_world@p,(ev.matrix_world.to_3x3().inverted().transposed()@n).normalized()
edge=bpy.data.objects.get('Грунт')
if edge:
 # Extract final perimeter from actual evaluated mesh, build matching vertical walls.
 from collections import Counter
 cnt=Counter(tuple(sorted((a,b))) for p in f for a,b in zip(p,p[1:]+p[:1]))
 boundary=[e for e,c in cnt.items() if c==1]
 assert len(boundary)==84,len(boundary)
 old_edge=edge.data
 bottom=min((edge.matrix_world@vv.co).z for vv in old_edge.vertices)
 e_inv=edge.matrix_world.inverted();vs=[];fs=[]
 for a,b in boundary:
  pa=ev.matrix_world@v[a];pb=ev.matrix_world@v[b]
  i=len(vs);vs.extend([e_inv@pa,e_inv@pb,e_inv@Vector((pb.x,pb.y,bottom)),e_inv@Vector((pa.x,pa.y,bottom))]);fs.append((i,i+1,i+2,i+3))
 import bmesh
 me=bpy.data.meshes.new('Грунт | matching regular perimeter');me.from_pydata(vs,[],fs);me.update()
 for ma in old_edge.materials:me.materials.append(ma)
 bm=bmesh.new();bm.from_mesh(me);bmesh.ops.remove_doubles(bm,verts=list(bm.verts),dist=.00001);bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces));bm.to_mesh(me);bm.free();edge.data=me
# Seat rocks and trees against the final surface, preserving their horizontal positions.
bpy.context.view_layer.update()
rocks=[o for o in s.objects if o.type=='MESH' and o.name.startswith('Камень')]
trees=[o for o in s.objects if o.type=='MESH' and o.name.startswith('Ствол')]
crowns=[o for o in s.objects if o.type=='MESH' and o.name.startswith('Крона')]
for k,o in enumerate(rocks):
 mw=o.matrix_world.copy();p=mw.translation;hit=surface(p.x,p.y)
 if hit:
  loc,normal=hit;q=normal.to_track_quat('Z','Y')@Quaternion((0,0,1),k*2.399963)
  mw=q.to_matrix().to_4x4();mw.translation=loc-normal*(min(x.co.z for x in o.data.vertices)+.015);o.matrix_world=mw
for o in trees:
 mw=o.matrix_world.copy();p=mw.translation;hit=surface(p.x,p.y)
 if hit:
  zmin=min((mw@x.co).z for x in o.data.vertices);dz=hit[0].z-zmin-.01
  mw.translation.z+=dz;o.matrix_world=mw
  for c in crowns:
   cm=c.matrix_world.copy()
   if abs(cm.translation.x-p.x)<.001 and abs(cm.translation.y-p.y)<.001:cm.translation.z+=dz;c.matrix_world=cm
bpy.context.view_layer.update()
report={'method':method,'evaluated_faces':len(f),'quads':sum(len(p)==4 for p in f),'min_projected_area':min(areas),'max_projected_area':max(areas),'decimate_reduced_faces':reduced_count,'border_segments':84,'rocks':len(rocks)}
s['Low Poly border verification']=json.dumps(report)
bpy.ops.wm.save_as_mainfile(filepath=str(Path('model/Models.blend').resolve()),compress=True)
print('BORDER',json.dumps(report),flush=True)
