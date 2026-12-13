import bpy
import math
import random
import json
from pathlib import Path
from mathutils import Vector
random.seed(47)
ROOT = Path(__file__).resolve().parent
bpy.ops.object.select_all(action='SELECT')
bpy.ops.object.delete(use_global=False)
for datablocks in (bpy.data.meshes, bpy.data.curves, bpy.data.materials, bpy.data.cameras, bpy.data.lights):
    for block in list(datablocks):
        if block.users == 0:
            datablocks.remove(block)
scene = bpy.context.scene
scene.name = 'Игра масштабов | Мир в кружке'
scene['Project'] = 'Игра масштабов — огромный мир внутри маленькой кружки'
scene['Composition'] = 'Кружка лежит на боку; из неё вытекает река с островами и пиратским кораблём'
scene['Lighting direction'] = 'Север (+Y), немного правее (+X), по направлению движения корабля'
scene['Model notes'] = 'Все основные элементы — отдельные редактируемые меши, кривые и коллекции.'
COLLECTIONS = {}
for name in ['00 | Стол и окружение', '01 | Керамическая кружка', '02 | Внутренний мир кружки', '03 | Река и вода', '04 | Миниатюрные острова', '05 | Пиратский корабль', '06 | Свет и камера']:
    col = bpy.data.collections.new(name)
    scene.collection.children.link(col)
    COLLECTIONS[name] = col
CURRENT = COLLECTIONS['00 | Стол и окружение']

def use_collection(name):
    global CURRENT
    CURRENT = COLLECTIONS[name]

def link_obj(obj, collection=None):
    collection = collection or CURRENT
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    collection.objects.link(obj)
    return obj

def material(name, color, roughness=0.5, metallic=0.0, transmission=0.0, emission=None, emission_strength=0.0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*color, 1)
    m.use_nodes = True
    bs = m.node_tree.nodes.get('Principled BSDF')
    if bs:
        bs.inputs['Base Color'].default_value = (*color, 1)
        bs.inputs['Roughness'].default_value = roughness
        bs.inputs['Metallic'].default_value = metallic
        inp = bs.inputs.get('Transmission Weight') or bs.inputs.get('Transmission')
        if inp:
            inp.default_value = transmission
        coat = bs.inputs.get('Coat Weight') or bs.inputs.get('Clearcoat')
        if coat:
            coat.default_value = 0.22 if metallic < 0.5 else 0.12
        if emission:
            em = bs.inputs.get('Emission Color') or bs.inputs.get('Emission')
            if em:
                em.default_value = (*emission, 1)
            strength = bs.inputs.get('Emission Strength')
            if strength:
                strength.default_value = emission_strength
    return m
M = {}
M['wood'] = material('Wood | тёплый орех', (0.2, 0.075, 0.032), 0.32)
M['wood_light'] = material('Wood | светлая текстура', (0.38, 0.17, 0.075), 0.38)
M['wood_dark'] = material('Wood | тёмные прожилки', (0.075, 0.026, 0.012), 0.52)
M['ceramic'] = material('Ceramic | слоновая кость', (0.84, 0.78, 0.63), 0.2)
M['ceramic_blue'] = material('Ceramic | кобальтовая роспись', (0.035, 0.12, 0.29), 0.24, 0.15)
M['gold'] = material('Gold | декоративная латунь', (0.72, 0.42, 0.12), 0.22, 0.78)
M['water'] = material('Water | бирюзовая прозрачная вода', (0.006, 0.44, 0.57), 0.17, 0.08, 0.16)
M['water_deep'] = material('Water | глубокий синий', (0.008, 0.12, 0.24), 0.17, 0.12, 0.18)
M['foam'] = material('Foam | морская пена', (0.82, 0.96, 0.96), 0.24)
M['sand'] = material('Sand | тёплый песок', (0.72, 0.52, 0.29), 0.82)
M['grass'] = material('Grass | сочная зелень', (0.1, 0.31, 0.13), 0.9)
M['grass_light'] = material('Grass | молодая трава', (0.26, 0.48, 0.18), 0.86)
M['rock'] = material('Rock | серый камень', (0.22, 0.25, 0.25), 0.92)
M['rock_light'] = material('Rock | светлые грани', (0.39, 0.42, 0.4), 0.9)
M['stone'] = material('Stone | старый известняк', (0.62, 0.57, 0.43), 0.88)
M['snow'] = material('Snow | вершины', (0.86, 0.91, 0.94), 0.78)
M['leaf'] = material('Palm | тёмные листья', (0.055, 0.24, 0.11), 0.82)
M['leaf_light'] = material('Palm | светлые листья', (0.2, 0.42, 0.16), 0.82)
M['hull'] = material('Ship | тёмный красно-коричневый корпус', (0.16, 0.038, 0.022), 0.3)
M['hull_light'] = material('Ship | доски корпуса', (0.34, 0.09, 0.035), 0.36)
M['sail'] = material('Ship | чёрный парус', (0.018, 0.024, 0.032), 0.82)
M['sail_cream'] = material('Ship | парус цвета льна', (0.72, 0.62, 0.42), 0.88)
M['rope'] = material('Rope | канаты', (0.48, 0.31, 0.15), 0.85)
M['red'] = material('Fabric | алый флаг', (0.46, 0.025, 0.025), 0.75)
M['white'] = material('Fabric | рубашка', (0.86, 0.82, 0.69), 0.8)
M['black'] = material('Cloth | чёрный', (0.018, 0.022, 0.025), 0.8)
M['leather'] = material('Leather | ремни', (0.16, 0.065, 0.025), 0.7)
M['skin'] = material('Skin | лица', (0.55, 0.3, 0.17), 0.72)
M['beard'] = material('Beard | борода', (0.075, 0.034, 0.018), 0.9)
M['lantern'] = material('Lantern | тёплое свечение', (0.95, 0.42, 0.09), 0.25, 0.05, 0.0, (1.0, 0.22, 0.025), 2.2)
M['sky'] = material('Backdrop | небесно-голубой', (0.2, 0.48, 0.78), 0.9)
M['roof'] = material('Roof | красная черепица', (0.36, 0.075, 0.045), 0.8)
M['window'] = material('Window | тёмное стекло', (0.018, 0.055, 0.075), 0.2, 0.1)

def apply_material(obj, mat):
    if mat:
        obj.data.materials.append(mat)
    return obj

def smooth(obj):
    if obj.type == 'MESH':
        for p in obj.data.polygons:
            p.use_smooth = True
    return obj

def bevel(obj, width=0.04, segments=3):
    mod = obj.modifiers.new('Soft crafted edges', 'BEVEL')
    mod.width = width
    mod.segments = segments
    mod.limit_method = 'ANGLE'
    obj.modifiers.new('Weighted corner normals', 'WEIGHTED_NORMAL')
    return obj

def cube(name, loc, scale, mat=None, bevel_width=0.0, collection=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.dimensions = scale
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if mat:
        apply_material(o, mat)
    if bevel_width:
        bevel(o, bevel_width, 3)
    return link_obj(o, collection)

def uv_sphere(name, loc, scale, mat=None, segments=20, rings=12, collection=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=max(segments,24), ring_count=max(rings,14), radius=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    if mat:
        apply_material(o, mat)
    smooth(o)
    return link_obj(o, collection)

def ico(name, loc, scale, mat=None, subdivisions=2, collection=None):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=3, radius=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    for v in o.data.vertices:
        x,y,z = v.co
        v.co *= 1+.085*math.sin(4*x+3*z)*math.cos(3*y-z)
    smooth(o)
    if mat:
        apply_material(o, mat)
    return link_obj(o, collection)

def cylinder(name, loc, radius, depth, mat=None, vertices=16, collection=None, bevel_width=0.0):
    bpy.ops.mesh.primitive_cylinder_add(vertices=max(32,vertices) if vertices!=4 else 4, radius=radius, depth=depth, location=loc)
    o = bpy.context.object
    o.name = name
    if mat:
        apply_material(o, mat)
    if bevel_width:
        bevel(o, bevel_width, 2)
    return link_obj(o, collection)

def cone(name, loc, radius1, radius2, depth, mat=None, vertices=16, collection=None):
    bpy.ops.mesh.primitive_cone_add(vertices=max(32,vertices) if vertices!=4 else 4, radius1=radius1, radius2=radius2, depth=depth, location=loc)
    o = bpy.context.object
    o.name = name
    if mat:
        apply_material(o, mat)
    return link_obj(o, collection)

def torus(name, loc, major, minor, mat=None, rotation=(0, 0, 0), collection=None, major_segments=48, minor_segments=12):
    bpy.ops.mesh.primitive_torus_add(major_segments=major_segments, minor_segments=minor_segments, major_radius=major, minor_radius=minor, location=loc, rotation=rotation)
    o = bpy.context.object
    o.name = name
    if mat:
        apply_material(o, mat)
    smooth(o)
    return link_obj(o, collection)

def line(name, points, radius, mat=None, collection=None, cyclic=False, resolution=2):
    cu = bpy.data.curves.new(name + ' | curve', 'CURVE')
    cu.dimensions = '3D'
    cu.resolution_u = 16
    cu.bevel_depth = radius
    cu.bevel_resolution = resolution
    sp = cu.splines.new('POLY')
    sp.points.add(len(points) - 1)
    for p, co in zip(sp.points, points):
        p.co = (co[0], co[1], co[2], 1)
    sp.use_cyclic_u = cyclic
    ob = bpy.data.objects.new(name, cu)
    if mat:
        ob.data.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob

def bezier_line(name, points, radius, mat=None, collection=None, resolution=16):
    cu = bpy.data.curves.new(name + ' | bezier', 'CURVE')
    cu.dimensions = '3D'
    cu.resolution_u = resolution
    cu.bevel_depth = radius
    cu.bevel_resolution = 4
    sp = cu.splines.new('BEZIER')
    sp.bezier_points.add(len(points) - 1)
    for bp, co in zip(sp.bezier_points, points):
        bp.co = co
        bp.handle_left_type = 'AUTO'
        bp.handle_right_type = 'AUTO'
    ob = bpy.data.objects.new(name, cu)
    if mat:
        ob.data.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob

def between(name, a, b, radius, mat=None, vertices=12, collection=None):
    a, b = (Vector(a), Vector(b))
    d = b - a
    o = cylinder(name, (a + b) * 0.5, radius, d.length, mat, vertices, collection)
    o.rotation_mode = 'QUATERNION'
    o.rotation_quaternion = d.to_track_quat('Z', 'Y')
    return o

def mesh_obj(name, verts, faces, mat=None, collection=None, smooth_faces=False):
    me = bpy.data.meshes.new(name + ' | mesh')
    me.from_pydata(verts, [], faces)
    me.materials.clear()
    if mat:
        me.materials.append(mat)
    me.update()
    ob = bpy.data.objects.new(name, me)
    (collection or CURRENT).objects.link(ob)
    if smooth_faces:
        smooth(ob)
    return ob

def text_obj(body, name, loc, size, mat, rotation=(math.pi / 2, 0, 0), align='CENTER'):
    cu = bpy.data.curves.new(name + ' | text', 'FONT')
    cu.body = body
    cu.size = size
    cu.align_x = align
    cu.extrude = 0.0015
    ob = bpy.data.objects.new(name, cu)
    ob.location = loc
    ob.rotation_euler = rotation
    if mat:
        cu.materials.append(mat)
    CURRENT.objects.link(ob)
    return ob
use_collection('00 | Стол и окружение')
cube('Столешница | массив ореха', (0, 0, -0.22), (14.2, 9.8, 0.42), M['wood'], 0.12)
for y in [-4.0, -2.0, 0.0, 2.0, 4.0]:
    line('Шов деревянной доски', [(-6.95, y, -0.005), (6.95, y, -0.005)], 0.009, M['wood_dark'])
tree = M['wood'].node_tree
coords = tree.nodes.new('ShaderNodeTexCoord')
stretch = tree.nodes.new('ShaderNodeVectorMath')
stretch.operation = 'MULTIPLY'
stretch.inputs[1].default_value = (3,68,8)
noise = tree.nodes.new('ShaderNodeTexNoise')
noise.inputs['Scale'].default_value = 1.4
noise.inputs['Distortion'].default_value = .38
grain = tree.nodes.new('ShaderNodeValToRGB')
grain.color_ramp.elements[0].color = (.105,.03,.012,1)
grain.color_ramp.elements[1].color = (.56,.265,.1,1)
tree.links.new(coords.outputs['Generated'],stretch.inputs[0])
tree.links.new(stretch.outputs[0],noise.inputs[0])
tree.links.new(noise.outputs[0],grain.inputs[0])
tree.links.new(grain.outputs[0],tree.nodes['Principled BSDF'].inputs[0])
for x in [-6.65, 6.65]:
    for y in [-4.1, -2.05, 0, 2.05, 4.1]:
        uv_sphere('Кованый гвоздь столешницы', (x, y, 0.012), (0.035, 0.035, 0.012), M['gold'], 12, 8)
for x in [-5.9, 5.9]:
    for y in [-3.85, 3.85]:
        cube('Ножка стола | резная', (x, y, -1.02), (0.42, 0.42, 1.65), M['wood'], 0.08)
        cube('Опорная пятка ножки', (x, y, -1.78), (0.54, 0.54, 0.16), M['wood_light'], 0.05)
for y in [-3.85, 3.85]:
    cube('Поперечная царга стола', (0, y, -0.82), (11.7, 0.18, 0.28), M['wood_dark'], 0.04)
for x in [-5.9, 5.9]:
    cube('Боковая царга стола', (x, 0, -0.82), (0.18, 7.6, 0.28), M['wood_dark'], 0.04)
cube('Голубая студийная площадка', (0, 0, -2.0), (200, 200, 0.12), M['sky'], 0.0)
world = bpy.data.worlds.new('Небесно-голубое окружение') if not bpy.data.worlds else bpy.data.worlds[0]
scene.world = world
world.use_nodes = True
world.node_tree.nodes['Background'].inputs['Color'].default_value = (0.2, 0.47, 0.78, 1)
world.node_tree.nodes['Background'].inputs['Strength'].default_value = 0.72
use_collection('01 | Керамическая кружка')
from math import sin, cos, pi, tau, exp, sqrt

# Closed lathe with flat end caps and rounded lip. The axis is parallel to X.
def loft(name, rings, mat):
    n = len(rings[0])
    faces = []
    for k in range(len(rings)-1):
        for j in range(n):
            a = k*n+j
            b = k*n+(j+1)%n
            faces.append((a,b,b+n,a+n))
    last = (len(rings)-1)*n
    faces.extend([tuple(reversed(range(n))), tuple(range(last,last+n))])
    obj = mesh_obj(name, [p for ring in rings for p in ring], faces, mat, smooth_faces=True)
    for poly in list(obj.data.polygons)[-2:]:
        poly.use_smooth = False
    return obj

def circle(x,r):
    return [(x, .25+r*cos(i*tau/192), 1.63+r*sin(i*tau/192)) for i in range(192)]

profile = [(-6.35,1.35),(-6.35,1.44)]
profile += [(-6.17-.18*cos(i*pi/32),1.44+.18*sin(i*pi/32)) for i in range(1,17)]
profile += [(-3.04+.09*sin(i*pi/32),1.53+.09*cos(i*pi/32)) for i in range(33)]
profile += [(-5.95,1.44),(-6.08,1.41),(-6.12,1.32)]
mug = loft('Кружка | полая керамика с толщиной стенок', [circle(*p) for p in profile], M['ceramic'])
for x,r,key in [(-6.11,.02,'gold'),(-6,.04,'ceramic_blue'),(-3.37,.016,'gold'),(-3.25,.055,'ceramic_blue'),(-3.1,.022,'gold')]:
    torus('Ободок', (x,.25,1.63),1.62-r*.76,r,M[key],(0,pi/2,0),major_segments=192)
handle = bezier_line('Большая ручка кружки', [(-5.92,.25,3.1),(-5.91,.25,3.64),(-5.55,.25,4.02),(-4.78,.25,4.14),(-4,.25,3.88),(-3.83,.25,3.1)],.158,M['ceramic'],resolution=32)
handle.data.bevel_resolution = 8
for x in [-5.92,-3.83]:
    uv_sphere('Крепление ручки',(x,.25,3.23),(.235,.21,.105),M['ceramic'],48,24)
    torus('Латунь',(x,.25,3.31),.16,.018,M['gold'])

# Wrap compass in cylindrical coordinates so it follows the glaze.
def dial(a,r):
    t = .35 + r*cos(a)/1.62
    return (-4.68+r*sin(a), .25-1.626*cos(t), 1.63+1.626*sin(t))

for r,w,key in [(.84,.018,'gold'),(.78,.028,'ceramic_blue'),(.62,.011,'gold')]:
    line('Компас | шкала',[dial(i*tau/160,r) for i in range(160)],w,M[key],cyclic=True)
for i in range(48):
    a = i*tau/48
    line('Компас | деление',[dial(a,.65 if i%3==0 else .7),dial(a,.75)],.009,M['ceramic_blue'])
for i in range(8):
    a = i*pi/4
    for side in [-1,1]:
        pts = []
        for k in range(33):
            t = k/32
            r = (.61 if i%2==0 else .43)*t
            pts.extend([dial(a,r),dial(a+side*.39*(1-t),r+.14*(1-t))])
        mesh_obj('Компас | роза ветров',pts,[(j,j+1,j+3,j+2) for j in range(0,64,2)],M['gold' if side==1 else 'ceramic_blue'])
uv_sphere('Компас | ось',dial(0,0),(.09,)*3,M['gold'])

use_collection('02 | Внутренний мир кружки')
uv_sphere('Внутри кружки | склон',(-4.49,.25,.82),(1.56,1.15,.77),M['grass'],80,48)
for i in range(7):
    y = -.57+i*.27
    h = 1.07+.37*cos(i*2.5)
    cone('Внутри кружки | гора',(-4.62,y,1.16+h/2),.46,.02,h,M['rock'],48)
    cone('Внутри кружки | снег',(-4.62,y,1.16+h*.88),.14,.018,h*.27,M['snow'],48)
for i,(x,y,h) in enumerate([(-3.6,.6,.83),(-3.83,.18,1.03),(-3.5,-.13,.64),(-3.42,.32,.52)]):
    z = 1.25+h
    cylinder('Внутри кружки | башня',(x,y,1.25+h/2),.16,h,M['stone'],48)
    cylinder('Внутри кружки | карниз',(x,y,z),.18,.08,M['gold'],48)
    cone('Внутри кружки | кровля',(x,y,z+.19),.216,.01,.38,M['red'],48)
    for a in [-1.57,-.78,0,.78]:
        uv_sphere('Внутри кружки | окно',(x+.157*cos(a),y+.157*sin(a),z-.16),(.032,.032,.074),M['lantern'])
for i in range(14):
    y = random.choice([-1,1])*random.uniform(.47,.82)+.25
    cone('Внутри кружки | ель',(-3.77+random.uniform(-.22,.15),y,1.36),.13,.005,random.uniform(.44,.92),M['leaf'],32)

use_collection('03 | Река и вода')

def river_y(x):
    return .16+.41*sin((x+2.2)*.76)

def surface(x,y):
    return .19+.017*sin(6*x+4*y)*cos(5*y-2*x)+.009*sin(14*x+9*y)+.005*cos(25*y-2*x)

def signed_power(x,p):
    return math.copysign(abs(x)**p,x)

rings = []
for i in range(321):
    t = .001+.998*i/320
    x = 1.85-4.87*cos(pi*t)
    w = sin(pi*t)**.78*(1.78+.26*cos(1.8*x)+.12*cos(4*x))*(1+.42*exp(-((x-5.7)**2)))
    ring = []
    for j in range(160):
        a = j*tau/160
        u = cos(a)
        y = river_y(x)+w*u+.075*sin(8*x+4*u)*u*u*sin(pi*t)
        depth = surface(x,y)+.01
        z = -.01+depth*.5*(1+signed_power(sin(a),.31)*sin(pi*t)**.08)
        ring.append((x,y,z))
    rings.append(ring)
river = loft('Река | извилистая бирюзовая поверхность',rings,M['water'])

def cascade(t,u):
    return (-3.82+1.86*t+.15*sin(t*tau),.23+u*(.78+.15*cos(t*tau)),1.39-1.25*(3*t*t-2*t**3)+.028*cos(17*u+3*t)+.016*sin(33*u-6*t))
verts = [cascade(i/96,j/40-1) for i in range(97) for j in range(81)]
fall = mesh_obj('Водопад | поток из кружки',verts,[(a,a+81,a+82,a+1) for a in range(96*81) if a%81!=80],M['water'],smooth_faces=True)
fall.modifiers.new('Глубина','SOLIDIFY').thickness = .085
for i in range(21):
    u = random.uniform(-.97,.97)
    t = random.uniform(.12,.64)
    line('Водопад | струя',[cascade(t+k*.009,u+.008*sin(k*.22)) for k in range(29)],random.uniform(.007,.019),M['foam'])
for side in [-1,1]:
    for k in range(3):
        pts = []
        for i in range(61):
            t = i/60
            x = 2.99-3.9*t
            y = river_y(1.65)+side*(.24+.48*sin(pi*t*.72)+.12*k+.023*sin(t*24+k))
            pts.append((x,y,surface(x,y)-.002))
        line('Кильватерный след',pts,.017-.004*k,M['foam'])
for i in range(86):
    x,y = random.gauss(-2.28,.14),random.uniform(-.63,1)
    r = random.uniform(.016,.073)
    uv_sphere('Водопад | пена',(x,y,surface(x,y)+.04+random.random()**4*.2),(r,r,r*1.2),M['foam'],16,10)
for i in range(38):
    x = random.uniform(-1.9,5.7)
    y = river_y(x)+random.choice([-1,1])*random.uniform(.68,1.13)
    pts = [(x+.016*k,y+.027*sin(k*.25+i)) for k in range(random.randint(9,26))]
    line('Река | рябь',[(a,b,surface(a,b)-.003) for a,b in pts],.009,M['foam'])
use_collection('04 | Миниатюрные острова')

def create_island(name, cx, cy, rx, ry, seed, feature='palms'):
    rng = random.Random(seed)
    n = 96
    ring_r = [1.0, 0.88, 0.67, 0.43]
    ring_z = [-0.01, 0.24, 0.58, 0.72]
    verts = []
    faces = []
    noise = [1+.05*sin(i*tau*5/n)+.035*cos(i*tau*9/n+seed) for i in range(n)]
    for ring, (rad, z) in enumerate(zip(ring_r, ring_z)):
        for i in range(n):
            a = 2 * math.pi * i / n
            rr = rad * noise[i] * (1 + 0.035 * math.sin(3 * a + seed))
            zz = z + (.018*sin(6*a+seed) if ring else 0)
            verts.append((cx + math.cos(a) * rx * rr, cy + math.sin(a) * ry * rr, zz))
    verts.append((cx, cy, 0.72))
    for r in range(3):
        for i in range(n):
            a = r * n + i
            b = r * n + (i + 1) % n
            c = (r + 1) * n + (i + 1) % n
            d = (r + 1) * n + i
            faces.append((a, b, c, d))
    center = len(verts) - 1
    for i in range(n):
        faces.append((3 * n + i, 3 * n + (i + 1) % n, center))
    ob = mesh_obj(name + ' | скальные берега и травяная вершина', verts, faces, M['rock'])
    ob.data.materials.append(M['sand'])
    ob.data.materials.append(M['grass'])
    ob.data.materials.append(M['rock_light'])
    for poly in ob.data.polygons:
        idx = poly.index
        if idx < n:
            poly.material_index = 0
        elif idx < 2 * n:
            poly.material_index = 1
        else:
            poly.material_index = 2
    smooth(ob)
    sub = ob.modifiers.new("Берег", "SUBSURF")
    sub.levels = sub.render_levels = 2
    for k in range(7):
        a = 2 * math.pi * k / 7 + rng.uniform(-0.2, 0.2)
        rr = rng.uniform(0.85, 1.01)
        loc = (cx + math.cos(a) * rx * rr, cy + math.sin(a) * ry * rr, 0.1)
        sc = rng.uniform(0.16, 0.31)
        ico(name + ' | прибрежный валун', loc, (sc * 1.25, sc, sc * 0.98), M['rock_light'] if k % 2 else M['rock'], 1)
    for k in range(10):
        a = rng.uniform(0, math.tau)
        rr = rng.uniform(0.18, 0.44)
        x = cx + math.cos(a) * rx * rr
        y = cy + math.sin(a) * ry * rr
        for q in range(3):
            dx = rng.uniform(-0.05, 0.05)
            dy = rng.uniform(-0.05, 0.05)
            between(name + ' | пучок травы', (x + dx, y + dy, 0.58), (x + dx + rng.uniform(-0.04, 0.04), y + dy, 0.83), 0.012, M['grass_light'], 6)
    if feature in ('palms', 'village', 'lighthouse', 'ruins'):
        count = 2 if feature in ('lighthouse', 'ruins') else 3
        for k in range(count):
            a = rng.uniform(0, math.tau)
            rr = rng.uniform(0.27, 0.46)
            if seed in (11,19,31):
                a = (k+1)*pi/(count+1)
            px = cx + math.cos(a) * rx * rr
            py = cy + math.sin(a) * ry * rr
            create_palm(name + ' | пальма ' + str(k + 1), px, py, 0.62, rng.uniform(0.62, 0.92) if seed==42 else rng.uniform(0.75, 1.05), rng)
    return ob

def create_palm(name, x, y, z, height, rng):
    pts = []
    for i in range(6):
        t = i / 5
        pts.append((x + 0.1 * t * t, y + 0.035 * math.sin(t * math.pi), z + height * t))
    bezier_line(name + ' | изогнутый ствол', pts, 0.045, M['wood_light'])
    for i in range(1, 5):
        t = i / 5
        torus(name + ' | кольцо ствола', (x + 0.1 * t * t, y + 0.035 * math.sin(t * math.pi), z + height * t), 0.045 * (1 - t * 0.3), 0.009, M['wood_dark'])
    crown = pts[-1]
    for k in range(7):
        a = 2 * math.pi * k / 7 + rng.uniform(-0.18, 0.18)
        length = rng.uniform(0.48, 0.72)
        direction = Vector((math.cos(a), math.sin(a), rng.uniform(-0.22, -0.05)))
        start = Vector(crown)
        end = start + direction * length
        verts = []
        faces = []
        for j in range(9):
            t = j / 8
            center = start.lerp(end, t) + Vector((0, 0, 0.16 * math.sin(math.pi * t)))
            width = 0.18 * math.sin(math.pi * t) ** 0.75
            side = Vector((-direction.y, direction.x, 0)).normalized()
            verts.append(tuple(center - side * width / 2))
            verts.append(tuple(center + side * width / 2))
        for j in range(8):
            faces.append((2 * j, 2 * j + 1, 2 * j + 3, 2 * j + 2))
        leaf = mesh_obj(name + ' | пальмовый лист', verts, faces, M['leaf'] if k % 2 else M['leaf_light'])
        smooth(leaf)
        sol = leaf.modifiers.new('Толщина листа', 'SOLIDIFY')
        sol.thickness = 0.012
        vein = [tuple(start.lerp(end, t) + Vector((0, 0, 0.16 * math.sin(math.pi * t)))) for t in [0, 0.25, 0.5, 0.75, 1]]
        line(name + ' | прожилка листа', vein, 0.009, M['leaf'])
    for k in range(3):
        a = 2 * math.pi * k / 3
        uv_sphere(name + ' | кокос', (crown[0] + 0.08 * math.cos(a), crown[1] + 0.08 * math.sin(a), crown[2] - 0.1), (0.055, 0.055, 0.06), M['wood_dark'], 12, 8)
islands = []
islands.append(create_island('Остров 01 | руины и пальмы', -1.65, 2.35, 1.2, 0.92, 11, 'ruins'))
islands.append(create_island('Остров 02 | песчаная бухта', -0.22, -2.43, 1.12, 0.82, 19, 'palms'))
islands.append(create_island('Остров 03 | маяк и пристань', 4.65, 2.55, 1.2, 0.92, 31, 'lighthouse'))
islands.append(create_island('Остров 04 | тропический мыс', 4.46, -2.91, 1.1, 0.82, 42, 'palms'))
islands.append(create_island('Остров 05 | скальная арка', 5.85, 0.55, 0.78, 0.7, 53, "arch"))
for x in [-2.05, -1.45, -0.95]:
    cylinder('Руины | колонна', (x, 2.35, 1.08), 0.085, 0.72, M['stone'], 12)
    torus('Руины | капитель', (x, 2.35, 1.45), 0.1, 0.025, M['gold'])
bezier_line('Руины | полуразрушенная арка', [(-2.05, 2.35, 1.48), (-1.9, 2.35, 1.78), (-1.55, 2.35, 1.88), (-1.2, 2.35, 1.68), (-0.95, 2.35, 1.48)], 0.07, M['stone'])
for i in range(5):
    cube('Руины | каменная ступень', (-1.65 + i * 0.06, 1.75 - i * 0.12, 0.61 - i * 0.085), (0.72 - i * 0.06, 0.26, 0.08), M['stone'], 0.025)

def cottage(name, x, y, z, scale=1.0):
    cube(name + ' | стены', (x, y, z + 0.22 * scale), (0.48 * scale, 0.38 * scale, 0.42 * scale), M['stone'], 0.035)
    cone(name + ' | крыша', (x, y, z + 0.55 * scale), 0.38 * scale, 0.02, 0.42 * scale, M['roof'], 4)
    cube(name + ' | дверь', (x, y - 0.196 * scale, z + 0.15 * scale), (0.12 * scale, 0.018, 0.28 * scale), M['wood_dark'], 0.01)
    for dx in [-0.13, 0.13]:
        cube(name + ' | окно', (x + dx * scale, y - 0.2 * scale, z + 0.31 * scale), (0.075 * scale, 0.018, 0.075 * scale), M['window'], 0.006)
cottage('Островная хижина', -0.09, -2.72, 0.7, 0.78)
cottage('Домик смотрителя маяка', 4.35, 2.45, 0.72, 0.65)
cylinder('Маяк | каменная башня', (4.98, 2.62, 1.26), 0.22, 1.1, M['stone'], 20)
for z in [0.88, 1.2, 1.55]:
    torus('Маяк | декоративный пояс', (4.98, 2.62, z), 0.22, 0.018, M['gold'])
cylinder('Маяк | фонарная комната', (4.98, 2.62, 1.88), 0.20, 0.22, M["lantern"], 20)
cone('Маяк | красная крыша', (4.98, 2.62, 2.08), 0.34, 0.02, 0.34, M['roof'], 20)
uv_sphere('Маяк | лампа', (4.98, 2.62, 1.88), (0.12, 0.12, 0.11), M['lantern'], 16, 10)
for a in [0, math.pi / 2, math.pi, 3 * math.pi / 2]:
    cube('Маяк | окно', (4.98 + 0.205 * math.cos(a), 2.62 + 0.205 * math.sin(a), 1.35), (0.06, 0.025, 0.12), M['window'], 0.008)
for i in range(6):
    x = 4.05 - i * 0.22
    y = 1.75 - i * 0.06
    cube('Пристань | настил доски', (x, y, 0.78), (0.21, 0.55, 0.08), M['wood_light'], 0.025)
    for side in [-1, 1]:
        cylinder('Пристань | сваи', (x, y + side * 0.21, 0.38), 0.045, 0.78, M['wood_dark'], 10)
for z in [.94,1.43]:
    cylinder('Маяк | сигнальная полоса',(4.98,2.62,z),.222,.15,M['red'],48)
cylinder('Маяк | балкон',(4.98,2.62,1.77),.34,.055,M['black'],48)
torus('Маяк | перила',(4.98,2.62,1.92),.31,.015,M['black'])
for i in range(12):
    a = tau*i/12
    cylinder('Маяк | стойка',(4.98+.31*cos(a),2.62+.31*sin(a),1.84),.011,.16,M['black'])
for i in [0,2,5]:
    cylinder('Пристань | стойка',(4.05-i*.22,1.96-i*.06,.92),.021,.28,M['wood_dark'])
line('Пристань | поручень',[(4.05,1.96,1.05),(2.95,1.66,1.05)],.025,M['wood'])

bezier_line('Остров 05 | каменная арка', [(5.35, 0.55, 0.40), (5.4, 0.55, 1.35), (5.82, 0.55, 1.68), (6.24, 0.55, 1.34), (6.32, 0.55, 0.40)], 0.16, M['rock_light'])
use_collection('05 | Пиратский корабль')
ship_x = 1.65
ship_y = river_y(ship_x)
ship_z = .016

def beam(x):
    return .62*(1-(x/1.69)**2)**.55*(1-.085*x)

# A common set of frames keeps deck planking, railings and trim aligned.
stations = [-1.68+3.36*i/112 for i in range(113)]
profile = [(1,.58),(1,.625),(.99,.66),(.955,.69),(.91,.7),(-.91,.7),(-.955,.69),(-.99,.66),(-1,.625),(-1,.58)]
profile += [(-cos(a*pi/32),.58-.54*sin(a*pi/32)) for a in range(1,32)]
rings = [[(ship_x+x,ship_y+beam(x)*w,ship_z+z) for w,z in profile] for x in stations]
hull = loft('Корабль | цельный скульптурный корпус',rings,M['hull'])
hull.data.materials.append(M['wood_light'])
for p in hull.data.polygons:
    if p.index%len(profile)==4:
        p.material_index=1
for i in range(-5,6):
    pts = [(ship_x+x,ship_y+i*.09,ship_z+.701) for x in stations if abs(i*.09)<beam(x)*.91]
    line('Палуба | настил',pts,.005,M['wood_dark'])
for side in [-1,1]:
    def board(x,z):
        ratio = sqrt(1-((.58-z)/.54)**2) if z<.58 else .91
        return ship_x+x, ship_y+side*beam(x)*ratio, ship_z+z
    for z in [.26,.33,.53,.65,.96]:
        line('Корпус | отделка',[board(x,z) for x in stations],.019 if z<.9 else .03,M['gold' if z in [.26,.53,.96] else 'hull_light'])
    for x in stations[::8]:
        between('Поручень | балясина',board(x,.68),board(x,.96),.018,M['wood_light'])
    for x in [-1.12,-.74,-.37,0,.37,.74,1.12]:
        xyz = board(x,.43)
        torus('Иллюминатор | оправа',xyz,.059,.014,M['gold'],(pi/2,0,0))
        uv_sphere('Иллюминатор | стекло',xyz,(.057,.027,.057),M['window'])
between('Бушприт',(ship_x+1.36,ship_y,.73),(ship_x+2.2,ship_y,1.14),.039,M['wood'])
line('Штаг',[(ship_x+2.2,ship_y,1.14),(ship_x+.96,ship_y,2.25)],.012,M['rope'])
cube('Корабль | люк трюма', (ship_x - 0.3, ship_y, ship_z + 0.72), (0.5, 0.34, 0.045), M['wood_dark'], 0.025)
for i in range(5):
    cube('Корабль | планка люка', (ship_x - 0.5 + i * 0.1, ship_y, ship_z + 0.75), (0.045, 0.34, 0.025), M['wood_light'], 0.008)
masts = [(-0.62, 2.42, 0.78, 1.1, M['sail_cream']), (0.3, 2.85, 0.98, 1.12, M['sail']), (1.13, 2.22, 0.64, 0.84, M['sail_cream'])]
for mi, (mx, height, sailw, sailh, sailmat) in enumerate(masts):
    mastx = ship_x + mx
    basez = ship_z + 0.72
    topz = ship_z + height
    cylinder('Корабль | мачта ' + str(mi + 1), (mastx, ship_y, basez + (topz - basez) / 2), 0.055 if mi == 1 else 0.045, topz - basez, M['wood_dark'], 12)
    for t in [0.2, 0.45, 0.7, 0.92]:
        torus('Корабль | обруч мачты', (mastx, ship_y, basez + (topz - basez) * t), 0.055 if mi == 1 else 0.045, 0.012, M['gold'])
    zc = basez + (topz - basez) * 0.63
    between('Корабль | рея ' + str(mi + 1), (mastx - sailw * 0.7, ship_y, zc), (mastx + sailw * 0.7, ship_y, zc), 0.028, M['wood_light'], 10)
    sv = []
    sf = []
    nx = 36
    nz = 32
    for iz in range(nz + 1):
        v = iz / nz
        for ix in range(nx + 1):
            u = ix / nx
            xx = mastx + (u - 0.5) * sailw
            zz = zc + (v - 0.5) * sailh
            yy = ship_y - 0.1 - 0.14 * math.sin(math.pi * u) * math.sin(math.pi * v)
            sv.append((xx, yy, zz))
    for iz in range(nz):
        for ix in range(nx):
            a = iz * (nx + 1) + ix
            b = a + 1
            c = b + nx + 1
            d = a + nx + 1
            sf.append((a, b, c, d))
    sail = mesh_obj('Корабль | парус ' + str(mi + 1), sv, sf, sailmat, smooth_faces=True)
    so = sail.modifiers.new('Ткань паруса', 'SOLIDIFY')
    so.thickness = 0.012
    for v in [0.08, 0.3, 0.52, 0.74, 0.94]:
        pts = []
        for ix in range(9):
            u = ix / 8
            pts.append((mastx + (u - 0.5) * sailw, ship_y - 0.108 - 0.14 * math.sin(math.pi * u) * math.sin(math.pi * v), zc + (v - 0.5) * sailh))
        line('Корабль | шов полотна', pts, 0.006, M['rope'])
    line('Корабль | канат рея', [(mastx - sailw * 0.55, ship_y - 0.03, zc - sailh * 0.5), (mastx + sailw * 0.55, ship_y - 0.03, zc - sailh * 0.5)], 0.012, M['rope'])
    for side in [-1, 1]:
        for offset in [-.18,.18]:
            foot = (mastx+offset,ship_y+side*beam(mx+offset)*.91,ship_z+.96)
            line('Корабль | ванта',[(mastx,ship_y,topz),foot],.009,M['rope'])
        line('Корабль | подвес рея',[(mastx,ship_y,topz),(mastx+side*sailw*.68,ship_y,zc)],.009,M['rope'])
uv_sphere('Флаг | череп', (ship_x + 0.3, ship_y - 0.252, ship_z + 1.93), (0.17, 0.035, 0.16), M['foam'], 20, 12)
uv_sphere('Флаг | челюсть черепа', (ship_x + 0.3, ship_y - 0.3, ship_z + 1.8), (0.12, 0.03, 0.065), M['foam'], 16, 10)
for dx in [-0.065, 0.065]:
    uv_sphere('Флаг | глазница', (ship_x + 0.3 + dx, ship_y - 0.29, ship_z + 1.96), (0.035, 0.018, 0.045), M['black'], 12, 8)
line('Флаг | скрещённая кость 1', [(ship_x + 0.1, ship_y - 0.275, ship_z + 1.72), (ship_x + 0.5, ship_y - 0.275, ship_z + 2.13)], 0.018, M['foam'])
line('Флаг | скрещённая кость 2', [(ship_x + 0.1, ship_y - 0.275, ship_z + 2.13), (ship_x + 0.5, ship_y - 0.275, ship_z + 1.72)], 0.018, M['foam'])
for x in [ship_x + 0.1, ship_x + 0.5]:
    for z in [ship_z + 1.72, ship_z + 2.13]:
        uv_sphere('Флаг | конец кости', (x, ship_y - 0.31, z), (0.035, 0.025, 0.035), M['foam'], 10, 6)
flagverts = [(ship_x + 0.3, ship_y, ship_z + 2.88), (ship_x + 0.95, ship_y - 0.02, ship_z + 2.78), (ship_x + 0.7, ship_y - 0.02, ship_z + 2.62), (ship_x + 0.3, ship_y, ship_z + 2.67)]
flag = mesh_obj('Корабль | развевающийся красный флаг', flagverts, [(0, 1, 2, 3)], M['red'])
flag.modifiers.new('Толщина флага', 'SOLIDIFY').thickness = 0.012
cylinder('Штурвал | опора',(ship_x-1.02,ship_y,ship_z+.86),.04,.38,M['wood'])
wheel_center = (ship_x - 1.02, ship_y, ship_z + 1.05)
torus('Корабль | штурвал', wheel_center, 0.19, 0.025, M['gold'], (math.pi / 2, 0, 0), major_segments=24, minor_segments=8)
for i in range(8):
    a = math.tau * i / 8
    p = (wheel_center[0] + 0.18 * math.sin(a), wheel_center[1] - 0.02, wheel_center[2] + 0.18 * math.cos(a))
    between('Корабль | спица штурвала', (wheel_center[0], wheel_center[1] - 0.02, wheel_center[2]), p, 0.012, M['wood_light'], 8)

def barrel(name, x, y, z, scale=1.0):
    cylinder(name + ' | корпус', (x, y, z + 0.16 * scale), 0.13 * scale, 0.32 * scale, M['wood'], 16)
    for dz in [0.03, 0.15, 0.28]:
        torus(name + ' | обруч', (x, y, z + dz * scale), 0.13 * scale, 0.012 * scale, M['gold'])
    cylinder(name + ' | крышка', (x, y, z + 0.29 * scale), 0.115 * scale, 0.025 * scale, M['wood_light'], 16)
barrel('Бочка на палубе', ship_x - 0.85, ship_y - 0.2, ship_z + 0.72, 0.78)
barrel('Бочка у мачты', ship_x + 0.96, ship_y + 0.24, ship_z + 0.72, 0.7)
cube('Корабль | ящик с припасами', (ship_x - 0.38, ship_y + 0.22, ship_z + 0.86), (0.28, 0.25, 0.26), M['wood'], 0.025)
for xoff in [-0.11, 0, 0.11]:
    line('Ящик | доска крышки', [(ship_x - 0.38 + xoff, ship_y + 0.09, ship_z + 1.0), (ship_x - 0.38 + xoff, ship_y + 0.35, ship_z + 1.0)], 0.009, M['gold'])
for r in [0.09, 0.14, 0.19]:
    pts = []
    for i in range(40):
        a = math.tau * i / 39
        pts.append((ship_x + 0.42 + r * math.cos(a), ship_y - 0.25 + r * math.sin(a), ship_z + 0.716 + 0.005 * math.sin(a * 4)))
    line('Корабль | бухта каната', pts, 0.012, M['rope'])
cube('Карта сокровищ | пергамент', (ship_x - 0.05, ship_y - 0.23, ship_z + 0.9), (0.34, 0.24, 0.018), M['sand'], 0.008)
line('Карта сокровищ | маршрут', [(ship_x - 0.18, ship_y - 0.22, ship_z + 0.913), (ship_x - 0.08, ship_y - 0.14, ship_z + 0.914), (ship_x + 0.02, ship_y - 0.24, ship_z + 0.914), (ship_x + 0.14, ship_y - 0.17, ship_z + 0.914)], 0.006, M['red'])
for xoff in [-0.95, 0.92]:
    x = ship_x + xoff
    y = ship_y - 0.48
    between('Корабль | подвес фонаря', (x, y, ship_z + 0.93), (x, y, ship_z + 1.1), 0.012, M['gold'], 8)
    cube('Корабль | корпус фонаря', (x, y, ship_z + 1.1), (0.12, 0.1, 0.16), M['black'], 0.015)
    uv_sphere('Корабль | свет фонаря', (x, y - 0.055, ship_z + 1.1), (0.045, 0.025, 0.065), M['lantern'], 12, 8)

def pirate_person(name, x, y, z, coat, hat, pose='standing', beard_on=True):
    hip = (x, y, z + 0.13)
    shoulder = (x, y, z + 0.31)
    head = (x, y, z + 0.43)
    for side in [-1, 1]:
        lx = x + side * 0.055
        between(name + ' | нога', (lx, y, z + 0.02), (lx + side * 0.015, y, z + 0.15), 0.035, M['black'], 8)
        uv_sphere(name + ' | сапог', (lx + side * 0.02, y - 0.025, z + 0.035), (0.065, 0.09, 0.035), M['leather'], 12, 8)
    uv_sphere(name + ' | туловище', shoulder, (0.105, 0.085, 0.145), coat, 16, 10)
    torus(name + ' | пояс', (x, y, z + 0.25), 0.098, 0.018, M['gold'])
    for side in [-1, 1]:
        shoulder_pt = (x + side * 0.09, y, z + 0.34)
        elbow = (x + side * 0.16, y - 0.015, z + 0.24 if side < 0 else z + 0.3)
        hand = (x + side * 0.2, y - 0.03, z + 0.22 if side < 0 else z + 0.37)
        between(name + ' | рукав', shoulder_pt, elbow, 0.045, coat, 10)
        between(name + ' | предплечье', elbow, hand, 0.028, M['white'], 8)
        uv_sphere(name + ' | кисть', hand, (0.035, 0.035, 0.035), M['skin'], 12, 8)
    uv_sphere(name + ' | голова', head, (0.073, 0.068, 0.082), M['skin'], 16, 12)
    uv_sphere(name + ' | нос', (x + 0.065, y - 0.005, z + 0.435), (0.025, 0.022, 0.025), M['skin'], 10, 6)
    for side in [-1, 1]:
        uv_sphere(name + ' | глаз', (x + 0.048, y + side * 0.026, z + 0.46), (0.01, 0.009, 0.012), M['black'], 8, 6)
    if beard_on:
        uv_sphere(name + ' | борода', (x + 0.015, y, z + 0.375), (0.065, 0.065, 0.05), M['beard'], 12, 8)
    cylinder(name + ' | поля шляпы', (x, y, z + 0.51), 0.105, 0.025, hat, 16)
    cone(name + ' | шляпа', (x, y, z + 0.57), 0.075, 0.025, 0.12, hat, 12)
    cube(name + ' | пряжка', (x + 0.095, y - 0.075, z + 0.25), (0.035, 0.018, 0.045), M['gold'], 0.006)
    return head
captain_head = pirate_person('Капитан пиратов', ship_x + 0.92, ship_y - 0.12, ship_z + 0.72, M['red'], M['black'], 'captain', True)
between('Капитан | подзорная труба', (ship_x + 1.02, ship_y - 0.17, ship_z + 1.11), (ship_x + 1.28, ship_y - 0.18, ship_z + 1.19), 0.028, M['gold'], 12)
torus('Капитан | окуляр трубы', (ship_x + 1.28, ship_y - 0.18, ship_z + 1.19), 0.035, 0.009, M['black'], (0, math.pi / 2, 0), major_segments=16, minor_segments=8)
pirate_person('Рулевой с бородой', ship_x - 1.05, ship_y + 0.05, ship_z + 0.72, M['white'], M['red'], 'helm', True)
pirate_person('Матрос у главной мачты', ship_x + 0.05, ship_y + 0.18, ship_z + 0.72, M['white'], M['red'], 'standing', True)
pirate_person('Матрос с картой', ship_x - 0.3, ship_y - 0.18, ship_z + 0.72, M['leather'], M['red'], 'map', False)
pirate_person('Матрос на носу', ship_x + 0.6, ship_y + 0.24, ship_z + 0.72, M['white'], M['black'], 'standing', True)
use_collection('04 | Миниатюрные острова')
for i in range(5):
    x = 3.6 + i * 0.48
    y = 3.45 + 0.18 * math.sin(i * 1.7)
    z = 2.85 + 0.14 * math.sin(i)
    uv_sphere('Чайка | тело', (x, y, z), (0.09, 0.035, 0.035), M['foam'], 12, 8)
    bezier_line('Чайка | левое крыло', [(x, y, z), (x - 0.12, y, z + 0.08), (x - 0.25, y, z + 0.015)], 0.018, M['foam'])
    bezier_line('Чайка | правое крыло', [(x, y, z), (x + 0.12, y, z + 0.08), (x + 0.25, y, z + 0.015)], 0.018, M['foam'])
uv_sphere('Река | плавучий буй', (-1.55, -0.78, 0.3), (0.11, 0.11, 0.12), M['red'], 16, 10)
cone('Река | верхушка буя', (-1.55, -0.78, 0.43), 0.08, 0.0, 0.14, M['white'], 12)
line('Река | коряга', [(0.15, 1.1, 0.25), (0.48, 1.18, 0.27), (0.65, 1.12, 0.26)], 0.035, M['wood_dark'])
use_collection('06 | Свет и камера')

def aim(obj, target):
    obj.rotation_euler = (Vector(target) - obj.location).to_track_quat('-Z', 'Y').to_euler()
bpy.ops.object.light_add(type='AREA', location=(5.5, 7.5, 13.5))
key = bpy.context.object
key.name = 'Key | северный солнечный свет справа'
key.data.energy = 1850
key.data.shape = 'DISK'
key.data.size = 8.0
aim(key, (0.0, 0.0, 0.4))
link_obj(key)
bpy.ops.object.light_add(type='AREA', location=(-7.0, -5.0, 7.0))
fill = bpy.context.object
fill.name = 'Fill | мягкое отражение'
fill.data.energy = 620
fill.data.size = 7.0
aim(fill, (-1.0, 0.0, 0.6))
link_obj(fill)
bpy.ops.object.light_add(type='AREA', location=(1.0, 5.0, 8.0))
rim = bpy.context.object
rim.name = 'Rim | контровой свет'
rim.data.energy = 900
rim.data.size = 5.0
aim(rim, (1.0, 0.0, 1.0))
link_obj(rim)
bpy.ops.object.camera_add(location=(12.8, -16.8, 10.2))
cam = bpy.context.object
cam.name = 'Camera | северо-восточный ракурс диорамы'
aim(cam, (0.0, 0.0, 0.32))
cam.data.type = 'ORTHO'
cam.data.ortho_scale = 18.55
cam.data.lens = 52
scene.camera = cam
link_obj(cam)
scene.render.engine = 'CYCLES'
scene.cycles.samples = 24
scene.cycles.max_bounces = 6
scene.cycles.use_denoising = True
scene.render.resolution_x = 1920
scene.render.resolution_y = 1200
scene.render.resolution_percentage = 100
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
scene.render.film_transparent = False
scene.view_settings.view_transform = 'AgX'
scene.view_settings.look = 'AgX - Medium High Contrast'
key.data.color = (1,.85,.67)
fill.data.energy = 1080
bpy.ops.object.light_add(type='POINT', location=(-2.63,-.28,2.05))
lamp = bpy.context.object
lamp.name = 'Замок | рассвет'
lamp.data.energy = 27
lamp.data.color = (1,.72,.46)
lamp.data.shadow_soft_size = .55
link_obj(lamp)
scene.render.filepath = '//Preview.png'
bpy.ops.object.select_all(action='DESELECT')
for area in bpy.context.screen.areas:
    if area.type=='VIEW_3D':
        area.spaces.active.region_3d.view_perspective='CAMERA'
        area.spaces.active.overlay.show_overlays=False
        area.spaces.active.shading.color_type='MATERIAL'

for col in list(bpy.data.collections):
    if col.name == 'Collection' and not col.objects and not col.children:
        bpy.data.collections.remove(col)
bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/'ModelEtog.blend'),compress=True)
bpy.ops.render.render(write_still=True)
