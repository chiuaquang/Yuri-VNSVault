package yuri.vnsvault.godot47;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

/** Per-game bounded diagnostics. No game files, raw messages, stdout, URLs or paths are read. */
final class LaunchHistory {
 static final int MAX=64*1024;
 static final String CURRENT="current.txt",PREVIOUS="previous.txt";
 final File dir;
 private final int pid,api;
 private final long start;
 private final boolean direct;
 interface ExitLookup {Exit lookup(int pid,long start);}
 static final class Exit {
  final boolean running;
  final String label;
  final int reason,status;
  final long timestamp;
  Exit(boolean running,String label,int reason,int status,long timestamp){this.running=running;this.label=label;this.reason=reason;this.status=status;this.timestamp=timestamp;}
  static Exit running(){return new Exit(true,"",0,0,0);}
  static Exit unknown(){return new Exit(false,"",0,0,0);}
 }
 private static final Set<String> STAGES=new HashSet<>(Arrays.asList(
  "SESSION_CREATED","ACTIVITY","SPINE43_BUILD","NETWORK_PERMISSION_ENABLED","VALIDATE_CACHE","CACHE_READY","VALIDATE_DIRECT","DIRECT_PLAN_READY","DIRECT_SOURCE_OPEN","DIRECT_DESCRIPTOR_READY","DIRECT_PACK_VALIDATED","DIRECT_PROXY_OPEN","DIRECT_PROXY_READY",
  "WINDOW_CREATED","WINDOW_ATTACH","WINDOW_NO_INSETS","WINDOW_READY","SET_ENVIRONMENT","CREATE_ENGINE","NATIVE_SETUP","RENDER_VIEW","RENDER_READY",
  "START","RESUME","PAUSE","STOP","CONFIGURATION","ACTIVITY_RESULT","PERMISSION_RESULT","ENGINE_SETUP_COMPLETED","MAIN_LOOP_STARTED",
  "ENGINE_REQUESTED_EXIT","ENGINE_REQUESTED_RESTART","USER_EXIT_REQUESTED","DESTROY","PROCESS_EXIT_REQUESTED"));
 private static final Set<String> TYPES=new HashSet<>(Arrays.asList("IOException","InterruptedIOException","EOFException","FileNotFoundException","SecurityException","IllegalArgumentException","IllegalStateException","RuntimeException","UnsupportedOperationException","NullPointerException","UnsatisfiedLinkError","NoClassDefFoundError","LinkageError","OutOfMemoryError","Exception","Other"));
 private static final Pattern STAGE_LINE=Pattern.compile("[0-9]{1,12}ms [A-Z_]{1,40}");
 private static final Pattern EXIT_LINE=Pattern.compile("ANDROID_EXIT [A-Z_]{1,40} reason=[0-9]{1,10} status=-?[0-9]{1,10} timestamp=[0-9]{1,16}");
 private LaunchHistory(File dir,int pid,long start,int api,boolean direct){this.dir=dir;this.pid=pid;this.start=start;this.api=api;this.direct=direct;}
 static LaunchHistory begin(File root,String id,int pid,long start,int api,boolean direct,ExitLookup lookup)throws IOException{
  if(pid<=0||start<=0||api<=0||api>999)throw new IOException("INVALID_LOG_METADATA");
  File dir=directory(root,id,true);LaunchHistory h=new LaunchHistory(dir,pid,start,api,direct);
  List<String> old=read(file(dir,CURRENT));
  if(!old.isEmpty()){
   List<String> snapshot=withNativeAndExit(dir,old,lookup);
   writeFile(file(dir,PREVIOUS),snapshot);
  }
  File nativeLog=NativePackLog.file(dir);
  if(nativeLog.exists()&&!nativeLog.delete())throw new IOException("NATIVE_LOG_RESET_FAILED");
  h.write(Collections.singletonList("0ms SESSION_CREATED"));
  return h;
 }
 void write(List<String> events)throws IOException{
  ArrayList<String> lines=new ArrayList<>();lines.add("RUNTIME 4.7.2");lines.add("API "+api);lines.add("PID "+pid);
  lines.add("START_EPOCH_MS "+start);lines.add("MODE "+(direct?"DIRECT_EXE":"PCK"));lines.addAll(events);
  writeFile(file(dir,CURRENT),clean(lines));
 }
 static String snapshot(File root,String id,ExitLookup lookup)throws IOException{
  File dir=directory(root,id,false);if(!dir.isDirectory())return "NO_PREVIOUS_LOG\n";
  List<String> current=read(file(dir,CURRENT)),previous=read(file(dir,PREVIOUS));
  if(current.isEmpty())return previous.isEmpty()?"NO_PREVIOUS_LOG\n":text(previous);
  Exit state=exit(current,lookup);
  if(state.running&&!previous.isEmpty())return text(previous);
  return text(withNativeAndExit(dir,current,lookup));
 }
 private static List<String> withNativeAndExit(File dir,List<String> lines,ExitLookup lookup){
  ArrayList<String> result=new ArrayList<>(lines);
  Exit e=exit(lines,lookup);
  if(e.running)result.add("SESSION_RUNNING");
  else if(e.timestamp>0&&e.label.matches("[A-Z_]{1,40}")&&e.reason>=0){
   // Android reports killProcess as SIGNALED(9). Only attribute normal own cleanup
   // if the recorded session intentionally requested exit and reached process cleanup.
   boolean requested=lines.stream().anyMatch(x->x.endsWith(" USER_EXIT_REQUESTED")||x.endsWith(" ENGINE_REQUESTED_EXIT")||x.endsWith(" ENGINE_REQUESTED_RESTART"));
   boolean cleanup=lines.stream().anyMatch(x->x.endsWith(" PROCESS_EXIT_REQUESTED"));
   boolean error=lines.stream().anyMatch(x->x.contains(" ERROR ")||x.contains(" DESTROY_FAILURE "));
   String label="SIGNALED".equals(e.label)&&e.reason==2&&e.status==9&&requested&&cleanup&&!error?"SELF_CLEANUP":e.label;
   result.add("ANDROID_EXIT "+label+" reason="+e.reason+" status="+e.status+" timestamp="+e.timestamp);
  }
  else if(lines.stream().anyMatch(x->x.endsWith(" USER_EXIT_REQUESTED")||x.endsWith(" ENGINE_REQUESTED_EXIT")||x.endsWith(" ENGINE_REQUESTED_RESTART")))
   result.add("SESSION_EXIT_REQUESTED");
  else result.add("SESSION_INCOMPLETE");
  for(String line:NativePackLog.read(dir).split("\\r?\\n")){
   String safe=NativePackLog.safeHistoryLine(line);if(safe!=null)result.add(safe);
  }
  return clean(result);
 }
 private static Exit exit(List<String> lines,ExitLookup lookup){
  try{
   int pid=0;long start=0;
   for(String line:lines){if(line.startsWith("PID "))pid=Integer.parseInt(line.substring(4));else if(line.startsWith("START_EPOCH_MS "))start=Long.parseLong(line.substring(15));}
   if(pid<=0||start<=0||lookup==null)return Exit.unknown();
   Exit result=lookup.lookup(pid,start);
   return result==null?Exit.unknown():result;
  }catch(RuntimeException e){return Exit.unknown();}
 }
 private static String safe(String line){
  if(line==null||line.length()>200)return null;
  if(line.equals("RUNTIME 4.7.2")||line.matches("API [0-9]{1,3}")||line.matches("PID [0-9]{1,10}")||line.matches("START_EPOCH_MS [0-9]{1,16}")||line.equals("MODE DIRECT_EXE")||line.equals("MODE PCK")
    ||line.equals("SESSION_RUNNING")||line.equals("SESSION_INCOMPLETE")||line.equals("SESSION_EXIT_REQUESTED")||EXIT_LINE.matcher(line).matches())return line;
  if(STAGE_LINE.matcher(line).matches()){
   String stage=line.substring(line.indexOf("ms ")+3);
   if(STAGES.contains(stage))return line;
  }
  if(line.matches("[0-9]{1,12}ms CACHE_PACKS [0-9]{1,4}"))return line;
  if(line.matches("[0-9]{1,12}ms DESTROY_FAILURE [A-Za-z0-9_$]{1,80}")){
   String[] p=line.split(" ");return p[0]+" DESTROY_FAILURE "+(TYPES.contains(p[2])?p[2]:"Other");
  }
  if(line.matches("[0-9]{1,12}ms ERROR [A-Z_]{1,40} [A-Za-z0-9_$]{1,80}(?: .*)?")){
   String[] p=line.split(" ",5);
   if(STAGES.contains(p[2]))return p[0]+" ERROR "+p[2]+" "+(TYPES.contains(p[3])?p[3]:"Other")+" -";
  }
  return NativePackLog.safeHistoryLine(line);
 }
 private static List<String> clean(List<String> input){
  ArrayList<String> out=new ArrayList<>(),nativeLines=new ArrayList<>();int bytes=0;HashSet<String> header=new HashSet<>();
  for(String line:input){
   String nativeLine=NativePackLog.safeHistoryLine(line);
   if(nativeLine!=null){nativeLines.add(nativeLine);continue;}
   String safe=safe(line);if(safe==null)continue;
   String key=safe.split(" ",2)[0];
   if(Arrays.asList("RUNTIME","API","PID","START_EPOCH_MS","MODE").contains(key)&&!header.add(key))continue;
   int n=safe.getBytes(StandardCharsets.UTF_8).length+1;if(n>MAX-bytes)break;out.add(safe);bytes+=n;
  }
  // Compact old persisted snapshots as well as new raw logs.
  for(String line:NativePackLog.compact(nativeLines)){
   int n=line.getBytes(StandardCharsets.UTF_8).length+1;if(n>MAX-bytes)break;out.add(line);bytes+=n;
  }
  return out;
 }
 private static String text(List<String> lines){return String.join("\n",clean(lines))+"\n";}
 private static List<String> read(File f)throws IOException{
  if(!f.isFile())return Collections.emptyList();
  try(InputStream in=new FileInputStream(f)){
   ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int total=0,n;
   while((n=in.read(buf))!=-1){if(n>MAX-total)return Collections.emptyList();out.write(buf,0,n);total+=n;}
   return clean(Arrays.asList(new String(out.toByteArray(),StandardCharsets.UTF_8).split("\\r?\\n")));
  }
 }
 private static void writeFile(File dst,List<String> lines)throws IOException{
  File tmp=file(dst.getParentFile(),"log-"+UUID.randomUUID()+".tmp");
  try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(text(lines).getBytes(StandardCharsets.UTF_8));out.getFD().sync();}
   Files.move(tmp.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{if(tmp.exists())tmp.delete();}
 }
 private static File directory(File root,String id,boolean create)throws IOException{
  if(!DirectLaunchInput.validId(id))throw new IOException("INVALID_LOG_ID");
  File games=file(root.getCanonicalFile(),"games"),game=file(games,id),dir=file(game,"diagnostics");
  if(create&&!dir.isDirectory()&&!dir.mkdirs())throw new IOException("LOG_DIR_UNAVAILABLE");
  return dir;
 }
 private static File file(File parent,String name)throws IOException{
  File root=parent.getCanonicalFile(),f=new File(root,name);
  if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("UNSAFE_LOG_PATH");
  return f;
 }
}
