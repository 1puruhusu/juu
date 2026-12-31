"""小銃のメッシュと焼き込みテクスチャを Blender(bpy) で作る。 python3 tools/build_rifle.py [preview.png]
座標は Minecraft のモデル単位(px): x=右, y=上, z=後ろ。銃口は -z。照星・照門の上端は y=12。"""
import bpy, bmesh, math, sys
from mathutils import Vector

bpy.ops.wm.read_factory_settings(use_empty=True)
S = 1 / 16
def P(x, y, z): return Vector((x * S, -z * S, y * S))
objs = []

def mesh(name, verts, faces, mat, bevel=0.09):
    me = bpy.data.meshes.new(name)
    me.from_pydata(verts, [], faces)
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.recalc_face_normals(bm, faces=bm.faces); bm.to_mesh(me); bm.free()
    o = bpy.data.objects.new(name, me); bpy.context.collection.objects.link(o)
    me.materials.append(MATS[mat])
    if bevel:
        m = o.modifiers.new('b', 'BEVEL'); m.width = bevel * S; m.segments = 2
        m.limit_method = 'ANGLE'; m.angle_limit = math.radians(35)
    objs.append(o)
    return o

def prism(name, profile, x0, x1, mat, bevel=0.09):
    """側面形 [(z,y)...] を x 方向に押し出す。"""
    n = len(profile)
    v = [P(x0, y, z) for z, y in profile] + [P(x1, y, z) for z, y in profile]
    f = [list(range(n)), list(range(n, 2 * n))]
    f += [[i, (i + 1) % n, (i + 1) % n + n, i + n] for i in range(n)]
    return mesh(name, v, f, mat, bevel)

def box(name, x0, x1, y0, y1, z0, z1, mat, bevel=0.07):
    return prism(name, [(z0, y0), (z1, y0), (z1, y1), (z0, y1)], x0, x1, mat, bevel)

def tube(name, cy, z0, z1, r, mat, seg=14, cx=8, bevel=0.05, r1=None):
    r1 = r if r1 is None else r1
    v = []
    for z, rr in ((z0, r), (z1, r1)):
        v += [P(cx + rr * math.cos(2 * math.pi * (i + .5) / seg), cy + rr * math.sin(2 * math.pi * (i + .5) / seg), z)
              for i in range(seg)]
    f = [list(range(seg)), list(range(seg, 2 * seg))]
    f += [[i, (i + 1) % seg, (i + 1) % seg + seg, i + seg] for i in range(seg)]
    return mesh(name, v, f, mat, bevel)

# ---- 材質: 色ムラ + 角の擦れ + 溝の影 + 上からの光 を発光色として作り、そのまま焼き込む ----
def material(name, base, dark, wear, grain=(30, 30, 30), wear_amount=1.0):
    m = bpy.data.materials.new(name); m.use_nodes = True
    nt = m.node_tree; nt.nodes.clear(); N = nt.nodes.new; L = nt.links.new
    def lin(c): return tuple(((v / 255) / 12.92 if v <= 10 else (((v / 255) + .055) / 1.055) ** 2.4) for v in c) + (1,)
    def mix(a, b, fac, mode='MIX'):
        n = N('ShaderNodeMix'); n.data_type = 'RGBA'; n.blend_type = mode
        for sock, val in ((0, fac), (6, a), (7, b)):
            if hasattr(val, 'is_linked'): L(val, n.inputs[sock])
            else: n.inputs[sock].default_value = val
        return n.outputs[2]
    def math_(op, a, b):
        n = N('ShaderNodeMath'); n.operation = op; n.use_clamp = True
        for i, val in enumerate((a, b)):
            if hasattr(val, 'is_linked'): L(val, n.inputs[i])
            else: n.inputs[i].default_value = val
        return n.outputs[0]
    geo = N('ShaderNodeNewGeometry')
    def noise(scale, detail=4):
        mp = N('ShaderNodeMapping'); L(geo.outputs['Position'], mp.inputs['Vector'])
        mp.inputs['Scale'].default_value = scale
        n = N('ShaderNodeTexNoise'); L(mp.outputs[0], n.inputs['Vector'])
        n.inputs['Scale'].default_value = 1; n.inputs['Detail'].default_value = detail
        return n.outputs['Fac']
    def ramp(v, lo, hi):
        n = N('ShaderNodeMapRange'); L(v, n.inputs[0])
        n.inputs[1].default_value = lo; n.inputs[2].default_value = hi
        return n.outputs[0]
    col = mix(lin(dark), lin(base), ramp(noise(grain), .35, .65))
    bev = N('ShaderNodeBevel'); bev.samples = 16; bev.inputs['Radius'].default_value = .2 * S
    dot = N('ShaderNodeVectorMath'); dot.operation = 'DOT_PRODUCT'
    L(bev.outputs[0], dot.inputs[0]); L(geo.outputs['True Normal'], dot.inputs[1])
    edge = ramp(dot.outputs['Value'], .995, .9)
    worn = math_('MULTIPLY', math_('MULTIPLY', edge, ramp(noise((14, 14, 14)), .4, .62)), wear_amount)
    col = mix(col, lin(wear), worn)
    scratch = math_('MULTIPLY', ramp(noise((90, 7, 90), 2), .68, .74), .25 * wear_amount)
    col = mix(col, lin(wear), scratch)
    ao = N('ShaderNodeAmbientOcclusion'); ao.inputs['Distance'].default_value = 1.2 * S; ao.samples = 32
    sh = ramp(ao.outputs['AO'], .15, 1.0)
    col = mix((.25, .25, .25, 1), (1, 1, 1, 1), sh), col
    col = mix(col[1], col[0], 1.0, 'MULTIPLY')
    sep = N('ShaderNodeSeparateXYZ'); L(geo.outputs['Normal'], sep.inputs[0])
    light = ramp(sep.outputs['Z'], -1, 1)
    col = mix(col, mix((.6, .6, .65, 1), (1.45, 1.43, 1.38, 1), light), 1.0, 'MULTIPLY')
    em = N('ShaderNodeEmission'); L(col, em.inputs['Color'])
    out = N('ShaderNodeOutputMaterial'); L(em.outputs[0], out.inputs['Surface'])
    return m

MATS = {
    'steel': material('steel', (62, 65, 70), (44, 46, 50), (168, 170, 172)),
    'black': material('black', (30, 31, 34), (22, 23, 25), (110, 112, 115), wear_amount=.7),
    'wood': material('wood', (126, 74, 38), (68, 36, 18), (176, 128, 80), grain=(38, 5, 38), wear_amount=.7),
    'poly': material('poly', (52, 54, 48), (40, 42, 37), (105, 106, 96), grain=(60, 60, 60), wear_amount=.5),
    'hole': material('hole', (10, 10, 11), (8, 8, 9), (20, 20, 20), wear_amount=0),
    'red': material('red', (215, 45, 30), (190, 35, 25), (230, 90, 60), wear_amount=0),
}

# ---- 機関部 ----
prism('upper', [(3.8, 8.7), (15.6, 8.7), (16, 9.1), (16, 10), (15.4, 10.3), (4.4, 10.3), (3.8, 9.9)], 7.2, 8.8, 'steel')
prism('lower', [(5.6, 7.7), (6.4, 7.2), (10.4, 7.2), (11, 7.6), (16, 7.6), (16, 8.75), (5.6, 8.75)], 7.28, 8.72, 'black')
box('rail', 7.5, 8.5, 10.2, 10.42, 4.4, 12.6, 'black', .04)
for i in range(12):
    box(f'tooth{i}', 7.42, 8.58, 10.38, 10.62, 4.6 + i * .68, 5.0 + i * .68, 'black', .04)
box('port', 8.74, 8.83, 9.1, 9.85, 7.2, 10.2, 'hole', .02)
box('bolt', 8.8, 8.87, 9.25, 9.7, 8.4, 10.0, 'steel', .03)
box('charging', 8.75, 9.55, 9.55, 9.85, 10.3, 10.8, 'steel', .08)
box('deflector', 8.75, 9.05, 9.0, 9.9, 10.9, 11.4, 'steel', .12)
for x0, x1 in ((7.12, 7.3), (8.7, 8.88)):
    for z, y in ((6.4, 8.25), (11.6, 8.1), (15.2, 8.2)):
        box('pin', x0, x1, y - .18, y + .18, z - .18, z + .18, 'steel', .1)
prism('selector', [(12.0, 8.15), (13.6, 8.35), (13.6, 8.6), (12.0, 8.55)], 7.08, 7.3, 'steel', .05)
box('magrelease', 8.7, 8.92, 7.9, 8.35, 9.9, 10.5, 'steel', .08)
# ---- 被筒・銃身 ----
tube('handguard', 9.15, -1.6, 3.6, 1.02, 'wood', seg=10, bevel=.08)
tube('cap_f', 9.15, -2.0, -1.55, 1.1, 'steel', seg=10)
tube('cap_r', 9.15, 3.55, 4.0, 1.14, 'steel', seg=10)
for i in range(3):
    for x0, x1 in ((6.93, 7.1), (8.9, 9.07)):
        box('vent', x0, x1, 9.0, 9.4, -1.0 + i * 1.5, -0.15 + i * 1.5, 'hole', .06)
tube('barrel', 9.0, -6.4, -1.8, .4, 'steel')
tube('gastube', 10.0, -5.6, 4.0, .24, 'black', seg=8)
box('gasblock', 7.45, 8.55, 8.5, 10.25, -6.1, -5.1, 'steel', .14)
tube('brake', 9.0, -8.2, -6.4, .58, 'black', seg=12, bevel=.08)
tube('bore', 9.0, -8.23, -8.1, .26, 'hole', seg=12, bevel=0)
for z in (-7.75, -7.1):
    for x0, x1 in ((7.39, 7.55), (8.45, 8.61)):
        box('slot', x0, x1, 8.82, 9.18, z, z + .35, 'hole', .03)
tube('rod', 8.35, -6.0, -1.8, .13, 'steel', seg=8, bevel=0)
# ---- 照準器 ----
prism('fs_base', [(-6.1, 10.2), (-5.2, 10.2), (-5.5, 10.8), (-6.0, 10.8)], 7.5, 8.5, 'black')
box('fs_post', 7.9, 8.1, 10.7, 11.78, -5.86, -5.66, 'black', .02)
box('fs_tip', 7.86, 8.14, 11.72, 12.0, -5.9, -5.62, 'red', .03)
for x0, x1 in ((7.5, 7.68), (8.32, 8.5)):
    prism('fs_ear', [(-6.05, 10.7), (-5.5, 10.7), (-5.62, 12.1), (-5.95, 12.1)], x0, x1, 'black', .05)
box('rs_base', 7.35, 8.65, 10.3, 10.95, 13.0, 14.2, 'black', .14)
for x0, x1 in ((7.42, 7.7), (8.3, 8.58)):
    prism('rs_ear', [(13.2, 10.9), (14.0, 10.9), (13.8, 12.0), (13.35, 12.0)], x0, x1, 'black', .06)
# ---- 弾倉（曲がった形） ----
front = [(7.0, 7.4), (6.75, 5.8), (6.25, 4.3), (5.45, 2.9)]
back = [(7.55, 2.0), (8.55, 3.55), (9.25, 5.4), (9.6, 7.4)]
prism('mag', front + back, 7.4, 8.6, 'black', .14)
prism('magfloor', [(5.3, 2.95), (5.5, 3.1), (7.6, 2.2), (7.75, 1.85), (7.55, 1.6), (5.25, 2.65)], 7.32, 8.68, 'steel', .08)
for dz in (.75, 1.55):
    for x0, x1 in ((7.33, 7.42), (8.58, 8.67)):
        prism('rib', [(7.0 + dz, 7.1), (6.75 + dz, 5.8), (6.25 + dz, 4.3), (5.6 + dz, 3.15),
                      (5.9 + dz, 2.98), (6.55 + dz, 4.2), (7.05 + dz, 5.75), (7.3 + dz, 7.1)], x0, x1, 'black', .03)
# ---- 引き金まわり・握把 ----
prism('guard', [(10.0, 7.3), (10.25, 6.15), (10.6, 5.95), (12.7, 5.95), (12.85, 6.2), (10.65, 6.2), (10.5, 6.35),
                (10.28, 7.3)], 7.72, 8.28, 'black', .05)
prism('trigger', [(11.3, 7.3), (11.75, 7.3), (11.55, 6.7), (11.7, 6.3), (11.45, 6.28), (11.2, 6.75)], 7.82, 8.18, 'steel', .05)
prism('grip', [(12.4, 7.65), (14.5, 7.65), (14.8, 7.0), (16.1, 3.6), (15.7, 3.2), (14.1, 3.2), (13.8, 3.55),
               (13.1, 5.6), (12.55, 6.5)], 7.38, 8.62, 'poly', .32)
for i in range(6):
    y = 4.0 + i * .42
    for x0, x1 in ((7.34, 7.4), (8.6, 8.66)):
        prism('check', [(13.75 - i * .12, y), (15.3 - i * .15, y), (15.25 - i * .15, y + .16), (13.8 - i * .12, y + .16)],
              x0, x1, 'poly', .02)
# ---- 銃床 ----
prism('tang', [(15.8, 7.7), (17.2, 7.9), (17.2, 10.0), (15.8, 10.2)], 7.3, 8.7, 'steel')
prism('stock', [(17.0, 7.85), (19.2, 7.2), (23.4, 5.6), (23.9, 5.8), (23.9, 9.75), (23.3, 10.05), (17.0, 9.95)],
      7.32, 8.68, 'wood', .42)
prism('buttpad', [(23.75, 5.55), (24.35, 5.7), (24.35, 9.85), (23.75, 10.1)], 7.28, 8.72, 'black', .2)
box('swivel', 7.8, 8.2, 6.0, 6.45, 21.4, 22.2, 'steel', .1)

# ---- 結合して UV 展開し、焼き込む ----
for o in objs:
    base = o.name.split('.')[0]
    part = 'mag' if base in ('mag', 'magfloor', 'rib') else 'bolt' if base in ('bolt', 'charging') else 'body'
    o.vertex_groups.new(name=part).add(range(len(o.data.vertices)), 1.0, 'REPLACE')
bpy.ops.object.select_all(action='DESELECT')
for o in objs: o.select_set(True)
bpy.context.view_layer.objects.active = objs[0]
bpy.ops.object.convert(target='MESH')
bpy.ops.object.join()
gun = bpy.context.object
bpy.ops.object.mode_set(mode='EDIT'); bpy.ops.mesh.select_all(action='SELECT')
bpy.ops.uv.smart_project(angle_limit=math.radians(55), island_margin=0.003)
bpy.ops.object.mode_set(mode='OBJECT')
SIZE = 1024
img = bpy.data.images.new('rifle', SIZE, SIZE, alpha=True)
for m in gun.data.materials:
    n = m.node_tree.nodes.new('ShaderNodeTexImage'); n.image = img; m.node_tree.nodes.active = n
sc = bpy.context.scene
sc.render.engine = 'CYCLES'; sc.cycles.samples = 24; sc.cycles.device = 'CPU'
bpy.ops.object.bake(type='EMIT', margin=6)
A = 'src/main/resources/assets/juu/'
img.filepath_raw = A + 'textures/item/rifle.png'; img.file_format = 'PNG'; img.save()

# ---- OBJ 出力（Forge の単位: 1.0 = 16px） ----
me = gun.data
me.calc_loop_triangles()
uv = me.uv_layers.active.data
names = [g.name for g in gun.vertex_groups]
def export(filename, part, dz=0.0):
    out = ['mtllib rifle.mtl', 'usemtl rifle']
    tris = 0
    for t in me.loop_triangles:
        if names[me.vertices[t.vertices[0]].groups[0].group] != part: continue
        for li, vi in zip(t.loops, t.vertices):
            v = me.vertices[vi].co; n = me.corner_normals[li].vector; u = uv[li].uv
            out.append(f'v {v.x:.5f} {v.z:.5f} {-v.y + dz / 16:.5f}')
            out.append(f'vt {u.x:.5f} {u.y:.5f}')
            out.append(f'vn {n.x:.4f} {n.z:.4f} {-n.y:.4f}')
        out.append('f ' + ' '.join(f'{i}/{i}/{i}' for i in range(tris * 3 + 1, tris * 3 + 4)))
        tris += 1
    open(A + f'models/item/{filename}.obj', 'w').write('\n'.join(out) + '\n')
    print(filename, 'triangles', tris)
export('rifle', 'body')
export('rifle_mag', 'mag')
export('rifle_bolt', 'bolt')
export('rifle_bolt_back', 'bolt', 1.3)
open(A + 'models/item/rifle.mtl', 'w').write('newmtl rifle\nmap_Kd juu:item/rifle\n')

if len(sys.argv) > 1:
    cam = bpy.data.cameras.new('c'); cam.lens = 70
    co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
    target = P(8, 7.3, 8); co.location = target + Vector((-3.9, 2.0, 1.1))
    co.rotation_euler = (target - co.location).to_track_quat('-Z', 'Y').to_euler()
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True
    w.node_tree.nodes['Background'].inputs['Color'].default_value = (.35, .4, .48, 1)
    sc.view_settings.view_transform = 'Standard'
    sc.render.resolution_x, sc.render.resolution_y = 1400, 700
    sc.render.filepath = sys.argv[1]
    bpy.ops.render.render(write_still=True)
