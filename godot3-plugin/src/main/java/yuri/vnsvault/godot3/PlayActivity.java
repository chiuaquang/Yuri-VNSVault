package yuri.vnsvault.godot3;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.system.Os;
import android.util.Log;
import android.view.WindowManager;
import android.widget.FrameLayout;
import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;
import org.godotengine.godot.Godot;
import org.godotengine.godot.GodotHost;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;

/** Dedicated :game process; only explicit, validated internal PCK paths reach engine. */
public final class PlayActivity extends FragmentActivity implements GodotHost {
 private Godot fragment;private List<String> command=Collections.emptyList();
 private static File below(File root,String name)throws IOException{
  File f=new File(root,name);if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("Đường dẫn riêng không hợp lệ");return f;
 }
 @Override public void onCreate(Bundle saved){
  // Do not restore a fragment with stale pack/session state after process death.
  super.onCreate(null);
  try{
   Intent i=getIntent();String id=i.getStringExtra("game_id"),fp=i.getStringExtra("fingerprint"),name=i.getStringExtra("main_pack");
   if(id==null||!UUID.fromString(id).toString().equals(id)||fp==null||!fp.matches("[0-9a-f]{64}")||!GodotPck.validName(name))throw new IOException("Phiên Godot không hợp lệ");
   File game=below(below(getFilesDir().getCanonicalFile(),"games"),id);
   File packs=below(below(game,"packs"),fp);File main=below(packs,name),user=below(game,"userdata");
   if(!packs.isDirectory()||!user.isDirectory()||!GodotPck.inspect3(main).project)throw new IOException("Thiếu PCK hoặc thư mục riêng");
   // The native patch freezes these private paths before game code is initialized.
   Os.setenv("YURI_GODOT_EXECUTABLE_HINT",main.getAbsolutePath(),true);
   Os.setenv("YURI_GODOT_USER_DIR",user.getAbsolutePath(),true);
   command=Arrays.asList("--path",packs.getAbsolutePath(),"--main-pack",main.getAbsolutePath());
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   immersive();
   FrameLayout content=new FrameLayout(this);content.setId(0x72690001);setContentView(content);
   fragment=new Godot();getSupportFragmentManager().beginTransaction().replace(content.getId(),fragment).setPrimaryNavigationFragment(fragment).commitNow();
   getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){new AlertDialog.Builder(PlayActivity.this).setTitle("Thoát Godot?").setMessage("Dữ liệu lưu riêng của trò chơi sẽ được giữ. Hãy lưu trong game trước khi thoát.").setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(d,w)->finish()).show();}});
  }catch(Exception e){new AlertDialog.Builder(this).setTitle("Godot 3 Beta").setMessage("Không khởi tạo được PCK. Hãy mở lại từ Yuri.").setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()).show();}
 }
 private void immersive(){
  if(android.os.Build.VERSION.SDK_INT>=30){
   android.view.WindowInsetsController controller=getWindow().getInsetsController();
   if(controller!=null){controller.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);controller.hide(android.view.WindowInsets.Type.systemBars());}
  }else getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|android.view.View.SYSTEM_UI_FLAG_FULLSCREEN|android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
 }
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&fragment!=null)immersive();}
 @Override public List<String> getCommandLine(){return command;}
 @Override public void onGodotMainLoopStarted(){Log.i("YuriGodot3","Godot main loop started");}
 @Override public void onGodotForceQuit(Godot g){runOnUiThread(this::finish);}
 @Override public void onGodotRestartRequested(Godot g){runOnUiThread(this::finish);}
 @Override public int onNewGodotInstanceRequested(String[] args){return -1;}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);new AlertDialog.Builder(this).setMessage("Đóng phiên Godot hiện tại trước khi mở game khác.").setPositiveButton("OK",null).show();}
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){super.onActivityResult(requestCode,resultCode,data);if(fragment!=null)fragment.onActivityResult(requestCode,resultCode,data);}
 @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(fragment!=null)fragment.onRequestPermissionsResult(code,permissions,results);}
 @Override public boolean onGodotForceQuit(int id){return false;}
 @Override protected void onDestroy(){super.onDestroy();if(isFinishing())android.os.Process.killProcess(android.os.Process.myPid());}
}
