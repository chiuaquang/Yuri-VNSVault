package android.content;
import java.io.*;import android.content.res.AssetManager;
public class Context {final File data,assets;public Context(File root,File assets){this.data=root;this.assets=assets;root.mkdirs();}public <T> T getSystemService(Class<T> c){throw new UnsupportedOperationException();}public ContentResolver getContentResolver(){throw new UnsupportedOperationException();}public android.content.pm.ApplicationInfo getApplicationInfo(){throw new UnsupportedOperationException();}public Context getApplicationContext(){return this;}public File getFilesDir(){return data;}public File getCacheDir(){File f=new File(data,"cache");f.mkdirs();return f;}public AssetManager getAssets(){return new AssetManager(assets);}public SharedPreferences getSharedPreferences(String n,int m){return new SharedPreferences();} public android.content.pm.PackageManager getPackageManager(){return null;}
 public String getPackageName(){return "yuri.vnsvault.vn";}
}
