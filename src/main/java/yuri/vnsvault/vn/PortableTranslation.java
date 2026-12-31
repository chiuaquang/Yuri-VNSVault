package yuri.vnsvault.vn;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import yuri.vnsvault.shared.ManualTranslation;

/**
 * Path-independent, dictionary-only portable localization. No game assets, executable patches,
 * saves, local game IDs, credentials or provider settings are copied into the archive.
 */
final class PortableTranslation {
 static final String FORMAT="yuri-vnsvault-translation";
 static final int VERSION=1,MAX_KEYS=200000,MAX_MANIFEST=65536,MAX_DICTIONARY=32*1024*1024;
 static final long FULL_FILE_LIMIT=4L*1024*1024;
 static final String EXTENSION=".yuri-translation.zip";
 private PortableTranslation(){}
 static boolean supports(Game g){return g!=null&&(g.engine.equals("RPG Maker MV")||g.engine.equals("RPG Maker MZ")||Game.rgss(g.engine)||g.engine.equals("Ren'Py"));}
 static void checkPair(String from,String to)throws IOException{
  if(from==null||to==null||!from.equals(TranslationLanguage.normalize(from,true))||!to.equals(TranslationLanguage.normalize(to,false))||from.equals(to))
   throw new IOException("Cặp ngôn ngữ trong gói không hợp lệ.");
 }
 static boolean valid(String k,String v){return k!=null&&v!=null&&TranslationCore.useful(k)&&TranslationCore.valid(k,v)&&ManualTranslation.valid(k,v);}
 static final class Identity {
  final Set<String> keys;
  final String catalogHash,contentHash;
  Identity(Set<String> keys,String catalogHash,String contentHash){this.keys=keys;this.catalogHash=catalogHash;this.contentHash=contentHash;}
 }
 static final class Bundle {
  final String title,engine,source,target,catalogHash,contentHash;
  final int catalogCount,total,invalid;
  final Map<String,String> entries;
  Bundle(String title,String engine,String source,String target,String catalogHash,String contentHash,int catalogCount,int total,int invalid,Map<String,String> entries){
   this.title=title;this.engine=engine;this.source=source;this.target=target;this.catalogHash=catalogHash;this.contentHash=contentHash;this.catalogCount=catalogCount;this.total=total;this.invalid=invalid;this.entries=Collections.unmodifiableMap(new LinkedHashMap<>(entries));
  }
 }
 static final class Preview {
  final Bundle bundle;final boolean sameContent,sameCatalog;
  final int matched,unmatched;
  final Map<String,String> accepted;
  Preview(Bundle bundle,boolean content,boolean catalog,int matched,Map<String,String> accepted){
   this.bundle=bundle;this.sameContent=content;this.sameCatalog=catalog;this.matched=matched;this.unmatched=bundle.entries.size()-accepted.size();this.accepted=Collections.unmodifiableMap(new LinkedHashMap<>(accepted));
  }
 }
 static final class Merge {
  final Map<String,String> merged;final int added,replaced,kept,unchanged;
  Merge(Map<String,String> merged,int added,int replaced,int kept,int unchanged){this.merged=Collections.unmodifiableMap(merged);this.added=added;this.replaced=replaced;this.kept=kept;this.unchanged=unchanged;}
 }
 static Merge merge(Map<String,String> existing,Map<String,String> imported,boolean replace){
  LinkedHashMap<String,String> merged=new LinkedHashMap<>(existing);int added=0,replaced=0,kept=0,unchanged=0;
  for(Map.Entry<String,String> entry:imported.entrySet()){
   String k=entry.getKey(),v=entry.getValue();if(!valid(k,v))continue;
   if(!merged.containsKey(k)){merged.put(k,v);added++;}
   else if(Objects.equals(merged.get(k),v))unchanged++;
   else if(replace){merged.put(k,v);replaced++;}
   else kept++;
  }
  return new Merge(merged,added,replaced,kept,unchanged);
 }
 /** Captures real, unmodified source scripts/database, never the workshop's runtime cache. */
 static Identity identity(Game g,String source)throws Exception{
  if(!supports(g))throw new IOException("Gói chia sẻ hiện hỗ trợ RPG Maker (MV/MZ/XP/VX/Ace) và Ren’Py.");
  TranslationCore.Catalog c=new TranslationCore.Catalog();
  boolean localized=false,blocked=false;
  if(g.engine.equals("Ren'Py")&&!"auto".equals(source))try{localized=RenpyLocalization.preferred(g,c,source);}catch(IOException e){blocked=true;}
  if(!localized&&!blocked)c=TranslationCore.extract(g,source);
  TreeSet<String> keys=new TreeSet<>();
  for(String k:c.context.keySet()){TranslationCore.checkInterrupted();if(TranslationCore.useful(k)&&(!Game.rgss(g.engine)||!"en".equals(source)||RenpySourceFilter.englishScript(k)))keys.add(k);}
  MessageDigest digest=MessageDigest.getInstance("SHA-256");
  hashString(digest,g.engine);hashString(digest,source);
  for(String k:keys)hashString(digest,k);
  String catalog=keys.isEmpty()||!c.errors.isEmpty()?"":hex(digest.digest());
  String content=contentFingerprint(g,source);
  return new Identity(Collections.unmodifiableSet(keys),catalog,content);
 }
 private static String contentFingerprint(Game g,String source)throws Exception{
  try{
   File base=(g.engine.equals("Ren'Py")?new Game.Probe(g.root()).find("game"):Game.rgss(g.engine)?g.root():g.webRoot()).getCanonicalFile();
   List<File> files=new ArrayList<>();
   if(g.engine.equals("Ren'Py"))collectRenpy(base,base,files,0,source);else files.addAll(TranslationCore.files(g,source));if(Game.rgss(g.engine)){File tes=TesEnglish.main(g);if(tes!=null)files.add(tes);com.hatkid.mkxpz.analyzer.RgssArchive archive=TranslationCore.rgssArchive(g);if(archive!=null){if(archive.file.length()>64*1024*1024)return "";files.add(archive.file);}}
   if(files.isEmpty())return "";
   TreeMap<String,File> paths=new TreeMap<>();
   for(File f:files){
    TranslationCore.checkInterrupted();File file=f.getCanonicalFile();
    if(!file.isFile()||!file.getPath().startsWith(base.getPath()+File.separator))return "";
    String rel=base.toURI().relativize(file.toURI()).getPath();if(rel.isEmpty()||paths.put(rel,file)!=null)return "";
   }
   MessageDigest d=MessageDigest.getInstance("SHA-256");hashString(d,g.engine);hashString(d,source);
   byte[] buffer=new byte[65536];
   for(Map.Entry<String,File> e:paths.entrySet()){
    TranslationCore.checkInterrupted();hashString(d,e.getKey());File f=e.getValue();long size=f.length();d.update(ByteBuffer.allocate(8).putLong(size).array());
    // Small source scripts/database: whole file. RPA archives may be several GB; check bounded ends and size.
    try(RandomAccessFile in=new RandomAccessFile(f,"r")){
     if(size<=FULL_FILE_LIMIT||!f.getName().toLowerCase(Locale.ROOT).endsWith(".rpa")){
      int n;while((n=in.read(buffer))!=-1){TranslationCore.checkInterrupted();d.update(buffer,0,n);}
     }else{
      int n=in.read(buffer);if(n>0)d.update(buffer,0,n);in.seek(Math.max(0,size-buffer.length));n=in.read(buffer);if(n>0)d.update(buffer,0,n);
     }
     if(in.length()!=size)return "";
    }
   }
   return hex(d.digest());
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){return "";}
 }
 private static void collectRenpy(File base,File dir,List<File> out,int depth,String source)throws IOException{
  TranslationCore.checkInterrupted();if(depth>24||out.size()>20000)throw new IOException("Cấu trúc script quá lớn");
  File[] all=dir.listFiles();if(all==null)throw new IOException("Không đọc được script");
  for(File f:all){
   TranslationCore.checkInterrupted();String name=f.getName(),n=name.toLowerCase(Locale.ROOT);
   if(f.isHidden()||!f.getCanonicalPath().startsWith(base.getPath()+File.separator))continue;
   if(f.isDirectory()){
    if(Arrays.asList("save","saves","cache","images","audio","music","movies","gui","fonts").contains(n))continue;
    if(n.equals("tl")){if(RenpyLocalization.LANGUAGE_DIRS.containsKey(source)){File[] langs=f.listFiles();Set<String> names=new HashSet<>(Arrays.asList(RenpyLocalization.LANGUAGE_DIRS.get(source)));if(langs!=null)for(File lang:langs)if(lang.isDirectory()&&names.contains(lang.getName().toLowerCase(Locale.ROOT)))collectRenpy(base,lang,out,depth+2,source);}continue;}
    collectRenpy(base,f,out,depth+1,source);
   }else if(f.isFile()){
    if(n.startsWith("zz_yuri_")||n.startsWith("zz_lx")||n.startsWith("yuri_"))continue;
    if(n.endsWith(".rpyc")&&new File(f.getPath().substring(0,f.getPath().length()-1)).isFile())continue;
    if(n.endsWith(".rpy")||n.endsWith(".rpyc")||n.endsWith(".rpa"))out.add(f);
   }
  }
 }
 private static void hashString(MessageDigest d,String value){byte[] bytes=value.getBytes(StandardCharsets.UTF_8);d.update(ByteBuffer.allocate(4).putInt(bytes.length).array());d.update(bytes);}
 private static String hex(byte[] hash){StringBuilder s=new StringBuilder(hash.length*2);for(byte b:hash)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
 private static String sha(byte[] bytes)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(bytes));}
 private static String safeTitle(String title){String t=(title==null?"Game":title).replaceAll("[\\p{Cntrl}]"," ").trim();return t.length()>180?t.substring(0,180):t;}
 private static boolean digest(String s){return s.isEmpty()||s.matches("[a-f0-9]{64}");}
 /** Caller may merge companion/workshop caches before exporting this stable snapshot. */
 static int write(Game g,String source,String target,Map<String,String> dict,OutputStream output)throws Exception{
  return write(g,source,target,dict,output,x->{});
 }
 static int write(Game g,String source,String target,Map<String,String> dict,OutputStream output,java.util.function.Consumer<String> progress)throws Exception{
  checkPair(source,target);progress.accept("Đang đối chiếu dữ liệu game gốc");Identity id=identity(g,source);
  progress.accept("Đang kiểm tra từ điển");
  LinkedHashMap<String,String> entries=new LinkedHashMap<>();
  for(Map.Entry<String,String> e:dict.entrySet()){TranslationCore.checkInterrupted();if(valid(e.getKey(),e.getValue()))entries.put(e.getKey(),e.getValue());}
  if(entries.isEmpty())throw new IOException("Chưa có bản dịch hợp lệ để chia sẻ.");
  if(entries.size()>MAX_KEYS)throw new IOException("Gói có quá nhiều câu dịch.");
  if(id.catalogHash.isEmpty()&&id.contentHash.isEmpty())throw new IOException("Không thể xác minh dữ liệu game gốc để tạo gói chia sẻ.");
  byte[] data=new JSONObject(entries).toString().getBytes(StandardCharsets.UTF_8);
  if(data.length>MAX_DICTIONARY)throw new IOException("Từ điển quá 32 MB.");
  JSONObject manifest=new JSONObject().put("format",FORMAT).put("version",VERSION).put("engine",g.engine).put("title",safeTitle(g.title))
   .put("source",source).put("target",target).put("catalogSha256",id.catalogHash).put("catalogCount",id.keys.size()).put("contentSha256",id.contentHash)
   .put("entries",entries.size()).put("dictionarySha256",sha(data));
  progress.accept("Đang nén "+entries.size()+" mục bản dịch");
  try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(output))){
   writeEntry(zip,"manifest.json",manifest.toString().getBytes(StandardCharsets.UTF_8));writeEntry(zip,"dictionary.json",data);
  }
  return entries.size();
 }
 private static void writeEntry(ZipOutputStream out,String name,byte[] data)throws IOException{out.putNextEntry(new ZipEntry(name));out.write(data);out.closeEntry();}
 private static byte[] readBounded(InputStream in,int max)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1){TranslationCore.checkInterrupted();if(out.size()+n>max)throw new IOException("Gói bản dịch quá lớn.");out.write(b,0,n);}return out.toByteArray();
 }
 private static JSONObject json(byte[] value)throws Exception{
  String s=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(value)).toString();
  JSONTokener parser=new JSONTokener(s);Object parsed=parser.nextValue();if(!(parsed instanceof JSONObject)||parser.nextClean()!=0)throw new IOException("JSON trong gói không hợp lệ.");return (JSONObject)parsed;
 }
 /** ZIP entries are never extracted to the filesystem; accept only two exact regular entry names. */
 static Bundle read(InputStream input)throws Exception{
  byte[] manifest=null,data=null;
  try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input))){
   ZipEntry e;while((e=zip.getNextEntry())!=null){
    if(e.isDirectory())throw new IOException("Gói chứa đường dẫn không được hỗ trợ.");
    if(e.getName().equals("manifest.json")&&manifest==null)manifest=readBounded(zip,MAX_MANIFEST);
    else if(e.getName().equals("dictionary.json")&&data==null)data=readBounded(zip,MAX_DICTIONARY);
    else throw new IOException("Gói bản dịch chỉ được chứa manifest.json và dictionary.json (không giải nén game hoặc script).");
    zip.closeEntry();
   }
  }
  if(manifest==null||data==null)throw new IOException("Không tìm thấy gói bản dịch Yuri hợp lệ.");
  JSONObject m=json(manifest);
  if(!FORMAT.equals(m.optString("format"))||m.optInt("version",-1)!=VERSION)throw new IOException("Định dạng hoặc phiên bản gói chưa được hỗ trợ.");
  String engine=m.optString("engine"),source=m.optString("source"),target=m.optString("target"),title=safeTitle(m.optString("title","Game"));
  if(!Arrays.asList("RPG Maker MV","RPG Maker MZ","RPG Maker XP","RPG Maker VX","RPG Maker VX Ace","Ren'Py").contains(engine))throw new IOException("Engine trong gói không được hỗ trợ.");
  checkPair(source,target);
  String catalog=m.optString("catalogSha256"),content=m.optString("contentSha256");
  int catalogCount=m.optInt("catalogCount",-1);
  if(!digest(catalog)||!digest(content)||catalog.isEmpty()&&content.isEmpty()||catalogCount<0||!catalog.isEmpty()&&catalogCount==0)
   throw new IOException("Dấu nhận diện dữ liệu game trong gói không hợp lệ.");
  if(!sha(data).equals(m.optString("dictionarySha256")))throw new IOException("Tệp từ điển bị thay đổi hoặc lỗi kiểm tra.");
  JSONObject obj=json(data);
  if(obj.length()!=m.optInt("entries",-1)||obj.length()<1||obj.length()>MAX_KEYS)throw new IOException("Số câu dịch trong gói không hợp lệ.");
  LinkedHashMap<String,String> values=new LinkedHashMap<>();int invalid=0;
  for(Iterator<String> it=obj.keys();it.hasNext();){String k=it.next();Object v=obj.opt(k);if(v instanceof String&&valid(k,(String)v))values.put(k,(String)v);else invalid++;}
  if(values.isEmpty())throw new IOException("Gói không có câu dịch hợp lệ.");
  return new Bundle(title,engine,source,target,catalog,content,catalogCount,obj.length(),invalid,values);
 }
 /** Same exact game-content identity permits captured runtime-only lines. Other versions must have exact text overlap. */
 static Preview preview(Game g,Bundle bundle)throws Exception{
  if(!supports(g)||!g.engine.equals(bundle.engine))throw new IOException("Gói không cùng engine với game đã chọn.");
  Identity id=identity(g,bundle.source);
  boolean content=!id.contentHash.isEmpty()&&id.contentHash.equals(bundle.contentHash);
  boolean catalog=!id.catalogHash.isEmpty()&&id.catalogHash.equals(bundle.catalogHash)&&id.keys.size()==bundle.catalogCount;
  HashSet<String> exact=new HashSet<>(id.keys);
  if(g.engine.equals("Ren'Py"))for(String key:id.keys){exact.add(RenpyLocalization.decode(key));exact.add(RenpyLocalization.encode(key,'"'));}
  LinkedHashMap<String,String> accepted=new LinkedHashMap<>();int matched=0;
  for(Map.Entry<String,String> e:bundle.entries.entrySet()){
   boolean match=exact.contains(e.getKey());if(match)matched++;if(content||match)accepted.put(e.getKey(),e.getValue());
  }
  if(!content&&!catalog&&(matched<3||matched*4L<bundle.entries.size()))throw new IOException("Không xác minh được game: ít câu gốc khớp. Hãy chọn đúng trò chơi/phiên bản đã tạo gói.");
  if(accepted.isEmpty())throw new IOException("Không có câu dịch khớp dữ liệu gốc của trò chơi.");
  return new Preview(bundle,content,catalog,matched,accepted);
 }
}
