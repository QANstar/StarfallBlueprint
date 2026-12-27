"""Lingdie's double-layer, 2x player-scale pixel skin. UV layout: LingdieRenderer."""
from pathlib import Path
from PIL import Image, ImageDraw

skin = Image.new("RGBA", (128, 192))
draw = ImageDraw.Draw(skin)
colors = dict(
    w="fffdf9", i="f9f1ff", s="ece0ff", l="d8c1ff", m="b599ef", d="9976d4",
    x="7954af", k="563878", n="352447", v="c3a4f8", g="f3cdff", u="ab80fa",
    p="ff93bb", a="ffc0d5", r="de649a", y="ffd584", t="fff3b2", c="ffdaca",
    f="fff1ea", h="ff9da9", b="ffdfed"
)


def pixels(x, y, rows, mirror=False):
    for row, line in enumerate(rows):
        if mirror:
            line += line[::-1]
        for col, ink in enumerate(line):
            if ink != ".":
                draw.point((x+col, y+row), "#"+colors[ink])


def cube(u, v, w, h, depth, tone):
    draw.rectangle((u, v+depth, u+2*(w+depth)-1, v+h+depth-1), "#"+colors[tone])
    draw.rectangle((u+depth, v, u+depth+2*w-1, v+depth-1), "#"+colors[tone])


# Lavender fringe, violet eyes and rose cheeks.
cube(0,0,16,16,16,"v")
pixels(16,16,[
    "vvvvllll","vllllssl","lllssils","ssiiiisi","llslslll","vllvllvl","mvvmmvvm","dmmddmmd",
    "vccccccf","lnnnnnff","lvnwkxwf","smwuudwf","lvwglwwf","lmahafcf","vmfffffp","vdccffff"
],True)
pixels(80,16,[
    "..vvvvlllllv....",".vvlllllslllvv..","vvlllllssllllvv.","llsissliiislsllv",
    "siiwiiisisiisssl","slslsllslslslsll","lvvlvvlvvlvllvlv","lv.vmvl..vlv.vvl",
    "vm..v.m...v...ml","ll............vl","ls............sl","sl............ls",
    "vl............lv","lv............vl","lm............ml",".d............d."
])
for x in (0,32,48):
    pixels(x,16,["vvlllvll","lllsllls","slsslsls","isisisss","slssllsl","vlvvlvll",
                 "vllvvllv","mvmvvlvv","vmvmmvlv","mvvmvmvv","mvmvmmvm","vmvmvmmv",
                 "vvlvlmvl","lllvlllv","glgglllg","bgblgglb"],True)
pixels(16,0,["vvlllsll","vlllslll","lllslsll","llslllss"]*4,True)
cube(0,128,7,7,7,"l")
for x in (0,7,14,21):
    pixels(x,135,["vlllvlv","llsslll","sisissl","lllsllv","vlvlvvm","mvmvmvm","dmvmmmd"])
cube(0,160,6,22,6,"l")
for x in (0,6,12,18):
    pixels(x,166,["vvmmvv","raapph","ppyypp","marpmv","vlvvlv","lsllsl","sissls","lllssl",
                  "vvllvl","mvlvlv","vmlvmv","vvvmvv","lvvllv","lvlllv","glglgl","gglggg",
                  "bggbgb","bbgbbb","gbbbgb","lgbgbl","vlglvg","mlvlmv"])
for x in (100,110):
    pixels(x,162,["...ww...",".w.ww.w.","wiissiww",".wiytiw.",".wityiw.","wwissiiw",
                  ".i.ww.i.","...p.a..","..yp.p..","..t..y.."])

# Scalloped collar, ribbon brooch and a lilac pinafore.
cube(0,32,16,24,8,"l")
pixels(8,40,[
    "wwisfffc","swwisffc","lswwisff","vlwwwwii","vliswwww","vviissww","mvlliiww",
    "mvvlllss","mvvlllvv","mlvllvll","mlvlvlll","vlvlvlll","vlvlvlll","vlvlvlll",
    "dmvmvmvm","xddddddd","rpppppap","paabbbba","ppaapppa","rppppprr","xddddddd",
    "mvvlllvv","mvvlllvl","mmvvlllv"
],True)
pixels(56,44,["..aa....","..pbap.y","...papyw","...rrpyy","....rp.r",
              "....pp.a","...ap..p","...p...."],True)
pixels(32,40,["wwssiiii","swwisssi","lswwwwww","vliiiiii","vlvsssss","vlvlllll",
              "vlvllvvl","vlvllvll","vlvllvll","vlvllvll","vlvllvll","vlvllvll",
              "vlvllvll","vlvllvll","dmvmvmvm","xddddddd","pppppppp","aaaabbbb",
              "pppppppp","rrrrrrrr","xddddddd","mvvlllvv","mvvlllvl","mmvvlllv"],True)
pixels(80,53,["..aaa...","..pbbap.","..pabapb","..rappar","..rpppry","..rpara.",
              "..prr.p.","......ap"],True)
cube(96,32,4,20,1,"p")
for x in (97,102):
    pixels(x,33,["rpar","paap","pbaa","abaa","abap","baap","aapp","aapp","appa","ppaa",
                  "paab","aabb","abba","baap","aapp","papp","pyyp","ytty","pbbp","appa"])
cube(32,160,20,10,12,"v")
for x in (44,76):
    pixels(x,172,["mvlvvmvlvv","vlvlmvlvlm","llvlmllvlv","lsvlvlsslm","slvlvslvlv",
                  "lsllslslls","lyllyllyll","iwssiwssiw","wwwiwwwiww","sisssisssi"],True)
for x in (32,64):
    pixels(x,172,["mvlvvm","vlvlmv","llvlml","lsvlvl","slvlvs","lsllsl","lyllyl","iwssiw","wwwiww","sisssi"],True)

for u in (0,56):
    cube(u,64,6,24,8,"i")
    for x in (u,u+8,u+14,u+22):
        wide=x in (u,u+14)
        pixels(x,72,["isiwww","swwiwi","iwwwii","iisisi","isssis","ssssss","vlvllv","mvlvvm",
                     "dmmmdm","vllvvl","lsslsl"]+["sissii"]*8+["iwiwiw","cfcffc","fffffc","cffffc","ccffcc"])
        if wide:
            pixels(x+6,72,["ii"]*19+["ww","cc","ff","fc","cc"])
cube(92,128,8,11,10,"l")
for x in (92,102,110,120):
    pixels(x,138,["vllv","lsll","slsl","isis","wiwi","iwwi","siss","paap","pyyt","iwwi","wiss"],True)
    if x in (92,110):
        pixels(x+8,138,["lv","ll","sl","si","wi","wi","is","ap","yp","wi","si"])

for u in (0,64):
    cube(u,96,8,24,8,"s")
    for x in (u,u+8,u+16,u+24):
        pixels(x,104,["cccc"]*5+["cffc","appa","issw","wwii","isis","isii","iisi","iiwi","iwww",
                      "wiwi","wiii","mvvv","mppa","xmvv","dmml","mvvv","vlll","ddmm","xkkx"],True)
    pixels(u+40,120,[".aa..aa.",".pbyybp.","..pppp..","...pp..."])

root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/starfall_blueprint"
skin.save(root / "textures/entity/lingdie.png")
