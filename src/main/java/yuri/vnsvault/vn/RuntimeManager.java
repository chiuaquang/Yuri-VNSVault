package yuri.vnsvault.vn;
import android.content.Context;import java.io.*;import java.net.*;import java.util.*;
final class RuntimeManager {
 static File base(Context c){return new File(c.getFilesDir(),"runtimes");}static File easy(Context c){return new File(base(c),"easyrpg");}static File ren(Context c){return new File(base(c),"renpy-8.5.2");}
 static boolean ready(Context c,String e){if(Game.GODOT3.equals(e)||Game.GODOT.equals(e)||Game.GODOT47.equals(e))return GodotNative.installed(c,e);if(Game.WOLF.equals(e))return android.os.Build.VERSION.SDK_INT>=30&&new File(c.getApplicationInfo().nativeLibraryDir,"libwolf_android.so").isFile();if(e.equals("Ren'Py"))return RenpyNative.installed(c);if(e.equals("RPG Maker 2000/2003"))return EasyRpgNative.installed(c)||validEasy(easy(c));if(Game.rgss(e))return new File(c.getApplicationInfo().nativeLibraryDir,"libmkxp-z.so").isFile();return true;}
 private static String lastEasyKey="";private static boolean lastEasyValid;
 static synchronized boolean validEasy(File dir){
  File js=new File(dir,"index.js"),wasm=new File(dir,"index.wasm");
  String key=dir.getAbsolutePath()+":"+js.length()+":"+js.lastModified()+":"+wasm.length()+":"+wasm.lastModified();
  if(lastEasyKey.equals(key))return lastEasyValid;lastEasyKey=key;lastEasyValid=false;
  if(js.length()<=1000||wasm.length()<=1024)return false;
  try(DataInputStream in=new DataInputStream(new FileInputStream(wasm));InputStream code=new FileInputStream(js)){
   byte[] prefix=new byte[8];in.readFully(prefix);if(!Arrays.equals(prefix,new byte[]{0,97,115,109,1,0,0,0}))return false;
   byte[] b=new byte[(int)Math.min(js.length(),65536L)];int pos=0,n;while(pos<b.length&&(n=code.read(b,pos,b.length-pos))>0)pos+=n;
   String text=new String(b,0,pos,java.nio.charset.StandardCharsets.UTF_8).trim();if(text.startsWith("<")||!text.contains("createEasyRpgPlayer"))return false;
   lastEasyValid=true;return true;
  }catch(IOException|SecurityException e){return false;}
 }
 static void download(String url,File f)throws Exception{f.getParentFile().mkdirs();HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();h.setConnectTimeout(20000);h.setReadTimeout(60000);h.setInstanceFollowRedirects(true);if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());try(InputStream i=h.getInputStream();OutputStream o=new FileOutputStream(f)){FilesUtil.copy(i,o);}finally{h.disconnect();}}
 static synchronized void install(Context c,String e)throws Exception {File stage=new File(base(c),"staging-"+UUID.randomUUID());stage.mkdirs();try{File target;if(e.equals("RPG Maker 2000/2003")){target=easy(c);download("https://easyrpg.org/play/index.js",new File(stage,"index.js"));download("https://easyrpg.org/play/index.wasm",new File(stage,"index.wasm"));if(!validEasy(stage))throw new IOException("Runtime EasyRPG không hợp lệ (JS/WASM). Hãy thử tải lại.");}else if(e.equals("Ren'Py"))throw new IOException("Cài Yuri Ren’Py Plugin trên Releases, không tải WebAssembly.");else throw new IOException("Runtime chưa hỗ trợ"); File previous=new File(base(c),"previous-"+UUID.randomUUID());boolean hasOld=target.exists();if(hasOld&&!target.renameTo(previous))throw new IOException("Không thể cập nhật runtime");
 if(!stage.renameTo(target)){if(hasOld&&!previous.renameTo(target))throw new IOException("Không thể lưu runtime mới; runtime cũ được giữ tại thư mục trước đó");throw new IOException("Không thể lưu runtime");}
 if(hasOld)FilesUtil.remove(previous);}finally{FilesUtil.remove(stage);}}
}
