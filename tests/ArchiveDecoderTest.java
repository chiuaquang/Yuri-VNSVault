package yuri.vnsvault.vn;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;
public final class ArchiveDecoderTest {
 static int n;
 static void ok(boolean value,String text){if(!value)throw new AssertionError(text);System.out.println("PASS "+text);n++;}
 interface Run {void run()throws Exception;}
 static void password(Run r,boolean retry,String text)throws Exception{try{r.run();throw new AssertionError(text+" was accepted");}catch(ArchivePasswordRequired e){ok(e.retry==retry,text);}}
 static File out(File base,String name)throws IOException{File f=new File(base,name);if(!f.mkdir())throw new IOException("fixture directory");return f;}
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
    File dest=out(work,method+"-correct");EncryptedZipGameImport.extract(encrypted,dest,pw);
    ok(Arrays.equals(Files.readAllBytes(plain.toPath()),Files.readAllBytes(new File(dest,"plain.txt").toPath())),method+" correct password extracts identical bytes");
   }
   for(String name:new String[]{"rar4.rar","rar5.rar"}){
    File dest=out(work,name+"-plain");RarGameImport.extract(new File(fixtures,name),dest,null);
    ok(dest.list()!=null&&dest.list().length>0,name+" ordinary RAR opens without password");
   }
   for(String name:new String[]{"rar4-password-junrar.rar","rar5-password-junrar.rar","rar4-encrypted-junrar.rar","rar5-encrypted-junrar.rar"}){
    File rar=new File(fixtures,name);
    password(()->RarGameImport.extract(rar,out(work,name+"-none"),null),false,name+" correctly requests password");
    password(()->RarGameImport.extract(rar,out(work,name+"-wrong"),"incorrect".toCharArray()),true,name+" correctly rejects wrong password");
    File dest=out(work,name+"-correct");RarGameImport.extract(rar,dest,"junrar".toCharArray());
    ok(new File(dest,"file1.txt").isFile()&&new File(dest,"file1.txt").length()==6,name+" correct password extracts expected file");
   }
   File seven=new File(fixtures,"protected.7z");
   password(()->SevenZip.extract(seven,out(work,"7z-no-password"),null),false,"7z AES requires password");
   password(()->SevenZip.extract(seven,out(work,"7z-wrong"),"incorrect".toCharArray()),true,"7z AES rejects wrong password");
   File sevenDest=out(work,"7z-correct");SevenZip.extract(seven,sevenDest,pw);
   ok(Arrays.equals(Files.readAllBytes(new File(fixtures,"yuri-fixture.txt").toPath()),Files.readAllBytes(new File(sevenDest,"yuri-fixture.txt").toPath())),"7z AES correct password extracts identical bytes");
   // Large ordinary ZIP, both paths produce byte-identical output. A timing
   // is evidence, not a portable device-performance assertion.
   File medium=new File(work,"medium.zip");byte[] block=new byte[1024*1024];new Random(402).nextBytes(block);
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(medium))){z.setLevel(1);for(int i=0;i<64;i++){z.putNextEntry(new ZipEntry("game/"+i+".bin"));z.write(block);z.closeEntry();}}
   File slow=out(work,"stream"),fast=out(work,"seekable");long before=System.nanoTime();
   try(InputStream in=new FileInputStream(medium)){FilesUtil.unzip(in,slow);}
   long stream=System.nanoTime()-before;before=System.nanoTime();FastZipGameImport.extract(medium,fast);long direct=System.nanoTime()-before;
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
