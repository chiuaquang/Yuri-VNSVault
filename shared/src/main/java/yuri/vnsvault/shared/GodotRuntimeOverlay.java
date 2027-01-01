package yuri.vnsvault.shared;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Optional host UI only. The engine keeps its original input and scene logic. */
public final class GodotRuntimeOverlay {
 public interface Host {
  boolean key(KeyEvent event);
  void sampleFrames(Consumer<FrameSample> result);
 }
 public static final class FrameSample {
  public final long frames,nanos;
  public FrameSample(long frames,long nanos){this.frames=frames;this.nanos=nanos;}
 }
 /** Actual render counter difference; never estimates from display refresh callbacks. */
 public static final class FpsMeter {
  private long frames=-1,nanos=-1;
  public Double update(FrameSample s){
   if(s==null||s.frames<0||s.nanos<=0){reset();return null;}
   long oldF=frames,oldN=nanos;frames=s.frames;nanos=s.nanos;
   long dt=s.nanos-oldN;
   if(oldF<0||oldN<=0||s.frames<oldF||dt<=0||dt>4_000_000_000L)return null;
   return (s.frames-oldF)*1_000_000_000.0/dt;
  }
  public void reset(){frames=nanos=-1;}
 }
 static final int SLOT_COUNT=12;
 static final int[] DEFAULT_KEYS={KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_Z,KeyEvent.KEYCODE_X,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_SPACE,KeyEvent.KEYCODE_SHIFT_LEFT,0,0};
 static final int[] DEFAULT_X={170,170,85,255,825,920,825,920,500,275,390,610};
 static final int[] DEFAULT_Y={680,880,780,780,760,760,910,910,910,910,750,750};
 private static int[] options(){
  ArrayList<Integer> v=new ArrayList<>();
  for(int k:new int[]{0,KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_ESCAPE,KeyEvent.KEYCODE_SPACE,KeyEvent.KEYCODE_SHIFT_LEFT,KeyEvent.KEYCODE_CTRL_LEFT,KeyEvent.KEYCODE_TAB,KeyEvent.KEYCODE_DEL})v.add(k);
  for(int k=KeyEvent.KEYCODE_A;k<=KeyEvent.KEYCODE_Z;k++)v.add(k);
  for(int k=KeyEvent.KEYCODE_0;k<=KeyEvent.KEYCODE_9;k++)v.add(k);
  for(int k=KeyEvent.KEYCODE_F1;k<=KeyEvent.KEYCODE_F12;k++)v.add(k);
  return v.stream().mapToInt(Integer::intValue).toArray();
 }
 static final int[] OPTIONS=options();
 static String keyLabel(int key){
  if(key>=KeyEvent.KEYCODE_A&&key<=KeyEvent.KEYCODE_Z)return Character.toString((char)('A'+key-KeyEvent.KEYCODE_A));
  if(key>=KeyEvent.KEYCODE_0&&key<=KeyEvent.KEYCODE_9)return Character.toString((char)('0'+key-KeyEvent.KEYCODE_0));
  if(key>=KeyEvent.KEYCODE_F1&&key<=KeyEvent.KEYCODE_F12)return "F"+(1+key-KeyEvent.KEYCODE_F1);
  switch(key){
   case 0:return "Ẩn";
   case KeyEvent.KEYCODE_DPAD_UP:return "↑";
   case KeyEvent.KEYCODE_DPAD_DOWN:return "↓";
   case KeyEvent.KEYCODE_DPAD_LEFT:return "←";
   case KeyEvent.KEYCODE_DPAD_RIGHT:return "→";
   case KeyEvent.KEYCODE_ENTER:return "Enter";
   case KeyEvent.KEYCODE_ESCAPE:return "Esc";
   case KeyEvent.KEYCODE_SPACE:return "Space";
   case KeyEvent.KEYCODE_SHIFT_LEFT:return "Shift";
   case KeyEvent.KEYCODE_CTRL_LEFT:return "Ctrl";
   case KeyEvent.KEYCODE_TAB:return "Tab";
   case KeyEvent.KEYCODE_DEL:return "⌫";
   default:return "Phím "+key;
  }
 }
 static boolean validKey(int key){for(int x:OPTIONS)if(x==key)return true;return false;}
 private static int clamp(int v,int min,int max){return Math.min(max,Math.max(min,v));}

 /** Multiple controls may intentionally share a key; only final release sends UP. */
 static final class Held {
  final long down;int count=1;
  Held(long down){this.down=down;}
 }
 public static final class Keys {
  private final Host host;
  private final LinkedHashMap<Integer,Held> held=new LinkedHashMap<>();
  public Keys(Host h){host=h;}
  private KeyEvent event(int key,int action,long down){
   return new KeyEvent(down,SystemClock.uptimeMillis(),action,key,0,0,
      KeyCharacterMap.VIRTUAL_KEYBOARD,0,KeyEvent.FLAG_SOFT_KEYBOARD|KeyEvent.FLAG_VIRTUAL_HARD_KEY,InputDevice.SOURCE_KEYBOARD);
  }
  public boolean press(int key){
   if(key==0||!validKey(key))return false;
   Held h=held.get(key);if(h!=null){h.count++;return true;}
   Held created=new Held(SystemClock.uptimeMillis());
   try{if(!host.key(event(key,KeyEvent.ACTION_DOWN,created.down)))return false;}
   catch(RuntimeException|LinkageError e){return false;}
   held.put(key,created);return true;
  }
  public void release(int key){
   Held h=held.get(key);if(h==null)return;
   if(--h.count>0)return;held.remove(key);
   try{host.key(event(key,KeyEvent.ACTION_UP,h.down));}catch(RuntimeException|LinkageError ignored){}
  }
  public void releaseAll(){
   ArrayList<Integer> keys=new ArrayList<>(held.keySet());
   for(int k:keys){Held h=held.get(k);if(h!=null){h.count=1;release(k);}}
  }
  int heldCount(){return held.size();}
 }
 private final Activity activity;
 private final FrameLayout parent;
 private final SharedPreferences prefs;
 private final String prefix;
 private final Host host;
 private final Keys keys;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final FpsMeter fps=new FpsMeter();
 private final TextView[] buttons=new TextView[SLOT_COUNT];
 private final int[] code=DEFAULT_KEYS.clone(),x=DEFAULT_X.clone(),y=DEFAULT_Y.clone();
 private final boolean oldSplit;
 private boolean controls,fpsEnabled,editing,active,closed,pending;
 private int size=54,opacity=65;
 private long generation;
 private TextView fpsLabel,menuView;
 private Runnable menuAction;
 private final Runnable poll=this::pollFrames;
 private final View.OnLayoutChangeListener relayout=(v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)placeButtons();};

 public GodotRuntimeOverlay(Activity activity,FrameLayout parent,String gameId,Host host){
  this.activity=activity;this.parent=parent;this.host=host;this.keys=new Keys(host);
  // A validated UUID is the namespace; no path or game text is stored.
  String id=UUID.fromString(gameId).toString();if(!id.equals(gameId))throw new IllegalArgumentException("invalid game id");
  prefix=id+".";prefs=activity.getSharedPreferences("godot-runtime-ui",Activity.MODE_PRIVATE);
  controls=prefs.getBoolean(prefix+"controls",false);fpsEnabled=prefs.getBoolean(prefix+"fps",false);
  size=clamp(prefs.getInt(prefix+"size",54),40,84);opacity=clamp(prefs.getInt(prefix+"opacity",65),30,100);
  for(int i=0;i<SLOT_COUNT;i++){
   int k=prefs.getInt(prefix+"key"+i,DEFAULT_KEYS[i]);code[i]=validKey(k)?k:DEFAULT_KEYS[i];
   x[i]=clamp(prefs.getInt(prefix+"x"+i,DEFAULT_X[i]),0,1000);
   y[i]=clamp(prefs.getInt(prefix+"y"+i,DEFAULT_Y[i]),0,1000);
  }
  oldSplit=parent.isMotionEventSplittingEnabled();parent.addOnLayoutChangeListener(relayout);
  refresh();
 }
 public void setMenuAction(Runnable action){menuAction=action;}
 public boolean controlsEnabled(){return controls;}
 public boolean fpsEnabled(){return fpsEnabled;}
 public boolean isEditing(){return editing;}
 public void setControlsEnabled(boolean enabled){if(closed)return;releaseAll();controls=enabled;editing=false;save();refresh();}
 public void setFpsEnabled(boolean enabled){if(closed)return;fpsEnabled=enabled;save();refresh();}
 public void setActive(boolean value){
  if(closed)return;
  if(active==value)return;
  if(!value)releaseAll();
  active=value;generation++;pending=false;fps.reset();ui.removeCallbacks(poll);
  updateFpsLabel(null);
  if(active&&fpsEnabled)ui.postDelayed(poll,1000);
 }
 public void releaseAll(){
  keys.releaseAll();
  for(int i=0;i<SLOT_COUNT;i++)if(buttons[i]!=null){Object tag=buttons[i].getTag();if(tag instanceof Touch) ((Touch)tag).clear();buttons[i].setPressed(false);}
 }
 public void close(){
  if(closed)return;releaseAll();closed=true;generation++;ui.removeCallbacksAndMessages(null);
  parent.removeOnLayoutChangeListener(relayout);removeOverlayViews();parent.setMotionEventSplittingEnabled(oldSplit);
 }
 public void finishEditing(){if(!editing)return;editing=false;save();refresh();}
 private void save(){
  SharedPreferences.Editor e=prefs.edit().putBoolean(prefix+"controls",controls).putBoolean(prefix+"fps",fpsEnabled).putInt(prefix+"size",size).putInt(prefix+"opacity",opacity);
  for(int i=0;i<SLOT_COUNT;i++)e.putInt(prefix+"key"+i,code[i]).putInt(prefix+"x"+i,x[i]).putInt(prefix+"y"+i,y[i]);
  e.apply();
 }
 private int dp(int n){return Math.max(1,Math.round(n*activity.getResources().getDisplayMetrics().density));}
 private TextView chip(String label,boolean interactive){
  TextView v=new TextView(activity);v.setText(label);v.setTextColor(Color.WHITE);v.setTextSize(13);v.setGravity(Gravity.CENTER);
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xd6222730);bg.setStroke(dp(1),0xaae6eef7);bg.setCornerRadius(dp(10));v.setBackground(bg);
  v.setAlpha(opacity/100f);v.setClickable(interactive);v.setFocusable(false);
  if(interactive)v.setContentDescription(label);
  return v;
 }
 private void refresh(){
  releaseAll();generation++;pending=false;fps.reset();ui.removeCallbacks(poll);removeOverlayViews();
  boolean visible=controls||fpsEnabled;
  if(!visible){parent.setMotionEventSplittingEnabled(oldSplit);return;}
  // Small sibling views, not a fullscreen touch target: Android can split
  // different pointers between the original game view and virtual keys.
  if(controls)parent.setMotionEventSplittingEnabled(true);else parent.setMotionEventSplittingEnabled(oldSplit);
  if(controls){
   for(int i=0;i<SLOT_COUNT;i++)if(code[i]!=0){
    final int slot=i;TextView v=chip(keyLabel(code[i]),true);v.setContentDescription("Phím "+keyLabel(code[i]));Touch t=new Touch(slot,v);v.setTag(t);
    v.setOnTouchListener(t);
    v.setOnClickListener(w->{if(active&&!editing&&keys.press(code[slot]))keys.release(code[slot]);});
    buttons[i]=v;parent.addView(v,new FrameLayout.LayoutParams(dp(size),dp(size)));
   }
   TextView menu=chip(editing?"Xong":"☰",true);menu.setContentDescription(editing?"Lưu vị trí phím":"Menu Yuri Godot");
   FrameLayout.LayoutParams m=new FrameLayout.LayoutParams(dp(editing?64:44),dp(40),Gravity.TOP|Gravity.RIGHT);m.setMargins(dp(6),dp(6),dp(6),0);
   menuView=menu;parent.addView(menu,m);menu.setOnClickListener(v->{releaseAll();if(editing)finishEditing();else if(menuAction!=null)menuAction.run();});
  }
  if(fpsEnabled){fpsLabel=chip("FPS —",false);fpsLabel.setAlpha(.8f);
   FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(100),dp(30),Gravity.TOP|Gravity.CENTER_HORIZONTAL);lp.topMargin=dp(6);parent.addView(fpsLabel,lp);}
  placeButtons();
  if(active&&fpsEnabled)ui.postDelayed(poll,1000);
 }
 private void removeOverlayViews(){
  for(TextView b:buttons)if(b!=null)parent.removeView(b);Arrays.fill(buttons,null);
  if(menuView!=null){parent.removeView(menuView);menuView=null;}
  if(fpsLabel!=null){parent.removeView(fpsLabel);fpsLabel=null;}
 }
 private void placeButtons(){
  int w=parent.getWidth(),h=parent.getHeight();if(w<=0||h<=0)return;
  int side=Math.min(dp(size),Math.min(w,h));
  for(int i=0;i<SLOT_COUNT;i++)if(buttons[i]!=null){
   FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)buttons[i].getLayoutParams();
   lp.width=side;lp.height=side;lp.gravity=Gravity.TOP|Gravity.LEFT;
   lp.leftMargin=clamp(Math.round(x[i]*w/1000f-side/2f),0,Math.max(0,w-side));
   lp.topMargin=clamp(Math.round(y[i]*h/1000f-side/2f),0,Math.max(0,h-side));
   buttons[i].setLayoutParams(lp);
  }
 }
 private final class Touch implements View.OnTouchListener {
  final int slot;final TextView button;final HashSet<Integer> pointers=new HashSet<>();
  boolean sent=false;int drag=-1;
  Touch(int slot,TextView button){this.slot=slot;this.button=button;}
  void clear(){pointers.clear();sent=false;drag=-1;}
  @Override public boolean onTouch(View view,MotionEvent event){
   int action=event.getActionMasked(),idx=event.getActionIndex();
   if(editing){
    if(action==MotionEvent.ACTION_DOWN){drag=event.getPointerId(idx);}
    if(action==MotionEvent.ACTION_MOVE&&drag>=0){
     int p=event.findPointerIndex(drag);if(p>=0){
      int[] loc=new int[2];button.getLocationOnScreen(loc);int[] root=new int[2];parent.getLocationOnScreen(root);
      if(parent.getWidth()>0&&parent.getHeight()>0){
       x[slot]=clamp(Math.round((loc[0]+event.getX(p)-root[0])*1000f/parent.getWidth()),0,1000);
       y[slot]=clamp(Math.round((loc[1]+event.getY(p)-root[1])*1000f/parent.getHeight()),0,1000);placeButtons();
      }
     }
    }
    if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_UP||(action==MotionEvent.ACTION_POINTER_UP&&event.getPointerId(idx)==drag)){drag=-1;save();}
    return true;
   }
   if(!active){clear();return true;}
   if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
    if(pointers.isEmpty())sent=keys.press(code[slot]);
    pointers.add(event.getPointerId(idx));button.setPressed(sent);return true;
   }
   if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
    pointers.remove(event.getPointerId(idx));if(pointers.isEmpty()&&sent){keys.release(code[slot]);sent=false;button.setPressed(false);}return true;
   }
   if(action==MotionEvent.ACTION_CANCEL){if(sent)keys.release(code[slot]);clear();button.setPressed(false);return true;}
   return true;
  }
 }
 private void pollFrames(){
  if(closed||!active||!fpsEnabled)return;
  if(!pending){
   pending=true;long ticket=generation;
   try{host.sampleFrames(sample->ui.post(()->{
    if(closed||ticket!=generation||!active||!fpsEnabled)return;
    pending=false;updateFpsLabel(fps.update(sample));
   }));}catch(RuntimeException|LinkageError e){pending=false;fps.reset();updateFpsLabel(null);}
  }else updateFpsLabel(null); // renderer hasn't answered; never substitute display Hz.
  ui.postDelayed(poll,1000);
 }
 private void updateFpsLabel(Double value){
  if(fpsLabel!=null)fpsLabel.setText(value==null||!Double.isFinite(value)?"FPS —":String.format(Locale.US,"FPS %.1f",value));
 }
 public void showMenu(Runnable copyLog,Runnable exit){
  if(closed)return;releaseAll();if(editing)finishEditing();
  String[] items={(controls?"Ẩn":"Bật")+" điều khiển ảo",(fpsEnabled?"Ẩn":"Hiện")+" FPS","Cấu hình phím / độ mờ","Chỉnh vị trí phím","Sao chép nhật ký","Thoát trò chơi"};
  new AlertDialog.Builder(activity).setTitle("Yuri Godot · Trợ giúp").setItems(items,(d,w)->{
   if(w==0)setControlsEnabled(!controls);else if(w==1)setFpsEnabled(!fpsEnabled);else if(w==2)showSettings();
   else if(w==3){controls=true;editing=true;save();refresh();Toast.makeText(activity,"Kéo từng phím đến vị trí muốn, bấm Xong để lưu.",Toast.LENGTH_LONG).show();}
   else if(w==4)copyLog.run();else if(w==5)new AlertDialog.Builder(activity).setTitle("Thoát Godot?")
    .setMessage("Dữ liệu lưu riêng của trò chơi sẽ được giữ. Hãy lưu trong game trước khi thoát.")
    .setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(di,wi)->exit.run()).show();
  }).setNegativeButton("Tiếp tục",null).show();
 }
 public void showSettings(){
  if(closed)return;releaseAll();LinearLayout form=new LinearLayout(activity);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(16),dp(8),dp(16),dp(8));
  TextView note=new TextView(activity);note.setText("Chọn phím cho từng nút. Chỉ có hiệu lực nếu game dùng phím tương ứng. Ẩn để tắt riêng nút.");form.addView(note);
  CheckBox c=new CheckBox(activity);c.setText("Bật điều khiển ảo");c.setChecked(controls);form.addView(c);
  CheckBox f=new CheckBox(activity);f.setText("Hiện FPS thực");f.setChecked(fpsEnabled);form.addView(f);
  TextView sizeText=new TextView(activity);sizeText.setText("Kích thước: "+size+" dp");form.addView(sizeText);
  SeekBar sz=new SeekBar(activity);sz.setMax(44);sz.setProgress(size-40);form.addView(sz);
  sz.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean u){sizeText.setText("Kích thước: "+(40+p)+" dp");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  TextView alphaText=new TextView(activity);alphaText.setText("Độ rõ: "+opacity+"%");form.addView(alphaText);
  SeekBar op=new SeekBar(activity);op.setMax(70);op.setProgress(opacity-30);form.addView(op);
  op.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean u){alphaText.setText("Độ rõ: "+(30+p)+"%");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  String[] labels=Arrays.stream(OPTIONS).mapToObj(GodotRuntimeOverlay::keyLabel).toArray(String[]::new);
  Spinner[] spinners=new Spinner[SLOT_COUNT];for(int i=0;i<SLOT_COUNT;i++){
   LinearLayout row=new LinearLayout(activity);row.setOrientation(LinearLayout.HORIZONTAL);TextView label=new TextView(activity);label.setText("Nút "+(i+1));row.addView(label,new LinearLayout.LayoutParams(dp(80),-2));
   Spinner spinner=new Spinner(activity);ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);
   for(int k=0;k<OPTIONS.length;k++)if(OPTIONS[k]==code[i])spinner.setSelection(k);
   spinners[i]=spinner;row.addView(spinner,new LinearLayout.LayoutParams(0,-2,1));form.addView(row);
  }
  ScrollView scroll=new ScrollView(activity);scroll.addView(form);
  new AlertDialog.Builder(activity).setTitle("Điều khiển Godot").setView(scroll).setNegativeButton("Hủy",null)
   .setNeutralButton("Mặc định",(d,w)->{releaseAll();System.arraycopy(DEFAULT_KEYS,0,code,0,SLOT_COUNT);System.arraycopy(DEFAULT_X,0,x,0,SLOT_COUNT);System.arraycopy(DEFAULT_Y,0,y,0,SLOT_COUNT);size=54;opacity=65;editing=false;save();refresh();})
   .setPositiveButton("Lưu",(d,w)->{releaseAll();controls=c.isChecked();fpsEnabled=f.isChecked();size=40+sz.getProgress();opacity=30+op.getProgress();for(int i=0;i<SLOT_COUNT;i++){int p=spinners[i].getSelectedItemPosition();if(p>=0&&p<OPTIONS.length)code[i]=OPTIONS[p];}editing=false;save();refresh();}).show();
 }
}
