package yuri.vnsvault.shared;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Pure host persistence/privacy fixtures; never load a native game. */
public final class GodotSessionStoreTest {
 static int checks;
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
 static String text(File root,String id,GodotSessionStore.Record record,String exit)throws Exception{return new String(GodotSessionStore.report(root,id,record,"4.6.3",exit),StandardCharsets.UTF_8);}
 static void erase(File f)throws IOException{if(Files.isDirectory(f.toPath(),LinkOption.NOFOLLOW_LINKS))for(File child:Objects.requireNonNull(f.listFiles()))erase(child);Files.deleteIfExists(f.toPath());}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("godot-diagnostic-fixture").toFile();
  try{
   String id=UUID.randomUUID().toString(),other=UUID.randomUUID().toString();
   check(GodotSessionStore.last(root,id,p->false)==null,"No session reports no log, not fake crash");
   check(!GodotSessionStore.validId("../"+id)&&!GodotSessionStore.validId(id.toUpperCase(Locale.ROOT))&&GodotSessionStore.validId(id),"Canonical UUID only");
   GodotSessionStore.Session first=GodotSessionStore.begin(root,id,111,37,1000L);
   first.append(0,"ACTIVITY");first.append(2,"VALIDATE_CACHE");first.append(8,"NATIVE_SETUP");
   first.append(9,"ERROR NATIVE_SETUP IllegalStateException yuri.vnsvault.godot.PlayActivity.startWhenWindowReady:93");
   first.append(10,"ERROR NATIVE_SETUP /secret/password https://secret.example");
   first.append(11,"game dialogue user data");
   File native1=first.nativeFile();
   Files.write(native1.toPath(),("PACK_MOUNT PRIVATE_NAME.pck absolute 1 50\nPACK_SHORT_READ PRIVATE_NAME.pck 1000 12\nRESOURCE_FAILED ctex aabbccddeeff0011 12\nRESOURCE_FAILED privatekey 1234567890abcdef 4\nsecret /private/game/save\nhttps://example.invalid/secret\n").getBytes(StandardCharsets.UTF_8));
   // Simulate process death: no finish/close callback at all; reconstruct from disk.
   GodotSessionStore.Record old=GodotSessionStore.last(root,id,p->false);
   String r=text(root,id,old,"EXIT CRASH_NATIVE status=11 timestamp=1100");
   check(old.pid==111&&old.start==1000&&r.contains("8ms NATIVE_SETUP")&&r.contains("ERROR NATIVE_SETUP IllegalStateException"),"Early native crash survives without onDestroy");
   check(r.contains("EXIT CRASH_NATIVE status=11 timestamp=1100"),"Matched Android exit metadata is available");
   check(r.contains("PACK_MOUNT pack absolute 1 50")&&r.contains("PACK_SHORT_READ pack")&&r.contains("RESOURCE_FAILED ctex aabbccddeeff0011 12")&&r.contains("RESOURCE_FAILED resource 1234567890abcdef 4"),"Native events preserve codes/hash but redact file names and arbitrary type");
   check(!r.contains("PRIVATE_NAME")&&!r.contains("privatekey")&&!r.contains("/private")&&!r.contains("password")&&!r.contains("https://")&&!r.contains("dialogue")&&!r.contains(id),"No game text, paths, names, UUID or raw messages in report");
   check(text(root,id,old,"EXIT user secret").contains("EXIT UNKNOWN"),"Untrusted exit text cannot be returned");
   GodotSessionStore.Session second=GodotSessionStore.begin(root,id,222,37,2000L);
   second.append(0,"ACTIVITY");second.append(40,"MAIN_LOOP_STARTED");
   GodotSessionStore.Record previous=GodotSessionStore.last(root,id,p->p==222);
   check(previous.pid==111&&previous.end==2000&&text(root,id,previous,"EXIT UNKNOWN").contains("NATIVE_SETUP")&&native1.isFile(),"Previous session retained during next active session");
   check(GodotSessionStore.last(root,id,p->false).pid==222,"After next death latest session returned");
   first.append(99,"USER_REQUESTED_EXIT");check(!text(root,id,GodotSessionStore.last(root,id,p->false),"EXIT UNKNOWN").contains("USER_REQUESTED_EXIT"),"Stale writer cannot overwrite new session");
   GodotSessionStore.Session isolated=GodotSessionStore.begin(root,other,333,36,2500L);
   isolated.append(0,"ACTIVITY");isolated.append(1,"USER_REQUESTED_EXIT");
   check(GodotSessionStore.last(root,other,p->false).pid==333&&!text(root,other,GodotSessionStore.last(root,other,p->false),"EXIT UNKNOWN").contains("MAIN_LOOP_STARTED"),"Different game UUID isolated");
   GodotSessionStore.Session third=GodotSessionStore.begin(root,id,444,37,3000L);
   check(!native1.exists()&&GodotSessionStore.last(root,id,p->p==444).pid==222,"Only current and previous native session files retained");
   third.append(0,"ACTIVITY");for(int i=0;i<300;i++)third.append(i,"RESUME");
   try(RandomAccessFile huge=new RandomAccessFile(third.nativeFile(),"rw")){huge.setLength(96*1024+1);}
   byte[] report=GodotSessionStore.report(root,id,GodotSessionStore.last(root,id,p->false),"3.6.3","EXIT UNKNOWN");
   String bounded=new String(report,StandardCharsets.UTF_8);
   check(report.length<=65536&&bounded.contains("PACK_LOG_LIMIT")&&bounded.startsWith("Yuri Godot 3.6.3 Beta · Android API 37"),"UTF-8 report bounded, oversized native log rejected, correct companion version");
   check(bounded.split("\\n").length<=68,"Milestone history bounded across repeated lifecycle events");
   System.out.println("GodotSessionStoreTest: "+checks+" checks passed");
  }finally{erase(root);}
 }
}
