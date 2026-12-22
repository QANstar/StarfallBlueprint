"""32px Best hangar art. Run draw_best_icons.py to bake the item sprites and GUI atlas."""
from pathlib import Path
import re
from PIL import Image, ImageDraw, ImageFilter, ImageOps

MAIN = Path(__file__).resolve().parents[1] / 'src/main'
ROOT = MAIN / 'resources/assets/starfall_blueprint/textures'
INK = '#101424'


def palette(row):
    return ['#' + c for c in row.split()]


# Edge shadow, side, face, bevel, specular. Keep the top-left light on both shoulders.
STEEL = palette('192035 324260 5b7190 91aec4 e1f6ff')
WHITE = palette('334363 6c86a9 aac7da e0f2f9 ffffff')
GOLD = palette('713320 b9581c f59822 ffd24b fff4ad')
BLUE = palette('172451 224497 287cda 53bfff b4faff')
RED = palette('592036 9f293b de3c38 ff7351 ffc886')
TEAL = palette('073556 026685 00bdd0 45f9f0 d0ffff')
GREEN = palette('134038 0e805e 16d592 69ffbd efffd5')
VIOLET = palette('302056 503a9c 8668ee c6aaff f5eeff')


def blank():
    return Image.new('RGBA', (32, 32))


def plate(im, ramp, *coords, cut=0, depth=2):
    """Raised metal plate, clipped corners or polygon, with a dark lower return."""
    if len(coords) == 4:
        x, y, u, v = coords
        c = cut
        coords = (x+c,y, u-c,y, u,y+c, u,v-c, u-c,v, x+c,v, x,v-c, x,y+c)
    mask = Image.new('L', im.size)
    ImageDraw.Draw(mask).polygon(coords, 255)
    im.paste(INK, mask=mask.filter(ImageFilter.MaxFilter(3)))
    x0, y0, x1, y1 = mask.getbbox()
    m, p = mask.load(), im.load()
    colors = [Image.new('RGBA', (1, 1), c).getpixel((0, 0)) for c in ramp]
    for y in range(y0, y1):
        for x in range(x0, x1):
            if not m[x, y]:
                continue
            if y == y0 or not m[x, y-1]:
                k = 4
            elif x == x1-1 or y == y1-1 or not m[x+1, y] or not m[x, y+1]:
                k = 0
            elif x == x0 or not m[x-1, y] or y-y0 < depth:
                k = 3
            elif x+depth >= x1 or y+depth >= y1 or not m[x+depth, y] or not m[x, y+depth]:
                k = 1
            else:
                k = 2
            p[x, y] = colors[k]


def lens(im, color, x, y, w, h):
    d = ImageDraw.Draw(im)
    d.rectangle((x-1,y-1,x+w,y+h), INK)
    d.rectangle((x,y,x+w-1,y+h-1), color[2])
    d.line((x,y,x+w-1,y), color[3])
    d.line((x,y,x+w//3,y), color[4])


def chassis(kind, loaded):
    im = blank()
    d = ImageDraw.Draw(im)
    light, engineer, combat, universal = [kind == k for k in ('industrial','engineering','combat','universal')]
    trim = GOLD if light else BLUE if engineer else RED if combat else TEAL
    body = GOLD if light else STEEL if combat else WHITE
    energy = GOLD if combat else TEAL
    for side in range(2):
        # Mirror the geometry, not the light source.
        def part(color, *xy, **kw):
            if side:
                xy = [31-x if i%2 == 0 else x for i,x in enumerate(xy)]
                if len(xy) == 4:
                    xy[0], xy[2] = xy[2], xy[0]
            plate(im, color, *xy, **kw)
        if universal:
            part(BLUE, 1,2, 10,7, 12,15, 4,11)
            part(TEAL, 1,1, 10,6, 11,10, 5,7)
            part(WHITE, 8,2, 13,7, 12,10, 9,7)
        if combat:
            part(STEEL, 4,1, 9,1, 10,13, 4,13)
            part(RED, 4,4,9,7)
            part(GOLD, 5,1,8,3)
        if light:
            part(STEEL, 6,4,8,10)
            part(GOLD, 5,3,9,5)
        # Separated boots, exposed hydraulic knees and toe plates.
        part(STEEL, 8,16,14,27,cut=1)
        part(body, 7,21,13,21,13,27,6,27)
        part(STEEL, 5,26,13,29,cut=1)
        part(trim, 8,21,12,24,cut=1)
        part(STEEL, 3,12,8,21,cut=2)
        part(body, 2,15,7,15,7,21,2,22)
        if not light:
            part(trim, 2,9,5,7,10,7,11,13,2,15,depth=3)
            part(body, 2,10,6,8,10,8,9,11,2,12)
        else:
            part(STEEL, 2,11,6,11,6,16,2,16)
        if loaded:
            part(GOLD, 1,12,5,12,5,15,1,15)
    if light:
        # Forklift cab with wraparound glazing and a striped safety bumper.
        plate(im, GOLD, 6,6,25,20,cut=3,depth=3)
        plate(im, STEEL, 8,8,23,16,cut=2)
        lens(im, TEAL, 10,10,12,5)
        d.polygon((11,14,14,10,17,10,14,14), TEAL[3])
        d.line((18,10,18,14), STEEL[1], 2)
        plate(im, GOLD, 7,17,24,20)
        for x in range(9,23,5):
            d.line((x,20,x+2,17), INK, 2)
    else:
        plate(im, STEEL, 10,10,21,20,cut=2)
        plate(im, body, 8,11,23,11,22,16,17,20,14,20,9,16)
        plate(im, trim, 9,12,15,14,22,12,20,16,15,18,11,16)
        lens(im, energy, 14,14,4,3)
        plate(im, body, 11,3,20,11,cut=2)
        lens(im, energy, 12,7,8,2)
        if universal:
            plate(im, GOLD, 14,2,17,6,cut=1)
        if combat:
            plate(im, RED, 2,15,8,21,cut=1)
            for x in (3,6):
                lens(im, GOLD, x,17,2,2)
            plate(im, STEEL, 23,14,29,23,cut=1)
            lens(im, RED, 24,20,5,2)
    if engineer:
        plate(im, GOLD, 1,15,8,15,7,20,2,20)
        plate(im, WHITE, 2,20,8,20,3,28,1,26)
        d.line((2,21,6,23), STEEL[1], 2)
        d.line((2,24,4,25), STEEL[1], 2)
    if light:
        plate(im, STEEL, 1,18,5,18,5,23,8,23,6,26,2,26)
    if loaded:
        # A single gold-rimmed green check on all four kits, clear of the visor.
        plate(im, GOLD, 18,18,30,30,cut=3)
        d.rounded_rectangle((19,19,29,29), radius=3, fill=INK)
        for dy,c in ((2,GREEN[1]),(1,GREEN[2]),(0,GREEN[3])):
            d.line((20,23+dy,23,26+dy,28,21+dy), c, 2)
    return im


def drone(color, role):
    im = blank()
    d = ImageDraw.Draw(im)
    for x in (1,21):
        plate(im, STEEL, x+2,7,x+6,17)
        plate(im, color, x,5,x+9,9,cut=1)
        lens(im, color, x+1,17,6,2)
    plate(im, WHITE, 5,8,26,25,cut=4)
    d.rounded_rectangle((7,10,24,24), radius=4, fill=INK)
    if role == 'ATTACK':
        d.ellipse((10,11,21,22), outline=color[3], width=2)
        for a,b in ((8,13),(18,23)):
            d.rectangle((a,16,b,17), color[3]); d.rectangle((15,a+1,16,b+1),color[3])
    elif role == 'DEFENSE':
        plate(im, color, 10,12,16,10,21,12,20,19,16,23,11,19)
    elif role == 'HEALING':
        d.rectangle((14,11,17,22),color[3]); d.rectangle((10,15,21,18),color[3])
    else:
        d.line((11,22,19,14),color[3],4)
        d.polygon((15,15,15,12,18,10,18,14,22,14,20,17,16,17),color[3])
    return im


def extra(name):
    im = blank()
    d = ImageDraw.Draw(im)
    if name == 'SETTINGS':
        for a in range(0,360,45):
            tooth = blank()
            plate(tooth, WHITE, 12,2,19,9,cut=1)
            im.alpha_composite(tooth.rotate(a))
        d.ellipse((5,5,26,26), STEEL[1], INK, 2)
        d.ellipse((6,5,25,24), WHITE[2], WHITE[4], 2)
        d.ellipse((10,9,21,20), INK, STEEL[1], 2)
        d.ellipse((13,12,18,17), TEAL[3])
    elif name == 'SHIELD':
        plate(im, WHITE, 3,6,15,2,28,6,26,19,21,25,15,29,6,21,depth=3)
        plate(im, BLUE, 6,8,15,5,25,8,23,18,15,25,9,19)
        d.polygon((15,6,15,24,9,17,7,9), TEAL[2])
        d.line((15,6,15,23),TEAL[4],2)
    elif name in ('WIDTH','LENGTH'):
        for x in (1,27): plate(im, WHITE, x,5,x+3,26)
        plate(im, TEAL, 5,15,12,8,12,13,19,13,19,8,26,15,19,23,19,18,12,18,12,23)
        if name == 'LENGTH': im = im.transpose(Image.Transpose.ROTATE_90)
    elif name == 'CHAIN':
        for x,y,c in [(2,13,WHITE),(14,2,TEAL)]:
            d.rounded_rectangle((x,y,x+14,y+15),5,INK)
            d.rounded_rectangle((x+1,y+1,x+13,y+14),5,INK,c[2],4)
            d.line((x+4,y+1,x+10,y+1),c[4],2)
        d.line((11,20,20,11),INK,7); d.line((11,20,20,11),TEAL[3],4)
    elif name == 'ACCESS':
        d.rounded_rectangle((8,2,23,21),7,outline=WHITE[2],width=4)
        plate(im, GOLD, 5,12,26,28,cut=2,depth=3)
        d.ellipse((13,16,18,21), INK); d.rectangle((14,19,17,24),INK)
    elif name == 'RAILGUN':
        plate(im, STEEL, 2,19,11,10,21,20,12,29,2,26)
        for x,y in ((7,15),(15,23)):
            plate(im, WHITE, x,y,x+13,y-13,x+16,y-10,x+3,y+3)
        d.line((13,17,26,4),VIOLET[2],5); d.line((13,17,26,4),VIOLET[4],2)
        plate(im, VIOLET, 4,19,11,26,cut=2)
    elif name == 'REPAIR_BEAM':
        plate(im, STEEL, 2,19,13,8,23,18,12,29,2,26)
        plate(im, GREEN, 10,11,14,7,24,17,20,21)
        d.line((17,14,27,4),GREEN[3],3)
        d.rectangle((21,5,30,8), GREEN[4]); d.rectangle((24,2,27,11), GREEN[4])
        lens(im,GREEN,6,19,6,4)
    else:
        raise ValueError(name)
    return im


def emboss(src):
    """Give small pictograms an edge light and an extruded lower face."""
    src = src.resize((32,32),Image.Resampling.NEAREST)
    mask = src.getchannel('A')
    out = blank()
    out.paste(INK, mask=mask.filter(ImageFilter.MaxFilter(3)))
    out.paste(STEEL[0], (0,2,32,34), mask)
    out.paste(STEEL[1], (0,1,32,33), mask)
    out.alpha_composite(src)
    for y in range(32):
        for x in range(32):
            if not mask.getpixel((x,y)):
                continue
            r,g,b,a = src.getpixel((x,y))
            if not y or not mask.getpixel((x,y-1)):
                out.putpixel((x,y), tuple((2*c+255)//3 for c in (r,g,b))+(a,))
            elif y == 31 or not mask.getpixel((x,y+1)):
                out.putpixel((x,y), (r*2//3,g*3//4,b*4//5,a))
    return out


def bake(symbols):
    source = (MAIN/'java/cn/starfall/blueprint/client/HangarGlyph.java').read_text(encoding='utf8')
    names = re.findall(r'[A-Z_]+',source.split('enum HangarGlyph {')[1].split(';')[0])
    sprites = dict(zip(names, map(emboss, symbols)))
    for kind,key in [('industrial','industrial_mech'),('engineering','mech'),('combat','combat_mech'),('universal','universal_mech')]:
        for loaded in (False,True):
            im = chassis(kind,loaded)
            suffix = '_loaded' if loaded else ''
            im.save(ROOT/f'item/best_{key}{suffix}.png')
            if not loaded and kind != 'industrial':
                sprites['ENGINEER' if kind=='engineering' else kind.upper()] = im
    for role,color in [('ATTACK',RED),('DEFENSE',BLUE),('MAINTENANCE',GOLD),('HEALING',GREEN)]:
        im = drone(color,role)
        im.save(ROOT/f'item/best_mech_{role.lower()}_drone.png')
        sprites[role+'_DRONE'] = im
    # Reuse the actual inventory hardware, not generic stars or identical upgrade frames.
    for glyph,key in {
        # Legacy arm textures alias the unified collector. Keep their distinct silhouettes.
        'DRILL':'mech_drill_arm', 'BLADE':'mech_melee_weapon', 'BURST':'mech_machine_gun',
        'BEAM':'mech_laser', 'BLAST':'mech_explosive_launcher', 'BODY':'mech_reinforced_body',
        'CORE':'mech_generator_core', 'RADIO':'mech_wireless_charger', 'COOL':'mech_radiator',
        'DRIVE':'mech_drive', 'FRAME':'frame', 'BUS':'engineering_confluence', 'COMBAT_BUS':'combat_confluence',
        'EXTENSION':'canglan_engineering', 'MOBILITY':'canglan_mobility', 'ENDURANCE':'canglan_endurance',
        'CONTROL':'nutao_fire_control', 'ARMOR':'nutao_armor', 'SUSTAIN':'nutao_sustained',
        'ABYSS':'zhenyuan_module', 'SKY':'tianpu_module', 'RIVER':'changchuan_module',
        'TARGET':'fire_control', 'PLATE':'load_armor', 'RADIATOR':'weapon_radiator',
    }.items():
        with Image.open(ROOT/f'item/best_{key}.png') as art:
            sprites[glyph] = art.convert('RGBA').resize((32,32),Image.Resampling.NEAREST)
    height = ((len(names)+15)//16)*32
    sheet = Image.new('RGBA',(512,height*2))
    for i,name in enumerate(names):
        icon = sprites[name] if name in sprites else extra(name)
        assert icon.getbbox(), name
        x,y = i%16*32,i//16*32
        sheet.alpha_composite(icon,(x,y))
        muted = ImageOps.colorize(ImageOps.grayscale(icon),'#162737','#94b6c8').convert('RGBA')
        muted.putalpha(icon.getchannel('A').point(lambda a: a*.78))
        sheet.alpha_composite(muted,(x,y+height))
    sheet.save(ROOT/'gui/best_glyphs.png')
