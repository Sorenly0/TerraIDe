import bpy, math, json
from mathutils import Vector, Matrix, Euler
s=bpy.context.scene
T=s.objects['Стол'];D=s.objects['Комод'];L=s.objects['Low Poly'];C=s.objects['Цепь'];G=s.objects['Трава'];P=s.objects['Участок травы'];H=s.objects['Ландшафт']
def update():bpy.context.view_layer.update();return bpy.context.evaluated_depsgraph_get()
def bounds(o,children=False,instances=False):
 dg=update();pts=[]
 for x in [o]+(list(o.children_recursive) if children else []):
  if x.type not in ('MESH','CURVE') or x.hide_get():continue
  e=x.evaluated_get(dg);m=e.to_mesh()
  if m:
   pts.extend(e.matrix_world@v.co for v in m.vertices);e.to_mesh_clear()
 if instances:
  for i in dg.object_instances:
   if i.is_instance and i.parent and i.parent.original==P:
    pts.extend(i.matrix_world@Vector(p) for p in i.object.bound_box)
 assert pts,o.name
 return Vector(tuple(min(p[j] for p in pts) for j in range(3))),Vector(tuple(max(p[j] for p in pts) for j in range(3)))
def instance_count():return sum(1 for i in update().object_instances if i.is_instance and i.parent and i.parent.original==P)
count=instance_count();assert count>100
weights=[tuple((g.group,g.weight) for g in v.groups) for v in P.data.vertices]
mod_types={o.name:tuple((m.type,m.node_group.name if m.type=='NODES' else '') for m in o.modifiers) for o in (L,C,P,H)}
def parent_keep(o,parent):
 mw=o.matrix_world.copy();o.parent=parent;o.matrix_parent_inverse=parent.matrix_world.inverted();o.matrix_world=mw;update()
def place(root,target,width,cx,cy,top,inst=False):
 lo,hi=bounds(target,instances=inst);c=(lo+hi)/2;fac=width/(hi.x-lo.x)
 transform=Matrix.Translation(Vector((cx,cy,top+.008)))@Matrix.Scale(fac,4)@Matrix.Translation(Vector((-c.x,-c.y,-lo.z)))
 root.matrix_world=transform@root.matrix_world;update()
 a,b=bounds(target,instances=inst);assert abs(a.z-(top+.008))<.003
top=bounds(T)[1].z;dt=bounds(D)[1].z
old_top_objects=[s.objects[n] for n in ['ЯТарелка','Снеговик','Ваза','Лампа','Бокал']]
old_local={o.name:tuple(tuple(row) for row in o.matrix_basis) for o in old_top_objects}
place(L,L,.84,-5.23,-1.94,top);place(C,C,1.19,-3.20,-3.40,top);place(G,P,1.26,-4.405,.80,dt,True);place(H,H,1.26,-4.405,2.47,dt)
for o,p in [(L,T),(C,T),(G,D),(H,D)]:parent_keep(o,p)
lo1,hi1=bounds(T);lo2,hi2=bounds(D)
center=Vector(((min(lo1.x,lo2.x)+max(hi1.x,hi2.x))/2,(min(lo1.y,lo2.y)+max(hi1.y,hi2.y))/2,0))
for o in (T,D):
 mw=o.matrix_world.copy();mw.translation-=center;o.matrix_world=mw
for o in s.objects:
 if o.type=='LIGHT':o.location-=center
update()
assert all(tuple(tuple(row) for row in o.matrix_basis)==old_local[o.name] for o in old_top_objects)
assert instance_count()==count
assert weights==[tuple((g.group,g.weight) for g in v.groups) for v in P.data.vertices]
assert mod_types=={o.name:tuple((m.type,m.node_group.name if m.type=='NODES' else '') for m in o.modifiers) for o in (L,C,P,H)}
lab_bounds={o.name:bounds(o,instances=o==P) for o in (L,C,P,H)}
for furn,objects in [(T,[L,C]),(D,[P,H])]:
 a,b=bounds(furn)
 for o in objects:
  lo,hi=lab_bounds[o.name];assert lo.x>=a.x and hi.x<=b.x and lo.y>=a.y and hi.y<=b.y
  assert abs(lo.z-b.z-.008)<.003
 def overlap(a,b):return all(min(a[1][k],b[1][k])-max(a[0][k],b[0][k])>0.002 for k in (0,1))
 for i,o in enumerate(objects):
  for other in objects[i+1:]:assert not overlap(lab_bounds[o.name],lab_bounds[other.name])
  if furn==T:
   for old in old_top_objects:assert not overlap(lab_bounds[o.name],bounds(old,children=old.name=='Лампа'))
view_target=Vector((0,0,1.9));rotation=Euler((math.radians(57),0,math.radians(36)),'XYZ').to_quaternion()
cam=s.camera
if cam:
 cam.location=view_target+rotation@Vector((0,0,11));cam.rotation_euler=rotation.to_euler();cam.data.type='ORTHO';cam.data.ortho_scale=10.4
for screen in bpy.data.screens:
 for area in screen.areas:
  if area.type=='VIEW_3D':
   sp=area.spaces.active;ov=sp.overlay;ov.show_overlays=True;ov.show_floor=True;ov.show_axis_x=True;ov.show_axis_y=True;ov.show_ortho_grid=True;ov.show_relationship_lines=False
   sp.region_3d.view_perspective='ORTHO';sp.region_3d.view_location=view_target;sp.region_3d.view_rotation=rotation;sp.region_3d.view_distance=10.6
   sp.shading.color_type='MATERIAL'
bpy.ops.object.select_all(action='DESELECT');bpy.context.view_layer.objects.active=T
report={'grass_instances':count,'grid':True,'center_shift':list(center),'placement':{n:[list(a),list(b)] for n,(a,b) in lab_bounds.items()},'original_objects_preserved':True,'modifiers_unchanged':True}
s['Furniture layout verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
print('LAYOUT',json.dumps(report,ensure_ascii=False),flush=True)
