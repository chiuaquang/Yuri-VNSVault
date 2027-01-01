# Yuri Godot runtime controls beta

Godot 3.6.3, 4.6.3 and 4.7.2 candidate companions keep original touch, mouse, controller and game UI.
By default virtual controls and FPS are **off**. In a running game press
Android Back (swipe system navigation into view if needed) for Yuri Godot's
menu. It offers virtual keyboard enable/disable, FPS enable/disable,
per-slot key configuration, opacity/size, drag positions, sanitized last
log copy and explicit exit confirmation. An optional ☰ is visible only
when virtual buttons are enabled. Outside virtual buttons, touches go
to the original game view. FPS-only text does not consume touch events.

Twelve configurable slots include a hidden option, arrows, A–Z, 0–9,
Enter/Esc/Space/Shift/Ctrl/Tab/Backspace, F1–F12. Settings persist by game
UUID in the companion, with normalized positions for portrait/landscape.
Hold buttons simultaneously; duplicate bindings use reference counts.
Release all held virtual keys on cancel, menu, focus loss, pause, stop,
disable or teardown. The overlay routes actual Android SOURCE_KEYBOARD
KeyEvents to Godot's official Android input handler, does not patch game
scripts or alter game action mappings. Games must already support the
chosen keys; gamepad-only/touch-only games may not react to keyboard.

FPS uses the official Engine::get_frames_drawn() counter sampled on the
engine render thread with monotonic elapsed time. No estimated display
refresh rate, simulated frames or forced FPS. It shows — until actual
samples are available, and resets on pause/resume. Zero is a genuine
zero-frame interval, not an error. Frames are engine-rendered, not an
external physical display benchmark.

The 4.7.2 offline and Internet variants retain separate package IDs/permissions,
original EXE direct read-only mounting and diagnostic code6. Godot 3.6.3 and
4.6.3 retain their existing external PCK cache and private save directories.
No new network/storage permission, game code, asset, trainer or translation
behavior. Host tests exercise actual Android views and key event sequences,
and an official desktop Godot synthetic scene receives real X11 keyboard
events and renders frames. Native ARM64 builds verify the JNI getter.
Actual A17 touch layout/FPS and specific game mappings require device
testing. No public release.
