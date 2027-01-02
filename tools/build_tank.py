"""中戦車（第二次大戦風・架空）のメッシュとテクスチャ。 python3 tools/build_tank.py [preview.png]
座標は px（16px=1ブロック）。中心 x=8, z=8、地面 y=0、前は -z。砲塔の旋回軸は z=4.8、砲の俯仰軸は (y=31.2, z=-8)。"""
import sys
src = open('tools/build_rifle.py', encoding='utf-8').read()
exec(src[:src.index('# ---- 機関部 ----')])

MATS['olive'] = material('olive', (92, 98, 58), (68, 74, 42), (150, 142, 116), grain=(2.5, 2.5, 2.5))
MATS['olive2'] = material('olive2', (80, 86, 52), (58, 64, 38), (140, 132, 108), grain=(3, 3, 3))
MATS['track'] = material('track', (52, 48, 44), (30, 28, 26), (120, 112, 100), grain=(5, 5, 5))
MATS['rubber'] = material('rubber', (34, 33, 32), (22, 22, 22), (80, 74, 66), grain=(6, 6, 6), wear_amount=.5)
MATS['metal'] = material('metal', (74, 74, 72), (46, 46, 46), (170, 165, 150), grain=(5, 5, 5))
MATS['hole'] = material('hole', (8, 8, 8), (4, 4, 4), (20, 20, 20), wear_amount=0)
part_of = {}

def tag(part, o):
    part_of[o.name] = part
    return o

def Z(f): return 8 - 16 * f     # 前方向の距離（ブロック）→ z
def U(u): return 16 * u
def R(r): return 8 + 16 * r

def wheel(name, side, f, u, rad, width, mat, seg=18):
    """車軸が左右方向の円盤。"""
    v = []
    for x in (R(side) - width / 2, R(side) + width / 2):
        v += [P(x, U(u) + rad * math.sin(2 * math.pi * i / seg), Z(f) + rad * math.cos(2 * math.pi * i / seg))
              for i in range(seg)]
    faces = [list(range(seg)), list(range(seg, 2 * seg))]
    faces += [[i, (i + 1) % seg, (i + 1) % seg + seg, i + seg] for i in range(seg)]
    return mesh(name, v, faces, mat, .3)

# ---- 車体 ----
prism('tub', [(Z(2.2), U(.45)), (Z(-2.3), U(.45)), (Z(-2.5), U(.9)), (Z(2.6), U(.9))], R(-.9), R(.9), 'olive2', .8)
prism('upper', [(Z(2.6), U(.9)), (Z(1.65), U(1.55)), (Z(-2.35), U(1.55)), (Z(-2.5), U(.9))], R(-1.05), R(1.05), 'olive', .9)
for s in (-1, 1):
    x0, x1 = sorted((R(s * 1.0), R(s * 1.52)))
    box('fender', x0, x1, U(1.02), U(1.09), Z(2.75), Z(-2.75), 'olive', .3)
    box('bin', min(R(s * 1.08), R(s * 1.44)), max(R(s * 1.08), R(s * 1.44)), U(1.09), U(1.34), Z(-1.1), Z(-2.0), 'olive2', .7)
    # 履帯: 上下の帯と前後の斜め
    prism('belt_top', [(Z(2.4), U(.86)), (Z(-2.4), U(.86)), (Z(-2.4), U(.95)), (Z(2.4), U(.95))], x0, x1, 'track', .2)
    prism('belt_bottom', [(Z(2.0), U(0)), (Z(-2.0), U(0)), (Z(-2.0), U(.09)), (Z(2.0), U(.09))], x0, x1, 'track', .2)
    for sign in (1, -1):
        prism('belt_end', [(Z(sign * 2.0), U(0)), (Z(sign * 2.6), U(.44)), (Z(sign * 2.65), U(.66)), (Z(sign * 2.4), U(.95)),
                           (Z(sign * 2.38), U(.86)), (Z(sign * 2.55), U(.65)), (Z(sign * 2.5), U(.47)), (Z(sign * 1.96), U(.09))],
              x0, x1, 'track', .15)
    for i in range(30):
        f = -2.25 + i * .155
        box('pad', x0 - .25, x1 + .25, U(.94), U(.98), Z(f + .09), Z(f), 'track', 0)
    for i in range(26):
        f = -1.95 + i * .155
        box('pad', x0 - .25, x1 + .25, U(-.01), U(.04), Z(f + .09), Z(f), 'track', 0)
    for i in range(5):
        f = -1.6 + i * .8
        wheel('tire', s * 1.27, f, .38, 5.2, 6.4, 'rubber')
        wheel('disc', s * 1.27, f, .38, 3.9, 7.0, 'olive')
        wheel('hub', s * 1.27, f, .38, 1.3, 7.8, 'metal', 10)
    wheel('drive', s * 1.27, 2.22, .55, 4.8, 5.6, 'metal', 14)
    wheel('idler', s * 1.27, -2.22, .55, 4.4, 5.6, 'olive2')
    # 排気管とライト
    tube('exhaust', U(1.15), Z(-2.35), Z(-2.75), 2.0, 'metal', seg=12, cx=R(s * .55), bevel=.2)
    tube('exhaust_hole', U(1.15), Z(-2.76), Z(-2.74), 1.3, 'hole', seg=12, cx=R(s * .55), bevel=0)
    tube('lamp', U(1.34), Z(2.08), Z(1.92), 1.8, 'metal', seg=12, cx=R(s * .82), bevel=.2)
# 車体の小物: 機銃座、操縦手の覗き窓とハッチ、機関室の網
tube('bow_mg', U(1.22), Z(2.5), Z(2.05), 2.0, 'olive2', seg=12, cx=R(.45), bevel=.4)
tube('bow_barrel', U(1.22), Z(2.9), Z(2.45), .6, 'metal', seg=8, cx=R(.45), bevel=.1)
box('visor', R(-.62), R(-.28), U(1.28), U(1.42), Z(2.12), Z(1.9), 'metal', .4)
box('slit', R(-.57), R(-.33), U(1.34), U(1.37), Z(2.15), Z(2.1), 'hole', 0)
for r in (-.52, .52):
    box('hatch', R(r - .24), R(r + .24), U(1.55), U(1.61), Z(1.55), Z(1.1), 'olive2', .6)
box('deck', R(-.75), R(.75), U(1.55), U(1.6), Z(-1.0), Z(-2.1), 'olive2', .4)
for i in range(8):
    f = -1.12 - i * .12
    box('grille', R(-.65), R(.65), U(1.6), U(1.62), Z(f), Z(f - .05), 'hole', .05)
box('tool', R(.8), R(.9), U(1.55), U(1.62), Z(.2), Z(-1.2), 'metal', .2)

# ---- 砲塔（鋳造風の丸い形。多角形を積み上げる） ----
def loft(name, rings, mat, bevel=.7):
    seg = len(rings[0][1])
    v = [P(R(r), U(u), Z(f)) for u, pts in rings for r, f in pts]
    faces = [list(range(seg)), list(range(len(v) - seg, len(v)))]
    for k in range(len(rings) - 1):
        a = k * seg
        faces += [[a + i, a + (i + 1) % seg, a + seg + (i + 1) % seg, a + seg + i] for i in range(seg)]
    return mesh(name, v, faces, mat, bevel)

base = [(-.34, 1.12), (.34, 1.12), (.7, .85), (.86, .3), (.8, -.3), (.55, -.78), (0, -.9), (-.55, -.78), (-.8, -.3),
        (-.86, .3), (-.7, .85)]
def ring(k, df=0.0): return [(r * k, .2 + (f - .2) * k + df) for r, f in base]
tag('turret', loft('shell', [(1.56, ring(.93)), (1.75, ring(1.0)), (2.08, ring(.94)), (2.3, ring(.77, -.05)),
                             (2.4, ring(.52, -.08))], 'olive', 1.1))
tag('turret', tube('race', U(1.55), Z(.95), Z(-.55), .1, 'metal', seg=6, bevel=0))
def can(name, r, f, u0, u1, rad, mat, seg=16):
    v = []
    for u in (u0, u1):
        v += [P(R(r) + rad * math.cos(2 * math.pi * i / seg), U(u), Z(f) + rad * math.sin(2 * math.pi * i / seg))
              for i in range(seg)]
    faces = [list(range(seg)), list(range(seg, 2 * seg))]
    faces += [[i, (i + 1) % seg, (i + 1) % seg + seg, i + seg] for i in range(seg)]
    return tag('turret', mesh(name, v, faces, mat, .35))

can('cupola', -.34, -.15, 2.3, 2.55, 5.4, 'olive2')
can('lid', -.34, -.15, 2.55, 2.6, 4.4, 'olive')
for i in range(6):
    a = i * math.pi / 3
    tag('turret', box('block', R(-.34 + .33 * math.cos(a)) - .7, R(-.34 + .33 * math.cos(a)) + .7, U(2.43), U(2.5),
                      Z(-.15 + .33 * math.sin(a)) - .7, Z(-.15 + .33 * math.sin(a)) + .7, 'hole', .1))
can('hatch2', .36, -.1, 2.38, 2.45, 3.8, 'olive2')
can('vent', .05, -.55, 2.3, 2.46, 2.2, 'olive2', 12)
tag('turret', tube('aerial', U(2.75), Z(-.6), Z(-.64), .25, 'metal', seg=6, cx=R(.6), bevel=0))
tag('turret', box('aerial_rod', R(.59), R(.61), U(2.2), U(3.5), Z(-.6), Z(-.62), 'metal', 0))
tag('turret', box('bustle', R(-.5), R(.5), U(1.72), U(2.12), Z(-.72), Z(-1.05), 'olive2', 1.2))

# ---- 砲（防盾と砲身。前は -z） ----
cy = 31.2
tag('barrel', box('mantlet', R(-.4), R(.4), U(1.72), U(2.18), Z(1.25), Z(.98), 'olive2', 2.0))
tag('barrel', tube('collar', cy, Z(1.55), Z(1.2), 3.6, 'olive', seg=16, bevel=.3))
tag('barrel', tube('tube1', cy, Z(2.6), Z(1.5), 2.2, 'olive', seg=16, bevel=.1))
tag('barrel', tube('tube2', cy, Z(3.75), Z(2.6), 1.75, 'olive', seg=16, r1=2.0, bevel=.1))
tag('barrel', tube('brake', cy, Z(4.1), Z(3.72), 2.6, 'metal', seg=14, bevel=.3))
tag('barrel', tube('bore', cy, Z(4.115), Z(4.09), 1.2, 'hole', seg=14, bevel=0))
tag('barrel', tube('coax', cy + 1.5, Z(1.6), Z(1.2), .6, 'metal', seg=8, cx=R(.27), bevel=.05))

for o in objs:
    o.vertex_groups.new(name=part_of.get(o.name, 'hull')).add(range(len(o.data.vertices)), 1.0, 'REPLACE')
rest = src[src.index("bpy.ops.object.select_all(action='DESELECT')"):src.index("export('rifle', 'body')")]
rest = rest.replace("images.new('rifle'", "images.new('tank'").replace('textures/item/rifle.png', 'textures/item/tank.png')
rest = rest.replace("'usemtl rifle'", "'usemtl tank'").replace('mtllib rifle.mtl', 'mtllib tank.mtl')
rest = rest.replace('SIZE = 1024', 'SIZE = 2048')
exec(rest)
for part in ('hull', 'turret', 'barrel'):
    export(f'tank_{part}', part)
open(A + 'models/item/tank.mtl', 'w').write('newmtl tank\nmap_Kd juu:item/tank\n')

if len(sys.argv) > 1:
    cam = bpy.data.cameras.new('c'); cam.lens = 55
    co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
    target = P(8, 22, 0); co.location = target + Vector((-7.5, 7.5, 3.6))
    co.rotation_euler = (target - co.location).to_track_quat('-Z', 'Y').to_euler()
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True
    w.node_tree.nodes['Background'].inputs['Color'].default_value = (.35, .4, .48, 1)
    sc.view_settings.view_transform = 'Standard'
    sc.render.resolution_x, sc.render.resolution_y = 1200, 750
    sc.render.filepath = sys.argv[1]
    bpy.ops.render.render(write_still=True)
