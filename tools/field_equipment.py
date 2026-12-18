"""Rebuild field equipment block meshes, pixel textures and robot palettes."""
import json
import random
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/starfall_blueprint"
rng = random.Random(2101)
palette = dict(steel="566878", dark="202b36", trim="a7b4b8", amber="eb9b40",
               copper="b96138", lamp="55edce", shell="d7e3de", rubber="101b24")


def write(path, obj):
    (root / (path + ".json")).write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def grain(image, offset, size, color):
    channels = bytes.fromhex(color)
    for y in range(size[1]):
        for x in range(size[0]):
            shade = rng.randint(-7, 7) + [0, 0, 5, 0, -5, -4][y % 6]
            if x % 16 == 0 or y % 16 == 0:
                shade += 11
            elif x % 16 == 15 or y % 16 == 15:
                shade -= 18
            image.putpixel((x, offset+y), tuple(max(0, min(255, c+shade)) for c in channels))


for name, color in palette.items():
    tex = Image.new("RGB", (16, 16))
    grain(tex, 0, tex.size, color)
    tex.save(root / f"textures/block/field_{name}.png")

for name, colors in dict(best_sapper=["657276", "eda537", "2b383f", "fff299"],
                         haijia_sentry=["e4f1fc", "ee773e", "234064", "79fff8"]).items():
    tex = Image.new("RGB", (64, 96))
    for i, color in enumerate(colors):
        grain(tex, 24*i, (64,24), color)
    ink = ImageDraw.Draw(tex)
    for x in range(4, 60, 8):
        ink.rectangle((x, 9, x+1, 10), "#48565c")
        ink.line((x, 10, x+1, 10), "#b0c4cd")
    if name == "best_sapper":
        for x in range(-6, 64, 6):
            ink.line((x, 34, x+4, 29), "#333b40", width=3)
    tex.save(root / f"textures/entity/{name}.png")

cell = Image.new("RGBA", (32, 32))
d = ImageDraw.Draw(cell)
for rect, c in [((10,1,21,5),"dark"), ((12,2,19,4),"amber"), ((6,4,25,29),"rubber"),
                ((5,7,26,11),"dark"), ((5,23,26,27),"dark"), ((7,6,24,27),"steel"),
                ((8,7,22,26),"dark"), ((9,10,20,23),"rubber"), ((8,6,23,8),"trim"),
                ((8,25,23,26),"copper"), ((21,11,22,22),"amber")]:
    d.rectangle(rect, "#"+palette[c])
for y in range(11,23,3):
    d.rectangle((10,y,18,y+1),"#29bfa9")
    d.line((11,y,16,y),"#9affde")
d.polygon([(16,10),(12,17),(15,17),(14,22),(19,15),(16,15)],"#ffebaf")
cell.save(root / "textures/item/power_cell.png")

parts = []


def box(mat, x,y,z, a,b,c):
    parts.append({"from":[x,y,z], "to":[a,b,c], "faces":{
        face: {"texture":"#"+mat} for face in ("down","up","north","east","south","west")}})


def model(name):
    textures = {k:"starfall_blueprint:block/field_"+k for k in palette}
    textures["particle"] = textures["steel"]
    write("models/block/"+name, {"parent":"minecraft:block/block","textures":textures,"elements":parts})
    parts.clear()


write("models/item/s02", {"parent":"starfall_blueprint:block/s02"})
for on in [False,True]:
    box("dark",1,0,1,15,2,15)
    box("dark",1,14,1,15,16,15)
    box("rubber",2,2,2,14,14,14)
    for x in (0,13):
        for z in (0,13):
            box("steel",x,0,z,x+3,16,z+3)
            for y in (1,13):
                box("amber",x-0.05,y,z-0.05,x+3.05,y+2,z+3.05)
    for x in (3,6.5,10):
        for z in (0.7,13.2):
            box("trim",x+0.03,2,z,x+2.97,14,z+2.1)
            box("dark",x+0.4,3,z-0.1,x+2.6,13,z+2.2)
            for y in range(4,13,2):
                box("lamp" if on or y<8 else "steel",x+0.7,y,z-0.2,x+2.3,y+1,z+2.3)
    for x in (0.5,13.5):
        for y in range(3,14,2):
            box("steel",x,y,3.05,x+2,y+0.96,12.95)
    for x in (4,10):
        box("copper",x,15,4,x+2,16.5,12)
        box("trim",x-0.25,16,6,x+2.25,17,10)
    model("s02_on" if on else "s02")

box("dark",1,0,1,15,2,15)
box("steel",3,2,3,13,6,13)
box("dark",5,6,6,11,10,10)
box("shell",1,8,4,15,16,12)
for front in [True,False]:
    z = 3 if front else 12
    box("dark",2,9,z,14,15,z+1)
    z = 2.8 if front else 12.9
    box("lamp",3,10,z,4,14,z+0.3)
    for y,w in [(10,3),(11.5,5),(13,7)]:
        box("lamp",5,y,z,5+w,y+0.65,z+0.3)
    box("amber",12,10,z,13,11,z+0.3)
for x in (2,12):
    box("amber",x,2,2.7,x+2,5,13.3)
model("outpost_terminal")

box("dark",1,1,3,15,15,16)
box("trim",1.04,1.04,2,14.96,14.96,3)
box("steel",2,2,1,14,14,3)
box("copper",4,4,0.5,12,12,2)
box("rubber",5,5,0.25,11,11,1)
for x in (0,13):
    for y in (0,13):
        box("steel",x,y,1.94,x+3,y+3,16.04)
        box("amber",x+0.8,y+0.8,1.6,x+2.2,y+2.2,2)
for z in range(5,14,2):
    box("copper",0.5,0.5,z,15.5,15.5,z+1.35)
for x in (0,15):
    box("dark",x,6,5,x+1,10,15)
    box("lamp",x-0.05,7.5,7,x+1.05,8.5,13)
model("electric_engine")
