#!/usr/bin/env python3
"""Original portable WF cryptographic helper; synthetic data only."""
import ctypes
import os
import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / "mkxp-runtime/src/main/cpp/wfcrypt/yuri_wfcrypt.c"
with tempfile.TemporaryDirectory() as d:
    path = pathlib.Path(d) / "libtest.so"
    subprocess.run([os.environ.get("CC", "cc"), "-O3", "-Wall", "-Wextra", "-Werror", "-fPIC", "-shared", str(SRC), "-o", str(path)], check=True)
    dll = ctypes.CDLL(str(path))
    for name in ("yuri_wf_encrypt", "yuri_wf_decrypt"):
        fn = getattr(dll, name)
        fn.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int, ctypes.c_void_p, ctypes.c_void_p, ctypes.c_long]
        fn.restype = ctypes.c_int
    enc, dec = dll.yuri_wf_encrypt, dll.yuri_wf_decrypt
    def run(fn, data, nb, nk, iv, key):
        b = ctypes.create_string_buffer(data, len(data))
        assert fn(b, nb, nk, iv, key, len(data)) == 1
        return bytes(b)
    plain = bytes.fromhex("00112233445566778899aabbccddeeff")
    for nk, expected in [(4,"69c4e0d86a7b0430d8cdb78070b4c55a"),
                         (6,"dda97ca4864cdfe06eaf70a0ec0d7191"),
                         (8,"8ea2b7ca516745bfeafc49904b496089")]:
        key, iv = bytes(range(nk*4)), bytes(16)
        cipher = run(enc, plain, 4, nk, iv, key)
        assert cipher.hex() == expected
        assert run(dec, cipher, 4, nk, iv, key) == plain
        print("PASS AES FIPS known-answer key bits", nk*32)
    key=bytes.fromhex("2b7e151628aed2a6abf7158809cf4f3c")
    iv=bytes.fromhex("000102030405060708090a0b0c0d0e0f")
    p=bytes.fromhex("6bc1bee22e409f96e93d7e117393172aae2d8a571e03ac9c9eb76fac45af8e51")
    expected=bytes.fromhex("7649abac8119b246cee98e9b12e9197d5086cb9b507219ee95db113a917678b2")
    assert run(enc,p,4,4,iv,key)==expected
    assert run(dec,expected,4,4,iv,key)==p
    print("PASS NIST multi-block CBC")
    for nb in (4,6,8):
        for nk in (4,6,8):
            key=bytes(range(nk*4));iv=bytes((i*7)%256 for i in range(nb*4))
            p=bytes((i*13+11)%256 for i in range(nb*4*30))
            c=run(enc,p,nb,nk,iv,key)
            assert c!=p and run(dec,c,nb,nk,iv,key)==p
            print("PASS Rijndael round trip",nb*32,nk*32)
    buf=ctypes.create_string_buffer(bytes(33),33)
    assert dec(buf,8,8,bytes(32),bytes(32),33)==0 and bytes(buf)==bytes(33)
    assert enc(buf,7,8,bytes(32),bytes(32),32)==0
    assert dec(None,8,8,bytes(32),bytes(32),32)==0
    print("PASS invalid size/reject without mutation")
