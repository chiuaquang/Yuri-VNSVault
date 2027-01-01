package yuri.vnsvault.godot47;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;

public class LaunchHistoryTest {
 static void remove(File f){File[] c=f.listFiles();if(c!=null)for(File x:c)remove(x);f.delete();}
 @Test public void earlyCrashSnapshotAndRelaunchPreservePreviousWithoutRawData()throws Exception{
  File root=Files.createTempDirectory("history").toFile();String id=UUID.randomUUID().toString();
  try{
   LaunchHistory.ExitLookup first=(pid,start)->pid==101?new LaunchHistory.Exit(false,"NATIVE_CRASH",5,11,1500):LaunchHistory.Exit.unknown();
   LaunchHistory h=LaunchHistory.begin(root,id,101,1000,37,true,first);
   h.write(Arrays.asList("0ms ACTIVITY","12ms DIRECT_SOURCE_OPEN","20ms NATIVE_SETUP",
    "21ms ERROR NATIVE_SETUP IllegalStateException https://private.example/secret /data/user/0/private",
    "RAW API_KEY=secret"));
   Files.write(NativePackLog.file(h.dir).toPath(),("PACK_MOUNT api_key_123.exe absolute 1 50\nRESOURCE_FAILED ctex aabbccddeeff0011 12\n"+
    "RESOURCE_FAILED ctex /data/private secret\nsecret_url https://private.example/secret\n").getBytes(StandardCharsets.UTF_8));
   String prior=LaunchHistory.snapshot(root,id,first);
   assertTrue(prior.contains("PID 101"));assertTrue(prior.contains("MODE DIRECT_EXE"));
   assertTrue(prior.contains("NATIVE_SETUP"));assertTrue(prior.contains("ANDROID_EXIT NATIVE_CRASH reason=5 status=11 timestamp=1500"));
   assertTrue(prior.contains("PACK_MOUNT pack absolute 1 50"));assertTrue(prior.contains("RESOURCE_FAILED ctex aabbccddeeff0011 12"));
   for(String secret:Arrays.asList("https://","/data/","api_key_123","secret","API_KEY"))assertFalse(prior.contains(secret));
   LaunchHistory.ExitLookup second=(pid,start)->pid==101?first.lookup(pid,start):LaunchHistory.Exit.running();
   LaunchHistory next=LaunchHistory.begin(root,id,102,2000,37,true,second);
   next.write(Arrays.asList("0ms ACTIVITY","20ms DIRECT_PLAN_READY"));
   String previous=LaunchHistory.snapshot(root,id,second);
   assertTrue(previous.contains("PID 101"));assertFalse(previous.contains("PID 102"));assertTrue(previous.contains("ANDROID_EXIT NATIVE_CRASH"));
   assertTrue(LaunchHistory.snapshot(root,id,(pid,start)->LaunchHistory.Exit.unknown()).contains("PID 102"));
   assertTrue(LaunchHistory.snapshot(root,id,(pid,start)->LaunchHistory.Exit.unknown()).contains("SESSION_INCOMPLETE"));
   assertEquals("NO_PREVIOUS_LOG\n",LaunchHistory.snapshot(root,UUID.randomUUID().toString(),first));
   try{LaunchHistory.snapshot(root,"../user",first);fail();}catch(IOException expected){}
  }finally{remove(root);}
 }
 @Test public void normalCleanupRequiresExplicitQuitAndCompletedTeardown()throws Exception{
  File root=Files.createTempDirectory("cleanup-history").toFile();String id=UUID.randomUUID().toString();
  try{
   LaunchHistory.ExitLookup killed=(pid,start)->new LaunchHistory.Exit(false,"SIGNALED",2,9,1500);
   LaunchHistory h=LaunchHistory.begin(root,id,101,1000,37,true,killed);
   h.write(Arrays.asList("0ms ACTIVITY","20ms ENGINE_REQUESTED_EXIT","30ms DESTROY","31ms PROCESS_EXIT_REQUESTED"));
   assertTrue(LaunchHistory.snapshot(root,id,killed).contains("ANDROID_EXIT SELF_CLEANUP reason=2 status=9 timestamp=1500"));
   h.write(Arrays.asList("0ms ACTIVITY","20ms ENGINE_REQUESTED_EXIT","30ms DESTROY"));
   assertTrue(LaunchHistory.snapshot(root,id,killed).contains("ANDROID_EXIT SIGNALED reason=2 status=9"));
   h.write(Arrays.asList("0ms ACTIVITY","30ms DESTROY","31ms PROCESS_EXIT_REQUESTED"));
   assertTrue(LaunchHistory.snapshot(root,id,killed).contains("ANDROID_EXIT SIGNALED reason=2 status=9"));
   h.write(Arrays.asList("0ms ACTIVITY","20ms USER_EXIT_REQUESTED","30ms DESTROY","31ms DESTROY_FAILURE IOException","32ms PROCESS_EXIT_REQUESTED"));
   assertTrue(LaunchHistory.snapshot(root,id,killed).contains("ANDROID_EXIT SIGNALED reason=2 status=9"));
   h.write(Arrays.asList("0ms ACTIVITY","20ms USER_EXIT_REQUESTED","30ms DESTROY","31ms PROCESS_EXIT_REQUESTED"));
   assertTrue(LaunchHistory.snapshot(root,id,(pid,start)->new LaunchHistory.Exit(false,"NATIVE_CRASH",5,11,1500)).contains("ANDROID_EXIT NATIVE_CRASH reason=5 status=11"));
  }finally{remove(root);}
 }
 @Test public void directPerformanceDiagnosticsAreNumericAndPathFree()throws Exception{
  File root=Files.createTempDirectory("performance-history").toFile();String id=UUID.randomUUID().toString();
  try{
   LaunchHistory.ExitLookup exit=(pid,start)->LaunchHistory.Exit.unknown();
   LaunchHistory h=LaunchHistory.begin(root,id,101,1000,37,true,exit);
   Files.write(NativePackLog.file(h.dir).toPath(),("DIRECT_FD_READY\nDIRECT_IO 50 8192 12345678 500 12500000 40\nTEXTURE_DECODE 16 23456789 120\nDECOMP_FALLBACK_COUNT 64\nDIRECT_IO 1 2 /private/path 4 5 6\nTEXTURE_DECODE 1 2 secret\nRESOURCE_FAILED ctex aabbccddeeff0011 12\n").getBytes(StandardCharsets.UTF_8));
   String previous=LaunchHistory.snapshot(root,id,exit);
   assertTrue(previous.contains("DIRECT_FD_READY"));
   assertTrue(previous.contains("DIRECT_IO 50 8192 12345678 500 12500000 40"));
   assertTrue(previous.contains("TEXTURE_DECODE 16 23456789 120"));
   assertTrue(previous.contains("DECOMP_FALLBACK_COUNT 64"));
   assertTrue(previous.contains("RESOURCE_FAILED ctex aabbccddeeff0011 12"));
   assertFalse(previous.contains("private/path"));assertFalse(previous.contains("secret"));
  }finally{remove(root);}
 }
 @Test public void oldReadFloodCannotHideLateErrorsOrFinalSamples()throws Exception{
  File root=Files.createTempDirectory("flood-history").toFile();String id=UUID.randomUUID().toString();
  try{
   LaunchHistory.ExitLookup exit=(pid,start)->LaunchHistory.Exit.unknown();
   LaunchHistory h=LaunchHistory.begin(root,id,101,1000,37,true,exit);
   h.write(Arrays.asList("0ms ACTIVITY","15912ms ENGINE_SETUP_COMPLETED"));
   StringBuilder raw=new StringBuilder("DIRECT_FD_READY\nPACK_MOUNT first.pck absolute 1 50\nPACK_MOUNT second.pck absolute 1 50\n");
   for(int i=1;i<=464;i++)raw.append("DIRECT_IO 1 ").append(i*8192).append(" 4900000 82 4900000 17\n");
   raw.append("TEXTURE_DECODE 16 23456789 120\nRESOURCE_FAILED ctex aabbccddeeff0011 12\n");
   raw.append("RESOURCE_THREAD_REQUEST_FAILED gd aabbccddeeff0012 19\nPACK_SHORT_READ private_game.pck 4096 7\n");
   raw.append("DIRECT_IO 2 4000000 5000000 90 5000000 18\nTEXTURE_DECODE 32 25000000 130\n");
   raw.append("DIRECT_IO 1 2 /private/path 4 5 6\nPACK_LOG_LIMIT\nRESOURCE_ERROR_OVERFLOW_COUNT 17\n");
   raw.append("DIRECT_IO 8 9 1 2 3 4"); // incomplete final write
   Files.write(NativePackLog.file(h.dir).toPath(),raw.toString().getBytes(StandardCharsets.UTF_8));
   String log=LaunchHistory.snapshot(root,id,exit);
   assertEquals(4,log.lines().filter(x->x.startsWith("DIRECT_IO ")).count());
   assertEquals(2,log.lines().filter(x->x.equals("PACK_MOUNT pack absolute 1 50")).count());
   assertFalse(log.contains("first.pck"));assertFalse(log.contains("second.pck"));
   for(String expected:Arrays.asList("DIRECT_FD_READY","15912ms ENGINE_SETUP_COMPLETED","TEXTURE_DECODE 32 25000000 130",
     "RESOURCE_FAILED ctex aabbccddeeff0011 12","RESOURCE_THREAD_REQUEST_FAILED gd aabbccddeeff0012 19","PACK_SHORT_READ pack 4096 7",
     "DIRECT_IO 2 4000000 5000000 90 5000000 18","PACK_LOG_LIMIT","RESOURCE_ERROR_OVERFLOW_COUNT 17"))assertTrue(expected,log.contains(expected));
   assertFalse(log.contains("private_game"));assertFalse(log.contains("/private/path"));assertFalse(log.contains("DIRECT_IO 8 9 1 2 3 4"));
   LaunchHistory next=LaunchHistory.begin(root,id,102,2000,37,true,(pid,start)->pid==101?LaunchHistory.Exit.unknown():LaunchHistory.Exit.running());
   next.write(Arrays.asList("0ms ACTIVITY"));
   String previous=LaunchHistory.snapshot(root,id,(pid,start)->pid==101?LaunchHistory.Exit.unknown():LaunchHistory.Exit.running());
   assertTrue(previous.contains("RESOURCE_FAILED ctex aabbccddeeff0011 12"));assertEquals(4,previous.lines().filter(x->x.startsWith("DIRECT_IO ")).count());
   assertEquals(2,previous.lines().filter(x->x.equals("PACK_MOUNT pack absolute 1 50")).count());
   // All valid code6 phase samples survive compact; duplicate exact error is represented once.
   List<String> compact=NativePackLog.compact(Arrays.asList("DIRECT_IO 1 100 100 1 100 1","DIRECT_IO 2 200 200 2 200 2",
      "DIRECT_IO 3 300 300 3 300 3","RESOURCE_FAILED ctex aabbccddeeff0011 12","RESOURCE_FAILED ctex aabbccddeeff0011 12"));
   assertEquals(4,compact.size());
  }finally{remove(root);}
 }
}
