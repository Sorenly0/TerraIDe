import bpy, os, sys, json, traceback, math
from mathutils import Quaternion, Vector
from bpy_extras.view3d_utils import location_3d_to_region_2d
from pathlib import Path
kind=sys.argv[sys.argv.index('--')+1]
folder=Path('model').resolve()
name={'lowpoly':'01_LowPolyScene','grass':'02_Grass'}[kind]
log=folder/(name+'.brush.json')
def run():
 try:
  s=bpy.context.scene
  o=next(o for o in s.objects if o.name.startswith('Terrain |' if kind=='lowpoly' else 'Grass_BasePlane'))
  win=bpy.context.window;area=next(a for a in win.screen.areas if a.type=='VIEW_3D')
  region=next(r for r in area.regions if r.type=='WINDOW')
  sp=area.spaces.active;rv=sp.region_3d
  bpy.ops.object.select_all(action='DESELECT');o.select_set(True);bpy.context.view_layer.objects.active=o
  original_visibility=[(m,m.show_viewport) for m in o.modifiers]
  for m,_ in original_visibility:m.show_viewport=False
  sp.shading.type='SOLID';sp.shading.color_type='MATERIAL';sp.show_region_ui=False;sp.show_region_toolbar=True
  rv.view_perspective='ORTHO';rv.view_rotation=Quaternion((1,0,0,0));rv.view_location=(0,0,0);rv.view_distance=12
  bpy.context.view_layer.update()
  with bpy.context.temp_override(window=win,area=area,region=region):
   mode='SCULPT' if kind=='lowpoly' else 'WEIGHT_PAINT'
   bpy.ops.object.mode_set(mode=mode)
   # Blender 4.3 essentials brush assets, rather than deprecated brush_set.
   asset='mesh_sculpt' if kind=='lowpoly' else 'mesh_weight'
   candidates=['Draw','Clay Strips'] if kind=='lowpoly' else ['Paint','Draw','Weight Paint']
   settings=s.tool_settings.sculpt if kind=='lowpoly' else s.tool_settings.weight_paint
   for b in candidates:
    try:
     bpy.ops.brush.asset_activate(asset_library_type='ESSENTIALS',asset_library_identifier='',relative_asset_identifier='brushes/essentials_brushes-'+asset+'.blend/Brush/'+b)
     if settings.brush:break
    except Exception:pass
   brush=settings.brush
   if brush is None:raise RuntimeError('No active brush')
   brush.strength=.24 if kind=='lowpoly' else .8
   brush.size=55
   unified=s.tool_settings.unified_paint_settings
   unified.use_unified_size=True;unified.size=55
   unified.use_unified_strength=True;unified.strength=brush.strength
   if kind=='grass':
    unified.use_unified_weight=True;unified.weight=.10
    if hasattr(brush,'weight'):brush.weight=.10
   if hasattr(settings,'use_symmetry_x'):settings.use_symmetry_x=False
   if hasattr(o,'use_mesh_mirror_x'):o.use_mesh_mirror_x=False
   def weights():
    gi=o.vertex_groups['GrassMask'].index
    return [next((g.weight for g in v.groups if g.group==gi),0) for v in o.data.vertices]
   before=[tuple(v.co) for v in o.data.vertices] if kind=='lowpoly' else weights()
   def stroke(coords):
    seq=[]
    for j,(x,y) in enumerate(coords):
     v=min(o.data.vertices,key=lambda v:(v.co.x-x)**2+(v.co.y-y)**2)
     world=o.matrix_world@v.co
     uv=location_3d_to_region_2d(region,rv,world)
     if uv is None:raise RuntimeError('Cannot project brush position')
     seq.append({'name':'','location':tuple(world),'mouse':tuple(uv),'mouse_event':tuple(uv),'pressure':1.0,'size':55.0,'time':j*.02,'is_start':j==0,'pen_flip':False,'x_tilt':0.0,'y_tilt':0.0})
    op=bpy.ops.sculpt.brush_stroke if kind=='lowpoly' else bpy.ops.paint.weight_paint
    allowed={p.identifier for p in op.get_rna_type().properties}
    kw={'stroke':seq,'mode':'NORMAL'}
    if 'override_location' in allowed:kw['override_location']=True
    result=op(**kw)
    if 'FINISHED' not in result:raise RuntimeError(str(result))
   # Draw two short ridges on hills; paint a low-density clearing along the left meadow.
   paths=[[( -2.65+j*.065,1.55+j*.025) for j in range(16)],[(1.05+j*.055,2.0-j*.035) for j in range(16)]] if kind=='lowpoly' else [[(-2.7+j*.075,-.65+j*.02) for j in range(20)],[(-2.4+j*.07,-.25-j*.02) for j in range(16)]]
   for path in paths:stroke(path)
   bpy.ops.object.mode_set(mode='OBJECT')
   after=[tuple(v.co) for v in o.data.vertices] if kind=='lowpoly' else weights()
   delta=[(Vector(a)-Vector(b)).length for a,b in zip(before,after)] if kind=='lowpoly' else [abs(a-b) for a,b in zip(before,after)]
   count=sum(d>1e-5 for d in delta)
   if count==0:raise RuntimeError('Brush returned but no geometry/weights changed')
   report={'file':name+'.blend','mode':mode,'brush':brush.name,'strokes':len(paths),'changed_vertices':count,'max_change':max(delta),'verified':True}
   for m,show in original_visibility:m.show_viewport=show
   if kind=='lowpoly':
    for p in o.data.polygons:p.use_smooth=False
    o['Sculpt status']='Sculpt brush strokes applied; '+str(count)+' vertices changed'
   else:o['Weight Paint status']='Weight Paint brush strokes applied; '+str(count)+' vertex weights changed'
   s['Brush verification']=json.dumps(report)
   s['Assignment']=s.get('Assignment','')+' | Verified '+mode+' brush strokes: '+str(count)+' vertices modified'
   rv.view_perspective='CAMERA'
   bpy.ops.wm.save_as_mainfile(filepath=str(folder/(name+'.blend')),compress=True)
   log.write_text(json.dumps(report,indent=2))
   print(json.dumps(report),flush=True)
 except BaseException as e:
  log.write_text(json.dumps({'verified':False,'error':str(e),'traceback':traceback.format_exc()},indent=2))
  traceback.print_exc()
 finally:
  bpy.ops.wm.quit_blender()
 return None
bpy.app.timers.register(run,first_interval=3)
