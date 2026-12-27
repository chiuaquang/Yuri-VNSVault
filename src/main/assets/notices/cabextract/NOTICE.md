# CAB extraction helper

The unchanged cabextract 1.12 ARM64 executable is from Termux's `cabextract_1.12_aarch64.deb` (GPL-3.0). Only the trusted Android executable is invoked; Windows PE game files are read as data. The upstream corresponding original source archive is included here, with its own licenses. No game material is included.

* Upstream: https://www.cabextract.org.uk/cabextract-1.12.tar.gz
* Source SHA-256: `8f39ad5f9c076b9c62c67dea4f8649e75dcc16899a2d8122ca32ba68262cb713`
* Termux build recipe: https://github.com/termux/termux-packages/tree/master/packages/cabextract
* ARM64 package: https://packages.termux.dev/apt/termux-main/pool/main/c/cabextract/cabextract_1.12_aarch64.deb
* Package SHA-256: `440c06ba20242a102b5f20150c9dab8573d259947e4e03b2d244edac9fad6c64`
* Bundled executable SHA-256: `ba7612e652e44352cf45a2934e48bbfea95d1b881b125d305b36193f7c3b2416`

To reproduce the ARM64 binary: build the supplied source with Termux's Android/aarch64 toolchain using the public recipe, or use `tools/prepare-game-cab.py` to extract the exact verified distribution package. Linux host test: extract the source archive, run `./configure --disable-shared && make`, and invoke tests with `CABEXTRACT_TEST_BIN` pointing to the compiled binary.
