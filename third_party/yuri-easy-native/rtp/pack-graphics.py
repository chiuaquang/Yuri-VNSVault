#!/usr/bin/env python3
"""Pack only pinned official EasyRPG replacement PNGs and attribution."""
import argparse, pathlib, subprocess, zipfile, hashlib
PIN='d6b275261ef14a3f93ba2923aaf808235ec77401'
DIRS=set('Backdrop Battle Battle2 BattleCharSet BattleWeapon CharSet ChipSet FaceSet Frame GameOver Monster Panorama Picture System System2 Title'.split())
NOTICES={'AUTHORS.md','COPYING','README.md'}
def paths(root):
    rev=subprocess.check_output(['git','-C',str(root),'rev-parse','HEAD'],text=True).strip()
    if rev!=PIN: raise ValueError('Wrong upstream pin')
    raw=subprocess.check_output(['git','-C',str(root),'ls-tree','-r','--name-only','-z',rev])
    names=sorted(x.decode('utf-8') for x in raw.split(b'\0') if x)
    return [x for x in names if x in NOTICES or len(x.split('/'))==2 and x.split('/')[0] in DIRS and x.lower().endswith('.png')]
def pack(root,dest):
    selected=paths(root)
    assert len([x for x in selected if x.endswith('.png')])==128
    dest.parent.mkdir(parents=True,exist_ok=True)
    with zipfile.ZipFile(dest,'w',compression=zipfile.ZIP_STORED) as z:
        for directory in sorted({name.split('/')[0] for name in selected if '/' in name}):
            zi=zipfile.ZipInfo(directory+'/',(1980,1,1,0,0,0));zi.external_attr=(0o40755<<16)|0x10;z.writestr(zi,b'')
        for name in selected:
            p=root/name
            if p.is_symlink() or not p.is_file(): raise ValueError(name)
            data=p.read_bytes()
            if len(data)>8*1024*1024 or (name.endswith('.png') and not data.startswith(b'\x89PNG\r\n\x1a\n')):raise ValueError(name)
            dest_name='licenses/'+name if name in NOTICES else name
            zi=zipfile.ZipInfo(dest_name,(1980,1,1,0,0,0));zi.external_attr=0o100644<<16;z.writestr(zi,data)
        info=zipfile.ZipInfo('licenses/YURI-NOTICE.txt',(1980,1,1,0,0,0));z.writestr(info,('EasyRPG RTP replacement graphics, '+PIN+'\nhttps://github.com/EasyRPG/RTP\nCC BY 4.0 / individual attribution in AUTHORS.md.\nhttps://creativecommons.org/licenses/by/4.0/\nUnmodified PNGs, graphics-only subset. No audio or movie files.\n').encode())
    print(hashlib.sha256(dest.read_bytes()).hexdigest(),dest.stat().st_size,'bytes',dest)
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('source',type=pathlib.Path);p.add_argument('output',type=pathlib.Path);a=p.parse_args();pack(a.source,a.output)
