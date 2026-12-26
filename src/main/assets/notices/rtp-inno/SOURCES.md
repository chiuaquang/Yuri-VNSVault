# Generic RTP installer reader

No RPG Maker RTP resources are bundled. The optional reader is a modified packaging of open-source Termux aarch64 packages, with ELF library names and search paths changed by the published `tools/prepare-rtp-inno.py` script. The script pins the exact package filenames and SHA-256 checksums. It performs neither a download of RTP assets nor decompilation of game scripts.

Packages, upstream source and build recipes:

- innoextract 1.13.0-1 (zlib license): https://github.com/crazy-max/innoextract ; https://github.com/termux/termux-packages/tree/master/packages/innoextract
- Boost 1.92.0 (Boost Software License): https://github.com/boostorg/boost ; https://github.com/termux/termux-packages/tree/master/packages/boost
- GNU libiconv 1.19.1 (LGPL 2.1; tools may be GPL): https://www.gnu.org/software/libiconv/ ; https://ftp.gnu.org/pub/gnu/libiconv/ ; https://github.com/termux/termux-packages/tree/master/packages/libiconv
- liblzma 5.8.5 (XZ Utils; library license as provided in COPYING): https://github.com/tukaani-project/xz ; https://github.com/termux/termux-packages/tree/master/packages/liblzma
- Android LLVM libc++ (Termux libc++ package 30): https://github.com/llvm/llvm-project/tree/main/libcxx ; https://github.com/termux/termux-packages/tree/master/packages/libc%2B%2B
- zlib 1.4 (zlib license): https://github.com/madler/zlib ; https://github.com/termux/termux-packages/tree/master/packages/zlib
- libbz2 1.0.8-8 (bzip2 license): https://sourceware.org/bzip2/ ; https://github.com/termux/termux-packages/tree/master/packages/libbz2

Libraries remain dynamically linked, with the binary package names changed to avoid colliding with other app runtimes. Users can replace/rebuild these libraries and rebuild the app from this repository; APK re-signing may be necessary. The independent library licenses and rights are not superseded by the app's GPL license. To obtain the precise source of a packaged dependency, use the named upstream release and the Termux package recipe/history, and the preparation script records the verified input package.
