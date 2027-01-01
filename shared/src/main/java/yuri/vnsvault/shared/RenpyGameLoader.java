package yuri.vnsvault.shared;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.*;

/** Recognize a game that supplies its own archive loader without interpreting
 * its custom archive or executing any code in the launcher. Original loader
 * execution requires explicit approval of its digest and a verified compatible runtime; its bytes are never bundled. */
public final class RenpyGameLoader {
 private RenpyGameLoader(){}
 /** Set only on the signature-protected handoff after an explicit user launch. */
 public static final String EXPLICIT_LAUNCH_EXTRA="EXPLICIT_REGISTERED_RENPY_LAUNCH_V1";
 private static final long MAX_LOADER=256*1024;
 private static boolean validGameId(String id){
  return id!=null&&id.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
 }
 /** Compare the current library registration to the previously prepared
  * launch request. Called only immediately before the signed handoff. */
 public static boolean matchesRegisteredLaunch(String registeredId,File registeredRoot,String requestId,String requestPath){
  if(!validGameId(registeredId)||!registeredId.equals(requestId)||registeredRoot==null||requestPath==null||requestPath.isEmpty())return false;
  try{
   File local=registeredRoot.getCanonicalFile();
   return local.isDirectory()&&local.equals(new File(requestPath).getCanonicalFile());
  }catch(IOException|SecurityException e){return false;}
 }
 // Fingerprints of public loader.py from the actual packaged 8.3.4 and
 // 8.5.3 engine packs; no fingerprint or key from a game is embedded.
 private static final String STOCK_834="0741914f840d5b9c3f2b76d13a13866f1b9c08a50871c6e3e1125cdea62f9beb";
 private static final String STOCK_853="ca27515e7735d7679ed34ac4fdd6424623e886d56244ce4ca384ae62fed43cae";
 private static final Pattern EXTENSION=Pattern.compile("(?m)^\\s*archive_extension\\s*=\\s*['\"](\\.[A-Za-z0-9]{1,12})['\"]\\s*$");
 public static final class Candidate {
  public final String engine,extension,sha256;
  private final File loader;
  Candidate(String e,String x,String sha,File f){engine=e;extension=x;sha256=sha;loader=f;}
  /** Only these exact engine pairings have been inspected against Yuri. */
  private static boolean compatiblePair(String engine,String selected){
   return ("8.5.3".equals(selected)&&("8.5.2".equals(engine)||"8.5.3".equals(engine)))||("8.3.4".equals(selected)&&"8.3.4".equals(engine));
  }
  public boolean compatible(String selected){return compatiblePair(engine,selected);}
  /** Approval is for one persistent library game ID and its exact original
   * loader bytes. Runtime compatibility and the pinned stock loader are
   * still verified separately on every launch. */
  public String approvalToken(String gameId,String selected){
   if(!validGameId(gameId)||
     !compatible(selected)||!sha256.matches("[0-9a-f]{64}"))return null;
   return "v2:"+gameId+":"+sha256;
  }
  /** Supported .g1t games execute their original Python loader as part of
   * a deliberate game launch, not during recognition/import or background
   * scans. The launch grant is never stored as per-game consent.
   * installOriginal still checks the exact source digest and pinned stock. */
  public boolean directLaunchApproval(String gameId,String selected,boolean explicitRegisteredLaunch){
   return explicitRegisteredLaunch&&".g1t".equals(extension)&&approvalToken(gameId,selected)!=null;
  }
  public boolean approved(String gameId,String selected,String remembered){
   String token=approvalToken(gameId,selected);
   if(token==null||remembered==null)return false;
   if(token.equals(remembered))return true;
   // Old approvals included the runtime. Migrate only an exact game ID and
   // digest recorded for a previously supported pair; do not trust a new
   // loader or an unsupported selected runtime.
   String[] fields=remembered.split(":",-1);
   return fields.length==5&&"v1".equals(fields[0])&&gameId.equals(fields[1])&&
     compatiblePair(fields[2],fields[3])&&sha256.equals(fields[4]);
  }
 }
 private static File plain(File root,String relative)throws IOException {
  File f=new File(root,relative).getAbsoluteFile();
  if(!f.getCanonicalFile().equals(f)||!f.isFile()||!f.canRead())return null;
  return f;
 }
 private static byte[] bounded(File f)throws IOException {
  long n=f.length();if(n<100||n>MAX_LOADER)throw new IOException("Loader Ren’Py không hợp lệ");
  ByteArrayOutputStream out=new ByteArrayOutputStream((int)n);
  try(InputStream in=new FileInputStream(f)){byte[] b=new byte[8192];int k;while((k=in.read(b))!=-1){if(out.size()+k>MAX_LOADER)throw new IOException("Loader Ren’Py quá lớn");out.write(b,0,k);}}
  if(out.size()!=n)throw new IOException("Loader Ren’Py đã thay đổi");
  return out.toByteArray();
 }
 private static String digest(byte[] b){
  try{StringBuilder out=new StringBuilder();for(byte v:MessageDigest.getInstance("SHA-256").digest(b))out.append(String.format(Locale.ROOT,"%02x",v&255));return out.toString();}
  catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
 }
 public static Candidate inspect(File supplied){
  try {
   File root=supplied.getCanonicalFile(),game=new File(root,"game");
   if(!game.getCanonicalFile().equals(game)||!game.isDirectory())return null;
   if(plain(root,"renpy/__init__.py")==null||plain(root,"renpy/vc_version.py")==null)return null;
   String engine=RenpyRuntimeVersion.engineVersion(root);
   if(engine.isEmpty())return null;
   File loader=plain(root,"renpy/loader.py");if(loader==null)return null;
   byte[] b=bounded(loader);String s=new String(b,StandardCharsets.UTF_8);
   if(!s.contains("archive_handlers.append(")||!s.contains("def index_archives(")||!s.contains("def load("))return null;
   Matcher matcher=EXTENSION.matcher(s);Set<String> extensions=new HashSet<>();
   while(matcher.find()){
    String x=matcher.group(1).toLowerCase(Locale.ROOT);
    if(!x.equals(".rpa"))extensions.add(x);
   }
   if(extensions.isEmpty())return null;
   File[] all=game.listFiles();if(all==null||all.length>10000)return null;
   for(File archive:all){
    if(archive.length()<16||!archive.isFile()||!archive.getCanonicalFile().equals(archive.getAbsoluteFile()))continue;
    String n=archive.getName().toLowerCase(Locale.ROOT);
    for(String x:extensions)if(n.endsWith(x))return new Candidate(engine,x,digest(b),loader);
   }
  }catch(IOException|SecurityException e){return null;}
  return null;
 }
 /** Record only lengths and successful 64-bit tail reads, not archive bytes,
  * paths, contents, keys or guesses about custom formats. */
 public static List<String> archiveDiagnostics(File supplied,String extension){
  List<String> rows=new ArrayList<>();
  if(extension==null||!extension.matches("\\.[A-Za-z0-9]{1,12}"))return rows;
  try{
   File root=supplied.getCanonicalFile(),game=new File(root,"game");
   if(!game.getCanonicalFile().equals(game))return rows;
   File[] files=game.listFiles();if(files==null||files.length>10000)return rows;
   int n=0;for(File f:files){
    if(!f.getName().toLowerCase(Locale.ROOT).endsWith(extension.toLowerCase(Locale.ROOT))||!f.isFile()||!f.getCanonicalFile().equals(f.getAbsoluteFile()))continue;
    if(++n>8)break;
    long len=f.length();boolean tail=false;
    try(RandomAccessFile stream=new RandomAccessFile(f,"r")){
     if(len>0&&stream.length()==len){stream.seek(len-1);tail=stream.read()!=-1&&stream.read()==-1;}
    }catch(IOException ignored){}
    rows.add("Original archive "+n+" bytes="+len+" tail-readable="+tail);
   }
  }catch(IOException|SecurityException ignored){}
  return rows;
 }
 /** The caller extracts the approved native stock runtime to a fresh, isolated
  * per-launch directory first. Never point this at a shared engine directory. */
 public static void installOriginal(File gameRoot,String version,String approvedDigest,File isolatedRoot)throws IOException {
  String stock="8.3.4".equals(version)?STOCK_834:"8.5.3".equals(version)?STOCK_853:null;
  if(stock==null)throw new IOException("Runtime loader chưa được kiểm tra");
  installOriginal(gameRoot,version,approvedDigest,isolatedRoot,stock);
 }
 static void installOriginal(File gameRoot,String version,String approvedDigest,File isolatedRoot,String stockDigest)throws IOException {
  Candidate c=inspect(gameRoot);
  if(c==null||!c.compatible(version)||approvedDigest==null||!approvedDigest.equals(c.sha256))
   throw new IOException("Loader gốc đã thay đổi hoặc không khớp engine đã duyệt");
  File root=isolatedRoot.getCanonicalFile();
  if(!root.getName().startsWith("renpy-origin-loader-")||!root.equals(isolatedRoot.getAbsoluteFile()))throw new IOException("Runtime loader phải nằm trong phiên riêng");
  File stock=plain(root,"renpy/loader.py");
  if(stock==null||!version.equals(RenpyRuntimeVersion.engineVersion(root))||!stockDigest.equals(digest(bounded(stock))))
   throw new IOException("Runtime stock không khớp loader đã kiểm tra");
  byte[] original=bounded(c.loader);
  if(!approvedDigest.equals(digest(original)))throw new IOException("Loader gốc đã thay đổi sau khi duyệt");
  File stage=File.createTempFile("loader-",".tmp",stock.getParentFile());
  try{
   try(FileOutputStream out=new FileOutputStream(stage)){out.write(original);out.getFD().sync();}
   // Ensure Python imports the original supplied source rather than the
   // bundled .pyc on its new, isolated runtime path.
   Files.deleteIfExists(new File(stock.getParentFile(),"loader.pyc").toPath());
   Files.deleteIfExists(new File(stock.getParentFile(),"loader.pyo").toPath());
   File cache=new File(stock.getParentFile(),"__pycache__");
   if(Files.isSymbolicLink(cache.toPath()))throw new IOException("Cache loader không hợp lệ");
   File[] compiled=cache.listFiles();if(compiled!=null)for(File f:compiled)if(f.getName().startsWith("loader.")&&f.getName().endsWith(".pyc"))Files.delete(f.toPath());
   Files.move(stage.toPath(),stock.toPath(),StandardCopyOption.REPLACE_EXISTING);
  }finally{stage.delete();}
 }
}
