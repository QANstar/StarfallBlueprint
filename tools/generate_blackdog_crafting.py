"""Generate the standalone crafting table recipes, including eight chassis upgrade chains."""
from pathlib import Path
import json

OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/data/starfall_blueprint/recipe'
MOD = 'starfall_blueprint:'
MATERIALS = {'A': MOD+'laminar_alloy', 'C': MOD+'laminar_crystal', 'B': MOD+'control_board',
             'S': MOD+'ordinary_steel', 'R': 'minecraft:redstone', 'N': 'minecraft:netherite_scrap',
             'I': 'minecraft:iron_ingot', 'U': 'minecraft:copper_ingot', 'G': 'minecraft:gold_ingot',
             'D': 'minecraft:diamond', 'M': MOD+'blackdog_siege_matrix', 'F': MOD+'machine_frame'}

def write(key, rows, **extra):
    symbols = MATERIALS | extra
    used = sorted(set(''.join(rows)) - {' '})
    recipe = {
        'type': MOD+'blackdog_upgrade' if 'P' in extra else 'minecraft:crafting_shaped',
        'category': 'equipment', 'pattern': rows,
        'key': {c: symbols[c] if isinstance(symbols[c], list) else {'item': symbols[c]} for c in used},
        'result': {'id': MOD+key, 'count': 1}
    }
    (OUT/(key+'.json')).write_text(json.dumps(recipe, indent=2)+'\n', encoding='utf-8')

for part, rows in {
    'head': ['ISI','URU',' I '], 'chest': ['I I','SRS','IUI'],
    'core': ['RUR','IBI','RUR'], 'legs': ['ISI','URU','I I'],
    'feet': ['U U','I I','SRS'], 'hands': ['I I','URU','S S'],
    'back': ['IUI','SRS','IUI'], 'shoulders': ['IUI','SRS','I I']
}.items():
    suffix = ('basic','compressed','reactor') if part=='core' else ('basic','reinforced','elite')
    base, mid, top = ['blackdog_'+part+'_'+t for t in suffix]
    write(base, rows)
    write(mid, ['SCS','GPG','SBS'], P=MOD+base)
    write(top, ['SAS','CPC','DBD'] if part!='core' else ['ANA','CPC','DBD'], P=MOD+mid)
    if part=='core':
        write('blackdog_core_siege', ['AMA','CPC','AMA'], P=MOD+top)
    else:
        cores = [{'item': MOD+'blackdog_core_'+t} for t in ('reactor','siege')]
        write('blackdog_'+part+'_siege', ['AMA','CPC','AKA'], P=MOD+top, K=cores)

for ability, (tier, catalyst) in {
    'night': (1,'spyglass'), 'breathing': (1,'pufferfish'), 'sprint': (1,'sugar'),
    'jump': (1,'slime_ball'), 'flight': (2,'phantom_membrane'), 'shield': (2,'shield'),
    'heavy': (2,'iron_block'), 'cloak': (3,'ender_eye'), 'laser': (2,'amethyst_shard'),
    'missile': (2,'tnt'), 'cannon': (3,'diamond_pickaxe'), 'turret': (3,'dispenser'),
    'swarm': (3,'firework_rocket')
}.items():
    rows = {1:[' R ','UXU',' I '], 2:['SCS','GXG','RBR'], 3:['SAS','CXC','DBD']}
    write('blackdog_component_'+ability, rows[tier], X='minecraft:'+catalyst)
write('blackdog_fire_control', ['RBR','SUS','RI '])
write('lc_armor_assembler', ['SBS','UXU','IFI'], X='minecraft:piston')
write('lc_armor_charger', ['SBS','URU','GFG'])
write('lc_parts_fabricator', ['SBS','CDC','XFX'], X='minecraft:piston')
