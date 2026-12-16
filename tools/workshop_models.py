"""Placed machines. Keep the blockstate and inventory model contracts intact."""
import json
from PIL import Image, ImageDraw
from generate_industrial_models import ART, MOD, build_machine, element, exposed_faces

BLOCKS = ART / 'models/block'
ATLAS = ART / 'textures/block/workshop'
PREFIX = MOD + ':block/workshop/'
# Shadow, midtone, reflected edge and highlight. Two texels per model unit.
RAMPS = {
    'dark':'171923 2e3341 424b59 647383', 'steel':'303748 57687a 798c9b b9c6cc',
    'ivory':'636778 9fa9a8 cdd3c7 fff4d9', 'brass':'693c26 ad6527 e5a642 ffdf84',
    'copper':'552d31 964830 cb7144 ffbc77', 'plank':'402420 784128 a56439 e3a460',
    'green':'164443 22735c 40aa72 a7e779', 'red':'4e2431 8f3238 c55139 fa9c62',
    'water':'0e3658 165786 218bba 6dedec', 'navy':'192139 273d65 396092 6faecb',
    'violet':'2a1b44 4e347a 9761ce edb9ff','rubber':'11111a 1e212c 2c313c 45485a',
    'soil':'311d25 4b3132 6d473a 95674a', 'teal':'10313e 145160 217981 62ccba',
    'coil':'56202b 923627 d9692c ffb860','solar':'0e1a37 192b59 304d90 65a8dc',
    'lamp':'102833 22484c 307069 518b84', 'lamp_on':'105853 1cd3ae 5dffcd dffff6',
    'fire':'170f1a 26202a 46252a 8f3b29', 'fire_on':'a32221 e74813 ff9814 fff4ae',
    'vent':'131623 212636 455063 7e8d97', 'stripe':'151624 252334 d58228 ffd360',
    'screen':'0a1c28 113548 207377 73e4bf','scope':'071528 123159 3077ad 8ef3ff',
    'dial':'18212b 634739 c7a474 fff3bf','grid':'301e21 754430 b98349 f2ca7e',
}


def paint(name, colors):
    ink, shade, mid, light = ['#'+s for s in colors.split()]
    im = Image.new('RGBA', (32,32), mid)
    d = ImageDraw.Draw(im)
    def line(c,*p): d.line(p, fill=c)
    def box(c,*p): d.rectangle(p, fill=c)
    def rim(x,y,w,h):
        d.rectangle((x,y,x+w-1,y+h-1),outline=ink)
        line(light,x+1,y+h-2,x+1,y+1,x+w-2,y+1)
        line(shade,x+2,y+h-2,x+w-2,y+h-2,x+w-2,y+2)
    for x,y,w in [(2,3,3),(9,13,2),(17,9,4),(23,24,5),(4,20,4),(13,28,2),(25,6,3),(17,18,1)]:
        line(shade,x,y,x+w,y)
        line(light,x,y+1,x+w//2,y+1)
    if name in ('coil','vent','plank','rubber'):
        for y in range(0,32,8 if name=='plank' else 4):
            line(ink,0,y,31,y); line(light,0,y+1,31,y+1); line(shade,0,y+3,31,y+3)
            if name=='vent': line(ink,0,y+3,31,y+3)
    elif name=='stripe':
        for i in range(-32,32,12):
            for j in range(6): line(ink,i+j,31,i+j+31,0)
    elif name=='solar':
        for x in range(0,32,8):
            for y in range(0,32,8):
                box(ink,x,y,x+7,y+7);box(shade,x+1,y+1,x+7,y+7)
                line(mid,x+2,y+1,x+1,y+2,x+1,y+6);line(light,x+4,y+1,x+4,y+7)
    elif name.startswith('fire'):
        for x in range(32):
            top=4+(x%7)*2+abs(x-16)//3
            line(ink,x,0,x,top);line(shade,x,top,x,top+5);line(light,x,top+11,x,31)
    elif name in ('screen','scope'):
        box(ink,0,0,31,31);rim(0,0,32,32)
        for i in range(4,30,4):line(shade,i,3,i,28);line(shade,3,i,28,i)
        if name=='screen':
            line(light,4,15,9,15,12,9,15,20,19,13,23,15,27,15)
            for x,h in enumerate((2,4,3,6,4,3)):box(mid,x*4+4,27-h,x*4+6,27)
            box(light,4,4,12,5);box('#ffbb52',23,4,27,5)
        else:
            for r in (5,11):d.ellipse((16-r,16-r,16+r,16+r),outline=mid)
            line(light,16,16,22,7);box(light,9,11,11,13);box('#ffc34b',18,20,20,22)
    elif name=='dial':
        box(ink,0,0,31,31);d.ellipse((2,2,29,29),fill=light,outline=shade,width=2)
        for x,y in ((6,14),(10,8),(15,6),(20,8),(24,13)):box(ink,x,y,x+1,y+2)
        d.line((15,19,22,10),fill='#ba3834',width=3);box(ink,13,17,18,21)
    elif name=='grid':
        for x in (1,11,21):
            for y in (1,11,21):rim(x,y,10,10)
    elif name.startswith('lamp'):
        for y in range(0,32,4):line(light,0,y,31,y);line(shade,0,y+2,31,y+2)
    elif name not in ('water','soil','green'):
        rim(0,0,32,32)
        for x,y in ((3,3),(26,3),(3,26),(26,26)):
            box(ink,x,y,x+2,y+2);box(light,x,y,x+1,y+1)
    im.save(ATLAS/(name+'.png'))


def pack(parts):
    # Clip solids before grouping faces with identical bounds. Keep the UV scale
    # of cropped display faces so a bezel cannot stretch a dial or its needle.
    groups={}
    for p in exposed_faces(parts):
        key=tuple(p['from']+p['to'])
        out=groups.setdefault(key,dict(p,faces={}))
        for face,props in p['faces'].items():
            if props['texture'] in ('#lamp_on','#fire_on'):
                props['neoforge_data']={'block_light':15,'sky_light':15}
            out['faces'][face]=props
    return list(groups.values())


class Bench:
    def __init__(self,on):
        self.parts=[]
        self.lamp='lamp_on' if on else 'lamp'
        self.heat='fire_on' if on else 'fire'

    def box(self,m,x,y,z,X,Y,Z):
        assert x<X and y<Y and z<Z,(m,x,y,z,X,Y,Z)
        self.parts.append(element((x,y,z),(X,Y,Z),m))

    def panel(self,m,x,y,z,w,h,face='north'):
        bounds=(x+w,y+h,z+.25) if face=='north' else (x+w,y+.25,z+h)
        p=element((x,y,z),bounds,'dark')
        p['faces'][face]={'texture':'#'+m,'uv':[0,0,16,16]}
        self.parts.append(p)

    def base(self,m):
        b=self.box
        for x in (1,12):
            for z in (1,12):b('rubber',x,0,z,x+3,1,z+3)
        b('dark',.5,1,.5,15.5,2.5,15.5)
        b(m,1,2.5,1,15,4,15)
        b('vent',4,1.5,.25,10,2.5,.5)
        b(self.lamp,11,1.5,.25,13,2.5,.5)

    def stack(self,x,z,y,m='dark'):
        b=self.box
        b(m,x,y,z,x+3,15,z+3)
        b('steel',x-.5,14,z-.5,x+3.5,15.5,z+3.5)
        b('rubber',x,15.5,z,x+3,16,z+3)

    def vat(self,x,z,w,top,m,fluid):
        b=self.box
        b(m,x,4,z+1,x+w,top,z+w-1);b(m,x+1,4,z,x+w-1,top,z+w)
        for y in (4,top-1):b('dark',x-.25,y,z-.25,x+w+.25,y+1,z+w+.25)
        b('steel',x+1,top,z+1,x+w-1,top+.5,z+w-1)
        b('rubber',x+1,5,z-.25,x+w-1,top-1,z)
        b(fluid,x+1.5,5.5,z-.5,x+w-1.5,top-2,z-.25)
        for y in range(6,top-2,2):b('ivory',x+1,y,z-.75,x+2,y+.5,z-.5)

    def furnaces(self,key):
        b=self.box
        m={'auto_furnace':'steel','alloy_furnace':'copper','auto_blast_furnace':'red',
           'auto_smoker':'plank','g01':'brass','lc_alloy_forge':'dark'}[key]
        self.base(m)
        top=11 if key in ('auto_smoker','g01') else 13
        b('dark',2,4,2,14,top,14)
        for x in (1,12):
            b(m,x,4,1,x+3,top,15)
            b('vent',x-.25,6,5,x+3.25,top-1,12)
            b('brass',x+.5,5,.75,x+2,6,1)
        b('steel',1,top-1,1,15,top,15)
        for x,w in ([(3,4.5),(8.5,4.5)] if key=='auto_furnace' else [(4,8)]):
            b('rubber',x,4,1,x+w,10,2)
            self.panel(self.heat,x+.5,5, .75,w-1,3)
            b(m,x,8,.5,x+w,10,1.5)
            b('steel',x+.5,8.5,0,x+w-.5,9,1)
            for i in range(1,int(w)-1,2):b('dark',x+i,5,.5,x+i+.5,8,.75)
        if key=='auto_smoker':
            for y in (11,12,13):b('plank',y-9,y,y-9,25-y,y+1,25-y)
            self.stack(6.5,6.5,14)
        elif key=='alloy_furnace':
            b('dark',3,13,3,12,14,12);b(self.heat,4,14,4,11,14.25,11)
            for x in (3,10):b('copper',x,14,3,x+1,15,12)
            self.stack(11,11,13);self.panel('dial',6.5,10,1.75,3,3)
        elif key=='auto_blast_furnace':
            b('dark',3,13,3,13,15,13);b('vent',4,15,4,12,15.5,12)
            for x in (2,11):self.stack(x,10,12,'red')
            b('stripe',3,10,.75,13,11,2)
        elif key=='g01':
            for x in (3,6,9):b('coil',x,11,3,x+2,14,12)
            self.stack(11,10,11)
        else:
            self.stack(10,10,13);b('vent',3,13,3,9,13.5,12)

    def worktable(self,key):
        b=self.box
        m={'auto_smith':'red','auto_stonecutter':'steel','best_workbench':'navy',
           'preparation_bench':'teal','autocrafter':'brass','recycler':'green'}[key]
        self.base(m)
        b('dark',2,4,2,14,8,14)
        for x in (1,11):
            b(m,x,4,2,x+4,8,14)
            b('vent',x+.5,5,1.75,x+3.5,7,2)
        b('steel',5,4,1,11,7,3);b('rubber',6,5,.5,10,6,1)
        b('dark',0,8,0,16,9,16);b('plank' if key in ('autocrafter','preparation_bench') else m,0,9,0,16,10,16)
        if key=='auto_smith':
            b('steel',3,10,4,12,11,11);b('dark',5,11,5,10,13,10)
            b('dark',2,13,4,13,14,11);b('steel',1,14,4,14,15,11)
            b('brass',0,13.5,6,2,14.5,9);b(self.heat,4,15,6,10,15.5,8)
        elif key=='auto_stonecutter':
            b('rubber',6,10,1,10,10.5,15)
            for y,z,r in ((10,2,14),(12,3,13),(14,5,11)):
                b('ivory',7.5,y,z,8.5,y+2,r)
            for y,z in ((11,1),(13,2),(15,4),(15,11),(13,13),(11,14)):
                b('steel',7.5,y,z,8.5,y+1,z+1)
            b('brass',6,10,6,10,13,10);b('dark',5.5,10,7,10.5,12,9)
            for x in (2,12):b('steel',x,10,1,x+2,11,15)
            b('stripe',1,8,0,15,9.5,.5)
        elif key=='autocrafter':
            self.panel('grid',3,10,1,10,10,'up')
            for x in (1,13):b('steel',x,10,11,x+2,16,14)
            b('copper',2,14,11,14,16,14);b('dark',6,14,5,10,16,12)
            b('brass',6,12,5,10,14,9);b(self.lamp,7,12,4.75,9,13,5)
        elif key=='recycler':
            b('rubber',2,10,2,14,11,14)
            for x in range(3,14,2):b('steel',x,11,3,x+1,12,13)
            for x in (1,13):b('green',x,10,1,x+2,15,15)
            for z in (1,13):b('stripe',2,10,z,14,14,z+2)
        else:
            self.panel('blueprint',1,10,2,8,9,'up')
            if key=='preparation_bench':
                b('dark',10,10,4,14,12,10);b('brass',11,12,5,13,13,10)
                b('steel',11,13,8,13,16,10);b('copper',10,14,5,14,16,8)
            else:
                b('steel',1,10,12,15,16,15);self.panel('scope',3,11,11.75,7,4)
                b('vent',11,11,11.75,14,15,12);b('brass',11,10,3,14,12,8)
                b('navy',11,12,4,14,14,9)

    def fluids(self,key):
        b=self.box
        self.base('teal' if key!='auto_brewer' else 'plank')
        if key in ('water_tank','rain_collector'):
            self.vat(2,2,12,13,'ivory','water')
            if key=='water_tank':
                b('steel',4,13.5,4,12,14,12);b('dark',5,14,5,11,15,11)
                b('brass',6,15,7,10,16,9)
            else:
                b('steel',0,13.5,0,16,14,16);b('water',1,14,1,15,14.5,15)
                for x in (0,15):b('teal',x,14,0,x+1,16,16)
                for z in (0,15):b('teal',1,14,z,15,16,z+1)
                b('vent',6,14.5,6,10,15,10)
            b('copper',6,3,0,10,6,2);b('dark',7,3,0,9,5,1)
            return
        if key=='auto_brewer':
            self.vat(1.5,4,8,11,'copper','violet')
            b('copper',3,11,5,8,13,11);b('brass',4,13,7,6,16,9)
            b('copper',5,14,7,13,16,9);b('brass',11,9,7,13,15,9)
            self.vat(10,6,4,10,'ivory','green');self.panel('dial',4,10,3.5,3,3)
            return
        self.vat(1.5,3,6,12 if key in ('pump','dew') else 14,'ivory',
                 'green' if key in ('bio_processor','g05') else 'water')
        b('copper',6,8,6,12,10,8)
        if key=='dew':
            for z in (4,11):b('copper',10,4,z,13,16,z+2)
            for y in range(6,16,2):b('steel',8,y,2,15,y+1,14)
            b('teal',1,13,2,8,14,13);b('copper',4,12,5,6,13,7)
        elif key=='pump':
            b('navy',8,4,3,15,10,13);b('coil',8,5,5,15,10.5,11)
            b('steel',9,10,4,14,12,12);b('copper',10,4,1,13,8,4)
            b('dark',9,4,0,14,9,1);self.panel('dial',10,5,0,3,3)
            b('copper',3,0,5,6,4,8)
        elif key=='bio_processor':
            self.vat(8.5,4,6,12,'teal','green');b('brass',10,12,6,13,15,9)
            b('copper',5,14,6,12,16,8)
        else:
            b('dark',9,4,3,14,13,13);b('coil',8.5,6,2.5,14.5,12,13.5)
            b('steel',8,12,2,15,13,14);self.panel('dial',9.5,7,2.25,4,4)
            if key=='g05':self.stack(10,9,13)
            else:b('brass',9,13,4,14,15,12);b('vent',10,15,5,13,15.5,11)

    def terminal(self,key):
        b=self.box
        m='plank' if key=='supply_terminal' else 'navy' if key=='fusion_control' else 'teal'
        self.base(m);b(m,2,4,4,14,7,14);b('dark',1,6,1,15,7,15)
        b('steel',4,7,10,12,12,14);b('ivory',1,8,6,15,16,11)
        self.panel('scope' if key=='fusion_control' else 'screen',2,9,5.75,9,6)
        b('vent',12,11,5.75,14,15,6);b(self.lamp,12,9,5.75,14,10,6)
        b('steel',2,7,1,11,7.5,5)
        for z in (1.5,3):
            for x in range(3,11,2):b('rubber',x,7.5,z,x+1.5,8,z+1)
        b('red',12,7,2,14,8,4)
        if key=='supply_terminal':
            b('brass',6,4,3,10,6,4);b('rubber',7,5,2.5,9,5.5,3)
        if key=='fusion_control':
            b('navy',0,0,12,16,16,16);b('stripe',1,4,3,15,5,4)

    def retrofit(self,key,on,inventory):
        # Preserve animated axles, active roller UVs and the wind rotor pivot.
        old=build_machine(key,on,inventory)
        self.parts=old['elements']
        b=self.box
        if key=='press':
            b('stripe',2,13,3.5,14,14.5,4)
            b('dark',1,6,3,15,7,13);b('steel',4,7,2,12,7.5,5)
            for x in (1,13):b('red',x,7,3,x+2,12,4)
            b('vent',4,15,6,12,16,11)
        elif key=='g02':
            for y in (12,18):b('red',5.75,y,5.75,10.25,y+1,10.25)
            b('brass',7,24.3,9,9,25,11);b(self.lamp,7.25,25,9.25,8.75,26,10.75)
        elif key=='g03':
            self.parts=[]
            b('dark',0,0,0,16,2,16);b('water',1,2,1,15,2.25,15)
            for x in (0,14):
                b('teal',x,2,5,x+2,10,11);b('brass',x,7,6,x+2,11,10)
            b('steel',0,8,7,16,10,9)
            for x in (3,12):
                b('copper',x,3,7,x+1,15,9);b('copper',x,8,2,x+1,10,14)
                for y in (5,11):
                    for z in (4,10):b('copper',x,y,z,x+1,y+2,z+2)
                for y in (6,10):
                    for z in (5,9):b('brass',x,y,z,x+1,y+2,z+2)
            for y,z in ((3,7),(14,7),(8,1),(8,13),(4,3),(4,11),(12,3),(12,11)):
                b('plank',2.5,y,z,13.5,y+2,z+2)
            b(self.lamp,6,.5,0,10,1.5,.5)
        elif key=='g06':
            self.parts=[];self.base('red')
            b('dark',2,4,2,14,12,14);b(self.heat,3,5,1,13,11,2)
            for x in (3,6,9,12):b('steel',x,5,.5,x+1,11,1)
            for x in (1,13):b('coil',x,4,3,x+2,13,13)
            b('steel',1,11,1,15,13,15);b('stripe',3,11,.75,13,12,1)
            for x in (3,6,9,12):b('dark',x,13,3,x+1,15,13)
            b(self.heat,4,13,4,12,13.5,12)
        elif key=='g04':
            for z in (1,8):
                for x in (1,8):self.panel('solar',x,11.5,z,7,7,'up')
            b('steel',1,11.3,1,15,11.5,15);b('navy',3,3,3,13,7,13)
            b('vent',4,4,2.5,12,6,3)
        elif key=='g07':
            b('dark',2,6,12,14,13,14);b(self.heat,3,7,11.5,13,12,12)
            b('stripe',2,13,1.5,14,14.5,2);self.panel('dial',6,3,2.75,4,4)
        elif key=='plant_cultivator':
            b('teal',2,14,.5,14,16,1);b(self.lamp,4,14.5,.25,12,15.5,.5)
            for x,z,h in ((5,5,11),(10,9,12),(6,11,10)):
                b('green',x-1,h,z-1,x+2,h+1,z+1);b('brass',x,h+1,z,x+1,h+2,z+1)
            b('teal',2,15,2,14,16,14);b('solar',4,15.5,4,12,16,12)
        elif key=='s02':
            b('dark',2,5,2,14,12,3)
            for x in range(3,13,3):b(self.lamp,x,6,1.75,x+1.5,11,2)
            b('red',3,13,3,7,14,7);b('navy',9,13,3,13,14,7)
        elif key=='supply_crate':
            for x in (3,11):b('dark',x,13,0,x+2,16,16)
            b('brass',6,7,.25,10,11,1);b('rubber',7,8,0,9,10,.25)
            b(self.lamp,7,11,.5,9,12,1)
        elif key=='blueprint_builder':
            b('teal',4,10,6,12,12,13);b('scope',7,12.5,0,9,13.5,.25)
            for x in (2,12):b('copper',x,7,9,x+2,13,12)
        elif key=='damper':
            self.parts=[]
            for y in (0,13):b('steel',0,y,0,16,y+3,16)
            for x in (1,10):
                for z in (1,10):
                    b('rubber',x,3,z,x+5,13,z+5)
                    for y in (4,7,10):b('brass',x-.5,y,z-.5,x+5.5,y+1,z+5.5)
            b(self.lamp,6,1,0,10,2,.5)
        return old


FURNACES={'auto_furnace','alloy_furnace','auto_blast_furnace','auto_smoker','g01'}
TABLES={'auto_smith','auto_stonecutter','preparation_bench','best_workbench','autocrafter','recycler'}
TANKS={'auto_brewer','water_tank','rain_collector','dew','pump','g05','refiner','bio_processor'}
DISPLAYS={'terminal','supply_terminal','fusion_control'}
RETOUCH={'press','g02','g03','g04','g06','g07','plant_cultivator','s02','supply_crate','blueprint_builder','damper'}
SINGLE=FURNACES|TABLES|TANKS|DISPLAYS|RETOUCH


def save(path,data):
    # A single clipped cuboid per line keeps large model diffs reviewable.
    parts=data.pop('elements',None)
    text=json.dumps(data,indent=2,ensure_ascii=False)
    if parts is not None:
        text=text[:-2]+',\n  "elements": [\n    '+',\n    '.join(json.dumps(p) for p in parts)+'\n  ]\n}'
    path.write_text(text+'\n',encoding='utf8',newline='\n')


def single(key,on=False,inventory=False):
    file=BLOCKS/(key+('_inventory' if inventory else '_on' if on else '')+'.json')
    bench=Bench(on)
    model={'parent':'minecraft:block/block','render_type':'minecraft:cutout',
           'textures':{'blueprint':MOD+':block/industrial/blueprint'}}
    if key in FURNACES:bench.furnaces(key)
    elif key in TABLES:bench.worktable(key)
    elif key in TANKS:bench.fluids(key)
    elif key in DISPLAYS:bench.terminal(key)
    else:model=bench.retrofit(key,on,inventory)
    if inventory:model['display']=json.loads(file.read_bytes())['display']
    parts=pack(bench.parts)
    slots={face['texture'][1:] for e in parts for face in e['faces'].values()}
    model['textures']={k:PREFIX+k if k in RAMPS else model['textures'][k] for k in sorted(slots)}
    model['textures']['particle']=PREFIX+'steel'
    model['elements']=parts
    save(file,model)


# These machines occupy several blocks. Keep all mounting points and index
# ordering defined by the original structure builders. Fit trim to the existing
# shell instead of guessing which part faces out from its numerical index.
SUITES={
    'lc_':dict(casing='dark',panel='steel',vent='vent',screen='screen',core='red',particle='dark'),
    'hj_':dict(hull='ivory',navy='navy',orange='brass',solar='solar',particle='ivory'),
    'esper_':dict(shell='ivory',frame='dark',circuit='teal',resonant='violet',emitter='lamp_on',vent='vent',particle='ivory'),
    'quarry_':dict(steel='steel',dark='dark',paint='brass',copper='copper',screen='scope',hazard='stripe',lamp='lamp',lamp_on='lamp_on',particle='brass'),
    'crusher_':dict(steel='steel',dark='dark',paint='red',copper='copper',screen='screen',hazard='stripe',lamp='lamp',lamp_on='lamp_on',particle='red'),
    'phase_extractor_':dict(dark='dark',steel='steel',frame='teal',coil='coil',screen='scope',particle='teal'),
}


def suite(family,file):
    data=json.loads(file.read_bytes())
    if not data.get('elements'):return
    tex=data['textures']
    for slot,color in SUITES[family].items():
        if slot in tex:tex[slot]=PREFIX+color
    if family in ('hj_','lc_','esper_'):
        # Inset a service plate into broad exposed panels. It stays within
        # the original envelope even along the seams of neighbouring blocks.
        finish={'hj_':'navy','lc_':'red','esper_':'violet'}[family]
        body={'hj_':'#hull','lc_':'#casing','esper_':'#shell'}[family]
        if 'inlay' not in tex and 'trim' not in tex:
            pieces=data['elements']; extra=[]
            for part in pieces:
                x,y,z=part['from'];X,Y,Z=part['to']
                if part['faces'].get('north',{}).get('texture')!=body:continue
                if X-x>=7 and Y-y>=4 and Z-z>=1:
                    extra.append(element((x+1,Y-2,z),(X-1,Y-1,z+.5),'inlay'))
                if X-x>=9 and Z-z>=7 and Y-y>=1:
                    for dx in (x+1,X-2):
                        extra.append(element((dx,Y-.5,z+1),(dx+1,Y,Z-1),'inlay'))
            tex['inlay' if extra else 'trim']=PREFIX+finish
            data['elements']=pack(pieces+extra)
    save(file,data)


def platform():
    file=BLOCKS/'mech_maintenance_platform.json'
    model=json.loads(file.read_bytes())
    bench=Bench(False);b=bench.box
    b('bottom',0,0,0,16,2,16);b('side',.5,2,.5,15.5,13,15.5)
    b('dark',0,13,0,16,15,16);b('top',0,15,0,16,16,16)
    for x in (0,13):
        for z in (0,13):b('steel',x,2,z,x+3,13,z+3)
    for z in (0,15):b('stripe',3,10,z,13,12,z+1)
    model['textures'].update({k:PREFIX+k for k in ['dark','steel','stripe']})
    model['textures']['particle']=PREFIX+'steel'
    model['parent']='minecraft:block/block';model['elements']=pack(bench.parts)
    save(file,model)


def main():
    ATLAS.mkdir(exist_ok=True)
    for name,colors in RAMPS.items():paint(name,colors)
    for key in sorted(SINGLE):
        single(key)
        if (BLOCKS/(key+'_on.json')).exists():single(key,True)
    single('g02',inventory=True)
    platform()
    for family in SUITES:
        pattern=family+('*part*' if family in ('hj_','lc_') else '*')+'.json'
        for file in BLOCKS.glob(pattern):suite(family,file)
    print('Updated',len(SINGLE)+1,'single machines and',len(SUITES),'multi-block families.')


if __name__=='__main__':main()
