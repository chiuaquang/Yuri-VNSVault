package yuri.vnsvault.godot47;
import java.io.*;
import java.nio.charset.StandardCharsets;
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
   StringBuilder out=new StringBuilder();int accepted=0;
   for(String line:new String(bytes,0,offset,StandardCharsets.UTF_8).split("\\r?\\n")){
    if(accepted>=512)break;
    if(line.length()<=160&&LINE.matcher(line).matches()){out.append('\n').append(line);accepted++;}
   }
   return accepted==0?"": "\n--- Godot native diagnostics: RESOURCE_MISSING = existence probe; RESOURCE_FAILED = load error ---"+out;
  }catch(IOException|RuntimeException ignored){return "\nPACK_LOG_UNAVAILABLE";}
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
