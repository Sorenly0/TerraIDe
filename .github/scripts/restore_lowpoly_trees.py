import bpy, math, random, json
from mathutils import Vector, Matrix
s=bpy.context.scene
t=s.objects['Low Poly']
assert [m.type for m in t.modifiers]==['DECIMATE','NODES']
assert all(x.name!='Высота' for x in t.modifiers[1].node_group.interface.items_tree)
assert t.parent==s.objects['Стол']
bpy.context.view_layer.update()
def snapshot(o):
 e=o.evaluated_get(bpy.context.evaluated_depsgraph_get());m=e.to_mesh()
 try:return (tuple(tuple(v.co) for v in m.vertices),tuple((tuple(p.vertices),p.material_index,p.use_smooth) for p in m.polygons),tuple(x.name if x else '' for x in m.materials))
 finally:e.to_mesh_clear()
before=snapshot(t)
old={o.name:(o.parent.name if o.parent else None,tuple(tuple(r) for r in o.matrix_world),tuple((m.type,m.name) for m in o.modifiers)) for o in s.objects}
ev=t.evaluated_get(bpy.context.evaluated_depsgraph_get())
vs=[Vector(v) for v in before[0]]
xmin,xmax=min(v.x for v in vs),max(v.x for v in vs)
ymin,ymax=min(v.y for v in vs),max(v.y for v in vs)
zmin,zmax=min(v.z for v in vs),max(v.z for v in vs)
span=min(xmax-xmin,ymax-ymin)
def mat(name,color):
 m=bpy.data.materials.get(name)
 if not m:
  m=bpy.data.materials.new(name);m.diffuse_color=(*color,1);m.use_nodes=True
  p=m.node_tree.nodes.get('Principled BSDF');p.inputs['Base Color'].default_value=(*color,1);p.inputs['Roughness'].default_value=.85
 return m
bark=mat('Кора',(.18,.075,.027))
greens=[mat('Хвоя',(.055,.22,.065)),mat('Хвоя светлая',(.095,.32,.08))]
def hit(x,y):
 ok,p,n,idx=ev.ray_cast(Vector((x,y,zmax+span)),Vector((0,0,-1)),distance=span*4)
 if ok:return p,n
 return None
# Keep both mountain peaks visible; use gently sloping lower areas with even spacing.
rng=random.Random(42)
candidates=[]
for j in range(17):
 for i in range(17):
  x=xmin+(xmax-xmin)*(.09+.82*(i+.5)/17);y=ymin+(ymax-ymin)*(.09+.82*(j+.5)/17)
  h=hit(x,y)
  if h is None:continue
  p,n=h
  if n.z>.78 and p.z<zmin+(zmax-zmin)*.65:
   candidates.append((p,n))
assert len(candidates)>=9
chosen=[]
for k in range(9):
 avail=[(p,n) for p,n in candidates if all((p.xy-q.xy).length>span*.13 for q in chosen)]
 assert avail
 p,n=max(avail,key=lambda q:(min(((q[0].xy-a.xy).length for a in chosen),default=span*.4)+rng.random()*span*.035))
 chosen.append(p.copy())
def tree_mesh(name,H,R):
 v=[];f=[];mi=[]
 def ring(rad,z,offset=0):
  ids=[]
  for i in range(6):
   a=2*math.pi*i/6+offset;ids.append(len(v));v.append((rad*math.cos(a),rad*math.sin(a),z))
  return ids
 def face(ids,m):f.append(tuple(ids));mi.append(m)
 a=ring(R*.20,-H*.045);b=ring(R*.17,H*.58)
 face(a[::-1],0);face(b,0)
 for i in range(6):face((a[i],a[(i+1)%6],b[(i+1)%6],b[i]),0)
 for z,rad,peak,m in [(H*.23,R,H*.78,1),(H*.49,R*.73,H,2)]:
  a=ring(rad,z,math.pi/6);face(a[::-1],m)
  tip=len(v);v.append((0,0,peak))
  for i in range(6):face((a[i],a[(i+1)%6],tip),m)
 mesh=bpy.data.meshes.new(name);mesh.from_pydata(v,[],f);mesh.update()
 for m in [bark,*greens]:mesh.materials.append(m)
 for p,i in zip(mesh.polygons,mi):p.material_index=i;p.use_smooth=False
 return mesh
coll=t.users_collection[0]
for i,p in enumerate(chosen,1):
 H=span*rng.uniform(.095,.13);R=H*.35
 name=f'Дерево {i}'
 o=bpy.data.objects.new(name,tree_mesh(name,H,R));coll.objects.link(o)
 o.parent=t;o.matrix_parent_inverse=Matrix.Identity(4);o.location=p;o.rotation_euler.z=rng.uniform(0,2*math.pi)
bpy.context.view_layer.update()
assert snapshot(t)==before
assert len(t.children)==9 and all(o.type=='MESH' and len(o.children)==0 and len(o.data.materials)==3 for o in t.children)
assert all((s.objects[n].parent.name if s.objects[n].parent else None,tuple(tuple(r) for r in s.objects[n].matrix_world),tuple((m.type,m.name) for m in s.objects[n].modifiers))==v for n,v in old.items())
s['Low Poly trees verification']=json.dumps({'count':9,'one_mesh_per_tree':True,'terrain_unchanged':True,'other_objects_unchanged':True},ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
print('VERIFIED: nine single-object trees on Low Poly, existing geometry preserved',flush=True)
