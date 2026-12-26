package yuri.vnsvault.shared;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
/** User-visible copies; app-private dictionaries remain the authoritative fallback. */
public final class TranslationStorage {
 private TranslationStorage(){}
 private static String code(String s){if(s==null||!s.matches("[A-Za-z]{2,8}(?:-[A-Za-z]{2,8})?"))throw new IllegalArgumentException("Invalid language");return s;}
 private static String filename(String from,String to){return "yuri-"+code(from)+"-"+code(to)+".json";}
 private static File beneath(File root,File f)throws IOException{File canonical=root.getCanonicalFile(),x=f.getCanonicalFile();if(!x.getPath().startsWith(canonical.getPath()+File.separator))throw new IOException("Thư mục bản dịch nằm ngoài phạm vi game");return x;}
 public static File renpy(File root,String from,String to)throws IOException{
  File game=beneath(root,new File(root,"game"));if(!game.isDirectory())throw new IOException("Không tìm thấy thư mục game Ren’Py");
  String target=code(to);File dir=beneath(game,new File(game,"tl/"+("vi".equals(target)?"vietnamese":"yuri-"+target.toLowerCase(Locale.ROOT))));
  return beneath(dir,new File(dir,filename(from,to)));
 }
 public static File download(File base,String title,String id,String from,String to)throws IOException{
  if(id==null||!id.matches("[A-Za-z0-9-]{1,56}"))throw new IOException("Game ID không hợp lệ");
  String safe=title==null?"Game":title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("^\\.+","_").trim();
  if(safe.isEmpty())safe="Game";if(safe.length()>80)safe=safe.substring(0,80);
  File root=beneath(base,new File(base,"Yuri VNSVault/Translations")),dir=beneath(root,new File(root,safe+"-"+id.substring(0,Math.min(8,id.length()))));
  return beneath(dir,new File(dir,filename(from,to)));
 }
 public static void write(File dest,String json)throws IOException{
  if(dest==null)throw new IOException("Không có thư mục bản dịch");byte[] bytes=json.getBytes(StandardCharsets.UTF_8);
  if(bytes.length>32L*1024*1024)throw new IOException("Bản dịch quá lớn");
  File parent=dest.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Không tạo được thư mục bản dịch");
  File temp=File.createTempFile(".yuri-",".tmp",parent);
  try{try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);out.getFD().sync();}if(!temp.renameTo(dest))throw new IOException("Không ghi được JSON");}finally{temp.delete();}
 }
}
