"""Generate the standalone crafting table recipes, including eight chassis upgrade chains."""
from pathlib import Path
import json

OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/data/starfall_blueprint/recipe'
MOD = 'starfall_blueprint:'
MATERIALS = {'A': MOD+'laminar_alloy', 'C': MOD+'laminar_crystal', 'B': MOD+'control_board',
             'S': MOD+'ordinary_steel', 'R': 'minecraft:redstone', 'N': 'minecraft:netherite_scrap'}

def write(key, rows, **extra):
    symbols = MATERIALS | extra
    used = sorted(set(''.join(rows)) - {' '})
    recipe = {
        'type': MOD+'blackdog_upgrade' if 'P' in extra else 'minecraft:crafting_shaped',
        'category': 'equipment', 'pattern': rows,
        'key': {c: {'item': symbols[c]} for c in used},
        'result': {'id': MOD+key, 'count': 1}
    }
    (OUT/(key+'.json')).write_text(json.dumps(recipe, indent=2)+'\n', encoding='utf-8')

for part, rows in {
    'head': ['SAS','ABA',' C '], 'chest': ['A A','SBS','ACA'],
    'core': ['RCR','ABA','RCR'], 'legs': ['ABA','SCS','A A'],
    'feet': ['C C','A A','SBS'], 'hands': ['A A','BCB','S S'],
    'back': ['SCS','ABA','SBS'], 'shoulders': ['ACA','SBS','A A']
}.items():
    suffix = ('basic','compressed','reactor') if part=='core' else ('basic','reinforced','elite')
    base, mid, top = ['blackdog_'+part+'_'+t for t in suffix]
    write(base, rows)
    write(mid, ['ACA','BPB','ACA'], P=MOD+base)
    write(top, ['ANA','CPC','ABA'], P=MOD+mid)

for ability, (tier, catalyst) in {
    'night': (1,'spyglass'), 'breathing': (1,'pufferfish'), 'sprint': (1,'sugar'),
    'jump': (1,'slime_ball'), 'flight': (2,'phantom_membrane'), 'shield': (2,'shield'),
    'heavy': (2,'iron_block'), 'cloak': (3,'ender_eye'), 'laser': (2,'amethyst_shard'),
    'missile': (2,'tnt'), 'cannon': (3,'diamond_pickaxe'), 'turret': (3,'dispenser'),
    'swarm': (3,'firework_rocket')
}.items():
    rows = {1:[' C ','AXA',' B '], 2:['ACA','BXB','ARA'], 3:['ANA','BXB','ACA']}
    write('blackdog_component_'+ability, rows[tier], X='minecraft:'+catalyst)
write('blackdog_fire_control', ['RBR','ACA','RB '])
