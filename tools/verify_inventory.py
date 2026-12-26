"""Check an isolated -InventoryCheck run at 1440x900, GUI scale 3."""
from pathlib import Path
import sys
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
RUN = Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / 'build/inventory-final'
LOG = (RUN / 'logs/latest.log').read_text(encoding='utf8')
keys = LOG.split('Inventory keys: [', 1)[1].split(']', 1)[0].split(', ')
registered = len(keys)
keys += [f'katana_{i}' for i in range(1, 8)]
keys += [f'best_{name}mech_loaded' for name in ('industrial_', '', 'combat_', 'universal_')]

seen = {}
sheet = Image.new('RGB', (1440, 60*((len(keys)+23)//24)), '#c6c6c6')
for index, key in enumerate(keys):
    page, cell = divmod(index, 360)
    if not cell:
        screen = Image.open(RUN / f'screenshots/inventory-{page+1}.png').convert('RGB')
        if screen.size != (1440, 900):
            raise ValueError('Use a fresh game directory with default GUI scale')
    x, y = cell % 24 * 60, cell // 24 * 60
    tile = screen.crop((x, y, x+60, y+60))
    sheet.paste(tile, (x, index//24*60))
    icon = tile.crop((6, 6, 54, 54))
    if icon.getcolors(1) or icon.getpixel((24, 24)) == (255, 0, 255):
        raise ValueError(f'Empty or missing: {key}')
    image = icon.tobytes()
    if image in seen:
        raise ValueError(f'Identical icons: {key}, {seen[image]}')
    seen[image] = key
    tile.paste('#c6c6c6', (6, 6, 54, 54))
    if tile.getcolors(1) is None:
        raise ValueError(f'Overflow: {key}')
sheet.save(RUN / 'inventory.png')
print(f'Checked {registered} items and {len(keys)-registered} variants.')
