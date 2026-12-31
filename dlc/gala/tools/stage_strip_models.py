"""Bake six orientations of one local-plane hub and four independent arms."""
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/starfall_blueprint'
edges = ('north', 'east', 'south', 'west')
rotations = {'up': (0, 0), 'down': (180, 0), 'north': (90, 0), 'east': (90, 90),
             'south': (90, 180), 'west': (90, 270)}

def save(name, data):
    path = root / (name+'.json')
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2)+'\n', encoding='utf8')

def piece(bounds, core, inventory):
    x,z,u,v = bounds
    face = {'texture': '#core' if core else '#case'}
    if core and not inventory:
        face['tintindex'] = 0
    return {'from':[x,1 if core else 0,z], 'to':[u,2 if core else 1,v], 'shade':not core,
            'faces': {d:face for d in rotations}}

def model(case, core, inventory=False):
    return {'parent':'minecraft:block/block','ambientocclusion':False,
            'textures':{'particle':'#case','case':'minecraft:block/polished_deepslate',
                        'core':'minecraft:block/sea_lantern' if inventory else 'minecraft:block/white_concrete'},
            'elements':[piece(case,False,inventory),piece(core,True,inventory)]}

save('models/block/stage_strip_hub',model((5,5,11,11),(6,6,10,10)))
for edge,case,core in zip(edges,[(5,0,11,5),(11,5,16,11),(5,11,11,16),(0,5,5,11)],
                          [(6,0,10,6),(10,6,16,10),(6,10,10,16),(0,6,6,10)]):
    save('models/block/stage_strip_'+edge,model(case,core))
save('models/item/stage_strip',model((0,5,16,11),(0,6,16,10),True))
parts=[]
for face,(x,y) in rotations.items():
    for part in ('hub',*edges):
        condition={'facing':face}
        if part!='hub':
            condition[part]='true'
        parts.append({'when':condition,'apply':{'model':'starfall_blueprint:block/stage_strip_'+part,'x':x,'y':y}})
save('blockstates/stage_strip',{'multipart':parts})

# Matching copper clock and cool steel timer with black faces.
data_dir = root.parents[1] / 'data/starfall_blueprint'
for key,trim,component in [('stage_clock','cut_copper','clock'),('stage_timer','iron_block','repeater')]:
    def slab(lo,hi,texture):
        return {'from':lo,'to':hi,'faces':{d:{'texture':'#'+texture} for d in rotations}}
    pieces=[slab([0,0,1],[16,16,16],'body'), slab([1,1,0],[15,15,1],'screen'),
            slab([0,0,0],[16,1,1],'trim'),slab([0,15,0],[16,16,1],'trim'),
            slab([0,1,0],[1,15,1],'trim'),slab([15,1,0],[16,15,1],'trim')]
    save('models/block/'+key,{'parent':'minecraft:block/block','textures':{'particle':'#body',
         'body':'minecraft:block/polished_deepslate','screen':'minecraft:block/black_concrete',
         'trim':'minecraft:block/'+trim},'elements':pieces})
    save('models/item/'+key,{'parent':'starfall_blueprint:block/'+key})
    save('blockstates/'+key,{'variants':{'facing='+d:{'model':'starfall_blueprint:block/'+key,'y':i*90} for i,d in enumerate(edges)}})
    recipe={'type':'minecraft:crafting_shaped','pattern':['CGC','RMR','CCC'],
        'key':{k:{'item':v} for k,v in {'C':'starfall_blueprint:copper_plate','G':'minecraft:glass_pane',
              'R':'minecraft:redstone','M':'minecraft:'+component}.items()},'result':{'id':'starfall_blueprint:'+key}}
    loot={'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'starfall_blueprint:'+key}],
            'conditions':[{'condition':'minecraft:survives_explosion'}]}]}
    for directory,record in [('recipe',recipe),('loot_table/blocks',loot)]:
        (data_dir/directory/(key+'.json')).write_text(json.dumps(record,indent=2)+'\n',encoding='utf8')
