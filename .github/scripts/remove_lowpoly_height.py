import bpy,json
s=bpy.context.scene
t=s.objects['Low Poly']
def geometry(o):
 bpy.context.view_layer.update()
 e=o.evaluated_get(bpy.context.evaluated_depsgraph_get())
 m=e.to_mesh()
 try:return (tuple(tuple(v.co) for v in m.vertices),tuple((tuple(p.vertices),p.material_index,p.use_smooth) for p in m.polygons),tuple(x.name if x else '' for x in m.materials))
 finally:e.to_mesh_clear()
before=geometry(t)
assert len(before[1])==966
assert [m.type for m in t.modifiers]==['DECIMATE','NODES']
assert all(not p[2] for p in before[1])
mod=t.modifiers[1]
old=mod.node_group
g=bpy.data.node_groups.new('Low Poly','GeometryNodeTree')
g.interface.new_socket(name='Geometry',in_out='INPUT',socket_type='NodeSocketGeometry')
g.interface.new_socket(name='Geometry',in_out='OUTPUT',socket_type='NodeSocketGeometry')
i=g.nodes.new('NodeGroupInput');i.location=(-300,0)
n=g.nodes.new('GeometryNodeSetShadeSmooth');n.location=(-70,0);n.domain='FACE';n.inputs['Shade Smooth'].default_value=False
o=g.nodes.new('NodeGroupOutput');o.location=(180,0)
g.links.new(i.outputs['Geometry'],n.inputs['Geometry'])
g.links.new(n.outputs['Geometry'],o.inputs['Geometry'])
mod.node_group=g;mod.name='Плоские грани'
if old.users==0:bpy.data.node_groups.remove(old)
assert geometry(t)==before
assert len(g.nodes)==3 and len([x for x in g.interface.items_tree if x.item_type=='SOCKET' and x.in_out=='INPUT'])==1
assert t.parent==s.objects['Стол']
for name in ['Участок травы','Цепь','Ландшафт']:assert any(m.type=='NODES' for m in s.objects[name].modifiers)
s['All lab nodes verification']=json.dumps({'low_poly_nodes':3,'height_control':False,'geometry_unchanged':True,'low_poly_faces':966},ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
print('VERIFIED: flat shading graph, no height parameter, identical mesh and materials')
