import bpy, json, re
from pathlib import Path
s=bpy.context.scene
bpy.context.view_layer.update()
def signature():
 dg=bpy.context.evaluated_depsgraph_get()
 return {
 'objects':len(s.objects),
 'mesh_counts':sorted((len(o.data.vertices),len(o.data.polygons)) for o in s.objects if o.type=='MESH'),
 'modifier_types':sorted(tuple(m.type for m in o.modifiers) for o in s.objects),
 'grass_instances':sum(1 for i in dg.object_instances if i.is_instance and i.parent and i.parent.original==s.objects.get('Участок травы')),
 'nodes':sorted((g.bl_idname,len(g.nodes),len(g.links)) for g in bpy.data.node_groups)
 }
before=signature()
renamed=[]
translations={
 'chain':'Сталь','brushed stainless steel':'Сталь','brushed steel':'Сталь',
 'soil':'Почва','moss':'Мох','neutral studio':'Фон','background slate':'Фон',
 'height attribute':'Высота','terrain':'Рельеф','editable hills':'Рельеф',
 'regular subdivided patches':'Сетка','matching regular perimeter':'Контур',
 'clean topology':'Сетка','weighted grass distribution':'Распределение травы',
 'chain links from bezier':'Генерация цепи',
 'texture displacement and height output':'Генерация ландшафта',
 'reduce sculpt grid':'Decimate','quad-preserving un-subdivide':'Decimate',
 'retain 32 percent':'Decimate','model':'Модель',
 'faceted forest and stones':'Лес','camera and lighting':'Освещение',
 'three blade variants (instance sources)':'Образцы травинок',
 'overview camera and light':'Освещение',
 'bent blade tuft':'Травинка','procedural background':'Фон',
 }
def simple(name):
 parts=[p.strip() for p in name.split('|') if p.strip()]
 if not parts:return 'Объект'
 # Preserve descriptive main name; drop generic prefixes/number labels.
 head=parts[0]; tail=parts[-1]
 if re.fullmatch(r'\d+|GN|Mat|Material',head,re.I):head=tail
 if head.lower()=='variant 1':return 'Травинка 1'
 if head.lower()=='variant 2':return 'Травинка 2'
 if head.lower()=='variant 3':return 'Травинка 3'
 if head.lower()=='chain':return 'Сталь'
 if head.lower()=='decimate':return 'Decimate'
 return translations.get(head.lower(),head)
def rename(x,kind):
 if '|' not in x.name:return
 old=x.name;x.name=simple(old)
 assert '|' not in x.name
 renamed.append({'type':kind,'old':old,'new':x.name})
for attr in ('objects','meshes','curves','materials','collections','node_groups','worlds','cameras','lights','textures','scenes','images'):
 for x in list(getattr(bpy.data,attr,())):rename(x,attr)
for o in bpy.data.objects:
 for m in o.modifiers:rename(m,'modifier')
# Node labels and socket names are deliberately preserved: they document the graph
# and can be identifiers in existing material or geometry-node links.
bpy.context.view_layer.update()
assert signature()==before,(before,signature())
assert before['grass_instances']>100
assert all('|' not in x.name for attr in ('objects','meshes','curves','materials','collections','node_groups','worlds','cameras','lights','textures','scenes','images') for x in getattr(bpy.data,attr,()))
assert all('|' not in m.name for o in bpy.data.objects for m in o.modifiers)
report={'renamed':renamed,'count':len(renamed),'signature':before}
print(json.dumps(report,ensure_ascii=False),flush=True)
s['Simple names verification']=json.dumps(report,ensure_ascii=False)
bpy.ops.wm.save_as_mainfile(filepath=bpy.data.filepath,compress=True)
