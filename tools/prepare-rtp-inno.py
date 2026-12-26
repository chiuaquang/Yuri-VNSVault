#!/usr/bin/env python3
"""Prepare a resource-only Inno Setup reader from pinned Termux ARM64 packages.
No RTP assets fetched. Requires Python 3, dpkg-deb, readelf and patchelf.
"""
import argparse, hashlib, pathlib, shutil, subprocess, tempfile, urllib.request
BASE = "https://packages.termux.dev/apt/termux-main/"
PACKAGES = {
    "termux-licenses": ("pool/main/t/termux-licenses/termux-licenses_2.2_all.deb", "a3265cd1cf7d04754f2fb683eaf5b21918263792fd714457127900c1d6d9bcd9"),
    "boost": ("pool/main/b/boost/boost_1:1.92.0_aarch64.deb", "1cc81ed769453f84944095dab82228af747637e33e5eefdb8738ad2ca6964b24"),
    "innoextract": ("pool/main/i/innoextract/innoextract_1.13.0-1_aarch64.deb", "b51340eaa0e55e77089160090d3a3e700439593285bd1c57c55ecf8601cc1196"),
    "libc++": ("pool/main/libc/libc++/libc++_30_aarch64.deb", "53d0b84a7ba7459024257cb94d5b136fe13ef858567f65a8064b35950799f2ca"),
    "libiconv": ("pool/main/libi/libiconv/libiconv_1.19.1_aarch64.deb", "a1c6323eff4f660e16ae6f5832356444b3269c19a4f61146355a49e7c4be5ed1"),
    "liblzma": ("pool/main/libl/liblzma/liblzma_5.8.5_aarch64.deb", "941f2d822b81dd649ff921d14c024f7823ae55d9ddb085292634a9eb430b0de7"),
    "libbz2": ("pool/main/libb/libbz2/libbz2_1.0.8-8_aarch64.deb", "4335d7f060650b0aabef545d1334c2f9f280223d5962e13c24a00ec934b794ba"),
    "zlib": ("pool/main/z/zlib/zlib_1.4_aarch64.deb", "e3027565ae50bcd8ba5113c988b589754ae192c9cc3e6afbe3e4ed7c06b2598e"),
}
# Package executables/dependencies under unique JNI file names. Avoid conflicts
# with mkxp-z/Ren'Py/llama's C++ runtime and Android's system zlib.
LIBS = {
    "liblzma.so.5": "libyrtp_lzma.so", "libiconv.so": "libyrtp_iconv.so",
    "libc++_shared.so": "libyrtp_cxx.so", "libz.so.1": "libyrtp_z.so",
    "libbz2.so.1.0": "libyrtp_bz2.so",
    **{"libboost_"+n+".so": "libyrtp_boost_"+n+".so" for n in
       ("atomic","container","filesystem","iostreams","program_options","random")}
}
def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--patchelf", default="patchelf")
    ap.add_argument("--cache", type=pathlib.Path, help="optional cache containing verified package .deb files")
    args=ap.parse_args()
    repo=pathlib.Path(__file__).resolve().parents[1]
    output=repo/"src/main/lib/arm64-v8a"
    output.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="yuri-inno-") as tmp:
        tmp=pathlib.Path(tmp)
        for name,(url,digest) in PACKAGES.items():
            pkg=(args.cache/name).with_suffix(".deb") if args.cache else tmp/(name+".deb")
            if not pkg.is_file():
                pkg.parent.mkdir(parents=True,exist_ok=True)
                with urllib.request.urlopen(BASE+url,timeout=60) as reply:
                    pkg.write_bytes(reply.read())
            if hashlib.sha256(pkg.read_bytes()).hexdigest()!=digest:
                raise RuntimeError(f"Checksum mismatch: {name}")
            subprocess.run(["dpkg-deb","-x",str(pkg),str(tmp/"root")],check=True)
        root=tmp/"root/data/data/com.termux/files/usr"
        for old,new in {**LIBS,"innoextract":"libyrtp_inno.so"}.items():
            source=root/("bin" if old=="innoextract" else "lib")/old
            target=output/new
            shutil.copyfile(source,target);target.chmod(0o755)
            needed=subprocess.check_output([args.patchelf,"--print-needed",str(target)],text=True).splitlines()
            patch=[args.patchelf,"--page-size","16384","--remove-rpath"]
            if old!="innoextract":patch+=["--set-soname",new]
            for dep in needed:
                if dep in LIBS:patch+=["--replace-needed",dep,LIBS[dep]]
                elif dep not in {"libc.so","libm.so","libdl.so"}:raise RuntimeError(f"Unpackaged dependency: {dep}")
            subprocess.run([*patch,str(target)],check=True)
            print(target.name,hashlib.sha256(target.read_bytes()).hexdigest())
        notices=repo/"src/main/assets/notices/rtp-inno"
        notices.mkdir(parents=True,exist_ok=True)
        for name in PACKAGES:
            license_file=root/"share/doc"/name/"copyright"
            if license_file.is_file():shutil.copyfile(license_file,notices/(name+".txt"))
        for name in ("COPYING","COPYING.GPLv2","COPYING.GPLv3","COPYING.LGPLv2.1"):
            license_file=root/"share/doc/liblzma"/name
            if license_file.is_file():shutil.copyfile(license_file,notices/("liblzma-"+name+".txt"))
        for name in ("LGPL-2.1.txt","GPL-3.0.txt","BSL-1.0.txt","NCSA.txt","Apache-2.0.txt"):
            license_file=root/"share/LICENSES"/name
            if license_file.is_file():shutil.copyfile(license_file,notices/name)
        print("Prepared pinned Inno Setup reader. No RPG Maker assets included.")
if __name__=="__main__":main()
