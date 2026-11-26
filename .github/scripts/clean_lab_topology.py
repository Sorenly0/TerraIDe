import bpy, bmesh, math, json, sys
from pathlib import Path
from mathutils import Vector, Quaternion
folder=Path('model').resolve()
name=Path(bpy.data.filepath).stem
s=bpy.context.scene
def mesh_stats(me):
 return {'vertices':len(me.vertices),'edges':len(me.edges),'faces':len(me.polygons),'triangles':sum(len(p.vertices)==3 for p in me.polygons),'quads':sum(len(p.vertices)==4 for p in me.polygons),'ngons':sum(len(p.vertices)>4 for p in me.polygons),'loose_edges':sum(e.is_loose for e in me.edges)}
def stats():
 return {o.name:mesh_stats(o.data) for o in s.objects if o.type=='MESH'}
before=stats()
def clean(o):
 bm=bmesh.new();bm.from_mesh(o.data)
 loose=[e for e in bm.edges if not e.link_faces]
 if loose:bmesh.ops.delete(bm,geom=loose,context='EDGES')
 isolated=[v for v in bm.verts if not v.link_edges]
 if isolated:bmesh.ops.delete(bm,geom=isolated,context='VERTS')
 bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces))
 bm.to_mesh(o.data);bm.free();o.data.update()
def replace(o,verts,faces,material_indices=None):
 old=o.data;me=bpy.data.meshes.new(old.name+' | clean topology');me.from_pydata(verts,[],faces);me.update()
 for m in old.materials:me.materials.append(m)
 if material_indices:
  for p,i in zip(me.polygons,material_indices):p.material_index=i
 o.data=me
 if old.users==0:bpy.data.meshes.remove(old)
 return me
report={'file':name+'.blend','before':before,'actions':[]}
if name.startswith('01'):
 t=next(o for o in s.objects if o.name.startswith('Terrain |'))
 # Recover the original 43x43 quad grid from sculpted vertex positions. Sculpting
 # did not alter topology; the original vertex indices remain intact.
 N=43;assert len(t.data.vertices)==N*N
 verts=[v.co.copy() for v in t.data.vertices]
 # Preserve material indices per cell by matching the two former triangles.
 mats={}
 for p in t.data.polygons:
  ids=list(p.vertices);j=min(i//N for i in ids);i=min(k%N for k in ids)
  mats.setdefault((i,j),[]).append(p.material_index)
 faces=[];inds=[]
 for j in range(N-1):
  for i in range(N-1):
   k=j*N+i;faces.append((k,k+1,k+N+1,k+N))
   mm=mats.get((i,j),[0]);inds.append(max(mm,key=mm.count))
 replace(t,verts,faces,inds)
 for p in t.data.polygons:p.use_smooth=False
 d=next(m for m in t.modifiers if m.type=='DECIMATE');d.name='Decimate | quad-preserving Un-Subdivide';d.decimate_type='UNSUBDIV';d.iterations=2
 t['Topology']='Original sculpted positions retained; 43x43 vertices; quad cells; Decimate Un-Subdivide'
 bpy.context.view_layer.update()
 dg=bpy.context.evaluated_depsgraph_get();ev=t.evaluated_get(dg)
 def surface(x,y):
  inv=ev.matrix_world.inverted()
  hit,loc,n,index=ev.ray_cast(inv@Vector((x,y,20)),inv.to_3x3()@Vector((0,0,-1)))
  if not hit:return None
  return ev.matrix_world@loc,(ev.matrix_world.to_3x3().inverted().transposed()@n).normalized()
 # Rebuild rocks using irregular polygon rings instead of triangulated ico-spheres.
 rocks=[o for o in s.objects if o.name.startswith('Faceted stone')]
 rock_checks=[]
 for k,o in enumerate(rocks):
  x,y=o.location.x,o.location.y;hit=surface(x,y)
  if not hit:continue
  loc,n=hit
  r=max(o.dimensions.x,o.dimensions.y)/2
  ring=7;v=[];f=[]
  for layer,(rr,z) in enumerate(((.70,-.42),(1,0),(.72,.47))):
   for j in range(ring):
    a=2*math.pi*j/ring;w=1+.14*math.sin(j*2.7+k)+.07*math.cos(j*4.1-k)
    v.append((r*rr*w*math.cos(a),r*rr*w*math.sin(a),r*(z+.06*math.sin(j*2+k))))
  for layer in range(2):
   for j in range(ring):
    a=layer*ring+j;b=layer*ring+(j+1)%ring;f.append((a,b,b+ring,a+ring))
  f.extend([tuple(reversed(range(ring))),tuple(range(2*ring,3*ring))])
  replace(o,v,f);o.scale=(1,1,1);o.rotation_mode='QUATERNION';o.rotation_quaternion=n.to_track_quat('Z','Y')@Quaternion((0,0,1),k*2.399963)
  # Place the lowest oriented support point at the hit plane.
  low=min(vv[2] for vv in v);o.location=loc-n*low-n*.015
  rock_checks.append({'object':o.name,'normal_alignment':round((o.rotation_quaternion@Vector((0,0,1))).dot(n),6)})
 # Trees are kept vertical, but seated on the evaluated ground after Decimate.
 trunks=[o for o in s.objects if o.name.startswith('Pine trunk')]
 crowns=[o for o in s.objects if o.name.startswith('Pine crown')]
 for o in trunks:
  x,y=o.location.x,o.location.y;hit=surface(x,y)
  if hit:
   dz=hit[0].z+.105-o.location.z;o.location.z+=dz
   for c in crowns:
    if abs(c.location.x-x)<.0001 and abs(c.location.y-y)<.0001:c.location.z+=dz
 lake=next((o for o in s.objects if o.name=='Lake in valley'),None)
 if lake:
  vs=[v.co.copy() for v in lake.data.vertices][1:]
  replace(lake,vs,[tuple(range(len(vs)))])
 # Refit the cut edge to the evaluated perimeter to avoid a visible gap.
 edge=next((o for o in s.objects if o.name=='Exposed soil edge'),None)
 if edge:
  for v in edge.data.vertices:
   if v.index%2==0:
    x,y=v.co.x,v.co.y;hit=surface(x*.9999,y*.9999)
    if hit:v.co.z=hit[0].z
  edge.data.update()
 report['rock_alignment']=rock_checks
 report['actions']+=['Removed terrain diagonals while retaining sculpt vertex positions','Quad-preserving Decimate','Stones aligned to evaluated terrain normals; ring topology','Removed lake fan edges; adjusted prop placement']
elif name.startswith('02'):
 o=next(o for o in s.objects if o.name.startswith('Grass_BasePlane'))
 # Preserve vertex group and the brush-painted weights. Source tufts already use
 # continuous quad strips; no triangulation is required.
 assert 'GrassMask' in o.vertex_groups
 report['actions'].append('Preserved painted density and quad blade strips; checked source meshes for loose geometry')
elif name.startswith('03'):
 o=next(o for o in s.objects if o.type=='CURVE')
 assert len(o.modifiers)==1 and o.modifiers[0].type=='NODES'
 report['actions'].append('Bezier and Curve to Mesh generate quad tube strips; no auxiliary mesh or triangulation added')
elif name.startswith('04'):
 o=next(o for o in s.objects if o.name.startswith('Landscape_BasePlane'))
 report['actions'].append('Preserved regular quad grid and procedural height attribute; no triangulation added')
# Cleanup actual loose edges/isolated vertices without merging intentional separate surfaces.
target=o if not name.startswith('01') else t
for o in s.objects:
 if o.type=='MESH':
  st=mesh_stats(o.data)
  connected={i for e in o.data.edges for i in e.vertices}
  if st['loose_edges'] or len(connected)!=len(o.data.vertices):clean(o)
  o.show_wire=False;o.show_all_edges=False
# Turn off visual helper/relationship lines, not geometry. Open in Object Mode
# with nothing selected and clean material-colored viewport.
if bpy.context.object and bpy.context.object.mode!='OBJECT':bpy.ops.object.mode_set(mode='OBJECT')
bpy.ops.object.select_all(action='DESELECT')
for screen in bpy.data.screens:
 for a in screen.areas:
  if a.type=='VIEW_3D':
   sp=a.spaces.active;sp.overlay.show_relationship_lines=False;sp.overlay.show_extras=False
   sp.overlay.show_floor=False;sp.overlay.show_axis_x=False;sp.overlay.show_axis_y=False
   sp.overlay.show_cursor=False;sp.overlay.show_overlays=True
   sp.shading.type='SOLID';sp.shading.color_type='MATERIAL';sp.region_3d.view_perspective='CAMERA'
bpy.context.view_layer.update()
report['after']=stats()
dg=bpy.context.evaluated_depsgraph_get()
if name.startswith('01'):assert all(len(p.vertices)==4 for p in t.data.polygons);assert all(x['normal_alignment']>.999 for x in report['rock_alignment']);assert len(report['rock_alignment'])==len(rocks)
if name.startswith(('02','03','04')):
 ev=target.evaluated_get(dg);me=ev.to_mesh();report['evaluated']=mesh_stats(me);report['evaluated_attributes']=[a.name for a in me.attributes];ev.to_mesh_clear()
 if name.startswith('02'):
  report['instances']=sum(1 for x in dg.object_instances if x.is_instance);assert report['instances']>100
 if name.startswith('03'):assert report['evaluated']['triangles']==0 and report['evaluated']['faces']>1000
 if name.startswith('04'):assert 'terrain_height' in report['evaluated_attributes'] and report['evaluated']['triangles']==0
report['loose_edges_total']=sum(x['loose_edges'] for x in report['after'].values())
assert report['loose_edges_total']==0
s['Topology cleanup']=json.dumps({'actions':report['actions'],'loose_edges':report['loose_edges_total'],'rock_alignment':report.get('rock_alignment',[])})
bpy.ops.wm.save_as_mainfile(filepath=str(folder/(name+'.blend')),compress=True)
Path('/tmp/topology_reports').mkdir(exist_ok=True)
Path('/tmp/topology_reports/'+name+'.json').write_text(json.dumps(report,indent=2))
print('TOPOLOGY REPORT',json.dumps(report),flush=True)
