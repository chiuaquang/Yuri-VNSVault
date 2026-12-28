#!/usr/bin/env python3
"""Desktop smoke of the exact packaged runtime Python/common and starter.

Uses the matching SDK Linux executable (not Android binary), so this checks
runtime bootstrap, game path routing and script loading without claiming an
Android GPU, JNI, sound or physical device test.
"""
import argparse, io, json, os, pathlib, subprocess, tarfile, tempfile, zipfile
root=pathlib.Path(__file__).resolve().parents[1]
pins=json.loads((root/"tools/official-renpy-pins.json").read_text())
p=argparse.ArgumentParser()
p.add_argument("--cache",type=pathlib.Path,default=root/"build/downloads-renpy-official")
p.add_argument("--assets",type=pathlib.Path,default=root/"build/renpy-native-assets/engines")
p.add_argument("--version",choices=pins,action="append")
p.add_argument("--logs",type=pathlib.Path,default=root/"build/official-smoke")
a=p.parse_args();a.logs.mkdir(parents=True,exist_ok=True)
for v in a.version or pins:
    # Engine-only inputs intentionally contain no desktop executable. Do not
    # fetch a complete SDK here: tutorial/example games are not needed.
    if pins[v].get("engine_only") and not (a.cache/f"renpy-{v}-sdk.zip").is_file():
        print("SKIP optional desktop smoke (no local complete SDK):",v,flush=True)
        continue
    with tempfile.TemporaryDirectory(prefix="yuri-official-smoke-") as td:
        temp=pathlib.Path(td);runtime=temp/"runtime";runtime.mkdir()
        with zipfile.ZipFile(a.assets/f"{v}.zip") as pack, tarfile.open(fileobj=io.BytesIO(pack.read("private.mp3")), mode="r:gz") as tar:
            for member in tar.getmembers():
                assert member.isfile() and ".." not in pathlib.PurePosixPath(member.name).parts and not pathlib.PurePosixPath(member.name).is_absolute()
                dest=runtime/member.name;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(tar.extractfile(member).read())
        (runtime/"renpy.py").write_bytes((runtime/"main.py").read_bytes())
        prefix=f"renpy-{v}-sdk/"
        plat="linux-x86_64" if v=="7.3.5" else ("py2-linux-x86_64" if pins[v]["python"]=="2.7" else "py3-linux-x86_64")
        with zipfile.ZipFile(a.cache/f"renpy-{v}-sdk.zip") as sdk:
            for info in sdk.infolist():
                rel=info.filename[len(prefix):] if info.filename.startswith(prefix) else ""
                if info.is_dir() or not (rel=="renpy.sh" or rel.startswith("lib/"+plat+"/") or (v=="7.3.5" and rel.startswith("lib/pythonlib2.7/"))):continue
                dest=runtime/rel;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(sdk.read(info));dest.chmod(0o755)
        game=temp/"game-root"/"game";game.mkdir(parents=True)
        (game/"script.rpy").write_text('''init -10 python:
    import sys
    assert "renpy.yuri_native_translation" in sys.modules
define narrator = Character(None)
label start:
    "Yuri native engine smoke."
    return
''')
        env=os.environ.copy();env.update(YURI_GAME_ROOT=str(game.parent),YURI_SAVE_DIR=str(temp/"saves"),
            SDL_AUDIODRIVER="dummy",SDL_VIDEODRIVER="dummy",RENPY_DISABLE_SOUND="1")
        if v=="7.3.5":env.pop("RENPY_DISABLE_SOUND",None) # old engine references sound constants at init even in lint
        # The supplied bogus basedir MUST be replaced by YURI_GAME_ROOT.
        result=subprocess.run([str(runtime/"renpy.sh"),str(temp/"not-the-game"),"lint"],cwd=runtime,env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=60)
        log=a.logs/(v+".log");log.write_bytes(result.stdout)
        text=result.stdout.decode("utf-8",errors="replace")
        assert result.returncode==0,f"{v} smoke failed: {text[-1600:]}"
        assert "lint" in text.lower() and "Ren'Py "+v in text, f"{v} no successful lint evidence: {text[-1000:]}"
        assert (game/"script.rpyc").is_file(),f"{v} game root not compiled"
        print("PASS desktop boot + Yuri hook import + selected game root + lint",v,flush=True)
