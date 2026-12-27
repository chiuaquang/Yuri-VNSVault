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
   Files.write(bin.toPath(),"#!/bin/sh\necho 'Unsupported installer format (test)' >&2\nexit 8\n".getBytes(StandardCharsets.UTF_8));File fail=new File(root,"fail");fail.mkdirs();
   try{new RtpInnoExtractor(root).extract(fake,fail,new RtpImporter.Session((msg,pct)->{}));throw new AssertionError("failed decoder accepted");}catch(IOException e){
    if(!e.getMessage().contains("mã 8")||!e.getMessage().contains("Unsupported installer format"))throw new AssertionError(e.getMessage());
    System.out.println("PASS RTP genuine decoder error remains failure with specific diagnostics");
   }
  }finally{FilesUtil.remove(root);}
 }
}
