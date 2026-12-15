"""Single source for overworld ores, their host variants and original 16px artwork."""
import json
import random
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
DATA = ROOT / 'data/starfall_blueprint'
ART = ROOT / 'assets/starfall_blueprint'
MOD = 'starfall_blueprint:'
# Shadow, midtone, lit edge, glint. Each pattern is shared by its two host rocks.
ORES = {
    'borate': ('97876d c3b99b e3dfc1 fffbe3', [(2,1,1),(10,2,3),(6,5,0),(1,8,2),(12,8,1),(5,12,3),(10,13,2)]),
    'rutile': ('7f3828 b45632 e08752 ffb780', [(6,1,3),(1,3,0),(12,4,2),(7,7,1),(2,10,3),(11,11,0),(6,14,2)]),
    'hj_tungsten': ('161927 303748 566177 a7afbb', [(1,2,0),(9,1,1),(5,5,2),(11,7,3),(1,9,1),(6,11,0),(12,13,2)]),
    'meteor_phase': ('145a68 149493 39d5c5 affff1', [(3,1,0),(11,2,1),(7,5,2),(1,7,3),(11,9,0),(5,11,1),(1,14,2),(10,14,2)])
}
CHIPS = [('32.','211','.0.'),('.32','210','10.'),('21',),('321.','.210')]


def texture(key, deep):
    rng = random.Random(112 if deep else 97)
    image = Image.new('RGB', (16, 16))
    # Short patches in stone, longer fractured bands in deepslate.
    for y in range(16):
        x = 0
        while x < 16:
            length = rng.randint(2, 6) if deep else rng.randint(1, 3)
            value = rng.choice([62,71,79,85,93] if deep else [106,115,124,124,133,141])
            if deep and y in (2, 6, 9, 13):
                value -= 18
            for i in range(x, min(16, x + length)):
                v = value + rng.choice([-4,0,0,4])
                image.putpixel((i,y), (v, v, v+5 if deep else v))
            x += length
    colors, clusters = ORES[key]
    palette = [bytes.fromhex(c) for c in colors.split()]
    for x,y,shape in clusters:
        for j,row in enumerate(CHIPS[shape]):
            for i,c in enumerate(row):
                if c != '.':
                    image.putpixel((x+i,y+j), tuple(palette[int(c)]))
    return image


def write(path, obj):
    path.with_suffix('.json').write_text(json.dumps(obj, indent=2)+'\n', encoding='utf8')


def count(n):
    return dict(type='minecraft:count', count=n)


def reduced(n):
    # Expected attempts = 0.9 * the corresponding diamond batch.
    return count(dict(type='minecraft:weighted_list', distribution=[
        dict(data=n-1, weight=n), dict(data=n, weight=10-n)]))


def generate(key):
    meteor = key == 'meteor_phase'
    name = 'ore_meteor_phase' if meteor else key+'_ore'
    targets = []
    variants = {}
    for deep, tag in enumerate(['stone','deepslate']):
        model = ('deepslate_' if deep else '') + name
        texture(key, deep).save(ART / f'textures/block/{model}.png')
        state = {'Name': MOD + (model if meteor else name)}
        if not meteor:
            state['Properties'] = {'deep': str(bool(deep)).lower()}
            variants['deep='+state['Properties']['deep']] = {'model': MOD+'block/'+model}
            write(ART/'models/block'/model, dict(parent='minecraft:block/cube_all',textures={'all':MOD+'block/'+model}))
        targets.append(dict(target=dict(predicate_type='minecraft:tag_match',tag=f'minecraft:{tag}_ore_replaceables'),state=state))
    if not meteor:
        write(ART/'blockstates'/name, dict(variants=variants))
    features = []

    def batch(suffix, size, air, attempts, low, high, uniform=False):
        feature = key + suffix
        config = key if suffix == '_lower' else feature
        if config == feature:
            write(DATA/'worldgen/configured_feature'/config, dict(type='minecraft:ore', config=dict(
                size=size, discard_chance_on_air_exposure=air, targets=targets)))
        anchor = 'above_bottom' if meteor and not uniform else 'absolute'
        height = dict(type='minecraft:uniform' if uniform else 'minecraft:trapezoid',
                      min_inclusive={anchor:low}, max_inclusive={anchor:high})
        write(DATA/'worldgen/placed_feature'/feature, dict(feature=MOD+config, placement=[attempts,
              dict(type='minecraft:in_square'),dict(type='minecraft:height_range',height=height),dict(type='minecraft:biome')]))
        features.append(MOD+feature)

    if meteor:
        batch('',4,0.5,reduced(7),-80,80)
        batch('_medium',8,0.5,reduced(2),-64,-4,True)
        batch('_buried',8,1.0,reduced(4),-80,80)
        batch('_large',12,0.7,dict(type='minecraft:rarity_filter',chance=10),-80,80)
    else:
        batch('',9,0.5,count(4),-64,32)
        batch('_lower',9,0.5,count(dict(type='minecraft:uniform', min_inclusive=0,max_inclusive=1)),-64,-48,True)
    write(DATA/'neoforge/biome_modifier'/key, dict(type='neoforge:add_features',biomes='#minecraft:is_overworld',
                                               features=features,step='underground_ores'))


if __name__ == '__main__':
    for ore in ORES:
        generate(ore)
