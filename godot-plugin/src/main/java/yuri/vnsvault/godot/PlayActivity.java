package yuri.vnsvault.godot;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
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
import yuri.vnsvault.shared.GodotSessionStore;

/** Direct Activity host using Godot 4.6.3's officially supported lifecycle API. */
public class PlayActivity extends FragmentActivity implements GodotHost {
 private static final String TAG="YuriGodot";
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final ArrayList<String> checkpoints=new ArrayList<>();
 private final long created=SystemClock.elapsedRealtime();
 private Engine engine;
 private static yuri.vnsvault.shared.GodotSaveArchive.Lease saveLease;
 private LaunchPlan plan;
 private GodotNearbyWatcher nearbyWatcher;
 private FrameLayout content;
 private GodotRuntimeOverlay runtimeOverlay;
 private boolean mainLoopReady;
 private List<String> command=Collections.emptyList();
 private boolean started,resumed,ready,attempted;
 private volatile boolean failed;
 private GodotSessionStore.Session session;private File nativeLog;
 private long deadline;
 private volatile String stage="ACTIVITY";
 private final Runnable begin=this::startWhenWindowReady;

 /* Separate adapter lets a Robolectric Activity test exercise the real path/lifecycle without loading ARM64 JNI. */
 interface Engine {
  Godot godot();
  boolean initialize(PlayActivity host,List<String> command);
  FrameLayout render(PlayActivity host,FrameLayout view);
  void start(PlayActivity host);
  void resume(PlayActivity host);
  void pause(PlayActivity host);
  void stop(PlayActivity host);
  void destroy(PlayActivity host);
  void configuration(Configuration config);
  void result(int request,int result,Intent data);
  void permissions(int request,String[] permissions,int[] results);
  default boolean virtualKey(KeyEvent event){return false;}
  default void frames(Consumer<GodotRuntimeOverlay.FrameSample> result){result.accept(new GodotRuntimeOverlay.FrameSample(-1,0));}
 }
 Engine newEngine(){
  Godot g=Godot.getInstance(this);
  return new Engine(){
   public Godot godot(){return g;}
   public boolean initialize(PlayActivity h,List<String> c){return g.initEngine(h,c,h.getHostPlugins(g));}
   public FrameLayout render(PlayActivity h,FrameLayout v){return g.onInitRenderView(h,v);}
   public void start(PlayActivity h){g.onStart(h);}
   public void resume(PlayActivity h){g.onResume(h);}
   public void pause(PlayActivity h){g.onPause(h);}
   public void stop(PlayActivity h){g.onStop(h);}
   public void destroy(PlayActivity h){g.onDestroy(h);}
   public void configuration(Configuration c){g.onConfigurationChanged(c);}
   public void result(int request,int result,Intent data){g.onActivityResult(request,result,data);}
   public void permissions(int request,String[] p,int[] r){g.onRequestPermissionsResult(request,p,r);}
   public boolean virtualKey(KeyEvent e){if(g.getRenderView()==null)return false;return e.getAction()==KeyEvent.ACTION_DOWN?g.getRenderView().getInputHandler().onKeyDown(e.getKeyCode(),e):g.getRenderView().getInputHandler().onKeyUp(e.getKeyCode(),e);}
   public void frames(Consumer<GodotRuntimeOverlay.FrameSample> result){g.runOnRenderThread(()->{long n=-1;try{n=GodotRuntimeMetrics.framesDrawn();}catch(RuntimeException|LinkageError ignored){}result.accept(new GodotRuntimeOverlay.FrameSample(n,SystemClock.elapsedRealtimeNanos()));});}
  };
 }
 void configureEnvironment(LaunchPlan p)throws Exception{
  nativeLog=session==null?NativePackLog.file(getFilesDir()):session.nativeFile();
  if(nativeLog.exists()&&!nativeLog.delete())throw new IOException("NATIVE_LOG_RESET_FAILED");
  Os.setenv("YURI_GODOT_PACK_DIAG",nativeLog.getAbsolutePath(),true);
  Os.setenv("YURI_GODOT_EXECUTABLE_HINT",p.main.getAbsolutePath(),true);
  Os.setenv("YURI_GODOT_USER_DIR",p.user.getAbsolutePath(),true);
  Os.setenv("YURI_GODOT_PACK_DIR",p.packs.getAbsolutePath(),true);Os.setenv("YURI_GODOT_PRIVATE_FILES",getFilesDir().getCanonicalPath(),true);
  try{Os.setenv("YURI_GODOT_SAVE_TRACE",GodotSaveTrace.begin(getFilesDir(),getIntent().getStringExtra("game_id")).getAbsolutePath(),true);}catch(Exception ignored){try{Os.unsetenv("YURI_GODOT_SAVE_TRACE");}catch(Exception ignoredAgain){}}
  String mirrorToken=getIntent().getStringExtra("nearby_save_token");if(yuri.vnsvault.shared.GodotSaveArchive.validId(mirrorToken))try{nearbyWatcher=new GodotNearbyWatcher(this,getIntent().getStringExtra("game_id"),mirrorToken,p.user,p.packs);nearbyWatcher.start();}catch(RuntimeException ignored){nearbyWatcher=null;}
 }
 @Override public void onCreate(Bundle saved){
  // The native singleton cannot be recreated in an existing :game process.
  // Do not restore any transient state from an older session.
  try{session=GodotSessionStore.begin(getFilesDir(),getIntent().getStringExtra("game_id"),android.os.Process.myPid(),android.os.Build.VERSION.SDK_INT,System.currentTimeMillis());}catch(Exception ignored){}
  checkpoint("ACTIVITY");
  super.onCreate(null);
  try{
   checkpoint("VALIDATE_CACHE");
   Intent i=getIntent();
   saveLease=yuri.vnsvault.shared.GodotSaveArchive.acquire(getFilesDir(),i.getStringExtra("game_id"));
   yuri.vnsvault.shared.GodotSaveArchive.recoverIfPresent(getFilesDir(),i.getStringExtra("game_id"));
   yuri.vnsvault.shared.GodotPhoenixSave.recoverLocked(getFilesDir(),i.getStringExtra("game_id"),getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS));
   plan=LaunchPlan.open(getFilesDir(),i.getStringExtra("game_id"),i.getStringExtra("fingerprint"),i.getStringExtra("main_pack"));
   try{yuri.vnsvault.shared.GodotSaveArchive.rememberLaunchRoot(getFilesDir(),i.getStringExtra("game_id"),"PACK",i.getStringExtra("fingerprint"));}catch(IOException ignored){}
   checkpoint("CACHE_READY");
   File[] cacheEntries=plan.packs.listFiles(f->isPackFile(f));
   record("CACHE_PACKS "+(cacheEntries==null?0:cacheEntries.length));
   command=plan.command();
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   content=new FrameLayout(this);
   content.setBackgroundColor(android.graphics.Color.BLACK);
   setContentView(content);
   checkpoint("WINDOW_CREATED");
   getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){
    if(!ready){checkpoint("USER_REQUESTED_EXIT");finish();return;}
    showRuntimeMenu();
   }});
  }catch(Exception|LinkageError e){fail(e);}
 }
 @Override protected void onStart(){super.onStart();started=true;if(ready)runStage("START",()->engine.start(this));}
 @Override protected void onResume(){
  super.onResume();resumed=true;if(nearbyWatcher!=null)nearbyWatcher.active(true);
  if(ready){runStage("RESUME",()->engine.resume(this));updateOverlayActive();}
  else if(!attempted&&!failed){deadline=SystemClock.elapsedRealtime()+2500;handler.post(begin);}
 }
 /** Wait for a real attached window; early Android display-inset callbacks can be absent. */
 private void startWhenWindowReady(){
  if(!resumed||attempted||failed||isFinishing()||content==null)return;
  if(!content.isAttachedToWindow()||(content.getRootWindowInsets()==null&&SystemClock.elapsedRealtime()<deadline)){
   if(SystemClock.elapsedRealtime()>=deadline){checkpoint("WINDOW_ATTACH");fail(new IllegalStateException("WINDOW_NOT_ATTACHED"));}
   else handler.postDelayed(begin,50);
   return;
  }
  attempted=true;
  try{
   checkpoint(content.getRootWindowInsets()==null?"WINDOW_NO_INSETS":"WINDOW_READY");
   checkpoint("SET_ENVIRONMENT");configureEnvironment(plan);
   checkpoint("CREATE_ENGINE");engine=newEngine();
   checkpoint("NATIVE_SETUP");
   if(!engine.initialize(this,command))throw new IllegalStateException("NATIVE_SETUP_FALSE");
   checkpoint("RENDER_VIEW");
   if(engine.render(this,content)==null)throw new IllegalStateException("RENDER_VIEW_NULL");
   ready=true;initRuntimeOverlay();
   checkpoint("RENDER_READY");immersive();
   if(started){checkpoint("START");engine.start(this);}
   if(resumed){checkpoint("RESUME");engine.resume(this);}
  }catch(Exception|LinkageError e){fail(e);}
 }
 private void initRuntimeOverlay(){
  try{
   runtimeOverlay=new GodotRuntimeOverlay(this,content,getIntent().getStringExtra("game_id"),new GodotRuntimeOverlay.Host(){
    public boolean key(KeyEvent e){return engine!=null&&engine.virtualKey(e);}
    public void sampleFrames(Consumer<GodotRuntimeOverlay.FrameSample> result){if(engine!=null)engine.frames(result);else result.accept(new GodotRuntimeOverlay.FrameSample(-1,0));}
   });
   runtimeOverlay.setMenuAction(this::showRuntimeMenu);
  }catch(RuntimeException|LinkageError e){runtimeOverlay=null;Log.w(TAG,"Optional Godot controls unavailable");}
 }
 private void updateOverlayActive(){if(runtimeOverlay!=null)runtimeOverlay.setActive(mainLoopReady&&resumed&&hasWindowFocus()&&!failed&&!isFinishing()&&!isDestroyed());}
 private void exitGame(){if(runtimeOverlay!=null)runtimeOverlay.setActive(false);checkpoint("USER_REQUESTED_EXIT");finish();}
 private void showRuntimeMenu(){
  if(runtimeOverlay!=null){if(runtimeOverlay.isEditing()){runtimeOverlay.finishEditing();return;}runtimeOverlay.showMenu(this::copyDiagnostics,this::exitGame);return;}
  new AlertDialog.Builder(this).setTitle("Thoát Godot?").setMessage("Dữ liệu lưu riêng của trò chơi sẽ được giữ. Hãy lưu trong game trước khi thoát.").setNeutralButton("Sao chép nhật ký",(d,w)->copyDiagnostics()).setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(d,w)->exitGame()).show();
 }
 private void runStage(String code,Runnable call){if(!failed)try{checkpoint(code);call.run();}catch(Exception|LinkageError e){fail(e);}}
 @Override protected void onPause(){resumed=false;updateOverlayActive();handler.removeCallbacks(begin);if(ready&&!failed)runStage("PAUSE",()->engine.pause(this));if(nearbyWatcher!=null)nearbyWatcher.active(false);super.onPause();}
 @Override protected void onStop(){started=false;if(runtimeOverlay!=null)runtimeOverlay.setActive(false);if(ready&&!failed)runStage("STOP",()->engine.stop(this));super.onStop();}
 @Override public void onConfigurationChanged(Configuration config){super.onConfigurationChanged(config);if(ready&&!failed)runStage("CONFIGURATION",()->engine.configuration(config));}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(ready&&!failed)runStage("ACTIVITY_RESULT",()->engine.result(request,result,data));}
 @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);if(ready&&!failed)runStage("PERMISSION_RESULT",()->engine.permissions(request,permissions,results));}
 private static boolean isPackFile(File f){return yuri.vnsvault.shared.GodotPck.validName(f.getName())&&f.isFile();}
 private void immersive(){
  if(android.os.Build.VERSION.SDK_INT>=30){
   android.view.WindowInsetsController controller=getWindow().getInsetsController();
   if(controller!=null){controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);controller.hide(android.view.WindowInsets.Type.systemBars());}
  }else getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|android.view.View.SYSTEM_UI_FLAG_FULLSCREEN|android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
 }
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);updateOverlayActive();if(focus&&ready&&!failed)immersive();}
 @Override public List<String> getCommandLine(){return command;}
 @Override public Activity getActivity(){return this;}
 @Override public Godot getGodot(){return engine==null?null:engine.godot();}
 @Override public void onGodotSetupCompleted(){if(!failed)checkpoint("ENGINE_SETUP_COMPLETED");}
 @Override public void onGodotMainLoopStarted(){if(!failed){checkpoint("MAIN_LOOP_STARTED");handler.post(()->{if(!failed&&!isFinishing()&&!isDestroyed()){mainLoopReady=true;updateOverlayActive();}});}}
 @Override public void onGodotForceQuit(Godot g){runOnUiThread(()->{if(!failed){if(runtimeOverlay!=null)runtimeOverlay.setActive(false);checkpoint("ENGINE_REQUESTED_EXIT");finish();}});}
 @Override public void onGodotRestartRequested(Godot g){runOnUiThread(()->{if(!failed){if(runtimeOverlay!=null)runtimeOverlay.setActive(false);checkpoint("ENGINE_REQUESTED_RESTART");finish();}});}
 @Override public int onNewGodotInstanceRequested(String[] args){return -1;}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);new AlertDialog.Builder(this).setMessage("Đóng phiên Godot hiện tại trước khi mở game khác.").setPositiveButton("OK",null).show();}
 @Override protected void onDestroy(){
  if(runtimeOverlay!=null){runtimeOverlay.close();runtimeOverlay=null;}
  handler.removeCallbacksAndMessages(null);checkpoint("DESTROY_BEGIN");
  if(ready&&engine!=null){try{engine.destroy(this);}catch(Exception|LinkageError e){record("DESTROY_FAILURE "+LaunchDiagnostics.type(e));}}
  if(nearbyWatcher!=null){nearbyWatcher.finish();nearbyWatcher=null;}super.onDestroy();checkpoint("ACTIVITY_DESTROYED");checkpoint("HOST_TERMINATE_REQUEST");
  // Even a destroyed non-finishing activity must not reuse an old native singleton.
  terminateGameProcess();
 }
 void terminateGameProcess(){android.os.Process.killProcess(android.os.Process.myPid());}
 private synchronized void checkpoint(String code){stage=code;record(code);}
 private synchronized void record(String code){
  long elapsed=SystemClock.elapsedRealtime()-created;
  String line=String.format(Locale.US,"%dms %s",elapsed,code);
  if(checkpoints.size()>=40)checkpoints.remove(0);
  checkpoints.add(line);Log.i(TAG,line);
  if(session!=null)session.append(elapsed,code);
 }
 synchronized String diagnosticText(){return "Yuri Godot 4.6.3 Beta · Android API "+android.os.Build.VERSION.SDK_INT+"\n"+String.join("\n",checkpoints)+GodotSessionStore.nativeText(nativeLog)+GodotSaveTrace.summary(getFilesDir(),getIntent().getStringExtra("game_id"));}
 private void copyDiagnostics(){
  ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
  if(clipboard!=null)clipboard.setPrimaryClip(ClipData.newPlainText("Godot",diagnosticText()));
 }
 private void fail(Throwable e){
  if(failed)return;failed=true;if(runtimeOverlay!=null){runtimeOverlay.close();runtimeOverlay=null;}handler.removeCallbacks(begin);
  String code=stage;
  record("ERROR "+code+" "+LaunchDiagnostics.type(e)+" "+LaunchDiagnostics.frame(e));
  if(isFinishing())return;
  String advice=LaunchDiagnostics.advice(code,e);
  new AlertDialog.Builder(this).setTitle("Godot 4 Beta · "+code)
   .setMessage(advice+"\n\nMã lỗi: "+LaunchDiagnostics.type(e)+"\nBản sao PCK và dữ liệu lưu được giữ nguyên. Sao chép nhật ký để gửi báo lỗi.")
   .setNeutralButton("Sao chép nhật ký",(d,w)->{copyDiagnostics();finish();})
   .setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()).show();
 }
}
