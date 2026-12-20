"""Generate Haijia directional weapon assets. Reuses the field equipment textures."""
from pathlib import Path
import json

resources = Path(__file__).resolve().parents[1] / "src/main/resources"
assets = resources / "assets/starfall_blueprint"
data = resources / "data/starfall_blueprint"
parts = []


def write(root, path, obj):
    (root / (path + ".json")).write_text(json.dumps(obj, indent=2)+"\n", encoding="utf-8")


def box(mat, x,y,z, a,b,c):
    parts.append({"from":[x,y,z], "to":[a,b,c], "faces":{
        face: {"texture":"#"+mat} for face in ("down","up","north","east","south","west")}})


def housing():
    box("dark", 1,1,8,15,15,16)
    for x in [0,12]:
        for y in [0,12]:
            box("shell", x,y,6,x+4,y+4,15.5)
            box("amber", x+0.1,y+0.1,9,x+3.9,y+3.9,10.5)
    for x in [0.2,14.8]:
        box("steel", x,4.1,8,x+1,11.9,15)
        for z in [9,11,13]:
            box("lamp", x-0.1,6,z,x+1.1,10,z+0.6)
    box("steel", 5,15,9,11,15.6,15)
    box("lamp", 6,15.6,10,10,15.8,11)


def finish(name, pattern, key):
    textures = {k:"starfall_blueprint:block/field_"+k for k in
                ["steel","dark","trim","amber","copper","lamp","shell","rubber"]}
    textures["particle"]=textures["steel"]
    model="starfall_blueprint:block/"+name
    write(assets,"models/block/"+name,{"parent":"minecraft:block/block","textures":textures,"elements":parts})
    write(assets,"models/item/"+name,{"parent":model})
    write(assets,"blockstates/"+name,{"variants":{
        "facing="+f:{"model":model,"x":0 if i<4 else 270 if i==4 else 90,"y":90*i if i<4 else 0}
        for i,f in enumerate(["north","east","south","west","up","down"])}})
    item="starfall_blueprint:"+name
    write(data,"recipe/"+name,{"type":"minecraft:crafting_shaped","pattern":pattern,
        "key":{k:{"item":v if ":" in v else "starfall_blueprint:hj_"+v} for k,v in key.items()},
        "result":{"id":item}})
    write(data,"loot_table/blocks/"+name,{"type":"minecraft:block","pools":[
        {"rolls":1,"conditions":[{"condition":"minecraft:survives_explosion"}],
         "entries":[{"type":"minecraft:item","name":item}]}]})
    parts.clear()


housing()
for x in [4.5,11.5]:
    box("steel",x-3,4,3,x+3,12,8)
    box("shell",x-2.5,5,1,x+2.5,11,5)
    box("dark",x-2,6,0.5,x+2,10,1)
    box("lamp",x-1,7,0.3,x+1,9,0.5)
    box("lamp",x-1,12,4,x+1,12.3,7)
box("trim",6,12,6,10,14,9)
box("rubber",6.4,12.3,5.5,9.6,13.7,6)
box("lamp",7,12.6,5.4,9,13.4,5.5)
finish("hj_pulse_laser",["TGT","CLC","IPI"],dict(T="tungsten_ingot",G="minecraft:glass",
       C="coil",L="laser_array",I="minecraft:iron_ingot",P="processor"))

housing()
box("steel",2,2,1,14,14,8)
for z in [2,4,6]:
    box("copper",1.5,1.5,z,14.5,14.5,z+1.1)
for x in (1,12):
    box("shell",x,4,0,x+3,12,8)
for y in (1,12):
    box("shell",4,y,0,12,y+3,8)
box("dark",4,4,0.5,12,12,1)
box("lamp",5,5,0.3,11,11,0.5)
box("trim",6,6,0.2,10,10,0.3)
box("lamp",7,7,0.1,9,9,0.2)
finish("hj_lance_laser",["TLT","GBG","CPC"],dict(T="tungsten_ingot",L="laser_array",
       B="minecraft:redstone_block",G="minecraft:glass",C="coil",P="processor"))

housing()
for x in (1,8.5):
    for y in (1,8.5):
        box("shell",x,y,2,x+6.5,y+6.5,8)
        box("steel",x+0.25,y+0.25,1,x+6.25,y+6.25,2)
        box("rubber",x+0.75,y+0.75,0.7,x+5.75,y+5.75,1)
        box("copper",x+1.75,y+1.75,0.4,x+4.75,y+4.75,0.7)
        box("amber",x+2.5,y+2.5,0.1,x+4,y+4,0.4)
finish("hj_missile_launcher",["TDT","IPI","CBC"],dict(T="tungsten_ingot",D="minecraft:dispenser",
       I="minecraft:iron_ingot",C="coil",B="bus",P="processor"))
