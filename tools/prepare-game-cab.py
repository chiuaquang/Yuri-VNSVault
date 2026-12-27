#!/usr/bin/env python3
"""Restore the pinned Android ARM64 CAB reader (no Windows/game files)."""
import hashlib, pathlib, shutil, subprocess, tempfile, urllib.request
URL='https://packages.termux.dev/apt/termux-main/pool/main/c/cabextract/cabextract_1.12_aarch64.deb'
PKG_SHA='440c06ba20242a102b5f20150c9dab8573d259947e4e03b2d244edac9fad6c64'
BIN_SHA='ba7612e652e44352cf45a2934e48bbfea95d1b881b125d305b36193f7c3b2416'
root=pathlib.Path(__file__).resolve().parents[1]
output=root/'src/main/lib/arm64-v8a/libyuri_cabextract.so'
if output.exists() and hashlib.sha256(output.read_bytes()).hexdigest()==BIN_SHA:
    print('Verified CAB reader'); raise SystemExit(0)
with tempfile.TemporaryDirectory(prefix='yuri-cab-') as tmp:
    tmp=pathlib.Path(tmp);pkg=tmp/'cabextract.deb'
    with urllib.request.urlopen(URL,timeout=60) as r: pkg.write_bytes(r.read())
    if hashlib.sha256(pkg.read_bytes()).hexdigest()!=PKG_SHA: raise SystemExit('CAB package checksum mismatch')
    subprocess.run(['dpkg-deb','-x',str(pkg),str(tmp/'root')],check=True)
    binary=tmp/'root/data/data/com.termux/files/usr/bin/cabextract'
    if hashlib.sha256(binary.read_bytes()).hexdigest()!=BIN_SHA: raise SystemExit('CAB binary checksum mismatch')
    output.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(binary,output);output.chmod(0o755)
print('Verified CAB reader')
