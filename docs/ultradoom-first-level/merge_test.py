#!/usr/bin/env python3
"""Merge UD01 PWAD over Freedoom2 for headless engine test only.
Output is a test artifact (Freedoom assets), not the deliverable."""
import struct, os
OUT=os.path.dirname(os.path.abspath(__file__))
def lumps(p):
    d=open(p,'rb').read(); n,off=struct.unpack_from('<ii',d,4); out=[]
    for i in range(n):
        o,s,name=struct.unpack_from('<ii8s',d,off+i*16)
        out.append((name.split(b'\0')[0].decode(),d[o:o+s]))
    return out
base=lumps('/home/hatch/workspace/m12-work/freedoom/freedoom-0.13.0/freedoom2.wad')
pwad=lumps(os.path.join(OUT,'ud01-cold-open.wad'))
res=[]; skip=False
MAPL={'THINGS','LINEDEFS','SIDEDEFS','VERTEXES','SEGS','SSECTORS','NODES',
      'SECTORS','REJECT','BLOCKMAP','BEHAVIOR'}
for name,blob in base:
    if name=='MAP01': skip=True; continue
    if skip and name in MAPL: continue
    skip=False; res.append((name,blob))
res+=pwad
data=bytearray(b'IWAD'+struct.pack('<ii',len(res),0)); directory=[]
for name,blob in res:
    directory.append((len(data),len(blob),name)); data+=blob
diroff=len(data)
for off,size,name in directory:
    data+=struct.pack('<ii',off,size)+name.encode()[:8].ljust(8,b'\0')
struct.pack_into('<i',data,8,diroff)
open(os.path.join(OUT,'test-merged-freedoom2-ud01.wad'),'wb').write(data)
print('merged',len(data))
