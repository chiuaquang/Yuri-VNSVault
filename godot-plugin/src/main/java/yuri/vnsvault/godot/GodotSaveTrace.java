package yuri.vnsvault.godot;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import android.os.Bundle;
import yuri.vnsvault.shared.GodotSaveArchive;
/** Native FileAccess tracing uses fixed enums only, never path strings/content. */
final class GodotSaveTrace {
 private static final String NAME="yuri-save-trace-v1.log";
 private static final long LIMIT=128*1024;
 static File file(File files,String id)throws IOException{
  if(!GodotSaveArchive.validId(id))throw new IOException("INVALID_GAME");File base=files.getCanonicalFile(),games=new File(base,"games"),game=new File(games,id),trace=new File(game,NAME);
  if(!games.getCanonicalFile().equals(games)||!game.getCanonicalFile().equals(game)||!trace.getCanonicalFile().equals(trace)||Files.isSymbolicLink(trace.toPath())||!game.isDirectory())throw new IOException("UNSAFE_PATH");return trace;
 }
 static File begin(File files,String id)throws IOException{File trace=file(files,id);try(FileOutputStream out=new FileOutputStream(trace,false)){out.getFD().sync();}return trace;}
 static void counts(File files,String id,Bundle out){
  int user=0,pack=0,other=0,privateOther=0,sharedOther=0,failed=0,ignored=0,unknown=0;
  try{File f=file(files,id);if(!f.isFile()||f.length()>LIMIT)return;try(BufferedReader in=new BufferedReader(new InputStreamReader(Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS),java.nio.charset.StandardCharsets.US_ASCII))){String line;int n=0;while((line=in.readLine())!=null&&n++<4096){if(!line.matches("(?:OPEN|WRITE) (?:USER_URI|RES_URI|ABSOLUTE|RELATIVE|WINDOWS_PATH|OTHER_URI) (?:USERDATA|PACK|PRIVATE_OTHER|SHARED_OTHER|OTHER|UNRESOLVED) (?:SAVE|HIDDEN|CACHE|SENSITIVE|OTHER) [01]"))continue;String[] p=line.split(" ");if("0".equals(p[4])){failed++;continue;}if(!"WRITE".equals(p[0]))continue;if("USERDATA".equals(p[2]))user++;else if("PACK".equals(p[2]))pack++;else if("PRIVATE_OTHER".equals(p[2]))privateOther++;else if("SHARED_OTHER".equals(p[2]))sharedOther++;else other++;if("HIDDEN".equals(p[3])||"CACHE".equals(p[3])||"SENSITIVE".equals(p[3]))ignored++;else if("OTHER".equals(p[3]))unknown++;}}out.putInt("write_user",user);out.putInt("write_pack",pack);out.putInt("write_other",other);out.putInt("write_private_other",privateOther);out.putInt("write_shared_other",sharedOther);out.putInt("write_failed",failed);out.putInt("write_ignored",ignored);out.putInt("write_unknown",unknown);
  }catch(IOException|RuntimeException ignoredError){}
 }
 static String summary(File files,String id){Bundle b=new Bundle();counts(files,id,b);if(!b.containsKey("write_user"))return "";return "\nGodot save trace (sampled): USERDATA="+b.getInt("write_user")+" PACK="+b.getInt("write_pack")+" PRIVATE_OTHER="+b.getInt("write_private_other")+" SHARED_OTHER="+b.getInt("write_shared_other")+" OTHER="+b.getInt("write_other")+" FAILED="+b.getInt("write_failed")+" EXCLUDED="+b.getInt("write_ignored")+" UNKNOWN="+b.getInt("write_unknown");}
 private GodotSaveTrace(){}
}
