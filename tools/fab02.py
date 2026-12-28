"""Bake FAB-02 in north-facing coordinates; split geometry at chunk-safe block boundaries."""
from pathlib import Path
import json
from PIL import Image, ImageDraw, ImageFont

ROOT=Path(__file__).resolve().parents[1]/'src/main/resources/assets/starfall_blueprint'
COLORS={'ink':'#111c28','rail':'#40566b','edge':'#90a6b0','shell':'#c6d3d3','orange':'#ee7925',
        'black':'#080f19','teal':'#39e4ee','screen':'#09293d','amber':'#ffd578','white':'#ffffff'}
faces=('north','south','west','east','up','down')
parts=[]

def box(a,b,c,face=None):
    parts.append((a,b,c,face or {}))

def texture():
    folder=ROOT/'textures/block/fab02';folder.mkdir(exist_ok=True)
    for name,color in COLORS.items():
        im=Image.new('RGB',(32,32),color);d=ImageDraw.Draw(im)
        if name not in ('teal','amber','white','black'):
            d.line((0,31,31,31),'#15212e');d.line((0,0,31,0),'#75909c')
            for x in (2,28):
                for y in (3,27):d.rectangle((x,y,x+1,y+1),'#263846')
        im.save(folder/(name+'.png'))
    im=Image.new('RGB',(128,32),'#101d2a');d=ImageDraw.Draw(im)
    d.rectangle((2,3,6,28),'#ff8627');d.text((12,2),'BEST',font=ImageFont.load_default(size=22),fill='#f2f6ee');d.text((71,9),'FAB-02',font=ImageFont.load_default(size=14),fill='#ff993f');im.save(folder/'badge.png')
    im=Image.new('RGB',(48,32),'#092230');d=ImageDraw.Draw(im)
    for x in range(3,45,4):d.line((x,3,x,28),'#123b4e')
    for y in range(3,29,4):d.line((3,y,44,y),'#123b4e')
    for r in (5,10):d.ellipse((15-r,15-r,15+r,15+r),outline='#36e3de')
    for i,n in enumerate((16,12,8,14,6)):d.rectangle((27,5+4*i,27+n,6+4*i),'#f68c32' if i==2 else '#52d9ef')
    im.save(folder/'terminal.png')
    im=Image.new('RGB',(32,16),'#19202a');d=ImageDraw.Draw(im)
    for x in range(-16,33,12):d.polygon([(x,0),(x+6,0),(x+16,15),(x+10,15)],'#efa12c')
    im.save(folder/'hazard.png')

def geometry():
    box((1,0,1),(31,4,31),'ink');box((.12,3,.12),(31.88,5,31.88),'rail');box((1,5,1),(31,5.4,31),'black')
    for x in (0,26):
        for z in (0,26):
            box((x,0,z),(x+6,1,z+6),'black');box((x,1,z),(x+6,4.5,z+6),'orange')
            box((x+.5,4,z+.5),(x+5.5,8,z+5.5),'rail');box((x+1,8,z+1),(x+5,24,z+5),'ink')
            box((x+1,24,z+1),(x+5,29,z+5),'orange');box((x,28,z),(x+6,31,z+6),'shell')
            for dx in (1.2,4):box((x+dx,8,z+.65),(x+dx+.7,24,z+1.1),'edge')
            box((x+2.5,9,z+.7),(x+3.5,21,z+1),'teal');box((x+1,22,z+.52),(x+5,24,z+1),'rail',{'north':'hazard'})
    for x in (0,29):
        box((x+.08,27,6),(x+2.92,31,26),'rail');box((x,28,6),(x+3,30,26),'shell')
        box((x,4,6),(x+3,6,26),'shell')
        for z in range(8,25,2):box((x,.6,z),(x+3,3.7,z+1),'rail')
    box((6,28,1),(26,31,4),'ink');box((6,29,.6),(26,31,1),'orange')
    box((6,27.8,.2),(18,31.7,.6),'ink',{'north':'badge'})
    box((6,27,27),(26,31,31),'shell');box((5,6,28),(27,8,31),'rail')
    for z in (11,20):
        box((2,28,z),(30,29,z+1),'edge');box((2,29,z-1),(30,30,z+2),'ink')
    for x in (6,22):
        box((x,8,28),(x+4,27,30),'ink');box((x+1,7,27.5),(x+3,26,28),'orange')
        for y in range(9,26,4):box((x,y,27),(x+4,y+.6,31),'rail')
    box((5,.8,.5),(27,4.9,1),'black');box((6,1,0),(14,5,1),'rail',{'north':'terminal'})
    for x in range(16,26,2):box((x,.8,0),(x+1,4,1),'edge')
    for i,(w,d) in enumerate(((24,16),(20,20),(16,24))):
        box((16-w/2,5.4,16-d/2),(16+w/2,5.8+.01*i,16+d/2),'orange')
        box((16-w/2+.3,5.8,16-d/2+.3),(16+w/2-.3,6+.01*i,16+d/2-.3),'ink')
    for i in range(8,25,4):
        box((i,6,7),(i+.09,6.05,25),'rail');box((7,6,i),(25,6.06,i+.09),'rail')
    for x in (6,23):
        for z in (6,23):box((x,6,z),(x+3,6.2,z+1),'teal')

def save(path,data):
    elements=data.pop('elements',None)
    text=json.dumps(data,ensure_ascii=False,indent=2)
    if elements:
        text=text[:-2]+',\n  "elements": [\n    '+',\n    '.join(json.dumps(e,separators=(',',':')) for e in elements)+'\n  ]\n}'
    (ROOT/path).write_text(text+'\n',encoding='utf8',newline='\n')

def model(index):
    anchor=[16*(index>>i&1) for i in (0,2,1)] if index>=0 else [0,0,0]
    elements=[]
    for a,b,c,paint in parts:
        start=[max(0,v-o) for v,o in zip(a,anchor)] if index>=0 else [v/2 for v in a]
        end=[min(16,v-o) for v,o in zip(b,anchor)] if index>=0 else [v/2 for v in b]
        if any(l>=r for l,r in zip(start,end)):continue
        sides={}
        for face in faces:
            uv=[0,0,16,16]
            if face=='north' and paint and index>=0:
                uv=[16*(b[0]-end[0]-anchor[0])/(b[0]-a[0]),0,16*(b[0]-start[0]-anchor[0])/(b[0]-a[0]),16]
            sides[face]=dict(texture='#'+paint.get(face,c),uv=uv)
        elements.append(dict(**{'from':start,'to':end},faces=sides))
    textures={k:'starfall_blueprint:block/fab02/'+k for k in [*COLORS,'terminal','badge','hazard']};textures['particle']=textures['rail']
    return dict(parent='minecraft:block/block',textures=textures,elements=elements)

if __name__=='__main__':
    texture();geometry();variants={}
    for i in range(8):
        key='block/fab02_'+str(i);save('models/'+key+'.json',model(i))
        for rot,facing in enumerate(('north','east','south','west')):
            variants[f'facing={facing},part={i}']=dict(model='starfall_blueprint:'+key,y=90*rot)
    save('blockstates/best_workbench.json',dict(variants=variants))
    save('models/block/best_workbench.json',model(-1))
