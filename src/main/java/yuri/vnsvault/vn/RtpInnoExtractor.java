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
  LinkedHashMap<String,Long> manifest=new LinkedHashMap<>();Set<String> unique=new HashSet<>(),listedDirs=new HashSet<>();long[] total={0};int[] graphics={0};
  session.report("Đang kiểm tra bộ cài Inno Setup…",-1,true);
  run(bin,exe,root,false,session,listedDirs,(path,size)->{
   if(manifest.size()>=RtpImporter.MAX_FILES||size>RtpImporter.MAX_FILE||size>RtpImporter.MAX_BYTES-total[0])throw new IOException("Tài nguyên RTP quá lớn.");
   if(!unique.add(path.toLowerCase(Locale.ROOT))||manifest.put(path,size)!=null)throw new IOException("Bộ cài có đường dẫn tài nguyên trùng nhau.");
   total[0]+=size;
   for(String part:path.split("/"))if(part.equalsIgnoreCase("Graphics")){graphics[0]++;break;}
  });
  if(graphics[0]==0||manifest.isEmpty())throw new IOException("Bộ cài không chứa Graphics có thể đọc.");
  // Validate file/directory collisions before the native reader writes anything.
  Set<String> requiredDirs=new HashSet<>(listedDirs);
  for(String file:manifest.keySet())addParents(requiredDirs,file.toLowerCase(Locale.ROOT));
  for(String dir:listedDirs)addParents(requiredDirs,dir);
  if(requiredDirs.size()>RtpImporter.MAX_FILES||!Collections.disjoint(unique,requiredDirs))throw new IOException("Cấu trúc tệp và thư mục RTP bị trùng.");
  long free=root.getUsableSpace();if(free>0&&total[0]>free/2)throw new IOException("Không đủ bộ nhớ cho giải nén và cài RTP.");
  session.report("Đang giải nén RTP • 0 / "+manifest.size()+" tệp",0,true);
  Map<String,Long> expectedByFold=new HashMap<>();for(Map.Entry<String,Long> file:manifest.entrySet())expectedByFold.put(file.getKey().toLowerCase(Locale.ROOT),file.getValue());
  Set<String> seen=new HashSet<>(),extractedDirs=new HashSet<>();long[] done={0};
  run(bin,exe,root,true,session,extractedDirs,(path,size)->{
   String folded=path.toLowerCase(Locale.ROOT);Long expected=expectedByFold.get(folded);
   if(expected==null||expected!=size||!seen.add(folded))throw new IOException("Danh sách tài nguyên thay đổi khi giải nén.");
   done[0]+=size;
   session.report("Đang giải nén RTP • "+seen.size()+" / "+manifest.size()+" tệp",total[0]>0?(int)Math.min(99,done[0]*100d/total[0]):-1,false);
  });
  if(seen.size()!=manifest.size()||!listedDirs.equals(extractedDirs))throw new IOException("Giải nén RTP chưa hoàn chỉnh.");
  // Windows installers can list paths using inconsistent capitalization.
  // innoextract normalizes parent directory names on case-sensitive Linux/Android.
  // Match actual extracted files case-insensitively, while preserving strict
  // canonical paths, uniqueness, expected sizes and the verified manifest.
  Map<String,File> actual=new HashMap<>();Set<String> actualDirs=new HashSet<>();collectExtracted(root,root,actual,actualDirs,session,0);
  if(!actualDirs.containsAll(requiredDirs))throw new IOException("Thiếu thư mục RTP đã khai báo.");
  if(actual.size()!=manifest.size())throw new IOException("Số tệp RTP giải nén khác danh sách: "+actual.size()+" / "+manifest.size()+".");
  for(Map.Entry<String,Long> file:manifest.entrySet()){
   session.check();File output=actual.get(file.getKey().toLowerCase(Locale.ROOT));
   if(output==null)throw new IOException("Thiếu tệp RTP: "+file.getKey());
   if(output.length()!=file.getValue())throw new IOException("Sai kích thước RTP: "+file.getKey()+" ("+output.length()+" / "+file.getValue()+" byte).");
  }
 }
 private static void addParents(Set<String> dirs,String path)throws IOException{
  for(int p=path.lastIndexOf('/');p>=0;p=path.lastIndexOf('/',p-1)){
   dirs.add(path.substring(0,p));
   if(dirs.size()>RtpImporter.MAX_FILES)throw new IOException("Có quá nhiều thư mục RTP.");
  }
 }
 private static void collectExtracted(File root,File dir,Map<String,File> rows,Set<String> dirs,RtpImporter.Session session,int depth)throws IOException{
  session.check();if(depth>RtpImporter.MAX_DEPTH)throw new IOException("Cấu trúc RTP quá sâu.");
  File[] entries=dir.listFiles();if(entries==null)throw new IOException("Không đọc được tài nguyên RTP đã giải nén.");
  for(File f:entries){
   session.check();
   if(java.nio.file.Files.isSymbolicLink(f.toPath()))throw new IOException("RTP chứa đường dẫn liên kết không an toàn.");
   String path=root.toPath().relativize(f.toPath()).toString().replace(File.separatorChar,'/');
   ArchivePath.destination(root,path);
   if(f.isDirectory()){if(dirs.size()>=RtpImporter.MAX_FILES||!dirs.add(path.toLowerCase(Locale.ROOT)))throw new IOException("Thư mục RTP trùng hoặc quá nhiều.");collectExtracted(root,f,rows,dirs,session,depth+1);continue;}
   if(!f.isFile()||rows.size()>=RtpImporter.MAX_FILES||rows.put(path.toLowerCase(Locale.ROOT),f)!=null)throw new IOException("Tệp RTP trùng hoặc không hợp lệ.");
  }
 }
 private interface Entry{void accept(String path,long size)throws IOException;}
 private static String validatePath(File dest,String raw)throws IOException{
  String path=ArchivePath.checked(raw,false);
  if(!path.equals(raw)||path.contains("\\")||path.split("/").length>RtpImporter.MAX_DEPTH)throw new IOException("Đường dẫn Inno Setup không an toàn.");
  ArchivePath.destination(dest,path);return path;
 }
 private void run(File bin,File exe,File dest,boolean extract,RtpImporter.Session session,Set<String> directories,Entry entry)throws IOException{
  ArrayList<String> command=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"--silent","--list","--list-sizes","--no-extract-unknown","--exclude-temp","--color=0","--progress=0"));
  for(String category:new String[]{"Graphics","Audio","Fonts","Movies"}){command.add("--include");command.add(category);}
  if(extract){command.add("--extract");command.add("--test");command.add("--output-dir");command.add(dest.getAbsolutePath());}
  command.add("--");command.add(exe.getAbsolutePath());
  ProcessBuilder builder=new ProcessBuilder(command).directory(dest).redirectErrorStream(false);
  builder.environment().put("LD_LIBRARY_PATH",binDir.getAbsolutePath());
  Process process=builder.start();Closeable stop=()->process.destroyForcibly();
  session.active(stop);
  // --silent intentionally still emits warnings/errors on stderr. Mixing
  // those into the machine-readable size/path listing rejects valid XP/VX
  // installers as if they were malformed. Drain stderr independently.
  final StringBuilder diagnostics=new StringBuilder();
  Thread errorReader=new Thread(()->{
   try(BufferedInputStream errors=new BufferedInputStream(process.getErrorStream())){
    String line;while((line=boundedLine(errors))!=null){
     session.activity();if(diagnostics.length()<4096&&!line.trim().isEmpty()){
      if(diagnostics.length()>0)diagnostics.append(" | ");
      diagnostics.append(line.trim(),0,Math.min(240,line.trim().length()));
     }
    }
   }catch(IOException ignored){}
  },"rtp-inno-diagnostics");errorReader.setDaemon(true);errorReader.start();
  try(BufferedInputStream in=new BufferedInputStream(process.getInputStream())){
   String line;while((line=boundedLine(in))!=null){
    session.check();session.activity();if(line.isEmpty())continue;
    // Innoextract prints explicit directory entries as bare path/ even with
    // --silent --list-sizes, while files are <size> <path>. This is common
    // in old installers (including XP RTP). Validate, but do not count these
    // directories as zero-byte files or reject the entire installation.
    if(line.endsWith("/")){
     String dir=validatePath(dest,line.substring(0,line.length()-1)).toLowerCase(Locale.ROOT);
     if(directories.size()>=RtpImporter.MAX_FILES||!directories.add(dir))throw new IOException("Thư mục RTP trùng hoặc quá nhiều.");
     continue;
    }
    int sep=line.indexOf(' ');if(sep<1||!line.substring(0,sep).matches("[0-9]+"))throw new IOException("Bộ cài Inno Setup không đọc được hoặc không được hỗ trợ.");
    long size;try{size=Long.parseLong(line.substring(0,sep));}catch(NumberFormatException e){throw new IOException("Kích thước tài nguyên không hợp lệ.",e);}
    String path=validatePath(dest,line.substring(sep+1));entry.accept(path,size);
   }
   try{int result=process.waitFor();errorReader.join(2000);if(result!=0){String detail=diagnostics.length()==0?"":": "+diagnostics.toString();throw new IOException("Bộ đọc Inno Setup báo lỗi (mã "+result+")"+detail);}}
   catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Đã hủy nhập RTP");}
   session.check();
  }finally{session.release(stop);process.destroyForcibly();try{errorReader.join(1000);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
 }
 private static String boundedLine(InputStream in)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();int c;
  while((c=in.read())!=-1&&c!='\n'){if(b.size()>=16384)throw new IOException("Tên tài nguyên quá dài.");if(c!='\r')b.write(c);}
  return c==-1&&b.size()==0?null:new String(b.toByteArray(),StandardCharsets.UTF_8);
 }
}
