package yuri.vnsvault.shared;
import android.content.SharedPreferences;

/** Keep the Ren'Py help menu on the companion's existing preference keys. */
public final class RenpyAssistSettings {
 private RenpyAssistSettings(){}
 public static boolean live(SharedPreferences prefs,String id,boolean enabled){
  return enabled&&!prefs.getBoolean(id+"-dictionary-only",!prefs.contains(id)&&enabled);
 }
 public static void save(SharedPreferences prefs,String id,boolean enabled,boolean trainer,boolean live,String choice){
  prefs.edit().putBoolean(id,enabled||live).putBoolean(id+"-trainer",trainer)
   .putBoolean(id+"-dictionary-only",!live).putString(id+"-renpy-live-choice",LiveChoices.normalize(choice)).apply();
 }
}
