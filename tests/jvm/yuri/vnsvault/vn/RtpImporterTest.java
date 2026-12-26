package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
public class RtpImporterTest {
 static void ok(boolean b,String desc){if(!b)throw new AssertionError(desc);System.out.println("PASS "+desc);}
 static void write(File file,String text)throws IOException{file.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(file)){out.write(text.getBytes(StandardCharsets.UTF_8));}}
 static RtpImporter.Session session(){return new RtpImporter.Session((msg,p)->{});}
 interface Work{void run()throws Exception;}
 static void reject(Work w,String desc)throws Exception{try{w.run();throw new AssertionError("Accepted "+desc);}catch(IOException e){System.out.println("PASS "+desc);}}
 static File zip(File file,String... names)throws Exception{try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(file))){for(String name:names){z.putNextEntry(new ZipEntry(name));z.write("fixture".getBytes(StandardCharsets.UTF_8));z.closeEntry();}}return file;}
 public static void main(String[] args)throws Exception{
  File temp=Files.createTempDirectory("yuri-rtp-test").toFile();
  try{
   File source=new File(temp,"downloads/RTP/RPGVXAce");
   write(new File(source,"graphics/characters/Hero.png"),"graphic");write(new File(source,"audio/bgm/Theme.ogg"),"sound");write(new File(source,"Setup.exe"),"not an asset");
   File base=new File(temp,"private/RTP"),target=new File(base,"RPGVXAce");
   write(new File(target,"Graphics/Old.png"),"old");
   List<Integer> percents=new ArrayList<>();List<String> msgs=new ArrayList<>();
   RtpImporter.Session active=new RtpImporter.Session((message,percent)->{msgs.add(message);percents.add(percent);});
   RtpImporter.Result result=RtpImporter.install(RtpImporter.local(new File(temp,"downloads")),base,2,active);
   ok(result.path.equals(target)&&result.files==2&&result.bytes==12&&result.hasAudio,"Nested local RTP copied into exact mkxp launch folder");
   ok(new File(target,"Graphics/Characters/Hero.png").isFile()&&new File(target,"Audio/BGM/Theme.ogg").isFile(),"Case-insensitive resource category canonicalized");
   ok(!new File(target,"Setup.exe").exists()&&!new File(target,"Graphics/Old.png").exists(),"Only resource files replace prior complete RTP");
   ok(percents.contains(0)&&percents.contains(100)&&active.committed,"Known-size progress reaches 100 only after validated copy");
   ok(msgs.stream().anyMatch(x->x.contains("2 tệp")),"Real completed file count reported");
   File invalid=new File(temp,"empty");write(new File(invalid,"Graphics/README.txt"),"oops");
   reject(()->RtpImporter.install(RtpImporter.local(invalid),base,2,session()),"Empty Graphics RTP rejected before replacing target");
   ok(new File(target,"Graphics/Characters/Hero.png").isFile(),"Invalid source leaves prior installed RTP unchanged");
   reject(()->RtpImporter.install(RtpImporter.local(source),base,1,session()),"Wrong RTP type rejected");
   File game=new File(temp,"game");write(new File(game,"Graphics/Hero.png"),"asset");write(new File(game,"Game.ini"),"[Game]");
   reject(()->RtpImporter.install(RtpImporter.local(game),base,2,session()),"Actual game folder not mistaken for RTP");
   RtpImporter.Session[] holder={null};holder[0]=new RtpImporter.Session((message,percent)->{if(percent==0)holder[0].cancel();});
   reject(()->RtpImporter.install(RtpImporter.local(source),base,2,holder[0]),"Cancel staged copy before commit");
   ok(new File(target,"Graphics/Characters/Hero.png").isFile()&&base.listFiles(f->f.getName().startsWith(".rtp-stage-")).length==0,"Cancellation retains old RTP and removes incomplete stage");
   File archive=zip(new File(temp,"xp.zip"),"RTP/Standard/Graphics/Characters/Actor1.png","RTP/Standard/Audio/SE/Hit.wav","RTP/Standard/Setup.exe");
   try(RtpImporter.ZipTree tree=new RtpImporter.ZipTree(archive,session())){
    RtpImporter.Result xp=RtpImporter.install(tree.root,base,0,session());
    ok(xp.files==2&&new File(base,"Standard/Graphics/Characters/Actor1.png").isFile(),"ZIP RTP recognized and installed with resource paths");
   }
   File attack=zip(new File(temp,"bad.zip"),"RPGVX/Graphics/A.png","../outside.txt");
   reject(()->{try(RtpImporter.ZipTree ignored=new RtpImporter.ZipTree(attack,session())){}},"ZIP traversal rejected without extracting");
   ok(!new File(temp,"outside.txt").exists(),"No archive write outside staging");
   File previous=new File(base,".RPGVX.previous-abcd");write(new File(previous,"Graphics/Recovered.png"),"prior");RtpImporter.recover(base,1);
   ok(new File(base,"RPGVX/Graphics/Recovered.png").isFile(),"Interrupted install recovers prior RTP");
   reject(()->RtpImporter.commit(new File(temp,"missing"),target,new File(base,"backup")),"Bad staging denied at commit");
   ok(new File(target,"Graphics/Characters/Hero.png").isFile(),"Failed commit does not delete previous RTP");
   ByteArrayInputStream input=new ByteArrayInputStream("zip data fixture".getBytes(StandardCharsets.UTF_8));File spool=new File(temp,"spool.zip");List<Integer> spoolPercent=new ArrayList<>();
   RtpImporter.spool(input,spool,-1,new RtpImporter.Session((m,p)->spoolPercent.add(p)));
   ok(spool.length()>0&&spoolPercent.contains(-1),"Unknown archive size uses byte progress without fake percent");
   System.out.println("RTP import checks passed");
  }finally{FilesUtil.remove(temp);}
 }
}
