package yuri.vnsvault.shared;
/** Native getter called only on Godot's own render thread after main loop startup. */
public final class GodotRuntimeMetrics {
 public static native long framesDrawn();
 private GodotRuntimeMetrics(){}
}
