import bpy,bmesh,json,math
from collections import Counter
from mathutils import Vector
s=bpy.context.scene
t=s.objects['Low Poly'];gr=s.objects['Участок травы'];ch=s.objects['Цепь'];la=s.objects['Ландшафт']
def dg():
 bpy.context.view_layer.update();return bpy.context.evaluated_depsgraph_get()
def evaluated(o):
 ev=o.evaluated_get(dg());me=ev.to_mesh()
 try:return ([v.co.copy() for v in me.vertices],[tuple(p.vertices) for p in me.polygons],[me.materials[p.material_index].name if len(me.materials)>p.material_index and me.materials[p.material_index] else None for p in me.polygons],[p.use_smooth for p in me.polygons],{a.name:[x.value for x in a.data] for a in me.attributes if a.name=='terrain_height'})
 finally:ev.to_mesh_clear()
def instances():return sum(1 for i in dg().object_instances if i.is_instance and i.parent and i.parent.original==gr)
def weights():
 ix=gr.vertex_groups['GrassMask'].index;return [next((x.weight for x in v.groups if x.group==ix),0) for v in gr.data.vertices]
def signature(o):return (tuple(tuple(row) for row in o.matrix_world),o.data.name if o.data else None,tuple((m.name,m.type) for m in o.modifiers))
def xyz(v):return tuple(round(x,5) for x in v)
def canonical(v,f,m):return Counter((tuple(sorted(xyz(v[i]) for i in p)),ma) for p,ma in zip(f,m))
other={o.name:signature(o) for o in s.objects if o not in (t,gr,ch,la)};count=instances();w=weights();old_chain=evaluated(ch);old_land=evaluated(la)
assert count>100
v,f,m,flat,_=evaluated(t);assert len(v)==484 and len(f)==441 and all(len(p)==4 for p in f) and not any(flat)
N=len(v);bottom=-.30;edges=Counter(tuple(sorted((a,b))) for p in f for a,b in zip(p,p[1:]+p[:1]));boundary=[(a,b) for p in f for a,b in zip(p,p[1:]+p[:1]) if edges[tuple(sorted((a,b)))]==1];assert len(boundary)==84
vs=v+[Vector((p.x,p.y,bottom)) for p in v];fs=f+[tuple(i+N for i in reversed(p)) for p in f]+[(b,a,a+N,b+N) for a,b in boundary]
materials=list(t.data.materials);earth=next(x.name for x in materials if x and 'earth' in x.name.lower());ms=m+[earth]*(len(f)+len(boundary));lookup={x.name:i for i,x in enumerate(materials) if x}
old=t.data;new=bpy.data.meshes.new('Рельеф Low Poly');new.from_pydata(vs,[],fs);new.update()
for x in materials:new.materials.append(x)
for p,ma in zip(new.polygons,ms):p.material_index=lookup[ma];p.use_smooth=False
bm=bmesh.new();bm.from_mesh(new);assert all(e.is_manifold for e in bm.edges);bmesh.ops.subdivide_edges(bm,edges=list(bm.edges),cuts=1,use_grid_fill=True);bmesh.ops.recalc_face_normals(bm,faces=list(bm.faces));bm.to_mesh(new);bm.free();new.update();t.data=new
for mod in list(t.modifiers):
 if mod.type=='NODES':
  g=mod.node_group;t.modifiers.remove(mod)
  if g and g.users==0:bpy.data.node_groups.remove(g)
if old.users==0:bpy.data.meshes.remove(old)
d=next(m for m in t.modifiers if m.type=='DECIMATE');d.name='Decimate';d.decimate_type='UNSUBDIV';d.iterations=2
vv,ff,mm,fl,_=evaluated(t);assert canonical(vv,ff,mm)==canonical(vs,fs,ms);assert len(ff)==966 and all(len(p)==4 for p in ff) and not any(fl)
assert all(c==2 for c in Counter(tuple(sorted((a,b))) for p in ff for a,b in zip(p,p[1:]+p[:1])).values());assert len(t.modifiers)==1 and len(t.data.polygons)>len(ff)
t['Topology']='Замкнутый четырёхугольный рельеф: бортики и дно. Decimate Un-Subdivide.'
g=la.modifiers[0].node_group;nd=g.nodes
find=lambda typ:next(n for n in nd if n.bl_idname==typ)
inp=find('NodeGroupInput');out=find('NodeGroupOutput');store=find('GeometryNodeStoreNamedAttribute');read=find('GeometryNodeInputNamedAttribute');setp=find('GeometryNodeSetPosition');pos=find('GeometryNodeInputPosition');norm=next(n for n in nd if n.label=='Elevation to color attribute');sm=find('GeometryNodeSetMaterial');smooth=find('GeometryNodeSetShadeSmooth')
g.links.new(inp.outputs['Geometry'],setp.inputs['Geometry']);nd.remove(store);nd.remove(read)
sep=nd.new('ShaderNodeSeparateXYZ');sep.label='Высота Z после смещения';g.links.new(pos.outputs['Position'],sep.inputs['Vector']);g.links.new(sep.outputs['Z'],norm.inputs['Value']);g.links.new(norm.outputs['Result'],out.inputs['Terrain Height']);g.links.new(smooth.outputs['Mesh'],out.inputs['Geometry']);nd.remove(sm)
inp.location=(-920,350);pos.location=(-920,-70);find('ShaderNodeTexNoise').location=(-680,-70);next(n for n in nd if n.label=='Noise to elevation 0-3.6').location=(-420,-70);find('ShaderNodeCombineXYZ').location=(-150,-70);setp.location=(100,350);smooth.location=(340,350);out.location=(850,350);sep.location=(100,-390);norm.location=(350,-390)
assert evaluated(la)==old_land
g=ch.modifiers[0].node_group;nd=g.nodes
for n in list(nd):
 if n.bl_idname=='GeometryNodeInputNamedAttribute' and n.inputs['Name'].default_value=='radius':
  switches=[l.to_node for l in g.links if l.from_node==n and l.to_node.bl_idname=='GeometryNodeSwitch'];assert len(set(switches))==1
  sw=switches[0];assert sw.inputs['False'].default_value==1
  nd.remove(sw);nd.remove(n);next(x for x in nd if x.bl_idname=='GeometryNodeCurveToMesh').inputs['Scale'].default_value=1
assert evaluated(ch)==old_chain
assert instances()==count and weights()==w
assert all(signature(s.objects[n])==x for n,x in other.items())
assert len(ch.modifiers)==1 and ch.data.splines[0].type=='BEZIER'
assert any(n.bl_idname=='GeometryNodeDistributePointsOnFaces' for n in gr.modifiers[0].node_group.nodes)
assert 'terrain_height' in evaluated(la)[4]
report={'low_poly':{'input_faces':len(t.data.polygons),'output_faces':len(ff),'top_quads':441,'side_quads':84,'bottom_quads':441,'open_edges':0,'modifiers':[m.type for m in t.modifiers],'visible_surface_unchanged':True},'grass_instances':count,'weights_unchanged':True,'chain_geometry_unchanged':True,'landscape_geometry_and_attribute_unchanged':True,'preserved_objects':len(other)}
s['Strict lab verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True);print('STRICT',json.dumps(report,ensure_ascii=False),flush=True)
