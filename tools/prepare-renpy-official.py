#!/usr/bin/env python3
"""Pack exact matching official SDK+RAPT into Yuri's ARM64 native-engine format.

Only the native AArch64 lib, the matching portable Python stdlib and Ren'Py
runtime are copied. No SDK tools, tutorial/example games, or other ABI libraries.
"""
import argparse, hashlib, io, json, pathlib, re, runpy, shutil, struct, tarfile, time, urllib.request, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
PINS = json.loads((ROOT / "tools/official-renpy-pins.json").read_text())
PATCH = runpy.run_path(str(ROOT / "tools/patch-renpy-translation.py"))
SELECT_SDK = runpy.run_path(str(ROOT / "tools/renpy-engine-sdk.py"))["select_sdk"]
LIB = "rapt/prototype/renpyandroid/src/main/jniLibs/arm64-v8a/librenpython.so"

def sha(path):
    with path.open("rb") as f:
        h = hashlib.sha256()
        for b in iter(lambda: f.read(1048576), b""):
            h.update(b)
        return h.hexdigest()

def fetch(version, kind, cache):
    name = f"renpy-{version}-{kind}.zip"
    path = cache / name
    digest = PINS[version][kind]
    if not path.exists():
        tmp = path.with_suffix(".zip.part")
        failures = []
        for attempt in range(3):
            try:
                request=urllib.request.Request(f"https://www.renpy.org/dl/{version}/{name}",headers={"User-Agent":"Yuri-VNSVault native pack builder"})
                with urllib.request.urlopen(request,timeout=90) as res,tmp.open("wb") as out:
                    shutil.copyfileobj(res,out,1048576)
                if sha(tmp)!=digest:raise RuntimeError(f"Official archive checksum mismatch: {name}")
                tmp.replace(path)
                break
            except Exception as error:
                failures.append(str(error))
                if attempt==2:raise RuntimeError(f"Official runtime download failed: {name}: {failures[-1]}") from error
                time.sleep(2*(attempt+1))
            finally:
                if tmp.exists():tmp.unlink()
    if sha(path) != digest:
        raise RuntimeError(f"Official archive checksum mismatch: {name}")
    return path

def safe_name(name):
    path = pathlib.PurePosixPath(name)
    return not path.is_absolute() and ".." not in path.parts and "\\" not in name and not any(ord(c)<32 for c in name)

def patched_main(raw):
    text = raw.decode("utf-8")
    # Official boot reads argv and derives basedir from it. Pass the real
    # game folder explicitly; never overwrite or copy original game files.
    anchor = "def main():"
    if text.count(anchor) != 1:
        raise RuntimeError("unexpected official launcher entry point")
    text = text.replace(anchor, anchor + '''
    _yuri_root = os.environ.get("YURI_GAME_ROOT")
    if _yuri_root:
        sys.argv = [sys.argv[0], _yuri_root] + sys.argv[2:]
''', 1)
    text, count = re.subn(r"(?m)^(def path_to_saves[^\n]*:[^\n]*)$",
        lambda m: m.group(1).rstrip() + "\n    if os.environ.get('YURI_SAVE_DIR'):\n        return os.environ['YURI_SAVE_DIR']\n", text, count=1)
    if count != 1:
        raise RuntimeError("official launcher save anchor missing")
    return text.encode("utf-8")

def add_tar(tar, name, data):
    if not safe_name(name): raise RuntimeError("unsafe path " + name)
    entry = tarfile.TarInfo(name)
    entry.size = len(data); entry.mode = 0o644
    tar.addfile(entry, io.BytesIO(data))

# 7.3.5 predates the monolithic librenpython host. Keep the exact official
# SDL/Python native set, Android Python stdlib and zero-byte built-in module markers.
SPLIT_735 = ('png16', 'SDL2', 'SDL2_image', 'SDL2_ttf', 'SDL2_gfx', 'SDL2_mixer', 'python2.7', 'pymodules', 'main')
def pack_split735(cache, out):
    version = '7.3.5'
    root = 'renpy-7.3.5-sdk/'
    private_root = 'rapt/prototype/renpyandroid/src/main/private/'
    lib_root = 'rapt/prototype/renpyandroid/src/main/jniLibs/arm64-v8a/'
    sdk_path = fetch(version, 'sdk', cache)
    rapt_path = fetch(version, 'rapt', cache)
    with zipfile.ZipFile(sdk_path) as sdk, zipfile.ZipFile(rapt_path) as rapt:
        assert b'version_tuple = (7, 3, 5,' in sdk.read(root+'renpy/__init__.py')
        libs = {}
        for name in SPLIT_735:
            filename = 'lib'+name+'.so'
            data = rapt.read(lib_root+filename)
            if data[:5] != b'\x7fELF\x02' or struct.unpack_from('<H',data,18)[0]!=183:
                raise RuntimeError('Non-ARM64 '+filename)
            libs['lib/'+filename]=data
        if b'Java_org_libsdl_app_SDLActivity_nativeInit\0' not in libs['lib/libmain.so']:
            raise RuntimeError('Missing SDL legacy bootstrap')
        private, inner = io.BytesIO(), io.BytesIO()
        with tarfile.open(fileobj=private,mode='w:gz',format=tarfile.USTAR_FORMAT) as tar, zipfile.ZipFile(inner,'w',zipfile.ZIP_DEFLATED) as assets:
            add_tar(tar,'main.py',patched_main(sdk.read(root+'renpy.py')))
            for name in sorted(rapt.namelist()):
                if not name.startswith(private_root+'lib/') or name.endswith('/'):continue
                rel=name[len(private_root):]
                add_tar(tar,rel,rapt.read(name))
            sdk_names=set(sdk.namelist())
            for name in sorted(sdk_names):
                if not name.startswith(root+'renpy/') or name.endswith('/'):continue
                rel=name[len(root):]
                if pathlib.PurePosixPath(rel).suffix in ('.pyx','.pxd','.pxi','.pyc','.pyo'):continue
                data=sdk.read(name)
                if rel.startswith('renpy/common/'):
                    if rel.endswith(('.rpy','.rpym')) and name+'c' in sdk_names:continue
                    assets.writestr('assets/'+'/'.join('x-'+p for p in rel.split('/')),data)
                add_tar(tar,rel,data)
            assets.writestr('renplay-plugin.txt','renpy=7.3.5\nsource=official SDK and RAPT, split SDL\n')
            assets.writestr('licenses/renpy-LICENSE.txt',sdk.read(root+'LICENSE.txt'))
            assets.writestr('licenses/renpy-dependencies.html',sdk.read(root+'doc/license.html'))
            assets.writestr('licenses/python-LICENSE.txt',rapt.read(private_root+'lib/python2.7/LICENSE.txt'))
        data=PATCH['patch_private'](private.getvalue(),True)
        stem=out/(version+'.zip')
        tmp=stem.with_suffix('.zip.part')
        try:
            with zipfile.ZipFile(tmp,'w',zipfile.ZIP_DEFLATED) as dest:
                dest.writestr('private.mp3',data)
                dest.writestr('plugin.zip',inner.getvalue())
                for path,lib in libs.items():dest.writestr(path,lib)
                dest.writestr('version.txt',version)
                dest.writestr('yuri-live-v1','native offline translation')
            tmp.replace(stem)
        finally:
            if tmp.exists():tmp.unlink()
        print('Official split ARM64',version,stem.stat().st_size,'bytes',flush=True)

def pack(version, cache, out):
    if version == '7.3.5':
        return pack_split735(cache, out)
    pins = PINS[version]
    py = pins["python"]
    root = f"renpy-{version}-sdk/"
    sdk_path = SELECT_SDK(version, py, pins, cache) if pins.get("engine_only") else fetch(version, "sdk", cache)
    rapt_path = fetch(version, "rapt", cache)
    with zipfile.ZipFile(sdk_path) as sdk, zipfile.ZipFile(rapt_path) as rapt:
        lib = rapt.read(LIB)
        if lib[:5] != b"\x7fELF\x02" or struct.unpack_from("<H", lib, 18)[0] != 183:
            raise RuntimeError("Not an official AArch64 runtime")
        if b"SDL_main\0" not in lib or b"Py_Initialize\0" not in lib or b"python"+py.encode() not in lib:
            raise RuntimeError("Official runtime entry or Python version mismatch")
        names = {n[len(root):]:n for n in sdk.namelist() if n.startswith(root) and not n.endswith("/")}
        for required in ("renpy.py","renpy/bootstrap.py","renpy/__init__.py","renpy/vc_version.py","LICENSE.txt","doc/license.html"):
            if required not in names: raise RuntimeError("missing SDK " + required)
        ver = sdk.read(names["renpy/vc_version.py"])
        # New SDKs carry the literal version in vc_version.py; older 7.5 has
        # a build number there but the verified release archive is exact.
        if version!="7.5.3" and (version+".").encode() not in ver:
            raise RuntimeError("SDK version mismatch")
        common_count = 0
        private,inner = io.BytesIO(),io.BytesIO()
        with tarfile.open(fileobj=private, mode="w:gz", format=tarfile.USTAR_FORMAT) as tar, zipfile.ZipFile(inner,"w",zipfile.ZIP_DEFLATED) as assets:
            add_tar(tar,"main.py",patched_main(sdk.read(names["renpy.py"])))
            for name in sorted(names):
                if not safe_name(name) or not (name.startswith("renpy/") or name.startswith("lib/python"+py+"/")):
                    continue
                # Android build keeps runtime modules only. Common stays
                # available both via native APK asset lookup and disk fallback.
                if pathlib.PurePosixPath(name).suffix in (".pyx",".pxd",".pxi"):
                    continue
                if name.startswith("renpy/common/"):
                    if name.endswith((".rpy",".rpym")) and name+"c" in names:
                        continue
                    data = sdk.read(names[name])
                    common_count += 1
                    asset_name="assets/" + "/".join("x-"+p for p in name.split("/"))
                    assets.writestr(asset_name, data)
                else:
                    data=sdk.read(names[name])
                add_tar(tar,name,data)
            if common_count < 50: raise RuntimeError("Incomplete common assets")
            assets.writestr("renplay-plugin.txt","renpy="+version+"\nsource=official SDK and RAPT\n")
            assets.writestr("licenses/renpy-LICENSE.txt",sdk.read(names["LICENSE.txt"]))
            assets.writestr("licenses/renpy-dependencies.html",sdk.read(names["doc/license.html"]))
        # Apply the same bootstrap interception used on our legacy engine packs.
        data = PATCH["patch_private"](private.getvalue(), True)
        stem = out/(version+".zip")
        tmp = stem.with_suffix(".zip.part")
        try:
            with zipfile.ZipFile(tmp,"w",zipfile.ZIP_DEFLATED) as dest:
                dest.writestr("private.mp3",data)
                dest.writestr("plugin.zip",inner.getvalue())
                dest.writestr("lib/librenpython.so",lib)
                dest.writestr("version.txt",version)
                dest.writestr("yuri-live-v1","native offline translation")
            tmp.replace(stem)
        finally:
            if tmp.exists():tmp.unlink()
    print("Official ARM64",version,stem.stat().st_size,"bytes",common_count,"common files",flush=True)

if __name__=="__main__":
    ap=argparse.ArgumentParser()
    ap.add_argument("--cache",type=pathlib.Path,default=ROOT/"build/downloads-renpy-official")
    ap.add_argument("--out",type=pathlib.Path,default=ROOT/"build/renpy-native-assets/engines")
    ap.add_argument("--version",choices=PINS,action="append",help="repeat to build selected official releases only")
    a=ap.parse_args()
    a.cache.mkdir(parents=True,exist_ok=True);a.out.mkdir(parents=True,exist_ok=True)
    for v in a.version or PINS:pack(v,a.cache,a.out)
