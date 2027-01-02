"""効果音・閃光テクスチャ・閃光モデルを生成する（すべて自作の合成音）。 python3 tools/gen_assets.py"""
import json, os, struct, subprocess, tempfile, wave, zlib
import numpy as np

SR = 44100
A = 'src/main/resources/assets/juu/'
rng = np.random.default_rng(1)

def t(d): return np.arange(int(SR * d)) / SR
def band(x, lo, hi):
    f = np.fft.rfft(x); hz = np.fft.rfftfreq(len(x), 1 / SR)
    f *= 1 / (1 + (lo / np.maximum(hz, 1)) ** 4) / (1 + (hz / hi) ** 4)
    return np.fft.irfft(f, len(x))
def noise(d, lo, hi, decay, delay=0.0, total=None):
    total = total or d + delay
    out = np.zeros(int(SR * total)); n = t(d)
    s = band(rng.standard_normal(len(n)), lo, hi); s /= np.abs(s).max()
    s *= np.exp(-n / decay); i = int(SR * delay)
    out[i:i + len(s)] += s[:len(out) - i]
    return out
def tone(freq, d, decay, delay=0.0, total=None, drop=0.0):
    total = total or d + delay
    out = np.zeros(int(SR * total)); n = t(d)
    s = np.sin(2 * np.pi * np.cumsum(freq * np.exp(-drop * n)) / SR) * np.exp(-n / decay)
    i = int(SR * delay); out[i:i + len(s)] += s[:len(out) - i]
    return out

def save(name, x, peak=0.9):
    x = x / np.abs(x).max() * peak
    x[-200:] *= np.linspace(1, 0, 200)
    os.makedirs(A + 'sounds', exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav') as f:
        with wave.open(f.name, 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((x * 32767).astype('<i2').tobytes())
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f.name, '-c:a', 'libvorbis', '-q:a', '4',
                        '-bitexact', A + f'sounds/{name}.ogg'], check=True)

# 銃声: 実録音を使う（The Free Firearm Sound Library, CC0。Ruger Mark III を切り出して整えたもの）
for i in (1, 2):
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f'tools/recordings/rifle_shot{i}.wav', '-c:a', 'libvorbis',
                    '-q:a', '4', '-bitexact', A + f'sounds/rifle_shot{i}.ogg'], check=True)

# 以前の銃声合成と同じ数の乱数を進め、ほかの効果音が変わらないようにする
for _ in range(3):
    for d in (0.06, 0.3, 0.8, 0.5):
        rng.standard_normal(len(t(d)))

def click(delay, total, lo=1500, hi=8000, amp=1.0):
    return noise(0.04, lo, hi, 0.006, delay, total) * amp + tone(2100, 0.05, 0.01, delay, total) * 0.3 * amp

save('rifle_dry', click(0, 0.12), 0.4)
save('rifle_mode', click(0, 0.12, 2500, 9000), 0.35)
save('rifle_mag_out', click(0, 0.35) + noise(0.2, 300, 3000, 0.06, 0.05, 0.35) * 0.5, 0.55)
save('rifle_mag_in', click(0.08, 0.3, 500, 5000) + noise(0.1, 200, 2000, 0.03, 0.0, 0.3) * 0.4, 0.65)
save('rifle_bolt', click(0, 0.3) + click(0.11, 0.3, 700, 6000, 1.3), 0.65)
save('hit', tone(1800, 0.06, 0.012) + noise(0.06, 2000, 7000, 0.008) * 0.3, 0.45)
save('headshot', tone(2600, 0.16, 0.04) + tone(3900, 0.16, 0.03) * 0.5, 0.5)
save('kill', tone(900, 0.2, 0.05, 0, 0.25) + tone(1350, 0.18, 0.06, 0.07, 0.25), 0.5)

# 追加の銃声。散弾銃は Nova の録音、短機関銃と狙撃銃は手持ちの録音を加工した仮の音
for name, src, af in (
        ('shotgun_shot', 'shotgun', 'bass=g=4'),
        ('smg_shot', 'rifle_shot1', 'asetrate=44100*1.12,aresample=44100,atrim=0:0.6,afade=t=out:st=0.35:d=0.25'),
        ('sniper_shot', 'shotgun', 'asetrate=44100*0.78,aresample=44100,bass=g=6,aecho=0.8:0.7:120|260:0.35|0.2,atrim=0:2.0,afade=t=out:st=1.4:d=0.6')):
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f'tools/recordings/{src}.wav', '-ac', '1', '-ar', '44100',
                    '-af', af + ',alimiter=limit=0.95', '-c:a', 'libvorbis', '-q:a', '4', '-bitexact',
                    A + f'sounds/{name}.ogg'], check=True)

# 薬莢が落ちる音
save('casing', tone(5200, 0.18, 0.035) + tone(7400, 0.12, 0.02, 0.012, 0.18) * 0.6 + noise(0.18, 4000, 11000, 0.006) * 0.3, 0.4)

KEYS = ['rifle_shot', 'rifle_dry', 'rifle_mode', 'rifle_mag_out', 'rifle_mag_in', 'rifle_bolt',
        'hit', 'headshot', 'kill',
        'smg_shot', 'sniper_shot', 'shotgun_shot', 'casing']
json.dump({k: {'subtitle': 'subtitles.juu.' + k,
               'sounds': ['juu:' + k + s for s in (('1', '2') if k == 'rifle_shot' else ('',))]}
           for k in KEYS} | {k: v for k, v in (json.load(open(A + 'sounds.json')) if os.path.exists(A + 'sounds.json')
                                                else {}).items() if k not in KEYS},
          open(A + 'sounds.json', 'w'), indent=2)

# 閃光テクスチャ（中心が白く外へ橙、輪郭は星形）
def png(path, rgba):
    h, w, _ = rgba.shape
    raw = b''.join(b'\0' + rgba[y].tobytes() for y in range(h))
    chunk = lambda k, d: struct.pack('>I', len(d)) + k + d + struct.pack('>I', zlib.crc32(k + d))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))
px = np.zeros((16, 16, 4), np.uint8)
for y in range(16):
    for x in range(16):
        dx, dy = x - 7.5, y - 7.5
        r = np.hypot(dx, dy) / (4.2 + 3.3 * abs(np.cos(3 * np.arctan2(dy, dx))))
        if r < 1:
            px[y, x] = (255, 250, 220, 255) if r < .4 else (255, 190, 70, 255) if r < .7 else (240, 120, 30, 255)
png(A + 'textures/item/flash.png', px)

# 映像効果のテクスチャ
def texture(name, rgb, a):
    px = np.zeros(a.shape + (4,), np.uint8)
    px[..., :3] = rgb; px[..., 3] = np.clip(a * 255, 0, 255).astype(np.uint8)
    png(A + f'textures/particle/{name}.png', px)
def cloud(seed, n=64):
    r = np.random.default_rng(seed); yy, xx = (np.mgrid[0:n, 0:n] - (n - 1) / 2) / (n / 2)
    f = np.fft.fft2(r.standard_normal((n, n)))
    k = np.hypot(np.fft.fftfreq(n)[:, None], np.fft.fftfreq(n)[None, :]); k[0, 0] = 1
    v = np.fft.ifft2(f / k ** 1.8).real; v = (v - v.min()) / (v.max() - v.min())
    edge = np.clip(1 - np.hypot(xx, yy), 0, 1)
    return np.clip(edge ** 0.6 * (v * 1.8 + 0.25), 0, 1), v
for i in range(4):
    a, v = cloud(10 + i)
    texture(f'smoke_{i}', (170 + 85 * v)[..., None].astype(np.uint8).repeat(3, 2), a)
def disc(n=16):
    yy, xx = (np.mgrid[0:n, 0:n] - (n - 1) / 2) / (n / 2)
    return np.hypot(xx, yy), np.arctan2(yy, xx)
d, _ = disc()
texture('spark', np.full((16, 16, 3), 255, np.uint8), np.clip(1.6 - 1.6 * d, 0, 1))
texture('brass', np.full((16, 16, 3), 255, np.uint8), np.ones((16, 16)))
for i in range(3):
    r = np.random.default_rng(20 + i); d, th = disc(32)
    wob = d * (1 + 0.18 * np.sin(3 * th + r.random() * 6) + 0.12 * np.sin(7 * th + r.random() * 6))
    crack = (np.abs(np.sin(2.5 * th + r.random() * 6)) < 0.12) & (d < 0.95) & (d > 0.3)
    a = np.where(wob < 0.34, 0.97, np.where(wob < 0.55, 0.65, np.clip((0.95 - wob) * 0.7, 0, 1)))
    a = np.maximum(a, crack * 0.55 * (1 - d))
    g = np.where(wob < 0.34, 8, np.where(wob < 0.55, 45, 75))
    texture(f'hole_{i}', g[..., None].astype(np.uint8).repeat(3, 2), a)
os.makedirs(A + 'particles', exist_ok=True)
for name, tex in (('smoke', [f'smoke_{i}' for i in range(4)]), ('spark', ['spark']), ('casing', ['brass']),
                  ('hole', [f'hole_{i}' for i in range(3)])):
    json.dump({'textures': ['juu:' + t for t in tex]}, open(A + f'particles/{name}.json', 'w'))

# モデル定義。本体のメッシュは tools/build_rifle.py が作る
def write(n, m):
    json.dump(m, open(A + f'models/item/{n}.json', 'w', encoding='utf-8'), indent=2)
def hand(y, z=0, s=0.8): return {'translation': [0, y, z], 'scale': [s, s, s]}
display = {'firstperson_righthand': hand(1), 'firstperson_lefthand': hand(1),
           'thirdperson_righthand': hand(1, -1, 0.7), 'thirdperson_lefthand': hand(1, -1, 0.7),
           'gui': {'rotation': [30, -90, 0], 'scale': [0.5, 0.5, 0.5]},
           'ground': {'scale': [0.45, 0.45, 0.45]},
           'fixed': {'rotation': [0, 90, 0], 'scale': [0.6, 0.6, 0.6]}}
particle = {'particle': 'juu:item/rifle'}
def obj(model):
    return {'loader': 'forge:obj', 'model': f'juu:models/item/{model}.obj', 'flip_v': True,
            'automatic_culling': False, 'shade_quads': False, 'textures': particle, 'display': display}
def plane(a, b, faces):
    return {'from': a, 'to': b, 'shade': False, 'forge_data': {'block_light': 15, 'sky_light': 15},
            'faces': {f: {'texture': '#flash', 'uv': [0, 0, 16, 16]} for f in faces}}
def parts(*names): return {n: {'parent': 'juu:item/' + n} for n in names}
# 銃ごとの (銃口の z, アイコンの倍率, 射撃の瞬間に送り機構が下がるか)
for gun, (muzzle, icon, recoils) in {'rifle': (-8.2, .5, True), 'smg': (-3.2, .6, True),
                                     'sniper': (-14.2, .38, False), 'shotgun': (-9.6, .46, False)}.items():
    d = dict(display, gui={'rotation': [30, -90, 0], 'scale': [icon] * 3})
    part = {'particle': f'juu:item/{gun}'}
    names = [(f'{gun}_body', gun), (f'{gun}_mag', f'{gun}_mag'), (f'{gun}_bolt', f'{gun}_bolt')]
    if recoils: names.append((f'{gun}_bolt_back', f'{gun}_bolt_back'))
    for name, model in names:
        write(name, dict(obj(model), textures=part, display=d))
    write(gun, {'loader': 'forge:composite', 'textures': part, 'display': d,
                'children': parts(f'{gun}_body', f'{gun}_mag', f'{gun}_bolt'),
                'overrides': [{'predicate': {'juu:flash': 1}, 'model': f'juu:item/{gun}_flash'},
                              {'predicate': {'juu:bare': 1}, 'model': f'juu:item/{gun}_body'}]})
    z = max(muzzle - .8, -15.0)   # モデルの箱は -16 までしか置けない
    write(f'{gun}_flash', {'loader': 'forge:composite', 'textures': part, 'display': d, 'children': {
        **parts(f'{gun}_body', f'{gun}_mag', f'{gun}_bolt_back' if recoils else f'{gun}_bolt'),
        'flash': {'textures': {'flash': 'juu:item/flash'}, 'elements': [
            plane([6, 7, z], [10, 11, z], ['north', 'south']),
            plane([8, 7, max(z - 4, -16)], [8, 11, z + 1], ['east', 'west']),
            plane([6, 9, max(z - 4, -16)], [10, 9, z + 1], ['up', 'down'])]}}})

# 弾のアイコン（真鍮の薬莢。散弾は赤い筒）
for name, top, body, width, height in (('rifle_round', (190, 120, 70), (212, 170, 80), 4, 10),
                                       ('pistol_round', (170, 170, 175), (212, 170, 80), 4, 6),
                                       ('sniper_round', (190, 120, 70), (200, 158, 70), 4, 13),
                                       ('shotgun_shell', (170, 45, 35), (170, 45, 35), 6, 10)):
    px = np.zeros((16, 16, 4), np.uint8)
    x0, y0 = 8 - width // 2, 8 - height // 2
    px[y0:y0 + height, x0:x0 + width] = (*body, 255)
    px[y0:y0 + height // 3, x0:x0 + width] = (*top, 255)
    px[y0 + height - 2:y0 + height, x0:x0 + width] = (212, 170, 80, 255)
    px[y0:y0 + height, x0 + width - 1, :3] //= 2
    png(A + f'textures/item/{name}.png', px)
    write(name, {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'juu:item/{name}'}})

for lang, vals in (('ja_jp', ['銃声', '空撃ち', '射撃モード切替', '弾倉を外す', '弾倉を入れる', '遊底を引く', '命中', '頭部命中', '撃破', '銃声', '銃声', '銃声', '薬莢が落ちる']),
                   ('en_us', ['Gunshot', 'Dry fire', 'Fire mode switched', 'Magazine removed', 'Magazine inserted',
                              'Bolt racked', 'Hit', 'Headshot', 'Kill', 'Gunshot', 'Gunshot', 'Gunshot', 'Casing drops'])):
    p = A + f'lang/{lang}.json'
    d = json.load(open(p, encoding='utf-8'))
    d.update({'subtitles.juu.' + k: v for k, v in zip(KEYS, vals)})
    json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
