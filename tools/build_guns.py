"""短機関銃・狙撃銃・散弾銃のメッシュとテクスチャ。 python3 tools/build_guns.py <smg|sniper|shotgun> [preview.png]
座標の約束と材質は build_rifle.py と同じ（握把の位置をそろえて、手の位置を共通にする）。"""
import sys
src = open('tools/build_rifle.py', encoding='utf-8').read()
exec(src[:src.index('# ---- 機関部 ----')])
gun_id = sys.argv[1]
part_of = {}

def tag(part, o):
    part_of[o.name] = part
    return o

def grip_group():
    prism('lower', [(8.8, 7.7), (11, 7.4), (15.6, 7.6), (15.6, 8.75), (8.8, 8.75)], 7.28, 8.72, 'black')
    prism('guard', [(10.0, 7.5), (10.25, 6.15), (10.6, 5.95), (12.7, 5.95), (12.85, 6.2), (10.65, 6.2), (10.5, 6.35),
                    (10.28, 7.5)], 7.72, 8.28, 'black', .05)
    prism('trigger', [(11.3, 7.5), (11.75, 7.5), (11.55, 6.7), (11.7, 6.3), (11.45, 6.28), (11.2, 6.75)], 7.82, 8.18, 'steel', .05)

def pistol_grip(mat):
    prism('grip', [(12.4, 7.65), (14.5, 7.65), (14.8, 7.0), (16.1, 3.6), (15.7, 3.2), (14.1, 3.2), (13.8, 3.55),
                   (13.1, 5.6), (12.55, 6.5)], 7.38, 8.62, mat, .32)

if gun_id == 'smg':
    tube('receiver', 9.45, 3.6, 16.0, .82, 'black', seg=14, bevel=.08)
    grip_group(); pistol_grip('black')
    tube('handguard', 8.95, .2, 4.8, .92, 'poly', seg=8, bevel=.15)
    tube('barrel', 9.2, -2.2, .4, .34, 'steel')
    tube('muzzle', 9.2, -3.2, -2.2, .5, 'black', seg=10)
    tube('cocktube', 10.4, -.2, 5.0, .34, 'black', seg=10)
    tag('bolt', box('handle', 6.55, 7.6, 10.25, 10.55, 3.7, 4.3, 'steel', .08))
    box('fs_base', 7.55, 8.45, 9.6, 10.9, -.2, .5, 'black', .1)
    box('fs_post', 7.9, 8.1, 10.9, 12.0, .0, .2, 'black', .02)
    box('fs_tip', 7.86, 8.14, 11.74, 12.0, -.04, .24, 'red', .03)
    for x0, x1 in ((7.35, 7.6), (8.4, 8.65)):
        prism('fs_ear', [(-.2, 10.6), (.5, 10.6), (.35, 12.2), (-.05, 12.2)], x0, x1, 'black', .06)
    box('rs_base', 7.4, 8.6, 10.1, 10.95, 13.4, 14.6, 'black', .14)
    for x0, x1 in ((7.45, 7.75), (8.25, 8.55)):
        box('rs_ear', x0, x1, 10.9, 12.0, 13.7, 14.2, 'black', .06)
    front = [(6.9, 7.9), (6.8, 6.0), (6.5, 4.2), (6.0, 2.4)]
    back = [(7.6, 2.0), (8.2, 4.0), (8.55, 6.0), (8.65, 7.9)]
    tag('mag', prism('mag', front + back, 7.5, 8.5, 'black', .12))
    tag('mag', prism('magfloor', [(5.9, 2.45), (7.65, 2.05), (7.55, 1.65), (5.85, 2.05)], 7.42, 8.58, 'steel', .06))
    box('magwell', 7.3, 8.7, 7.4, 8.9, 6.6, 9.0, 'black', .1)
    for x0, x1 in ((7.3, 7.55), (8.45, 8.7)):
        box('rod', x0, x1, 9.5, 9.8, 15.6, 21.6, 'steel', .08)
    prism('butt', [(21.3, 6.4), (22.2, 6.4), (22.2, 10.1), (21.3, 10.1)], 7.2, 8.8, 'black', .25)

elif gun_id == 'sniper':
    tube('receiver', 9.3, 4.0, 15.8, .75, 'steel', seg=14, bevel=.08)
    grip_group()
    prism('stock', [(.0, 7.9), (8.8, 7.5), (15.6, 7.7), (17.6, 7.2), (23.6, 5.3), (24.2, 5.6), (24.2, 9.6), (23.4, 10.0),
                    (19.0, 9.3), (15.6, 8.9), (.0, 8.8)], 7.22, 8.78, 'wood', .38)
    pistol_grip('wood')
    prism('buttpad', [(24.05, 5.3), (24.75, 5.45), (24.75, 9.75), (24.05, 9.95)], 7.18, 8.82, 'black', .22)
    tube('barrel', 9.35, -12.4, 4.2, .42, 'black', r1=.55)
    tube('brake', 9.35, -14.2, -12.4, .66, 'black', seg=12, bevel=.08)
    tube('bore', 9.35, -14.23, -14.1, .3, 'hole', seg=12, bevel=0)
    tube('scope', 12.0, 4.6, 15.0, .62, 'black', seg=16)
    tube('objective', 12.0, 2.2, 4.8, 1.12, 'black', seg=18, r1=.64)
    tube('ocular', 12.0, 14.6, 16.6, .66, 'black', seg=18, r1=.95)
    tube('lens_f', 12.0, 2.17, 2.3, .9, 'hole', seg=18, bevel=0)
    tube('lens_r', 12.0, 16.5, 16.63, .76, 'hole', seg=18, bevel=0)
    tube('turret', 12.0, 8.8, 10.0, .82, 'steel', seg=12)
    for z in (6.4, 12.4):
        box('mount', 7.5, 8.5, 9.9, 11.5, z, z + .8, 'steel', .12)
    tag('bolt', box('handle', 8.6, 10.0, 8.85, 9.2, 12.4, 12.95, 'steel', .1))
    tag('bolt', box('knob', 9.6, 10.4, 8.3, 9.1, 12.25, 13.1, 'black', .3))
    tag('mag', prism('mag', [(8.0, 7.8), (8.2, 5.4), (11.0, 5.4), (10.8, 7.8)], 7.42, 8.58, 'black', .12))
    for x0, x1 in ((6.7, 7.25), (8.75, 9.3)):
        prism('bipod', [(1.0, 8.0), (1.7, 8.0), (7.2, 7.2), (7.2, 7.6), (1.7, 8.5)], x0, x1, 'black', .08)

else:  # shotgun
    prism('receiver', [(4.6, 7.8), (14.0, 7.6), (16.2, 8.0), (16.2, 10.3), (15.2, 10.6), (4.6, 10.6)], 7.18, 8.82, 'steel', .15)
    grip_group()
    box('port', 8.8, 8.9, 8.9, 9.9, 6.4, 10.4, 'hole', .03)
    box('gate', 7.45, 8.55, 7.55, 7.85, 7.0, 10.0, 'hole', .03)
    tube('barrel', 10.0, -9.4, 4.8, .55, 'black', seg=14)
    tube('bore', 10.0, -9.63, -9.4, .4, 'hole', seg=14, bevel=0)
    tube('tube', 8.65, -7.4, 4.8, .48, 'steel', seg=12)
    tube('cap', 8.65, -8.0, -7.4, .6, 'black', seg=12)
    box('band', 7.3, 8.7, 8.2, 10.6, -6.8, -6.1, 'steel', .2)
    tag('bolt', tube('pump', 8.65, -2.4, 3.2, .98, 'wood', seg=12, bevel=.1))
    for i in range(6):
        tag('bolt', tube('ridge', 8.65, -1.9 + i * .82, -1.55 + i * .82, 1.06, 'wood', seg=12, bevel=.05))
    box('rib', 7.75, 8.25, 10.45, 10.7, -9.0, 4.8, 'black', .04)
    box('bead', 7.82, 8.18, 10.65, 12.0, -8.9, -8.55, 'red', .1)
    prism('stock', [(15.8, 7.9), (17.6, 7.6), (23.4, 5.5), (23.9, 5.7), (23.9, 9.6), (23.2, 9.95), (15.8, 10.2)], 7.3, 8.7, 'wood', .42)
    pistol_grip('wood')
    prism('buttpad', [(23.75, 5.45), (24.45, 5.6), (24.45, 9.7), (23.75, 9.95)], 7.26, 8.74, 'black', .2)
    tag('mag', box('shellholder', 7.5, 8.5, 7.62, 7.8, 10.2, 10.8, 'steel', .04))

for o in objs:
    o.vertex_groups.new(name=part_of.get(o.name, 'body')).add(range(len(o.data.vertices)), 1.0, 'REPLACE')
# 結合以降は build_rifle.py と同じ処理（名前だけ差し替える）
rest = src[src.index("bpy.ops.object.select_all(action='DESELECT')"):src.index("export('rifle', 'body')")]
rest = rest.replace("images.new('rifle'", f"images.new('{gun_id}'").replace('textures/item/rifle.png', f'textures/item/{gun_id}.png')
rest = rest.replace("'usemtl rifle'", f"'usemtl {gun_id}'").replace('mtllib rifle.mtl', f'mtllib {gun_id}.mtl')
exec(rest)
export(gun_id, 'body')
export(f'{gun_id}_mag', 'mag')
export(f'{gun_id}_bolt', 'bolt')
if gun_id == 'smg':
    export('smg_bolt_back', 'bolt', 1.4)
open(A + f'models/item/{gun_id}.mtl', 'w').write(f'newmtl {gun_id}\nmap_Kd juu:item/{gun_id}\n')
if len(sys.argv) > 2:
    tail = src[src.index('if len(sys.argv) > 1:'):]
    exec(tail.replace('len(sys.argv) > 1', 'True').replace('sys.argv[1]', 'sys.argv[2]').replace('cam.lens = 70', 'cam.lens = 55'))
