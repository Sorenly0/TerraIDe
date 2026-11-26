import bpy,json
s=bpy.context.scene
t=s.objects['Low Poly'];gr=s.objects['Участок травы'];ch=s.objects['Цепь'];la=s.objects['Ландшафт']
def meshinfo(o):
 bpy.context.view_layer.update()
 ev=o.evaluated_get(bpy.context.evaluated_depsgraph_get());m=ev.to_mesh()
 try:return (tuple(tuple(v.co) for v in m.vertices),tuple((tuple(p.vertices),p.material_index,p.use_smooth) for p in m.polygons),tuple(x.name if x else '' for x in m.materials))
 finally:ev.to_mesh_clear()
before=meshinfo(t)
assert len(before[1])==966
assert len(t.modifiers)==1 and t.modifiers[0].type=='DECIMATE'
g=bpy.data.node_groups.new('Высота Low Poly','GeometryNodeTree')
g.interface.new_socket(name='Geometry',in_out='INPUT',socket_type='NodeSocketGeometry')
g.interface.new_socket(name='Geometry',in_out='OUTPUT',socket_type='NodeSocketGeometry')
h=g.interface.new_socket(name='Высота',in_out='INPUT',socket_type='NodeSocketFloat')
h.default_value=1;h.min_value=.1;h.max_value=3
h.description='Вертикальный масштаб замкнутого рельефа; 1 сохраняет исходную форму'
def node(typ,x,y):
 n=g.nodes.new(typ);n.location=(x,y);return n
i=node('NodeGroupInput',-520,160)
c=node('ShaderNodeCombineXYZ',-290,-60);c.inputs['X'].default_value=1;c.inputs['Y'].default_value=1
tr=node('GeometryNodeTransform',-40,160)
o=node('NodeGroupOutput',220,160)
g.links.new(i.outputs['Высота'],c.inputs['Z'])
g.links.new(i.outputs['Geometry'],tr.inputs['Geometry'])
g.links.new(c.outputs['Vector'],tr.inputs['Scale'])
g.links.new(tr.outputs['Geometry'],o.inputs['Geometry'])
m=t.modifiers.new('Высота','NODES');m.node_group=g;m[h.identifier]=1.0
assert meshinfo(t)==before,'Default graph changes geometry'
m[h.identifier]=1.5;t.update_tag()
after=meshinfo(t)
assert len(after[1])==966 and max(v[2] for v in after[0])>max(v[2] for v in before[0])*1.49,'Height not functional'
m[h.identifier]=1.0;t.update_tag()
assert meshinfo(t)==before
for ob in (t,gr,ch,la):assert any(m.type=='NODES' for m in ob.modifiers)
bpy.ops.object.select_all(action='DESELECT');t.select_set(True);bpy.context.view_layer.objects.active=t
try:t.modifiers.active=m
except Exception:pass
# Geometry Nodes editor must follow the active object, not an old pinned tree.
for screen in bpy.data.screens:
 for a in screen.areas:
  if a.type=='NODE_EDITOR' and a.ui_type=='GeometryNodeTree':
   sp=a.spaces.active
   if hasattr(sp,'pin'):sp.pin=False
report={'geometry_unchanged':True,'height_parameter_tested':True,'low_poly_nodes':len(g.nodes),'low_poly_faces':len(before[1]),'four_geometry_node_objects':[ob.name for ob in (t,gr,ch,la)]}
s['All lab nodes verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
print('NODES',json.dumps(report,ensure_ascii=False),flush=True)
