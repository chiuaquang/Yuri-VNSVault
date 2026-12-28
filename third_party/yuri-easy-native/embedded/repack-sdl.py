#!/usr/bin/env python3
from pathlib import Path
import io,sys,zipfile,re
src,so,jar,out=map(Path,sys.argv[1:])
with zipfile.ZipFile(src) as dev:
    aars=[n for n in dev.namelist() if n.endswith('.aar')]
    assert len(aars)==1,aars
    with zipfile.ZipFile(io.BytesIO(dev.read(aars[0]))) as original,zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED) as result:
        seen=set()
        for n in original.namelist():
            if re.search(r'/(?:android[.])?(?:armeabi-v7a|x86|x86_64)/',n): continue
            if n=='classes.jar': data=jar.read_bytes()
            elif n.endswith('/libSDL3.so') and 'arm64-v8a' in n: data=so.read_bytes(); seen.add(n)
            else: data=original.read(n)
            result.writestr(n,data)
        assert seen and any('prefab/' in n for n in seen),seen
with zipfile.ZipFile(jar) as classes:
    assert 'org/yuri/sdl3/SDLActivity.class' in classes.namelist()
    assert not any(n.startswith('org/libsdl/app/') for n in classes.namelist())
print('Rebuilt SDL3 AAR with private Java namespace',out)
