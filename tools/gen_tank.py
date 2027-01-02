"""戦車の効果音（合成音）、モデル定義、弾のアイコン、レシピ、言語。 python3 tools/gen_tank.py（gen_assets.py の後でも単独でも可）"""
import json, os
import numpy as np

src = open('tools/gen_assets.py', encoding='utf-8').read()
exec(src[:src.index('# 銃声: 実録音を使う')])          # 音の部品
exec(src[src.index('def png(path, rgba):'):src.index('# 映像効果のテクスチャ') if '# 映像効果のテクスチャ' in src else src.index('def texture(')])
rng = np.random.default_rng(42)

def loop(d):
    """切れ目なく繰り返せるエンジン音。周期が長さにちょうど収まる成分だけを重ねる。"""
    n = t(d)
    x = sum(np.sin(2 * np.pi * f * n + rng.random() * 6) * a for f, a in ((38, 1), (57, .6), (76, .7), (114, .35), (152, .2)))
    pulse = 0.65 + 0.35 * np.clip(np.sin(2 * np.pi * 19 * n), 0, 1)
    hiss = band(rng.standard_normal(len(n)), 120, 900)
    return x * pulse + hiss / np.abs(hiss).max() * 0.9 * pulse

def save_loop(name, x, peak):
    x = x / np.abs(x).max() * peak
    with tempfile.NamedTemporaryFile(suffix='.wav') as f:
        with wave.open(f.name, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((x * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f.name, '-c:a', 'libvorbis', '-q:a', '4', '-bitexact',
                        A + f'sounds/{name}.ogg'], check=True)

save('cannon', np.tanh(2.5 * (noise(1.8, 30, 2500, 0.18) + tone(70, 1.8, 0.4, drop=0.8) * 1.2
                              + noise(1.8, 40, 400, 0.7) * 0.5 + noise(0.05, 1500, 9000, 0.008, total=1.8) * 0.7)), 0.98)
save_loop('tank_engine', loop(2.0), 0.6)
save('tank_breech', noise(0.05, 800, 5000, 0.01, 0.0, 0.6) + noise(0.12, 150, 1500, 0.04, 0.35, 0.6) * 1.4, 0.7)
save('armor_clang', tone(310, 0.9, 0.2) + tone(523, 0.9, 0.14) * 0.7 + tone(1270, 0.9, 0.08) * 0.4
     + noise(0.9, 500, 6000, 0.03), 0.9)
save('armor_ricochet', tone(2600, 0.7, 0.22, drop=1.1) * 0.6 + noise(0.7, 1500, 8000, 0.04) + tone(420, 0.7, 0.1) * 0.5, 0.8)
save('armor_penetrate', np.tanh(2 * (noise(0.8, 100, 3000, 0.12) + tone(190, 0.8, 0.2) * 0.8)), 0.9)
save('shell_impact', np.tanh(2 * (noise(1.2, 40, 1500, 0.2) + tone(60, 1.2, 0.25, drop=1.0))), 0.9)
save('tank_repair', noise(0.05, 1000, 7000, 0.012, 0.0, 0.5) + noise(0.05, 1000, 7000, 0.012, 0.18, 0.5), 0.6)

names = {'cannon': ('砲声', 'Cannon'), 'tank_engine': ('エンジン音', 'Engine'), 'tank_breech': ('砲尾の音', 'Breech'),
         'armor_clang': ('装甲が弾を止める', 'Armor stops a shell'), 'armor_ricochet': ('跳弾', 'Ricochet'),
         'armor_penetrate': ('装甲の貫通', 'Armor penetrated'), 'shell_impact': ('着弾', 'Shell impact'),
         'tank_repair': ('修理', 'Repair')}
sounds = json.load(open(A + 'sounds.json'))
for k in names:
    sounds[k] = {'subtitle': 'subtitles.juu.' + k, 'sounds': [{'name': 'juu:' + k, 'stream': False}]}
sounds['cannon']['sounds'][0]['attenuation_distance'] = 24
json.dump(sounds, open(A + 'sounds.json', 'w'), indent=2)

def write(n, m):
    json.dump(m, open(A + f'models/item/{n}.json', 'w', encoding='utf-8'), indent=2)
tex = {'particle': 'juu:item/tank'}
for part in ('hull', 'turret', 'barrel'):
    write(f'tank_{part}', {'loader': 'forge:obj', 'model': f'juu:models/item/tank_{part}.obj', 'flip_v': True,
                           'automatic_culling': False, 'shade_quads': False, 'textures': tex})
icon = {'rotation': [30, -135, 0], 'translation': [0, -2, 0], 'scale': [0.17] * 3}
small = {'scale': [0.12] * 3}
write('tank', {'loader': 'forge:composite', 'textures': tex,
               'display': {'gui': icon, 'ground': small, 'fixed': small,
                           'firstperson_righthand': {'rotation': [0, -20, 0], 'translation': [0, 1, 0], 'scale': [0.09] * 3},
                           'thirdperson_righthand': {'translation': [0, 2, 0], 'scale': [0.09] * 3}},
               'children': {p: {'parent': f'juu:item/tank_{p}'} for p in ('hull', 'turret', 'barrel')}})

for name, tip in (('shell_ap', (70, 72, 78)), ('shell_he', (90, 100, 55)), ('shell_apcr', (170, 60, 50))):
    px = np.zeros((16, 16, 4), np.uint8)
    for y in range(1, 15):
        half = 1 if y < 2 else 2 if y < 4 else 3 if y < 14 else 4
        px[y, 8 - half:8 + half] = (*(tip if y < 7 else (196, 160, 80)), 255)
        px[y, 8 + half - 1, :3] //= 2
    png(A + f'textures/item/{name}.png', px)
    write(name, {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'juu:item/{name}'}})

def recipe(name, key, pattern, count=1):
    json.dump({'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': pattern,
               'key': {k: {'item': v} for k, v in key.items()}, 'result': {'item': f'juu:{name}', 'count': count}},
              open(f'src/main/resources/data/juu/recipes/{name}.json', 'w'), indent=2)
m = 'minecraft:'
recipe('tank', {'I': m + 'iron_ingot', 'B': m + 'iron_block', 'P': m + 'piston'}, [' II', 'BBB', 'PPP'])
recipe('shell_ap', {'I': m + 'iron_ingot', 'G': m + 'gunpowder', 'C': m + 'copper_ingot'}, ['I', 'G', 'C'], 4)
recipe('shell_he', {'G': m + 'gunpowder', 'C': m + 'copper_ingot'}, ['G', 'G', 'C'], 4)
recipe('shell_apcr', {'I': m + 'gold_ingot', 'G': m + 'gunpowder', 'C': m + 'copper_ingot'}, ['I', 'G', 'C'], 4)

for lang, col in (('ja_jp', 0), ('en_us', 1)):
    p = A + f'lang/{lang}.json'
    d = json.load(open(p, encoding='utf-8'))
    d.pop('key.juu.tank_shell', None)
    d.update({'subtitles.juu.' + k: v[col] for k, v in names.items()})
    for key, ja, en in (('item.juu.tank', '中戦車', 'Medium Tank'), ('entity.juu.tank', '中戦車', 'Medium Tank'),
                        ('entity.juu.tank_shell', '砲弾', 'Tank Shell'), ('item.juu.shell_ap', '徹甲弾', 'AP Shell'),
                        ('item.juu.shell_he', '榴弾', 'HE Shell'), ('item.juu.shell_apcr', '硬芯徹甲弾', 'APCR Shell'),
                        ('key.juu.tank_sniper', '戦車: 照準器', 'Tank: gunner sight'),
                        ('key.juu.tank_binoculars', '戦車: 双眼鏡', 'Tank: binoculars'),
                        ('key.juu.tank_free_look', '戦車: 見回し', 'Tank: free look'),
                        ('key.juu.tank_repair', '戦車: 修理', 'Tank: repair'),
                        ('key.juu.tank_gear_up', '戦車: 巡航を上げる', 'Tank: cruise up'),
                        ('key.juu.tank_gear_down', '戦車: 巡航を下げる', 'Tank: cruise down'),
                        ('key.juu.tank_leave', '戦車: 降りる', 'Tank: leave vehicle')):
        d[key] = ja if col == 0 else en
    json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
