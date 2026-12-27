package yuri.vnsvault.vn;
import java.io.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;
public final class RtpInnoExtractorTest {
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("yuri-inno-warning-test").toFile();
  try{
   File bin=new File(root,"libyrtp_inno.so"),fake=new File(root,"xp_rtp104e.exe"),out=new File(root,"resources");out.mkdirs();
   String runner="#!/bin/sh\nextract=0\nfor arg in \"$@\"; do [ \"$arg\" = --extract ] && extract=1; done\necho 'Warning: optional installer metadata' >&2\nprintf '3 APP/Graphics/Characters/Hero.png\\n3 App/Audio/SE/Click.wav\\n'\nif [ \"$extract\" = 1 ]; then mkdir -p app/graphics/Characters app/audio/SE; printf abc > app/graphics/Characters/hero.png; printf def > app/audio/SE/click.wav; fi\n";
   Files.write(bin.toPath(),runner.getBytes(StandardCharsets.UTF_8));if(!bin.setExecutable(true))throw new IOException("cannot mark fixture executable");
   Files.write(fake.toPath(),new byte[]{77,90});
   new RtpInnoExtractor(root).extract(fake,out,new RtpImporter.Session((msg,pct)->{}));
   if(!new File(out,"app/graphics/Characters/hero.png").isFile()||!new File(out,"app/audio/SE/click.wav").isFile())throw new AssertionError("valid entries rejected");
   System.out.println("PASS RTP XP/VX Inno warning and case-normalized extracted files match verified resource list");
   // Actual xp_rtp104e.exe prints app/Graphics/Pictures/ first, without a size.
   // Model the real decoder output including mixed case and an explicit empty directory.
   String xpRunner=runner.replace("printf '3 APP/Graphics/Characters/Hero.png", "printf 'APP/Graphics/Pictures/\\nAPP/Graphics/123 Empty/\\n3 APP/Graphics/Characters/Hero.png")
    .replace("app/graphics/Characters app/audio/SE", "app/graphics/Characters app/audio/SE app/graphics/Pictures 'app/graphics/123 Empty'");
   Files.write(bin.toPath(),xpRunner.getBytes(StandardCharsets.UTF_8));
   File installed=new File(root,"installed");installed.mkdirs();
   RtpImporter.Result realEntry=RtpImporter.installArchive(fake,fake.getName(),installed,0,new RtpImporter.Session((msg,pct)->{}),new RtpInnoExtractor(root));
   if(realEntry.files!=2||!realEntry.hasAudio||!new File(realEntry.path,"Graphics/Characters/hero.png").isFile()||!new File(realEntry.path,"Audio/SE/click.wav").isFile())throw new AssertionError("XP explicit directory rows failed the import entry point");
   System.out.println("PASS XP RTP explicit directory rows without sizes, including spaces, import through installArchive");
   // Refuse traversal before starting extraction. Old RTP must remain intact.
   String unsafe=xpRunner.replace("APP/Graphics/Pictures/", "APP/Graphics/../../escape/");
   Files.write(bin.toPath(),unsafe.getBytes(StandardCharsets.UTF_8));
   reject(fake,installed,root,"không an toàn");
   if(!new File(realEntry.path,"Graphics/Characters/hero.png").isFile())throw new AssertionError("previous RTP removed on malformed directory");
   System.out.println("PASS XP RTP unsafe directory row rejected before extraction, previous RTP retained");
   String collision=xpRunner.replace("APP/Graphics/Pictures/", "APP/Graphics/Characters/Hero.png/");
   Files.write(bin.toPath(),collision.getBytes(StandardCharsets.UTF_8));
   reject(fake,installed,root,"bị trùng");
   System.out.println("PASS XP RTP file/directory collision rejected");
   String absent=xpRunner.replace("app/graphics/Pictures 'app/graphics/123 Empty'", "'app/graphics/123 Empty'");
   Files.write(bin.toPath(),absent.getBytes(StandardCharsets.UTF_8));
   reject(fake,installed,root,"Thiếu thư mục");
   System.out.println("PASS XP RTP missing explicitly declared directory rejected, previous RTP retained");
   Files.write(bin.toPath(),"#!/bin/sh\necho 'Unsupported installer format (test)' >&2\nexit 8\n".getBytes(StandardCharsets.UTF_8));File fail=new File(root,"fail");fail.mkdirs();
   try{new RtpInnoExtractor(root).extract(fake,fail,new RtpImporter.Session((msg,pct)->{}));throw new AssertionError("failed decoder accepted");}catch(IOException e){
    if(!e.getMessage().contains("mã 8")||!e.getMessage().contains("Unsupported installer format"))throw new AssertionError(e.getMessage());
    System.out.println("PASS RTP genuine decoder error remains failure with specific diagnostics");
   }
  }finally{FilesUtil.remove(root);}
 }
 private static void reject(File fake,File base,File binDir,String reason)throws Exception{
  try{RtpImporter.installArchive(fake,fake.getName(),base,0,new RtpImporter.Session((m,p)->{}),new RtpInnoExtractor(binDir));throw new AssertionError("malformed installer accepted");}
  catch(IOException e){if(!e.getMessage().contains(reason))throw new AssertionError(e.getMessage());}
  if(!new File(base,"Standard/Graphics/Characters/hero.png").isFile())throw new AssertionError("previous RTP missing");
 }
}
