package yuri.vnsvault.godot3;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.SystemClock;
import android.os.Bundle;
import android.system.Os;
import android.util.Log;
import android.view.WindowManager;
import android.view.KeyEvent;
import java.util.function.Consumer;
import yuri.vnsvault.shared.GodotRuntimeOverlay;
import yuri.vnsvault.shared.GodotRuntimeMetrics;
import android.widget.FrameLayout;
import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;
import org.godotengine.godot.Godot;
import org.godotengine.godot.GodotHost;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;
import yuri.vnsvault.shared.GodotSessionStore;

/** Dedicated :game process; only explicit, validated internal PCK paths reach engine. */
public final class PlayActivity extends FragmentActivity implements GodotHost {
 private static yuri.vnsvault.shared.GodotSaveArchive.Lease saveLease;
 private Godot fragment;private List<String> command=Collections.emptyList();
 private FrameLayout root;
 private GodotRuntimeOverlay runtimeOverlay;
 private boolean resumed,mainLoopReady;
 private final long created=SystemClock.elapsedRealtime();
 private GodotSessionStore.Session session;private volatile String stage="ACTIVITY";
 private synchronized void record(String code){if(session!=null)session.append(SystemClock.elapsedRealtime()-created,code);}
 private synchronized void checkpoint(String code){stage=code;record(code);}
 private static String exceptionType(Throwable t){String s=t.getClass().getSimpleName();return s.matches("[A-Za-z0-9_$]{1,64}")?s:"Exception";}
 private static String frame(Throwable t){
  for(int depth=0;depth<4&&t!=null;depth++,t=t.getCause())for(StackTraceElement f:t.getStackTrace()){
   String c=f.getClassName(),m=f.getMethodName();
   if((c.startsWith("yuri.vnsvault.godot3.")||c.startsWith("org.godotengine.godot.")||c.startsWith("android.")||c.startsWith("androidx."))&&c.matches("[A-Za-z0-9_.$]{1,150}")&&m.matches("[A-Za-z0-9_.$<>]{1,80}"))return c+"."+m+":"+Math.max(0,f.getLineNumber());
  }
  return "NO_ENGINE_FRAME";
 }
 private void copyDiagnostics(){
  try{String id=getIntent().getStringExtra("game_id");GodotSessionStore.Record r=GodotSessionStore.last(getFilesDir(),id,null);
   byte[] bytes=GodotSessionStore.report(getFilesDir(),id,r,"3.6.3","EXIT UNKNOWN");
   ClipboardManager c=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
   if(c!=null&&bytes!=null)c.setPrimaryClip(ClipData.newPlainText("Godot",new String(bytes,java.nio.charset.StandardCharsets.UTF_8)));
  }catch(Exception ignored){}
 }

 private static File below(File root,String name)throws IOException{
  File f=new File(root,name);if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("Đường dẫn riêng không hợp lệ");return f;
 }
 @Override public void onCreate(Bundle saved){
  // Do not restore a fragment with stale pack/session state after process death.
  try{session=GodotSessionStore.begin(getFilesDir(),getIntent().getStringExtra("game_id"),android.os.Process.myPid(),android.os.Build.VERSION.SDK_INT,System.currentTimeMillis());}catch(Exception ignored){}
  checkpoint("ACTIVITY");
  super.onCreate(null);
  try{
   checkpoint("VALIDATE_CACHE");Intent i=getIntent();String id=i.getStringExtra("game_id"),fp=i.getStringExtra("fingerprint"),name=i.getStringExtra("main_pack");
   if(id==null||!UUID.fromString(id).toString().equals(id)||fp==null||!fp.matches("[0-9a-f]{64}")||!GodotPck.validName(name))throw new IOException("Phiên Godot không hợp lệ");
   saveLease=yuri.vnsvault.shared.GodotSaveArchive.acquire(getFilesDir(),id);
   yuri.vnsvault.shared.GodotSaveArchive.recoverIfPresent(getFilesDir(),id);
   File game=below(below(getFilesDir().getCanonicalFile(),"games"),id);
   File packs=below(below(game,"packs"),fp);File main=below(packs,name),user=below(game,"userdata");
   if(!packs.isDirectory()||!user.isDirectory()||!GodotPck.inspect3(main).project)throw new IOException("Thiếu PCK hoặc thư mục riêng");
   try{yuri.vnsvault.shared.GodotSaveArchive.rememberLaunchRoot(getFilesDir(),id,"PACK",fp);}catch(IOException ignored){}
   checkpoint("CACHE_READY");checkpoint("SET_ENVIRONMENT");
   // The native patch freezes these private paths before game code is initialized.
   Os.setenv("YURI_GODOT_EXECUTABLE_HINT",main.getAbsolutePath(),true);
   Os.setenv("YURI_GODOT_USER_DIR",user.getAbsolutePath(),true);
   command=Arrays.asList("--path",packs.getAbsolutePath(),"--main-pack",main.getAbsolutePath());
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   immersive();
   root=new FrameLayout(this);FrameLayout content=new FrameLayout(this);content.setId(0x72690001);root.addView(content,new FrameLayout.LayoutParams(-1,-1));setContentView(root);checkpoint("WINDOW_CREATED");
   checkpoint("CREATE_ENGINE");fragment=new Godot();checkpoint("FRAGMENT_CREATED");checkpoint("NATIVE_SETUP");getSupportFragmentManager().beginTransaction().replace(content.getId(),fragment).setPrimaryNavigationFragment(fragment).commitNow();checkpoint("FRAGMENT_ATTACHED");initRuntimeOverlay(id);
   getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){showRuntimeMenu();}});
  }catch(Exception|LinkageError e){record("ERROR "+stage+" "+exceptionType(e)+" "+frame(e));new AlertDialog.Builder(this).setTitle("Godot 3 Beta").setMessage("Không khởi tạo được PCK. Hãy mở lại từ Yuri hoặc sao chép nhật ký để báo lỗi.").setNeutralButton("Sao chép nhật ký",(d,w)->{copyDiagnostics();finish();}).setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()).show();}
 }
 private void initRuntimeOverlay(String id){
  try{
   runtimeOverlay=new GodotRuntimeOverlay(this,root,id,new GodotRuntimeOverlay.Host(){
    public boolean key(KeyEvent e){if(fragment==null||fragment.getRenderView()==null)return false;
     org.godotengine.godot.input.GodotInputHandler input=fragment.getRenderView().getInputHandler();
     return e.getAction()==KeyEvent.ACTION_DOWN?input.onKeyDown(e.getKeyCode(),e):input.onKeyUp(e.getKeyCode(),e);
    }
    public void sampleFrames(Consumer<GodotRuntimeOverlay.FrameSample> result){
     if(fragment==null){result.accept(new GodotRuntimeOverlay.FrameSample(-1,0));return;}
     fragment.runOnRenderThread(()->{long n=-1;try{n=GodotRuntimeMetrics.framesDrawn();}catch(RuntimeException|LinkageError ignored){}result.accept(new GodotRuntimeOverlay.FrameSample(n,SystemClock.elapsedRealtimeNanos()));});
    }
   });
   runtimeOverlay.setMenuAction(this::showRuntimeMenu);
  }catch(RuntimeException|LinkageError e){runtimeOverlay=null;Log.w("YuriGodot3","Optional Godot controls unavailable");}
 }
 private void updateOverlayActive(){if(runtimeOverlay!=null)runtimeOverlay.setActive(mainLoopReady&&resumed&&hasWindowFocus()&&!isFinishing()&&!isDestroyed());}
 private void exitGame(){if(runtimeOverlay!=null)runtimeOverlay.setActive(false);checkpoint("USER_REQUESTED_EXIT");finish();}
 private void showRuntimeMenu(){
  if(runtimeOverlay!=null){if(runtimeOverlay.isEditing()){runtimeOverlay.finishEditing();return;}runtimeOverlay.showMenu(this::copyDiagnostics,this::exitGame);return;}
  new AlertDialog.Builder(this).setTitle("Thoát Godot?").setMessage("Dữ liệu lưu riêng của trò chơi sẽ được giữ. Hãy lưu trong game trước khi thoát.").setNeutralButton("Sao chép nhật ký",(d,w)->copyDiagnostics()).setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(d,w)->exitGame()).show();
 }
 private void immersive(){
  if(android.os.Build.VERSION.SDK_INT>=30){
   android.view.WindowInsetsController controller=getWindow().getInsetsController();
   if(controller!=null){controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);controller.hide(android.view.WindowInsets.Type.systemBars());}
  }else getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|android.view.View.SYSTEM_UI_FLAG_FULLSCREEN|android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
 }
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);updateOverlayActive();if(focus&&fragment!=null)immersive();}
 @Override public List<String> getCommandLine(){return command;}
 @Override public void onGodotMainLoopStarted(){checkpoint("MAIN_LOOP_STARTED");Log.i("YuriGodot3","Godot main loop started");runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()){mainLoopReady=true;updateOverlayActive();}});}
 @Override public void onGodotForceQuit(Godot g){checkpoint("ENGINE_REQUESTED_EXIT");runOnUiThread(()->{if(runtimeOverlay!=null)runtimeOverlay.setActive(false);finish();});}
 @Override public void onGodotRestartRequested(Godot g){checkpoint("ENGINE_REQUESTED_RESTART");runOnUiThread(()->{if(runtimeOverlay!=null)runtimeOverlay.setActive(false);finish();});}
 @Override public int onNewGodotInstanceRequested(String[] args){return -1;}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);new AlertDialog.Builder(this).setMessage("Đóng phiên Godot hiện tại trước khi mở game khác.").setPositiveButton("OK",null).show();}
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(fragment!=null)fragment.onActivityResult(requestCode,resultCode,data);}
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(fragment!=null)fragment.onRequestPermissionsResult(code,permissions,results);}
 @Override public boolean onGodotForceQuit(int id){return false;}
 @Override protected void onStart(){checkpoint("START");super.onStart();}
 @Override protected void onResume(){checkpoint("RESUME");super.onResume();resumed=true;updateOverlayActive();}
 @Override protected void onPause(){resumed=false;updateOverlayActive();checkpoint("PAUSE");super.onPause();}
 @Override protected void onStop(){if(runtimeOverlay!=null)runtimeOverlay.setActive(false);checkpoint("STOP");super.onStop();}
 @Override protected void onDestroy(){if(runtimeOverlay!=null){runtimeOverlay.close();runtimeOverlay=null;}checkpoint("DESTROY_BEGIN");super.onDestroy();checkpoint("ACTIVITY_DESTROYED");if(isFinishing()){checkpoint("HOST_TERMINATE_REQUEST");android.os.Process.killProcess(android.os.Process.myPid());}}
}
