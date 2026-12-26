package com.hatkid.mkxpz;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.util.AtomicFile;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.ScrollView;
import android.view.View;
import android.util.Log;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Per-game launcher settings supported by the packaged mkxp-z renderer.
 * Integer scaling remains disabled until the native zero-size-FBO bug is rebuilt/tested.
 * A filter changes scaling only; the original game pixel resolution is not modified.
 */
public final class RgssRenderSettings {
 private RgssRenderSettings(){}
 public static final String SHARP="sharp",SMOOTH="smooth";
 private static final String TAG="YuriRgssRender";
 private static AtomicFile file(Context c,String id){String name=(id==null||id.isEmpty())?"default":id.replaceAll("[^A-Za-z0-9._-]","_");if(name.length()>100)name=Integer.toHexString(id.hashCode());return new AtomicFile(new File(AppPaths.runtime(c),"render_"+name+".json"));}
 public static final class Options {
  public final String filter; public final boolean fastStart,frameSkip;
  public Options(String filter,boolean fastStart,boolean frameSkip){this.filter=SMOOTH.equals(filter)?SMOOTH:SHARP;this.fastStart=fastStart;this.frameSkip=frameSkip;}
 }
 public static Options get(Context c,String id){
  try{JSONObject p=new JSONObject(new String(file(c,id).readFully(),StandardCharsets.UTF_8));return new Options(p.optString("filter",SHARP),p.optBoolean("fastStart"),p.optBoolean("frameSkip"));}
  catch(Exception ignored){return new Options(SHARP,false,false);}
 }
 public static void save(Context c,String id,Options o){
  AtomicFile f=file(c,id);FileOutputStream stream=null;
  try{byte[] data=new JSONObject().put("filter",o.filter).put("fastStart",o.fastStart).put("frameSkip",o.frameSkip).toString().getBytes(StandardCharsets.UTF_8);
   stream=f.startWrite();stream.write(data);f.finishWrite(stream);
  }catch(Exception e){if(stream!=null)f.failWrite(stream);throw new IllegalStateException("Không lưu được cấu hình đồ họa",e);}
 }
 /** Preserve game's logical size, original frame timing and existing compatibility decisions. */
 public static void applyOptions(JSONObject conf,Options o,boolean oneShot,boolean compatibility)throws JSONException{
  boolean smooth=!oneShot&&SMOOTH.equals(o.filter);
  conf.put("smoothScaling",smooth);
  conf.put("fixedAspectRatio",true);
  // Current native library can allocate a zero-sized framebuffer during integer startup.
  conf.put("integerScalingActive",false);
  conf.put("integerScalingLastMile",true);
  if(!oneShot&&o.frameSkip)conf.put("frameSkip",true);
  else conf.put("frameSkip",false);
  if(compatibility||o.fastStart)conf.put("pathCache",false);
  // Never turn pathCache back on after automatic WFcrypt/game compatibility selection.
 }
 public static void apply(Context c,String id,JSONObject conf,boolean oneShot,boolean compatibility)throws JSONException{
  applyOptions(conf,get(c,id),oneShot,compatibility);
  File detail=new File(AppPaths.runtime(c),"rgss_trace_detail");
  try(FileOutputStream stream=new FileOutputStream(detail)){stream.write(compatibility?'1':'0');}
  catch(IOException ignored){detail.delete();}
  Log.i(TAG,"filter="+(conf.optBoolean("smoothScaling")?"smooth":"sharp")
   +" frameSkip="+conf.optBoolean("frameSkip")+" pathCache="+conf.optBoolean("pathCache",true)
   +" integerScaling=false compatibility="+compatibility);
 }
 /**
  * Optional one-time native property assignment after engine initialization, without aliasing
  * or wrapping Graphics methods. Handles a per-game save-folder mkxp.json overriding launcher
  * config. No game file or data is written. Ruby source uses only constant literals.
  */
 public static File preload(Context c,JSONObject conf)throws IOException{
  File out=new File(AppPaths.runtime(c),"rgss_render.rb");
  String smooth=conf.optBoolean("smoothScaling")?"true":"false";
  String script="# encoding: utf-8\n# Yuri one-time renderer properties; no Graphics hooks.\nbegin\n"
   +"  Graphics.smooth_scaling = "+smooth+" if Graphics.respond_to?(:smooth_scaling=)\n"
   +"  if defined?(YuriRgssBoot)\n"
   +"    YuriRgssBoot.note(\"Renderer initialized: #{Graphics.width}x#{Graphics.height}; smooth=#{Graphics.respond_to?(:smooth_scaling) ? Graphics.smooth_scaling : 'unknown'}\")\n"
   +"  end\nrescue StandardError\n  YuriRgssBoot.note('Renderer property unavailable') if defined?(YuriRgssBoot)\nend\n";
  try(FileOutputStream stream=new FileOutputStream(out)){stream.write(script.getBytes(StandardCharsets.UTF_8));}
  return out;
 }
 public static void show(Activity a,String id){show(a,id,()->{});}
 public static void show(Activity a,String id,Runnable saved){
  Options current=get(a,id);int p=(int)(18*a.getResources().getDisplayMetrics().density);
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(p,p/2,p,p);
  TextView desc=new TextView(a);desc.setText("Tùy chọn riêng cho game RPG Maker XP/VX/VX Ace. Có hiệu lực ở lần khởi chạy tiếp theo. Không đổi độ phân giải gốc hay file game.");box.addView(desc);
  RadioGroup group=new RadioGroup(a);group.setOrientation(RadioGroup.VERTICAL);RadioButton sharp=new RadioButton(a),smooth=new RadioButton(a);sharp.setId(View.generateViewId());smooth.setId(View.generateViewId());
  sharp.setText("Nét (Nearest) · khuyên dùng cho pixel art");smooth.setText("Mượt (Linear) · giảm răng cưa nhưng có thể mờ");
  group.addView(sharp);group.addView(smooth);group.check(SMOOTH.equals(current.filter)?smooth.getId():sharp.getId());box.addView(group);
  CheckBox skip=new CheckBox(a);skip.setText("Giảm vẽ khung hình khi game quá chậm");skip.setChecked(current.frameSkip);box.addView(skip);
  CheckBox fast=new CheckBox(a);fast.setText("Bỏ quét toàn bộ thư mục lúc khởi chạy");fast.setChecked(current.fastStart);box.addView(fast);
  TextView warning=new TextView(a);warning.setText("Tùy chọn bỏ quét có thể giúp game nhiều file mở nhanh hơn nhưng một số game cần bộ nhớ đệm để tìm đúng tên file. Tắt nếu game báo thiếu ảnh/âm thanh. Chế độ tương thích và WFcrypt vẫn giữ thiết lập an toàn riêng. OneShot giữ cấu hình riêng.");box.addView(warning);
  ScrollView sc=new ScrollView(a);sc.addView(box);
  AlertDialog d=new AlertDialog.Builder(a).setTitle("Đồ họa & hiệu năng").setView(sc).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();d.show();
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{save(a,id,new Options(group.getCheckedRadioButtonId()==smooth.getId()?SMOOTH:SHARP,fast.isChecked(),skip.isChecked()));d.dismiss();saved.run();android.widget.Toast.makeText(a,"Đã lưu. Áp dụng lần mở game tiếp theo.",android.widget.Toast.LENGTH_LONG).show();}catch(Exception e){android.widget.Toast.makeText(a,"Không lưu được cấu hình",android.widget.Toast.LENGTH_LONG).show();}});
 }
}
