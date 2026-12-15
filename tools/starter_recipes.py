"""Apply the mod's early-game balance when importing the external atlas."""
from collections import Counter


def apply_starter_recipes(data):
    recipes = {r['id']: r for r in data['recipes']}
    items = data['items']
    for rid, materials, note in [
        ('BEST-M01', 'workbench iron iron iron iron copper copper board', '在工作台组装。备好一块陨相原矿即可开始装配涓流工程机。'),
        ('ST-10', 'copper redstone glass paper', '铜锭、红石粉、玻璃和纸各一份，制成基础控制板。'),
        ('EN-G01', 'iron iron copper redstone furnace', '用普通熔炉组装。每刻最多输出 500 XH，一块煤或木炭提供 320 kXH。'),
        ('EN-C01', 'copper paper', '用纸包裹铜锭，一次得到 4 段导线。每个网络共享 2048 XH/t。'),
        ('PC-M17', 'iron iron copper board workbench', '用工作台和基础控制板组装。选好样品并供电，每批用时 2 秒，消耗 4000 XH。'),
        ('SV-M01', 'iron iron copper board furnace', '用熔炉和基础控制板组装。可用燃料或电力，同时处理两路原料，每路耗时 20 秒，消耗 40 kXH。'),
    ]:
        recipe = recipes[rid]
        keys = materials.split()
        product = recipe['outputs'][0]['item']
        for key in {entry['item'] for entry in recipe['inputs']} | set(keys):
            item = items[key]
            uses = item.setdefault('uses', [])
            if key in keys and rid not in uses:
                uses.append(rid)
            elif key not in keys and rid in uses:
                uses.remove(rid)
            targets = item.get('purpose', {}).get('targets', [])
            if key not in keys and product in targets:
                targets.remove(product)
            elif key in keys and product not in targets:
                targets.append(product)
        recipe['inputs'] = [dict(item=k, qty=n) for k, n in Counter(keys).items()]
        recipe['craft'] = dict(mode='无序九宫格', tools=[], note='每件材料放一格，位置不限。',
                               cells=[dict(item=k, qty=1) for k in keys] + [None]*(9-len(keys)))
        recipe.update(note=note, progression_stage='P1：基础自动化', inherited=False)
        items[product].update(note=note, acquisition='在工作台无序合成。')
    items['board']['purpose']['operation'] = recipes['ST-10']['note']
