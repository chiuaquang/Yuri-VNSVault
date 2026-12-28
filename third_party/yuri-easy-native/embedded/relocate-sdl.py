#!/usr/bin/env python3
from pathlib import Path
import sys
root=Path(sys.argv[1])
mapping={'org.libsdl.app':'org.yuri.sdl3','org/libsdl/app':'org/yuri/sdl3','org_libsdl_app':'org_yuri_sdl3'}
count=0
for directory in ('src','android-project/app/src/main/java'):
    for f in (root/directory).rglob('*'):
        if f.suffix not in ('.c','.h','.cpp','.java','.cc','.hpp') or not f.is_file(): continue
        s=f.read_text(encoding='utf-8',errors='surrogateescape')
        new=s
        for a,b in mapping.items(): new=new.replace(a,b)
        if s!=new:
            f.write_text(new,encoding='utf-8',errors='surrogateescape'); count+=1
assert count>=12, count
c=(root/'src/core/android/SDL_android.c').read_text()
assert 'org_yuri_sdl3' in c and 'org/yuri/sdl3/SDLActivity' in c
print('SDL3 relocated Java and JNI files:',count)
