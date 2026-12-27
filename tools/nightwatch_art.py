"""Build the Nightwatch hard-surface models and material atlas. Requires Pillow."""
import json
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw
from inventory_models import blade_pose

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/starfall_blueprint"
mod = "starfall_blueprint:"
random = Random(214)


def shade(rgb, offset):
    return tuple(max(0, min(255, (rgb >> s & 255) + offset)) for s in (16, 8, 0))


def model(name, obj):
    (root / "models" / (name + ".json")).write_text(json.dumps(obj, separators=(",", ":")) + "\n")


for key, palette in {
    "lc_shadow": (0x303240, 0x9B2641, 0x141820, 0xFF4461),
    "best_piledriver": (0x535962, 0xE39D26, 0x292D35, 0xFFEB8B),
    "haijia_spotter": (0xD4ECEA, 0x237CB3, 0x163851, 0x4BFFF6)
}.items():
    img = Image.new("RGB", (64, 128))
    for y in range(128):
        for x in range(64):
            base = palette[y // 32]
            bevel = 24 if y % 8 == 0 else -30 if y % 8 == 7 or x % 12 == 0 else 0
            if key == "best_piledriver" and 36 <= y < 39 and (x + y) % 6 < 3:
                base = palette[2]
            if key == "lc_shadow" and y // 32 == 1 and (x - y) % 7 == 1:
                base = 0xD94050
            img.putpixel((x, y), shade(base, bevel + random.randint(-8, 8)))
    img.save(root / "textures/entity" / (key + ".png"))

colors = [0x13151F, 0x353D4C, 0x8C99AD, 0xEAF9FF, 0xBA8031, 0xFADC87, 0x891C37, 0xE13936,
          0xFF7724, 0xFFE775, 0x116A89, 0x52D9FE, 0xBFFFFF, 0x21313F, 0x21E6BA, 0x693A2A]
atlas = Image.new("RGB", (64, 64))
for y in range(64):
    for x in range(64):
        base = colors[y // 16 * 4 + x // 16]
        border = (20 if y % 16 == 0 or x % 16 == 0 else -22 if y % 16 == 15 or x % 16 == 15 else 0)
        atlas.putpixel((x, y), shade(base, border + random.randint(-4, 4)))
atlas.save(root / "textures/block/nightwatch.png")
spirit_atlas = atlas.copy()
for index, color in ((10, 0x7043ab), (11, 0xc78cff), (12, 0xffe9ff)):
    for y in range(16):
        for x in range(16):
            spirit_atlas.putpixel((index % 4 * 16+x, index // 4 * 16+y), shade(color, (x+y)//2-8))
spirit_atlas.save(root / "textures/block/lingdie.png")


def box(lo, hi, index):
    u, v = index % 4 * 4, index // 4 * 4
    return {"from": lo, "to": hi, "faces": {
        face: {"uv": [u, v, u + 4, v + 4], "texture": "#panel"}
        for face in ("north", "east", "south", "west", "up", "down")}}


def solid(elements):
    return {"textures": {"panel": mod + "block/nightwatch", "particle": mod + "block/nightwatch"},
            "elements": elements}


for name, tint in [("wireless_port", 14), ("wireless_output", 8)]:
    parts = [box([0, 0, 0], [16, 2, 16], 0), box([1, 2, 1], [15, 14, 15], 13),
             box([0, 14, 0], [16, 15, 16], 2), box([2, 15, 2], [14, 15.5, 14], 1)]
    for x in (0, 13):
        for z in (0, 13):
            parts.append(box([x, 2, z], [x+3, 14, z+3], 1))
    for y in (4, 11):
        parts.append(box([0.5, y, 0.5], [15.5, y+1, 15.5], tint))
    for i, w in enumerate([1, 2, 3] if tint == 14 else [3, 2, 1]):
        y = 6 + i * 1.5
        parts.append(box([8-w, y, 0.5], [8+w, y+1, 15.5], tint))
        parts.append(box([0.5, y, 8-w], [15.5, y+1, 8+w], tint))
    for r in (2, 5):
        for x in (8-r, 7+r):
            parts.extend([box([x, 15.5, 8-r], [x+1, 16, 8+r], tint),
                          box([8-r, 15.5, x], [8+r, 16, x+1], tint)])
    model("block/"+name, solid(parts))

import runpy
runpy.run_path(str(Path(__file__).with_name("blade_station_art.py")))


def transform(rot, pos, scale):
    return {"rotation": rot, "translation": pos, "scale": [scale]*3}


for form in range(12):
    spirit = form >= 8
    reach, fire, drawn = form & 1, not spirit and form & 2, form & (2 if spirit else 4)
    core, edge, enamel = (8, 9, 6) if fire else (11, 12, 10)
    h = -5 if reach else -2
    parts = [box([7.3, h, 7.4], [8.7, 6, 8.6], 0), box([7, h-0.6, 7], [9, h, 9], 4),
             box([5.8, 5.8, 6.2], [10.2, 6.5, 9.8], 4), box([6, 6.5, 6.4], [10, 6.8, 9.6], 0),
             box([7.1, 6.8, 7.3], [8.9, 7.7, 8.7], 5)]
    for y in range(h+1, 6):
        parts.append(box([7.2, y, 7.3], [8.8, y+0.45, 8.7], enamel if y % 2 else 1))
    body_start = len(parts)
    for i, (bottom, top, offset) in enumerate([(7.7, 17, 0), (17, 23, 0.2), (23, 27, 0.55), (27, 29, 1.0)]):
        x = 8 + offset
        if drawn:
            parts.extend([box([x-0.85, bottom, 7.76], [x+0.65, top, 8.24], 2),
                          box([x-0.9, bottom, 7.72], [x-0.55, top, 8.28], edge),
                          box([x-0.45, bottom, 7.7], [x, top, 8.3], core),
                          box([x+0.22, bottom, 7.71], [x+0.68, top, 8.29], 0)])
        else:
            parts.extend([box([x-1, bottom, 7.35], [x+1, top, 8.65], 0),
                          box([x-0.7, bottom, 7.3], [x-0.3, top, 8.7], enamel),
                          box([x-1.1, top-0.5, 7.25], [x+1.1, top, 8.75], 4 if i == 3 else 1)])
    if drawn:
        parts.append(box([9, 29, 7.8], [9.65, 30, 8.2], edge))
    else:
        for y in (8, 9, 11):
            parts.append(box([6.9, y, 7.2], [9.1, y+0.45, 8.8], core if y == 9 else 4))
        if not reach:
            saya = solid(parts[body_start:])
            if spirit:
                saya["textures"]["panel"] = mod + "block/lingdie"
            model("item/" + ("lingdie_saya" if spirit else "ember_saya" if fire else "rime_saya"), saya)
    obj = solid(parts)
    if spirit:
        obj["textures"]["panel"] = mod + "block/lingdie"
        for s in (-1, 1):
            x = 8+s*2.2
            parts.extend([box([x-.7, 6, 7], [x+.7, 7.5, 9], 10),
                          box([x-.35, 6.4, 6.9], [x+.35, 7.3, 9.1], 11)])
    obj["display"] = {"gui": blade_pose(parts),
                      "ground": transform([0, 0, 70], [0, 2, 0], 0.42),
                      "fixed": transform([0, 180, 45], [0, 0, 0], 0.52)}
    for hand in ("righthand", "lefthand"):
        obj["display"]["thirdperson_"+hand] = transform([0, -90, 55], [0, 4, 1.5], 0.98)
        obj["display"]["firstperson_"+hand] = transform([0, -70, 16], [0, 2, 0], 0.84)
    if not form:
        obj["overrides"] = [{"predicate": {mod+"blade_form": i/16}, "model": mod+"item/katana_"+str(i)} for i in range(1, 12)]
    obj["gui_light"] = "front"
    model("item/"+("katana_"+str(form) if form else "blackdog_katana"), obj)

for idx, name in enumerate(("rime_blade", "ember_blade", "impact_grip", "reach_grip", "lingdie_blade", "plunder_grip")):
    img = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(img)
    if idx == 4:
        draw.polygon([(1,29),(21,6),(31,1),(28,9),(5,31)],fill="#3a2355")
        draw.line([(4,28),(24,7),(29,3)],fill="#c887ff",width=4)
        draw.line([(5,29),(27,6)],fill="#fff1ff",width=2)
        draw.polygon([(10,22),(3,19),(2,12),(8,14),(10,21),(16,22),(19,29),(12,28)],fill="#a45aff",outline="#ffbde7")
        draw.ellipse((8,20,11,23),fill="#fff0ac")
    elif idx == 5:
        draw.line([(6,26),(23,9)],fill="#2e2136",width=9)
        for x in range(6,24,4):
            draw.line([(x-2,29-x),(x+2,33-x)],fill="#db8a2a",width=2)
        draw.line([(17,4),(28,15)],fill="#fff196",width=3)
        draw.ellipse((2,21,10,29),fill="#2aa888",outline="#ffda60",width=2)
    elif idx < 2:
        draw.polygon([(2, 29), (5, 23), (22, 6), (30, 2), (27, 9), (9, 27)], fill="#18253a")
        draw.line([(6, 25), (22, 9), (28, 4)], fill="#ff7227" if idx else "#42caf9", width=3)
        draw.line([(8, 26), (26, 8)], fill="#f5ffff", width=1)
        draw.line([(4, 23), (9, 28)], fill="#edbd74", width=2)
    else:
        n = 17 if idx == 2 else 22
        draw.line([(5, 26), (n, 31-n)], fill="#161724", width=8)
        for i in range(5, n, 3):
            draw.line([(i-2, 29-i), (i+2, 33-i)], fill="#e05042" if idx == 2 else "#458cac", width=2)
        draw.line([(n-5, 26-n), (n+5, 36-n)], fill="#f9c574", width=3)
    img.save(root / "textures/item" / (name+".png"))
    model("item/"+name, {"parent": "minecraft:item/generated", "textures": {"layer0": mod+"item/"+name}})

# Attachments share the sword's guard origin. The knot is offset for the long grip at render time.
for name, accent, glow in (("gale_saya", 10, 14), ("focus_saya", 6, 5), ("storm_tsuba", 10, 11), ("pure_tsuba", 13, 14),
                           ("iron_tsuba", 1, 2), ("moon_knot", 10, 12), ("life_knot", 6, 7)):
    img = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(img)
    tone, light = shade(colors[accent], 0), shade(colors[glow], 0)
    if name.endswith("saya"):
        draw.line([(5, 27), (26, 6)], fill="#121724", width=8)
        draw.line([(4, 26), (25, 5)], fill=tone, width=4)
        draw.line([(5, 26), (26, 5)], fill=light, width=1)
        for x in (5, 11, 20, 26):
            draw.line([(x-3, 28-x), (x+3, 34-x)], fill=light if x in (11, 20) else "#d8ad56", width=3)
        parts = []
        for y, dx in ((12, 0), (15, 0), (21, .2), (25, .55)):
            parts.extend([box([6.84+dx, y, 7.13], [9.16+dx, y+1.45, 8.87], accent),
                          box([6.8+dx, y+.4, 7.1], [9.2+dx, y+.85, 8.9], glow)])
    elif name.endswith("tsuba"):
        shape = draw.ellipse if name.startswith("storm") else draw.rounded_rectangle
        shape((3, 3, 28, 28), fill="#171b24", outline="#c18d41", width=2)
        shape((6, 6, 25, 25), fill=tone, outline=light, width=2)
        draw.rectangle((13, 9, 18, 22), fill="#0c0f18", outline="#f9d376")
        for x in (8, 23):
            draw.rectangle((x-1, 14, x+1, 17), fill=light)
        parts = []
        for s in (-1, 1):
            x = 8+s*2.6
            parts.append(box([x-.6, 5.6, 6.7], [x+.6, 6.9, 9.3], accent))
            parts.append(box([x-.42, 5.8, 6.62], [x+.42, 6.7, 9.38], glow))
            z = 8+s*2
            parts.append(box([6, 5.7, z-.35], [10, 6.6, z+.35], accent))
    else:
        draw.ellipse((11, 1, 20, 12), outline="#ffe093", width=2)
        for x in (11, 15, 19):
            draw.line([(16, 15), (x, 27+x%3)], fill=tone, width=4)
            draw.line([(16, 15), (x, 27+x%3)], fill=light, width=1)
        draw.polygon([(16, 8), (23, 15), (16, 22), (9, 15)], fill=light, outline="#171925", width=2)
        draw.rectangle((14, 13, 17, 16), fill="#fff7b8")
        parts = [box([7.6, -3.7, 7.6], [8.4, -2.5, 8.4], 4),
                 box([7.3, -4.6, 7.3], [8.7, -3.3, 8.7], glow)]
        for i in (-1, 0, 1):
            parts.append(box([7.8+i*.45, -7+abs(i)*.6, 7.75], [8.2+i*.45, -4.55, 8.25], glow if not i else accent))
    img.save(root / "textures/item" / (name+".png"))
    model("item/"+name, {"parent": "minecraft:item/generated", "textures": {"layer0": mod+"item/"+name}})
    model("item/"+name+"_mount", solid(parts))

runpy.run_path(str(Path(__file__).with_name("lingdie_skin.py")))
effects = root / "textures/mob_effect"
effects.mkdir(exist_ok=True)
for name, color in (("soul_wound","#9266da"), ("soul_siphon","#ffc1e8")):
    icon = Image.new("RGBA", (18,18))
    draw = ImageDraw.Draw(icon)
    draw.polygon([(9,1),(16,10),(14,15),(9,17),(4,15),(2,10)],fill=color,outline="#431960")
    draw.line([(11,4),(7,9),(10,10),(7,15)] if name=="soul_wound" else [(6,9),(6,12),(8,13)],fill="#fff9ff",width=2)
    icon.save(effects / (name+".png"))
