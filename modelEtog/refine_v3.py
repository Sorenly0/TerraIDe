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
if scene.get("refined_v3"):
    print("Already updated")
    raise SystemExit(0)
assert scene.get("refined_v2"), "Expected the current edited scene"
details=bpy.data.collections.new("16 | Исправления диорамы")
scene.collection.children.link(details)
source=(ROOT/"refine_scene.py").read_text(encoding="utf-8")
exec(source[source.index("def collection("):source.index("# --- 1.")])
D=bpy.data.objects
update=bpy.context.view_layer.update
update()
ship_root=D["Крен корабля"]
roll=ship_root.matrix_world.copy()
ship_members=[o for o in scene.objects if o.parent==ship_root]
for o in ship_members:
    mw=roll.inverted() @ o.matrix_world
    o.parent=None
    o.matrix_world=Matrix.Translation(ship_root.location) @ mw
ship_root.rotation_euler=(0,0,0)
update()
ship_cols=[collection(n) for n in ("05","09","13","14")]
def ship_parts():
    return set(o for c in ship_cols for o in c.objects)|{o for o in scene.objects if o.get("ship_part") or o.get("perched")}
def shift(o,d):
    o.matrix_world=Matrix.Translation(Vector(d)) @ o.matrix_world
def group_shift(objs,d):
    for o in objs: shift(o,d)
    update()
def names(prefix,objs=None):
    return [o for o in (list(scene.objects) if objs is None else list(objs)) if o.name.lower().startswith(tuple(p.lower() for p in prefix))]
def mesh(name,verts,faces,mat,col=details):
    data=bpy.data.meshes.new(name)
    data.from_pydata(verts,[],faces); data.update()
    o=bpy.data.objects.new(name,data); col.objects.link(o)
    data.materials.append(mat)
    return o
def terrain_hit(o,x,y,z=8):
    inv=o.matrix_world.inverted()
    ok,p,_,_=o.ray_cast(inv@Vector((x,y,z)),(inv.to_3x3()@Vector((0,0,-1))).normalized())
    return (o.matrix_world@p).z if ok else None
def ground(x,y):
    hits=[terrain_hit(o,x,y) for o in scene.objects if o.type=="MESH" and o.name.startswith(("скала","Остров | береговая линия","Новый остров | берег"))]
    return max((z for z in hits if z is not None),default=None)
def settle(objs,x,y,z=None):
    if not objs:return
    update()
    z=ground(x,y) if z is None else z
    if z is None:return
    group_shift(objs,(0,0,z-min(world_bounds(o)[0].z for o in objs)+.003))

# Cabin: remove decorative braces outside the hull, fill the gap with a timber stern housing.
remove_objects(names(("Укосина","Крепёж укосины","Обвязка","Поперечина","Балка под каютой","Подкос"),ship_parts()))
hull=D["корабль"]
for i in range(9):
    x=2.24+i*.091
    z=terrain_hit(hull,x,-1.44,2)
    if z is None:z=.60
    low=min(z-.035,.77)
    add_box("Силовая обшивка кормы",(x,-1.44,(low+.82)/2),(.092,.58,.82-low),wood_dark,.008,ship=True)
for y in (-1.735,-1.145):
    add_bar("Нижняя обвязка каюты",(2.22,y,.825),(2.99,y,.825),.019,wood_dark,ship=True)
# Reconnect rails following the actual posts, leaving the stair entrance open.
cabin=collection("13")
posts=names(("Стойка кормы","Кормовой леер"),cabin.objects)
update()
for side in (-1,1):
    y=-1.44+side*.348
    xx=sorted(world_center(o).x for o in posts if abs(world_center(o).y-y)<.035)
    if len(xx)>1:
        for h in (1.325,1.389):
            add_bar("Перекладина ограждения",(xx[0],y,h),(xx[-1],y,h),.014,wood_dark,ship=True)
for h in (1.325,1.389):
    add_bar("Кормовая перекладина",(2.163,-1.788,h),(2.163,-1.092,h),.014,wood_dark,ship=True)
# Remove the extra climber; the existing seated lookout remains in the basket.
remove_objects([o for o in scene.objects if o.get("sailor_id")==4])
# Reuse the smaller standing sailor's own head, torso and clothing for the sick pirate.
remove_objects([o for o in scene.objects if o.get("sailor_id")==2])
remove_objects(names(("Ведро","Обруч ведра"),ship_parts()))
donor=[o for o in scene.objects if o.get("sailor_id")==1]
assert donor
update()
face=next(o for o in donor if o.name.lower().startswith("лицо"))
head=world_center(face)
feet=min(world_bounds(o)[0].z for o in donor)
deck=terrain_hit(hull,4.38,-1.30,2) or .68
base=Vector((4.38,-1.30,deck))
src=Vector((head.x,head.y,feet))
skip=("сапог","ботинок","бриджи","манжета","рукав","обшлаг","кисть","локоть","плечо","труба","объектив")
# Upper body height is lowered to a realistic seated hip height; retain existing proportions.
pivot=Vector((0,0,.14))
T=Matrix.Translation(base+Vector((0,.012,.035))) @ Matrix.Rotation(.19,4,"X") @ Matrix.Translation(-pivot) @ Matrix.Translation(-src)
for o in donor:
    if o.name.lower().startswith(skip):continue
    copy=o.copy()
    if o.data:copy.data=o.data.copy()
    details.objects.link(copy)
    copy.name="Сидящий | "+o.name
    copy.matrix_world=T@o.matrix_world
    copy["sailor_id"]=2;copy["ship_part"]=True
for side in (-1,1):
    def p(x,y,z):return base+Vector((side*x,y,z))
    hip=p(.039,0,.039);knee=p(.088,-.078,.035);ankle=p(.126,-.142,.022)
    add_bar("Сидящий | бриджи",hip,knee,.027,leather,ship=True,crew_id=2)
    add_bar("Сидящий | сапог",knee,ankle,.023,wood_dark,ship=True,crew_id=2)
    add_sphere("Сидящий | ботинок",ankle+Vector((0,-.013,0)),(.029,.044,.023),wood_dark,ship=True,crew_id=2)
    shoulder=p(.048,.033,.135);elbow=p(.088,.071,.074);hand=p(.106,.092,.017)
    add_sphere("Сидящий | плечо",shoulder,(.026,)*3,leather,ship=True,crew_id=2)
    add_bar("Сидящий | рукав",shoulder,elbow,.025,leather,ship=True,crew_id=2)
    add_bar("Сидящий | обшлаг",elbow,hand,.018,shirt,ship=True,crew_id=2)
    add_sphere("Сидящий | ладонь",hand,(.019,.024,.016),skin,ship=True,crew_id=2)
# Rebuild the cottage with a single foundation, pitched roof and connected chimney.
island_objs=list(collection("04").objects)+list(collection("07").objects)
update()
cottage_parts=[]
for o in island_objs:
    c=world_center(o);n=o.name.lower()
    if (c.xy-Vector((4.35,1.98))).length<.42 and n.startswith(("стена","крыша","дверь","окно","ставня","ручка двери","труба дома","козырёк трубы","дым")):
        cottage_parts.append(o)
    elif n.startswith(("труба дома","козырёк трубы","дым")):cottage_parts.append(o)
remove_objects(cottage_parts)
stone=get_mat("Stone",(.68,.62,.49))
roofmat=get_mat("Roof",(.36,.09,.055))
window=get_mat("Бирюзовая эмаль")
x,y=4.35,1.98
z=ground(x,y) or .73
z=max(z,.70)
add_box("Дом смотрителя | фундамент",(x,y,z+.035),(.39,.34,.09),stone,.012)
add_box("Дом смотрителя | стены",(x,y,z+.205),(.34,.28,.29),stone,.015)
# Gable prism roof and separate boards flush on both slopes.
v=[(x+dx,y+dy,z+h) for dx in (-.20,.20) for dy,h in ((-.17,.35),(.17,.35),(0,.55))]
mesh("Дом смотрителя | двускатная крыша",v,[(0,1,2),(3,5,4),(0,3,4,1),(1,4,5,2),(2,5,3,0)],roofmat)
add_box("Дом смотрителя | дверь",(x,y-.144,z+.145),(.095,.018,.20),wood_dark,.006)
for dx in (-.112,.112):
    add_box("Дом смотрителя | окно",(x+dx,y-.145,z+.245),(.067,.017,.065),wood_dark,.004)
    add_box("Дом смотрителя | стекло",(x+dx,y-.155,z+.245),(.047,.009,.045),window,.002)
add_box("Дом смотрителя | дымоход",(x-.105,y+.075,z+.50),(.075,.075,.22),stone,.008)
add_box("Дом смотрителя | оголовок",(x-.105,y+.075,z+.62),(.105,.105,.035),roofmat,.004)
# Tea bag hangs vertically from a string across the upper lip of the cup.
remove_objects(names(("Чайный пакетик","Шов пакетика","Чайный лист","Нитка пакетика","Ярлык чая","Рамка ярлыка")))
paper=get_mat("Чайный пакетик | бумага")
bag=add_box("Чайный пакетик",(-3.55,-.77,3.55),(.19,.62,.85),paper,.075,rotation=(.10,-.16,-.06))
bag["inside_mug"]=True
for y0 in (-1.035,-.505):
    add_curve("Шов чайного пакетика",[(-3.45,y0,3.20),(-3.43,y0,3.55),(-3.49,y0,3.90)],.009,tea_dark)
add_curve("Нитка чайного пакетика",[(-3.55,-.77,3.97),(-3.48,-.77,4.26),(-3.29,-.77,4.58),(-3.02,-.77,4.73),(-2.87,-.77,4.72),(-2.76,-.77,4.56),(-2.69,-.77,4.28)],.012,rope)
add_box("Ярлык чая",(-2.66,-.77,4.17),(.035,.25,.23),shirt,.012,rotation=(0,-.13,0))
# More threatening kraken: remove cheerful mouth and freckles, narrow the eyes, add slanted brows.
kc=collection("12")
remove_objects(names(("Улыбка","Веснушка","Надбровная дуга"),kc.objects))
deep=get_mat("Кракен | винный")
for o in names(("Белок","Янтарный глаз","Зрачок","Отблеск","Искорка"),kc.objects):
    c=world_center(o);s=-1 if c.y<.176 else 1
    o.scale.z*=.66
    o.rotation_euler.x=-s*.32
for side in (-1,1):
    y=.176+side*.375
    add_curve("Кракен | нахмуренная бровь",[(-3.12,y+side*.25,2.88),(-3.03,y+side*.10,2.82),(-3.00,y-side*.18,2.70)],.075,deep)
add_curve("Кракен | сердитая пасть",[(-3.19,-.12,2.29),(-3.13,.10,2.37),(-3.12,.31,2.37),(-3.20,.52,2.28)],.029,deep)
for o in names(("Акула | радужка","Акула | зрачок"),collection("08").objects):
    o.scale.z*=.68
    if o.name.startswith("Акула | радужка"):
        o.data.materials.clear();o.data.materials.append(get_mat("Акула | тёмная радужка",(.075,.045,.02),.3))
# Move the signal island farther from the cup, keeping all its details together.
signal=collection("10")
group_shift(list(signal.objects),(1.05,1.02,0))
# Add a substantial island in the open far-side water, with a rocky shore and green plateau.
rng=random.Random(631)
cx,cy,rx,ry=2.95,4.15,1.35,1.06
sand=get_mat("Sand",(.64,.42,.20))
grass=get_mat("Grass",(.09,.30,.095))
rock=get_mat("Rock",(.24,.27,.29))
N=64
verts=[]
levels=[(1.0,.008),(1.03,.12),(.91,.25),(.74,.49),(.61,.65),(.30,.70),(.04,.71)]
for rr,h in levels:
    for j in range(N):
        a=j*math.tau/N;r=rr*(1+.075*math.sin(5*a)+.035*math.cos(9*a))
        verts.append((cx+rx*r*math.cos(a),cy+ry*r*math.sin(a),h+.018*math.sin(7*a)*rr))
faces=[]
for i in range(len(levels)-1):
    for j in range(N):
        a=i*N+j;b=i*N+(j+1)%N
        faces.append((a,b,b+N,a+N))
faces.extend([tuple(reversed(range(N))),tuple(range((len(levels)-1)*N,len(levels)*N))])
isle=mesh("Новый остров | берег",verts,faces,rock)
isle.data.materials.append(sand);isle.data.materials.append(grass)
for p in isle.data.polygons:
    p.material_index=1 if p.index<2*N else 2 if p.index>=4*N else 0
for j in range(36):
    a=j*math.tau/36;r=rng.uniform(.72,.93)
    o=add_ico("Новый остров | скала",(cx+rx*r*math.cos(a),cy+ry*r*math.sin(a),.18),(rng.uniform(.14,.28),rng.uniform(.14,.26),rng.uniform(.21,.43)),rock)
    o.rotation_euler.z=a
for j in range(20):
    a=rng.uniform(0,math.tau);r=rng.uniform(.12,.57)
    u,v=cx+rx*r*math.cos(a),cy+ry*r*math.sin(a)
    h=terrain_hit(isle,u,v) or .65
    add_ico("Новый остров | куст",(u,v,h+.04),(.11,.10,.08),grass)
for i,(u,v) in enumerate(((cx-.34,cy+.15),(cx+.34,cy-.12))):
    z=terrain_hit(isle,u,v) or .67
    top=Vector((u+.13,v+.06,z+.75+i*.14))
    add_bar("Новый остров | ствол",(u,v,z),top,.045,wood_light,vertices=9)
    for k in range(10):
        a=k*math.tau/10;d=Vector((math.cos(a),math.sin(a),0));side=Vector((-d.y,d.x,0))
        points=[]
        for j in range(13):
            t=j/12;mid=top+d*.46*t+Vector((0,0,.16*math.sin(math.pi*t)-.18*t))
            w=.085*math.sin(math.pi*t)
            points.extend([mid-side*w,mid+side*w])
        mesh("Новый остров | лист пальмы",points,[(2*j,2*j+1,2*j+3,2*j+2) for j in range(12)],grass)
# Build supported stone steps and a contained fire with irregular logs/flames.
old_steps=[o for o in collection("04").objects if o.name.lower().startswith("ступень") and (world_center(o).xy-Vector((1.38,-5.23))).length<.8]
remove_objects(old_steps)
for i in range(10):
    x=.88+i*.11;y=-5.23
    top=.81-i*.068
    low=.018 if i>5 else max(.018,top-.24)
    add_box("Каменная лестница | ступень",(x,y,(top+low)/2),(.13,.25,top-low),stone,.012)
fireparts=names(("камень очага","полено","пламя","жар","бревно"),collection("07").objects)
remove_objects(fireparts)
fx,fy=.91,-5.49
fz=ground(fx,fy) or .73
for i in range(9):
    a=i*math.tau/9
    add_ico("Очаг | камень",(fx+.13*math.cos(a),fy+.13*math.sin(a),fz+.024),(.046,.036,.035),rock,1)
for i in range(4):
    a=i*math.tau/4+.2
    add_bar("Очаг | дрова",(fx-.09*math.cos(a),fy-.09*math.sin(a),fz+.025),(fx+.055*math.cos(a),fy+.055*math.sin(a),fz+.055),.023,wood_dark,vertices=9)
ember=get_mat("Очаг | оранжевый",(.95,.12,.015),.55)
yellow=get_mat("Очаг | жёлтый",(1,.52,.025),.5)
for i in range(5):
    u=fx+rng.uniform(-.06,.06);v=fy+rng.uniform(-.06,.06);h=rng.uniform(.09,.18)
    add_sphere("Очаг | язычок огня",(u,v,fz+.04+h*.5),(.035,.028,h*.5),yellow if i%2 else ember,12,8,rotation=(.12,.21,0))
# Replace the broken skull with a continuous two-sided emblem lying on the curved sail.
sail=D["парус"]
remove_objects([o for o in ship_parts() if o.get("sailor_id") is None and o.name.lower().startswith(("череп","глазница","нос","челюсть","кость","кости","зуб(обратная)")) and 1.55<world_center(o).z<2.8])
update()
inv=sail.matrix_world.inverted()
def sail_point(x,z,sign):
    ok,p,_,_=sail.ray_cast(inv@Vector((x,-4 if sign<0 else 1,z)),(inv.to_3x3()@Vector((0,-sign,0))).normalized())
    if not ok:return None
    p=sail.matrix_world@p;p.y+=sign*.009
    return tuple(p)
def emblem(u,v):
    # Skull silhouette with inset negative spaces, jaw and crossed bones.
    skull=(u/.225)**2+((v-.09)/.17)**2<1 and v>-.025
    jaw=abs(u)<.118 and -.13<v<.06
    eye=any(((u-s*.088)/.057)**2+((v-.065)/.047)**2<1 for s in (-1,1))
    nose=(u/.024)**2+((v+.012)/.035)**2<1
    teeth=(-.13<v<-.061 and abs((u+.12)%.047-.0235)<.0045)
    bone=abs(u)<.32 and min(abs(v+.235-.38*u),abs(v+.235+.38*u))<.021
    ends=any((u-a)**2+(v-b)**2<.036**2 for a in (-.32,.32) for b in (-.235-.122,-.235+.122))
    return ((skull or jaw) and not(eye or nose or teeth)) or bone or ends
for sign in (-1,1):
    vv=[];ff=[];cache={}
    step=.008
    def vertex(i,j):
        key=(i,j)
        if key not in cache:
            p=sail_point(3.83+i*step,2.29+j*step,sign)
            if p is None:return None
            cache[key]=len(vv);vv.append(p)
        return cache[key]
    for i in range(-46,46):
        for j in range(-49,34):
            if not emblem((i+.5)*step,(j+.5)*step):continue
            f=[vertex(i,j),vertex(i+1,j),vertex(i+1,j+1),vertex(i,j+1)]
            if None not in f:ff.append(f)
    if ff:
        o=mesh("Парус | плоская эмблема",vv,ff,shirt);o["ship_part"]=True
# Rebuild the upper flag on its own actual flagstaff.
remove_objects(names(("флаг","Крепление вымпела"),[o for o in ship_parts() if o.name.lower()=="флаг" or o.name.startswith("Крепление вымпела")]))
pole=D.get("Флагшток марса")
update()
if pole:
    lo,hi=world_bounds(pole);c=world_center(pole);x,y,z=c.x,c.y,hi.z-.018
else:x,y,z=3.69,-1.44,3.65
vv=[]
for i in range(33):
    t=i/32
    for j in range(9):
        v=j/8
        vv.append((x-.65*t,y+.065*math.sin(t*7)*t,z-.19*v*(1-.45*t)-.06*t+.025*math.sin(t*9)))
ff=[(i*9+j,(i+1)*9+j,(i+1)*9+j+1,i*9+j+1) for i in range(32) for j in range(8)]
flag=mesh("Флаг | вымпел",vv,ff,red);flag["ship_part"]=True
m=flag.modifiers.new("Толщина ткани","SOLIDIFY");m.thickness=.006
for h in (z-.015,z-.17):
    add_curve("Флаг | крепление",[(x+.031*math.cos(j*math.tau/24),y+.031*math.sin(j*math.tau/24),h) for j in range(24)],.006,rope,True,ship=True)
# Visible table lamp, physically placed on the table and illuminating the scene.
for o in list(collection("06").objects):
    if o.type=="LIGHT":bpy.data.objects.remove(o,do_unlink=True)
for o in list(kc.objects):
    if o.type=="LIGHT":bpy.data.objects.remove(o,do_unlink=True)
lamp_col=bpy.data.collections.new("17 | Настольная лампа")
scene.collection.children.link(lamp_col)
lamp_before=set(details.objects)
metal=get_mat("Лампа | тёмная латунь",(.19,.12,.055),.27,.65)
shade=get_mat("Лампа | эмаль",(.075,.12,.13),.32,.35)
bulb=get_mat("Лампа | светящаяся колба",(1,.82,.52),.25)
bs=bulb.node_tree.nodes.get("Principled BSDF")
bs.inputs["Emission Color"].default_value=(1,.79,.48,1);bs.inputs["Emission Strength"].default_value=4
lx,ly=8.7,5.3
add_bar("Лампа | основание",(lx,ly,-.01),(lx,ly,.23),1.08,metal,vertices=48)
add_bar("Лампа | стойка",(lx,ly,.23),(lx,ly,5.05),.13,metal,vertices=24)
add_bar("Лампа | изогнутый кронштейн",(lx,ly,5.05),(lx-1.6,ly-.5,6.45),.12,metal,vertices=24)
center=Vector((lx-1.6,ly-.5,6.45))
target=Vector((2.3,-.6,.5))
axis=(target-center).normalized();u=axis.orthogonal().normalized();v=axis.cross(u)
vs=[]
for h,r in ((-.25,.25),(0,.38),(.65,1.17),(.71,1.20),(.71,1.13),(.65,1.10),(0,.31),(-.25,.18)):
    vs.extend([center+axis*h+r*(u*math.cos(j*math.tau/64)+v*math.sin(j*math.tau/64)) for j in range(64)])
fs=[(i*64+j,i*64+(j+1)%64,((i+1)%8)*64+(j+1)%64,((i+1)%8)*64+j) for i in range(8) for j in range(64)]
mesh("Лампа | абажур",vs,fs,shade)
add_sphere("Лампа | колба",center+axis*.46,(.27,.27,.30),bulb,32,16)
for o in set(details.objects)-lamp_before:move_to(o,lamp_col)
data=bpy.data.lights.new("Лампа | источник света","AREA");data.energy=2400;data.shape="DISK";data.size=1.6;data.color=(1,.86,.69)
light=bpy.data.objects.new("Лампа | источник света",data);lamp_col.objects.link(light)
light.location=center+axis*.75;light.rotation_euler=axis.to_track_quat("-Z","Y").to_euler()
# Preserve a little environmental fill, without free-floating studio lamps.
if scene.world and scene.world.use_nodes:
    bg=scene.world.node_tree.nodes.get("Background")
    if bg:bg.inputs["Strength"].default_value=.28
# Widen the existing overview just enough to include the visible lamp.
from bpy_extras.object_utils import world_to_camera_view
cam=scene.camera
update()
if cam:
    bounds=[Vector(v) for v in [(-8.1,-2.5,0),(-8.1,3.3,5.2),(7.7,-6.8,0),(7.7,6.6,0),(9.8,6.4,0),(8.8,5.4,7.3),(5.4,-1.5,4)]]
    for o in lamp_col.objects:
        if o.type=="MESH":bounds.extend(o.matrix_world@Vector(v) for v in o.bound_box)
    for i in range(10):
        projected=[world_to_camera_view(scene,cam,p) for p in bounds]
        if all(.045<p.x<.955 and .045<p.y<.955 and p.z>0 for p in projected):break
        if cam.data.type=="ORTHO":cam.data.ortho_scale*=1.1
        else:cam.data.lens*=.90
        update()
# Reapply original modest ship list and suppress relationship lines in edit view.
update()
for o in ship_parts():
    if o==ship_root or o.parent is not None:continue
    mw=o.matrix_world.copy()
    o.parent=ship_root;o.matrix_parent_inverse=ship_root.matrix_world.inverted();o.matrix_world=mw
ship_root.rotation_euler=(math.radians(1),math.radians(-1.4),math.radians(.25))
update()
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type=="VIEW_3D":
            area.spaces.active.overlay.show_relationship_lines=False
bpy.ops.object.select_all(action="DESELECT")
scene["refined_v3"]=True
scene["refinement_summary"]="Integrated cabin, rails, seated crew, cottage, hanging tea, hostile creatures, new island, sail emblem, table lamp and shoreline repairs"
scene.render.filepath="//Preview.png"
bpy.context.preferences.filepaths.save_version=0
report={"crew_ids":sorted({int(o["sailor_id"]) for o in scene.objects if "sailor_id" in o}),"new_island":bool(isle),"lamp":light.name,"emblems":len(names(("Парус | плоская эмблема",))),"cabin_rails":len(names(("Перекладина ограждения",))),"objects":len(scene.objects)}
assert report["crew_ids"]==[0,1,2,3,5]
assert report["emblems"]==2
assert report["cabin_rails"]>=2
assert len([o for o in scene.objects if o.get("arm")])==8
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND),compress=True)
(ROOT/"refinement_v3.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
print(report)
