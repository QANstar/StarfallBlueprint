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
        if k=='moon':
            gem(lilac,6,5,3);stamp(lilac,4,3,'.44../44.../44.../.4444/..33.')
        if k=='raw_meteor_phase':gem(cyan,7,4,3)
        if k=='reclaim_crystal':line(coal[0],7,3,6,5,8,6,6,9)
        if k=='rutile':shape(copper,9,7,12,1,14,3,12,8)
        if k=='borate':shape(mint,2,4,6,2,8,5,5,8,2,7)
    elif k in chips:
        m=chips[k]
        if k in ('directed','anima'):
            shape(m,1,8,8,1,14,7,7,14)
            shape(coal,3,8,8,3,12,7,7,12)
            sign(m,'arrow' if k=='directed' else 'star')
        elif k=='reclaim_copper':
            for x,y in ((1,7),(6,10),(8,3)):shape(copper,x,y,x+4,y-2,x+5,y,x+1,y+3)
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
        if k in ('wet_tailings','rutile_tail'):
            shape(blue,3,1,5,5,4,7,2,7,1,5);line(cyan[4],2,5,3,4)
        elif k in ('titan','boron'):
            shape(m,2,7,13,7,11,14,4,14);line(m[4],3,8,12,8)
            if k=='boron':stamp(green,5,9,'00000/0...0/00000')
        elif k=='moon_tail':gem(lilac,4,6,3)
        elif k=='borate_tail':shape(mint,2,5,6,8);shape(mint,9,6,12,9)
        elif k=='residue':shape(coal,3,8,5,2,7,6,12,3,10,10)
        else:stamp(m,6,6,'4...4/.4.4./..4../.3.3./3...3')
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
    elif k in ('bio','returnwater','warm','wastewater') or k.endswith('_bucket'):
        m={'bio':green,'returnwater':cyan,'warm':flame,'wastewater':violet}[k.split('_')[0]]
        if k.endswith('_bucket'):
            shape(iron,1,4,3,2,12,2,14,4,12,13,3,13)
            shape(m,2,4,4,3,11,3,13,4,12,6,3,6)
            line(iron[4],3,8,4,11);line(iron[1],11,8,10,12);line(iron[3],5,8,6,12)
        else:
            shape(m,7,1,13,9,11,13,5,14,2,11,3,7);line(m[4],4,9,5,7)
        if k.endswith('_bucket'):rect(coal[0],5,7,10,12)
        stamp(m,5,7,{'bio':'....44/..4443/.4443./44.3../433.../3.....',
                     'warm':'.4..4./4..4../.4..4./..3..3/.3..3./3..3..',
                     'returnwater':'..4.../.4444./444..4/.4...4/....3./.333..',
                     'wastewater':'4....4/.4..4./..44../..33../.3..3./3....3'}[k.split('_')[0]])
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
        if k=='laminar_alloy':line(lilac[0],2,10,7,10,13,6)
        if k=='hj_tungsten_ingot':line(coal[1],6,5,10,7,10,10)
        if k=='mixed_steel_billet':line(flame[3],6,5,7,7,10,8)
    else:
        for offset in ([2,-1] if k in ('laminar','insulation','liner','ceramic') else [0]):
            y=7+offset
            shape(m,1,y,9,y-5,14,y-2,14,y,6,y+5,1,y+2)
            line(m[1],6,y+3,14,y-2);line(m[3],2,y,6,y+2);line(m[4],5,y,10,y-3)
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
            for x,y in ((3,7),(6,9),(11,5),(8,4)):bolt(m,x,y)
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
UPGRADES=dict(zip(list(GLYPHS)[:12],(cyan,green,flame,gold,blue,violet,copper,green,flame,lilac,cyan,gold)))


SIGNS = {
    'drill':'#########/.######../.#######./..####.../..#####../...##..../...###.../....#....',
    'cloak':'.......##/..####.#./.#...##../#...##..#/..###..#./.##.###../##.......',
    'swarm':'....#..../...###.../.#.###.#./###.#.###/###...###/.#.....#./.#.....#.',
    'eye':'..#####../.##...##./##..#..##/#..###..#/##..#..##/.##...##./..#####..',
    'star':'....#..../.#..#..#./..#####../...###.../#########/...###.../..#####../.#..#..#./....#....',
    'hammer':'..####.../.######../########./##..###../...##..../..##...../.##....../##.......',
    'press':'#########/...###.../...###.../.#######./.#######./........./..#####../#########',
    'saw':'...##..../.######../##.###.##/###...###/###.#.###/###...###/.#######./..#.##...',
    'screen':'#########/#.......#/#.#.....#/#..#....#/#.#.###.#/#.......#/#########/....#..../..#####..',
    'coil':'..#####../.##...##./##..#..##/#..###..#/#..###..#/#..#....#/##..#####/.##....../..######.',
    'mist':'..#...#../.#...#.../..#...#../...#...#./........./#########/.#######./..#####..',
    'recycle':'...##..../..####.#./.#..####./#....###./........./.##....#./####..#../.#.####../....##...',
    'speed':'#...#.../##..##../.##..##./..##..##/.##..##./##..##../#...#...',
    'energy_saving':'.....###/...#####/.#####.#/####..##/##..###./#.####../.##...../#.......',
    'intake':'#......#/##....##/.##..##./..####../...##.../..####../.##..##./##....##/#......#',
    'capacity':'..####../########/#......#/#.####.#/#......#/#.####.#/#......#/########',
    'efficiency':'..####../.#....#./#.....##/#....###/#...##.#/#..##..#/.##..##.',
    'bulk':'.##..##./####.###/......../.##..##./####.###/......../########',
    'fortune':'.#######./##.#.#.##/#########/.##.#.##./..#####../...###.../....#....',
    'auto_smelt':'....#..../...##..../...###..#/.######.#/####.####/###...###/##.....##/.##...##./..#####..',
    'silk_touch':'.....###/....####/...###.#/..###.##/.###.##./.##.##../.#.#..../#.......',
    'resonance_upgrade':'..#...#../.#.....#./#..#.#..#/#.#...#.#/#.#.#.#.#/#.#...#.#/#..#.#..#/.#.....#./..#...#..',
    'power':'....###/...###./..###../.###.../#######/...###./..###../.###.../.##....',
    'drop':'...#.../...#.../..###../.#####./##.####/#.#####/#######/.#####./..###..',
    'wrench':'.....##../....###../....###.#/....#####/...#####./..###..../.###...../###....../##.......',
    'shield':'....#..../.#######./###...###/##.....##/##.....##/.##...##./..##.##../...###.../....#....',
    'aim':'....#..../..#####../.#..#..#./.#.....#./###.#.###/.#.....#./.#..#..#./..#####../....#....',
    'book':'###...###/####.####/#..###..#/#..###..#/#..###..#/#..###..#/####.####/...###...',
    'anvil':'.....###./#########/#########/.######../...###.../...###.../..#####../.#######.',
    'flask':'..#####../...#.#.../...#.#.../..##.##../.##...##./##.....##/#########/#########/.#######.',
    'cloud':'...###.../..#####../.#######./#########/.#######./........./.#..#..#./#..#..#..',
    'rocket':'...#.../..###../..###../..#.#../..###../.#####./##.#.##/#..#..#',
    'wing':'###...###/####.####/.###.###./..##.##../...#.#...',
    'fan':'...###.../...###.../....#..../##..#..../#########/....#..##/....#..../...###.../...###...',
    'plus':'...###.../...###.../...###.../#########/#########/#########/...###.../...###.../...###...',
    'grid':'##.##.##/##.##.##/......../##.##.##/##.##.##/......../##.##.##/##.##.##',
    'up':'....#..../...###.../..#####../.###.###./.##.#.##./...###.../..#####../.###.###./.##...##.',
    'wave':'...#...../...##..../..###..../..#.#..#./###.##.##/.....###./.....##../......#..',
}
SIGNS['fluid_capacity']=SIGNS['drop']


def sign(m,key,x=8,y=8):
    rows=SIGNS.get(key,GLYPHS.get(key)).split('/')
    for j,row in enumerate(rows):
        for i,c in enumerate(row):
            if c!='.':
                shade=(4 if j<2 else 3 if j<6 else 2) if c=='#' else int(c)
                draw.point((x-len(row)//2+i,y-len(rows)//2+j),m[shade])


def rank(tier):
    if tier:
        rect(coal[0],0,0,tier*2,5)
        for i in range(tier):
            line(gold[3],1+i*2,1,1+i*2,4)
            draw.point((1+i*2,1),iron[4])


def module(m,symbol,tier=0,rim=steel):
    for x in (3,6,9,12):
        rect(gold[0],x-1,12,x+1,15)
        line(gold[3],x,13,x,14)
    shape([rim,iron,gold,violet][tier],1,1,14,12,cut=2)
    shape(coal,2,2,13,11,cut=1)
    rect(coal[0],3,3,12,11)
    line(m[2],5,1,10,1)
    sign(m,symbol,8,7)
    rank(tier)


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
        symbol=dict(breathing='drop',cannon='drill',cloak='cloak',flight='wing',heavy='grid',jump='up',laser='star',missile='rocket',night='eye',shield='shield',sprint='speed',swarm='swarm',turret='aim')[tier]
        shape(a,1,5,5,1,10,1,14,5,14,10,10,14,5,14,1,10)
        shape(coal,2,5,5,2,10,2,13,5,13,10,10,13,5,13,2,10)
        rect(coal[0],4,4,11,11)
        sign(a,symbol)
    elif k=='blackdog_fire_control':
        shape(coal,3,6,6,7,4,14,1,13);shape(steel,2,4,13,2,14,6,3,9);line(red[3],4,6,12,4);bolt(red,10,3)
    else:raise ValueError(k)
    if '_armor_' in k:
        gem(red,7,3,2);line(gold[3],6,3,8,3)
    elif tier in ('basic','reinforced','elite'):
        rank(('basic','reinforced','elite').index(tier)+1)
    elif 'watch' in k:
        shape(coal,3,3,12,12,cut=2);sign(red,'aim' if 'armed' in k else 'wave')
    elif part=='core':
        if tier=='reactor':sign(gold,'power')
        else:gem(violet,7,7,2)
    elif part!='component':
        if tier=='flight':
            for x in (2,11):shape(flame,x,11,x+2,11,x+1,14)
        elif tier=='cloak':sign(a,'cloak')
        elif tier=='shield':shape(coal,3,4,12,13,cut=2);sign(cyan,'shield',8,9)
        elif tier=='heavy':
            for y in (7,10):shape(copper,2,y,7,y+2,13,y,12,y+2,7,y+4,3,y+2)
        elif tier=='aquatic':shape(cyan,3,5,12,9,cut=2);line(cyan[4],4,8,6,6)
        elif tier=='night':gem(green,7,4,2)
        elif tier in ('jump','sprint'):stamp(a,5,0,GLYPHS['up' if tier=='jump' else 'speed'])
        elif tier in ('missile','cannon','laser','turret'):
            for x in (1,9):
                if tier=='missile':shape(red,x+1,6,x+3,1,x+5,6)
                if tier=='cannon':shape(iron,x,6,x+2,1,x+4,6)
                if tier=='laser':line(rose[4],x+3,0,x+3,7)
                if tier=='turret':shape(gold,x,2,x+5,4)
        elif k=='blackdog_fire_control':line(rose[4],7,5,13,3)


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
    elif k in ('sample_case','best_service_kit','best_mech_medical_supply','sealed_box','lined_box','coated_box','best_workbench'):
        m={'sample_case':wood,'best_service_kit':gold,'best_mech_medical_supply':iron,'sealed_box':iron,'lined_box':lilac,'coated_box':mint,'best_workbench':steel}[k]
        shape(steel,5,2,10,5,cut=1);shape(m,1,5,14,13,cut=2);line(m[0],1,8,14,8);line(m[3],2,9,13,9)
        if k=='best_mech_medical_supply':rect(iron[4],3,5,12,13);sign(red,'plus',8,9)
        elif k=='best_service_kit':shape(coal,3,4,12,13,cut=2);sign(gold,'wrench',8,9)
        elif k=='sample_case':
            shape(wood,3,3,12,7,cut=1);shape(gold,6,7,9,9)
            gem(cyan,5,4,2);gem(lilac,10,3,2)
        elif k=='best_workbench':
            shape(wood,1,3,14,5);shape(coal,3,3,12,12,cut=1);sign(gold,'wrench')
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
    elif k.startswith('froststring_bow'):
        n=int(k[-1]) if k[-1].isdigit() else 0
        line(iron[3],1,4,6-n,9+n,11,14);shape(blue,1,3,7,1,12,3,14,8,12,14,12,8,9,4,6,3);gem(cyan,11,4,2)
        if n:line(wood[3],6-n,9+n,13-n,2+n);bolt(iron,13-n,2+n)
        line(iron[4],3,3,7,2,10,3);line(cyan[3],13,7,13,11)
    elif k.endswith('_spawn_egg'):
        accent={'best_sapper_spawn_egg':gold,'haijia_sentry_spawn_egg':cyan,'furnace_warden_spawn_egg':flame}[k]
        shape(coal,2,8,5,2,9,1,13,7,13,11,10,14,5,14,2,11)
        for x,y in [(6,3),(4,7),(9,6),(7,11),(11,10)]:stamp(accent,x,y,'32/21')
        sign(accent,'wrench' if accent==gold else 'aim' if accent==cyan else 'auto_smelt')
    else:return False
    return True


def mecha(k):
    if k.removesuffix('_loaded') in ('best_mech','best_universal_mech','best_combat_mech'):
        m=gold if 'combat' in k else cyan if 'universal' in k else blue
        for x in (2,10):
            shape(steel,x,6,x+3,13);shape(iron,x-1,4,x+4,7,cut=1);line(m[2],x,6,x+3,6)
            shape(steel,x,12,x+3,14)
        shape(iron,4,5,11,10,cut=1);shape(steel,5,1,10,5,cut=1);line(m[3],6,4,9,4);gem(m,7,8,2)
        if 'combat' in k:
            for x in (1,12):shape(gold,x,1,x+2,6)
        if k.removesuffix('_loaded')=='best_mech':shape(gold,1,6,4,6,2,11)
        if 'universal' in k:
            shape(cyan,1,1,5,4,4,6,1,5);shape(cyan,14,1,10,4,11,6,14,5)
        if k.endswith('loaded'):shape(coal,1,9,6,14);stamp(green,1,10,'....4/4..43/.443./..3..')
    elif k.endswith('drone'):
        m={'attack':red,'healing':green,'defense':blue,'maintenance':gold}[k.split('_')[-2]]
        for x in (1,10):
            shape(steel,x,5,x+4,7);line(m[3],x,4,x+4,4);line(iron[2],x+1,9,x+3,9)
        shape(steel,3,3,13,13,cut=3)
        rect(coal[0],4,4,12,12)
        sign(m,dict(attack='aim',healing='plus',defense='shield',maintenance='wrench')[k.split('_')[-2]])
    elif k.endswith('_arm'):
        m=gold if 'heavy' in k else cyan
        shape(steel,1,11,5,7,9,11,6,14,1,14);bolt(iron,3,11)
        if 'drill' in k:
            shape(iron,4,5,14,1,11,10);line(steel[1],8,4,12,8);line(steel[1],11,3,13,5)
        else:
            shape(steel,4,5,9,2,14,3,10,5,9,8,14,8,10,11)
            line(iron[4],9,3,13,3);line(iron[3],10,9,12,9)
        if 'heavy' in k:shape(gold,1,9,5,13,4,14,1,11)
        shape(m,3,6,5,4,11,10,9,12)
    elif k.endswith('fusion_fuel'):
        shape(green,4,2,11,13,cut=2)
        shape(steel,3,1,12,3);shape(steel,3,12,12,14)
        line(green[4],5,5,5,10);gem(gold,9,8,2)
    elif k.endswith(('bullet','round')):
        m=gold if 'bullet' in k else red if 'explosive' in k else cyan if 'sniper' in k else green
        shape(m,5,5,7,1,8,1,10,5,10,12,5,12);shape(copper,5,6,10,12);shape(gold,4,12,11,13);line(m[3],5,7,10,7);line(paper[4],6,8,6,11)
        if 'bullet' in k:line(gold[4],6,5,7,2)
        if 'sniper' in k:shape(cyan,6,1,9,1,9,8,6,8)
        if 'explosive' in k:shape(red,3,3,12,9,cut=3);stamp(gold,5,4,GLYPHS['star'])
    elif k.endswith('launcher'):
        shape(steel,1,3,14,12,cut=2)
        for x,y in ((4,6),(11,6),(7,10)):gem(red,x,y,2)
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
    elif k.endswith(('drive','charger')):
        shape(steel,1,5,5,1,10,1,14,5,14,11,11,14,4,14,1,11)
        shape(coal,3,3,12,12,cut=2)
        sign(cyan if 'charger' in k else red,'resonance_upgrade' if 'charger' in k else 'speed')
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
    elif k.endswith('core'):
        m=flame if 'heavy' in k else cyan
        shape(steel,3,2,12,13,cut=2);shape(iron,2,2,13,4);shape(iron,2,11,13,13);gem(m,7,7,3)
        if 'heavy' in k:sign(gold,'coil')
        else:sign(green,'power')
    else:
        key=k.removeprefix('best_')
        symbols={'canglan_endurance':'power','canglan_engineering':'wrench','canglan_mobility':'speed','changchuan_module':'wave','combat_confluence':'cross','engineering_confluence':'grid','fire_control':'aim','mech_friendly_repair_module':'plus','mech_repair_module':'wrench','nutao_armor':'shield','nutao_fire_control':'aim','nutao_sustained':'bars','stride_module':'up','tianpu_module':'star','zhenyuan_module':'ring'}
        m=gold if key.startswith(('combat','nutao')) else green if 'repair' in key else blue if 'canglan' in key else cyan
        module(m,symbols[key],rim=iron)
        if 'nutao' in key or 'canglan' in key:
            shape(m,1,1,5,1,1,5)


def aerospace(k):
    if k.startswith('hj_sat_') or k=='esper_satellite':
        m=violet if 'esper' in k else dict(weather=green,charge=gold,laser=red,kinetic=blue)[k.split('_')[2]]
        for x in (1,10):
            shape(blue,x,4,x+4,11);line(iron[2],x+2,4,x+2,11);line(iron[2],x,8,x+4,8)
        shape(steel,4,2,12,13,cut=2);rect(coal[0],4,4,12,12)
        sign(m,'grid' if 'esper' in k else dict(weather='cloud',charge='power',laser='star',kinetic='drill')[k.split('_')[2]])
        if k.endswith('upgrade'):shape(coal,1,1,5,5);stamp(gold,1,1,'..4../..4../44344/..3../..3..')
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


PANELS.update(electric_engine=(gold,'fan'),outpost_terminal=(green,'shield'),
              hj_lance_laser=(cyan,'star'),hj_pulse_laser=(red,'star'),hj_missile_launcher=(red,'rocket'))


def machine(k):
    a,symbol=PANELS[k]
    if k in ('g02','g03','g04','hj_relay'):
        shape(steel,7,5,8,13);shape(iron,3,13,12,14)
        if k=='g02':
            for points in [(7,6,3,3,6,1),(8,6,12,2,14,5),(8,7,12,10,9,12),(7,7,3,11,1,8)]:
                shape(iron,*points)
            gem(cyan,7,6,2)
        elif k=='g03':
            shape(wood,2,2,13,13,cut=4);shape(coal,3,3,12,12,cut=3)
            for x,y in ((1,8),(3,3),(8,1),(13,3),(14,8),(12,12),(3,12)):
                line(wood[4],7,7,x,y)
            gem(gold,7,7,2);stamp(blue,0,12,'.33...33...33.../3223332233322333/2112221122211222')
        elif k=='g04':
            for x in (1,6,11):
                for y in (3,8):shape(blue,x,y,x+3,y+3)
            gem(gold,3,3,2)
        else:
            shape(iron,4,13,7,3,11,13,8,11)
            for x in (1,4,11,14):line(cyan[3],x,3,x,7)
            gem(gold,7,5,2)
        return
    if k in ('hj_missile_launcher','hj_cluster_missile','hj_lance_laser','hj_pulse_laser'):
        if 'missile' in k:
            for x in (1,6,11):
                y=1 if x==6 else 4
                shape(iron,x,y+3,x+1,y,x+3,y+3,x+3,12,x,12)
                rect(red[2],x,y+3,x+3,y+4);rect(flame[3],x+1,13,x+2,14)
        else:
            for x in ([2,6] if 'pulse' in k else [4]):
                shape(steel,x,9,x+6,1,x+8,3,x+2,11)
                line(a[3],x+2,8,x+7,2)
        if k!='hj_cluster_missile':
            shape(blue,3,9,12,12,cut=1);shape(steel,1,12,14,14)
        return
    if k in ('water_tank','bio_processor','dew','rain_collector','auto_brewer','g05'):
        shape(iron,3,3,12,14,cut=2);shape(steel,4,4,11,12)
        liquid={'auto_brewer':violet,'g05':green}.get(k,a)
        rect(liquid[2],4,8,11,12);line(liquid[3],4,8,11,8);line(iron[4],5,5,5,10)
        if k=='rain_collector':shape(blue,1,1,14,1,10,5,5,5);line(cyan[4],2,2,13,2)
        elif k=='dew':
            shape(coal,2,1,13,9,cut=2);sign(cyan,'cloud',8,5)
        elif k=='auto_brewer':
            shape(copper,6,1,9,4);shape(copper,10,2,14,4);bolt(rose,8,7)
        elif k=='bio_processor':stamp(green,6,2,'....343/33.3432/23332../..23.../..2....')
        elif k=='g05':shape(coal,4,3,11,12);sign(gold,'power')
        else:shape(steel,3,1,12,3)
        return
    if k in ('pipe','item_duct','cable','busjoint','damper','item_router','item_extractor','fluid_valve','energy_junction'):
        if k in ('pipe','item_duct','cable'):
            shape(a,1,8,10,2,14,4,14,8,6,14,1,12);line(a[4],4,8,11,3)
            if k=='cable':
                shape(coal,4,6,8,3,13,8,9,11);line(copper[3],5,6,9,10)
                for x in (1,3,5):line(gold[3],x,8+x,x+2,6+x)
            else:
                shape(iron,1,7,7,13,cut=2 if k=='pipe' else 0)
                shape(a,2,8,6,12);rect(coal[0],3,9,5,11)
                if k=='item_duct':rect(wood[3],3,9,5,11)
        elif k=='damper':
            for y in (4,7,10):shape(copper,4,y,11,y-2,11,y,4,y+2)
            for y in (1,12):shape(steel,2,y,13,y+2)
        else:
            shape(iron,1,6,14,10)
            if k in ('item_router','busjoint'):shape(a,6,1,9,14)
            if k=='fluid_valve':shape(red,3,1,12,3);shape(steel,7,4,8,6)
            shape(steel,3,4,12,13,cut=2)
            sign(a,{'energy_junction':'power','item_router':'fan','fluid_valve':'drop'}.get(k,symbol),8,9)
        return
    if k in ('fusion_coil','fusion_window','fusion_casing','phase_matrix_frame'):
        shape(steel,1,1,14,14,cut=2)
        if k=='fusion_coil':
            for y in (2,5,8,11):shape(copper,2,y,13,y+2,cut=1)
        else:
            rect((0,0,0,0) if k!='fusion_casing' else iron[2],3,3,12,12)
            if k=='fusion_window':
                rect(cyan[1],3,3,12,12);line(cyan[4],4,8,8,4);line(cyan[3],6,11,11,6)
            for x in (2,12):
                for y in (2,12):bolt(iron,x,y)
        return
    if k.startswith('phase_matrix_'):
        shape(steel,1,9,7,6,14,9,14,12,8,14,1,12);gem(a,7,6,5)
        line(a[3],2,11,7,13,13,11)
        return
    if k=='plant_cultivator':
        shape(wood,1,9,14,9,12,14,3,14);shape(copper,1,9,14,10)
        shape(green,7,6,9,2,14,1,13,5,8,7);shape(green,1,3,5,4,7,8,2,7)
        line(green[3],7,9,7,6,11,4)
        return
    if k in ('press','crusher','auto_stonecutter','auto_smith','preparation_bench','mech_maintenance_platform','blueprint_builder','lc_parts_fabricator'):
        shape(steel,2,7,13,14);shape(gold if k=='mech_maintenance_platform' else wood,1,10,14,12)
        for x in (3,11):bolt(iron,x,11)
        if k=='press':
            for x in (2,12):shape(iron,x,1,x+1,9)
            shape(gold,1,1,14,3);shape(steel,6,4,9,6);shape(iron,4,6,11,7);line(copper[3],5,9,10,9)
        elif k=='crusher':
            shape(iron,1,1,14,1,11,5,4,5)
            for x in (1,8):
                shape(steel,x,4,x+6,9,cut=2);gem(iron,x+3,6,2)
        else:
            shape(coal,3,1,13,10,cut=2)
            sign(iron if k in ('auto_smith','auto_stonecutter') else a,{'auto_smith':'anvil','auto_stonecutter':'saw','lc_parts_fabricator':'hammer'}.get(k,symbol),8,6)
        return
    if k in ('auto_furnace','auto_blast_furnace','auto_smoker','alloy_furnace','lc_alloy_forge','g01','g06','g07'):
        m=dict(auto_smoker=wood,alloy_furnace=gold,lc_alloy_forge=lilac,g01=copper,g06=red,g07=coal).get(k,iron)
        for x in ([2,10] if k in ('auto_furnace','alloy_furnace') else [9]):
            shape(steel,x,1,x+3,5)
        shape(m,1,4,14,14,cut=1);shape(coal,3,6,12,13,cut=2)
        sign(flame,'auto_smelt',8,9)
        if k=='auto_blast_furnace':
            for x in (4,7,10):line(iron[2],x,6,x,13)
        if k=='auto_smoker':sign(paper,'mist',8,5)
        if k=='g06':shape(red,11,1,14,11);line(flame[3],12,2,12,10)
        if k=='g01':shape(coal,10,2,13,5,cut=1)
        if k.startswith('g0'):
            shape(coal,1,1,8,10);sign(gold,'power',5,6)
            if k=='g07':line(flame[3],1,13,4,11,7,13,10,11,14,13)
        return
    m=coal if k.startswith('lc_') else blue if k.startswith('hj_') else lilac if k.startswith('esper_') else steel
    symbol={'autocrafter':'grid','recycler':'recycle','electric_engine':'fan','lc_research_station':'book',
            'hj_console':'screen','terminal':'screen','fusion_control':'wave','esper_launcher':'rocket',
            'hj_launchpad':'rocket','quarry':'resonance_upgrade','pump':'drop','s02':'capacity',
            'fusion_core':'coil','fusion_port':'power','hj_assembler':'hammer'}.get(k,symbol)
    if k in ('supply_crate','autocrafter'):m=wood
    if k.endswith(('terminal','console','control','station')):
        shape(iron,6,10,9,14);shape(steel,3,13,12,14)
        shape(m,1,1,14,11,cut=1);rect(coal[0],2,2,13,10);sign(a,symbol,8,6)
    else:
        shape(m,1,3,4,1,12,1,14,3,14,14,1,14)
        line(a[2],4,2,11,2);shape(coal,2,4,13,13,cut=1)
        rect(coal[0],4,5,12,12);sign(a,symbol,8,9)
        if k in ('hj_launchpad','esper_launcher'):
            shape(gold,1,1,3,14);line(gold[3],2,1,8,1)
        if k=='pump':shape(blue,1,1,7,3);shape(blue,1,3,3,6)


def cube(m):
    shape(m,1,4,7,1,14,4,14,11,8,14,1,11)
    draw.polygon((1,4,7,1,14,4,8,7),fill=m[3]);draw.polygon((9,7,14,5,14,11,9,13),fill=m[1]);line(m[4],1,4,8,7,14,4)
    line(m[3],1,5,1,10);line(m[1],2,11,8,14)


def block(k):
    if k=='boroglass':
        cube(mint);draw.polygon((2,6,7,8,7,12,2,10),fill=(0,0,0,0));line(mint[4],3,9,5,7);line(mint[3],10,10,13,7);return
    if k=='machine_frame':
        for x in (1,13):shape(steel,x,5,x+1,12)
        cube(iron);draw.polygon((2,6,6,8,6,11,2,10),fill=(0,0,0,0));draw.polygon((10,8,13,6,13,10,10,11),fill=(0,0,0,0));line(steel[1],4,4,7,3,11,4,8,5,4,4);return
    if k.startswith('resonance_base_') or k.endswith('_ore') or 'ore_meteor' in k:
        name=k.removeprefix('resonance_base_');deep=name.startswith('deepslate');name=name.removeprefix('deepslate_').removesuffix('_ore')
        rocks={'stone':iron,'deepslate':coal,'granite':copper,'diorite':paper,'andesite':steel,'calcite':paper,'tuff':mint,'basalt':coal,'blackstone':coal,'end_stone':paper,'netherrack':red,'obsidian':violet,'ancient_debris':wood,'gilded_blackstone':coal,'nether_quartz':red,'nether_gold':red,'glowstone':gold,'amethyst_cluster':violet}
        ore={'coal':coal,'iron':paper,'copper':copper,'diamond':cyan,'lapis':blue,'redstone':red,'emerald':green,'gold':gold,'nether_gold':gold,'nether_quartz':paper,'gilded_blackstone':gold,'ore_meteor_phase':cyan,'rutile':copper,'borate':green,'hj_tungsten':steel}
        m=rocks.get(name,coal if deep else steel);a=ore.get(name,m);cube(m)
        for x,y in [(3,6),(5,9),(10,9),(12,6),(7,3)]:stamp(a,x,y,'43/21')
        if name in ore:
            shape(a,3,4,6,3,9,5,8,8,5,9,3,7)
            line(a[4],4,6,6,4);line(a[1],6,8,8,6)
            if name=='diamond':gem(cyan,6,6,3)
            if name=='emerald':shape(green,4,3,7,9,cut=1)
            if name=='lapis':stamp(gold,5,5,'3../..3')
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
            shape(steel,1,10,7,12,14,10,14,12,8,14,1,12)
            line(cyan[3],1,11,8,13,14,11);gem(cyan if name!='ore_meteor_phase' else violet,8,12,2)
        return
    machine(k)


def sprite(k):
    global draw
    image=blank();draw=ImageDraw.Draw(image)
    family,_,level=k.rpartition('_')
    if k in PANELS or k in ('boroglass','machine_frame') or k.startswith('resonance_base_') or k.endswith('_ore') or 'ore_meteor' in k:block(k)
    elif k=='power_cell':
        shape(gold,6,1,9,3);shape(iron,3,3,12,14,cut=1);rect(coal[0],4,4,11,13)
        sign(green,'power',8,9)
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
        # Preserve existing GUI wrappers and their non-inventory transforms.
        if model.get('perspectives',{}).get('gui',{}).get('textures')==texture:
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
