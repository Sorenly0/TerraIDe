import bpy
import bmesh
import math
import json
from pathlib import Path
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
from bpy_extras.object_utils import world_to_camera_view

ROOT=Path(__file__).resolve().parent
BLEND=ROOT/"ModelEtog.blend"
bpy.ops.wm.open_mainfile(filepath=str(BLEND))
scene=bpy.context.scene
if scene.get("refined_v5"):
    print("Already updated")
    raise SystemExit(0)
assert scene.get("refined_v4"), "Expected the current v4 scene"
details=bpy.data.collections.new("19 | Капитанская каюта и освещение")
scene.collection.children.link(details)
source=(ROOT/"refine_scene.py").read_text(encoding="utf-8")
exec(source[source.index("def collection("):source.index("# --- 1.")])
D=bpy.data.objects
update=bpy.context.view_layer.update
update()
def names(prefix,objs=None):
    return [o for o in (list(scene.objects) if objs is None else list(objs)) if o.name.lower().startswith(tuple(p.lower() for p in prefix))]
def parent_keep(o,p):
    update();w=o.matrix_world.copy()
    o.parent=p;o.matrix_parent_inverse=Matrix.Identity(4);o.matrix_world=w
def mesh(name,verts,faces,mat):
    data=bpy.data.meshes.new(name);data.from_pydata(verts,[],faces);data.update()
    o=bpy.data.objects.new(name,data);details.objects.link(o);data.materials.append(mat)
    return o
def move_group(objs,T):
    for o in objs:o.matrix_world=T@o.matrix_world
    update()
def setworld(o,p):
    m=o.matrix_world.copy();m.translation=Vector(p);o.matrix_world=m
def align_bar(o,a,b):
    a,b=Vector(a),Vector(b)
    m=o.matrix_world.copy()
    sx,sy,sz=m.to_scale()
    extent=max(v.co.z for v in o.data.vertices)-min(v.co.z for v in o.data.vertices)
    q=(b-a).to_track_quat("Z","Y")
    o.matrix_world=Matrix.Translation((a+b)/2)@q.to_matrix().to_4x4()@Matrix.Diagonal((sx,sy,(b-a).length/max(extent,.0001),1))
def mat_simple(name,rgb,rough=.6,metal=0):
    return get_mat(name,rgb,rough,metal)

# Work in the unrolled ship coordinates, retaining the existing rig.
ship_root=D["Крен корабля"]
old_roll=ship_root.rotation_euler.copy()
ship_root.rotation_euler=(0,0,0);update()
before=set(details.objects)
cabin=collection("13")
# Replace opaque wall panels and solid window blocks with genuinely open timber frames.
removed=names(("Обшивка каюты","Рама","Свет в окне","Подоконник"),cabin.objects)
remove_objects(removed)
glass=mat_simple("Каюта | прозрачное стекло",(.91,.97,.99),.065)
bs=glass.node_tree.nodes.get("Principled BSDF")
bs.inputs["Transmission Weight"].default_value=1
bs.inputs["IOR"].default_value=1.12
bs.inputs["Roughness"].default_value=.06
teal=get_mat("Бирюзовая эмаль")
# Cabin interior clear height: .86 to 1.179; standing crew must remain outside.
for s in (-1,1):
    y=-1.44+s*.348
    add_box("Каюта | нижняя доска",(2.60,y,.892),(.80,.050,.065),teal,.004,ship=True)
    add_box("Каюта | верхняя доска",(2.60,y,1.157),(.80,.050,.054),teal,.004,ship=True)
    for x in (2.211,2.4675,2.7285,2.989):
        add_box("Каюта | простенок",(x,y,1.024),(.046,.05,.22),teal,.004,ship=True)
    for x in (2.337,2.598,2.859):
        wy=y+s*.028
        for z in (.934,1.114):
            add_box("Окно | горизонтальная рама",(x,wy,z),(.218,.033,.019),wood_dark,.003,ship=True)
        for dx in (-.101,.101):
            add_box("Окно | вертикальная рама",(x+dx,wy,1.024),(.016,.033,.195),wood_dark,.003,ship=True)
        add_box("Окно | переплёт",(x,wy,1.024),(.012,.031,.169),wood_dark,.002,ship=True)
        add_box("Окно | переплёт",(x,wy,1.024),(.195,.031,.012),wood_dark,.002,ship=True)
        for dx in (-.05,.05):
            for dz in (-.044,.044):
                # Thin transparent pane with clear sightline through the wall opening.
                add_box("Окно | стекло",(x+dx,y+s*.012,1.024+dz),(.086,.004,.076),glass,0,ship=True)
        add_box("Окно | подоконник",(x,wy+s*.018,.922),(.224,.055,.017),wood_light,.003,ship=True)
# Interior floor over existing cabin deck, wood paneling aft, captain's chair and chart desk.
for i in range(9):
    add_box("Каюта | половицa",(2.605,-1.44+(i-4)*.068,.867),(.746,.066,.013),wood_light,.0015,ship=True)
# Reuse compass and original table, translated from the exposed deck into the cabin.
watch=collection("09")
table_objs=names(("Ножка стола","Штурманский стол","Компас","Циферблат","Стрелка"),watch.objects)
assert any(o.name.startswith("Штурманский стол") for o in table_objs)
desk=Vector((2.76,-1.44,1.012))
T=Matrix.Translation(desk)@Matrix.Diagonal((.86,.94,.75,1))@Matrix.Translation((-3.78,1.67,-.89))
move_group(table_objs,T)
# Remove the old decorative red route and parchment left on the open deck, if present.
for o in list(collection("05").objects):
    n=o.name.lower()
    c=world_center(o)
    if n.startswith(("карта","маршрут","пергамент")) and 3.35<c.x<4.2 and .7<c.z<1.12:
        remove_objects([o])
# The chart is a cream sheet with coastlines, compass rose, dotted route and a marked destination.
paper=mat_simple("Карта | пергамент",(.69,.47,.23),.88)
ink=mat_simple("Карта | чернила",(.10,.055,.023),.8)
land=mat_simple("Карта | суша",(.27,.34,.15),.9)
waterink=mat_simple("Карта | море",(.21,.36,.38),.85)
p=Vector((2.735,-1.465,1.030))
add_box("Карта сокровищ | лист",p,(.215,.153,.004),paper,.005,ship=True)
for sx in (-1,1):
    for sy in (-1,1):
        a=p+Vector((sx*.097,sy*.064,.004))
        b=p+Vector((-sx*.097,sy*.064,.004))
        if sx==1:add_curve("Карта | рамка",[a,b],.0012,ink,ship=True)
        if sy==1:add_curve("Карта | рамка",[a,p+Vector((sx*.097,-sy*.064,.004))],.0012,ink,ship=True)
for u,v,rx,ry in ((-.058,.025,.028,.022),(.041,.032,.024,.016),(.05,-.034,.032,.018)):
    pts=[p+Vector((u,v,.0035))]
    for j in range(29):
        a=j*math.tau/28;r=1+.14*math.sin(5*a)+.08*math.cos(3*a)
        pts.append(p+Vector((u+rx*r*math.cos(a),v+ry*r*math.sin(a),.004)))
    o=mesh("Карта | остров",pts,[(0,j,j+1) for j in range(1,29)],land)
    o["ship_part"]=True
    add_curve("Карта | береговая линия",pts[1:],.001,ink,ship=True)
route=[(-.074,-.039),(-.035,-.017),(-.005,-.029),(.022,.009),(.047,.031)]
for a,b in zip(route,route[1:]):
    for j in range(3):
        q=Vector(a).lerp(Vector(b),j/3);r=Vector(a).lerp(Vector(b),(j+.53)/3)
        add_curve("Карта | маршрут",[p+Vector((q.x,q.y,.005)),p+Vector((r.x,r.y,.005))],.0015,red,ship=True)
for s in (-1,1):
    add_curve("Карта | крест",[p+Vector((.040,.031-s*.008,.005)),p+Vector((.056,.031+s*.008,.005))],.002,red,ship=True)
rose=p+Vector((-.069,.043,.005))
for j in range(8):
    a=j*math.tau/8;r=.013 if j%2==0 else .008
    add_curve("Карта | роза ветров",[rose,rose+Vector((r*math.cos(a),r*math.sin(a),0))],.0012,ink,ship=True)
# Small writing accessories.
add_bar("Каюта | свиток",(2.84,-1.36,1.034),(2.84,-1.30,1.034),.013,paper,vertices=12,ship=True)
add_box("Каюта | журнал",(2.66,-1.34,1.034),(.064,.046,.012),leather,.003,ship=True)
add_bar("Каюта | перо",(2.69,-1.36,1.042),(2.73,-1.31,1.044),.003,ink,ship=True)
# Chair with a low seat, back and legs; captain faces the chart (+X).
chair_x,chair_y=2.415,-1.44
add_box("Каюта | сиденье",(chair_x,chair_y,.929),(.105,.135,.020),wood_dark,.004,ship=True)
for dx in (-.041,.041):
    for dy in (-.052,.052):
        add_bar("Каюта | ножка кресла",(chair_x+dx,chair_y+dy,.874),(chair_x+dx,chair_y+dy,.923),.010,wood_dark,ship=True)
for dy in (-.052,.052):
    add_bar("Каюта | спинка кресла",(chair_x-.048,chair_y+dy,.919),(chair_x-.063,chair_y+dy,1.055),.010,wood_dark,ship=True)
add_box("Каюта | спинка кресла",(chair_x-.058,chair_y,1.025),(.020,.127,.067),wood_dark,.004,ship=True)
# The captain keeps his original head, hat, coat and size, with a seated pose.
crew0=[o for o in scene.objects if o.get("sailor_id")==0]
crew1=[o for o in scene.objects if o.get("sailor_id")==1]
assert crew0 and crew1
remove_objects([o for o in crew0 if o.name.lower().startswith(("сапог","ботинок","бриджи","манжета","рукав","обшлаг","кисть","локоть","плечо"))])
crew0=[o for o in scene.objects if o.get("sailor_id")==0]
# Standing hip ~.18 above the deck; seated hip is .94. The head fits beneath the roof.
captain_shift=Vector((chair_x-2.594,chair_y+1.507,.945-(1.245+.16)))
move_group(crew0,Matrix.Translation(captain_shift))
# Ensure the original captain hat fits inside the cabin without shrinking his head.
hat=[o for o in crew0 if o.name.lower().startswith(("шляпа","поле шляпы","галун"))]
update()
top=max(world_bounds(o)[1].z for o in crew0)
if top>1.174:
    move_group(crew0,Matrix.Translation((0,0,1.174-top)))
for s in (-1,1):
    hip=Vector((chair_x,chair_y+s*.040,.948))
    knee=Vector((chair_x+.086,chair_y+s*.049,.942))
    ankle=Vector((chair_x+.094,chair_y+s*.049,.888))
    add_bar("Капитан | бриджи",hip,knee,.027,wood_dark,ship=True,crew_id=0)
    add_bar("Капитан | сапог",knee,ankle,.023,leather,ship=True,crew_id=0)
    add_sphere("Капитан | ботинок",ankle+Vector((.017,0,-.002)),(.034,.024,.014),leather,ship=True,crew_id=0)
    shoulder=Vector((chair_x+.006,chair_y+s*.060,1.053))
    elbow=Vector((chair_x+.078,chair_y+s*.074,1.013))
    hand=Vector((chair_x+.158,chair_y+s*.058,1.036))
    add_sphere("Капитан | плечо",shoulder,(.029,)*3,red,ship=True,crew_id=0)
    add_bar("Капитан | рукав",shoulder,elbow,.027,red,ship=True,crew_id=0)
    add_bar("Капитан | обшлаг",elbow,hand,.021,red,ship=True,crew_id=0)
    add_sphere("Капитан | кисть",hand,(.020,)*3,skin,ship=True,crew_id=0)
# The existing blue-capped sailor takes the helm, with both hands on the wheel.
T=Matrix.Translation((2.594,-1.507,1.245))@Matrix.Rotation(math.pi/2,4,"Z")@Matrix.Translation((-4.95,1.558,-.713))
move_group(crew1,T)
for i,s in ((2,-1),(3,1)):
    a=Vector((2.594,-1.507+s*.052,1.497))
    b=Vector((2.650,-1.507+s*.085,1.474))
    c=Vector((2.722,-1.507+s*.105,1.505))
    for prefix,v in (("плечо",a),("локоть",b),("кисть",c)):
        o=D.get(f"{prefix}({i})")
        if o:setworld(o,v)
    for prefix,v,w in (("рукав",a,b),("обшлаг",b,c)):
        o=D.get(f"{prefix}({i})")
        if o:align_bar(o,v,w)
# Move the parrot to the new helmsman's shoulder so it does not intersect the cabin roof.
# The parrot is already on the former captain shoulder at the same helm position.
# Practical miniature lantern inside the cabin.
lantern=get_mat("Lantern")
add_bar("Каюта | подвес фонаря",(2.48,-1.25,1.18),(2.48,-1.25,1.143),.006,gold,ship=True)
add_box("Каюта | фонарь",(2.48,-1.25,1.12),(.049,.049,.048),wood_dark,.004,ship=True)
add_sphere("Каюта | огонь фонаря",(2.48,-1.25,1.12),(.022,.022,.021),lantern,16,8,ship=True)
ld=bpy.data.lights.new("Каюта | свет фонаря","POINT");ld.energy=.085;ld.color=(1,.72,.42);ld.shadow_soft_size=.035
lo=bpy.data.objects.new("Каюта | свет фонаря",ld);details.objects.link(lo);lo.location=(2.51,-1.27,1.105);lo["ship_part"]=True
update()
for o in set(details.objects)-before:
    if o.get("ship_part"):parent_keep(o,ship_root)
ship_root.rotation_euler=old_roll;update()

# Remove only the isolated stone at the base of the falling stream, preserving coastal rockwork.
river=D["река"]
stones=[]
for o in scene.objects:
    if o.type!="MESH" or not o.name.lower().startswith(("камень","скала","сланец","базальт")):continue
    c=world_center(o);d=world_bounds(o)[1]-world_bounds(o)[0]
    if -2.35<c.x<-.75 and -1.35<c.y<1.95 and .08<c.z<.48 and max(d)<.62:
        stones.append(o)
stone_names=[o.name for o in stones]
remove_objects(stones)
# Raise only the lower tentacle segments, preserving connected suction cups and the original eight arms.
kc=collection("12")
arms=[o for o in kc.objects if o.get("arm")]
update()
def lower_delta(p):
    # The stream top inside the lip is about .76; lift the submerged tip clear,
    # also keep it within the inner circular cross-section of the porcelain.
    if p.x<-4.25 or p.x>-2.76 or p.z>1.28:return Vector((0,0,0))
    k=max(0,min(1,(1.28-p.z)/.44))
    lift=.23*k*k*(3-2*k)
    z=p.z+lift
    if p.x<-2.9:
        ymin=2.54-math.sqrt(max(0,2.28**2-(p.y-.55)**2))
        lift=max(lift,ymin+.045-p.z)
    return Vector((0,0,max(0,lift)))
deformed=0
for o in arms:
    if o.get("arm") not in (3,4,5):continue
    inv=o.matrix_world.inverted()
    for v in o.data.vertices:
        p=o.matrix_world@v.co;d=lower_delta(p)
        if d.length>0:v.co=inv@(p+d);deformed+=1
    o.data.update()
for o in kc.objects:
    if not o.name.startswith(("Венчик присоски","Сердцевина присоски")):continue
    p=world_center(o)
    if p.z<1.28 and -4.25<p.x<-2.76:
        d=lower_delta(p)
        if d.length:setworld(o,o.matrix_world.translation+d)

# Lamp: compact tightly wound springs with real hooks and mounting eyes, retained hierarchy.
lamp_col=collection("17")
remove_objects(names(("Лампа | возвратная пружина",),lamp_col.objects))
steel=get_mat("Лампа | сталь")
enamel=get_mat("Лампа | эмаль")
metal=get_mat("Лампа | тёмная латунь")
rubber=get_mat("Лампа | резина")
lower=D["Лампа | нижний шарнир Y"]
upper=D["Лампа | локтевой шарнир Y"]
head=D["Лампа | шарнир плафона Y"]
update()
def lamp_part(o,p):
    move_to(o,lamp_col);parent_keep(o,p);return o
def spring(a,b,parent):
    axis=(b-a).normalized()
    u=axis.orthogonal().normalized();v=axis.cross(u)
    # Anchor eyes on the arm, straight end hooks and a tight close-wound central coil.
    for p in (a,b):
        lamp_part(add_bar("Лампа | палец пружины",p+Vector((0,-.13,0)),p+Vector((0,.13,0)),.065,steel,vertices=20),parent)
    start=a+axis*.15;end=b-axis*.15
    pts=[a,start]
    for j in range(481):
        t=j/480
        radius=.075*min(1,t*20,(1-t)*20)
        pts.append(start.lerp(end,t)+radius*(u*math.cos(t*math.tau*24)+v*math.sin(t*math.tau*24)))
    pts.extend([end,b])
    lamp_part(add_curve("Лампа | натяжная пружина",pts,.023,steel),parent)
for a,b,p in ((lower.matrix_world.translation,upper.matrix_world.translation,lower),(upper.matrix_world.translation,head.matrix_world.translation,upper)):
    a=a.copy();b=b.copy();d=(b-a).normalized()
    for s in (-1,1):
        offset=Vector((0,s*.27,0))
        start=a.lerp(b,.13)+offset;end=a.lerp(b,.43)+offset
        spring(start,end,p)
    for t in (.27,.70):
        q=a.lerp(b,t)
        lamp_part(add_bar("Лампа | крепёж профиля",q+Vector((0,-.27,0)),q+Vector((0,.27,0)),.070,metal,vertices=20),p)
# Reduce clipped highlights and make lamp materials less mirror-like.
light=D["Лампа | источник света"]
light.data.energy=1000
light.data.size=2.5
light.data.color=(1,.90,.76)
for m in bpy.data.materials:
    if not m.use_nodes:continue
    bs=m.node_tree.nodes.get("Principled BSDF")
    if not bs:continue
    if m.name.startswith("Wood |"):
        bs.inputs["Roughness"].default_value=.52
    if m.name.startswith("Water"):
        bs.inputs["Roughness"].default_value=.24
    if m.name.startswith("Лампа | светящаяся колба"):
        bs.inputs["Emission Strength"].default_value=1.5
    if m.name.startswith("Лампа | эмаль"):
        bs.inputs["Roughness"].default_value=.38
if scene.world and scene.world.use_nodes:
    bg=scene.world.node_tree.nodes.get("Background")
    if bg:bg.inputs["Strength"].default_value=.48
    for n in scene.world.node_tree.nodes:
        if n.type=="BACKGROUND" and n!=bg:n.inputs["Strength"].default_value=.65
scene.view_settings.exposure=-.25
# Preserve the previous whole-table camera as an alternative, but set a tighter main shot.
cam=scene.camera
full=cam.copy();full.data=cam.data.copy()
collection("06").objects.link(full);full.name="Камера | общий вид с лампой"
cam.name="Камера | диорама крупным планом"
cam.data.type="PERSP";cam.data.lens=52
cam.location=(13.0,-17.8,7.0)
target=Vector((-.25,-.15,1.73))
cam.rotation_euler=(target-cam.location).to_track_quat("-Z","Y").to_euler()
cam.data.dof.use_dof=False
bounds=[Vector(p) for p in [(-8.1,-2.3,.0),(-8.1,3.15,5.1),(-2.8,-2.1,5.1),(7.7,-6.5,0),(6.9,5.9,0),(4,-1.4,3.8)]]
# Fit the miniatures, not the lamp base; the shade may enter from the upper right.
for _ in range(25):
    update()
    pts=[world_to_camera_view(scene,cam,p) for p in bounds]
    if all(.045<p.x<.955 and .045<p.y<.955 for p in pts):break
    cam.data.lens*=.96
# Additional cabin camera for visual verification of the transparent windows and interior.
close=cam.copy();close.data=cam.data.copy();collection("06").objects.link(close)
close.name="Камера | капитанская каюта"
close.location=(3.15,-3.35,1.26)
close.rotation_euler=(Vector((2.60,-1.44,1.03))-close.location).to_track_quat("-Z","Y").to_euler()
close.data.lens=88
scene.camera=cam
scene.render.filepath="//Preview.png"
scene.cycles.samples=48
scene.cycles.use_denoising=True
bpy.ops.object.select_all(action="DESELECT")
update()
scene["refined_v5"]=True
scene["refinement_summary"]="Transparent cabin windows, furnished captain's cabin, chart, new helmsman, compact lamp springs, closer camera and corrected tentacle"
report={"glass_panes":len(names(("Окно | стекло",))),"captain_parts":len([o for o in scene.objects if o.get("sailor_id")==0]),"helm_parts":len([o for o in scene.objects if o.get("sailor_id")==1]),"map_parts":len(names(("Карта |","Карта сокровищ | лист"))),"removed_stones":stone_names,"tentacle_vertices_adjusted":deformed,"lamp_springs":len(names(("Лампа | натяжная пружина",),lamp_col.objects)),"lamp_power":light.data.energy,"camera_lens":cam.data.lens,"objects":len(scene.objects)}
assert report["glass_panes"]==24 and report["map_parts"]>10 and report["lamp_springs"]==4
assert len(arms)==8 and deformed>0
assert light.parent==head
bpy.context.preferences.filepaths.save_version=0
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND),compress=True)
(ROOT/"refinement_v5.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
print(report)
