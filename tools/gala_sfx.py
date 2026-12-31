"""Synthesize original mono stage effects. Pass --stage to keep the existing firework layers."""
from math import exp, sin, tau, tanh, pi
import sys
from pathlib import Path
from random import Random
from array import array
import subprocess

rate = 44100
folder = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/starfall_blueprint/sounds/gala'
folder.mkdir(parents=True, exist_ok=True)
clips = [('jet',7.6),('rush',3.25),('air',1.2),('pop',.95),('servo',1.6),('tick',.28),('bell',6.5),('rain',5.8)]
if '--stage' not in sys.argv:
    clips += [('rise', 1.15), ('thump', 1.6), ('spark', 1.35)]
for name, duration in clips:
    rng = Random(2027)
    data = array('f')
    slow = fast = crackle = phase = 0
    for i in range(round(rate*duration)):
        t = i/rate
        noise = rng.uniform(-1, 1)
        slow += .028*(noise-slow)
        fast += .34*(noise-fast)
        u=t/duration
        if name in ('jet','rush'):
            envelope=sin(pi*u)**2
            phase+=tau*(135 if name=='jet' else 290)*(1-.26*tanh(9*(u-.55)))/rate
            x=envelope*(2.4*slow+.43*fast+.09*sin(phase)+.035*sin(phase*4.17+slow))
        elif name=='servo':
            phase+=tau*(105+95*sin(pi*u))/rate
            x=sin(pi*u)*(.12*sin(phase)+.045*sin(3.8*phase)+.25*fast)
            x+=(slow*3+.36*noise)*exp(-52*abs(t-1.35))
        elif name=='air':
            x=(.83*fast+.16*noise)*sin(pi*u)**2
        elif name=='pop':
            x=0
            for offset in (0,.12,.27,.52,.61):
                a=t-offset
                if 0<=a<.14:
                    x+=(.42*sin(tau*(610*a-1650*a*a))+.3*fast)*exp(-38*a)
        elif name=='tick':
            x=(.48*sin(tau*930*t)+.15*sin(tau*1790*t)+.26*noise)*exp(-26*t)
        elif name=='bell':
            # Inharmonic metal modes, single striker impact and a long resonant tail.
            x=.38*fast*exp(-42*t)
            for hz,gain,decay in [(94,.28,.64),(187,.32,.52),(189,.15,.64),(226,.18,.85),(287,.14,1),(388,.09,1.4),(562,.08,2),(913,.07,3.2)]:
                x+=gain*sin(tau*hz*t)*exp(-decay*t)
            x*=min(1,(duration-t)*2)
        elif name=='rain':
            crackle*=.996
            if rng.random()<.003: crackle=rng.uniform(.12,.64)
            x=(.22*fast+crackle*(noise-fast))*sin(pi*u)**1.35
        elif name == 'rise':
            x = (fast-slow + .19*sin(tau*(470*t+540*t*t)+slow)) * (.4+t)
        elif name == 'thump':
            x = (3*slow + .9*sin(tau*(42*t+3.5*(1-exp(-29*t)))))*exp(-3.5*t) + fast*exp(-27*t)
        else:
            crackle *= .993
            if rng.random() < .0025:
                crackle = rng.uniform(.35, 1)
            x = crackle*(noise-fast)*exp(-1.35*t)
        data.append(.84*tanh(x*1.8)*min(1, t*250, (duration-t)*12))
    subprocess.run(['ffmpeg','-loglevel','error','-y','-f','f32le','-ar',str(rate),'-ac','1','-i','-',
                    '-c:a','libvorbis','-q:a','5',str(folder/(name+'.ogg'))],input=data.tobytes(),check=True)
