package yuri.vnsvault.vn;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Generic Inno Setup archive reader, not a Windows executable runner.
 * Only resource paths are requested. First validate archive listing and limits,
 * then extract to a new private directory and let RtpImporter validate/commit.
 */
final class RtpInnoExtractor implements RtpImporter.InstallerExtractor {
 private final File binDir;
 RtpInnoExtractor(Context c){this(c.getApplicationInfo().nativeLibraryDir==null?null:new File(c.getApplicationInfo().nativeLibraryDir));}
 RtpInnoExtractor(File binDir){this.binDir=binDir;}
 @Override public void extract(File exe,File dest,RtpImporter.Session session)throws IOException{
  if(binDir==null)throw new IOException("Thiếu bộ đọc Inno Setup ARM64.");
  File bin=new File(binDir,"libyrtp_inno.so");
  if(!bin.isFile()||!bin.canExecute())throw new IOException("Thiếu bộ đọc Inno Setup ARM64.");
  File root=dest.getCanonicalFile();
  LinkedHashMap<String,Long> manifest=new LinkedHashMap<>();Set<String> unique=new HashSet<>();long[] total={0};int[] graphics={0};
  session.report("Đang kiểm tra bộ cài Inno Setup…",-1,true);
  run(bin,exe,root,false,session,(path,size)->{
   if(manifest.size()>=RtpImporter.MAX_FILES||size>RtpImporter.MAX_FILE||size>RtpImporter.MAX_BYTES-total[0])throw new IOException("Tài nguyên RTP quá lớn.");
   if(!unique.add(path.toLowerCase(Locale.ROOT))||manifest.put(path,size)!=null)throw new IOException("Bộ cài có đường dẫn tài nguyên trùng nhau.");
   total[0]+=size;
   for(String part:path.split("/"))if(part.equalsIgnoreCase("Graphics")){graphics[0]++;break;}
  });
  if(graphics[0]==0||manifest.isEmpty())throw new IOException("Bộ cài không chứa Graphics có thể đọc.");
  long free=root.getUsableSpace();if(free>0&&total[0]>free/2)throw new IOException("Không đủ bộ nhớ cho giải nén và cài RTP.");
  session.report("Đang giải nén RTP • 0 / "+manifest.size()+" tệp",0,true);
  Set<String> seen=new HashSet<>();long[] done={0};
  run(bin,exe,root,true,session,(path,size)->{
   Long expected=manifest.get(path);
   if(expected==null||expected!=size||!seen.add(path))throw new IOException("Danh sách tài nguyên thay đổi khi giải nén.");
   done[0]+=size;
   session.report("Đang giải nén RTP • "+seen.size()+" / "+manifest.size()+" tệp",total[0]>0?(int)Math.min(99,done[0]*100d/total[0]):-1,false);
  });
  if(seen.size()!=manifest.size())throw new IOException("Giải nén RTP chưa hoàn chỉnh.");
  for(Map.Entry<String,Long> file:manifest.entrySet()){
   session.check();File output=ArchivePath.destination(root,file.getKey());if(!output.isFile()||java.nio.file.Files.isSymbolicLink(output.toPath())||output.length()!=file.getValue())throw new IOException("Tệp RTP giải nén bị thiếu hoặc sai kích thước.");
  }
 }
 private interface Entry{void accept(String path,long size)throws IOException;}
 private void run(File bin,File exe,File dest,boolean extract,RtpImporter.Session session,Entry entry)throws IOException{
  ArrayList<String> command=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"--silent","--list-sizes","--no-extract-unknown","--exclude-temp","--color=0","--progress=0"));
  for(String category:new String[]{"Graphics","Audio","Fonts","Movies"}){command.add("--include");command.add(category);}
  if(extract){command.add("--extract");command.add("--test");command.add("--output-dir");command.add(dest.getAbsolutePath());}
  command.add("--");command.add(exe.getAbsolutePath());
  ProcessBuilder builder=new ProcessBuilder(command).directory(dest).redirectErrorStream(true);
  builder.environment().put("LD_LIBRARY_PATH",binDir.getAbsolutePath());
  Process process=builder.start();Closeable stop=()->process.destroyForcibly();
  session.active(stop);
  try(BufferedInputStream in=new BufferedInputStream(process.getInputStream())){
   String line;while((line=boundedLine(in))!=null){
    session.check();session.activity();if(line.isEmpty())continue;
    int sep=line.indexOf(' ');if(sep<1||!line.substring(0,sep).matches("[0-9]+"))throw new IOException("Bộ cài Inno Setup không đọc được hoặc không được hỗ trợ.");
    long size;try{size=Long.parseLong(line.substring(0,sep));}catch(NumberFormatException e){throw new IOException("Kích thước tài nguyên không hợp lệ.",e);}
    String raw=line.substring(sep+1);String path=ArchivePath.checked(raw,false);
    if(!path.equals(raw)||path.contains("\\")||path.split("/").length>RtpImporter.MAX_DEPTH)throw new IOException("Đường dẫn Inno Setup không an toàn.");
    ArchivePath.destination(dest,path);entry.accept(path,size);
   }
   try{if(process.waitFor()!=0)throw new IOException("Không thể giải nén Inno Setup; kiểm tra gói tải về hoặc chọn thư mục đã giải nén.");}
   catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Đã hủy nhập RTP");}
   session.check();
  }finally{session.release(stop);process.destroyForcibly();}
 }
 private static String boundedLine(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int c;
  while((c=in.read())!=-1&&c!='\n'){if(b.size()>=16384)throw new IOException("Tên tài nguyên quá dài.");if(c!='\r')b.write(c);}
  return c==-1&&b.size()==0?null:new String(b.toByteArray(),StandardCharsets.UTF_8);
 }
}
