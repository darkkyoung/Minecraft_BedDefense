#!/usr/bin/env python3
"""Reproduce the original Watcher atlas, no external art or runtime dependencies."""
import math
import pathlib
import random
import struct
import zlib

W, H = 256, 128
rng = random.Random(260426)

def smooth(v):
    v = min(1., max(0., v))
    return v*v*(3-2*v)

def oval(x, y, cx, cy, rx, ry):
    return smooth((1.27 - math.hypot((x-cx)/rx, (y-cy)/ry))/.50)

def pixel(x,y):
    noise=rng.uniform(-4,4)+2*math.sin(x*.83+y*.37)
    if x>=144:
        # Charcoal skin with subtle vertical grain, not repetitive grey bands.
        val=24+noise+4*math.sin(x*.11+2*math.sin(y*.11))+3*math.sin(x*.46-y*.12)
        crease=abs(math.sin(x*.13+y*.036))
        val-=5*smooth((.16-crease)/.16)
    elif x<128 and y<102:
        # Continuous wrap, seam at back of head. Fade face into dark scalp and neck.
        face=oval(x,y,64,48,22,37)
        edge=math.sin(x*1.1+y*.31)*.9+math.sin(x*.22-y*.8)*1.2
        val=20+noise+face*(126+edge*3+8*math.sin(y*.21))
        eye1=oval(x,y,54.9,40.2,4.3,6.1)
        eye2=oval(x,y,73.9,43.2,3.7,5.4)
        socket=max(oval(x,y,54.4,40.5,7.0,9.1),oval(x,y,73.7,43.4,6.0,8.0))
        val-=face*socket*52
        val=val*(1-max(eye1,eye2)*.97)+3*max(eye1,eye2)
        # A thin off-axis fissure, crossing the jaw hinge. No cartoon teeth.
        slit=oval(x,y,65+1.6*math.sin(y*.11),71.2,1.55,9.0)
        hollow=oval(x,y,65.3,69.7,4.5,10.0)
        val-=face*hollow*34
        val=val*(1-slit*.94)+2*slit
        val+=face*(oval(x,y,64,53,2.9,7)*9-oval(x,y,60,55,2,6)*8)
    else:
        val=8+noise*.32
    val=int(max(3,min(220,val)))
    return bytes((val,val,val,255))

def chunk(kind,data):
    return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)

raw=b''.join(b'\0'+b''.join(pixel(x,y) for x in range(W)) for y in range(H))
out=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',W,H,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')
path=pathlib.Path(__file__).resolve().parents[1]/'src/main/resources/assets/beddefense/textures/entity/threshold_stalker.png'
path.write_bytes(out)
print(path)
