package yuri.vnsvault.godot47;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** Copy only bounded, structured native diagnostics; never log an arbitrary path or message. */
final class NativePackLog {
 static final String NAME="godot-pack-events.log";
 private static final long MAX_BYTES=96*1024;
 private static final Pattern LINE=Pattern.compile(
  "(?:PACK_(?:EXISTS|MOUNT) [A-Za-z0-9._-]{1,80} (?:absolute|relative|resource|userdata|uid) [01] -?[0-9]{1,10}"+
  "|PACK_DIRECTORY [01]"+
  "|PORTABLE_FALLBACK_COUNT [0-9]{1,10}"+
  "|DIRECT_FD_(?:READY|FALLBACK)"+
  "|DIRECT_IO(?: [0-9]{1,20}){6}"+
  "|RESOURCE_ERROR_OVERFLOW_COUNT [0-9]{1,20}"+
  "|DECOMP_FALLBACK_COUNT [0-9]{1,10}"+
  "|TEXTURE_DECODE(?: [0-9]{1,20}){3}"+
  "|PACK_SHORT_READ [A-Za-z0-9._-]{1,80} [0-9]{1,20} [0-9]{1,20}"+
  "|RESOURCE_(?:FAILED|MISSING|THREAD_REQUEST_FAILED|DECOMP_FALLBACK|PC_PORTABLE_FALLBACK|PC_PORTABLE_REJECTED) [A-Za-z0-9._-]{1,12} [0-9a-f]{16} -?[0-9]{1,10})");
 static File file(File files)throws IOException{
  File root=files.getCanonicalFile();File f=new File(root,NAME);
  if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("UNSAFE_NATIVE_LOG");
  return f;
 }
 static String read(File files){
  try{
   File f=file(files);
   if(!f.isFile())return "";
   if(f.length()>MAX_BYTES)return "\nPACK_LOG_LIMIT";
   byte[] bytes=new byte[(int)MAX_BYTES+1];int offset=0;
   try(InputStream in=new FileInputStream(f)){
    while(offset<bytes.length){int n=in.read(bytes,offset,bytes.length-offset);if(n<=0)break;offset+=n;}
   }
   if(offset>MAX_BYTES)return "\nPACK_LOG_LIMIT";
   String data=new String(bytes,0,offset,StandardCharsets.UTF_8);
   // Native process might be interrupted mid-write. Do not accept an unterminated numeric line.
   int last=data.lastIndexOf('\n');
   if(last<0)return "";
   List<String> selected=compact(Arrays.asList(data.substring(0,last).split("\\r?\\n")));
   return selected.isEmpty()?"":"\n--- Godot native diagnostics: RESOURCE_MISSING = existence probe; RESOURCE_FAILED = load error ---\n"+String.join("\n",selected);
  }catch(IOException|RuntimeException ignored){return "\nPACK_LOG_UNAVAILABLE";}
 }
 /** Keep essential faults and force summaries; compact legacy v5 read floods. */
 static List<String> compact(List<String> lines){
  ArrayList<String> errors=new ArrayList<>();
  LinkedHashSet<String> resourceSeen=new LinkedHashSet<>(),status=new LinkedHashSet<>(),probes=new LinkedHashSet<>(),variant=new LinkedHashSet<>();
  List<String> direct=new ArrayList<>(),texture=new ArrayList<>(),decompCount=new ArrayList<>(),portableCount=new ArrayList<>(),overflowCount=new ArrayList<>();
  boolean limit=false;
  for(String raw:lines){
   String s=safeHistoryLine(raw);if(s==null)continue;
   if(s.equals("PACK_LOG_LIMIT")){limit=true;continue;}
   if(s.startsWith("RESOURCE_FAILED ")||s.startsWith("RESOURCE_THREAD_REQUEST_FAILED ")||s.startsWith("RESOURCE_PC_PORTABLE_REJECTED ")||s.startsWith("PACK_SHORT_READ ")||s.startsWith("PACK_MOUNT ")){
    // Native distinguishes pack events by original name. Once redacted,
    // preserve their order/count even if the public records look identical.
    boolean pack=s.startsWith("PACK_SHORT_READ ")||s.startsWith("PACK_MOUNT ");
    if(pack||!resourceSeen.contains(s)){
     if(errors.size()<384){errors.add(s);if(!pack)resourceSeen.add(s);}else limit=true;
    }
   }else if(s.startsWith("DIRECT_IO "))direct.add(s);
   else if(s.startsWith("TEXTURE_DECODE "))texture.add(s);
   else if(s.startsWith("DECOMP_FALLBACK_COUNT "))decompCount.add(s);
   else if(s.startsWith("PORTABLE_FALLBACK_COUNT "))portableCount.add(s);
   else if(s.startsWith("RESOURCE_ERROR_OVERFLOW_COUNT "))overflowCount.add(s);
   else if(s.startsWith("RESOURCE_MISSING ")||s.startsWith("PACK_EXISTS ")){
    if(probes.size()<24)probes.add(s);
   }else if(s.startsWith("RESOURCE_DECOMP_FALLBACK ")||s.startsWith("RESOURCE_PC_PORTABLE_FALLBACK ")){
    if(variant.size()<16)variant.add(s);
   }else if(status.size()<16)status.add(s);
  }
  ArrayList<String> out=new ArrayList<>(status);
  // v6 emits no more than 10 direct or 14 texture summaries including lifecycle.
  // For an old v5 flood retain the first and most recent values, not 450 lines.
  samples(out,direct,10,3);samples(out,texture,14,3);
  samples(out,decompCount,10,2);samples(out,portableCount,10,2);
  out.addAll(errors);
  if(limit)out.add("PACK_LOG_LIMIT");
  samples(out,overflowCount,2,1);
  out.addAll(probes);out.addAll(variant);
  return out;
 }
 private static void samples(List<String> out,List<String> values,int expected,int recent){
  if(values.size()<=expected){out.addAll(values);return;}
  out.add(values.get(0));out.addAll(values.subList(values.size()-recent,values.size()));
 }
 static String safeHistoryLine(String line){
  if(line==null||line.length()>160)return null;
  if(line.equals("PACK_LOG_LIMIT")||line.equals("PACK_LOG_UNAVAILABLE"))return line;
  if(!LINE.matcher(line).matches())return null;
  if(line.startsWith("PACK_MOUNT ")||line.startsWith("PACK_EXISTS ")||line.startsWith("PACK_SHORT_READ ")){
   String[] parts=line.split(" ",3);
   return parts[0]+" pack "+parts[2];
  }
  return line;
 }
 private NativePackLog(){}
}
