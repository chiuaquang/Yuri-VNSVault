# Godot 4.7.2 diagnostic-only code6 (v0.2.74 beta)

On the reported A17, code5 logged DIRECT_FD_READY and engine setup 15,912 ms /
first loop 16,011 ms, compared with previous 48,674 / 48,760 ms. That session
establishes roughly 3× faster setup, not full-game performance. Its millions
of DIRECT_IO logical reads were not millions of disk reads: one snapshot
reported approximately 3.8 million logical reads, 82 payload preads and 17 ms
of cumulative payload read time. Godot's one-byte get_8 and text parsing paths
can make many logical calls; source mutation metadata checks are also a
possible overhead not measured by this counter. This patch changes neither.

Before code6, every 8192 logical calls logged a new sample under a shared
512-line cap, potentially exhausting error capacity. Code6:
- First direct sample, then at most 8 total periodic samples separated by at
  least 500,000 logical reads and five seconds; no timing or lock on nearly
  all reads. Real native setup completion and orderly termination each
  reserve a summary with the same six unsigned counters.
- Measured texture decode, decompression/portable variant selection have
  independent bounded samples and lifecycle summaries; no texture data,
  renderer, audio, resource selection or game behavior changed.
- Essential unique load failures, failed requests, short reads, rejected
  portable resources and pack mount results reserve 384 records; duplicate
  identical fault lines need only one representation. At essential overflow,
  PACK_LOG_LIMIT explicitly indicates omitted records; RESOURCE_ERROR_OVERFLOW_COUNT records dropped fault attempts at bounded milestones and final lifecycle summary. Existence probes
  and successful samples cannot consume their budget.
- Native total bounded to 495 records, no paths, FD numbers, game text,
  credentials or saves in copied output. Java compacts legacy read floods
  in current and prior sessions, retains latest counters plus actual errors,
  rejects incomplete final writes and strips pack names.
- If a process is killed abruptly, final termination cannot be emitted;
  earlier periodic summaries and durable errors survive.

Offline and opt-in Internet companions retain separate package IDs, exact
content aliases, manifest permissions and private saves as in code5.
The original EXE is not copied or extracted. Code6 is diagnostic-only; no
physical game/audio claim or new speed promise. Host regression and both
APK lanes are tested; prior code5 real Spine desktop and packed PCM output
were verified and are unchanged.
