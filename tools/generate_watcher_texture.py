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
    if x>=152:
        # Damp black skin, a few pale tendons on its unnaturally long extremities.
        val=17+noise+5*math.sin(x*.11+2*math.sin(y*.11))+4*math.sin(x*.46-y*.12)
        val+=8*smooth((.11-abs(math.sin(x*.23+y*.014)))/.11)
    elif 130<=x<144 and 107<=y<118:
        val=222+noise*2+9*math.sin(x*1.5+y*.4) # enamel
    elif x<128 and y<110:
        # Broad bone-white face with dark scalp edges. UV is continuous around the skull.
        face=oval(x,y,64,49,31,56)
        edge=math.sin(x*1.1+y*.31)*.9+math.sin(x*.22-y*.8)*1.2
        val=24+noise+face*(193+edge*3+7*math.sin(y*.21))
        eye1=oval(x,y,51.3,34.9,6.4,9.9)
        eye2=oval(x,y,76.3,38.3,5.1,11.5)
        socket=max(oval(x,y,50.7,35.5,9.3,13.0),oval(x,y,76,38.4,8.5,13.7))
        val-=face*socket*102
        eye=max(eye1,eye2)
        val=val*(1-eye*.99)+3*eye
        # Unequal, very small whitish pupils deep inside the sockets.
        val+=47*oval(x,y,52.4,36.8,.96,1.24)+30*oval(x,y,75.2,40.1,.73,1.05)
        # Hollow nostrils and taut cheek shadows.
        val-=face*44*max(oval(x,y,60,49,2.3,3.8),oval(x,y,67.2,51.4,1.8,3.6))
        val-=face*50*max(oval(x,y,47,55,3.7,12),oval(x,y,81.1,57,3.4,13))
        # Dark torn lip band continues onto the real hinged cavity; teeth are separate geometry.
        mouth=oval(x,y,64.1,68.1,23.7,8.7)
        val=val*(1-mouth*.96)+4*mouth
        val-=face*15*oval(x,y,64,91,21,12)
        # Irregular pale face grain, not a photographed character texture.
        val+=face*4*math.sin(x*.9+y*1.75)
        val-=face*19*max(oval(x,y,52+1.2*math.sin(y*.3),49,1.1,11),oval(x,y,76-1.4*math.sin(y*.2),53,1.7,12))
    else:
        val=4+noise*.20
    val=int(max(3,min(246,val)))
    return bytes((val,val,val,255))

def chunk(kind,data):
    return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)

raw=b''.join(b'\0'+b''.join(pixel(x,y) for x in range(W)) for y in range(H))
out=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',W,H,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(raw,9))+chunk(b'IEND',b'')
path=pathlib.Path(__file__).resolve().parents[1]/'src/main/resources/assets/beddefense/textures/entity/threshold_stalker.png'
path.write_bytes(out)
print(path)
