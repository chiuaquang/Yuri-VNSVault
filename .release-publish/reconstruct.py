"""Recreate the locally verified signed APK from its exact CI artifact.
The recipe contains only copied byte ranges and public signed-APK bytes.
No signing key or credential is present in this workflow."""
import base64, hashlib, json, pathlib, sys, zlib
src, recipe, dest = map(pathlib.Path, sys.argv[1:])
meta = json.loads(zlib.decompress(recipe.read_bytes()))
with src.open('rb') as f:
    assert hashlib.file_digest(f, 'sha256').hexdigest() == meta['base']
h = hashlib.sha256()
size = 0
with src.open('rb') as f, dest.open('wb') as out:
    for op in meta['ops']:
        if op[0] == 'c':
            offset, length = op[1:]
            assert 0 <= offset <= src.stat().st_size and 0 <= length <= src.stat().st_size - offset
            f.seek(offset)
            while length:
                part = f.read(min(length, 4 * 1024 * 1024))
                assert part
                out.write(part); h.update(part); size += len(part); length -= len(part)
        else:
            assert op[0] == 'b'
            part = base64.b64decode(op[1], validate=True)
            out.write(part); h.update(part); size += len(part)
assert size == meta['size'] and h.hexdigest() == meta['signed']
print(dest.name, size, h.hexdigest())
