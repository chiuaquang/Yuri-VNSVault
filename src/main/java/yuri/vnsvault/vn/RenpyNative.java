package yuri.vnsvault.vn;
import android.app.Activity;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import java.io.*;
/** The native companion uses a process/package separate from mkxp/ONS SDL2. */
final class RenpyNative {
 static final String PACKAGE="yuri.vnsvault.renpy", PERMISSION="yuri.vnsvault.permission.RENPY_BRIDGE";
 static final String DOWNLOAD="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest";
 static boolean installed(Context c){try{return c.getPackageManager().getApplicationInfo(PACKAGE,0).enabled&&c.getPackageManager().checkSignatures(c.getPackageName(),PACKAGE)==PackageManager.SIGNATURE_MATCH;}catch(Exception e){return false;}}
 static boolean shared(File f){try{String p=f.getCanonicalPath();return (p.startsWith("/storage/")||p.startsWith("/mnt/media_rw/")||p.startsWith("/sdcard/"))&&!p.contains("/Android/data/")&&!p.contains("/Android/obb/");}catch(IOException e){return false;}}
 static void launch(Activity c,Game g){
  Intent i=new Intent().setClassName(PACKAGE,PACKAGE+".LaunchActivity").putExtra("GAME_PATH",g.path).putExtra("GAME_NAME",g.title);
  if(c.getSharedPreferences("translation",0).getBoolean(g.id,false)&&AssistConfig.dictionaryFile(c,g).isFile())i.putExtra("DICTIONARY_URI","content://yuri.vnsvault.renpy.dictionary/"+g.id);
  c.startActivity(i);
 }
 static void download(Activity c){c.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(DOWNLOAD)));}
 /** Copy a private managed game into the shared Games folder only after the owner's explicit selection. */
 static void copyTree(File root,File dir,File dest,int depth)throws IOException{
  ImportProgress.check();if(depth>60)throw new IOException("Thư mục quá sâu");
  File canonical=dir.getCanonicalFile();if(!canonical.equals(root)&&!canonical.getPath().startsWith(root.getPath()+File.separator))throw new IOException("Liên kết tệp nằm ngoài game");
  if(canonical.isDirectory()){if(!dest.mkdirs()&&!dest.isDirectory())throw new IOException("Không tạo được thư mục");File[] a=canonical.listFiles();if(a==null)throw new IOException("Không đọc được thư mục game");for(File f:a)copyTree(root,f,new File(dest,f.getName()),depth+1);}
  else if(canonical.isFile()){ImportProgress.file(canonical.getName());try(InputStream in=new FileInputStream(canonical);OutputStream out=new FileOutputStream(dest)){FilesUtil.copy(in,out);}}
 }
}
