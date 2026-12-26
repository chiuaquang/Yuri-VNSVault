#!/usr/bin/env python3
"""Download the exact ML Kit direct dependencies from Google's Maven; no model files."""
import argparse
import hashlib
from pathlib import Path
from urllib.request import urlopen

BASE = "https://dl.google.com/dl/android/maven2/com/google/mlkit/"
FILES = {
    "translate/17.0.3/translate-17.0.3.aar": "b6194f7b42034309cf8299784b2d5d70a82a2e9287fbe1650dea4d1f3ad1fe55",
    "translate/17.0.3/translate-17.0.3.pom": "f4bab4ff2acfb8e78375a407f9b587b01eec7eeb2a0bf094c1ea5d3c3120d8ab",
    "language-id/17.0.6/language-id-17.0.6.aar": "3610374edfab8537c795195d53645c53923afa1acbe80ef25f5fc8551076a8f7",
    "language-id/17.0.6/language-id-17.0.6.pom": "6f8a79b7cb4cdd9ac7e2f176c75356b14b909586d3d7a9d692276a2569d01787",
}

def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()

def fetch(relative, expected, output):
    dest = output / Path(relative).name
    if dest.is_file() and digest(dest) == expected:
        print(f"Đã có, đúng SHA-256: {dest.name}", flush=True)
        return
    part = dest.with_suffix(dest.suffix + ".part")
    try:
        print(f"Đang tải {dest.name} từ Google Maven…", flush=True)
        received = 0
        with urlopen(BASE + relative, timeout=60) as response, part.open("wb") as f:
            if not response.geturl().startswith("https://"):
                raise OSError("Unexpected non-HTTPS redirect")
            total = int(response.headers.get("Content-Length", 0))
            for chunk in iter(lambda: response.read(256 * 1024), b""):
                f.write(chunk)
                received += len(chunk)
                pct = f" / {total / 1_000_000:.1f} MB ({received / total * 100:.1f}%)" if total else ""
                print(f"\r{received / 1_000_000:.1f} MB{pct}", end="", flush=True)
        print()
        if digest(part) != expected:
            raise OSError(f"SHA-256 không khớp: {dest.name}")
        part.replace(dest)
        print(f"Đã xác minh: {dest.name}")
    finally:
        if part.exists():
            part.unlink()

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("build/mlkit-sdk"))
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    for relative, expected in FILES.items():
        fetch(relative, expected, args.output)
    print("Hoàn tất tải SDK (không bao gồm các model ngôn ngữ).")

if __name__ == "__main__":
    main()
