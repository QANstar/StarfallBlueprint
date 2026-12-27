"""Pixel art for the two removable Lingchuan frontline trophies."""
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
