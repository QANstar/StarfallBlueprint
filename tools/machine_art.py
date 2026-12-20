"""32px machine sprites. Keep the working part large enough to read at 16px."""
from math import cos, sin, tau
from PIL import Image, ImageDraw, ImageFilter

INK = '#121322'
WHITE = '#ffffed'
# Shadow, body, bevel
STEEL = ('#262e40','#505d76','#9aaec2')
IRON = ('#526079','#a7b5c7','#edf7f9')
BRASS = ('#8a4519','#f6a124','#ffeb79')
WOOD = ('#582620','#aa552b','#f8a958')
RED = ('#761934','#d83634','#ff8660')
BLUE = ('#163069','#2373c8','#66d9ff')
TEAL = ('#095062','#12acaa','#7affef')
GREEN = ('#174932','#43ac3c','#bbf35b')
PURPLE = ('#422275','#944cde','#e7a2ff')
HOT = ('#b12414','#ff6c13','#ffe444')


def machine_icon(k):
    image = Image.new('RGBA',(32,32))
    d = ImageDraw.Draw(image)

    def box(m,x,y,r,b):
        d.rectangle((x,y,r,b),m[1],INK)
        if r-x>2 and b-y>2:
            d.line((x+1,b-1,r-1,b-1,r-1,y+1),m[0])
            d.line((x+1,b-2,x+1,y+1,r-2,y+1),m[2])
            d.point((x+1,y+1),WHITE)

    def poly(m,*pts):
        d.polygon(pts,m[1],INK)
        d.line(pts[:4],m[2])

    def disk(m,x,y,r):
        bounds=(x-r,y-r,x+r,y+r)
        d.ellipse(bounds,m[0],INK)
        d.ellipse((x-r+1,y-r+1,x+r-1,y+r-2),m[1])
        d.arc((x-r+1,y-r+1,x+r-1,y+r-1),150,310,m[2],2)

    def rod(m,x,y,u,v,w=4):
        d.line((x,y,u,v),INK,w+2)
        d.line((x,y,u,v),m[1],w)
        d.line((x,y-1,u,v-1),m[2])

    def stand(m=STEEL):
        box(STEEL,5,24,11,29)
        box(STEEL,20,24,26,29)
        box(m,2,22,29,27)
        for x in (5,25):
            d.rectangle((x,24,x+1,25),INK)

    def gear(m,x,y,r,teeth=8):
        for i in range(teeth):
            angle=tau*i/teeth
            u,v=x+round((r-1)*cos(angle)),y+round((r-1)*sin(angle))
            box(m,u-2,v-2,u+2,v+2)
        disk(m,x,y,r-1)
        disk(STEEL,x,y,r//2)
        d.rectangle((x-1,y-1,x+1,y+1),BRASS[2])

    def gem(m,x,y,r):
        poly(m,x-r,y,x,y-r,x+r,y,x,y+r)
        d.polygon((x,y-r+2,x+r-1,y,x,y+ r-1),m[0])
        d.polygon((x-r+1,y,x,y-r+1,x,y),m[2])
        d.line((x-1,y-1,x+1,y+1),WHITE,2)

    def fire(x,y,r):
        d.polygon((x-r,y-2,x-r+1,y-r-2,x-2,y-r,x,y-2*r-1,
                   x+3,y-r,x+r,y-r-2,x+r,y-2,x+2,y,x-2,y),HOT[1])
        d.polygon((x-r+2,y-2,x,y-r-2,x+r-2,y-2,x+1,y,x-1,y),HOT[2])
        d.line((x,y-3,x,y-1),WHITE,2)

    def bolt(x,y):
        coords=[(3,-9),(-7,2),(-1,2),(-4,10),(7,-3),(1,-3)]
        pts=[(x+i,y+j) for i,j in coords]
        d.line(pts+[pts[0]],INK,4)
        d.polygon(pts,BRASS[2])
        d.line((x-5,y+1,x,y-5),WHITE,2)

    def drop(x,y,r):
        disk(BLUE,x,y,r)
        d.polygon((x-r+1,y-2,x,y-2*r,x+r-1,y-2),BLUE[1])
        d.line((x-r+2,y,x-1,y-r),WHITE,2)

    def tank(m,x,y,r,b):
        box(STEEL,x,y,r,b)
        d.rectangle((x+2,y+3,r-2,b-2),INK)
        d.rectangle((x+2,y+8,r-2,b-3),m[1])
        d.line((x+2,y+8,r-2,y+8),m[2],2)
        d.line((x+3,y+4,x+3,b-5),WHITE)
        box(IRON,x-1,y-1,r+1,y+3)
        box(IRON,x-1,b-3,r+1,b+1)

    def leaf(x,y):
        poly(GREEN,x,y,x-8,y-1,x-10,y-7,x-4,y-6)
        poly(GREEN,x,y,x+2,y-8,x+10,y-10,x+8,y-3)
        d.line((x-6,y-4,x,y,x+6,y-6),GREEN[2],2)
        d.line((x,y,x,y+5),GREEN[1],3)

    def robot_arm(m):
        rod(m,6,22,6,9,5)
        rod(m,6,9,16,4,5)
        rod(m,16,4,23,8)
        disk(STEEL,6,9,4)
        disk(IRON,16,4,3)
        d.line((20,14,20,11,23,9,26,11,26,14),INK,3)
        d.line((20,13,20,11,23,9,26,11,26,13),IRON[2])

    if k=='press':
        for x in (4,23):
            box(IRON,x,6,x+4,25)
        stand()
        box(IRON,12,2,19,15)
        box(BRASS,2,5,29,11)
        for x in (6,13,20):
            d.line((x,9,x+3,6),INK,3)
        box(STEEL,9,14,22,18)
        d.rectangle((1,20,30,22),WOOD[1],INK)
        d.line((2,20,29,20),WOOD[2])
    elif k=='crusher':
        stand(RED)
        poly(IRON,2,4,29,4,22,17,9,17)
        box(STEEL,2,3,29,7)
        for x in (9,22):
            gear(IRON,x,16,7)
        d.rectangle((10,25,21,27),INK)
        for x in (11,16,19):
            d.rectangle((x,26,x+1,28),IRON[1])
    elif k=='auto_stonecutter':
        gear(IRON,16,14,12,12)
        disk(BRASS,16,14,4)
        stand(WOOD)
        box(STEEL,1,19,30,23)
        box(IRON,2,13,10,19)
        d.line((6,14,8,16,6,18),STEEL[1])
    elif k=='auto_smith':
        stand(WOOD)
        poly(STEEL,2,13,28,13,28,18,21,18,20,22,24,24,8,24,12,21,11,18,6,17)
        d.line((3,14,27,14),IRON[2],2)
        rod(WOOD,16,6,29,16)
        poly(IRON,9,7,14,1,22,7,17,13)
        for x,y in ((6,10),(18,11),(24,9)):
            d.line((x,y,x+1,y-2),HOT[2],2)
    elif k in ('auto_furnace','auto_blast_furnace','auto_smoker','alloy_furnace','lc_alloy_forge','g01'):
        if k=='auto_furnace':
            for x in (2,16):
                box(STEEL,x+4,3,x+10,12)
                box(IRON,x+3,2,x+11,6)
                box(IRON,x,9,x+13,27)
                d.rectangle((x+2,12,x+11,14),INK)
                d.rectangle((x+2,16,x+11,25),INK)
                fire(x+6,24,4)
        elif k=='auto_blast_furnace':
            for x in (3,23):
                box(STEEL,x,8,x+5,25)
                box(BRASS,x-1,12,x+6,16)
            poly(STEEL,9,4,22,4,22,10,26,18,22,28,9,28,5,18,9,10)
            box(IRON,7,2,24,6)
            box(RED,7,10,24,14)
            box(STEEL,7,15,24,26)
            for x in (10,15,20):
                d.rectangle((x,17,x+2,24),HOT[1])
                d.rectangle((x,21,x+2,24),HOT[2])
        elif k=='auto_smoker':
            for x in (10,16,22):
                rod(IRON,x,9,x-2,5,2)
                rod(IRON,x-2,5,x,2,2)
            box(WOOD,4,9,27,28)
            for y in (10,23):
                box(STEEL,2,y,29,y+4)
            d.rectangle((7,14,24,22),INK)
            rod(WOOD,11,19,18,17,5)
            d.line((19,17,23,18),WHITE,3)
            d.line((11,17,15,16),HOT[1],2)
        elif k=='g01':
            box(STEEL,6,2,13,15)
            box(IRON,4,2,15,6)
            box(WOOD,3,10,27,28)
            box(STEEL,5,13,19,26)
            fire(12,25,6)
            bolt(23,15)
        else:
            alloy=k=='alloy_furnace'
            m=BRASS if alloy else PURPLE
            stand(m)
            for x,c in ((2,IRON),(17,WOOD if alloy else BLUE)):
                box(c,x,3,x+12,8)
                d.line((x+5,9,x+9 if x<15 else x+3,14),HOT[2],3)
            poly(STEEL,3,12,28,12,23,25,8,25)
            d.line((5,13,26,13),HOT[1],3)
            if alloy:
                fire(15,24,5)
            else:
                gem(PURPLE,16,18,7)
    elif k=='auto_brewer':
        stand(WOOD)
        box(BRASS,14,2,17,23)
        box(BRASS,5,5,26,9)
        for x,m in ((7,PURPLE),(24,RED),(15,BLUE)):
            box(IRON,x-2,10,x+2,18)
            disk(m,x,20 if x!=15 else 23,6)
            d.line((x-3,20,x-1,18),WHITE,2)
    elif k=='autocrafter':
        box(WOOD,3,4,25,27)
        for x in (6,12,18):
            for y in (7,13,19):
                box(BRASS,x,y,x+5,y+5)
        gear(IRON,22,21,8)
    elif k in ('preparation_bench','best_workbench','lc_parts_fabricator','blueprint_builder','hj_assembler'):
        for x in (4,22):
            box(WOOD,x,20,x+5,29)
        box(WOOD,2,18,29,23)
        if k=='preparation_bench':
            box(WOOD,3,7,27,11)
            poly(IRON,3,14,17,14,14,21,6,21)
            gem(TEAL,10,11,5)
            rod(IRON,20,17,26,3,4)
            disk(BRASS,20,17,3)
        elif k=='best_workbench':
            rod(IRON,7,20,19,8,5)
            disk(IRON,21,7,6)
            d.polygon((20,1,20,8,28,8,29,1), (0,0,0,0))
            gear(BRASS,10,19,7)
        elif k=='blueprint_builder':
            box(BLUE,3,3,25,20)
            d.line((6,12,14,6,21,12,19,12,19,17,8,17,8,12),WHITE,2)
            d.line((13,17,13,14,15,14,15,17),WHITE)
            rod(BRASS,19,22,29,9,3)
        else:
            robot_arm(RED if k=='lc_parts_fabricator' else BLUE)
            if k=='lc_parts_fabricator':
                gear(IRON,21,20,6)
            else:
                box(BLUE,10,15,29,21)
                box(BRASS,17,12,22,23)
    elif k=='recycler':
        stand(GREEN)
        poly(STEEL,2,9,29,9,25,25,6,25)
        box(GREEN,1,6,30,10)
        for i in range(3):
            pts=[]
            for x,y in ((-6,-4),(-2,-10),(3,-10),(3,-13),(9,-8),(3,-3),(3,-6),(0,-6),(-2,-3)):
                a=tau*i/3
                pts.append((16+round(x*cos(a)-y*sin(a)),16+round(y*cos(a)+x*sin(a))))
            d.polygon(pts,GREEN[2],INK)

    elif k=='g02':
        box(IRON,14,11,17,29)
        box(STEEL,9,26,22,29)
        for pts in ((14,13,11,2,16,1,17,12),(17,12,29,13,27,18,16,16),(14,14,16,17,6,26,3,22)):
            poly(IRON,*pts)
        disk(BLUE,15,14,4)
        disk(IRON,15,14,2)
    elif k=='g03':
        disk(WOOD,15,15,12)
        d.ellipse((6,6,24,24),(0,0,0,0),INK)
        for i in range(8):
            a=tau*i/8
            x,y=round(12*cos(a)),round(12*sin(a))
            rod(WOOD,15,15,15+x,15+y,2)
            box(WOOD,13+x,13+y,17+x,17+y)
        disk(BRASS,15,15,4)
        for y,c in ((25,BLUE[2]),(28,BLUE[1])):
            d.line((2,y,8,y-2,15,y,22,y-2,29,y),c,3)
    elif k=='g04':
        box(STEEL,13,15,18,28)
        box(IRON,7,26,24,29)
        poly(BLUE,6,8,30,8,25,23,1,23)
        for x in (7,13,19,25):
            d.line((x,9,x-4,22),BLUE[2])
        d.line((4,15,27,15),WHITE)
        for i in range(8):
            x,y=round(6*cos(i*tau/8)),round(6*sin(i*tau/8))
            d.line((8+x,8+y,8,8),BRASS[2],2)
        disk(BRASS,8,8,5)
    elif k=='g05':
        box(STEEL,18,4,25,28)
        box(IRON,17,3,26,7)
        tank(GREEN,3,6,18,28)
        bolt(21,16)
    elif k=='g06':
        stand()
        poly(STEEL,2,9,29,9,24,26,7,26)
        d.polygon((4,11,27,11,24,18,21,14,19,15,17,23,14,23,13,15,6,17),HOT[1])
        d.line((5,12,26,12),HOT[2],3)
        for x in (8,14,21):
            d.line((x,8,x+2,4),HOT[1],2)
        bolt(23,16)
    elif k=='g07':
        for y,m in ((15,WOOD),(20,RED),(25,HOT)):
            box(m,2,y,29,y+5)
        for x in (7,22):
            box(STEEL,x,5,x+3,26)
        box(IRON,7,3,25,9)
        bolt(16,14)
    elif k=='s02':
        for x,dy in ((3,3),(16,0)):
            box(IRON,x+3,2+dy,x+9,6+dy)
            box(STEEL,x,5+dy,x+12,27+dy)
            for y in range(9,25,5):
                box(GREEN,x+2,y+dy,x+10,y+dy+4)
        bolt(16,15)
    elif k=='electric_engine':
        box(STEEL,8,5,26,26)
        for x in range(9,26,5):
            box(WOOD,x,5,x+3,26)
        box(IRON,23,11,30,19)
        disk(BLUE,11,15,10)
        bolt(11,15)
    elif k=='water_tank':
        tank(BLUE,6,4,25,28)
        for y in (14,18,22):
            d.line((19,y,23,y),WHITE,2)
    elif k=='rain_collector':
        tank(BLUE,9,13,22,28)
        poly(IRON,1,9,30,9,21,18,10,18)
        d.line((4,11,27,11),BLUE[2],2)
        for x in (7,15,23):
            d.line((x+2,2,x,6),BLUE[2],3)
    elif k=='pump':
        box(BLUE,6,8,12,28)
        box(IRON,5,24,13,29)
        box(IRON,7,9,27,14)
        box(BLUE,22,10,27,17)
        rod(RED,2,7,20,2,3)
        disk(BRASS,10,8,4)
        drop(24,25,4)
    elif k=='dew':
        stand(TEAL)
        for x in (4,9,14,19,24):
            box(IRON,x,5,x+3,21)
        drop(15,17,8)
    elif k=='plant_cultivator':
        box(TEAL,3,3,28,23)
        d.rectangle((6,6,25,21),INK)
        leaf(15,16)
        box(WOOD,2,21,29,28)
        d.line((5,23,26,23),GREEN[2],2)
    elif k=='bio_processor':
        tank(GREEN,5,8,22,28)
        box(IRON,23,14,28,26)
        for x,y in ((10,19),(16,22),(17,16)):
            disk(GREEN,x,y,2)
        leaf(14,11)
    elif k=='refiner':
        tank(PURPLE,3,5,13,27)
        box(WOOD,3,3,25,8)
        box(WOOD,20,7,25,13)
        gem(TEAL,22,20,7)
        box(IRON,15,26,29,29)
    elif k in ('phase_extractor','quarry'):
        stand(TEAL if k=='phase_extractor' else BRASS)
        if k=='quarry':
            for x in (3,24):
                box(BRASS,x,4,x+4,22)
            box(STEEL,2,2,29,7)
            for i in range(4):
                box(IRON,9+i*2,7+i*3,22-i*2,10+i*3)
            d.polygon((14,19,17,19,16,22),IRON[2])
            d.line((9,20,11,22),HOT[2],2)
        else:
            for x in (3,25):
                box(TEAL,x,11,x+3,23)
            gem(TEAL,16,11,10)
            d.arc((2,6,29,19),5,175,WHITE,2)
    elif k.startswith('phase_matrix_') or k=='machine_frame':
        m={'meteor':TEAL,'rutile':WOOD,'borate':GREEN}.get(k.split('_')[-1])
        if m:
            poly(STEEL,2,19,16,12,29,19,29,24,16,29,2,24)
            gem(m,16,13,10)
            d.line((4,21,16,26,27,21),m[2],2)
            if m==GREEN: box(GREEN,11,7,20,17)
            if m==WOOD: poly(RED,10,17,15,5,21,17)
        else:
            metal=IRON if k=='machine_frame' else TEAL
            for x in (3,16,28):
                rod(metal,x,9,x,23,3)
            for y in (8,23):
                for x,dy in ((3,5),(28,-5)):
                    rod(metal,x,y,16,y+dy,3)
                    rod(metal,x,y,16,y-dy,3)
            if k=='phase_matrix_frame':
                gem(PURPLE,16,15,6)
    elif k in ('terminal','supply_terminal','supply_crate','outpost_terminal','fusion_control','hj_console','lc_research_station'):
        if k=='supply_crate':
            box(WOOD,3,5,28,27)
            for x in (5,22):
                box(BRASS,x,4,x+4,28)
            d.line((4,14,27,14),INK,2)
            box(IRON,12,11,19,19)
        else:
            box(STEEL,11,18,20,27)
            box(IRON,6,26,25,29)
            m={'terminal':TEAL,'supply_terminal':BRASS,'outpost_terminal':GREEN,
               'fusion_control':IRON,'hj_console':BLUE,'lc_research_station':RED}[k]
            box(m,2,4,29,23)
            d.rectangle((5,7,26,20),INK)
            if k=='terminal':
                d.line((5,15,10,15,13,9,17,18,20,13,26,13),TEAL[2],2)
            elif k=='supply_terminal':
                box(WOOD,10,9,21,19)
                d.line((10,13,21,13),BRASS[2],2)
                d.line((15,10,15,17),BRASS[2],2)
            elif k=='outpost_terminal':
                rod(IRON,11,19,11,3,2)
                poly(GREEN,12,3,25,6,12,11)
            elif k=='fusion_control':
                for i in range(3):
                    a=120*i
                    d.pieslice((8,6,23,21),a,a+60,BRASS[2])
                disk(RED,16,14,3)
            elif k=='hj_console':
                d.arc((7,7,24,24),180,360,BLUE[2],2)
                d.line((15,17,24,9),GREEN[2],2)
                disk(IRON,10,13,2)
                rod(BLUE,23,7,27,1,2)
            else:
                for x in (6,16):
                    box(WOOD,x,8,x+9,20)
                    d.rectangle((x+1,9,x+8,17),WHITE)
                    for y in (11,14): d.line((x+2,y,x+6,y),WOOD[0])

    elif k.startswith('fusion_'):
        if k=='fusion_coil':
            box(STEEL,7,2,24,29)
            for y in range(4,28,5):
                box(WOOD,3,y,28,y+4)
                d.line((8,y+1,12,y+1),BRASS[2],2)
        elif k=='fusion_core':
            disk(IRON,15,15,13)
            disk(STEEL,15,15,10)
            disk(TEAL,15,15,7)
            for b in ((1,11,29,19),(11,1,19,29)):
                d.ellipse(b,outline=TEAL[2],width=2)
            disk(IRON,15,15,3)
        elif k=='fusion_port':
            box(STEEL,4,10,27,28)
            for x in (8,19):box(BRASS,x,2,x+4,11)
            bolt(16,19)
        else:
            box(STEEL,3,3,28,28)
            if k=='fusion_window':
                disk(IRON,15,15,11)
                disk(TEAL,15,15,9)
                d.line((8,16,15,9),WHITE,2)
                d.line((13,20,20,13),TEAL[2],2)
            else:
                box(IRON,6,6,25,25)
                for x in (7,21):
                    for y in (7,21):
                        disk(STEEL,x+1,y+1,2)
                d.line((10,16,16,19,22,13),STEEL[1],3)
    elif k in ('lc_armor_charger','lc_armor_assembler','mech_maintenance_platform'):
        stand(RED if k.startswith('lc') else BRASS)
        for x in (2,25):
            box(STEEL,x,5,x+4,23)
            box(RED if k.startswith('lc') else BRASS,x,9,x+4,15)
        if k=='mech_maintenance_platform':
            box(IRON,10,3,21,12)
            box(BLUE,11,7,20,10)
            box(STEEL,7,13,24,22)
            gem(BRASS,15,17,4)
        else:
            poly(IRON,5,6,11,4,13,8,18,8,20,4,26,6,26,13,22,13,22,23,9,23,9,13,5,13)
            if k=='lc_armor_charger':
                bolt(16,14)
            else:
                d.line((9,12,15,16,22,12),RED[1],3)
                gem(RED,16,17,3)
    elif k=='esper_awakener':
        stand(PURPLE)
        d.arc((3,2,28,26),110,430,PURPLE[1],4)
        d.arc((5,4,26,24),110,430,PURPLE[2],2)
        gem(PURPLE,16,13,8)
        d.line((11,13,21,13),WHITE,2)
        d.line((16,8,16,18),WHITE,2)
    elif k=='esper_compute_unit':
        for y in (3,12,21):
            box(STEEL,4,y,27,y+8)
            box(PURPLE,6,y+2,17,y+6)
            d.rectangle((21,y+3,24,y+5),TEAL[2])
    elif k=='hj_relay':
        for x in (8,23):
            rod(IRON,x,28,15,9)
        box(STEEL,6,25,25,29)
        for r in (8,13):
            for a in (145,-35):
                d.arc((15-r,11-r,15+r,11+r),a,a+70,TEAL[2],3)
        disk(RED,15,11,4)
    elif k in ('esper_launcher','hj_launchpad'):
        stand(BLUE)
        if k=='hj_launchpad':
            box(RED,4,3,8,24)
            box(RED,4,5,15,8)
            poly(IRON,13,18,13,8,18,1,23,8,23,18,27,23,9,23)
            disk(BLUE,18,11,3)
            box(RED,13,16,23,20)
        else:
            box(PURPLE,12,13,19,24)
            d.pieslice((2,1,25,22),30,210,PURPLE[1],INK)
            rod(IRON,3,6,23,17,3)
            rod(IRON,13,12,20,4,2)
            disk(PURPLE,21,4,3)
    elif k.startswith('hj_'):
        if 'missile' in k:
            for x in (3,13,23):
                y=1 if x==13 else 6
                poly(IRON,x,y+6,x+3,y,x+6,y+6,x+6,23,x,23)
                box(RED,x,y+5,x+6,y+10)
                box(BRASS,x+1,22,x+5,27)
            if k=='hj_missile_launcher':
                box(BLUE,2,16,30,25)
                stand()
        else:
            stand(BLUE)
            if k=='hj_lance_laser':
                rod(STEEL,9,21,26,4,8)
                rod(TEAL,9,21,26,4,4)
                disk(IRON,25,5,4)
                disk(TEAL,25,5,2)
            else:
                for x in (4,14):
                    rod(STEEL,x,20,x+11,7,6)
                    rod(RED,x,20,x+11,7,3)
                    disk(RED,x+11,7,3)
            disk(BLUE,11,21,6)
    else:
        raise ValueError(k)

    # A continuous keyline keeps the silhouette visible on light and dark slots.
    outline = Image.new('RGBA', image.size, INK)
    outline.putalpha(image.getchannel('A').filter(ImageFilter.MaxFilter(3)))
    outline.alpha_composite(image)
    return outline
