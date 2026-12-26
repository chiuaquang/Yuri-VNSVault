package yuri.vnsvault.vn;
import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.Shadows;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

/** Render actual Android activity views using isolated fixtures. Set YURI_DEMO_COVERS to an approved local directory of promotional art for documentation previews. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FeaturePreviewTest {
 private static File output(){File dir=new File("docs/features/v0.2.10");dir.mkdirs();return dir;}
 private File art(File folder,String name,int top,int bottom,int variant)throws Exception {
  File f=new File(folder,name+".png");Bitmap b=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  p.setShader(new LinearGradient(0,0,640,480,top,bottom,Shader.TileMode.CLAMP));c.drawRect(0,0,640,480,p);p.setShader(null);p.setColor(0x99ffffff);c.drawCircle(510,90,76,p);
  for(int i=0;i<4;i++){p.setColor(0x66334455+i*0x08050302);Path m=new Path();m.moveTo(-40,340-i*22);m.lineTo(110+i*17,175+i*16);m.lineTo(295,355-i*17);m.lineTo(450+i*12,200-i*12);m.lineTo(690,380);m.lineTo(690,480);m.lineTo(0,480);m.close();c.drawPath(m,p);}
  p.setColor(Color.WHITE);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));p.setTextSize(52);c.drawText(name,30,395,p);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(20);c.drawText("YURI • DEMO GAME ART",32,435,p);
  try(FileOutputStream o=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.PNG,100,o);}return f;
 }
 private Game sample(Activity a,String name,String engine,String id,String maker,int aColor,int bColor,int n)throws Exception {
  File root=new File(a.getCacheDir(),"demo-games/"+n);root.mkdirs();
  Game g=new Game(name,engine,root,"www/index.html");g.cover=art(root,name,aColor,bColor,n).getAbsolutePath();g.creator=maker;g.workId=id;g.category=n==3?"Phiêu lưu":"RPG";g.description="Một hành trình phiêu lưu trong thế giới giả tưởng. Khám phá bản đồ, tìm vật phẩm, trò chuyện cùng nhân vật và lưu tiến trình của bạn. Đây là dữ liệu mô phỏng dùng để minh họa giao diện.";g.releaseDate="2026";g.source="Thông tin mẫu";g.tags="Phiêu lưu, giả tưởng, nhập vai";g.linked=true;return g;
 }
 private void render(Activity a,String path)throws Exception{
  render(a,path,814);
 }
 private void render(Activity a,String path,int height)throws Exception{
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  View root=a.findViewById(android.R.id.content);float density=a.getResources().getDisplayMetrics().density;int w=Math.round(393*density),h=Math.round(height*density);
  root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
  Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(Color.WHITE);root.draw(canvas);try(FileOutputStream o=new FileOutputStream(new File(output(),path+".png"))){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,o));}assertTrue(root.getWidth()>0);
 }
 @Test public void renderFeatures()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.showIntroduction(true);render(a,"00-introduction");
  a.introShowing=false;a.introFirst=false;
  String covers=System.getenv("YURI_DEMO_COVERS");File input=covers==null?null:new File(covers);
  boolean actual=input!=null&&new File(input,"tls.png").isFile()&&new File(input,"roundscape.png").isFile()&&new File(input,"leap.png").isFile()&&new File(input,"chasing.png").isFile();
  Game g=sample(a,actual?"The Last Sovereign":"Skybound",actual?"RPG Maker VX Ace":"RPG Maker MZ",actual?"":"RJ-DEMO-01",actual?"Sierra Lee":"Yuri Studio",0xff70b9db,0xff336fa5,1);
  Game h=sample(a,actual?"Roundscape Adorevia":"Moonlit","RPG Maker MV",actual?"":"RJ-DEMO-02",actual?"Arvus Games":"Demo Circle",0xff987bcb,0xff404671,2);
  Game k=sample(a,actual?"Leap of Faith":"Verdant","Ren'Py",actual?"":"RJ-DEMO-03",actual?"DriftyGames":"Yuri Studio",0xffadd3a1,0xff4f8c81,3);
  Game l=sample(a,actual?"Chasing Sunsets":"The Hollow",actual?"Ren'Py":"RPG Maker VX Ace",actual?"":"RJ-DEMO-04",actual?"Stone Fox Studios":"Demo Circle",0xffdcb28b,0xff6d5466,4);
  if(actual){
   Game[] games={g,h,k,l}; String[] names={"tls.png","roundscape.png","leap.png","chasing.png"};
   String[] links={"https://sierralee.itch.io/tls","https://store.steampowered.com/app/2986400/","https://store.steampowered.com/app/1768640/","https://store.steampowered.com/app/1783110/"};
   for(int j=0;j<games.length;j++){games[j].cover=new File(input,names[j]).getAbsolutePath();games[j].source=links[j];games[j].description="Dữ liệu minh họa giao diện. Ảnh giới thiệu từ trang chính thức; game chưa được kiểm thử trong ảnh này.";games[j].releaseDate="";games[j].entry=games[j].engine.startsWith("RPG Maker M")?"www/index.html":"";}
  }
  a.games.clear();a.games.addAll(Arrays.asList(g,h,k,l));a.tab="Thư viện";a.render();render(a,"01-library");
  a.getSharedPreferences("appearance",0).edit().putString("mode","Tối").commit();a.render();render(a,"06-library-dark");
  a.getSharedPreferences("appearance",0).edit().putString("mode","Sáng").commit();
  a.tab="Engine";a.render();render(a,"03-engines");
  File pv=new File(a.getFilesDir(),"previews/"+g.id);pv.mkdirs();
  if(actual){
   for(String n:new String[]{"tls-map-1.png","tls-map-2.png"}){File f=new File(input,n);if(f.isFile())java.nio.file.Files.copy(f.toPath(),new File(pv,n).toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}
  }else{art(pv,"Demo 1",0xff79abe0,0xff466c98,1);art(pv,"Demo 2",0xff76c99f,0xff46816f,2);}
  a.detail(g);render(a,"04-work-detail");
  Game fresh=sample(a,actual?"Roundscape Adorevia":"Distant Echo","RPG Maker MV",actual?"":"RJ-DEMO-05",actual?"Arvus Games":"Demo Studio",0xffd7b1a3,0xff785a75,5);
  Game fresh2=sample(a,actual?"Leap of Faith":"New World","Ren'Py",actual?"":"RJ-DEMO-06",actual?"DriftyGames":"Demo Studio",0xffd3cf9d,0xff57857d,6);
  if(actual){fresh.cover=h.cover;fresh2.cover=k.cover;}
  fresh.path="/storage/emulated/0/Download/Yuri VNSVault/"+fresh.title;fresh2.path="/storage/emulated/0/Download/Yuri VNSVault/"+fresh2.title;
  a.reviewImport(new ArrayList<>(Arrays.asList(fresh,fresh2)));render(a,"02-batch-import");
  Intent i=new Intent(a,TranslatorActivity.class).putExtra("game",g.json().toString());
  TranslatorActivity tr=Robolectric.buildActivity(TranslatorActivity.class,i).setup().get();render(tr,"05-translation",1200);
  assertNotNull(tr.providerButton);assertNotNull(tr.enableSwitch);
  tr.finish();a.finish();
 }
}
