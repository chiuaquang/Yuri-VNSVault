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
}
