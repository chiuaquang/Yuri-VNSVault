The Java Android host under renpy-plugin/src/main/java/org is adapted from
RenPlay (Reset171), GPL-3.0, commit 2fa4523d58c0a5664d4188437e5f871c86073e5d.
https://github.com/Reset171/RenPlay
It includes Ren'Py Android, SDL2, jnius and jtar code under their original licenses.
Ren'Py engine packages are pinned to upstream public RenPlay releases and only the
ARM64 portion is repackaged by tools/prepare-renpy-native.py. Ren'Py engine
sources: https://github.com/renpy/renpy and https://github.com/renpy/renpy-build.
See upstream licenses https://www.renpy.org/doc/html/license.html and the
corresponding RenPlay GPL source. No commercial games are bundled.

Legacy Ren'Py Android runtime assets 7.4.11, 7.8.4 and 8.0.3 are adapted from
MINE-SE, MIT, commit dfecbfd85949893bbee7598c02c0c368338c8295:
https://github.com/New-Traduction-Club/MINE-SE
Native runtime assets remain subject to their original upstream Ren'Py and
dependency licenses; pinned paths and checksums are recorded in
tools/mine-renpy-pins.json. Only engine code/common resources are packaged.

Ren'Py 7.3.5 is packaged directly from its original, pinned SDK and Android
RAPT distribution, with its split SDL2/Python libraries intact:
https://www.renpy.org/release/7.3.5
No JoiPlay APK code, binary, or asset is included. Upstream license documents
are embedded in the engine archive. The 32-bit-only ARM 7.1.3 release is not
represented as an ARM64 engine.
