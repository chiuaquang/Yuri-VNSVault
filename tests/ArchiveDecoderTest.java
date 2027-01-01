package yuri.vnsvault.vn;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
public final class ArchiveDecoderTest {
 static int n;
 static void ok(boolean value,String text){if(!value)throw new AssertionError(text);System.out.println("PASS "+text);n++;}
 interface Run {void run()throws Exception;}
 static void password(Run r,boolean retry,String text)throws Exception{try{r.run();throw new AssertionError(text+" was accepted");}catch(ArchivePasswordRequired e){ok(e.retry==retry,text);}}
 static File out(File base,String name)throws IOException{File f=new File(base,name);if(!f.mkdir())throw new IOException("fixture directory");return f;}
 /** Disable UI throttle only in this host test so every intermediate sample is observable. */
 static final class ProgressTrace {
  final List<Integer> percents=new ArrayList<>();final List<String> messages=new ArrayList<>();
  final ImportProgress progress;
  ProgressTrace(){progress=new ImportProgress(this::record);}
  void record(String message){percents.add(progress.percent());messages.add(message);progress.lastNotify=0;}
  void run(Run work)throws Exception{ImportProgress.CURRENT.set(progress);try{progress.phase("Kiểm thử giải nén");work.run();}finally{ImportProgress.CURRENT.remove();}}
  void known(long bytes,String label){
   ok(progress.expected==bytes&&progress.bytes==bytes&&progress.percent()==100,label+" uses exact uncompressed output bytes and verified completion");
   ok(percents.contains(0)&&percents.get(percents.size()-1)==100,label+" reports 0 then 100 only with a known denominator");
  }
  void unknown(String label){ok(progress.expected==-1&&progress.percent()==-1&&percents.stream().allMatch(p->p==-1)&&messages.stream().anyMatch(m->m.contains("Chưa rõ tổng dung lượng")),label+" remains indeterminate and reports unknown total");}
 }
 static long size(File f){if(f.isFile())return f.length();File[] a=f.listFiles();long sum=0;if(a!=null)for(File c:a)sum+=size(c);return sum;}
 public static void main(String[] args)throws Exception{
  File fixtures=new File(args[0]),work=Files.createTempDirectory("yuri-archive-test").toFile();
  try{
   File plain=new File(work,"plain.txt");Files.write(plain.toPath(),"Yuri kiểm tra file nén.\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   char[] pw="YuriTest123".toCharArray();
   for(EncryptionMethod method:new EncryptionMethod[]{EncryptionMethod.ZIP_STANDARD,EncryptionMethod.AES}){
    File encrypted=new File(work,method+".zip");ZipParameters parameters=new ZipParameters();parameters.setEncryptFiles(true);parameters.setEncryptionMethod(method);
    try(net.lingala.zip4j.ZipFile zip=new net.lingala.zip4j.ZipFile(encrypted,pw)){zip.addFile(plain,parameters);}
    password(()->FastZipGameImport.extract(encrypted,out(work,method+"-no-password")),false,method+" ordinary ZIP asks for password");
    password(()->EncryptedZipGameImport.extract(encrypted,out(work,method+"-wrong"),"wrong".toCharArray()),true,method+" rejects incorrect password");
    File dest=out(work,method+"-correct");ProgressTrace trace=new ProgressTrace();trace.run(()->EncryptedZipGameImport.extract(encrypted,dest,pw));trace.known(plain.length(),method+" encrypted ZIP");
    ok(Arrays.equals(Files.readAllBytes(plain.toPath()),Files.readAllBytes(new File(dest,"plain.txt").toPath())),method+" correct password extracts identical bytes");
   }
   for(String name:new String[]{"rar4.rar","rar5.rar"}){
    File dest=out(work,name+"-plain");ProgressTrace trace=new ProgressTrace();trace.run(()->RarGameImport.extract(new File(fixtures,name),dest,null));trace.known(size(dest),name);
    ok(dest.list()!=null&&dest.list().length>0,name+" ordinary RAR opens without password");
   }
   // Simulate a provider's broken direct descriptor, with a valid fresh stream.
   // Deliberately zero the first FILE block header size rather than payload.
   File goodRar=new File(fixtures,"rar5.rar"),brokenDirect=new File(work,"broken-direct.rar");
   byte[] archiveBytes=Files.readAllBytes(goodRar.toPath()),corrupt=archiveBytes.clone();
   corrupt[28]=0;Files.write(brokenDirect.toPath(),corrupt);
   File recovered=out(work,"rar-stream-recovery");
   ok(!FilesUtil.trySeekableRar(brokenDirect,recovered,null)&&recovered.list().length==0,"Broken direct RAR header triggers retry before writing");
   File copied=new File(work,"copied.rar");
   try(InputStream stream=new FileInputStream(goodRar)){FilesUtil.copyArchive(stream,copied,goodRar.length());}
   FilesUtil.decodeFile(copied,".rar",recovered,null);
   ok(size(recovered)==size(new File(work,"rar5.rar-plain")),"Fresh provider stream recovers actual RAR contents");
   try{FilesUtil.copyArchive(new ByteArrayInputStream(new byte[2]),copied,3);throw new AssertionError("Truncated RAR provider stream accepted");}catch(IOException expected){ok(expected.getMessage().contains("chưa tải đầy đủ"),"Truncated provider stream reports actual byte count");}
   // The pinned fixture has two 7-byte stored members. Flip the second
   // member's last byte, leaving both headers and the first output valid.
   byte[] badPayload=archiveBytes.clone();badPayload[121]^=1;
   File brokenCrc=new File(work,"broken-crc.rar");Files.write(brokenCrc.toPath(),badPayload);
   File crcDest=out(work,"rar-crc-recovery");
   ok(!FilesUtil.trySeekableRar(brokenCrc,crcDest,null)&&crcDest.list().length==0,"CRC failure after output discards attempt before retry");
   FilesUtil.decodeFile(goodRar,".rar",crcDest,null);
   ok(size(crcDest)==size(recovered),"Fresh complete RAR after CRC extracts every member");
   try{FilesUtil.decodeFile(brokenCrc,".rar",out(work,"crc-reject"),null);throw new AssertionError("Bad CRC accepted");}
   catch(ArchiveDataFailure expected){ok(expected.getMessage().contains("CRC")&&expected.getMessage().contains("FILE2.TXT"),"Bad CRC remains an error and names failed member");}
   ByteArrayOutputStream validFolder=new ByteArrayOutputStream();
   FilesUtil.copyFolderFile(new ByteArrayInputStream(new byte[4]),validFolder,4);
   ok(validFolder.size()==4,"Folder provider exact declared size accepted");
   try{FilesUtil.copyFolderFile(new ByteArrayInputStream(new byte[2]),new ByteArrayOutputStream(),4);throw new AssertionError("Truncated folder copy accepted");}
   catch(IOException expected){ok(expected.getMessage().contains("2 / 4"),"Truncated folder copy rejected with byte counts");}
   try{FilesUtil.copyFolderFile(new ByteArrayInputStream(new byte[5]),new ByteArrayOutputStream(),4);throw new AssertionError("Oversize folder copy accepted");}
   catch(IOException expected){ok(true,"Oversize folder data rejected");}
   try{FilesUtil.trySeekableRar(brokenDirect,recovered,null);throw new AssertionError("Unsafe retry over extracted files accepted");}catch(ArchiveHeaderFailure expected){ok(true,"RAR fallback will not retry over nonempty destination");}
   for(String name:new String[]{"rar4-password-junrar.rar","rar5-password-junrar.rar","rar4-encrypted-junrar.rar","rar5-encrypted-junrar.rar"}){
    File rar=new File(fixtures,name);
    password(()->RarGameImport.extract(rar,out(work,name+"-none"),null),false,name+" correctly requests password");
    password(()->RarGameImport.extract(rar,out(work,name+"-wrong"),"incorrect".toCharArray()),true,name+" correctly rejects wrong password");
    File dest=out(work,name+"-correct");RarGameImport.extract(rar,dest,"junrar".toCharArray());
    ok(new File(dest,"file1.txt").isFile()&&new File(dest,"file1.txt").length()==6,name+" correct password extracts expected file");
   }
   try{ArchivePath.requireSpace(4294967295L,4607286606L,"giải nén RAR");throw new AssertionError("Insufficient space accepted");}
   catch(IOException expected){ok(expected.getMessage().contains("4607286606"),"Large RAR disk-space check uses 64-bit sizes");}
   ArchivePath.requireSpace(0,4607286606L,"giải nén RAR");
   ArchivePath.requireSpace(4607286606L,4607286606L,"giải nén RAR");
   ok(true,"Unknown or sufficient available storage does not block RAR");
   File seven=new File(fixtures,"protected.7z");
   password(()->SevenZip.extract(seven,out(work,"7z-no-password"),null),false,"7z AES requires password");
   password(()->SevenZip.extract(seven,out(work,"7z-wrong"),"incorrect".toCharArray()),true,"7z AES rejects wrong password");
   File sevenDest=out(work,"7z-correct");ProgressTrace protectedTrace=new ProgressTrace();protectedTrace.run(()->SevenZip.extract(seven,sevenDest,pw));protectedTrace.known(size(sevenDest),"7z AES");
   ok(Arrays.equals(Files.readAllBytes(new File(fixtures,"yuri-fixture.txt").toPath()),Files.readAllBytes(new File(sevenDest,"yuri-fixture.txt").toPath())),"7z AES correct password extracts identical bytes");
   // Generate a highly compressible multi-entry 7z. Header total must be
   // original output bytes, not compressed file size or number of files.
   File large7z=new File(work,"generated.7z"),first=new File(work,"first.bin"),second=new File(work,"second.bin");
   byte[] firstBytes=new byte[128*1024],secondBytes=new byte[1536*1024];Arrays.fill(firstBytes,(byte)42);Arrays.fill(secondBytes,(byte)17);
   Files.write(first.toPath(),firstBytes);Files.write(second.toPath(),secondBytes);
   try(SevenZOutputFile z=new SevenZOutputFile(large7z)){
    SevenZArchiveEntry e=z.createArchiveEntry(first,"fixture/first.bin");z.putArchiveEntry(e);z.write(firstBytes);z.closeArchiveEntry();
    e=z.createArchiveEntry(second,"fixture/second.bin");z.putArchiveEntry(e);z.write(secondBytes);z.closeArchiveEntry();
   }
   long uncompressed=first.length()+second.length();
   ok(large7z.length()<uncompressed,"Synthetic 7z compressed bytes differ from true output total");
   ProgressTrace sevenTrace=new ProgressTrace();File large7zDest=out(work,"generated-7z-out");
   sevenTrace.run(()->SevenZip.extract(large7z,large7zDest));sevenTrace.known(uncompressed,"Multi-entry 7z");
   ok(sevenTrace.percents.stream().anyMatch(p->p>0&&p<100),"7z reports real intermediate extraction percentage");
   ok(size(large7zDest)==uncompressed,"7z extracted byte total matches files");
   // Verify the generic 0..100 label never lies: verified finish is required.
   ProgressTrace late=new ProgressTrace();late.run(()->{ImportProgress.expect(1000);ImportProgress.bytes(999);ok(late.progress.percent()==99,"999/1000 bytes never rounds to 100");ImportProgress.bytes(1);ok(late.progress.percent()==99,"Await CRC/complete before reporting 100");ImportProgress.finish();});late.known(1000,"Validated completion");
   ProgressTrace reset=new ProgressTrace();reset.run(()->{ImportProgress.expect(1);ImportProgress.bytes(1);ImportProgress.finish();reset.progress.phase("Nhận diện engine");});
   ok(reset.progress.expected==-1&&reset.progress.percent()==-1,"New phase clears stale 100% denominator");
   // APK counts only selected extracted game assets, not manifest/DEX/other entries.
   File apk=new File(work,"fixture.apk");long apkExpected=0;
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(apk))){
    for(String name:new String[]{"AndroidManifest.xml","classes.dex","assets/notgame/file.bin","assets/www/index.html","assets/www/js/rpg_core.js","assets/www/data/System.json"}){
     byte[] payload=name.getBytes(java.nio.charset.StandardCharsets.UTF_8);z.putNextEntry(new ZipEntry(name));z.write(payload);z.closeEntry();if(name.startsWith("assets/www/"))apkExpected+=payload.length;
    }
   }
   ProgressTrace apkTrace=new ProgressTrace();File apkDest=out(work,"apk");apkTrace.run(()->ApkGameImport.extract(apk,apkDest));apkTrace.known(apkExpected,"APK selected assets");
   ok(size(apkDest)==apkExpected,"Non-game APK content excluded from denominator and extraction");
   // Large ordinary ZIP, both paths produce byte-identical output. A timing
   // is evidence, not a portable device-performance assertion.
   File medium=new File(work,"medium.zip");byte[] block=new byte[1024*1024];new Random(402).nextBytes(block);
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(medium))){z.setLevel(1);for(int i=0;i<64;i++){z.putNextEntry(new ZipEntry("game/"+i+".bin"));z.write(block);z.closeEntry();}}
   File slow=out(work,"stream"),fast=out(work,"seekable");long before=System.nanoTime();
   ProgressTrace streamTrace=new ProgressTrace();streamTrace.run(()->{try(InputStream in=new FileInputStream(medium)){FilesUtil.unzip(in,slow);}});
   long stream=System.nanoTime()-before;before=System.nanoTime();
   ProgressTrace zipTrace=new ProgressTrace();zipTrace.run(()->FastZipGameImport.extract(medium,fast));long direct=System.nanoTime()-before;
   streamTrace.unknown("Non-seekable streaming ZIP");zipTrace.known(64L*block.length,"Seekable ZIP");
   for(int i=0;i<64;i++){File a=new File(slow,"game/"+i+".bin"),b=new File(fast,"game/"+i+".bin");if(!Arrays.equals(Files.readAllBytes(a.toPath()),Files.readAllBytes(b.toPath())))throw new AssertionError("ZIP bytes differ");}
   ok(true,"64 MiB ZIP streaming and direct seekable output match");
   System.out.printf(Locale.ROOT,"BENCH host: stream %.3fs; seekable %.3fs; %.2fx%n",stream/1e9,direct/1e9,(double)stream/direct);
   File evil=new File(work,"evil.zip");try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(evil))){z.putNextEntry(new ZipEntry("../outside"));z.write(1);z.closeEntry();}
   try{FastZipGameImport.extract(evil,out(work,"evil-stage"));throw new AssertionError("ZIP traversal accepted");}catch(IOException expected){ok(!new File(work,"outside").exists(),"Fast ZIP traversal rejected");}
   ImportProgress p=new ImportProgress(x->{});p.cancelled=true;ImportProgress.CURRENT.set(p);
   try{FastZipGameImport.extract(medium,out(work,"cancelled"));throw new AssertionError("cancel ignored");}catch(InterruptedIOException e){ok(true,"Fast ZIP cancellation preserved");}finally{ImportProgress.CURRENT.remove();}
   Arrays.fill(pw,'\0');System.out.println("TOTAL ARCHIVE PASS: "+n);
  }finally{FilesUtil.remove(work);}
 }
}
