#!/usr/bin/env python3
"""Prepare the single-APK module from the verified native CI artifact.
No external game, executable, audio asset, or private user data is copied.
The native runtime already uses org.yuri.sdl3; SDL2 is not modified.
"""
from pathlib import Path
import shutil,hashlib,re,sys,subprocess,xml.etree.ElementTree as ET
root=Path(sys.argv[1]).resolve()
src=Path(sys.argv[2]).resolve()
out=root/'build/easyrpg-embedded'
here=Path(__file__).resolve().parent
# Verify each exact generated native asset against its CI manifest.
expected={'native/libSDL3.so','native/libeasyrpg_android.so','native/libgamebrowser.so','yuri-rtp-graphics.zip'}
observed=set()
for line in (src/'SHA256SUMS').read_text().splitlines():
    sha,rel=line.split(maxsplit=1); rel=rel.lstrip('*')
    if rel not in expected: raise SystemExit('Unexpected binary '+rel)
    p=src/rel
    if not p.is_file() or hashlib.sha256(p.read_bytes()).hexdigest()!=sha: raise SystemExit('Hash mismatch '+rel)
    observed.add(rel)
assert observed==expected
assert hashlib.sha256((src/'yuri-rtp-graphics.zip').read_bytes()).hexdigest()=='cf081688dc2c812dac7eb4e6934a701e31151c654e3f271aa39b2dc596693bd2'
assert '4efb4a0d95e8187a77f2574d197e6843e483c5bf' in (src/'source-pins.txt').read_text()
if out.exists():shutil.rmtree(out)
shutil.copytree(src/'player/java',out/'java')
shutil.copytree(src/'player/res',out/'res')
dst=out/'java/org/yuri/sdl3';dst.mkdir(parents=True)
for p in (src/'sdl').glob('*.java'):
    assert 'package org.yuri.sdl3;' in p.read_text()
    shutil.copy2(p,dst/p.name)
for p in (here/'java').glob('*.java'): shutil.copy2(p,out/'java/org/easyrpg/player/player'/p.name)
subprocess.run([sys.executable,str(here/'apply-ui.py'),str(out/'java')],check=True)
for p in (src/'native').glob('*.so'):
    (out/'jniLibs/arm64-v8a').mkdir(parents=True,exist_ok=True);shutil.copy2(p,out/'jniLibs/arm64-v8a'/p.name)
(out/'assets').mkdir();shutil.copy2(src/'yuri-rtp-graphics.zip',out/'assets/yuri-rtp-graphics.zip')
# Rename only collisions against main/MKXP resources and the AppTheme family.
# Upstream resource IDs stay internally consistent; Java and XML are rewritten.
rename={'string':{x:'easy_'+x for x in ['app_name','cancel','delete','menu','refresh','settings']},'drawable':{'ic_info':'easy_ic_info'},'xml':{'file_paths':'easy_file_paths'}}
styles={'AppTheme','AppThemePlayerActivity','AppTheme.NoActionBar','AppTheme.AppBarOverlay','AppTheme.PopupOverlay'}
rename['style']={x:'EasyRpg'+x for x in styles}
for p in (out/'res').rglob('*'):
    if p.is_file():
        typ=p.parent.name.split('-')[0]; base=p.name.split('.')[0]
        if typ in rename and base in rename[typ] and typ!='values':
            p.rename(p.with_name(rename[typ][base]+p.name[len(base):]))
for p in list((out/'res').rglob('*.xml'))+list((out/'java').rglob('*.java')):
    s=p.read_text(); orig=s
    for typ,mapping in rename.items():
        for a,b in sorted(mapping.items(),key=lambda p:-len(p[0])):
            aa=re.escape(a)
            s=re.sub(r'(@(?:\+)?'+typ+r'/)'+aa+r'(?![.\w])',lambda m:m.group(1)+b,s)
            an=a.replace('.','_'); bn=b.replace('.','_')
            s=re.sub(r'(\bR\.'+typ+r'\.)'+re.escape(an)+r'\b',lambda m:m.group(1)+bn,s)
            if p.suffix=='.xml' and p.parent.name.startswith('values'):
                s=re.sub(r'(<'+typ+r'\b[^>]*\bname=")'+aa+r'(")',lambda m:m.group(1)+b+m.group(2),s)
                if typ=='style':s=s.replace('parent="'+a+'"','parent="'+b+'"')
    if p.suffix=='.java':
        # Separate global EasyRPG settings from default Yuri and RGSS settings.
        s=re.sub(r'PreferenceManager\.getDefaultSharedPreferences\((context|activity)\)',r'\1.getSharedPreferences("easy_runtime_settings",0)',s)
        s=s.replace('context.getExternalFilesDir(null).getAbsoluteFile() + "/config.ini"','context.getFilesDir().getAbsolutePath() + "/easy_runtime/config.ini"')
        s=s.replace('getPackageName() + ".fileprovider"','getPackageName() + ".easy.fileprovider"')
    if p!=dst/'SDLActivity.java' and 'org.libsdl.app' in s:raise SystemExit('Unrelocated Java reference '+str(p))
    if s!=orig:p.write_text(s)
# Restrict file sharing to logs/saves created inside EasyRPG's own private dir.
(out/'res/xml/easy_file_paths.xml').write_text('<paths><files-path name="easy_runtime" path="easy_runtime/games/" /></paths>\n')
# Add SDL3-specific environment hints locally, without manifest hints affecting SDL2.
p=dst/'SDLActivity.java';s=p.read_text();needle='public static boolean getManifestEnvironmentVariables() {\n        try {'
assert needle in s
s=s.replace(needle,needle+'\n            nativeSetenv("SDL_ACCELEROMETER_AS_JOYSTICK","0");\n            nativeSetenv("SDL_APP_NAME","Yuri VNSVault");\n            nativeSetenv("SDL_ANDROID_ALLOW_RECREATE_ACTIVITY","1");',1);p.write_text(s)
# Verify no collision with original SDL namespace.
assert not (out/'java/org/libsdl/app').exists()
for f in (out/'jniLibs/arm64-v8a').glob('*.so'):assert f.name in {x.split('/')[-1] for x in expected if x.startswith('native/')}
print('Embedded EasyRPG sources, resources, isolated SDL3 and native libs staged:',out)
