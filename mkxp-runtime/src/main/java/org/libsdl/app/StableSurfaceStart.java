package org.libsdl.app;

import android.os.Handler;
import android.os.Looper;

/** Coalesce first-launch surface changes before SDL allocates EGL buffers. */
final class StableSurfaceStart {
    static final long SETTLE_MS = 180;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pending;
    private boolean stable;

    boolean isStable() { return stable; }

    void reset() {
        if (pending != null) handler.removeCallbacks(pending);
        pending = null;
        stable = false;
    }

    void afterResize(Runnable ready) {
        reset();
        pending = () -> {
            pending = null;
            stable = true;
            ready.run();
        };
        handler.postDelayed(pending, SETTLE_MS);
    }
}
