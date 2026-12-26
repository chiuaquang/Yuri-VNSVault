package org.libsdl.app;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w852dp-h393dp-land-xhdpi")
public class RgssStartupTest {
    @Test public void fullscreenBeforeSurfaceAndRepeatedNativeRequest() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Window w = activity.getWindow();
        SDLActivity.applyWindowStyle(w,true);
        assertTrue(SDLActivity.mFullscreenModeActive);
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,w.getAttributes().layoutInDisplayCutoutMode);
        int flags=w.getDecorView().getSystemUiVisibility();
        assertTrue((flags & View.SYSTEM_UI_FLAG_FULLSCREEN)!=0);
        assertTrue((flags & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION)!=0);
        assertTrue((w.getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN)!=0);
        SDLActivity.applyWindowStyle(w,true);
        assertEquals(flags,w.getDecorView().getSystemUiVisibility());
        SDLActivity.applyWindowStyle(w,false);
        assertFalse(SDLActivity.mFullscreenModeActive);
        assertFalse((w.getAttributes().flags & WindowManager.LayoutParams.FLAG_FULLSCREEN)!=0);
        activity.finish();
    }
    @Test public void initialResizeDoesNotLaunchBeforeStable() {
        StableSurfaceStart gate=new StableSurfaceStart();
        AtomicInteger calls=new AtomicInteger();
        org.robolectric.shadows.ShadowLooper main=Shadows.shadowOf(Looper.getMainLooper());
        gate.afterResize(calls::incrementAndGet);
        main.idleFor(Duration.ofMillis(60));
        assertFalse(gate.isStable());
        // Phone log: first surface 2240x1003, then 2340x1080 after 62 ms.
        gate.afterResize(calls::incrementAndGet);
        main.idleFor(Duration.ofMillis(StableSurfaceStart.SETTLE_MS-1));
        assertFalse(gate.isStable());
        assertEquals(0,calls.get());
        main.idleFor(Duration.ofMillis(1));
        assertTrue(gate.isStable());
        assertEquals(1,calls.get());
    }
    @Test public void destroyedSurfaceCancelsStartupCallback() {
        StableSurfaceStart gate=new StableSurfaceStart();
        AtomicInteger calls=new AtomicInteger();
        gate.afterResize(calls::incrementAndGet);
        gate.reset();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000));
        assertFalse(gate.isStable());
        assertEquals(0,calls.get());
    }
}
