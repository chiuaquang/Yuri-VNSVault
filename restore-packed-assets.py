#!/usr/bin/env python3
"""Restore original binary/legacy files from the verified GitHub asset archive."""
import hashlib, json, os, tempfile, zipfile, shutil, pathlib
root=pathlib.Path(__file__).resolve().parent
manifest=json.loads((root/'.packed-assets/manifest.json').read_text())
with tempfile.TemporaryDirectory() as temp:
    archive=pathlib.Path(temp)/'assets.zip'
    digest=hashlib.sha256()
    with archive.open('wb') as stream:
        for part in manifest['parts']:
            data=(root/part).read_bytes()
            digest.update(data);stream.write(data)
    if archive.stat().st_size != manifest['bytes'] or digest.hexdigest()!=manifest['sha256']:
        raise SystemExit('Archive integrity verification failed')
    with zipfile.ZipFile(archive) as z:
        assert len(z.infolist()) == manifest['files']
        for item in z.infolist():
            destination=(root/item.filename).resolve()
            if not destination.is_relative_to(root) or '.git' in pathlib.Path(item.filename).parts:
                raise SystemExit('Unsafe archive path')
            data=z.read(item)
            if destination.exists():
                if item.filename in {"src/main/res/drawable-nodpi/yuri_icon.png","src/main/res/drawable-nodpi/yuri_foreground.png","src/main/res/mipmap-xxxhdpi/ic_launcher.png","src/main/res/mipmap-xxxhdpi/yuri_launcher.png"}: continue
                if destination.read_bytes()!=data: raise SystemExit('Refusing to overwrite modified file: '+item.filename)
                continue
            destination.parent.mkdir(parents=True,exist_ok=True)
            destination.write_bytes(data)
            mode=(item.external_attr>>16)&0o777
            if mode: destination.chmod(mode)
print('Restored and verified',manifest['files'],'original binary/legacy files.')
