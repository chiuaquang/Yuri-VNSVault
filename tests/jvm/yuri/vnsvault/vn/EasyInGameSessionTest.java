package yuri.vnsvault.vn;
import android.content.*;import java.io.*;import java.nio.file.*;import java.util.*;import org.json.*;
public final class EasyInGameSessionTest {
 static int n;static void check(boolean b){if(!b)throw new AssertionError("check "+n);n++;}
 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("easy-inline-settings-").toFile();Context c=new Context(tmp,tmp);
  Game g=new Game(new JSONObject().put("id",UUID.randomUUID().toString()).put("engine","RPG Maker 2000/2003").put("title","Test").put("path",tmp.getPath()));
  String id=g.id,token=UUID.randomUUID().toString();SharedPreferences p=c.getSharedPreferences("translation",0),s=EasyNativeBridge.config(c);
  p.edit().putBoolean(id,true).putBoolean(id+"-easy-live",true).putString(id+"-source-lang","en").putString(id+"-target-lang","vi").commit();
  ModelSettings.setGameChoice(c,g,"mlkit");s.edit().putString(id+"-token",token).putString(id+"-source","en").putString(id+"-target","vi").putString(id+"-next-source","en").putString(id+"-next-target","vi").putString(id+"-choice","mlkit").putBoolean(id+"-live",true).putLong(id+"-revision",1).commit();
  check(EasyNativeBridge.approved(c,g,token,"en","vi","mlkit",1));
  check(!EasyNativeBridge.approved(c,g,token,"en","vi","mlkit",0));
  check(!EasyNativeBridge.approved(c,g,"wrong","en","vi","mlkit",1));
  check(!EasyNativeBridge.approved(c,g,token,"ja","vi","mlkit",1));
  check(!EasyNativeBridge.approved(c,g,token,"en","ja","mlkit",1));
  p.edit().putString(id+"-source-lang","ja").commit();
  check(!EasyNativeBridge.approved(c,g,token,"en","vi","mlkit",1)); // unrelated external pair edit stops old requests
  s.edit().putString(id+"-next-source","ja").putLong(id+"-revision",2).commit();
  check(EasyNativeBridge.approved(c,g,token,"en","vi","mlkit",2)); // native PO retains old active pair, next pair persisted
  check(!EasyNativeBridge.approved(c,g,token,"ja","vi","mlkit",2));
  ModelSettings.setGameChoice(c,g,"google");s.edit().putString(id+"-choice","google").putLong(id+"-revision",3).commit();
  check(!EasyNativeBridge.approved(c,g,token,"en","vi","google",3)); // no new provider consent
  p.edit().putString(id+"-easy-approved","google").commit();
  check(EasyNativeBridge.approved(c,g,token,"en","vi","google",3));
  check(!EasyNativeBridge.approved(c,g,token,"en","vi","mlkit",3));
  p.edit().putBoolean(id+"-dictionary-only",true).commit();check(!EasyNativeBridge.approved(c,g,token,"en","vi","google",3));
  p.edit().putBoolean(id+"-dictionary-only",false).putBoolean(id+"-easy-live",false).commit();check(!EasyNativeBridge.approved(c,g,token,"en","vi","google",3));
  p.edit().putBoolean(id+"-easy-live",true).putBoolean(id,false).commit();check(!EasyNativeBridge.approved(c,g,token,"en","vi","google",3));
  System.out.println("EasyRPG authenticated settings session policy: "+n+" checks");
 }
}
