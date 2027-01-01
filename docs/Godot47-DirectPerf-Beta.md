# Godot 4.7.2 direct EXE performance beta

This private-test candidate still keeps and mounts the original EXE. No PCK
extraction, EXE copy, Windows executable launch, arbitrary filesystem grant,
network permission, renderer spoofing, or change to scene logic. The official
Spine 4.3 integration and its separate license obligations are unchanged.

The signed main provider opens the selected original read-only. The companion
validates its size, pack boundary, project format and seekability before startup.
A local content proxy remains preflighted as a fallback. Before project scripts
run, the native Android filesystem backend freezes the host-supplied exact
content alias and validates/duplicates the original O_RDONLY regular-file
descriptor with CLOEXEC. Only this alias uses positional reads; independent
handles own separate logical cursors and dup'd descriptors. No /proc/self/fd
reopen or shared lseek. The original is not copied; all other paths continue
through stock Godot's filesystem backend. Native qualification failure falls
back to the previously verified proxy only during initial setup. A later read
failure reports real partial/EOF/error, not fake success.

Read-ahead for requests under 4096 bytes uses at most 64 KiB per active
reader, 64 caches globally (4 MiB). Large reads go directly to the destination.
Cached reads verify original size/time metadata to avoid hiding a source changed
during play. Close releases handles and cache. Host regression exercises sparse
offsets over 2 GiB, simultaneous independent reads, cache bound, wrong-size,
writable/pipe rejection, actual EOF/truncation and byte comparison. A separate
synthetic Linux memfd benchmark (48k PCK-like reads, 27.4 MB) yielded direct
pread 24.72 ms, read-ahead 20.91 ms, serialized callback model 2170.77 ms.
The serialized model is not Android Binder/FUSE; these are not phone timings.

The new structured log reports DIRECT_FD_READY or DIRECT_FD_FALLBACK;
DIRECT_IO has opens, logical reads, bytes, pread calls, actual bytes and
cumulative syscall milliseconds. RESOURCE_DECOMP_FALLBACK indicates an import
variant selected for CPU decompression, not itself a measured decode.
TEXTURE_DECODE samples actual GLES image->decompress calls, total pixels and
cumulative milliseconds, and DECOMP_FALLBACK_COUNT samples successful variant
selection. First 24 fallback hashes retained; no full resource path, game text,
FD number, save, credentials or audio recorded. This patch measures texture
decode but does not change texture data, GPU feature detection, remaps or
rendering. Desktop official PCM test mixes two generated test tones from packed
resources and captures actual signal through a virtual sink across pause/resume;
it does not prove a specific Android device's physical audio output. Stock
Android OpenSL mixing, focus-out pause and focus-in resume paths are unchanged.

A17 startup, New Game, scene timing and actual audio still require device
testing. Official Android native exports can have platform texture variants or
game assets that are unavailable in a desktop EXE; this candidate does not
promise equivalent startup times.
