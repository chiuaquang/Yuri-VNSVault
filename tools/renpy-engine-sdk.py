#!/usr/bin/env python3
"""Read only official SDK engine members through bounded byte ranges.
Never retrieve tutorial/example games. The upstream full SDK SHA is provenance,
not a verified hash of the partial archive; each selected member is checked
against ZIP CRC and the selected-content SHA manifest when pinned.
"""
import hashlib, io, json, pathlib, re, struct, tempfile, time, urllib.request, zipfile

def request(url, range_value, limit):
    for attempt in range(4):
        try:
            req=urllib.request.Request(url,headers={"Range":range_value,"User-Agent":"Yuri engine-only SDK builder","Accept-Encoding":"identity"})
            with urllib.request.urlopen(req,timeout=60) as response:
                if response.status!=206:raise RuntimeError("Official server did not honor bounded HTTP Range")
                m=re.fullmatch(r"bytes (\d+)-(\d+)/(\d+)", response.headers.get("Content-Range",""))
                if not m:raise RuntimeError("Invalid range response")
                a,b,total=map(int,m.groups())
                if b<a or b-a+1>limit:raise RuntimeError("Oversized range")
                if range_value.startswith("bytes=-"):
                    if b!=total-1 or b-a+1!=int(range_value[7:]):raise RuntimeError("Invalid suffix range")
                elif f"bytes={a}-{b}"!=range_value:raise RuntimeError("Wrong range")
                data=response.read(limit+1)
                if len(data)!=b-a+1:raise RuntimeError("Truncated range")
                return data,a,total
        except Exception:
            if attempt==3:raise
            time.sleep(1+attempt)

def allowed_sdk(name, prefix, py):
    if not name.startswith(prefix):return False
    name=name[len(prefix):]
    if name in ("renpy.py","LICENSE.txt","doc/license.html"):return True
    if not name.startswith(("renpy/","lib/python"+py+"/")):return False
    # No game example roots or audio/music files.
    return not name.lower().endswith((".ogg",".mp3",".wav",".opus",".flac",".m4a",".mid",".midi"))

def selected_digest(z):
    h=hashlib.sha256()
    for name in sorted(z.namelist()):
        h.update(name.encode("utf-8")+b"\0")
        h.update(hashlib.sha256(z.read(name)).digest())
    return h.hexdigest()

def select_sdk(version,py,pin,cache):
    prefix=f"renpy-{version}-sdk/"
    dst=cache/f"renpy-{version}-sdk-engine-only.zip"
    expected=pin.get("sdk_engine")
    if not expected or not re.fullmatch(r"[0-9a-f]{64}", expected):raise RuntimeError("Missing pinned selected SDK content SHA")
    if dst.exists():
        with zipfile.ZipFile(dst) as z:
            if any(not allowed_sdk(n,prefix,py) for n in z.namelist()):raise RuntimeError("Unexpected non-engine cache member")
            digest=selected_digest(z)
            if digest==expected:return dst
        raise RuntimeError("Selected SDK cache digest changed")
    url=f"https://www.renpy.org/dl/{version}/{prefix[:-1]}.zip"
    # First read the fixed end record. Refuse ZIP comments/ZIP64 instead of
    # downloading a large suffix that could include an unrelated game file.
    eocd,end,total=request(url,"bytes=-22",22)
    ident,disk,cdisk,entries_here,entries,size,offset,comment=struct.unpack("<4s4H2LH",eocd)
    if ident!=b"PK\x05\x06" or disk!=0 or cdisk!=0 or entries_here!=entries or comment or offset+size!=end or size>8*1024*1024:
        raise RuntimeError("Unexpected official SDK ZIP directory")
    directory,a,t=request(url,f"bytes={offset}-{offset+size-1}",size)
    if t!=total:raise RuntimeError("Official SDK changed")
    with tempfile.TemporaryFile() as sparse:
        sparse.truncate(total);sparse.seek(offset);sparse.write(directory);sparse.write(eocd);sparse.flush()
        with zipfile.ZipFile(sparse) as central:
            infos=sorted(central.infolist(),key=lambda n:n.header_offset)
            if len({n.filename for n in infos})!=len(infos):raise RuntimeError("Duplicate official SDK names")
            selected=[n for n in infos if not n.is_dir() and allowed_sdk(n.filename,prefix,py)]
            wanted={n.filename for n in selected}
            if not {prefix+"renpy.py",prefix+"renpy/bootstrap.py",prefix+"renpy/__init__.py",prefix+"LICENSE.txt",prefix+"doc/license.html"}.issubset(wanted):
                raise RuntimeError("Engine SDK incomplete")
            # For adjacent selected members fetch contiguous local records.
            # Unselected members always terminate a range; no sample game bytes.
            spans=[];start=None;stop=None
            for i,n in enumerate(infos):
                bound=infos[i+1].header_offset if i+1<len(infos) else offset
                if n.filename in wanted:
                    if start is None:start=n.header_offset
                    stop=bound
                elif start is not None and n.is_dir() and n.file_size==0:
                    stop=bound # directory headers only, no payload
                elif start is not None:
                    spans.append((start,stop));start=stop=None
            if start is not None:spans.append((start,stop))
            print(f"{version}: {len(selected)} engine-only SDK files; {len(spans)} ranges, {sum(b-a for a,b in spans)} bytes",flush=True)
            for start,stop in spans:
                for a in range(start,stop,8*1024*1024):
                    b=min(stop,a+8*1024*1024)
                    data,_,t=request(url,f"bytes={a}-{b-1}",b-a)
                    if t!=total:raise RuntimeError("Official SDK changed during selected read")
                    sparse.seek(a);sparse.write(data)
            sparse.flush()
            tmp=dst.with_suffix(".zip.part")
            try:
                with zipfile.ZipFile(tmp,"w",zipfile.ZIP_DEFLATED) as out:
                    for n in selected:
                        out.writestr(n.filename,central.read(n))
                with zipfile.ZipFile(tmp) as out:digest=selected_digest(out)
                if digest!=expected:raise RuntimeError("Selected SDK content SHA mismatch")
                tmp.replace(dst)
                print(f"{version}: SDK_ENGINE_SHA256={digest}",flush=True)
            finally:tmp.unlink(missing_ok=True)
    return dst
