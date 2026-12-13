import bpy
import bmesh
import math
import random
import json
from pathlib import Path
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

ROOT=Path(__file__).resolve().parent
BLEND=ROOT/"ModelEtog.blend"
bpy.ops.wm.open_mainfile(filepath=str(BLEND))
scene=bpy.context.scene
if scene.get("refined_v4"):
    print("Already updated")
    raise SystemExit(0)
assert scene.get("refined_v3"), "Expected the latest refined scene"
details=bpy.data.collections.new("18 | Точные доработки")
scene.collection.children.link(details)
source=(ROOT/"refine_scene.py").read_text(encoding="utf-8")
exec(source[source.index("def collection("):source.index("# --- 1.")])
D=bpy.data.objects
update=bpy.context.view_layer.update
update()
def names(prefix,objs=None):
    return [o for o in (list(scene.objects) if objs is None else list(objs)) if o.name.lower().startswith(tuple(p.lower() for p in prefix))]
def translate(o,delta):
    o.matrix_world=Matrix.Translation(Vector(delta))@o.matrix_world
def group_transform(objs,T):
    for o in objs:o.matrix_world=T@o.matrix_world
    update()
def hit(o,x,y,z=8):
    inv=o.matrix_world.inverted()
    ok,p,_,_=o.ray_cast(inv@Vector((x,y,z)),(inv.to_3x3()@Vector((0,0,-1))).normalized())
    return (o.matrix_world@p).z if ok else None
terrain=[o for o in scene.objects if o.type=="MESH" and o.name.startswith(("скала","Остров | береговая линия","Новый остров | берег"))]
river=D["река"]
def ground(x,y):
    return max((z for o in terrain if (z:=hit(o,x,y)) is not None),default=None)
def water_z(x,y):
    return hit(river,x,y)
def free_water(x,y,r=.1):
    if water_z(x,y) is None:return False
    return all((ground(x+r*math.cos(j*math.tau/12),y+r*math.sin(j*math.tau/12)) is None) for j in range(12)) and ground(x,y) is None
def near_water(x,y,r):
    for radius in (.0,.2,.35,.5,.7,.9,1.1,1.4):
        for j in range(24):
            a=j*math.tau/24
            p=(x+radius*math.cos(a),y+radius*math.sin(a))
            if free_water(*p,r):return p
    raise RuntimeError("No clear water near "+str((x,y)))
# Move the fin and its wakes away from the signal island, and correct other crowded fins.
shark_col=collection("08")
fins=[o for o in shark_col.objects if o.get("shark_id")]
fin_centers={o.name:world_center(o) for o in fins}
fin_moves=[]
for o in fins:
    c=fin_centers[o.name]
    if o.get("shark_id")==8:
        x,y=near_water(c.x+.48,c.y-.32,.28)
    elif not free_water(c.x,c.y,.16):
        x,y=near_water(c.x,c.y,.25)
    else:continue
    oz=water_z(c.x,c.y);nz=water_z(x,y)
    delta=Vector((x-c.x,y-c.y,(nz if nz is not None else .04)-(oz if oz is not None else .04)))
    related=[o]
    for q in shark_col.objects:
        if not q.name.startswith(("След плавника","Водоворот","Капля")):continue
        p=world_center(q)
        closest=min(fin_centers,key=lambda k:(p.xy-fin_centers[k].xy).length)
        if closest==o.name and (p.xy-c.xy).length<.46:related.append(q)
    group_transform(related,Matrix.Translation(delta))
    fin_moves.append([o.name,round(x,3),round(y,3)])
# Buoys are independent articulated groups; move the entire group and reset its waterline.
buoy_moves=[]
for o in [o for o in scene.objects if o.get("buoy_group") is not None]:
    c=o.matrix_world.translation.copy()
    if free_water(c.x,c.y,.18):continue
    x,y=near_water(c.x,c.y,.23)
    z=water_z(x,y)
    translate(o,(x-c.x,y-c.y,z+.006-c.z))
    update()
    buoy_moves.append([o.name,round(x,3),round(y,3)])
# Move the drying rack and fence to clear land and sink their feet into the terrain.
cargo=collection("07")
rack=names(("стойка сети","перекладина сети","ячейка сети","рыба на сушке"),cargo.objects)
rack+= [o for o in cargo.objects if o.name.lower().startswith("хвост") and (world_center(o).xy-Vector((5.6,2.64))).length<.27]
fence=names(("столбик","перила"),cargo.objects)
fence=[o for o in fence if (world_center(o).xy-Vector((5.81,1.66))).length<.35]
def seat_structure(objs,feet,preferred,footprint):
    if not objs or not feet:return None
    update()
    center=sum((world_center(o) for o in feet),Vector())/len(feet)
    candidates=[]
    for i in range(21):
        for j in range(21):
            x=preferred[0]+(i-10)*.075;y=preferred[1]+(j-10)*.075
            zs=[ground(x+dx,y+dy) for dx,dy in footprint]
            if any(z is None or z<.28 for z in zs):continue
            if max(zs)-min(zs)>.16:continue
            if (Vector((x,y))-Vector((4.89,2.28))).length<.39:continue
            if (Vector((x,y))-Vector((4.35,1.98))).length<.35:continue
            candidates.append(((x-preferred[0])**2+(y-preferred[1])**2+3*(max(zs)-min(zs))**2,x,y,min(zs)))
    if not candidates:raise RuntimeError("No ground for "+str(preferred))
    _,x,y,z=min(candidates)
    low=min(world_bounds(o)[0].z for o in feet)
    group_transform(objs,Matrix.Translation((x-center.x,y-center.y,z-low-.025)))
    for o in feet:
        c=world_center(o); g=ground(c.x,c.y)
        if g is None:continue
        lo,hi=world_bounds(o)
        # Extend only lower part of vertical supports while preserving the upper attachment.
        if lo.z>g-.025:
            T=Matrix.Translation((0,0,hi.z))@Matrix.Diagonal((1,1,(hi.z-g+.025)/max(.001,hi.z-lo.z),1))@Matrix.Translation((0,0,-hi.z))
            o.matrix_world=T@o.matrix_world
    update()
    return [round(x,3),round(y,3),round(z,3)]
rack_pos=seat_structure(rack,names(("стойка сети",),rack),(5.38,2.55),[(-.18,0),(.18,0),(0,0)])
fence_pos=seat_structure(fence,names(("столбик",),fence),(5.45,1.98),[(-.09,0),(.09,0),(0,0)])
# Compact dock: remove the old overscale pier, build a narrow landing supported from the riverbed.
old_pier=[]
for o in collection("04").objects:
    c=world_center(o)
    if 3.05<c.x<4.55 and 1.0<c.y<2.1 and o.name.lower().startswith(("доска","свая","стойка","перила")):old_pier.append(o)
remove_objects(old_pier)
# The footpath already joins the cottage to the shore; keep it.
start=Vector((3.91,1.62,0));end=Vector((3.42,1.18,0))
direction=(end-start).normalized();side=Vector((-direction.y,direction.x,0))
angle=math.atan2(direction.y,direction.x)
land_z=ground(start.x,start.y) or .40
dock_top=max(.19,min(.38,land_z-.09))
for i in range(6):
    p=start.lerp(end,i/5)
    add_box("Причал | доска",(p.x,p.y,dock_top-.027),(.125,.235,.054),wood_light,.008,rotation=(0,0,angle))
for t in (.04,.48,.96):
    p=start.lerp(end,t)
    for sign in (-1,1):
        q=p+side*(sign*.09)
        add_bar("Причал | свая",(q.x,q.y,-.014),(q.x,q.y,dock_top-.015),.024,wood_dark,vertices=12)
for t in (0,.9):
    p=start.lerp(end,t)+side*.09
    add_bar("Причал | кнехт",(p.x,p.y,dock_top-.025),(p.x,p.y,dock_top+.075),.024,wood_dark,vertices=12)
# Reduce the skiff and its fittings coherently, with a new mooring line.
boat=D["лодка"]
old_c=Vector((3.55,.88,0))
boat_parts=names(("лодка","днище лодки","скамья","весло","уключина","швартовочное кольцо"),cargo.objects)
if boat not in boat_parts:boat_parts.append(boat)
remove_objects(names(("швартов",),[o for o in cargo.objects if not o.name.startswith("швартовочное кольцо")]))
new_c=Vector((3.30,.90,.018))
T=Matrix.Translation(new_c)@Matrix.Scale(.67,4)@Matrix.Translation(-old_c)
group_transform(boat_parts,T)
ring=next((o for o in boat_parts if o.name.startswith("швартовочное кольцо")),None)
p=world_center(ring) if ring else Vector((3.62,.90,.17))
q=end+side*.09+Vector((0,0,dock_top+.055))
mid=p.lerp(q,.5);mid.z-=.045
add_curve("Причал | швартов",[p,mid,q],.008,rope)
# Relocate the rope ladder to the back of the sail; keep its upper end fixed to the basket.
ship_root=D["Крен корабля"]
update()
old_roll=ship_root.rotation_euler.copy()
ship_root.rotation_euler=(0,0,0);update()
old=collection("15")
remove_objects(names(("Крепление лестницы","Верёвка","Перекладина","Узел"),old.objects))
before=set(details.objects)
lx,rx=3.68,3.98
ly=-1.16
bottom=.72;top=3.11
def ladder_point(x,t):
    return Vector((x,-1.10-.12*t+.012*math.sin(math.pi*t),bottom+(top-bottom)*t))
for x in (lx,rx):
    add_curve("Ванты | верёвочная лестница",[ladder_point(x,i/40) for i in range(41)],.010,rope,ship=True)
    add_curve("Ванты | крепление к марсу",[ladder_point(x,1),(x,-1.31,3.12),(3.83,-1.43,3.02)],.011,rope,ship=True)
for i in range(16):
    t=.045+i*.058
    a,b=ladder_point(lx,t),ladder_point(rx,t)
    add_bar("Ванты | перекладина",a,b,.009,wood_light,ship=True)
    for p in (a,b):add_sphere("Ванты | узел",p,(.015,)*3,rope,12,8,ship=True)
update()
for o in set(details.objects)-before:
    mw=o.matrix_world.copy();o.parent=ship_root;o.matrix_parent_inverse=ship_root.matrix_world.inverted();o.matrix_world=mw
ship_root.rotation_euler=old_roll;update()
# Suspend the bag from the rounded lip: the string leaves the bag vertically and follows
# the outside of the porcelain cross-section rather than cutting through the wall.
remove_objects(names(("Чайный пакетик","Шов чайного пакетика","Шов пакетика","Нитка чайного пакетика","Нитка пакетика","Ярлык чая","Рамка ярлыка")))
paper=get_mat("Чайный пакетик | бумага")
thread=get_mat("Чай | хлопковая нитка",(.72,.60,.39),.9)
yy=-1.10;dy=yy-.55
def rz(r):return 2.54+math.sqrt(max(0,r*r-dy*dy))
bag_x=-3.04;bag_z=3.43
bag=add_box("Чайный пакетик",(bag_x,yy,bag_z),(.18,.48,.67),paper,.075,rotation=(.025,0,0))
bag["inside_mug"]=True
for y0 in (yy-.205,yy+.205):
    add_curve("Шов чайного пакетика",[(bag_x+.091,y0,bag_z-.27),(bag_x+.096,y0,bag_z),(bag_x+.091,y0,bag_z+.27)],.005,tea_dark)
add_curve("Чай | верхний шов",[(bag_x+.015,yy-.20,bag_z+.308),(bag_x+.015,yy,bag_z+.324),(bag_x+.015,yy+.20,bag_z+.308)],.006,tea_dark)
points=[(bag_x,yy,bag_z+.333),(bag_x,yy,rz(2.28)),(-2.90,yy,rz(2.33))]
# Rounded front lip: its profile is radius 2.46 +/- .09 at x=-2.9 + .09*sin(theta).
for j in range(25):
    a=math.pi*(1-j/24)
    rr=2.46+.108*math.cos(a)
    points.append((-2.90+.108*math.sin(a),yy,rz(rr)))
# The label hangs on the free front side of the lip; a small hook prevents slipping.
points.extend([(-2.76,yy,rz(2.57)+.025),(-2.72,yy,rz(2.55)-.12),(-2.72,yy,rz(2.55)-.43)])
add_curve("Нитка чайного пакетика",points,.009,thread)
tag_z=points[-1][2]-.10
add_box("Ярлык чая",(-2.72,yy,tag_z),(.025,.19,.20),shirt,.012)
# Replace the simple lamp with a full-size articulated desk lamp.
lamp_col=collection("17")
for o in list(lamp_col.objects):bpy.data.objects.remove(o,do_unlink=True)
lamp_col.name="17 | Шарнирная настольная лампа"
metal=get_mat("Лампа | тёмная латунь",(.19,.12,.055),.27,.65)
enamel=get_mat("Лампа | эмаль",(.075,.12,.13),.32,.35)
steel=get_mat("Лампа | сталь",(.23,.25,.27),.25,.8)
rubber=get_mat("Лампа | резина",(.018,.021,.022),.7)
reflector=get_mat("Лампа | отражатель",(.72,.74,.72),.21,.65)
bulb=get_mat("Лампа | светящаяся колба",(1,.82,.52),.25)
bs=bulb.node_tree.nodes.get("Principled BSDF")
bs.inputs["Emission Color"].default_value=(1,.79,.48,1);bs.inputs["Emission Strength"].default_value=4
def parent_keep(o,parent):
    update();w=o.matrix_world.copy()
    o.parent=parent;o.matrix_parent_inverse=Matrix.Identity(4)
    o.matrix_world=w
    update()
def pivot(name,p,parent=None,axis="Y",limits=(-65,65)):
    o=bpy.data.objects.new(name,None);lamp_col.objects.link(o)
    o.location=p;o.empty_display_type="PLAIN_AXES";o.empty_display_size=.33
    if parent:parent_keep(o,parent)
    o.rotation_mode="XYZ"
    o.lock_location=(True,True,True);o.lock_scale=(True,True,True)
    o.lock_rotation=tuple(i!="XYZ".index(axis) for i in range(3))
    c=o.constraints.new("LIMIT_ROTATION");c.owner_space="LOCAL"
    for a in "xyz":
        setattr(c,"use_limit_"+a,True)
        setattr(c,"min_"+a,math.radians(limits[0]) if a.upper()==axis else 0)
        setattr(c,"max_"+a,math.radians(limits[1]) if a.upper()==axis else 0)
    o["axis"]=axis
    return o
def lamp_part(o,parent=None):
    move_to(o,lamp_col)
    if parent:parent_keep(o,parent)
    return o
def cyl(name,a,b,r,mat,parent=None,n=32):
    return lamp_part(add_bar(name,a,b,r,mat,vertices=n),parent)
def ball(name,p,r,mat,parent=None):
    return lamp_part(add_sphere(name,p,r,mat,32,16),parent)
# The whole assembly spans about 8.7 units along the 35-unit tabletop.
base=Vector((10.3,5.05,0))
j0=base+Vector((0,0,.84))
j1=base+Vector((.85,0,5.65))
j2=base+Vector((-4.85,0,7.50))
root=bpy.data.objects.new("Лампа | основание (корень)",None);lamp_col.objects.link(root);root.location=base
root.empty_display_size=.35
swivel=pivot("Лампа | поворот основания Z",j0,root,"Z",(-150,150))
lower=pivot("Лампа | нижний шарнир Y",j0,swivel,"Y",(-35,45))
upper=pivot("Лампа | локтевой шарнир Y",j1,lower,"Y",(-45,55))
head=pivot("Лампа | шарнир плафона Y",j2,upper,"Y",(-55,55))
# Weighted layered base, switch and rotating collar.
for z0,z1,r,m in ((-.01,.065,1.98,rubber),(.065,.30,2.03,enamel),(.30,.39,1.88,metal),(.39,.55,.50,enamel)):
    cyl("Лампа | основание",base+Vector((0,0,z0)),base+Vector((0,0,z1)),r,m,root,64)
cyl("Лампа | поворотная втулка",base+Vector((0,0,.53)),j0,.32,steel,swivel)
lamp_part(add_box("Лампа | выключатель",base+Vector((.95,-.63,.40)),(.38,.22,.11),rubber,.035),root)
lamp_part(add_box("Лампа | клавиша",base+Vector((.95,-.63,.47)),(.27,.16,.07),enamel,.02),root)
def hinge(label,p,parent):
    for s in (-1,1):
        a=p+Vector((0,s*.16,0));b=p+Vector((0,s*.36,0))
        cyl(label+" | щека",a,b,.29,enamel,parent,32)
        cyl(label+" | ось",b,b+Vector((0,s*.06,0)),.12,steel,parent,24)
        cyl(label+" | шайба",b+Vector((0,s*.055,0)),b+Vector((0,s*.085,0)),.18,metal,parent,24)
    cyl(label+" | палец",p+Vector((0,-.36,0)),p+Vector((0,.36,0)),.10,steel,parent)
def arm(label,a,b,parent):
    d=(b-a).normalized()
    for side in (-1,1):
        q=Vector((0,side*.19,0))
        # Twin rectangular arm rails with rounded edges.
        o=add_box(label+" | профиль",(a+b)*.5+q,(.19,.17,(b-a).length-.28),enamel,.035)
        o.rotation_mode="QUATERNION";o.rotation_quaternion=d.to_track_quat("Z","Y")
        lamp_part(o,parent)
    for t in (.11,.52,.89):
        p=a.lerp(b,t)
        cyl(label+" | распорка",p+Vector((0,-.25,0)),p+Vector((0,.25,0)),.075,metal,parent,16)
def spring(label,a,b,parent):
    axis=(b-a).normalized();u=axis.orthogonal().normalized();v=axis.cross(u)
    points=[]
    for i in range(181):
        t=i/180
        r=.095*min(1,t*12,(1-t)*12)
        points.append(a.lerp(b,t)+r*(u*math.cos(t*math.tau*15)+v*math.sin(t*math.tau*15)))
    lamp_part(add_curve(label,points,.025,steel),parent)
for label,a,b,p in (("Нижнее плечо",j0,j1,lower),("Верхнее плечо",j1,j2,upper)):
    arm("Лампа | "+label,a,b,p)
    for s in (-1,1):
        q=Vector((0,s*.36,0))
        spring("Лампа | возвратная пружина",a.lerp(b,.18)+q,a.lerp(b,.78)+q,p)
hinge("Лампа | нижний шарнир",j0,swivel)
hinge("Лампа | локтевой шарнир",j1,lower)
hinge("Лампа | головной шарнир",j2,upper)
# Bell-shaped metal shade, white reflector inside, ceramic socket, bulb, and actual light.
axis=(Vector((1.6,-.9,.45))-j2).normalized()
u=axis.orthogonal().normalized();v=axis.cross(u)
back=j2+axis*.27
cyl("Лампа | патрон",j2,back+axis*.42,.23,metal,head)
def lathe(name,profile,mat,parent,close=True):
    n=72
    verts=[back+axis*h+r*(u*math.cos(j*math.tau/n)+v*math.sin(j*math.tau/n)) for h,r in profile for j in range(n)]
    faces=[]
    for i in range(len(profile) if close else len(profile)-1):
        for j in range(n):faces.append((i*n+j,i*n+(j+1)%n,((i+1)%len(profile))*n+(j+1)%n,((i+1)%len(profile))*n+j))
    data=bpy.data.meshes.new(name);data.from_pydata(verts,[],faces);data.update();data.materials.append(mat)
    o=bpy.data.objects.new(name,data);lamp_col.objects.link(o)
    for p in data.polygons:p.use_smooth=True
    parent_keep(o,parent)
    return o
lathe("Лампа | металлический абажур",[(0,.30),(.24,.43),(.52,.78),(.88,1.33),(1.05,1.56),(1.11,1.56),(1.11,1.48),(.94,1.27),(.51,.70),(.24,.35),(0,.23)],enamel,head)
lathe("Лампа | внутренний отражатель",[(.25,.34),(.52,.69),(.94,1.26),(1.10,1.47)],reflector,head,False)
lathe("Лампа | обод плафона",[(1.07,1.48),(1.07,1.59),(1.14,1.59),(1.14,1.48)],metal,head)
cyl("Лампа | цоколь",back+axis*.13,back+axis*.48,.18,steel,head)
ball("Лампа | колба",back+axis*.62,(.30,.30,.34),bulb,head)
data=bpy.data.lights.new("Лампа | источник света","AREA");data.energy=3400;data.shape="DISK";data.size=2.4;data.color=(1,.86,.69)
light=bpy.data.objects.new("Лампа | источник света",data);lamp_col.objects.link(light)
light.location=back+axis*1.17;light.rotation_euler=axis.to_track_quat("-Z","Y").to_euler()
parent_keep(light,head)
# Power cable along the arms, with flexible service loops at joints.
for a,b,p in ((j0,j1,lower),(j1,j2,upper)):
    lamp_part(add_curve("Лампа | провод",[a.lerp(b,t)+Vector((0,.27,.11*math.sin(t*math.pi))) for t in (0,.12,.35,.65,.88,1)],.035,rubber),p)
lamp_part(add_curve("Лампа | сетевой кабель",[base+Vector((1.8,.7,.13)),base+Vector((2.3,.9,.03)),base+Vector((3.4,1.4,.015)),base+Vector((5.2,2.2,.015)),Vector((19.5,8.0,.015))],.055,rubber),root)
# Validate that each hinge actually rotates the downstream assembly without translating its own pivot.
update()
tests={}
for p,a in ((swivel,2),(lower,1),(upper,1),(head,1)):
    before=light.matrix_world.translation.copy();joint=p.matrix_world.translation.copy()
    p.rotation_euler[a]=math.radians(12);update()
    after=light.matrix_world.translation.copy()
    assert (after-before).length>.04,(p.name,before,after)
    assert (p.matrix_world.translation-joint).length<.0001,p.name
    p.rotation_euler[a]=0;update()
    tests[p.name]=round((after-before).length,4)
# Overview camera includes the enlarged lamp.
from bpy_extras.object_utils import world_to_camera_view
cam=scene.camera
if cam:
    bounds=[Vector(v) for v in [(-8.1,-2.5,0),(-8.1,3.3,5.2),(7.7,-6.8,0),(7.7,6.6,0)]]
    for o in lamp_col.objects:
        if o.type=="MESH" and not o.name.startswith("Лампа | сетевой"):bounds.extend(o.matrix_world@Vector(v) for v in o.bound_box)
    for i in range(15):
        projected=[world_to_camera_view(scene,cam,p) for p in bounds]
        if all(.045<p.x<.955 and .045<p.y<.955 and p.z>0 for p in projected):break
        if cam.data.type=="ORTHO":cam.data.ortho_scale*=1.08
        else:cam.data.lens*=.93
        update()
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=="VIEW_3D":area.spaces.active.overlay.show_relationship_lines=False
bpy.ops.object.select_all(action="DESELECT")
scene["refined_v4"]=True
scene["refinement_summary"]="Articulated desk lamp, clear water around fins and buoys, supported structures, compact harbour and gravity-hanging tea bag"
scene.render.filepath="//Preview.png"
bpy.context.preferences.filepaths.save_version=0
report={"hinge_tests":tests,"lamp_width":round(max(world_bounds(o)[1].x for o in lamp_col.objects if o.type=="MESH")-min(world_bounds(o)[0].x for o in lamp_col.objects if o.type=="MESH"),3),"table_width":35,"fin_moves":fin_moves,"buoy_moves":buoy_moves,"rack_position":rack_pos,"fence_position":fence_pos,"dock_length":round((end-start).length,3),"boat_scale":.67,"ladder_side":"aft of sail","objects":len(scene.objects)}
assert len(tests)==4 and rack_pos and fence_pos
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND),compress=True)
(ROOT/"refinement_v4.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
print(report)
