"""Download original chart assets, preserve attribution, and bundle offline catalogs."""
import concurrent.futures
import json
from pathlib import Path
import shutil
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'plotrelay-native/app/src/main/assets'
stickers = json.loads((ROOT / 'backend/stickers/catalog.json').read_text())
textures = json.loads((ROOT / 'backend/textures/catalog.json').read_text())

extra = [
    ('radioactive', 'Radioactivo', 'Radioactive', '2622', 'effects'),
    ('lightning', 'Rayo', 'Lightning', '26a1', 'effects'),
    ('explosion', 'Explosión', 'Explosion', '1f4a5', 'effects'),
    ('ice', 'Hielo', 'Ice', '1f9ca', 'bearish'),
    ('skull', 'Liquidado', 'Wrecked', '1f480', 'bearish'),
    ('crying', 'Pérdidas', 'Losses', '1f62d', 'bearish'),
    ('melting', 'Calor extremo', 'Overheated', '1f975', 'bearish'),
    ('bear', 'Mercado bajista', 'Bear market', '1f43b', 'bearish'),
    ('muscle', 'Fuerza', 'Strength', '1f4aa', 'bullish'),
    ('trophy', 'Nuevo máximo', 'New high', '1f3c6', 'bullish'),
    ('moon', 'A la luna', 'To the moon', '1f315', 'bullish'),
    ('eyes', 'En vigilancia', 'Watching', '1f440', 'neutral'),
    ('hourglass', 'Esperando', 'Waiting', '23f3', 'neutral'),
    ('warning', 'Precaución', 'Caution', '26a0', 'neutral'),
]
for key, label, en, code, category in extra:
    stickers.append(dict(id=key+'-v1', label=label, labelEn=en, category=category,
        moods=[category] if category in ['bullish','bearish','neutral'] else ['bullish','bearish'],
        source=f'https://raw.githubusercontent.com/twitter/twemoji/master/assets/72x72/{code}.png',
        credit='Twemoji contributors · CC BY 4.0', license='https://creativecommons.org/licenses/by/4.0/'))
stickers.append(dict(id='biden-v1', label='Joe Biden', labelEn='Joe Biden', category='people', moods=['neutral'],
    source='https://upload.wikimedia.org/wikipedia/commons/0/06/Joe_Biden_Official_portrait_2021_2.png',
    credit='V11012 · Wikimedia Commons · CC BY-SA 4.0', license='https://creativecommons.org/licenses/by-sa/4.0/'))
for key, label, en, filename in [
    ('carbon','Fibra de carbono','Carbon fiber','carbon_fibre'),
    ('scales','Escamas','Scales','black_scales'),
    ('hex','Panel hexagonal','Hex panels','hexellence'),
    ('fabric','Tejido diagonal','Diagonal fabric','45degreee_fabric'),
    ('diamonds','Diamantes','Diamonds','diamond_upholstery'),
    ('bricks','Ladrillos','Bricks','brickwall'),
    ('noise','Grano','Grain','black_paper'),
    ('metal','Metal cepillado','Brushed metal','brushed_alu'),
]:
    textures.append(dict(id=key+'-v1',label=label,labelEn=en,mode='tile', category='materials',
        source=f'https://raw.githubusercontent.com/atlemo/SubtlePatterns/gh-pages/{filename}.png',
        credit=f'Subtle Patterns / Toptal · {filename} · CC BY-SA 3.0',
        license='https://creativecommons.org/licenses/by-sa/3.0/'))

def unique(items):
    return list({row['id']: row for row in items}.values())
stickers, textures = unique(stickers), unique(textures)

def download(task):
    row, kind = task
    target = ROOT / 'backend' / kind / (row['id']+'.png')
    if not target.exists():
        request = urllib.request.Request(row['source'], headers={'User-Agent':'PlotRelay asset importer/1.0'})
        with urllib.request.urlopen(request, timeout=30) as response:
            data = response.read()
        if not data.startswith(b'\x89PNG\r\n\x1a\n'):
            raise ValueError(f"Not PNG: {row['id']}")
        target.write_bytes(data)
    shutil.copyfile(target, ASSETS / (row['id']+'.png'))
    if kind == 'textures':
        shutil.copyfile(target, ROOT / 'backend/textures' / (row['id']+'-thumb.png'))
    return row['id']

tasks = [(row,'stickers') for row in stickers if row['id'] in {x[0]+'-v1' for x in extra}|{'biden-v1'}]
tasks += [(row,'textures') for row in textures if row.get('category')=='materials']
with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
    for asset in pool.map(download,tasks):
        print(asset)
for kind, entries in [('stickers',stickers),('textures',textures)]:
    for row in entries:
        if kind == 'stickers' and not row.get('moods'):
            row['moods'] = [row['category']] if row.get('category') in ['bullish','bearish','neutral'] else ['neutral']
        if row['id'] in ['ronnie-coleman-v1','light-weight-baby-v1','stonks-v1','rocket-v1','chart-up-v1','flame-v1','diamond-v1']:
            row['moods']=['bullish']
        if row['id'] in ['this-is-fine-v1','wojak-v1','chart-down-v1','cobweb-v1']:
            row['moods']=['bearish']
        row['suggestedAnchor'] = 'high' if row.get('moods')==['bullish'] else 'low' if row.get('moods')==['bearish'] else 'free'
        row['assetUrl'] = f"{kind[:-1] if kind=='stickers' else 'texture'}-assets/{row['id']}.png"
        row['thumbnailUrl'] = row['assetUrl']
    catalog = json.dumps(entries, ensure_ascii=False, indent=2)+'\n'
    (ROOT / 'backend' / kind / 'catalog.json').write_text(catalog)
    (ASSETS / (kind+'-catalog.json')).write_text(catalog)
    for row in entries:
        source = ROOT / 'backend' / kind / (row['id']+'.png')
        if source.exists(): shutil.copyfile(source, ASSETS / source.name)
