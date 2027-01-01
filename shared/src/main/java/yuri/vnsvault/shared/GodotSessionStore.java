package yuri.vnsvault.shared;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.regex.Pattern;

/** Private, per-game, process-death-safe diagnostics. No paths, game text,
 * raw exception messages, stdout/stderr, tokens or save bytes in reports. */
public final class GodotSessionStore {
 public static final int MAX_REPORT=64*1024;
 private static final int MAX_STATE=32*1024,MAX_LINES=64,MAX_NATIVE=96*1024;
 private static final String MAGIC="YURI_GODOT_SESSION_1";
 private static final String STAGES="ACTIVITY|VALIDATE_CACHE|CACHE_READY|WINDOW_CREATED|WINDOW_ATTACH|WINDOW_NO_INSETS|WINDOW_READY|SET_ENVIRONMENT|CREATE_ENGINE|NATIVE_SETUP|RENDER_VIEW|RENDER_READY|FRAGMENT_CREATED|FRAGMENT_ATTACHED|START|RESUME|PAUSE|STOP|CONFIGURATION|ACTIVITY_RESULT|PERMISSION_RESULT|ENGINE_SETUP_COMPLETED|MAIN_LOOP_STARTED|USER_REQUESTED_EXIT|ENGINE_REQUESTED_EXIT|ENGINE_REQUESTED_RESTART|DESTROY_BEGIN|ACTIVITY_DESTROYED|HOST_TERMINATE_REQUEST";
 private static final Pattern CODE=Pattern.compile("(?:("+STAGES+")|CACHE_PACKS [0-9]{1,7}|DESTROY_FAILURE [A-Za-z0-9_$]{1,64}|ERROR (?:"+STAGES+") [A-Za-z0-9_$]{1,64} (?:NO_ENGINE_FRAME|(?:yuri\\.vnsvault\\.godot(?:3)?\\.|org\\.godotengine\\.godot\\.|android\\.|androidx\\.)[A-Za-z0-9_.$<>]{1,225}:[0-9]{1,10}))");
 private static final Pattern NATIVE=Pattern.compile(
  "(?:PACK_(?:EXISTS|MOUNT) [A-Za-z0-9._-]{1,80} (?:absolute|relative|resource|userdata|uid) [01] -?[0-9]{1,10}"+
  "|PACK_DIRECTORY [01]|PORTABLE_FALLBACK_COUNT [0-9]{1,10}"+
  "|PACK_SHORT_READ [A-Za-z0-9._-]{1,80} [0-9]{1,20} [0-9]{1,20}"+
  "|RESOURCE_(?:FAILED|MISSING|THREAD_REQUEST_FAILED|DECOMP_FALLBACK|PC_PORTABLE_FALLBACK|PC_PORTABLE_REJECTED) [A-Za-z0-9._-]{1,12} [0-9a-f]{16} -?[0-9]{1,10})");
 private static final Set<String> RESOURCE_TYPES=new HashSet<>(Arrays.asList("ctex","stex","res","tres","scn","tscn","png","jpg","jpeg","webp","ogg","wav","mp3","gd","gdc","import","remap","resource"));
 public static boolean validId(String id){try{return id!=null&&UUID.fromString(id).toString().equals(id);}catch(IllegalArgumentException e){return false;}}
 private static File below(File parent,String name)throws IOException{
  File f=new File(parent,name);
  if(!f.getCanonicalFile().equals(f)||!parent.equals(f.getParentFile())||Files.isSymbolicLink(f.toPath()))throw new IOException("UNSAFE_DIAGNOSTIC_FILE");
  return f;
 }
 private static File directory(File files,String id,boolean create)throws IOException{
  if(!validId(id))throw new IOException("INVALID_GAME_ID");
  File root=below(files.getCanonicalFile(),"godot-diagnostics");
  if(create&&!root.isDirectory()&&!root.mkdirs())throw new IOException("DIAGNOSTIC_DIRECTORY");
  File game=below(root,id);
  if(create&&!game.isDirectory()&&!game.mkdir())throw new IOException("DIAGNOSTIC_DIRECTORY");
  return game;
 }
 private static byte[] bounded(File file,int limit)throws IOException{
  if(!file.isFile()||Files.isSymbolicLink(file.toPath())||!file.getCanonicalFile().equals(file)||file.length()>limit)return null;
  try(InputStream in=new FileInputStream(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(n>limit-out.size())return null;out.write(b,0,n);}return out.toByteArray();
  }
 }
 private static String utf8(byte[] b)throws CharacterCodingException{
  return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
 }
 public static final class Record {
  public final int pid,api;public final long start,end;
  private final String token;private final ArrayList<String> lines;
  Record(String token,int pid,int api,long start,long end,ArrayList<String> lines){this.token=token;this.pid=pid;this.api=api;this.start=start;this.end=end;this.lines=lines;}
 }
 private static boolean line(String s){
  int split=s.indexOf("ms ");return split>0&&split<=13&&s.length()<=300&&s.substring(0,split).matches("[0-9]{1,13}")&&CODE.matcher(s.substring(split+3)).matches();
 }
 private static Record read(File file)throws IOException {
  byte[] bytes=bounded(file,MAX_STATE);if(bytes==null)return null;
  try{
   String[] parts=utf8(bytes).split("\\n",-1);
   if(parts.length<7||!MAGIC.equals(parts[0])||!validId(parts[1])||!parts[2].matches("[0-9]{1,10}")||!parts[3].matches("[0-9]{1,4}")||!parts[4].matches("[0-9]{1,16}")||!parts[5].matches("[0-9]{1,16}"))return null;
   int pid=Integer.parseInt(parts[2]),api=Integer.parseInt(parts[3]);long start=Long.parseLong(parts[4]),end=Long.parseLong(parts[5]);
   if(pid<=0||api<=0||start<=0||(end>0&&end<start))return null;
   ArrayList<String> lines=new ArrayList<>();for(int i=6;i<parts.length;i++){if(parts[i].isEmpty())continue;if(!line(parts[i])||lines.size()>=MAX_LINES)return null;lines.add(parts[i]);}
   return new Record(parts[1],pid,api,start,end,lines);
  }catch(CharacterCodingException|RuntimeException ignored){return null;}
 }
 private static void write(File dir,String name,Record value)throws IOException{
  String form=MAGIC+"\n"+value.token+"\n"+value.pid+"\n"+value.api+"\n"+value.start+"\n"+value.end+"\n"+String.join("\n",value.lines)+"\n";
  byte[] bytes=form.getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_STATE)throw new IOException("DIAGNOSTIC_LIMIT");
  File target=below(dir,name),temp=File.createTempFile("session-",".tmp",dir);
  try{
   try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);out.getFD().sync();}
   Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{temp.delete();}
 }
 public static final class Session {
  private final File dir;private final Record record;
  Session(File dir,Record record){this.dir=dir;this.record=record;}
  public File nativeFile()throws IOException{return below(dir,"native-"+record.token+".log");}
  public synchronized void append(long elapsed,String code){
   if(code==null||!CODE.matcher(code).matches())return;
   String s=Math.max(0,Math.min(9999999999999L,elapsed))+"ms "+code;
   if(!line(s))return;
   try{
    Record current=read(below(dir,"current.log"));if(current==null||!record.token.equals(current.token))return;
    if(record.lines.size()>=MAX_LINES)record.lines.remove(0);record.lines.add(s);write(dir,"current.log",record);
   }catch(IOException|RuntimeException ignored){/* Diagnostics must never stop gameplay. */}
  }
 }
 /** Rotate only the exact game's previous record. A crash during rotation
  * leaves either the old current or an intact previous record readable. */
 public static Session begin(File files,String id,int pid,int api,long started)throws IOException{
  if(pid<=0||api<=0||started<=0)throw new IOException("INVALID_SESSION");
  File dir=directory(files,id,true);Record old=read(below(dir,"current.log")),previous=read(below(dir,"previous.log"));
  if(old!=null){
   long cutoff=Math.max(old.start,started);
   write(dir,"previous.log",new Record(old.token,old.pid,old.api,old.start,cutoff,new ArrayList<>(old.lines)));
  }
  Record r=new Record(UUID.randomUUID().toString(),pid,api,started,0,new ArrayList<>());
  write(dir,"current.log",r);
  if(old!=null&&previous!=null&&!previous.token.equals(old.token))below(dir,"native-"+previous.token+".log").delete();
  File[] temps=dir.listFiles((d,name)->name.matches("session-[A-Za-z0-9_-]{1,80}\\.tmp"));if(temps!=null)for(File temp:temps)if(!Files.isSymbolicLink(temp.toPath()))temp.delete();
  return new Session(dir,r);
 }
 /** Obtain the last completed/terminated session. If the current session
  * is still running and a previous record exists, prefer that previous one. */
 public static Record last(File files,String id,IntPredicate running)throws IOException{
  File dir=directory(files,id,false);if(!dir.isDirectory())return null;
  Record current=read(below(dir,"current.log")),previous=read(below(dir,"previous.log"));
  if(current==null)return previous;
  if(previous!=null&&running!=null&&running.test(current.pid))return previous;
  return current;
 }
 public static String nativeText(File file){
  try{
   if(file==null||!file.exists())return "";
   byte[] bytes=bounded(file,MAX_NATIVE);if(bytes==null)return "\nPACK_LOG_LIMIT";
   StringBuilder out=new StringBuilder();int accepted=0;
   for(String row:utf8(bytes).split("\\r?\\n")){
    if(accepted>=512)break;if(row.length()>160||!NATIVE.matcher(row).matches())continue;
    String[] words=row.split(" ");
    if(words.length>1&&(words[0].equals("PACK_EXISTS")||words[0].equals("PACK_MOUNT")||words[0].equals("PACK_SHORT_READ")))words[1]="pack";
    if(words.length>1&&words[0].startsWith("RESOURCE_")&&!RESOURCE_TYPES.contains(words[1]))words[1]="resource";
    String safe=String.join(" ",words);if(out.length()+safe.length()+1>48*1024){out.append("\nPACK_LOG_LIMIT");break;}
    out.append('\n').append(safe);accepted++;
   }
   return accepted==0?"":"\n--- Godot native pack/resource diagnostics ---"+out;
  }catch(IOException|RuntimeException ignored){return "\nPACK_LOG_UNAVAILABLE";}
 }
 /** Bounded UTF-8 text; only an independently matched Android exit reason
  * and native whitelist may accompany own validated checkpoint lines. */
 public static byte[] report(File files,String id,Record record,String version,String exit)throws IOException{
  if(record==null||!Arrays.asList("4.6.3","3.6.3").contains(version))return null;
  String header="Yuri Godot "+version+" Beta · Android API "+record.api;
  StringBuilder out=new StringBuilder(header);int bytes=header.getBytes(StandardCharsets.UTF_8).length;
  String safeExit=exit!=null&&exit.matches("EXIT (?:UNKNOWN|[A-Z_]{1,40} status=-?[0-9]{1,10} timestamp=[0-9]{1,16})")?exit:"EXIT UNKNOWN";
  for(String row:record.lines){if(!line(row))continue;int n=1+row.getBytes(StandardCharsets.UTF_8).length;if(bytes+n>MAX_REPORT-128)break;out.append('\n').append(row);bytes+=n;}
  out.append('\n').append(safeExit);bytes+=1+safeExit.getBytes(StandardCharsets.UTF_8).length;
  for(String row:nativeText(below(directory(files,id,false),"native-"+record.token+".log")).split("\\n")){
   if(row.isEmpty())continue;int n=1+row.getBytes(StandardCharsets.UTF_8).length;if(bytes+n>MAX_REPORT){if(bytes+15<=MAX_REPORT)out.append("\nPACK_LOG_LIMIT");break;}
   out.append('\n').append(row);bytes+=n;
  }
  return out.toString().getBytes(StandardCharsets.UTF_8);
 }
 private GodotSessionStore(){}
}
