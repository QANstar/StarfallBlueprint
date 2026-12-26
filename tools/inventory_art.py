"""Original inventory sprites. Run last after the individual resource generators."""
from pathlib import Path
import json
from PIL import Image, ImageDraw, ImageEnhance

if __package__:
    from . import inventory_models, inventory_entities
else:
    import inventory_models, inventory_entities

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / 'src/main/resources/assets/starfall_blueprint'
ITEM = ASSETS / 'textures/item'
MODELS = ASSETS / 'models/item'

# Each material has a local outline, reflected shadow, midtone, light and glint.
def ramp(colors):
    return ['#'+s for s in colors.split()]

iron = ramp('242532 596076 929da9 d2d9d7 fffff3')
steel = ramp('161622 333348 525c70 8896a4 d0d9dc')
coal = ramp('12101c 252233 3a3646 5c5666 938e98')
gold = ramp('52253a a95420 ed9821 ffdb52 fffff0')
copper = ramp('472332 893b2f c46944 f19668 ffd4a1')
wood = ramp('361b20 663322 99562b ce8743 f9ca76')
red = ramp('380f26 811736 c32b3b ff5642 ffb885')
cyan = ramp('0b303c 106073 1cafa7 63edda dbfff5')
blue = ramp('121f46 214287 3377c6 63c5fc e4ffff')
violet = ramp('2e174b 612e93 954cce d893ff ffe7ff')
lilac = ramp('2d224a 524384 8979bc c5aff6 fdf7ff')
green = ramp('173430 226044 43a64b 9cde58 eaffab')
paper = ramp('462830 965e40 c89761 f1d99e fffde4')
rose = ramp('40173d 91265c e04d83 ff99ab fff6d1')
mint = ramp('183540 326463 529482 a3d6ae ebffde')
flame = ramp('62182a bc2e13 f96417 ffbd2e fffacc')


def blank():
    return Image.new('RGBA', (16,16))


def line(color,*points):
    draw.line(points,fill=color)


def rect(color,*box):
    draw.rectangle(box,fill=color)


def shape(mat,*points,cut=0,stroke=True):
    # Pixel masks allow concave edges, hard cast shadows and a one-pixel keyline.
    mask=Image.new('1',(16,16))
    pen=ImageDraw.Draw(mask)
    if len(points)==4:
        pen.rounded_rectangle(points,radius=cut,fill=1)
    else:
        pen.polygon(points,fill=1)
    pixels={(x,y) for x in range(16) for y in range(16) if mask.getpixel((x,y))}
    for x,y in pixels:
        if stroke:
            for dx,dy in ((0,1),(0,-1),(1,0),(-1,0)):
                if (x+dx,y+dy) not in pixels:
                    draw.point((x+dx,y+dy),mat[0])
        top=(x,y-1) not in pixels
        left=(x-1,y) not in pixels
        shade=4 if top and left else 3 if top else 1 if (x,y+1) not in pixels or (x+1,y) not in pixels else 3 if left else 2
        draw.point((x,y),mat[shade])


def gem(m,x,y,r):
    shape(m,x,y-r,x+r,y,x,y+r,x-r,y)
    line(m[1],x,y+r,x+r,y)
    line(m[3],x,y-r,x,y)
    rect(m[4],x-1,y-1,x,y-1)


def bolt(m,x,y):
    rect(m[0],x,y,x+1,y+1)
    draw.point((x,y),m[4])


def stamp(m,x,y,rows):
    for dy,row in enumerate(rows.split('/')):
        for dx,c in enumerate(row):
            if c!='.': draw.point((x+dx,y+dy),m[int(c)])


def shards(m,large=False):
    for x,y,r in ([(8,1,3),(3,6,2),(12,7,2)] if large else [(5,2,2),(11,5,2),(4,10,1)]):
        h=5*r-3 if large else 3*r+1
        shape(m,x,y,x+r,y+r+1,x+r,y+h-1,x,y+h,x-r,y+h-2,x-r,y+r+1)
        line(m[1],x+1,y+r+1,x+1,y+h-1)
        line(m[4],x-1,y+r,x-1,y+r+2)
        line(m[3],x,y+r+1,x,y+h-1)


def mineral(k):
    raw={'raw_meteor_phase':cyan,'moon':lilac,'rutile':copper,'borate':green}
    chips={'stable_crystal':cyan,'laminar_crystal':blue,'anima':violet,'directed':gold,'lunar':lilac,'quartz_portion':paper,'carbon_portion':coal}
    dust={'titan':paper,'boron':green}
    if k in raw:
        m=raw[k]
        shape(coal,1,8,4,4,7,4,10,2,14,7,13,11,9,14,4,13)
        shape(m,2,7,5,3,9,2,11,4,8,8,4,9)
        shape(m,9,8,12,5,14,7,13,10,10,11)
        shape(m,3,10,6,9,8,11,6,13,3,12)
        line(m[3],5,5,7,4)
        if k=='moon':
            shape(lilac,4,5,8,1,10,4,7,7)
        if k=='raw_meteor_phase':line(cyan[4],5,5,7,4)
        if k=='rutile':shape(copper,9,7,12,1,14,3,12,8)
        if k=='borate':shape(mint,2,4,6,2,8,5,5,8,2,7)
    elif k in chips:
        m=chips[k]
        if k in ('directed','anima'):
            shape(m,1,8,8,1,14,7,7,14)
            line(m[4],3,8,8,3,11,6)
            line(m[1],5,10,10,5)
            if k=='directed':line(copper[3],7,12,12,7)
        elif k=='lunar':
            for x,y,r in ((5,5,3),(11,8,2),(6,12,2)):gem(lilac,x,y,r)
        elif k=='carbon_portion':
            shape(coal,2,7,7,3,12,4,14,10,9,13,3,12);shape(coal,2,8,6,4,9,6,7,10,3,11)
        else:
            shards(m,k!='quartz_portion')
            if k=='laminar_crystal':line(blue[4],2,10,8,8,13,10);line(blue[1],2,12,8,10,13,12)
            if k=='stable_crystal':gem(cyan,8,9,3)
            if k=='quartz_portion':gem(paper,10,10,3)
    elif k in dust:
        m=dust[k]
        shape(m,1,11,4,8,5,8,7,4,9,4,12,9,14,10,14,12,9,13,3,13)
        for x,y in [(3,10),(6,8),(8,5),(10,9),(8,11),(12,11),(5,12)]:
            stamp(m,x,y,'43/1.')
        for x,y in [(2,6),(11,4),(1,13)]:bolt(m,x,y)
        shape(m,2,7,13,7,11,14,4,14);line(m[4],3,8,12,8)
        line(m[3],5,10,7,13)
    elif k in ('refined','anima_basic','esper_maximizer','creative_construction_core','head'):
        m={'refined':cyan,'anima_basic':lilac,'esper_maximizer':rose,'creative_construction_core':violet,'head':blue}[k]
        if k in ('esper_maximizer','creative_construction_core'):
            shape(gold,2,4,7,1,13,4,13,11,7,14,2,11);shape(steel,3,5,7,3,12,5,12,10,7,12,3,10)
        gem(m,7,7,6 if k in ('refined','anima_basic') else 4)
        if k=='head':shape(steel,2,11,6,7,9,10,5,14)
        stamp(m,6,5,'.4./343/.4.')
        if k=='esper_maximizer':sign(gold,'up')
        elif k=='creative_construction_core':stamp(gold,4,6,'.33..33./3..33..3/3..33..3/.33..33.')
        elif k=='anima_basic':gem(violet,7,7,3)
        elif k=='refined':line(cyan[4],3,7,7,4,11,7,7,10,3,7)
        elif k=='head':line(iron[3],3,11,6,14)
    elif k in ('bio','bio_bucket'):
        m=green
        if k.endswith('_bucket'):
            shape(iron,1,4,3,2,12,2,14,4,12,13,3,13)
            shape(m,2,4,4,3,11,3,13,4,12,6,3,6)
            line(iron[4],3,8,4,11);line(iron[1],11,8,10,12);line(iron[3],5,8,6,12)
        else:
            shape(m,7,1,13,9,11,13,5,14,2,11,3,7);line(m[4],4,9,5,7)
    else:return False
    return True


PLATES={'copper_plate':copper,'iron_plate':iron,'laminar':blue,'conductor':cyan,'wear':copper,'shield_lining':mint,'insulation':coal,'liner':lilac,'isolation_substrate':gold,'load':red,'sensor':rose,'ceramic':paper,'mixed_steel_billet':steel,'ordinary_steel':iron,'laminar_alloy':lilac,'hj_tungsten_ingot':steel,'hj_tungsten_rod':iron,'staff_blank':wood}


def stock(k):
    m=PLATES[k]
    if k.endswith(('rod','blank')):
        shape(m,1,12,12,1,14,3,3,14)
        for i in (4,10):line(gold[3],i,13-i,i+2,15-i)
        if k=='staff_blank':gem(violet,12,3,2)
        if k=='staff_blank':shape(wood,1,12,4,9,6,11,3,14)
        else:shape(iron,10,3,14,1,12,5)
    elif k in ('mixed_steel_billet','ordinary_steel','laminar_alloy','hj_tungsten_ingot'):
        shape(m,1,8,8,3,13,3,14,8,7,13,2,13)
        line(m[1],7,9,7,12);line(m[1],7,9,13,4);line(m[3],2,8,7,8);line(m[4],4,7,9,4)
        if k=='mixed_steel_billet':line(flame[2],3,10,6,10,10,7)
        if k=='ordinary_steel':line(iron[4],3,9,6,9)
        if k=='laminar_alloy':line(lilac[1],2,10,7,10,13,6)
        if k=='hj_tungsten_ingot':line(coal[1],6,5,10,7,10,10)
        if k=='mixed_steel_billet':line(flame[3],6,5,7,7,10,8)
    else:
        for offset in ([2,-1] if k in ('laminar','insulation','liner','ceramic') else [0]):
            y=7+offset
            shape(m,1,y,9,y-5,14,y-2,14,y,6,y+5,1,y+2)
            line(m[1],6,y+3,14,y-2);line(m[3],2,y,6,y+2)
        if k in ('conductor','isolation_substrate','load','sensor','wear','shield_lining'):
            line(steel[0],3,7,6,9,12,5);line(copper[3] if k=='conductor' else gold[3],4,7,6,8,11,5)
            bolt(iron,8,5)
        if k=='shield_lining':shape(mint,3,4,8,5,13,4,12,10,8,14,4,10)
        elif k=='sensor':gem(rose,8,6,4);gem(cyan,8,6,2)
        elif k=='load':line(iron[3],4,5,10,9);line(iron[3],5,9,11,4)
        elif k=='wear':
            for x in (4,7,10):line(steel[0],x,6,x+2,8)
        elif k=='conductor':
            for x in (3,5,7):line(copper[4],x,7,x+3,5)
        elif k=='isolation_substrate':shape(mint,4,6,9,3,12,5,7,8)
        elif k in ('iron_plate','copper_plate'):
            line(m[3],5,7,10,4)
        elif k=='ceramic':line(paper[1],3,5,10,9);line(paper[1],5,9,11,4)
        elif k=='insulation':line(gold[2],4,5,10,8);line(gold[2],6,4,12,7)
        else:line(m[4],3,9,6,11,13,7)


GLYPHS={
 'speed':'3..3../43.43./343343/.34.34/343343/43.43./3..3..',
 'energy_saving':'....33/..3443/.34423/343133/33132./2132../3.....',
 'intake':'3....3/43..34/343343/..44../343343/43..34/3....3',
 'capacity':'..33../344443/3....3/333333/3....3/344443',
 'fluid_capacity':'..3.../..43../.3433./343332/343332/.3322.',
 'efficiency':'.3333./34..33/3.44.3/3.44.3/33..33/.3333.',
 'bulk':'..43../.3443./...... /.43.43/343343/222222'.replace(' ',''),
 'fortune':'..43../.3443./343334/233332/.2332./..22..',
 'auto_smelt':'..3.../..33../.233.2/233332/233432/234432/.2332.',
 'silk_touch':'....34/...343/..3433/.34323/34333./.33.../3.....',
 'resonance_upgrade':'..44../.3..3./3.33.3/3.33.3/.3..3./..44..',
 'power':'...43./..43../.443../344443/..34../.34.../.3....',
 'plus':'..33../..33../344443/344443/..33../..33..',
 'aim':'..33../.3..3./3.44.3/3.44.3/.3..3./..33..',
 'wave':'...... /..4.../..43../.334.4/43.34./....3.'.replace(' ',''),
 'shield':'344443/333323/333223/332223/.3223./..33..',
 'cross':'4....4/34..43/.3443./.3443./34..43/4....4',
 'up':'..44../.4334./43..34/..33../.4334./43..34',
 'star':'..3.../3.43.3/.3443./344443/..43../.3..3.',
 'bars':'....33/....43/..3343/..4343/334343/434343',
 'eye':'....../.3333./34.4.3/3.4.33/.3333./......',
 'grid':'343343/3.33.3/343343/343343/3.33.3/343343',
 'menu':'344443/....../3443../....../344443',
 'fan':'33..33/33..33/..44../..44../33..33/33..33',
 'ring':'.3333./34..33/3....3/3....3/33..33/.3333.',
 'wrench':'....34/...333/..33../.33.../343.../33....',
 'arrow':'..3.../..43../34443./344443/..43../..3...',
 'drop':'..33../..43../.3433./343332/343332/.3322.',
}


def sign(m,key,x=8,y=8):
    rows=GLYPHS[key].split('/')
    stamp(m,x-len(rows[0])//2,y-len(rows)//2,GLYPHS[key])


def battery(m, cells):
    for x in ({1: (5,), 2: (2, 9), 3: (1, 6, 11)})[cells]:
        w = 3 if cells == 3 else 5
        shape(iron,x+1,1,x+w-1,3)
        shape(m,x,3,x+w,13,cut=1)
        line(m[4],x+1,5,x+1,10)
        for y in (4,12):line(steel[1],x,y,x+w,y)


def armor_plate(m, trim):
    shape(m,1,3,7,5,14,3,13,10,8,14,2,10)
    for y in (4,7):
        line(m[0],2,y,7,y+2,13,y)
        line(trim[3],2,y+1,7,y+3,13,y+1)


def optics(m, twin=False):
    shape(steel,2,4,13,11,cut=2)
    if twin:
        for x in (1,9):
            shape(coal,x,5,x+5,12,cut=2)
            shape(m,x+1,6,x+4,10,cut=1)
            line(m[4],x+1,8,x+2,7)
    else:
        shape(iron,3,2,12,13,cut=3)
        shape(m,4,4,11,11,cut=3)
        line(m[4],5,7,7,5)
        line(m[1],7,10,10,8)


def missiles(n):
    shape(steel,1,4,14,12,cut=1)
    for i in range(n):
        x,y=2+i%3*4,5+i//3*4
        shape(coal,x,y,x+3,y+3)
        stamp(red,x+1,y+1,'43/32')


def engine(m, twin=False):
    for x in ((1,9) if twin else (5,)):
        shape(steel,x+1,2,x+4,10)
        shape(iron,x,3,x+5,5)
        line(m[3],x+1,6,x+1,8)
        shape(coal,x+1,9,x+4,9,x+5,11,x,11)
        shape(m,x+1,12,x+4,12,x+2,14)


def board(m, dual=False):
    shape(m,1,3,14,12,cut=1)
    for x in range(3,14,2):line(gold[3],x,12,x,13)
    for y in (5,8,10):line(m[3],2,y,13,y)
    for x in ((3,9) if dual else (4,)):
        shape(coal,x,5,x+(3 if dual else 5),10)
        line(iron[3],x,5,x,8)
    if not dual:
        for y in (5,8):bolt(iron,12,y)


def pack(m, tier):
    shape(steel,4,2,11,13,cut=2)
    for x in (2,11):
        shape(coal,x,4,x+2,12,cut=1)
        line(m[3],x+1,6,x+1,10)
    for y in (5,7,9):line(steel[0],6,y,9,y)
    if tier=='flight':
        for x in (2,11):shape(flame,x,12,x+2,12,x+1,14)
    elif tier=='cloak':
        shape(lilac,5,4,10,9,cut=2)
    else:
        for x in range(('basic','reinforced','elite').index(tier)+1):
            line(m[3],1+x*2,1,1+x*2,3)


def upgrade(k):
    key,_,level=k.rpartition('_')
    if key not in ('bulk','capacity','energy_saving','speed','intake','fluid_capacity','efficiency'):
        return False
    high=level=='2'
    m=gold if high else iron
    if key=='capacity':
        battery(gold,3 if high else 2)
    elif key=='fluid_capacity':
        for x in ((1,9) if high else (4,)):
            w=5 if high else 7
            shape(steel,x,2,x+w,13,cut=1)
            shape(blue,x+1,5,x+w-1,11,stroke=False)
            line(blue[4],x+1,4,x+1,9)
            line(m[3],x,3,x+w,3)
            line(m[2],x,12,x+w,12)
    elif key=='energy_saving':
        board(green,high)
        line(gold[3],2,3,6,3)
    elif key=='bulk':
        for x in ((1,6,11) if high else (2,9)):
            w=3 if high else 5
            shape(steel,x,3,x+w,12)
            rect(coal[0],x+1,5,x+w-1,10)
            shape(flame,x+1,10,x+w//2,7,x+w-1,10,stroke=False)
            line(m[3],x,3,x+w,3)
    elif key=='speed':
        shape(steel,2,2,13,13,cut=4)
        for i in range(4):
            blade=[(7,7),(6,2),(10,3),(10,5)]
            for _ in range(i):blade=[(15-y,x) for x,y in blade]
            shape(cyan if high else iron,*sum(blade,()))
        shape(m,6,6,9,9,cut=1)
    elif key=='intake':
        for x in ((2,9) if high else (5,)):
            for dx in (1,4):shape(gold,x+dx,1,x+dx,5)
            shape(copper,x,5,x+5,10)
            shape(steel,x+1,11,x+4,14)
    elif key=='efficiency':
        shape(steel,3,3,12,12)
        for i in range(4,13,2):
            for j in (1,13):
                line(m[2],i,j,i,j+1)
                line(m[2],j,i,j+1,i)
        shape(m,5,5,10,10)
    if high:stamp(gold,1,1,'404/303/303')
    return True


def hardware(k):
    key=k.removeprefix('blackdog_component_').removeprefix('best_')
    if k.startswith('blackdog_back_'):
        tier=k.split('_')[-1]
        pack(dict(basic=iron,reinforced=cyan,elite=gold,cloak=lilac,flight=blue)[tier],tier)
    elif k.endswith('_watch'):
        shape(coal,5,1,10,14)
        shape(steel,2,4,13,11,cut=2)
        rect(coal[0],4,5,11,10)
        stamp(red if 'armed' in k else cyan,5,5,GLYPHS['aim' if 'armed' in k else 'wave'])
    elif key in ('night','fire_control','nutao_fire_control','cloak'):
        optics(dict(night=green,fire_control=red,nutao_fire_control=gold,cloak=lilac)[key],key in ('night','nutao_fire_control'))
    elif key in ('shield','heavy','nutao_armor','energy_shield'):
        armor_plate(dict(shield=mint,heavy=coal,nutao_armor=iron,energy_shield=blue)[key],gold if key=='nutao_armor' else iron)
    elif key in ('missile','swarm','mech_explosive_launcher'):
        if key=='missile':
            for x in (2,9):
                shape(iron,x,6,x+2,2,x+4,6,x+4,12,x,12)
                line(red[2],x,6,x+4,6)
                shape(steel,x,12,x+4,13)
        else:
            missiles(6)
            if key=='swarm':
                for x in (2,6,10):shape(red,x,2,x+3,3)
    elif key in ('cannon','laser','turret','tianpu_module','zhenyuan_module'):
        m=dict(cannon=iron,laser=red,turret=gold,tianpu_module=cyan,zhenyuan_module=copper)[key]
        if key=='turret':
            shape(steel,3,5,10,10,cut=2)
            shape(iron,8,5,14,7)
            shape(m,2,11,11,13)
        else:
            shape(steel,1,10,10,2,14,6,5,14,1,14)
            shape(m,6,6,11,1,14,4,9,9)
            line(m[4],7,6,11,2)
            if key=='cannon':shape(coal,10,1,14,5,13,6,9,2)
            if key=='zhenyuan_module':shape(iron,7,3,10,1,14,5,12,8)
            if key=='tianpu_module':line(cyan[4],3,12,14,1)
    elif key in ('jump','flight','canglan_mobility','mech_drive'):
        engine(dict(jump=green,flight=blue,canglan_mobility=cyan,mech_drive=flame)[key],key in ('flight','mech_drive'))
    elif key in ('sprint','stride_module','canglan_engineering'):
        m=dict(sprint=red,stride_module=mint,canglan_engineering=blue)[key]
        for x in (1,8):
            shape(iron,x+2,2,x+3,12)
            shape(steel,x+1,1,x+4,3)
            shape(m,x+1,6,x+4,12)
            shape(coal,x,12,x+5,14)
        if key=='canglan_engineering':shape(iron,4,7,11,10)
    elif key in ('breathing','power_cell','s01','canglan_endurance','nutao_sustained'):
        m,n=dict(breathing=(blue,2),power_cell=(green,1),s01=(gold,1),canglan_endurance=(cyan,3),nutao_sustained=(red,3))[key]
        battery(m,n)
        if key=='breathing':line(steel[1],5,1,10,1)
    elif key in ('control_board','esper_retuner','combat_confluence','engineering_confluence','hj_processor','hj_bus','clean_module'):
        board(dict(control_board=green,esper_retuner=lilac,combat_confluence=copper,engineering_confluence=blue,hj_processor=steel,hj_bus=iron,clean_module=mint)[key],key.endswith('confluence'))
    elif key in ('circuit_breaker','auto_smelt','pressure_module','ore_indicator'):
        if key=='circuit_breaker':
            shape(iron,3,2,12,13)
            shape(coal,5,3,10,11)
            shape(red,4,5,11,8)
        elif key=='auto_smelt':
            shape(steel,2,5,13,13,cut=1)
            rect(coal[0],4,7,11,12)
            shape(flame,4,10,7,2,8,7,10,5,11,10,9,12,6,12)
            shape(gold,6,11,8,8,9,11,stroke=False)
        else:
            shape(steel,6,10,9,14)
            shape(iron,2,2,13,12,cut=4)
            shape(paper,4,4,11,10,cut=2)
            line(red[2] if key=='pressure_module' else green[1],7,9,10 if key=='pressure_module' else 5,5)
            bolt(coal,7,8)
    elif key in ('resonance_upgrade','mech_wireless_charger','changchuan_module','hj_weather_array'):
        m=dict(resonance_upgrade=lilac,mech_wireless_charger=cyan,changchuan_module=gold,hj_weather_array=iron)[key]
        shape(steel,6,8,9,12)
        shape(steel,3,12,12,14)
        shape(m,1,3,5,6,10,6,14,3,12,8,9,10,6,10,3,8)
        line(iron[3],7,3,7,8)
        bolt(m,7,2)
        if key=='mech_wireless_charger':line(cyan[3],4,13,10,13)
    elif key=='hj_laser_array':
        for x in (1,6,11):
            shape(iron,x,4,x+3,13)
            shape(red,x,2,x+3,5)
        shape(steel,1,10,14,13)
    elif key in ('mining_module','mech_drill_arm','cutter'):
        m=cyan if key=='cutter' else gold if key=='mech_drill_arm' else iron
        shape(coal,1,10,6,6,10,10,6,14,1,14)
        shape(m,3,6,6,4,11,9,9,12)
        shape(iron,6,4,14,1,11,9)
        for i in (0,3):line(steel[1],8+i,4-i//2,11+i//2,7-i)
        if key=='cutter':shape(cyan,1,11,4,14,1,14)
    elif key=='service_kit':
        shape(steel,5,2,10,5)
        shape(wood,1,5,14,13,cut=2)
        line(wood[0],1,8,14,8)
        for x in (3,11):shape(iron,x,7,x+1,10)
    elif key=='mech_radiator':
        for x in range(2,15,3):shape(iron,x,3,x+1,12)
        for y in (5,10):line(copper[2],1,y,14,y)
    elif key=='mech_generator_core' or key=='mech_heavy_fusion_core':
        m=flame if 'generator' in key else cyan
        shape(steel,3,3,12,12)
        for y in (1,11):shape(iron,2,y,13,y+3)
        for x in (4,7,10):shape(m,x,5,x+1,10)
    elif key.endswith('_drone'):
        m={'attack':red,'healing':green,'defense':blue,'maintenance':gold}[key.split('_')[-2]]
        for x in (1,10):
            shape(steel,x+1,4,x+3,9)
            line(iron[4],x,3,x+4,3)
            shape(m,x,4,x+4,5)
        shape(steel,4,5,11,11,cut=2)
        line(m[3],5,7,10,7)
        if 'attack' in key:
            for x in (5,10):shape(coal,x,10,x+1,14)
        elif 'healing' in key:
            line(green[3],7,5,7,10)
            shape(iron,5,12,10,13)
        elif 'defense' in key:shape(blue,3,10,12,10,8,14)
        else:line(gold[2],4,10,3,13,5,13,5,12)
    else:return False
    return True


def equipment(k):
    tier=k.split('_')[-1]
    part=k.split('_')[-2] if '_armor_' not in k else tier
    m={'basic':steel,'reinforced':iron,'elite':gold}.get(tier,coal)
    a={'cloak':violet,'night':green,'aquatic':cyan,'flight':blue,'laser':rose,'shield':cyan,'jump':green,'heavy':copper,'sprint':gold,'cannon':flame,'turret':gold,'missile':red}.get(tier,red)
    if part=='head':
        shape(m,2,5,5,2,10,2,13,5,13,11,10,13,8,12,5,13,2,11)
        shape(coal,3,6,12,9,cut=1);stamp(a,3,7,'4333..3334/..233332..');shape(m,6,10,9,13,cut=1)
        if tier=='night':gem(green,5,7,2);gem(green,10,7,2)
        if tier=='aquatic':shape(steel,4,10,11,12);line(cyan[3],6,11,9,11)
    elif part=='chest':
        shape(m,1,3,5,2,6,5,9,5,10,2,14,3,14,7,12,8,12,13,3,13,3,8,1,7)
        line(m[1],3,9,7,11,12,9);line(a[3],2,5,7,8,13,5);gem(a,7,8,2)
        if tier=='shield':stamp(cyan,5,6,GLYPHS['shield'])
        if tier=='heavy':shape(copper,3,10,12,12)
    elif part=='legs':
        shape(m,3,2,12,2,13,13,9,13,8,7,7,7,6,13,2,13)
        rect(coal[0],3,4,12,5);shape(a,6,4,9,5)
        for x in (3,10):shape(m,x,8,x+2,10);line(a[3],x,9,x+1,9)
    elif part in ('feet','hands','shoulders'):
        for x in (1,9):
            if part=='feet':shape(m,x+2,4,x+5,4,x+5,12,x,12,x,10,x+2,8)
            if part=='hands':shape(m,x,5,x+4,5,x+4,8,x+5,8,x+4,12,x+1,12,x,10)
            if part=='shoulders':shape(m,x,6,x+2,4,x+5,4,x+5,9,x+1,11,x,10)
            line(a[3],x+1,9,x+4,8);line(m[4],x+2,5,x+4,5)
            if tier in ('turret','missile','laser','cannon'):shape(a,x+2,3,x+3,6)
            if tier=='jump':line(a[3],x+1,14,x+4,14)
    else:raise ValueError(k)


def book(k):
    m={'field_manual':wood,'instruction_manual':red,'construction_plan':blue}[k]
    shape(m,2,5,9,1,14,4,14,10,7,14,2,12)
    line(paper[3],3,11,7,13,13,9);line(paper[4],3,10,7,12,13,8)
    shape(m,2,5,9,1,14,4,14,6,7,11,2,9)
    line(gold[2],4,5,10,2);line(m[1],3,6,7,9,14,5)
    stamp(paper,7,4,'.4./343/.4.');line(red[2],9,11,9,14)
    if k=='construction_plan':
        shape(blue,2,2,13,13);line(cyan[4],4,7,8,4,11,7,11,11,4,11,4,7)
        for x in (1,13):shape(paper,x,1,x+1,14)
    elif k=='instruction_manual':stamp(gold,6,3,'..44../..44../444444/..33../..33..')
    else:stamp(green,6,3,GLYPHS['energy_saving'])


def tool(k):
    if k in ('field_manual','instruction_manual','construction_plan'):book(k)
    elif k in ('sample_pick','blueprint_surveyor','best_cutter','best_diagnostic_tool','rescue_hook','best_mech_melee_weapon','flashfang_dagger','excalibur_pro'):
        shape(wood if k=='sample_pick' else steel,1,13,11,3,12,4,2,14)
        if k=='sample_pick':
            line(wood[4],2,13,6,9)
            shape(iron,4,2,9,2,13,6,13,10,11,7,8,4,4,3,2,4);gem(cyan,10,4,2)
        elif k=='rescue_hook':
            shape(iron,6,4,10,1,13,2,14,6,12,9,9,9,9,7,12,6,11,3,8,5);shape(wood,1,10,5,14,cut=2)
            line(paper[3],2,12,4,10);line(paper[3],3,13,5,11)
        elif k=='best_diagnostic_tool':
            shape(gold,6,2,9,1,8,4,11,6,14,4,13,8,10,9,6,6);bolt(cyan,3,11)
        else:
            m={'blueprint_surveyor':blue,'best_cutter':cyan,'flashfang_dagger':lilac,'excalibur_pro':gold,'best_mech_melee_weapon':red}[k]
            shape(m,4,9,11,2,14,1,13,5,7,11);line(iron[4],6,9,13,2)
            if k!='blueprint_surveyor':shape(gold if k=='excalibur_pro' else steel,3,7,8,12,7,13,2,8);gem(m,5,10,1)
            else:shape(paper,1,14,2,10,5,13)
    elif k in ('work_goggles','best_frame','tool_brace','basic_jig','facet_jig','laminate_jig','direction_jig'):
        if k=='best_frame':
            for x in (2,10):
                shape(steel,x,2,x+3,8);shape(iron,x,10,x+2,14);bolt(cyan,x+1,4)
            shape(steel,5,4,10,10,cut=1);gem(cyan,7,6,2)
        elif k=='work_goggles':
            shape(wood,1,5,14,10,cut=1)
            for x in (2,9):shape(cyan,x,6,x+4,10,cut=1);line(cyan[4],x+1,9,x+3,7)
            line(wood[3],2,4,5,2,10,2,13,4)
        else:
            m={'basic_jig':iron,'facet_jig':violet,'direction_jig':gold,'laminate_jig':blue,'tool_brace':copper,'best_frame':cyan}[k]
            shape(steel,2,3,4,3,4,10,11,10,11,3,13,3,13,13,2,13)
            shape(m,2,3,6,5);shape(m,9,3,13,5);bolt(iron,4,11);bolt(iron,10,11)
            if k=='laminate_jig':
                for y in (6,8):shape(blue,4,y,11,y)
            if k=='facet_jig':gem(m,7,7,3)
            if k=='direction_jig':stamp(gold,5,4,GLYPHS['arrow'])
            if k=='basic_jig':shape(iron,6,9,9,14)
            if k=='tool_brace':shape(copper,4,6,11,8)
    elif k in ('iron_fasteners','steel_fasteners'):
        m=iron if k=='iron_fasteners' else steel
        for x,y in ((1,3),(7,6)):
            shape(m,x,y+6,x+5,y+1,x+6,y+2,x+1,y+7);shape(m,x+3,y,x+6,y+3,x+7,y+2,x+4,y-1)
            line(m[1],x+1,y+4,x+3,y+6)
            line(m[4],x+4,y,x+6,y+2)
        if k=='steel_fasteners':shape(steel,2,1,7,4,cut=1);rect(coal[0],4,2,5,3)
    elif k in ('sample_case','best_service_kit','sealed_box','lined_box','coated_box'):
        m={'sample_case':wood,'best_service_kit':gold,'sealed_box':iron,'lined_box':lilac,'coated_box':mint}[k]
        shape(steel,5,2,10,5,cut=1);shape(m,1,5,14,13,cut=2);line(m[0],1,8,14,8);line(m[3],2,9,13,9)
        if k=='best_service_kit':shape(coal,3,4,12,13,cut=2);sign(gold,'wrench',8,9)
        elif k=='sample_case':
            shape(wood,3,3,12,7,cut=1);shape(gold,6,7,9,9)
            gem(cyan,5,4,2);gem(lilac,10,3,2)
        else:
            shape(steel,6,7,9,10);bolt(gold,7,8)
            if k=='lined_box':shape(lilac,2,3,13,5);line(paper[3],2,5,13,5)
            elif k=='coated_box':line(green[4],3,6,3,12,12,12,12,6)
            else:shape(gold,6,9,9,12);rect(coal[0],7,10,8,11)
    elif k in ('binder','coating','ceramic_sheath','efficient_connector','hj_coil','guide'):
        m=dict(binder=paper,coating=violet,ceramic_sheath=paper,efficient_connector=copper,hj_coil=gold,guide=cyan)[k]
        if k=='hj_coil':
            for x in (1,4,7,10):shape(copper,x,6,x+2,3,x+4,6,x+4,12,x,12)
            line(gold[3],1,7,13,7)
        elif k in ('binder','coating'):
            shape(m,5,4,10,4,10,6,13,9,12,13,3,13,2,9,5,6);shape(wood,5,2,10,4);line(m[4],4,10,6,8);rect(paper[3],6,9,11,11)
            if k=='binder':stamp(wood,7,9,'222/2.2/222')
            else:line(violet[0],6,11,11,9)
        else:
            shape(m,2,5,9,2,13,4,14,10,7,13,3,12);shape(m,1,6,5,4,9,6,9,11,5,13,1,11);shape(coal,3,7,7,10,cut=1)
            line(m[3],10,4,11,10)
            if k=='guide':stamp(gold,5,4,GLYPHS['power'])
            elif k=='efficient_connector':line(green[3],8,4,10,10)
            else:line(paper[4],9,4,11,5,12,9)
    else:return False
    return True


def mecha(k):
    if k.endswith('fusion_fuel'):
        shape(green,4,2,11,13,cut=2)
        shape(steel,3,1,12,3);shape(steel,3,12,12,14)
        line(green[4],5,5,5,10);gem(gold,9,8,2)
    elif k.endswith(('bullet','round')):
        m=gold if 'bullet' in k else red if 'explosive' in k else cyan if 'sniper' in k else green
        shape(m,5,5,7,1,8,1,10,5,10,12,5,12);shape(copper,5,6,10,12);shape(gold,4,12,11,13);line(m[3],5,7,10,7);line(paper[4],6,8,6,11)
        if 'bullet' in k:line(gold[4],6,5,7,2)
        if 'sniper' in k:shape(cyan,6,1,9,1,9,8,6,8)
        if 'explosive' in k:shape(red,3,3,12,9,cut=3);stamp(gold,5,4,GLYPHS['star'])
    elif k.endswith(('laser','sniper','machine_gun')):
        m=red if 'laser' in k else cyan if 'sniper' in k else gold if 'machine' in k else copper
        shape(steel,2,9,12,1,14,3,5,12);shape(iron,2,8,8,4,11,7,5,12);shape(coal,1,11,4,9,6,11,4,14,1,14);line(m[3],4,9,9,5);bolt(m,12,2)
        if 'sniper' in k:
            shape(coal,2,5,7,1,8,2,3,6);bolt(cyan,6,1)
        if 'machine' in k:
            shape(gold,6,11,9,8,11,12,8,14)
            for i in range(3):line(steel[1],9+i,4+i,13+i,1+i)
        if 'laser' in k:
            shape(red,8,4,11,7,6,11,4,8);line(rose[4],8,6,14,0)
    elif k.endswith(('radiator','wheels','reinforced_body','load_armor')):
        if k.endswith('wheels'):
            m=gold
            shape(coal,1,6,5,2,10,2,14,6,14,10,10,14,5,14,1,10);shape(iron,4,5,11,11,cut=2);gem(m,7,8,2)
            for x in (3,6,9,12):line(steel[3],x,3,x+1,4)
        elif k.endswith('radiator'):
            shape(steel,2,3,13,13,cut=2)
            for x in (3,6,9,12):shape(iron,x,4,x,12)
            line((red if 'weapon' in k else cyan)[3],3,10,12,10)
            if 'weapon' in k:shape(red,2,1,13,3)
            else:shape(coal,3,3,12,12,cut=2);sign(cyan,'fan')
        else:
            shape(iron,1,3,7,5,14,3,13,10,8,14,2,10);shape(steel,3,5,7,7,12,5,11,9,8,12,4,9);gem(gold if 'load' in k else cyan,7,8,2)
    else:raise ValueError(k)


def aerospace(k):
    if k=='esper_satellite':
        for x in (1,10):
            shape(blue,x,4,x+4,11)
            line(iron[2],x+2,4,x+2,11)
            line(iron[2],x,8,x+4,8)
        shape(iron,6,2,9,13)
        shape(lilac,6,3,9,5)
    elif k.endswith(('fighter','airframe','solar_wing')):
        m=gold if 'creative' in k else steel if 'airframe' in k else blue
        if k.endswith('wing'):
            for x in (1,6,11):
                for y in (3,8):shape(blue,x,y,x+3,y+4)
            for x in (5,10):line(iron[3],x,4,x,11)
        else:
            shape(iron,1,10,6,6,7,1,8,1,9,6,14,10,14,12,9,10,10,14,5,14,6,10,1,12)
            shape(m,7,5,8,9);line(m[2],2,10,5,8);line(m[2],13,10,10,8);rect(flame[3],7,13,8,14)
            if 'airframe' in k:rect(coal[0],6,6,9,12);rect((0,0,0,0),7,7,8,11)
            if 'creative' in k:gem(gold,7,8,3)
            if k=='hj_fighter':line(cyan[4],7,4,7,7);line(red[2],1,10,1,12)
    elif k.endswith('bomb'):
        shape(iron,4,1,11,1,8,6,7,6);shape(coal,3,5,12,14,cut=4)
        line(red[3],4,8,11,8);line(iron[3],5,10,6,12)
    elif k.endswith('engine'):
        shape(steel,1,4,7,1,13,2,14,8,10,12,1,12)
        shape(iron,1,4,11,14,cut=3);rect(coal[0],2,5,10,13);sign(cyan,'fan',6,9)
    elif k.endswith(('missile','launch_vehicle','thruster')):
        m={'hj_missile':red,'hj_bomb':coal,'hj_launch_vehicle':blue,'hj_engine':cyan,'hj_thruster':gold}[k]
        shape(m,2,13,5,7,10,7,13,13,9,12,6,12);shape(iron,5,5,7,1,8,1,10,5,10,12,5,12)
        shape(m,5,5,10,7);rect(flame[3],6,13,9,14);line(m[1],6,10,9,10)
        if k.endswith('thruster'):shape(steel,3,2,12,5);gem(m,7,7,2);shape(flame,5,11,10,11,8,14)
        if k.endswith('vehicle'):
            for x in (2,11):shape(blue,x,5,x+2,13,cut=1)
        if k=='hj_missile':shape(red,6,4,7,1,8,1,9,4)
    elif k.endswith('terminal'):
        m=gold if 'creative' in k else violet if 'esper' in k else blue
        shape(m,2,1,13,14,cut=1);shape(coal,3,2,12,11);sign(m,'wave' if 'esper' in k else 'resonance_upgrade',8,7);line(m[4],6,13,9,13)
    else:raise ValueError(k)


# Component textures also serve as the katana bench's individual part previews.
KATANA_PARTS = set("life_knot moon_knot impact_grip reach_grip iron_tsuba storm_tsuba gale_saya focus_saya rime_blade ember_blade".split())


def sprite(k, atlas):
    global draw
    entity = inventory_entities.sprite(k, atlas)
    if entity is not None:
        return entity
    if k in KATANA_PARTS:
        return Image.open(ITEM / (k+'.png')).convert('RGBA')
    image=blank()
    draw=ImageDraw.Draw(image)
    if k in PLATES:stock(k)
    elif mineral(k) or upgrade(k) or hardware(k) or tool(k):pass
    elif k.startswith('best_'):mecha(k)
    elif k.startswith('blackdog_'):equipment(k)
    elif k.startswith(('hj_','esper_')):aerospace(k)
    elif k in ('machine_frame','phase_matrix_frame'):
        m = steel if k=='machine_frame' else cyan
        for x in (2,10):shape(m,x,2,x+2,13)
        for y in (2,11):shape(m,1,y,14,y+2)
        for x in (2,11):
            for y in (2,11):bolt(iron,x,y)
        if k=='phase_matrix_frame':gem(lilac,7,7,3)
    else:raise ValueError(k)
    return ImageEnhance.Color(image).enhance(.78)


def icons():
    atlas = Image.open(inventory_entities.ATLAS).convert('RGBA')
    images = {}
    for file in sorted(MODELS.glob('*.json')):
        data = json.loads(file.read_bytes())
        if data.get('parent') not in ('minecraft:item/generated','minecraft:item/handheld'):
            continue
        assert data['textures']['layer0'] == 'starfall_blueprint:item/' + file.stem, file
        images[file.stem] = sprite(file.stem, atlas)
    return images


def preview(images):
    sheet=Image.new('RGB',(20*36,36*((len(images)+19)//20)),'#8b8b8b')
    seen={}
    for i,(key,image) in enumerate(images.items()):
        tile=image.resize((32,32),Image.Resampling.NEAREST)
        sheet.paste(tile,(i%20*36+2,i//20*36+2),tile)
        data=image.tobytes()
        if data in seen:raise ValueError((seen[data],key))
        seen[data]=key
    (ROOT/'build').mkdir(exist_ok=True)
    sheet.resize((sheet.width*2,sheet.height*2),Image.Resampling.NEAREST).save(ROOT/'build/inventory-art.png')


if __name__=='__main__':
    inventory_models.install()
    images=icons()
    preview(images)
    for key, icon in images.items():
        if key not in KATANA_PARTS:
            icon.save(ITEM / (key+'.png'))
    print(f'Checked {len(images)} unique sprites.')
