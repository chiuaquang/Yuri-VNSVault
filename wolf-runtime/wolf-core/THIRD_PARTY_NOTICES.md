# Third-Party Notices & Reference Provenance

`wolf-core` is an independent C++20 implementation. Below are all third-party libraries linked or vendored during builds, plus open-source projects consulted strictly for format/behavior cross-checking.

## Linked / Vendored Libraries

| Component | Purpose | License |
| --- | --- | --- |
| LZ4 (`lz4.c` / `lz4.h`) | Decompression & compression of WOLF 3.x `.mps`, `.dat`, and Format 3 `.sav` blocks | BSD-2-Clause |
| `stb_image.h` | Desktop PNG/JPEG/BMP image decoding | MIT / Public Domain (Unlicense) |
| `stb_vorbis.c` | Desktop OGG Vorbis audio decoding | MIT / Public Domain (Unlicense) |
| `dr_mp3.h` (`dr_libs` `dfbebc3`) | Desktop MP3 audio decoding | Unlicense / MIT-0 |
| `nlohmann/json` | Probe & host state serialization | MIT |
| SDL3 / SDL3_ttf (Desktop player only) | Windows preview window, input, audio output, font rasterization | zlib |

## Format & Behavior References (No Copied Proprietary Assets)

| Project | Pinned Commit / Version | License | Consulted For |
| --- | --- | --- | --- |
| `wolf-rs` (`mea1224/wolf-rs`) | `0d9894872164077aadc6b04816bb94ba527ef2e1` | MPL-2.0 (WOLF350 crypto notes: Sinflower, MIT) | Startup rules, window config, DXA v8 (`wolf350`), route/tile/media/audio behavior, Format 3 native `.sav` envelope |
| `WodiLib` (`kameske/WodiLib`) | `f8d74b5565f38cc550b37e26b63e105c4691be2d` | MIT | Event command codes, picture/window flags, move route opcodes, DB management, key input, tileset chip settings |
| `wolfrpg-map-parser` | `0.6.0` | MIT | Picture command options and durations |
| `wolf-rpg-formats` (`djytw/wolf-rpg-formats`) | `5c70e643693e08f99bf299a2ca598f7eaa02c542` | MIT | Legacy tileset, `Game.dat`, and common event binary layouts |
| `wolftrans` (`elizagamedev/wolftrans`) | `dcf5d7625868e38597e161bf1e3f383841785de1` | MPL-2.0 | Database/file encoding cross-checks |
| WOLF RPG Editor Official Help (`silversecond.com`) | Official docs | Reference | System variables, special text codes, event commands, sound, and save semantics |

No original `Game.exe` binaries, game assets, extracted game data, fonts, private saves, or screenshots are committed to this repository.
