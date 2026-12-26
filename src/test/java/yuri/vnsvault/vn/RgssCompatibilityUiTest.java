package yuri.vnsvault.vn;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class RgssCompatibilityUiTest {
    @Test public void compatibilityLaunchDoesNotTouchSavedAssistance() throws Exception {
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        File nativeDir=new File(a.getCacheDir(),"mock-native");
        nativeDir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(nativeDir,"libmkxp-z.so"))){out.write(1);}
        a.getApplicationInfo().nativeLibraryDir=nativeDir.getAbsolutePath();
        File root=new File(a.getCacheDir(),"ExampleGame");
        root.mkdirs();
        Game g=new Game("ExampleGame","RPG Maker VX Ace",root,"");
        a.getSharedPreferences("translation",0).edit().putBoolean(g.id,true).putBoolean(g.id+"-trainer",true).commit();
        a.rgssCompatibility(g);
        AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        Intent started=Shadows.shadowOf(a).getNextStartedActivity();
        assertNotNull(started);
        assertEquals("com.hatkid.mkxpz.MainActivity",started.getComponent().getClassName());
        assertEquals(3,started.getIntExtra("mkxpz.rgss",-1));
        assertTrue(started.getBooleanExtra("yuri.rgss_compatibility",false));
        assertFalse(started.hasExtra("yuri.assist_path"));
        assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id,false));
        assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id+"-trainer",false));
        assertFalse(AssistConfig.directory(a,g).exists());
    }
}
