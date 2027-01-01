#!/usr/bin/env python3
"""Expose official Godot render counter; no frame pacing, rendering or game changes."""
import pathlib,subprocess,sys
root=pathlib.Path(sys.argv[1])
expected=sys.argv[2]
assert subprocess.check_output(["git","rev-parse","HEAD"],cwd=root,text=True).strip()==expected
p=root/"platform/android/java_godot_lib_jni.cpp"
s=p.read_text()
assert "get_frames_drawn" in (root/("core/engine.h" if sys.argv[3]=="3" else "core/config/engine.h")).read_text()
assert "Java_yuri_vnsvault_shared_GodotRuntimeMetrics_framesDrawn" not in s
# All supported JNI source files already include Engine's matching header.
assert ('#include "core/engine.h"' if sys.argv[3]=="3" else '#include "core/config/engine.h"') in s
s+='''

// Yuri host calls this from the engine render thread, never polls display Hz.
extern "C" JNIEXPORT jlong JNICALL Java_yuri_vnsvault_shared_GodotRuntimeMetrics_framesDrawn(JNIEnv *, jclass) {
	Engine *engine = Engine::get_singleton();
	return engine ? static_cast<jlong>(engine->get_frames_drawn()) : -1;
}
'''
p.write_text(s)
print("Expose official rendered frame counter")
