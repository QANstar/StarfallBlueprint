"""Original 16px inventory sprites. Run last after the individual resource generators."""
from pathlib import Path
import json
from PIL import Image, ImageDraw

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
    raw={'raw_meteor_phase':cyan,'moon':lilac,'rutile':copper,'borate':green,'reclaim_crystal':violet}
    chips={'stable_crystal':cyan,'laminar_crystal':blue,'anima':violet,'directed':gold,'lunar':lilac,'quartz_portion':paper,'carbon_portion':coal,'reclaim_copper':copper}
    dust={'moon_tail':lilac,'borate_tail':mint,'rutile_tail':copper,'wet_tailings':cyan,'titan':paper,'boron':green,'residue':coal,'refine_tail':rose}
    if k in raw:
        m=raw[k]
        shape(coal,1,8,4,4,7,4,10,2,14,7,13,11,9,14,4,13)
        shape(m,2,7,5,3,9,2,11,4,8,8,4,9)
        shape(m,9,8,12,5,14,7,13,10,10,11)
        shape(m,3,10,6,9,8,11,6,13,3,12)
        line(m[4],5,5,7,4); line(m[1],8,5,9,4); line(m[3],10,9,12,7)
        if k=='rutile': line(red[3],5,7,8,4)
        if k=='borate': rect(paper[3],6,5,8,6)
        if k=='moon': gem(lilac,6,5,3)
    elif k in chips:
        shards(chips[k],k in ('stable_crystal','laminar_crystal','anima'))
    elif k in dust:
        m=dust[k]
        shape(m,1,11,4,8,5,8,7,4,9,4,12,9,14,10,14,12,9,13,3,13)
        for x,y in [(3,10),(6,8),(8,5),(10,9),(8,11),(12,11),(5,12)]:
            stamp(m,x,y,'43/1.')
        for x,y in [(2,6),(11,4),(1,13)]:bolt(m,x,y)
    elif k in ('refined','anima_basic','esper_maximizer','creative_construction_core','head'):
        m={'refined':cyan,'anima_basic':lilac,'esper_maximizer':rose,'creative_construction_core':violet,'head':blue}[k]
        if k in ('esper_maximizer','creative_construction_core'):
            shape(gold,2,4,7,1,13,4,13,11,7,14,2,11);shape(steel,3,5,7,3,12,5,12,10,7,12,3,10)
        gem(m,7,7,6 if k in ('refined','anima_basic') else 4)
        if k=='head':shape(steel,2,11,6,7,9,10,5,14)
        stamp(m,6,5,'.4./343/.4.')
    elif k in ('bio','returnwater','warm','wastewater') or k.endswith('_bucket'):
        m={'bio':green,'returnwater':cyan,'warm':flame,'wastewater':violet}[k.split('_')[0]]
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
    elif k in ('mixed_steel_billet','ordinary_steel','laminar_alloy','hj_tungsten_ingot'):
        shape(m,1,8,8,3,13,3,14,8,7,13,2,13)
        line(m[1],7,9,7,12);line(m[1],7,9,13,4);line(m[3],2,8,7,8);line(m[4],4,7,9,4)
        if k=='mixed_steel_billet':line(flame[2],3,10,6,10,10,7)
    else:
        for offset in ([2,-1] if k in ('laminar','insulation','liner','ceramic') else [0]):
            y=7+offset
            shape(m,1,y,9,y-5,14,y-2,14,y,6,y+5,1,y+2)
            line(m[1],6,y+3,14,y-2);line(m[3],2,y,6,y+2);line(m[4],5,y,10,y-3)
        if k in ('conductor','isolation_substrate','load','sensor','wear','shield_lining'):
            line(steel[0],3,7,6,9,12,5);line(copper[3] if k=='conductor' else gold[3],4,7,6,8,11,5)
            bolt(iron,8,5)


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
UPGRADES=dict(zip(list(GLYPHS)[:12],(cyan,green,flame,gold,blue,violet,copper,green,flame,lilac,cyan,gold)))


def module(m,symbol,tier=0,rim=steel):
    for x in (3,6,9,12):line(gold[1],x,12,x,15);line(gold[3],x,13,x,14)
    shape([rim,iron,gold,violet][tier],1,2,14,12,cut=2)
    shape(steel,3,3,12,11,cut=2)
    rect(coal[1],4,4,11,10)
    stamp(m,5,4,GLYPHS[symbol]);bolt(rim,2,3);bolt(rim,12,10)
    for x in range(3,3+3*tier,3):rect(m[0],x,11,x+2,13);rect(m[3],x,11,x+1,12)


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
    elif part=='back':
        shape(m,4,2,11,13,cut=2)
        for x in (2,11):
            shape(steel,x,4,x+2,11,cut=1);line(a[2],x+1,5,x+1,9)
            if tier=='flight':line(flame[3],x+1,12,x+1,14)
        stamp(a,5,5,GLYPHS['eye' if tier=='cloak' else 'up'])
    elif part in ('feet','hands','shoulders'):
        for x in (1,9):
            if part=='feet':shape(m,x+2,4,x+5,4,x+5,12,x,12,x,10,x+2,8)
            if part=='hands':shape(m,x,5,x+4,5,x+4,8,x+5,8,x+4,12,x+1,12,x,10)
            if part=='shoulders':shape(m,x,6,x+2,4,x+5,4,x+5,9,x+1,11,x,10)
            line(a[3],x+1,9,x+4,8);line(m[4],x+2,5,x+4,5)
            if tier in ('turret','missile','laser','cannon'):shape(a,x+2,3,x+3,6)
            if tier=='jump':line(a[3],x+1,14,x+4,14)
    elif 'watch' in k:
        shape(coal,5,1,10,14);shape(steel,2,4,13,11,cut=2);rect(coal[0],4,5,11,10);stamp(red,5,5,GLYPHS['aim' if 'armed' in k else 'wave'])
    elif part=='core':
        m={'basic':steel,'compressed':iron,'reactor':gold}[tier]
        shape(m,2,5,5,2,10,2,13,5,13,10,10,13,5,13,2,10);gem(red,7,7,4);bolt(m,11,4)
    elif part=='component':
        symbol=dict(breathing='drop',cannon='aim',cloak='eye',flight='up',heavy='grid',jump='up',laser='star',missile='arrow',night='eye',shield='shield',sprint='speed',swarm='fan',turret='aim')[tier]
        shape(steel,1,6,5,2,10,2,14,6,14,10,10,13,5,13,1,10)
        shape(coal,4,4,11,11,cut=2);stamp(a,5,5,GLYPHS[symbol]);line(red[3],2,7,2,9);line(red[2],13,7,13,9)
    elif k=='blackdog_fire_control':
        shape(coal,3,6,6,7,4,14,1,13);shape(steel,2,4,13,2,14,6,3,9);line(red[3],4,6,12,4);bolt(red,10,3)
    else:raise ValueError(k)
    if '_armor_' in k:gem(red,7,3,2)


def book(k):
    m={'field_manual':wood,'instruction_manual':red,'construction_plan':blue}[k]
    shape(m,2,5,9,1,14,4,14,10,7,14,2,12)
    line(paper[3],3,11,7,13,13,9);line(paper[4],3,10,7,12,13,8)
    shape(m,2,5,9,1,14,4,14,6,7,11,2,9)
    line(gold[2],4,5,10,2);line(m[1],3,6,7,9,14,5)
    stamp(paper,7,4,'.4./343/.4.');line(red[2],9,11,9,14)
    if k=='construction_plan':line(cyan[3],6,6,9,8,12,6,9,4,6,6)


def tool(k):
    if k in ('field_manual','instruction_manual','construction_plan'):book(k)
    elif k in ('sample_pick','blueprint_surveyor','best_cutter','best_diagnostic_tool','rescue_hook','best_mech_melee_weapon','flashfang_dagger','excalibur_pro'):
        shape(wood if k=='sample_pick' else steel,1,13,11,3,12,4,2,14)
        if k=='sample_pick':
            shape(iron,4,2,9,2,13,6,13,10,11,7,8,4,4,3,2,4);gem(cyan,10,4,2)
        elif k=='rescue_hook':
            shape(iron,6,4,10,1,13,2,14,6,12,9,9,9,9,7,12,6,11,3,8,5);shape(wood,1,10,5,14,cut=2)
        elif k=='best_diagnostic_tool':
            shape(gold,6,2,9,1,8,4,11,6,14,4,13,8,10,9,6,6);bolt(cyan,3,11)
        else:
            m={'blueprint_surveyor':blue,'best_cutter':cyan,'flashfang_dagger':lilac,'excalibur_pro':gold,'best_mech_melee_weapon':red}[k]
            shape(m,4,9,11,2,14,1,13,5,7,11);line(iron[4],6,9,13,2)
            if k!='blueprint_surveyor':shape(gold if k=='excalibur_pro' else steel,3,7,8,12,7,13,2,8);gem(m,5,10,1)
            else:shape(paper,1,14,2,10,5,13)
    elif k in ('work_goggles','best_frame','tool_brace','basic_jig','facet_jig','laminate_jig','direction_jig'):
        if k=='work_goggles':
            shape(wood,1,5,14,10,cut=1)
            for x in (2,9):shape(cyan,x,6,x+4,10,cut=1);line(cyan[4],x+1,9,x+3,7)
        else:
            m={'basic_jig':iron,'facet_jig':violet,'direction_jig':gold,'laminate_jig':blue,'tool_brace':copper,'best_frame':cyan}[k]
            shape(steel,2,3,4,3,4,10,11,10,11,3,13,3,13,13,2,13)
            shape(m,2,3,6,5);shape(m,9,3,13,5);bolt(iron,4,11);bolt(iron,10,11)
            if k=='laminate_jig':line(iron[3],4,8,11,8)
            if k=='facet_jig':gem(m,7,7,2)
    elif k in ('iron_fasteners','steel_fasteners'):
        m=iron if k=='iron_fasteners' else steel
        for x,y in ((1,3),(7,6)):
            shape(m,x,y+6,x+5,y+1,x+6,y+2,x+1,y+7);shape(m,x+3,y,x+6,y+3,x+7,y+2,x+4,y-1)
            line(m[1],x+1,y+4,x+3,y+6)
    elif k in ('sample_case','best_service_kit','best_mech_medical_supply','sealed_box','lined_box','coated_box','best_workbench'):
        m={'sample_case':wood,'best_service_kit':gold,'best_mech_medical_supply':iron,'sealed_box':iron,'lined_box':lilac,'coated_box':mint,'best_workbench':steel}[k]
        shape(steel,5,2,10,5,cut=1);shape(m,1,5,14,13,cut=2);line(m[0],1,8,14,8);line(m[3],2,9,13,9)
        if k=='best_mech_medical_supply':stamp(red,5,6,GLYPHS['plus'])
        elif k=='sample_case':shape(wood,3,3,12,7,cut=1);shape(gold,6,7,9,9)
        elif k=='best_workbench':shape(wood,1,3,14,5);stamp(cyan,5,6,GLYPHS['wrench'])
        else:shape(steel,6,7,9,10);bolt(gold,7,8)
    elif k in ('binder','coating','ceramic_sheath','efficient_connector','hj_coil','guide'):
        m=dict(binder=paper,coating=violet,ceramic_sheath=paper,efficient_connector=copper,hj_coil=gold,guide=cyan)[k]
        if k in ('binder','coating'):
            shape(m,5,4,10,4,10,6,13,9,12,13,3,13,2,9,5,6);shape(wood,5,2,10,4);line(m[4],4,10,6,8);rect(paper[3],6,9,11,11)
        else:
            shape(m,2,5,9,2,13,4,14,10,7,13,3,12);shape(m,1,6,5,4,9,6,9,11,5,13,1,11);shape(coal,3,7,7,10,cut=1)
            line(m[3],10,4,11,10)
    elif k.startswith('froststring_bow'):
        n=int(k[-1]) if k[-1].isdigit() else 0
        line(iron[3],1,4,6-n,9+n,11,14);shape(blue,1,3,7,1,12,3,14,8,12,14,12,8,9,4,6,3);gem(cyan,11,4,2)
        if n:line(wood[3],6-n,9+n,13-n,2+n);bolt(iron,13-n,2+n)
    elif k=='furnace_warden_spawn_egg':
        shape(coal,2,8,5,2,9,1,13,7,13,11,10,14,5,14,2,11)
        for x,y in [(6,3),(4,7),(9,6),(7,11),(11,10)]:stamp(flame,x,y,'32/21')
    else:return False
    return True


def mecha(k):
    if k.removesuffix('_loaded') in ('best_mech','best_universal_mech','best_combat_mech'):
        m=gold if 'combat' in k else cyan if 'universal' in k else blue
        for x in (2,10):
            shape(steel,x,6,x+3,13);shape(iron,x-1,4,x+4,7,cut=1);line(m[2],x,6,x+3,6)
            shape(steel,x,12,x+3,14)
        shape(iron,4,5,11,10,cut=1);shape(steel,5,1,10,5,cut=1);line(m[3],6,4,9,4);gem(m,7,8,2)
        if k.endswith('loaded'):shape(coal,9,9,14,14);stamp(green,10,10,'....4/4..43/.443./..3..')
    elif k.endswith('drone'):
        m={'attack':red,'healing':green,'defense':blue,'maintenance':gold}[k.split('_')[-2]]
        for x in (1,10):
            shape(steel,x,5,x+4,7);line(m[3],x,4,x+4,4);line(iron[2],x+1,9,x+3,9)
        shape(iron,4,5,11,10,cut=2);shape(steel,6,10,9,12);line(m[2],5,8,10,8);line(m[4],6,7,8,7)
    elif k.endswith('_arm'):
        m=gold if 'heavy' in k else cyan
        shape(steel,1,11,5,7,9,11,6,14,1,14);bolt(iron,3,11)
        if 'drill' in k:
            shape(iron,4,5,14,1,11,10);line(steel[1],8,4,12,8);line(steel[1],11,3,13,5)
        else:shape(steel,4,5,9,2,14,3,10,5,9,8,14,8,10,11)
        shape(m,3,6,5,4,11,10,9,12)
    elif k.endswith(('bullet','round','fusion_fuel')):
        m=gold if 'bullet' in k else red if 'explosive' in k else cyan if 'sniper' in k else green
        shape(m,5,5,7,1,8,1,10,5,10,12,5,12);shape(copper,5,6,10,12);shape(gold,4,12,11,13);line(m[3],5,7,10,7);line(paper[4],6,8,6,11)
    elif k.endswith(('laser','sniper','machine_gun','launcher')):
        m=red if 'laser' in k else cyan if 'sniper' in k else gold if 'machine' in k else copper
        shape(steel,2,9,12,1,14,3,5,12);shape(iron,2,8,8,4,11,7,5,12);shape(coal,1,11,4,9,6,11,4,14,1,14);line(m[3],4,9,9,5);bolt(m,12,2)
    elif k.endswith(('radiator','wheels','drive','charger','reinforced_body','load_armor')):
        if k.endswith(('wheels','drive','charger')):
            m=gold if 'wheels' in k else cyan if 'charger' in k else red
            shape(coal,1,6,5,2,10,2,14,6,14,10,10,14,5,14,1,10);shape(iron,4,5,11,11,cut=2);gem(m,7,8,2)
        elif k.endswith('radiator'):
            shape(steel,2,3,13,13,cut=2)
            for x in (3,6,9,12):shape(iron,x,4,x,12)
            line((red if 'weapon' in k else cyan)[3],3,10,12,10)
        else:
            shape(iron,1,3,7,5,14,3,13,10,8,14,2,10);shape(steel,3,5,7,7,12,5,11,9,8,12,4,9);gem(gold if 'load' in k else cyan,7,8,2)
    elif k.endswith('core'):
        m=flame if 'heavy' in k else cyan
        shape(steel,3,2,12,13,cut=2);shape(iron,2,2,13,4);shape(iron,2,11,13,13);gem(m,7,7,3)
    else:
        key=k.removeprefix('best_')
        symbols={'canglan_endurance':'power','canglan_engineering':'wrench','canglan_mobility':'speed','changchuan_module':'wave','combat_confluence':'cross','engineering_confluence':'grid','fire_control':'aim','mech_friendly_repair_module':'plus','mech_repair_module':'wrench','nutao_armor':'shield','nutao_fire_control':'aim','nutao_sustained':'bars','stride_module':'up','tianpu_module':'star','zhenyuan_module':'ring'}
        m=gold if key.startswith(('combat','nutao')) else green if 'repair' in key else blue if 'canglan' in key else cyan
        module(m,symbols[key],rim=iron)


def aerospace(k):
    if k.startswith('hj_sat_') or k=='esper_satellite':
        m=violet if 'esper' in k else dict(weather=green,charge=gold,laser=red,kinetic=blue)[k.split('_')[2]]
        for x in (1,10):
            shape(blue,x,4,x+4,11);line(iron[2],x+2,4,x+2,11);line(iron[2],x,8,x+4,8)
        shape(iron,6,3,9,12);gem(m,7,7,2);line(steel[0],8,1,8,3)
        if k.endswith('upgrade'):gem(gold,12,3,2)
    elif k.endswith(('fighter','airframe','solar_wing')):
        m=gold if 'creative' in k else steel if 'airframe' in k else blue
        if k.endswith('wing'):
            for x in (1,6,11):
                for y in (3,8):shape(blue,x,y,x+3,y+4)
        else:
            shape(iron,1,10,6,6,7,1,8,1,9,6,14,10,14,12,9,10,10,14,5,14,6,10,1,12)
            shape(m,7,5,8,9);line(m[2],2,10,5,8);line(m[2],13,10,10,8);rect(flame[3],7,13,8,14)
    elif k.endswith(('missile','bomb','launch_vehicle','engine','thruster')):
        m={'hj_missile':red,'hj_bomb':coal,'hj_launch_vehicle':blue,'hj_engine':cyan,'hj_thruster':gold}[k]
        shape(m,2,13,5,7,10,7,13,13,9,12,6,12);shape(iron,5,5,7,1,8,1,10,5,10,12,5,12)
        shape(m,5,5,10,7);rect(flame[3],6,13,9,14);line(m[1],6,10,9,10)
        if k.endswith(('engine','thruster')):shape(steel,3,2,12,5);gem(m,7,7,2)
    elif k.endswith('terminal'):
        m=gold if 'creative' in k else violet if 'esper' in k else blue
        shape(iron,3,1,12,14,cut=1);shape(coal,4,3,11,11);stamp(m,5,4,GLYPHS['wave']);line(m[3],6,13,9,13)
    else:module(*{'hj_processor':(blue,'grid'),'hj_bus':(gold,'arrow'),'hj_weather_array':(blue,'drop'),'hj_laser_array':(red,'star')}[k])


CIRCUITS={'s01':(gold,'power'),'clean_module':(mint,'star'),'pressure_module':(red,'wave'),'control_board':(green,'grid'),'ore_indicator':(cyan,'bars'),'circuit_breaker':(red,'cross'),'esper_retuner':(violet,'wave')}
PANELS={
 'auto_blast_furnace':(red,'auto_smelt'),'auto_furnace':(flame,'auto_smelt'),'auto_smoker':(copper,'auto_smelt'),'auto_smith':(iron,'wrench'),'auto_stonecutter':(iron,'fan'),'auto_brewer':(violet,'drop'),'autocrafter':(gold,'grid'),
 'g01':(gold,'power'),'g02':(blue,'power'),'g03':(green,'power'),'g04':(red,'power'),'g05':(violet,'power'),'g06':(flame,'wave'),'g07':(flame,'bars'),
 's02':(cyan,'capacity'),'crusher':(iron,'speed'),'quarry':(cyan,'fortune'),'refiner':(violet,'fortune'),'bio_processor':(green,'drop'),'plant_cultivator':(green,'energy_saving'),'phase_extractor':(cyan,'star'),'dew':(mint,'drop'),'recycler':(green,'fan'),'press':(iron,'bulk'),'pump':(blue,'up'),'terminal':(green,'menu'),'supply_terminal':(gold,'menu'),'supply_crate':(gold,'plus'),'alloy_furnace':(gold,'auto_smelt'),'preparation_bench':(cyan,'grid'),
 'pipe':(blue,'ring'),'item_duct':(gold,'ring'),'cable':(copper,'ring'),'energy_junction':(gold,'cross'),'item_router':(gold,'fan'),'item_extractor':(gold,'arrow'),'fluid_valve':(blue,'cross'),'damper':(cyan,'wave'),'busjoint':(copper,'cross'),'water_tank':(blue,'drop'),'rain_collector':(blue,'bulk'),
 'fusion_window':(cyan,'ring'),'fusion_core':(cyan,'power'),'fusion_casing':(iron,'shield'),'fusion_port':(green,'cross'),'fusion_coil':(copper,'ring'),'fusion_control':(cyan,'menu'),
 'lc_armor_assembler':(red,'shield'),'lc_armor_charger':(red,'power'),'lc_parts_fabricator':(red,'grid'),'lc_research_station':(red,'menu'),'lc_alloy_forge':(red,'auto_smelt'),
 'esper_awakener':(violet,'star'),'esper_compute_unit':(violet,'grid'),'esper_launcher':(violet,'up'),'hj_assembler':(blue,'grid'),'hj_console':(blue,'menu'),'hj_launchpad':(blue,'up'),'hj_relay':(blue,'bars'),'hj_cluster_missile':(blue,'aim'),'blueprint_builder':(blue,'wrench'),'mech_maintenance_platform':(gold,'wrench'),
 'phase_matrix_frame':(iron,'grid'),'phase_matrix_meteor':(cyan,'aim'),'phase_matrix_rutile':(copper,'aim'),'phase_matrix_borate':(green,'aim')}


def cube(m):
    shape(m,1,4,7,1,14,4,14,11,8,14,1,11)
    draw.polygon((1,4,7,1,14,4,8,7),fill=m[3]);draw.polygon((9,7,14,5,14,11,9,13),fill=m[1]);line(m[4],1,4,8,7,14,4)
    line(m[3],1,5,1,10);line(m[1],2,11,8,14)


def block(k):
    if k=='boroglass':
        cube(mint);draw.polygon((2,6,7,8,7,12,2,10),fill=(0,0,0,0));line(mint[4],3,9,5,7);return
    if k=='machine_frame':
        cube(iron);draw.polygon((2,6,6,8,6,11,2,10),fill=(0,0,0,0));draw.polygon((10,8,13,6,13,10,10,11),fill=(0,0,0,0));line(steel[1],4,4,7,3,11,4,8,5,4,4);return
    if k.startswith('resonance_base_') or k.endswith('_ore') or 'ore_meteor' in k:
        name=k.removeprefix('resonance_base_');deep=name.startswith('deepslate');name=name.removeprefix('deepslate_').removesuffix('_ore')
        rocks={'stone':iron,'deepslate':coal,'granite':copper,'diorite':paper,'andesite':steel,'calcite':paper,'tuff':mint,'basalt':coal,'blackstone':coal,'end_stone':paper,'netherrack':red,'obsidian':violet,'ancient_debris':wood,'gilded_blackstone':coal,'nether_quartz':red,'nether_gold':red,'glowstone':gold,'amethyst_cluster':violet}
        ore={'coal':coal,'iron':paper,'copper':copper,'diamond':cyan,'lapis':blue,'redstone':red,'emerald':green,'gold':gold,'nether_gold':gold,'nether_quartz':paper,'gilded_blackstone':gold,'ore_meteor_phase':cyan,'rutile':copper,'borate':green,'hj_tungsten':steel}
        m=rocks.get(name,coal if deep else steel);a=ore.get(name,m);cube(m)
        for x,y in [(3,6),(5,9),(10,9),(12,6),(7,3)]:stamp(a,x,y,'43/21')
        if name=='copper':line(mint[2],3,7,4,7)
        if name=='coal':rect(coal[0],3,6,5,8);rect(coal[0],11,7,13,8)
        if name=='blackstone':line(lilac[1],2,5,7,7,13,5);line(coal[0],3,8,6,9)
        if name=='deepslate':line(steel[3],2,7,7,9,13,6);line(coal[0],3,5,7,6)
        if name=='end_stone':stamp(gold,4,3,'3323/2233');line(gold[3],3,7,6,8)
        if name=='borate':gem(mint,5,6,2);line(paper[3],9,4,11,5)
        if name=='gilded_blackstone':line(gold[3],2,7,6,9,8,7,12,6)
        if name=='amethyst_cluster':gem(lilac,8,4,3)
        if name=='ancient_debris':line(paper[2],3,4,7,2,11,4,7,5,6,4)
        if name in ('basalt','calcite','tuff','andesite'):line(m[1],2,8,5,8,6,11)
        if name=='obsidian':rect(coal[1],3,6,6,9)
        if k.startswith('resonance_base_'):
            line(coal[0],1,9,8,12,14,9);line(steel[3],1,10,8,13,14,10);gem(cyan if name!='ore_meteor_phase' else violet,8,11,1)
        return
    a,symbol=PANELS[k]
    m=coal if k.startswith('lc_') else blue if k.startswith('hj_') else lilac if k.startswith('esper_') else wood if k in ('supply_crate','preparation_bench','auto_smoker') else steel
    if k in ('pipe','cable','item_duct','busjoint','damper','item_router','item_extractor','fluid_valve','energy_junction'):
        shape(steel,1,8,10,2,14,4,14,8,6,14,1,12);line(a[3],4,8,11,3);shape(iron,1,7,7,13,cut=1);shape(a,2,8,6,12,cut=1)
        if symbol=='ring':rect(coal[0],3,9,5,11)
        else:stamp(a,2,7,GLYPHS[symbol])
        return
    shape(m,1,4,6,1,14,3,14,11,10,14,1,13);draw.polygon((1,4,6,1,14,3,10,5),fill=m[3]);line(m[4],1,4,10,5,14,3)
    draw.polygon((11,6,14,4,14,11,11,13),fill=m[1]);line(m[0],11,6,11,13)
    line(m[1],5,3,9,3);line(m[3],12,8,13,7);line(m[3],12,10,13,9)
    rect(coal[0],2,6,9,12);stamp(a,3,6,GLYPHS[symbol]);line(a[2],3,13,5,13);bolt(m,9,12)
    if k.startswith('g0'):
        for x in range(int(k[-1])):line(a[3],4+x,3,4+x,3)
    if k=='plant_cultivator':
        line(wood[2],2,12,9,12);stamp(green,2,5,'.....343/....3432/33..321./24323.../.1233.../...2..../...2....')
    if k in ('water_tank','rain_collector','bio_processor'):
        rect(a[2],2,10,9,12);line(a[3],3,10,8,10);line(iron[4],3,7,3,9)
    if k in ('crusher','press','auto_stonecutter'):
        for x in (2,5,8):stamp(iron,x,6,'43/21/1.')
        line(iron[2],2,12,8,12)
    if k.endswith('furnace') or k=='auto_smoker':
        for x in (3,6,9):line(m[2],x,3,x+2,2)
        line(iron[2],2,7,9,7);line(flame[2],3,12,8,12)
    if k in ('fusion_coil','fusion_casing','fusion_window','fusion_port'):
        for y in (6,11):line(a[2],2,y,9,y,14,y-2)
    if k=='quarry':
        shape(gold,2,2,4,6);shape(gold,9,3,11,7);line(coal[0],3,4,9,5)


def sprite(k):
    global draw
    image=blank();draw=ImageDraw.Draw(image)
    family,_,level=k.rpartition('_')
    if k in PANELS or k in ('boroglass','machine_frame') or k.startswith('resonance_base_') or k.endswith('_ore') or 'ore_meteor' in k:block(k)
    elif k in PLATES:stock(k)
    elif mineral(k) or tool(k):pass
    elif k=='power':stamp(gold,5,5,GLYPHS['power']);shape(gold,3,8,10,1,9,6,13,6,5,14,6,9)
    elif k in UPGRADES:module(UPGRADES[k],k)
    elif family in UPGRADES:module(UPGRADES[family],family,int(level))
    elif k in CIRCUITS:module(*CIRCUITS[k])
    elif k.startswith('best_'):mecha(k)
    elif k.startswith('blackdog_'):equipment(k)
    elif k.startswith(('hj_','esper_')):aerospace(k)
    elif k=='white_devil_trial':
        shape(lilac,1,2,6,5,9,5,14,2,12,11,8,14,3,11);shape(iron,4,4,11,10,cut=1);gem(violet,7,8,3)
    else:raise ValueError(k)
    return image


def icons():
    names={f.stem for f in MODELS.glob('*.json')}-{'blackdog_fire_control_held','froststring_bow_geometry'}
    return {k:sprite(k) for k in sorted(names|{'bio','returnwater','warm','wastewater','power'})}


def preview(images):
    sheet=Image.new('RGB',(20*18,18*((len(images)+19)//20)),'#8b8b8b')
    seen={}
    for i,(key,image) in enumerate(images.items()):
        sheet.paste(image,(i%20*18+1,i//20*18+1),image)
        data=image.tobytes()
        if data in seen:raise ValueError((seen[data],key))
        seen[data]=key
    (ROOT/'build').mkdir(exist_ok=True)
    sheet.resize((sheet.width*3,sheet.height*3),Image.Resampling.NEAREST).save(ROOT/'build/inventory-art.png')


def save_json(path, data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,indent=2,ensure_ascii=False)+'\n',encoding='utf8',newline='\n')


def install(images):
    # A baked face works even where a nested generated model would not be extruded.
    template='starfall_blueprint:inventory/face'
    save_json(MODELS.parent/'inventory/face.json',{
        'gui_light':'front','textures':{'particle':'#layer0'},
        'elements':[{'from':[0,0,8],'to':[16,16,8], 'faces':{
            'south':{'uv':[0,0,16,16],'texture':'#layer0'},
            'north':{'uv':[16,0,0,16],'texture':'#layer0'}}}]})
    for key,image in images.items():
        image.save(ITEM/f'{key}.png')
        file=MODELS/f'{key}.json'
        if not file.exists():continue
        model=json.loads(file.read_bytes())
        texture={'layer0':'starfall_blueprint:item/'+key}
        if key=='furnace_warden_spawn_egg':
            # Use the untinted inventory face to avoid multiplying the painted egg by its mob tint.
            model={'parent':'minecraft:item/template_spawn_egg'}
        if key in ('instruction_manual','esper_terminal'):
            save_json(file,{'parent':'minecraft:item/generated','textures':texture})
            continue
        if model.get('parent') in ('minecraft:item/generated','minecraft:item/handheld'):
            assert model['textures']==texture,key
            continue
        base=model.get('base',model).copy()
        overrides=base.pop('overrides',model.get('overrides'))
        # Upgrade geometry inherits the unwrapped satellite and overrides its trim.
        if key.startswith('hj_sat_') and key.endswith('_upgrade'):
            base['parent']='starfall_blueprint:inventory/'+key.removesuffix('_upgrade')
        elif key in ('hj_sat_charge','hj_sat_kinetic','hj_sat_laser'):
            if 'elements' in base:save_json(MODELS.parent/f'inventory/{key}.json',base)
            base={'parent':'starfall_blueprint:inventory/'+key}
        wrapper={'loader':'neoforge:separate_transforms','gui_light':'front','base':base,
                 'perspectives':{'gui':{'parent':template,'textures':texture}}}
        if overrides:wrapper['overrides']=overrides
        save_json(file,wrapper)


if __name__=='__main__':
    images=icons()
    preview(images)
    install(images)
    print(f'Generated {len(images)} unique sprites.')
