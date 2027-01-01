package yuri.vnsvault.vn;

import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Extraction in a private-to-Yuri hidden staging directory on the same
 * storage volume, then publish a complete game by safe no-replace rename. */
final class BackgroundGameImport {
 interface Commit {void begin()throws IOException;}
 static final String PREFIX=".yuri-import-stage-", MARKER=".yuri-import-incomplete";
 private BackgroundGameImport(){}
 static File root(){return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"Yuri VNSVault");}
 static boolean access(Context c){return android.os.Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager():c.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
 private static SharedPreferences journal(Context c){return c.getSharedPreferences("game_import_stage",0);}
 private static void deleteOwned(File f){if(f==null)return;try{if(!Files.isSymbolicLink(f.toPath())&&f.isDirectory()){File[] children=f.listFiles();if(children!=null)for(File child:children)deleteOwned(child);}f.delete();}catch(SecurityException ignored){}}
 static void clearInterrupted(Context c,File base){
  SharedPreferences p=journal(c);String saved=p.getString("stage",""),token=p.getString("token","");
  if(!saved.isEmpty()&&!token.isEmpty())try{
   File f=new File(saved);
   if(!Files.isSymbolicLink(f.toPath())&&base.getCanonicalFile().equals(f.getCanonicalFile().getParentFile())&&f.getName().startsWith(PREFIX)){
    File marker=new File(f,MARKER);
    if(!Files.isSymbolicLink(marker.toPath())&&marker.isFile()&&marker.length()<128&&token.equals(new String(Files.readAllBytes(marker.toPath()),java.nio.charset.StandardCharsets.UTF_8)))deleteOwned(f);
   }
  }catch(Exception ignored){}
  p.edit().remove("stage").remove("token").commit();
 }
 static ArrayList<Game> linkEmbedded(File source,String targetEngine,ImportProgress progress,Commit commit)throws Exception{
  if(source==null)throw new IOException("Hãy chọn tệp EXE gốc đã tải trong Bộ nhớ trong hoặc thẻ SD (không chọn từ đám mây). Yuri không tự sao chép hoặc giải nén EXE.");
  progress.phase("Đang kiểm tra EXE Godot gốc • không sao chép");
  Game game=Game.detectEmbedded(source);
  if(!targetEngine.isEmpty()&&!targetEngine.equals(game.engine))throw new IOException("Chọn đúng một game có cùng phiên bản Godot");
  ImportProgress.check();commit.begin();progress.phase("Đã liên kết EXE gốc");
  return new ArrayList<>(Collections.singletonList(game));
 }
 static ArrayList<Game> extract(Context c,Uri uri,boolean folder,char[] password,String targetEngine,ImportProgress progress,Commit commit)throws Exception{
  if(!access(c))throw new IOException("Chưa cấp quyền lưu game vào "+root());
  if(!folder&&FilesUtil.name(c,uri).toLowerCase(Locale.ROOT).endsWith(".exe"))
   return linkEmbedded(DirectFolder.resolveFile(c,uri),targetEngine,progress,commit);
  File base=root().getCanonicalFile();GameFolders.prepare(base);clearInterrupted(c,base);
  if(folder){File source=DirectFolder.resolve(c,uri);if(source!=null){String from=source.getCanonicalPath(),to=base.getCanonicalPath();if(to.equals(from)||to.startsWith(from+File.separator))throw new IOException("Thư mục đã chọn chứa thư mục đích. Hãy liên kết hoặc quét trực tiếp thay vì sao chép.");}}
  String name=ImportNames.base(folder?DocumentsContract.getTreeDocumentId(uri):FilesUtil.name(c,uri),!folder);
  File stage=Files.createTempDirectory(base.toPath(),PREFIX).toFile(),dest=null,visible=null;
  String token=UUID.randomUUID().toString();
  try{
   Files.write(new File(stage,MARKER).toPath(),token.getBytes(java.nio.charset.StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW);
   if(!journal(c).edit().putString("stage",stage.getAbsolutePath()).putString("token",token).commit())throw new IOException("Không lưu được trạng thái giải nén");
   dest=ImportNames.reserve(stage,name);
   progress.phase(folder?"Đang sao chép • không sửa game gốc":"Đang giải nén tệp • ASAR được giữ nguyên, không chạy ứng dụng gốc");
   File web=null;if(folder)FilesUtil.folder(c,uri,dest);else web=FilesUtil.extractArchive(c,uri,dest,password);
   ImportProgress.check();progress.phase("Đang nhận diện engine");
   ArrayList<Game> found=new ArrayList<>();if(web!=null){Game game=Game.detect(web);if(game!=null){game.title=name;found.add(game);}}else Game.scan(dest,found,0);if(found.isEmpty())CabGameImport.expandImported(c,dest,found);
   if(found.isEmpty())throw new IOException("Không tìm thấy game hợp lệ. Chỉ hỗ trợ PCK Godot nhúng hoặc bộ cài RPG Maker dạng CAB tự giải nén; không chạy EXE Windows.");
   if(!targetEngine.isEmpty()&&(found.size()!=1||!targetEngine.equals(found.get(0).engine)))throw new IOException("Chọn đúng một game có cùng engine");
   if(found.size()==1&&found.get(0).root().equals(dest))found.get(0).title=name;
   for(Game g:found){ImportProgress.check();g.linked=true;Game.inferMetadata(g);Game.refreshCover(g,new File(c.getFilesDir(),"covers"));}
   // The stage remains hidden and marked during every expensive operation.
   // Final marker prevents scanners detecting a half-published game if the
   // process dies mid-finalization. Do not inspect arbitrary existing games.
   File marker=new File(dest,MARKER);if(!marker.createNewFile())throw new IOException("Không tạo được dấu tệp tạm");
   String finalName=publishedName(found.size()==1?found.get(0).title:name);
   File old=dest.getCanonicalFile();
   ArrayList<String> relative=new ArrayList<>(),coverRelative=new ArrayList<>();
   for(Game g:found){
    File gRoot=g.root().getCanonicalFile();
    if(!gRoot.equals(old)&&!gRoot.getPath().startsWith(old.getPath()+File.separator))throw new IOException("Đường dẫn game không hợp lệ");
    relative.add(old.toPath().relativize(gRoot.toPath()).toString());
    File cover=g.cover.isEmpty()?null:new File(g.cover).getCanonicalFile();coverRelative.add(cover!=null&&cover.getPath().startsWith(old.getPath()+File.separator)?old.toPath().relativize(cover.toPath()).toString():null);
   }
   ImportProgress.check();commit.begin();progress.phase("Đang hoàn tất game");
   visible=publish(dest,base,finalName);
   for(int i=0;i<found.size();i++){
    Game g=found.get(i);g.path=new File(visible,relative.get(i)).getAbsolutePath();if(coverRelative.get(i)!=null)g.cover=new File(visible,coverRelative.get(i)).getAbsolutePath();
   }
   if(!new File(visible,MARKER).delete())throw new IOException("Không thể hoàn tất thư mục game; bản sao tạm được giữ ngoài thư viện");
   return found;
  }finally{
   // Delete only the stage allocated by this task. If publication unexpectedly
   // fails after moving, retain its marker instead of touching a user game.
   deleteOwned(stage);journal(c).edit().remove("stage").remove("token").commit();
  }
 }
 private static String publishedName(String value){
  String name=FilesUtil.clean(value==null?"Game":value).replaceAll("[\\p{Cntrl}]","_").replaceFirst("[. ]+$","");
  if(name.trim().isEmpty())name="Game";
  while(name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>230)name=name.substring(0,name.offsetByCodePoints(name.length(),-1));
  return name;
 }
 static File publish(File stage,File base,String name)throws IOException{
  File source=stage.getCanonicalFile(),root=base.getCanonicalFile();
  if(Files.isSymbolicLink(stage.toPath())||!source.isDirectory()||source.getParentFile()==null||!source.getParentFile().getName().startsWith(PREFIX)||!root.equals(source.getParentFile().getParentFile()))throw new IOException("Thư mục nhập không an toàn");
  if(name==null||!name.equals(publishedName(name)))throw new IOException("Tên thư mục không an toàn");
  for(int i=1;i<=10000;i++){
   File candidate=new File(root,i==1?name:name+" ("+i+")");if(Files.exists(candidate.toPath(),LinkOption.NOFOLLOW_LINKS))continue;
   try{return Files.move(source.toPath(),candidate.toPath()).toFile();}catch(FileAlreadyExistsException ignored){}
  }
  throw new IOException("Quá nhiều thư mục trùng tên");
 }
}
