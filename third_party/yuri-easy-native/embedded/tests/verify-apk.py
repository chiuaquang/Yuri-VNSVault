#!/usr/bin/env python3
"""Verify both SDL Java namespaces and native library coexist in one APK."""
import hashlib, struct, sys, zipfile
apk=sys.argv[1]
def u32(buf,off): return struct.unpack_from('<I',buf,off)[0]
def class_names(data):
    assert data.startswith(b'dex\n')
    strings,types,defs=u32(data,60),u32(data,68),u32(data,100)
    count=u32(data,96)
    for i in range(count):
        type_idx=u32(data,defs+32*i)
        str_idx=u32(data,types+4*type_idx)
        start=u32(data,strings+4*str_idx)
        while data[start]&0x80:start+=1
        start+=1
        yield data[start:data.index(0,start)].decode('ascii',errors='replace')
with zipfile.ZipFile(apk) as z:
    prefix='lib/arm64-v8a/'
    libs={'libSDL3.so','libSDL2.so','libeasyrpg_android.so','libmkxp-z.so','libonscripter.so'}
    for name in libs: assert prefix+name in z.namelist(),name
    assert prefix+'libm.so' not in z.namelist(), 'do not ship NDK system stub'
    sdl=z.read(prefix+'libSDL3.so')
    assert b'org/yuri/sdl3/SDLActivity' in sdl
    assert b'org/libsdl/app/SDLActivity' not in sdl
    assert hashlib.sha256(z.read('assets/yuri-rtp-graphics.zip')).hexdigest()=='cf081688dc2c812dac7eb4e6934a701e31151c654e3f271aa39b2dc596693bd2'
    classes=[]
    for n in z.namelist():
        if n.startswith('classes') and n.endswith('.dex'): classes.extend(class_names(z.read(n)))
    for n in ['Lorg/yuri/sdl3/SDLActivity;','Lorg/libsdl/app/SDLActivity;','Lorg/easyrpg/player/player/YuriLaunchActivity;','Lorg/easyrpg/player/player/YuriSaveProvider;','Lyuri/vnsvault/vn/EasyNativeBridge;']:
        assert classes.count(n)==1,(n,classes.count(n))
    print('PASS: single APK includes both SDL namespaces, EasyRPG activities, native engines and licensed RTP')
