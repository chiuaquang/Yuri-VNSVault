package yuri.vnsvault.godot47;
import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Looper;
import android.widget.FrameLayout;
import java.io.*;
import java.nio.file.Files;
import java.time.Duration;
import java.util.*;
import org.godotengine.godot.Godot;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class PlayActivityTest {
 static final String FP="0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
 public static class TestHost extends PlayActivity{
  final List<String> calls=new ArrayList<>();
  boolean failNative,callbackInDestroy;
  int finishCount;
  @Override public void finish(){finishCount++;super.finish();}
  @Override Engine newEngine(){calls.add("create");return new Engine(){
   public Godot godot(){return null;}
   public boolean initialize(PlayActivity host,List<String> cmd){
    calls.add("initialize");assertEquals("--main-pack",cmd.get(2));if(cmd.get(3).startsWith("content://"))assertTrue(cmd.get(3).startsWith("content://yuri.vnsvault.godot47net.direct/"));else assertTrue(new File(cmd.get(3)).isFile());
    if(failNative)throw new IllegalStateException("/secret/path/key");
    return true;
   }
   public FrameLayout render(PlayActivity host,FrameLayout view){calls.add("render");assertSame(host,view.getContext());return view;}
   public void start(PlayActivity h){calls.add("start");}
   public void resume(PlayActivity h){calls.add("resume");}
   public void pause(PlayActivity h){calls.add("pause");}
   public void stop(PlayActivity h){calls.add("stop");}
   public void destroy(PlayActivity h){calls.add("destroy");if(callbackInDestroy)h.onGodotForceQuit(null);}
   public void configuration(Configuration c){}
   public void result(int req,int res,Intent i){}
   public void permissions(int req,String[] p,int[] r){}
  };}
  @Override void configureEnvironment(LaunchPlan p){calls.add("environment");if(p.direct!=null){assertNull(p.main);assertTrue(p.alias.toString().startsWith("content://yuri.vnsvault.godot47net.direct/"));assertEquals(0,p.packs.list().length);}else assertTrue(p.main.isFile());assertTrue(p.user.isDirectory());}
  @Override void terminateGameProcess(){calls.add("terminated");}
 }
 static void i32(RandomAccessFile f,int v)throws IOException{f.writeInt(Integer.reverseBytes(v));}
 static void i64(RandomAccessFile f,long v)throws IOException{f.writeLong(Long.reverseBytes(v));}
 static void pack(File f)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){
   r.setLength(0);i32(r,0x43504447);i32(r,4);i32(r,4);i32(r,7);i32(r,2);i32(r,2);i64(r,112);i64(r,116);
   r.seek(112);r.write(new byte[]{'E','C','F','G'});i32(r,1);
   byte[] key="project.binary".getBytes(java.nio.charset.StandardCharsets.UTF_8);i32(r,16);r.write(key);r.write(new byte[16-key.length]);
   i64(r,0);i64(r,4);r.write(new byte[16]);i32(r,0);
  }
 }
 static Intent intent(String id){return new Intent(RuntimeEnvironment.getApplication(),TestHost.class).putExtra("game_id",id).putExtra("fingerprint",FP).putExtra("main_pack","sample.pck");}
 static File stage(String id)throws IOException{
  File game=new File(RuntimeEnvironment.getApplication().getFilesDir(),"games/"+id);
  File packs=new File(game,"packs/"+FP);assertTrue(packs.mkdirs());assertTrue(new File(game,"userdata").mkdirs());
  File pck=new File(packs,"sample.pck");pack(pck);return pck;
 }
 static void settle(){shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));}
 @Test public void stagedPackLaunchesThroughRealActivityLifecycle()throws Exception{
  String id=UUID.randomUUID().toString();File pck=stage(id);byte[] original=Files.readAllBytes(pck.toPath());
  ActivityController<TestHost> controller=Robolectric.buildActivity(TestHost.class,intent(id)).create();
  TestHost host=controller.get();assertTrue(host.calls.isEmpty());
  File origin=new File(host.getFilesDir(),"games/"+id+"/yuri-save-origin-v1");assertEquals("PACK\n"+FP+"\n",new String(Files.readAllBytes(origin.toPath()),java.nio.charset.StandardCharsets.US_ASCII));
  controller.start().resume().visible();settle();
  assertEquals(Arrays.asList("environment","create","initialize","render","start","resume"),host.calls);
  assertTrue(host.diagnosticText().contains("RENDER_READY"));
  host.onGodotSetupCompleted();host.onGodotMainLoopStarted();settle();
  assertTrue(host.diagnosticText().contains("MAIN_LOOP_STARTED"));
  host.getOnBackPressedDispatcher().onBackPressed();
  AlertDialog back=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(back);
  assertNotNull(back.getListView());
  back.getListView().performItemClick(back.getListView().getAdapter().getView(4,null,back.getListView()),4,4);settle();
  android.content.ClipboardManager clipboard=(android.content.ClipboardManager)host.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
  assertNotNull(clipboard.getPrimaryClip());
  assertTrue(clipboard.getPrimaryClip().getItemAt(0).getText().toString().contains("MAIN_LOOP_STARTED"));
  assertFalse(host.isFinishing());
  controller.pause().resume();settle();
  assertEquals(Arrays.asList("environment","create","initialize","render","start","resume","pause","resume"),host.calls);
  controller.pause().stop().destroy();assertTrue(host.calls.contains("destroy"));assertArrayEquals(original,Files.readAllBytes(pck.toPath()));
 }
 @Test public void engineQuitFinishesOnceAndIgnoresLateCallbacks()throws Exception{
  String id=UUID.randomUUID().toString();File pck=stage(id);byte[] original=Files.readAllBytes(pck.toPath());
  ActivityController<TestHost> c=Robolectric.buildActivity(TestHost.class,intent(id)).create();
  TestHost h=c.get();h.callbackInDestroy=true;c.start().resume().visible();settle();
  h.onGodotForceQuit(null);h.onGodotForceQuit(null);h.onGodotRestartRequested(null);settle();
  assertEquals(1,h.finishCount);
  assertEquals(1,h.diagnosticText().split("ENGINE_REQUESTED_EXIT",-1).length-1);
  assertFalse(h.diagnosticText().contains("ENGINE_REQUESTED_RESTART"));
  c.pause().stop().destroy();h.onGodotForceQuit(null);settle();
  assertEquals(1,h.finishCount);
  assertEquals(1,h.diagnosticText().split("ENGINE_REQUESTED_EXIT",-1).length-1);
  assertEquals(1,Collections.frequency(h.calls,"destroy"));
  assertEquals(1,Collections.frequency(h.calls,"terminated"));
  assertTrue(h.diagnosticText().contains("PROCESS_EXIT_REQUESTED"));
  assertArrayEquals(original,Files.readAllBytes(pck.toPath()));
 }
 @Test public void teardownCallbackDoesNotInventEngineQuit()throws Exception{
  String id=UUID.randomUUID().toString();stage(id);
  ActivityController<TestHost> c=Robolectric.buildActivity(TestHost.class,intent(id)).create();
  TestHost h=c.get();h.callbackInDestroy=true;c.start().resume().visible();settle();
  c.pause().stop().destroy();h.onGodotForceQuit(null);settle();
  assertEquals(0,h.finishCount);
  assertFalse(h.diagnosticText().contains("ENGINE_REQUESTED_EXIT"));
  assertEquals(1,Collections.frequency(h.calls,"destroy"));
  assertEquals(1,Collections.frequency(h.calls,"terminated"));
 }
 @Test public void nativeFailureIsRedactedAndCacheRemains()throws Exception{
  String id=UUID.randomUUID().toString();File pck=stage(id);byte[] original=Files.readAllBytes(pck.toPath());
  ActivityController<TestHost> c=Robolectric.buildActivity(TestHost.class,intent(id)).create();TestHost host=c.get();host.failNative=true;
  c.start().resume().visible();settle();
  assertTrue(host.diagnosticText().contains("ERROR NATIVE_SETUP IllegalStateException"));
  assertFalse(host.diagnosticText().contains("/secret/path/key"));assertFalse(host.diagnosticText().contains(pck.getAbsolutePath()));
  assertFalse(host.calls.contains("render"));assertNotNull(ShadowAlertDialog.getLatestAlertDialog());
  assertArrayEquals(original,Files.readAllBytes(pck.toPath()));c.pause().stop().destroy();
 }
 @Test public void nativeDiagnosticFilterRedactsUntrustedLines()throws Exception{
  File root=RuntimeEnvironment.getApplication().getFilesDir();
  File log=NativePackLog.file(root);
  Files.write(log.toPath(),"PACK_MOUNT 100.pck absolute 1 50\nRESOURCE_FAILED ctex aabbccddeeff0011 12\nRESOURCE_PC_PORTABLE_FALLBACK res 1234567890abcdef 0\nPACK_SHORT_READ 100.pck 1000 12\nsecret /data/private/game/path\nRESOURCE_FAILED ctex /absolute/private 12\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  String result=NativePackLog.read(root);
  assertTrue(result.contains("PACK_MOUNT pack absolute 1 50"));
  assertTrue(result.contains("PACK_SHORT_READ pack 1000 12"));
  assertFalse(result.contains("100.pck"));
  assertTrue(result.contains("RESOURCE_FAILED ctex aabbccddeeff0011 12"));
  assertTrue(result.contains("RESOURCE_PC_PORTABLE_FALLBACK res 1234567890abcdef 0"));
  assertFalse(result.contains("/data/private"));assertFalse(result.contains("/absolute/private"));
  assertTrue(log.delete());
 }
 @Test public void directEmbeddedHostUsesAliasAndCreatesNoPackCopy()throws Exception{
  String id=UUID.randomUUID().toString(),token=UUID.randomUUID().toString();
  long offset=(1L<<31)+4096,length=512,whole=offset+length+12;
  Intent i=new Intent(RuntimeEnvironment.getApplication(),TestHost.class).putExtra("game_id",id).putExtra("token",token)
   .putExtra("fingerprint",FP).putExtra("main_pack","fixture.exe").putExtra("embedded_exe",true)
   .putStringArrayListExtra("packs",new ArrayList<>(Collections.singletonList("fixture.exe")))
   .putExtra("sizes",new long[]{whole}).putExtra("embedded_offset",offset).putExtra("embedded_length",length);
  ActivityController<TestHost> c=Robolectric.buildActivity(TestHost.class,i).create();
  TestHost h=c.get();assertTrue(h.diagnosticText().contains("DIRECT_PLAN_READY"));
  c.start().resume().visible();settle();assertEquals(Arrays.asList("environment","create","initialize","render","start","resume"),h.calls);
  File game=new File(RuntimeEnvironment.getApplication().getFilesDir(),"games/"+id);
  assertFalse(new File(game,"packs").exists());assertTrue(new File(game,"userdata").isDirectory());
  assertEquals(0,new File(game,"direct/"+FP).list().length);
  c.pause().stop().destroy();assertTrue(h.calls.contains("destroy"));
 }
 @Test public void wrongRuntimeCacheNeverCreatesEngine()throws Exception{
  String id=UUID.randomUUID().toString();File f=stage(id);
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){r.seek(4);i32(r,3);i32(r,4);i32(r,6);i32(r,3);}
  ActivityController<TestHost> c=Robolectric.buildActivity(TestHost.class,intent(id)).create();
  TestHost h=c.get();assertTrue(h.diagnosticText().contains("ERROR VALIDATE_CACHE IOException"));
  assertTrue(h.calls.isEmpty());c.start().resume().visible();settle();
  assertTrue(h.calls.isEmpty());c.pause().stop().destroy();
 }
 @Test public void missingCacheNeverCreatesEngine(){
  ActivityController<TestHost> c=Robolectric.buildActivity(TestHost.class,intent(UUID.randomUUID().toString())).create();
  TestHost h=c.get();assertTrue(h.diagnosticText().contains("ERROR VALIDATE_CACHE IOException"));
  assertTrue(h.calls.isEmpty());assertNotNull(ShadowAlertDialog.getLatestAlertDialog());
  c.start().resume().visible();settle();assertTrue(h.calls.isEmpty());c.pause().stop().destroy();
 }
 @Test public void cacheWithGameCreatedSaveDirIsReusedAndCorruptRepairPreservesIt()throws Exception{
  String id=UUID.randomUUID().toString();File pck=stage(id),cache=pck.getParentFile();byte[] original=Files.readAllBytes(pck.toPath());
  File save=new File(cache,"Saves/Saves1");assertTrue(save.getParentFile().mkdir());Files.write(save.toPath(),new byte[]{42,8,1});
  ArrayList<String> names=new ArrayList<>(Arrays.asList("sample.pck"));long[] sizes={original.length};
  assertTrue("Valid expected PCK with save directory must be reused",ImportActivity.ready(cache,names,sizes,false));
  assertFalse("Owned import stage must still match exact pack count",ImportActivity.ready(cache,names,sizes,true));
  assertArrayEquals(new byte[]{42,8,1},Files.readAllBytes(save.toPath()));assertArrayEquals(original,Files.readAllBytes(pck.toPath()));
  File exported=new File(RuntimeEnvironment.getApplication().getCacheDir(),"adjacent-"+id+".zip");
  yuri.vnsvault.shared.GodotSaveArchive.Result result=yuri.vnsvault.shared.GodotSaveArchive.exportZip(RuntimeEnvironment.getApplication().getFilesDir(),id,exported,f->yuri.vnsvault.shared.GodotPck.inspect47(f).project);
  assertEquals("PACK_ADJACENT",result.scope);assertEquals(1,result.files);
  try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(exported)){assertNotNull(zip.getEntry("Saves/Saves1"));assertNull(zip.getEntry("sample.pck"));}
  Files.write(pck.toPath(),new byte[original.length]);
  assertFalse("Corrupt expected PCK is correctly rejected",ImportActivity.ready(cache,names,sizes,false));
  File replacement=Files.createTempDirectory(cache.getParentFile().toPath(),"stage-").toFile();Files.write(new File(replacement,"sample.pck").toPath(),original);
  assertTrue(ImportActivity.ready(replacement,names,sizes,true));
  try{yuri.vnsvault.shared.GodotSaveArchive.publishPackCache(replacement,cache,names);fail("Repair must preserve unknown game data");}catch(IOException e){assertEquals("CACHE_HAS_GAME_DATA",e.getMessage());}
  assertArrayEquals(new byte[]{42,8,1},Files.readAllBytes(save.toPath()));assertArrayEquals(new byte[original.length],Files.readAllBytes(pck.toPath()));
  assertTrue("Failed repair retains owned stage for cleanup",replacement.isDirectory());
 }


}
