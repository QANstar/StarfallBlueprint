"""Render the Baiwan phase-II pixel art at Minecraft's native UV sizes."""
from pathlib import Path
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/starfall_blueprint/textures"
palette = dict(d="#132638", m="#344963", s="#6791a7", w="#daeef2", h="#fcffff",
               c="#43f4db", b="#4da5ff", p="#c693ff", f="#ff8044", g="#ffe4a0")


def sprite(name, rows, accent="c"):
    img = Image.new("RGBA", (16, 16))
    for y, line in enumerate(rows, (16-len(rows))//2):
        for x, key in enumerate(line, (16-len(line))//2):
            if key != ".":
                img.putpixel((x, y), tuple(bytes.fromhex(palette[accent if key == "x" else key][1:])))
    img.save(root / "item" / ("phase_"+name+".png"))


for school, key in zip(["space", "electric", "quantum", "thermal"], "cbpf"):
    sprite("chip_"+school, [
        "..ddddd..", "..dgsgd..", "..dgsgd..", ".ddddddd.", "dwwhhhhwd", "dwxdddxsd",
        "dsdxxxdmd", "dsdxhxdmd", "dsdxxxdmd", "dmdxxxdmd", "dmmdddmsd", "dwwwxwwsd",
        "dmddxddmd", ".ddddddd."], key)

sprite("grip", ["..........ddd", ".........dxhd", "........dwsmd", ".......dwsmd.",
                "......dmsmd..", ".....dxmmd...", "....dmsmd....", "...dxmmd.....",
                "..dmsmd......", ".dwsmd.......", "dwsmd........", "dxmd.........", "ddd.........."])
sprite("case", ["...dddddddd...", "..dswwwwwwsd..", ".dddddddddddd.", "dwwwhhhhhwwwsd", "dsddddddddddmd",
                "dmdccdppdbbfmd", "dmdccdppdbbfmd", "dmdccdppdbbfmd", "dmmmmmmmmmmmmd", "dwwwwdxxdwwwwd",
                "dmsmmdssdmmsmd", ".dddddddddddd."])
sprite("core", [".....ddd.....","...ddwhwdd...","..dwwdcdwwd..",".dsddpcpddsd.","dwdpccwccpdwd",
                "dwdpchhhcpdwd","dmdpcchccpdmd","dsddpcccpddsd",".dsddpppddsd.","..dwwdcdwwd..",
                "...ddscsdd...",".....ddd....."])
sprite("shard", ["........dd..",".......dpd..","......dwhd..","..dd.dwhpd..","..dpddhppd..",
                 "..dhpdhppd.d","..dwhphppddp",".ddwhphpbdph","dppdpppbdphd","dwpdbpbdppd.",
                 ".dppdbbbpd..","..ddddddd..."])
sprite("beacon", ["......pp......","..p..phhp..p..","..fp..pp..pf..","...d......d...",
                  "..dwd....dwd..","..dsd.pp.dsd..","..dsdphhpdmd..","..dmdppppdmd..",".dwmddddddmwd.",
                  ".dsswffffwssd.","dwwwwddddwwwsd","dmmdmmmmmmddmd",".dddddddddddd."])
sprite("helmet", ["...dddddddd...","..dwhhhhhhwd..",".dwwwwswwwwwd.","dswsssmsssssmd",
                  "dmmddddddddmmd","dcchccccccchcd","dmsddddddddsmd","dwmd......dmwd",
                  "dsmd......dmsd",".dd........dd."])
sprite("chest", [".ddd......ddd.","dwhwd....dwhwd","dwwwsddddswwwd","dsmwwwwwwwwmsd",
                 "ddmdwwccwwdmdd","..dmdchhcdmd..","..dwwdccdwwd..","..dswwddwwsd..",
                 "..dmswwwwsmd..","..dcmdssdmcd..","..dmmdwwdmmd..","...dddddddd..."])
sprite("legs", [".dddddddddd.","dwwwwwwwwwwd","dmccmssmccmd","dswmddddmwsd","dswwd..dwwsd",
                "dsmmd..dmmsd","dcwwd..dwwcd","dswwd..dwwsd","dswmd..dmwsd","dmssd..dssmd",
                "dmmmd..dmmmd",".ddd....ddd."])
sprite("boots", ["..ddd....ddd..",".dwwwd..dwwwd.",".dswwd..dwwsd.",".dcmmd..dmmcd.",
                 ".dswwd..dwwsd.","dwwwwd..dwwwwd","dssmmd..dmmssd","dccccd..dccccd",".dddd....dddd."])


def layer(filename, legs=False, boss=False):
    img = Image.new("RGBA", (64, 64 if boss else 32))
    draw = ImageDraw.Draw(img)

    def box(x, y, width, height, ink):
        draw.rectangle((x,y,x+width-1,y+height-1),palette[ink])

    bright, plate, edge = ("f","m","p") if boss else ("c","w","s")
    if not legs:
        box(0,0,32,16,plate)
        box(0,10,32,5,"d")
        box(0,11,32,1,bright)
        box(9,11,2,1,"h")
        box(13,11,2,1,"h")
        box(10,14,4,2,edge)
        if not boss:
            draw.rectangle((9,12,14,15),fill=(0,0,0,0))
        for x in ([40,32] if boss else [40]):
            y = 48 if x==32 else 16
            box(x,y,16,16,"d")
            box(x,y+3,16,4,plate)
            box(x,y+7,16,1,bright)
            box(x,y+10,16,4,edge)
            box(x+4,y+10,3,3,plate)
    box(16,16,24,16,"d")
    box(16,20,24,6,plate)
    box(16,28,24,2,edge)
    for x in (20,32):
        for i in range(4):
            box(x+i,22+i,8-2*i,1,edge)
            box(x+i,26+i,8-2*i,1,plate)
        box(x+3,23,2,3,bright)
        box(x+3,24,1,1,"h")
    for x,y in ([(0,16),(16,48)] if boss else [(0,16)]):
        box(x,y+(0 if legs or boss else 10),16,16 if legs or boss else 6,"d")
        box(x,y+(4 if legs else 10),16,4,plate)
        box(x,y+(8 if legs else 14),16,1,bright)
        box(x+4,y+10,4,2,edge)
    path=root/filename
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def ceramic():
    img = Image.new("RGB", (192, 64))
    for i, tone in enumerate(("162236","e3f0fc","04b7c4","6dfff6","415773","a2c3dc","ffbb61","0a1023")):
        color=bytes.fromhex(tone)
        for y in range(32):
            for x in range(48):
                shade = 1.13 if y==0 or x==0 else .96 if (x+y)%11==0 else 1-y*.004
                if i==3:
                    shade=1.2
                img.putpixel((x+i%4*48,y+i//4*32),tuple(min(255,round(c*shade)) for c in color))
    for layer_id in (1,2):
        img.save(root / "models" / "armor" / f"phase_weave_layer_{layer_id}.png")


ceramic()
layer("entity/runaway_esper.png",boss=True)
