"""Generate only additive mech support/weapon item resources. Safe beside other generators."""
from pathlib import Path
import json
from PIL import Image, ImageDraw
ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / 'src/main/resources/assets/starfall_blueprint'
NAMES = {
'best_mech_wireless_charger':('无线充能组件','Wireless Charging Module'),
'best_mech_heavy_fusion_core':('重核聚变充能核心','Heavy Fusion Charging Core'),
'best_mech_heavy_fusion_fuel':('重核聚变燃料芯','Heavy Fusion Fuel Cell'),
'best_mech_maintenance_drone':('维护无人机组件','Maintenance Drone'),
'best_mech_healing_drone':('治疗无人机组件','Healing Drone'),
'best_mech_melee_weapon':('机甲近战刃','Mech Blade'),
'best_mech_machine_gun':('机甲机枪','Mech Machine Gun'),
'best_mech_sniper':('机甲狙击炮','Mech Sniper'),
'best_mech_laser':('机甲激光器','Mech Laser'),
'best_mech_explosive_launcher':('机甲爆破发射器','Mech Explosive Launcher'),
'best_mech_attack_drone':('攻击无人机组件','Attack Drone'),
'best_mech_defense_drone':('防御无人机组件','Defense Drone'),
'best_mech_bullet':('机枪弹','Mech Bullet'),
'best_mech_sniper_round':('狙击弹','Mech Sniper Round'),
'best_mech_explosive_round':('爆破弹','Mech Explosive Round'),
'best_mech_ap_round':('潮汐穿甲弹','Tide Armor-Piercing Missile'),
}
def ap_icon():
    image=Image.new('RGBA',(32,32)); d=ImageDraw.Draw(image)
    d.polygon([(12,23),(7,26),(7,22),(12,16),(19,16),(24,22),(24,26),(19,23)],fill='#de8542',outline='#182b39')
    d.polygon([(11,22),(11,10),(15,1),(16,1),(20,10),(20,22),(18,24),(13,24)],fill='#52697c',outline='#13222b')
    d.polygon([(12,10),(15,3),(15,10)],fill='#e2fbff')
    d.rectangle((13,11,15,21),fill='#adc6d6'); d.rectangle((12,12,19,14),fill='#181f30')
    d.rectangle((12,13,19,13),fill='#5fffea'); d.rectangle((12,19,19,20),fill='#ffb953')
    d.rectangle((13,24,18,26),fill='#182b39'); d.rectangle((14,25,17,25),fill='#81b4ce')
    return image.rotate(-45,resample=Image.Resampling.NEAREST)
def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def main():
    definitions = {}
    for index,(key,pair) in enumerate(NAMES.items()):
        definitions[key] = dict(id=key,name=pair[0],unit='件',icon='gear',note='机甲维护/武装实物组件',external=False,vanilla=False,mass=100,category='贝斯特机械',subcategory='机甲系统',recipes=[],uses=[])
        write(ART/f'models/item/{key}.json',{'parent':'minecraft:item/generated','textures':{'layer0':f'starfall_blueprint:item/{key}'}})
        image=Image.new('RGBA',(32,32)); d=ImageDraw.Draw(image)
        accent='#67d6ad' if index<4 else '#e6aa63'
        d.rectangle((5,5,26,26),fill='#293a47',outline=accent,width=2)
        d.rectangle((13,8,18,23),fill=accent); d.rectangle((8,13,23,18),fill=accent)
        for bit in range(4):
            if index & (1<<bit): d.rectangle((6+bit*5,27,8+bit*5,29),fill=accent)
        if key=='best_mech_ap_round': image=ap_icon()
        image.save(ART/f'textures/item/{key}.png')
        ingredients=[{'item':'starfall_blueprint:ordinary_steel'},{'item':'starfall_blueprint:conductor'},{'item':'minecraft:redstone'},{'item':'minecraft:iron_ingot'}]
        count=1
        if key=='best_mech_heavy_fusion_core':
            ingredients=[{'item':i} for i in ['minecraft:nether_star','minecraft:netherite_ingot','minecraft:netherite_ingot','starfall_blueprint:control_board','starfall_blueprint:control_board','starfall_blueprint:conductor','starfall_blueprint:conductor','starfall_blueprint:ordinary_steel','starfall_blueprint:ordinary_steel']]
        elif key=='best_mech_heavy_fusion_fuel':
            ingredients=[{'item':i} for i in ['minecraft:nether_star','minecraft:netherite_ingot','starfall_blueprint:conductor','starfall_blueprint:conductor','minecraft:diamond']]
        elif key=='best_mech_ap_round':
            ingredients=[{'item':'starfall_blueprint:best_mech_explosive_round'},{'item':'starfall_blueprint:ordinary_steel'}]
        elif key.endswith(('bullet','sniper_round','explosive_round')):
            iron, powder, count = (4,4,4) if 'explosive' in key else (4,2,4) if 'sniper' in key else (7,2,16)
            ingredients=[{'item':'minecraft:iron_ingot'}]*iron+[{'item':'minecraft:gunpowder'}]*powder
        else:
            ingredients += [{'item':'starfall_blueprint:ordinary_steel'}]*2
            if 'drone' in key or 'laser' in key or 'sniper' in key: ingredients += [{'item':'minecraft:diamond'},{'item':'minecraft:redstone'}]
        write(ROOT/f'src/main/resources/data/starfall_blueprint/recipe/{key}.json',{'type':'minecraft:crafting_shapeless','category':'equipment','ingredients':ingredients,'result':{'id':f'starfall_blueprint:{key}','count':count}})
    write(ART/'best_systems.json',definitions)
    for lang,index in [('zh_cn',0),('en_us',1)]:
        path=ART/f'lang/{lang}.json'; data=json.loads(path.read_text(encoding='utf-8'))
        for key,pair in NAMES.items(): data[f'item.starfall_blueprint.{key}']=pair[index]
        data['key.starfall_blueprint.mech_salvo']=('天瀑：联合锁定齐射','Tianpu: Launch locked salvo')[index]
        data['mech.starfall_blueprint.support.controls']=(
            '维护：在机甲终端扩展槽挂载。维护无人机仅耗4000 XH自动修机；治疗无人机仅耗3000 XH为10格内友方生物治疗；可在终端设置中分别开关。',
            'Support: mount in the mech terminal rack. Maintenance drones repair mechs for 4000 XH only; healing drones heal allied creatures within 10 blocks for 3000 XH only. Toggle each drone in terminal settings.')[index]
        write(path,data)
    from generate_best_visuals import write_assets
    write_assets()
if __name__=='__main__': main()
