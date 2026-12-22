"""Bake Best chassis, drones and terminal sprites from any directory with Pillow."""
from PIL import Image, ImageDraw, ImageOps
from hangar_art import bake

W, S, T, D, A, Y, B, R = '#efffff', '#a8cedb', '#53738b', '#102237', '#54f9db', '#ffc266', '#70bfff', '#ff8179'

def new(n=16):
    global im, d
    im = Image.new('RGBA', (n, n))
    d = ImageDraw.Draw(im)

def box(c, *p): d.rectangle(p, c)
def line(c, *p): d.line(p, c)
def poly(c, *p): d.polygon(p, c)
def ring(c, *p): d.ellipse(p, outline=c)

# Compact navigation and status marks; the atlas baker adds relief and outlines.
icons = []
def save():
    icons.append(im.copy())
    new()

new()
for x,y in [(3,4),(6,2),(9,3),(12,5)]:
    box(S,x,y,x+1,9);box(W,x,y,x+1,y+2)
box(T,3,9,12,11);box(W,2,8,4,10);box(A,5,12,11,13);save()
for i in range(2):
    line(W,2,3+i,12,13+i);line(S,3,2+i,13,12+i)
box(T,1,5,5,6);box(A,4,2,6,5);line(A,3,13,12,4);line(A,2,12,11,3);box(W,10,2,13,4);save()
ring(W,3,3,12,12);box(R,7,7,8,8)
for i in (1,10): box(S,i,7,i+4,8);box(S,7,i,8,i+4)
save()
box(S,7,1,8,5);box(Y,5,4,10,6);line(W,8,7,8,9,10,10,10,12,9,13,6,13,5,12,5,10);line(A,6,10,6,12,9,12);save()
for i,c in [(6,T),(3,S),(0,A)]:
    poly(c,1,5+i,7,2+i,14,5+i,7,8+i);line(D,2,6+i,7,9+i,13,6+i)
save()
for j in range(2):
    poly(W,1,2,7,6,7,12,5,10,5,7,2,6);poly(A,1,8,4,9,4,11,2,10);line(T,6,12,6,14)
    im=ImageOps.mirror(im);d=ImageDraw.Draw(im)
save()
box(S,1,2,14,11);box(D,2,3,13,10);line(A,4,5,6,7,4,9);line(W,8,9,11,9);box(T,5,12,10,13);save()
for x in (1,9):
    box(W,x,3,x+5,11);box(T,x,12,x+5,12);line(D,x+1,5,x+4,5);line(T,x+1,7,x+3,7)
box(A,7,4,8,13);save()
d.arc((1,2,14,15),155,385,W,2);line(A,7,10,11,5);box(A,6,9,8,11);line(T,4,13,11,13);save()
for heavy in (False,True):
    poly(T,2,13,5,4,11,10);poly(W,2,13,5,4,8,7);line(D,4,8,7,11);line(T,3,10,5,12)
    poly(Y if heavy else A,4,4,7,1,14,8,11,11);line(W,7,1,14,8);line(D,5,4,11,10);line(T,9,1,14,6)
    if heavy: box(Y,1,2,2,6);box(Y,3,1,5,2)
    save()
    poly(S,2,7,7,2,13,4,13,6,7,5,5,8);poly(T,2,7,6,7,10,12,8,14,3,13);poly(Y if heavy else A,2,7,5,8,8,12,3,11);line(W,2,12,8,13,11,11);box(W,11,3,13,4)
    if heavy: line(Y,9,8,13,8,13,11);line(Y,4,14,8,14)
    save()
poly(W,4,9,11,2,14,1,13,5,7,11);line(B,6,10,13,3);line(S,2,13,5,10);line(Y,3,8,8,13);save()
for x in (2,6,10):
    poly(S,x,10,x,5,x+2,2,x+2,10);box(Y,x,11,x+2,12);line(W,x,6,x,9)
save()
ring(S,2,2,13,13);ring(W,3,3,12,12);line(R,1,7,14,7);line(R,7,1,7,14);box(W,7,7,8,8);save()
for j,c in [(-3,B),(3,B),(0,W)]:line(c,2,12+j,12,2+j)
box(A,3,9,6,12);box(W,4,10,5,11);save()
for size,c in [(7,Y),(5,R),(2,W)]:
    s=size;poly(c,8,8-s,9,6,8+s,8-s,10,7,8+s,8,10,9,8+s,8+s,9,10,8,8+s,7,10,8-s,8+s,6,9,8-s,8,6,7,8-s,8-s,7,6)
save()
# 18..31  slot, maintenance, packaging, transfer, bar, navigation, component actions
for x in (2,11):
    for y in (2,11):box(S,x,y,x+2,y+2)
save()
poly(S,1,13,9,5,11,7,3,14);poly(W,7,6,7,3,10,1,11,1,9,4,11,6,14,3,14,6,12,8,9,8);box(A,2,11,4,13);save()
poly(T,2,5,7,7,7,14,2,11);poly(S,8,7,13,5,13,11,8,14);poly(W,2,4,8,1,13,4,8,6);line(A,5,6,5,10);line(D,5,3,10,5);save()
box(S,2,9,3,13);box(S,12,9,13,13);box(W,4,12,11,13);box(A,7,1,8,8);poly(A,4,6,11,6,8,10,7,10);save()
for x in (1,6,11):
    box(A if x==6 else S,x,5,x+3,11);box(D,x+1,6,x+2,10)
box(A,6,3,9,3);save()
for rev in (False,True):
    for j in (0,1): line(A,6,3+j,2,7+j,6,11+j);line(W,3,7+j,13,7+j)
    if rev: im=ImageOps.mirror(im)
    save()
for j in (0,1):line(A,2,8+j,6,12+j,14,4+j)
save()
d.arc((2,2,13,13),190,500,W,2);poly(A,1,2,6,7,1,7);save()
for i in (0,1):line(R,3,3+i,12,12+i);line(R,12,3+i,3,12+i)
save()
for sign in (True,False):
    d.rectangle((2,2,13,13),outline=S);box(A if sign else R,4,7,11,8)
    if sign:box(A,7,4,8,11)
    save()
for i in (1,5,9):poly(S if i==5 else A,2,i+3,7,i,13,i+3,13,i+4,7,i+2,2,i+4)
save()
box(S,2,3,13,12);box(D,4,5,11,10);box(A,6,6,9,9)
for i in (4,7,10):box(W,i,1,i+1,2);box(W,i,13,i+1,14)
save()
# 32..47 chassis, hardware, energy and diagnostics
for c in (A,B,Y):
    poly(S,1,8,2,4,5,4,6,10,3,10,3,8);poly(W,14,8,13,4,10,4,9,10,12,10,12,8)
    box(T,5,5,10,10);box(W,6,2,9,4);box(D,6,4,9,5);line(c,6,4,9,4);poly(c,5,7,10,7,8,9,7,9)
    for x in (4,9):box(S,x,11,x+2,13);box(c,x,13,x+2,13)
    if c!=A:line(c,2,1,4,4);line(c,13,1,11,4)
    if c==Y:box(Y,2,9,3,12);box(Y,12,9,13,12)
    save()
poly(S,2,3,7,1,13,3,12,10,8,14,3,10);poly(D,4,4,7,3,11,4,10,9,8,12,5,9);poly(A,7,5,9,5,8,10);save()
poly(Y,9,1,3,9,7,9,6,14,13,6,9,6);line(W,9,1,4,8);save()
poly(W,6,2,12,2,8,8,9,11,12,12,12,13,4,13,4,10,6,8,4,6);box(T,5,6,9,8);box(A,6,6,7,7);line(A,4,3,2,6,2,8);save()
for x in (1,10):box(W,x,3,x+4,4);box(T,x+2,5,x+2,8);box(A,x,10,x+2,10)
poly(S,2,7,13,7,10,11,5,11);box(D,6,8,9,10);box(A,7,8,8,9);save()
for i,c in [(1,W),(4,S),(6,A)]: d.arc((i,i,15-i,15-i),210,330,c,2)
box(A,7,9,8,13);box(S,5,13,10,13);save()
for j in (0,1,2):
    line(W,7+j,2,7+j,13);line(S,2,4+j,13,11+j);line(A,2,11+j,13,4+j)
save()
for x,c in [(1,T),(5,S),(9,A)]:poly(c,x,3,x+2,3,x+5,8,x+2,13,x,13,x+3,8)
save()
box(S,2,2,13,12);box(D,3,3,12,11);line(A,1,8,5,8,6,5,8,10,10,7,14,7);save()
for c in (R,A):
    d.arc((2,2,13,13),-65,245,c,2);box(W,7,1,8,8)
    if c==R:line(R,2,13,13,2)
    save()
poly(S,2,2,6,4,9,4,13,2,12,9,10,13,9,13,9,9,6,9,6,13,5,13,3,9);box(D,5,6,10,8);box(A,6,6,9,7);save()
for c in (A,B):
    for i in range(3):line(c,2,3+i*4,5,3+i*4,8,7,13,7)
    box(W,10,5,13,9);box(D,11,6,12,8);save()
# 48..59  upgrade badges
for i,k in enumerate([11,41,36,15,35,40,3,5,4,2,45,40]):
    c = [A,B,Y,S][i//3];box(T,1,3,14,12);box(D,3,2,12,13);box(c,3,1,12,2);box(c,3,13,12,14)
    im.alpha_composite(icons[k].resize((10,10),Image.Resampling.NEAREST),(3,3));save()
assert len(icons) == 60
bake(icons)
