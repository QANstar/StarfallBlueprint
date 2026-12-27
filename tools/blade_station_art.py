"""Two-block Nightwatch workshops. Model coordinates face south; X runs along the rail."""
from pathlib import Path
import json
from random import Random
from PIL import Image

res = Path(__file__).resolve().parents[1] / 'src/main/resources'
assets = res / 'assets/starfall_blueprint'
data = res / 'data/starfall_blueprint'
mod = 'starfall_blueprint:'
rng = Random(346)

def write(path, value):
    path.write_text(json.dumps(value, separators=(',', ':'))+'\n', encoding='utf-8')

# Forged steel, black lacquer, brass, enamel, ceramics and the two heat colours.
colors = ['12131c','272934','4d5666','a5b2bd','9c6029','e2b86b','712031','c23536',
          '163d49','23697a','48d8cf','c4fff2','b13012','ff6a18','ffce53','efe1be']
atlas = Image.new('RGB',(64,64))
for i,c in enumerate(colors):
    base = bytes.fromhex(c)
    for y in range(16):
        brush = rng.randint(-5,5)
        for x in range(16):
            delta = brush + rng.randint(-4,4) + (21 if y==0 or x==0 else -18 if x==15 or y==15 else 0)
            atlas.putpixel((i%4*16+x,i//4*16+y),tuple(max(0,min(255,v+delta)) for v in base))
atlas.save(assets/'textures/block/blade_workshop.png')

def build(forge):
    key = 'blade_tempering' if forge else 'blade_bench'
    dark,bright,glow = (6,13,14) if forge else (8,10,11)
    pieces=[]
    def box(x,y,z,w,h,d,color):
        pieces.append((x,y,z,w,h,d,color))
    # Split feet, bronze tie rods, recessed cabinet and three broad slab layers.
    for x in (1,25):
        box(x,0,.75,6,1.75,14.5,0)
        box(x+.4,1.75,1,5.2,.65,14,4)
        for z in (1,11):
            box(x+1,2.4,z,4,10,4,1)
            box(x+1.5,3,z-.15,3,7,4.3,dark)
            box(x+2.6,4,z-.25,.8,5,4.5,bright)
            box(x+.5,10,z-.4,5,1.3,4.8,2)
    box(5,2.4,2.5,22,9,10.5,0)
    box(4,2.4,2,24,.85,12,2)
    box(.5,11.3,.5,31,1.5,15,1)
    box(0,12.8,0,32,.45,16,5)
    box(0,13.25,0,32,1.25,16,0)
    box(.6,14.5,.5,30.8,.55,15,2)
    box(2,15.05,2,28,.3,12,1)
    for x in (1,28):
        box(x,12.45,-.05,3,2.2,16.1,4)
        for y in (4,9):
            box(x+1,y,15.1,1,1,.4,5)
    for z in (1,14):
        box(5,15.08,z,22,.18,.47,bright)
    for x in (7,24):
        box(x-1,15.35,3,2,1,9,4)
        for z in (4.6,9.4):
            box(x-.65,16.35,z-1.6,1.3,1.6,3.2,0)
            box(x-.8,17.95,z-1.5,1.6,.4,3,5)
            for dz in (-1.6,1):
                box(x-.5,18.35,z+dz,1,1.45,.6,dark)
    if forge:
        # Furnace mouth with a separate raised grate, side bellows and an overhead power hammer.
        box(9,3.5,13,14,7.5,1,4)
        box(10,4,14,12,6,.3,12)
        box(11,4.3,14.3,10,4,.22,13)
        for x in range(11,21,2):
            box(x,4.4,14.54,1,rng.uniform(1.7,4.4),.22,14)
        for x in range(10,23,2):
            box(x-.27,3.6,14.85,.54,6.75,.53,0)
        for x in (6,23):
            for y in (4,6,8):
                box(x,y,13,3,1,1.7,2)
        box(13,15.4,1,6,12,3,0)
        box(14,17,.7,4,9,3.6,6)
        box(12,26,1,8,2.5,10,2)
        box(12,26.6,1,8,.7,10.1,5)
        box(14.5,23.5,7,3,2.5,3,3)
        box(13,21.9,6,6,1.6,5,1)
        box(13.4,21.5,6.5,5.2,.4,4,13)
        for x in (3,26):
            box(x,15.35,1,3,6,2,1)
            box(x+.4,16,3,2.2,4,.2,13)
            box(x-.2,21.35,.8,3.4,.6,2.4,5)
        for z in (6,7,8,9,10):
            box(11,15.4,z,10,.25,.65,13 if z%2 else 14)
    else:
        for x in (6,17):
            for y in (3.7,7.4):
                box(x,y,13,9,3.2,1,8)
                box(x+.3,y+.25,14,8.4,2.7,.2,1)
                box(x+3,y+1.2,14.2,3,.65,.55,5)
        # Lacquered tool rail, five suspended files and a small ceramic whetstone.
        for x in (2,28):
            box(x,15.35,1,2,7,2,0)
            box(x,20.5,.75,2,.8,2.5,5)
        box(1,21.8,1,30,1.3,2,8)
        box(1,23.1,.8,30,.35,2.4,5)
        box(4,22.1,3,24,.45,.2,10)
        for x in (5,8,11,21,24):
            box(x,17,3,1,4,.65,3)
            box(x-.2,20,2.9,1.4,2.6,.85,6)
            box(x-.2,20,3.75,1.4,.4,.1,5)
        box(13.5,16,2.9,5,6,1,0)
        box(14,16.5,3.9,4,5,.2,4)
        box(15.5,17,4.1,1,4,.2,11)
        box(12,15.4,11,8,.45,2,15)
    for x in (1,26):
        box(x,14,15.98,5,.35,.09,glow)

    def output(left,right,scale=1,offset=0):
        elements=[]
        for x,y,z,w,h,d,c in pieces:
            a,b=max(x,left),min(x+w,right)
            if b<=a: continue
            u,v=c%4*4,c//4*4
            face={'texture':'#metal','uv':[u,v,u+4,v+4]}
            elements.append({'from':[round(a*scale+offset,3),round(y*scale,3),round(z*scale+8*(1-scale),3)],
                             'to':[round(b*scale+offset,3),round((y+h)*scale,3),round((z+d)*scale+8*(1-scale),3)],
                             'faces':dict.fromkeys(['up','down','north','east','south','west'],face)})
        return {'textures':{'metal':mod+'block/blade_workshop','particle':'#metal'},'elements':elements}

    variants={}
    for side,model in [('left',output(0,16)),('right',output(16,32,offset=-16)),('single',output(0,32,.5))]:
        name=key if side=='single' else key+'_'+side
        write(assets/f'models/block/{name}.json',model)
        for facing,rotation in [('south',0),('west',90),('north',180),('east',270)]:
            variants[f'facing={facing},side={side}']={'model':mod+'block/'+name,'y':rotation}
    write(assets/f'blockstates/{key}.json',{'variants':variants})
    write(assets/f'models/item/{key}.json',{'parent':mod+'block/'+key,'display':{
        'gui':{'rotation':[23,-31,0],'translation':[0,1,0],'scale':[.83]*3},
        'thirdperson_righthand':{'rotation':[25,45,0],'translation':[0,2,0],'scale':[.55]*3}}})

for forge in (False,True):
    build(forge)
