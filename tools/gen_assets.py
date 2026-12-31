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

KEYS = ['rifle_shot', 'rifle_dry', 'rifle_mode', 'rifle_mag_out', 'rifle_mag_in', 'rifle_bolt',
        'hit', 'headshot', 'kill']
json.dump({k: {'subtitle': 'subtitles.juu.' + k,
               'sounds': ['juu:' + k + s for s in (('1', '2') if k == 'rifle_shot' else ('',))]}
           for k in KEYS}, open(A + 'sounds.json', 'w'), indent=2)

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
for name, model in (('rifle_body', 'rifle'), ('rifle_mag', 'rifle_mag'), ('rifle_bolt', 'rifle_bolt'),
                    ('rifle_bolt_back', 'rifle_bolt_back')):
    write(name, obj(model))
def parts(*names): return {n: {'parent': 'juu:item/' + n} for n in names}
write('rifle', {'loader': 'forge:composite', 'textures': particle, 'display': display,
                'children': parts('rifle_body', 'rifle_mag', 'rifle_bolt'),
                'overrides': [{'predicate': {'juu:flash': 1}, 'model': 'juu:item/rifle_flash'},
                              {'predicate': {'juu:bare': 1}, 'model': 'juu:item/rifle_body'}]})
def plane(a, b, faces):
    return {'from': a, 'to': b, 'shade': False, 'forge_data': {'block_light': 15, 'sky_light': 15},
            'faces': {f: {'texture': '#flash', 'uv': [0, 0, 16, 16]} for f in faces}}
write('rifle_flash', {'loader': 'forge:composite', 'textures': particle, 'display': display, 'children': {
    **parts('rifle_body', 'rifle_mag', 'rifle_bolt_back'),
    'flash': {'textures': {'flash': 'juu:item/flash'}, 'elements': [
        plane([6, 7, -9], [10, 11, -9], ['north', 'south']),
        plane([8, 7, -13], [8, 11, -8], ['east', 'west']),
        plane([6, 9, -13], [10, 9, -8], ['up', 'down'])]}}})

for lang, vals in (('ja_jp', ['銃声', '空撃ち', '射撃モード切替', '弾倉を外す', '弾倉を入れる', '遊底を引く', '命中', '頭部命中', '撃破']),
                   ('en_us', ['Gunshot', 'Dry fire', 'Fire mode switched', 'Magazine removed', 'Magazine inserted',
                              'Bolt racked', 'Hit', 'Headshot', 'Kill'])):
    p = A + f'lang/{lang}.json'
    d = json.load(open(p, encoding='utf-8'))
    d.update({'subtitles.juu.' + k: v for k, v in zip(KEYS, vals)})
    json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
