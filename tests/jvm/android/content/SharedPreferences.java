package android.content;
public class SharedPreferences {
 public boolean getBoolean(String key,boolean fallback){return fallback;}
 public float getFloat(String k,float v){return v;}
 public String getString(String k,String v){return v;}
 public Editor edit(){return new Editor();}
 public static class Editor{public Editor putBoolean(String key,boolean v){return this;}public Editor putString(String key,String v){return this;}public Editor remove(String key){return this;}public boolean commit(){return true;}public void apply(){}}
 public boolean contains(String key){return false;}
}
