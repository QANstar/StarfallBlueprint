"""Frontline rewards and the tier IV hardware built from them."""
import json
from pathlib import Path
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/starfall_blueprint/textures/item'
image = Image.new('RGBA', (32, 32))
pen = ImageDraw.Draw(image)
for inset, color in [(1, '#141523'), (2, '#808496'), (3, '#333548'), (6, '#141523'),
                     (7, '#ad213a'), (8, '#fc6538'), (9, '#541729'), (11, '#fc3535'), (13, '#fff3bf')]:
    m, n = inset, 31-inset
    b = (n-m)//3
    pen.polygon([(m+b,m),(n-b,m),(n,m+b),(n,n-b),(n-b,n),(m+b,n),(m,n-b),(m,m+b)],fill=color)
for i in range(4):
    pen = ImageDraw.Draw(image)
    pen.rectangle((12,1,19,6),'#202032')
    pen.rectangle((13,1,18,2),'#a3a9bc')
    pen.rectangle((14,4,17,5),'#ffb84e')
    pen.line((5,8,8,5),'#ff6966',2)
    image = image.transpose(Image.Transpose.ROTATE_90)
image.save(OUT / 'blackdog_core_siege.png')

image = Image.new('RGBA', (32, 32))
pen = ImageDraw.Draw(image)
for x in [8,15,22]:
    y = 30-abs(15-x)//2
    pen.line((15,13,x,y),'#221628',5)
    pen.line((15,13,x,y-1),'#ae2745',3)
    pen.line((15,13,x,y-4),'#ff6936',1)
for x in [9,21]:
    pen.ellipse((x-6,6,x+6,16),outline='#25162c',width=5)
    pen.ellipse((x-5,7,x+5,15),outline='#e13c35',width=2)
pen.ellipse((11,1,19,11),outline='#bc354b',width=2)
pen.polygon([(15,5),(22,12),(15,20),(8,12)],fill='#382031',outline='#f19d43')
pen.polygon([(15,8),(19,12),(15,17),(11,12)],fill='#ed3724')
pen.line((15,10,15,14),'#fff9c5',2)
image.save(OUT / 'wither_knot.png')

assets = OUT.parents[1]
catalogue = assets / 'lingchuan.json'
definitions = json.loads(catalogue.read_text(encoding='utf-8'))
names = {
    'blackdog_component_barrage': ('饱和轰炸背部武器组件', 'Saturation Barrage Back Launcher'),
    'blackdog_siege_matrix': ('黑指 · 攻坚矩阵', 'Black Finger Siege Matrix'),
}
for part in ('head', 'chest', 'legs', 'feet', 'hands', 'back', 'shoulders'):
    base = 'blackdog_'+part+'_elite'
    key = 'blackdog_'+part+'_siege'
    names[key] = (definitions[base]['name'].replace('III级精锐','IV级攻坚'),
                  'Black Dog · Tier IV '+part.title()+' Chassis')
    image = Image.open(OUT/(base+'.png')).convert('RGBA').resize((32,32), Image.Resampling.NEAREST)
    pen = ImageDraw.Draw(image)
    pen.rectangle((19,21,31,31), '#201726', '#e44425')
    pen.line((22,23,22,29), '#ffda79', 2)
    pen.line((25,23,27,29,29,23), '#ffda79', 2)
    image.save(OUT/(key+'.png'))

image = Image.new('RGBA',(32,32))
pen = ImageDraw.Draw(image)
for y in (18,12,6):
    pen.polygon([(2,y+4),(16,y-4),(29,y+4),(29,y+8),(16,y+14),(2,y+8)], '#292735','#11101c')
    pen.polygon([(3,y+4),(16,y-3),(28,y+4),(16,y+10)], '#625768','#bab2b2')
    pen.line((4,y+6,16,y+12,27,y+6),'#ff6a24',2)
pen.polygon([(8,10),(16,5),(24,10),(16,14)],'#ef3322','#471732')
pen.line((13,10,19,10),'#fff797',2)
image.save(OUT/'blackdog_siege_matrix.png')

image = Image.new('RGBA',(32,32))
pen = ImageDraw.Draw(image)
pen.rectangle((6,12,25,25),'#252331','#888495')
for x in (2,18):
    pen.rectangle((x,8,x+11,27),'#3a3746','#161423',2)
    for n in (x+3,x+8):
        pen.polygon([(n,1),(n+2,5),(n+2,12),(n-2,12),(n-2,5)],'#df4022','#241723')
        pen.rectangle((n-1,6,n+1,11),'#dbcdbb')
        pen.line((n,18,n,24),'#ff692a',2)
    pen.rectangle((x,13,x+11,15),'#888495')
    pen.line((x+2,28,x+9,28),'#ffbc5e',2)
image.save(OUT/'blackdog_component_barrage.png')

def write(path, data):
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')

for key, pair in names.items():
    definitions[key] = dict(definitions['blackdog_component_missile'],id=key,name=pair[0])
    write(assets/f'models/item/{key}.json', {'parent':'minecraft:item/generated',
          'textures':{'layer0':f'starfall_blueprint:item/{key}'}})
write(catalogue, definitions)
for index, locale in enumerate(('zh_cn','en_us')):
    path = assets/f'lang/{locale}.json'
    lang = json.loads(path.read_text(encoding='utf-8'))
    for key,pair in names.items():
        lang['item.starfall_blueprint.'+key] = pair[index]
    lang['lc.ability.barrage'] = ('黑指战利品 · 装入 III 级以上背部。火控终端瞄准地面，发射 24 枚重型飞弹。基础消耗 48,000 XH，冷却 15 秒。',
        'Black Finger trophy. Fit to a tier III or IV back. Aim the controller at the ground to launch 24 heavy missiles. Base cost 48,000 XH, cooldown 15s.')[index]
    lang['lc.armed_watch_hint'] = ('创造预装：IV 阶八部位 · 全部 14 种组件 · 初始满电 2,000,000 XH',
        'Creative preset: eight tier IV bases, all 14 components, starts with 2,000,000 XH')[index]
    lang['lc.assembler_instruction'] = ('八部位选择 I 至 IV 级基底，在对应部位安装组件',
        'Fit tier I to IV chassis and their matching components.')[index]
    lang['lc.dismantle'] = ('拆解','Strip')[index]
    lang['lc.dismantle_hint'] = ('拆解腕表并返还全部部件，保留强化。余电回收至组合台，超出容量的电量会损失。需清空所有槽位，消耗 10,000 XH。',
        'Consume watch and return all tuned parts. Surplus energy beyond machine capacity is lost. Empty all other slots. Costs 10,000 XH.')[index]
    write(path,lang)
