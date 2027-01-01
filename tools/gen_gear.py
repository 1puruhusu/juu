"""装備のアイコン・迷彩テクスチャ・モデル・レシピ・名前を作る。 python3 tools/gen_gear.py"""
import json, os, random, struct, zlib
A = 'src/main/resources/assets/juu/'
D = 'src/main/resources/data/juu/recipes/'

def png(path, w, h, pixel):
    raw = b''.join(b'\0' + b''.join(bytes(pixel(x, y)) for x in range(w)) for y in range(h))
    chunk = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))

# 迷彩（右下の四角だけは装具用の暗い色）
rnd = random.Random(3)
camo = [[(112, 104, 72)] * 64 for _ in range(32)]
for color, count in (((86, 92, 56), 60), ((140, 126, 88), 45), ((70, 58, 40), 35)):
    for _ in range(count):
        x, y = rnd.randrange(64), rnd.randrange(32)
        for _ in range(rnd.randrange(6, 16)):
            camo[y % 32][x % 64] = color
            x += rnd.choice((-1, 0, 1)); y += rnd.choice((-1, 0, 1))
def armor(x, y):
    c = (46, 48, 40) if x >= 40 and y >= 20 else camo[y][x]
    n = random.Random(x * 97 + y).randrange(-7, 8)
    return tuple(max(0, min(255, v + n)) for v in c) + (255,)
for layer in (1, 2):
    png(A + f'textures/models/armor/tactical_layer_{layer}.png', 64, 32, armor)

COLORS = {'.': (0, 0, 0, 0), 'o': (112, 104, 72, 255), 'g': (86, 92, 56, 255), 'd': (46, 48, 40, 255),
          'k': (24, 24, 24, 255), 'l': (150, 138, 100, 255), 'w': (230, 230, 225, 255), 'r': (190, 40, 35, 255),
          's': (160, 165, 170, 255), 'G': (90, 230, 110, 255), 'b': (110, 75, 45, 255), 'y': (230, 200, 70, 255)}
ICONS = {
    'helmet': ['', '', '', '.....oooooo', '...oogooolooo', '..oooooogooooo', '..olooooooogoo', '.dddddddddddddd',
               '..d..........d', '..d..........d', '...d........d'],
    'plate_vest': ['', '...oo......oo', '...od......do', '...oooooooooo', '...olooooogoo', '..doooogooooood',
                   '..doooooooooood', '..ooddoddoddoo', '..ooddoddoddoo', '...oddoddoddo', '...oooooooooo'],
    'combat_pants': ['', '...dddddddddd', '...oooolooooo', '...oogooooogo', '...oooo..oooo', '...olo....ooo',
                     '...ddd....ddd', '...ddd....ddd', '...ooo....olo', '...ogo....ooo', '...ooo....ooo'],
    'combat_boots': ['', '', '', '..bbbb....bbbb', '..bkbb....bbkb', '..bbbb....bbbb', '..bkbb....bbkb',
                     '..bbbb....bbbb', '.bbbbb....bbbbb', 'bbbbbb....bbbbbb', 'kkkkkk....kkkkkk'],
    'backpack': ['', '.....dddddd', '....d......d', '...oooooooooo', '..oolooooooloo', '..oodddddddddo', '..oooooooooooo',
                 '.dooddddddddood', '.doodooooooodod', '.doodooooooodod', '..ooddddddddoo', '..oooooooooooo'],
    'night_vision': ['', '', '......dd', '......dd', '..kkkkddkkkk', '..kGGkkkkGGk', '..kGGk..kGGk', '..kkkk..kkkk'],
    'binoculars': ['', '', '...dd....dd', '...kk....kk', '..kkkk..kkkk', '..kkkkddkkkk', '..kkkk..kkkk',
                   '.kkkkk..kkkkk', '.kssk....kssk', '.kkkk....kkkk'],
    'gps': ['......k', '......k', '....dddddddd', '....dGGGGGGd', '....dGkGGGGd', '....dGGkGrGd', '....dGGGkGGd',
            '....dGGGGGGd', '....dddddddd', '....dydwdwdd', '....dddddddd'],
    'ration': ['', '', '..llllllllllll', '..loooooooool', '..lokkkokkool', '..loooooooool', '..lokkkkkkool',
               '..loooooooool', '..loooooggool', '..llllllllllll'],
    'canteen': ['', '......kk', '......dd', '....gggggg', '...gglggggg', '...glgggggg', '...dddddddd', '...gggggggg',
                '...gggggggg', '...gggggggg', '....gggggg'],
    'first_aid_kit': ['', '', '......dd', '.....d..d', '..gggggggggggg', '..ggggwwwwgggg', '..gggwwrrwwggg',
                      '..gggwrrrrwggg', '..gggwwrrwwggg', '..ggggwwwwgggg', '..gggggggggggg'],
    'sleeping_bag': ['', '', '', '...ggggggggg', '..glggdggdgggg', '.ggggdggdggggl', '.ggggdggdgggol', '.ggggdggdggggl',
                     '..ggggdggdgggg', '...ggggggggg'],
    'entrenching_tool': ['...........kkk', '............kk', '...........bk', '..........bb', '.........bb',
                         '........bb', '.......dd', '..sssddd', '.ssssdd', '.sssss', '.ssss', '..ss'],
}
for name, rows in ICONS.items():
    rows = (rows + [''] * 16)[:16]
    png(A + f'textures/item/{name}.png', 16, 16, lambda x, y: COLORS[(rows[y] + '.' * 16)[x]])
    parent = 'minecraft:item/handheld' if name == 'entrenching_tool' else 'minecraft:item/generated'
    json.dump({'parent': parent, 'textures': {'layer0': f'juu:item/{name}'}}, open(A + f'models/item/{name}.json', 'w'))

def recipe(name, pattern, key, count=1):
    result = {'item': 'juu:' + name}
    if count > 1: result['count'] = count
    json.dump({'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': pattern,
               'key': {k: {'item': 'minecraft:' + v} for k, v in key.items()}, 'result': result},
              open(D + name + '.json', 'w'), indent=2)
I, L, W, G = 'iron_ingot', 'leather', 'white_wool', 'green_dye'
recipe('helmet', ['IGI', 'I I'], {'I': I, 'G': G})
recipe('plate_vest', ['L L', 'IGI', 'III'], {'L': L, 'I': I, 'G': G})
recipe('combat_pants', ['WGW', 'L L', 'W W'], {'W': W, 'G': G, 'L': L})
recipe('combat_boots', ['L L', 'I I'], {'L': L, 'I': I})
recipe('backpack', ['LSL', 'WCW', 'LWL'], {'L': L, 'S': 'string', 'W': W, 'C': 'chest'})
recipe('night_vision', ['IRI', 'EGE'], {'I': I, 'R': 'redstone', 'E': 'spider_eye', 'G': 'gold_ingot'})
recipe('binoculars', ['I I', 'CIC', 'G G'], {'I': I, 'C': 'copper_ingot', 'G': 'glass_pane'})
recipe('gps', [' I ', 'IGI', 'IRI'], {'I': I, 'G': 'glass_pane', 'R': 'redstone'})
recipe('ration', [' P ', 'BMF'], {'P': 'paper', 'B': 'bread', 'M': 'cooked_beef', 'F': 'apple'}, 2)
recipe('canteen', [' S ', 'I I', ' I '], {'S': 'string', 'I': I})
recipe('first_aid_kit', ['WRW', 'PGP'], {'W': W, 'R': 'red_dye', 'P': 'paper', 'G': 'glistering_melon_slice'})
recipe('sleeping_bag', ['GWW', 'LLL'], {'G': G, 'W': W, 'L': L})
recipe('entrenching_tool', ['I', 'S', 'I'], {'I': I, 'S': 'stick'})

NAMES = {'helmet': ('戦闘ヘルメット', 'Combat Helmet'), 'plate_vest': ('防弾ベスト', 'Plate Carrier'),
         'combat_pants': ('戦闘ズボン（膝当て付き）', 'Combat Pants'), 'combat_boots': ('戦闘靴', 'Combat Boots'),
         'backpack': ('背嚢', 'Backpack'), 'night_vision': ('暗視装置', 'Night Vision Goggles'),
         'binoculars': ('測距双眼鏡', 'Rangefinder Binoculars'), 'gps': ('GPS端末', 'GPS Terminal'),
         'ration': ('戦闘糧食', 'Field Ration'), 'canteen': ('水筒', 'Canteen'),
         'first_aid_kit': ('救急キット', 'First Aid Kit'), 'sleeping_bag': ('寝袋', 'Sleeping Bag'),
         'entrenching_tool': ('携帯シャベル', 'Entrenching Tool')}
TEXT = {'itemGroup.juu.gear': ('軍用装備', 'Military Gear'), 'key.juu.night_vision': ('暗視装置の切り替え', 'Toggle night vision'),
        'message.juu.nvg': ('ヘルメットをかぶり、暗視装置を持ってください', 'Wear the helmet and carry the goggles'),
        'message.juu.sleep.here': ('ここでは眠れません', 'You cannot sleep here'),
        'message.juu.sleep.day': ('夜か雷雨のときに使います', 'Use it at night or in a thunderstorm'),
        'message.juu.sleep.ground': ('地面の上で使ってください', 'Use it on the ground'),
        'message.juu.sleep.monsters': ('近くに敵がいます', 'Monsters are nearby'),
        'message.juu.sleep.done': ('寝袋で朝まで眠りました', 'You slept until morning'),
        'hud.juu.waypoint': ('目標まで %s m', 'Target %s m')}
for d, (ja, en) in {'n': ('北', 'N'), 'ne': ('北東', 'NE'), 'e': ('東', 'E'), 'se': ('南東', 'SE'), 's': ('南', 'S'),
                    'sw': ('南西', 'SW'), 'w': ('西', 'W'), 'nw': ('北西', 'NW')}.items():
    TEXT['hud.juu.dir.' + d] = (ja, en)
for i, lang in enumerate(('ja_jp', 'en_us')):
    p = A + f'lang/{lang}.json'
    data = json.load(open(p, encoding='utf-8'))
    data.update({'item.juu.' + k: v[i] for k, v in NAMES.items()})
    data.update({k: v[i] for k, v in TEXT.items()})
    json.dump(data, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
