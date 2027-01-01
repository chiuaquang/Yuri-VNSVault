package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.zip.*;

/** Read actual generated native files, not a count of files or provider
 * requests. This compares visible native source/output positions and every occurrence;
 * a text appearing elsewhere cannot falsely verify a missing row. Unmatched or unverifiable
 * rows remain available in the private dictionary for runtime use. */
final class NativeExportAudit {
 private NativeExportAudit(){}
 static final class Result{
  final int total,found,errors,sourceAbsent,sourcePresentUnverified,sourceReadErrors;final boolean unavailable;
  Result(int total,int found,int errors,boolean unavailable){this(total,found,errors,unavailable,-1,-1,errors);}
  Result(int total,int found,int errors,boolean unavailable,int absent,int incomplete,int sourceErrors){this.total=total;this.found=found;this.errors=errors;this.unavailable=unavailable;sourceAbsent=absent;sourcePresentUnverified=incomplete;sourceReadErrors=sourceErrors;}
  String summary(){
   if(unavailable)return "Chưa đối chiếu được văn bản trong tệp xuất; bản dịch đã lưu vẫn giữ nguyên.";
   StringBuilder message=new StringBuilder("Mục dịch có thay đổi: ").append(total).append(".\nTrong patch: ").append(found).append('/').append(total-sourceAbsent).append(" mục có vị trí tĩnh đã xác minh.");
   if(sourceAbsent>0)message.append("\n").append(sourceAbsent).append(" mục chưa xác minh vị trí tĩnh trong ").append(sourceReadErrors>0?"phần dữ liệu gốc đọc được":"dữ liệu gốc đủ điều kiện").append("; vẫn lưu trong từ điển, có thể dùng khi chơi. Xuất gói bản dịch để mang theo từ điển.");
   if(sourcePresentUnverified>0)message.append("\n").append(sourcePresentUnverified).append(" mục có vị trí gốc nhưng chưa xác minh đủ trong patch; cần kiểm tra.");
   if(errors>0)message.append("\nCó ").append(errors).append(" lỗi đọc dữ liệu; số liệu chưa đầy đủ.");
   return message.toString();
  }
 }
 private static Map<String,String> targets(Map<String,String> rows){
  Map<String,String> out=new LinkedHashMap<>();for(Map.Entry<String,String> e:rows.entrySet())if(TranslationCore.valid(e.getKey(),e.getValue())&&!e.getKey().equals(e.getValue()))out.put(e.getKey(),Normalizer.normalize(e.getValue(),Normalizer.Form.NFC));return out;
 }
 // Count every visible occurrence rather than catalog's de-duplicated key.
 // The ordinal distinguishes two choices/segments in the same context.
 private static final class Positions{
  final Map<String,Integer> ordinals=new HashMap<>();
  String position(String context){String p=context.replace('\\','/').toLowerCase(Locale.ROOT);if(ordinals.size()>400000)throw new IllegalStateException("Quá nhiều vị trí đối chiếu");int n=ordinals.merge(p,1,Integer::sum);return p+"#"+n;}
 }
 private static final class Expect{
  final String row,target;Expect(String row,String target){this.row=row;this.target=target;}
 }
 private static String nfc(String s){return Normalizer.normalize(s,Normalizer.Form.NFC);}
 private static void scan(Game game,String source,TranslationCore.Mapper mapper,List<String> errors){
  TranslationCore.Mapper add=(t,p)->{TranslationCore.checkInterrupted();return TranslationCore.safeSource(t,p)?mapper.map(t,p):t;};
  if(Game.rgss(game.engine)){
   try{for(RgssPatchWriter.Source f:RgssPatchWriter.sources(game))try{
    byte[] bytes=f.read();
    for(MarshalScanner.Field row:EssentialsMessages.name(f.name)?EssentialsMessages.fields(bytes):new MarshalScanner(bytes,true).fields())add.map(row.text,f.name+row.context);
   }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){errors.add(f.name+": "+e.getMessage());}}
   catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){errors.add("RGSS: "+e.getMessage());}
  }else if(game.engine.equals("RPG Maker 2000/2003"))EasyRpgTranslation.extractGame(game,add,errors);
  else if(game.engine.equals("TyranoScript"))TyranoPatchWriter.scan(game,add,errors);
  else{
   for(File f:TranslationCore.files(game,source))try{
    if(game.engine.startsWith("RPG Maker M"))TranslationCore.visitMv(f,TranslationCore.json(f),source,add);
    else if(game.engine.equals("NScripter"))TranslationCore.ns(f,add);
   }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){errors.add(f.getName()+": "+e.getMessage());}
  }
 }
 static Result directory(Game original,File patch,Map<String,String> rows,boolean zipped){return directory(original,patch,rows,zipped,"auto");}
 static Result directory(Game original,File patch,Map<String,String> rows,boolean zipped,String source){
  Map<String,String> values=targets(rows);List<String> errors=new ArrayList<>();
  try{
   String entry=original.entry;
   if(original.engine.equals("TyranoScript")&&(!zipped||original.packedAsar()))entry="index.html";
   Game generated=new Game(original.title,original.engine,patch,entry);
   Positions sourcePositions=new Positions(),outputPositions=new Positions();
   Map<String,Expect> expected=new HashMap<>();Map<String,Integer> required=new HashMap<>(),matched=new HashMap<>();
   scan(original,source,(t,p)->{String position=sourcePositions.position(p),target=values.get(t);if(target!=null){
    expected.put(position,new Expect(t,target));required.merge(t,1,Integer::sum);
   }return t;},errors);
   int sourceErrors=errors.size();
   scan(generated,source,(t,p)->{Expect row=expected.get(outputPositions.position(p));
    if(row!=null&&row.target.equals(nfc(t)))matched.merge(row.row,1,Integer::sum);return t;
   },errors);
   int found=0;for(String row:values.keySet()){Integer n=required.get(row);if(n!=null&&n.equals(matched.get(row)))found++;}
   return new Result(values.size(),found,errors.size(),false,values.size()-required.size(),required.size()-found,sourceErrors);
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){return new Result(values.size(),0,1,true);}
 }
 /** Only inspect our own generated ZIP, bounded so exporting cannot run
  * out of storage or memory on a phone. Do not write into the source game. */
 static Result zip(Game game,File zip,Map<String,String> rows){return zip(game,zip,rows,"auto");}
 static Result zip(Game game,File zip,Map<String,String> rows,String source){
  File scratch=null;try{
   scratch=Files.createTempDirectory(zip.getCanonicalFile().getParentFile().toPath(),".audit-native-").toFile();
   long total=0;Set<String> names=new HashSet<>();int count=0;
   try(ZipFile archive=new ZipFile(zip)){
    Enumeration<? extends ZipEntry> entries=archive.entries();
    while(entries.hasMoreElements()){
     TranslationCore.checkInterrupted();ZipEntry entry=entries.nextElement();if(entry.isDirectory())continue;
     String name=ArchivePath.checked(entry.getName(),false);long size=entry.getSize();
     if(++count>10000||size<0||size>64L*1024*1024||(total+=size)>512L*1024*1024||!names.add(name.toLowerCase(Locale.ROOT)))throw new IOException("ZIP quá lớn để đối chiếu");
     File out=NativePatchOutput.destination(scratch,name);File parent=out.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Không tạo được thư mục đối chiếu");
     try(InputStream in=archive.getInputStream(entry);OutputStream os=new FileOutputStream(out)){byte[] buf=new byte[65536];int n;long read=0;while((n=in.read(buf))!=-1){TranslationCore.checkInterrupted();if((read+=n)>size)throw new IOException("Sai kích thước ZIP");os.write(buf,0,n);}if(read!=size)throw new IOException("Sai kích thước ZIP");}
    }
   }
   return directory(game,scratch,rows,true,source);
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){return new Result(targets(rows).size(),0,1,true);}
  finally{if(scratch!=null)FilesUtil.remove(scratch);}
 }
}
