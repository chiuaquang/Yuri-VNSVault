package yuri.vnsvault.vn;

import android.content.Context;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import java.util.Base64;

/** Lazy standalone interpreter, never the game's Python or engine process.
 * Runs only on the export worker, never on the game/UI thread. */
final class RenpyScreenRecovery {
 static synchronized String recover(Context context,byte[] pickle){
  if(pickle.length>8*1024*1024)throw new IllegalArgumentException("Compiled screen too large");
  if(!Python.isStarted())Python.start(new AndroidPlatform(context.getApplicationContext()));
  return Python.getInstance().getModule("yuri_screens").callAttr("recover",Base64.getEncoder().encodeToString(pickle)).toJava(String.class);
 }
}
