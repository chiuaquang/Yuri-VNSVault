package android.content;
import java.io.*;import android.content.res.AssetManager;
public class Context {public static final int MODE_PRIVATE=0;final File data,assets;final java.util.Map<String,SharedPreferences> preferences=new java.util.HashMap<>();public Context(File root,File assets){this.data=root;this.assets=assets;root.mkdirs();}public <T> T getSystemService(Class<T> c){throw new UnsupportedOperationException();}public ContentResolver getContentResolver(){throw new UnsupportedOperationException();}public android.content.pm.ApplicationInfo getApplicationInfo(){throw new UnsupportedOperationException();}public Context getApplicationContext(){return this;}public File getFilesDir(){return data;}public File getCacheDir(){File f=new File(data,"cache");f.mkdirs();return f;}public AssetManager getAssets(){return new AssetManager(assets);}public synchronized SharedPreferences getSharedPreferences(String n,int m){return preferences.computeIfAbsent(n,k->new SharedPreferences());} public android.content.pm.PackageManager getPackageManager(){return null;}
 public int checkSelfPermission(String permission){return android.content.pm.PackageManager.PERMISSION_DENIED;}
 public void enforceCallingPermission(String permission,String message){throw new SecurityException(message);}
 public String getPackageName(){return "yuri.vnsvault.vn";}
}
