"""Check the two built jars without starting Minecraft (Python 3.11+)."""
import json
from pathlib import Path
import re
import sys
import tomllib
from zipfile import ZipFile


def metadata(archive):
    return tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())


def check(base, gala):
    main = metadata(base)['mods'][0]
    addon = metadata(gala)
    assert main['modId'] == 'starfall_blueprint'
    assert addon['mods'][0]['modId'] == 'starfall_gala'
    assert main['version'] == addon['mods'][0]['version']
    assert any(dep['modId'] == main['modId'] and dep['type'] == 'required'
               for dep in addon['dependencies']['starfall_gala'])
    markers = re.compile(rb'cn/starfall/gala/|gala[._/]|stage_(clock|strip|timer)|Stage(Clock|Strip|Timer)', re.I)
    for entry in base.infolist():
        name = entry.filename
        assert not markers.search(name.encode()), name
        if name.endswith(('.class', '.json', '.toml')):
            assert not markers.search(base.read(name)), name
    for entry in gala.infolist():
        name = entry.filename
        if entry.is_dir():
            continue
        if not name.startswith('META-INF/'):
            assert name not in base.namelist(), name
        if name.endswith('.class'):
            assert name.startswith('cn/starfall/gala/'), name
        if name.endswith('.json'):
            json.loads(gala.read(name))
    assets = 'assets/starfall_gala/'
    sounds = json.loads(gala.read(assets + 'sounds.json'))
    assert len(sounds) == 11
    for sound in sounds.values():
        for sample in sound['sounds']:
            namespace, path = sample['name'].split(':')
            assert namespace == 'starfall_gala'
            assert gala.read(assets + 'sounds/' + path + '.ogg').startswith(b'OggS')
    assert gala.read(assets + 'textures/entity/gala_halo.png').startswith(b'\x89PNG')
    for locale in ('zh_cn', 'en_us'):
        texts = json.loads(gala.read(assets + 'lang/' + locale + '.json'))
        assert 'item.starfall_blueprint.gala_reel' in texts and 'gala.controls' in texts
    for key in ('stage_clock', 'stage_timer', 'stage_strip'):
        for folder in ('assets/starfall_blueprint/blockstates', 'data/starfall_blueprint/recipe',
                       'data/starfall_blueprint/loot_table/blocks'):
            assert f'{folder}/{key}.json' in gala.namelist()
    print('OK: isolated base and DLC, version', main['version'])


if __name__ == '__main__':
    version = sys.argv[1] if len(sys.argv) > 1 else '0.3.1'
    libs = Path(__file__).resolve().parents[3] / 'build/libs'
    with ZipFile(libs / f'starfall_blueprint-{version}.jar') as base, \
            ZipFile(libs / f'starfall_gala-{version}.jar') as gala:
        check(base, gala)
