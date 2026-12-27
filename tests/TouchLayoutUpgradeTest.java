package com.hatkid.mkxpz.touch;
import org.json.*;
import android.view.KeyEvent;
public final class TouchLayoutUpgradeTest {
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);System.out.println("PASS "+label);}
 static JSONObject old(TouchLayout t)throws Exception{return t.toJson().put("version",1);}
 public static void main(String[] args)throws Exception{
  for(boolean web:new boolean[]{true,false}){
   String name=web?"Web MV/MZ":"SDL XP/VX/VX Ace";
   TouchLayout classic=web?TouchLayout.classicWebDefault():TouchLayout.classicRgssDefault();
   TouchLayout newDefault=web?TouchLayout.webDefault():TouchLayout.genericDefault();
   check(EditorHistory.same(TouchLayout.upgradeSaved(old(classic),false,web),newDefault),name+" exact stock v1 becomes modern");
   classic.mouseMode=true;TouchLayout modern=TouchLayout.upgradeSaved(old(classic),false,web);check(modern.mouseMode&&modern.controls.size()==7,name+" old mouse preference retained");
   classic.controls.get(0).x+=.04f;TouchControl custom=new TouchControl(TouchControl.BUTTON,KeyEvent.KEYCODE_P,"P tùy chỉnh",.5f,.5f,44);custom.opacity=52;classic.controls.add(custom);
   check(EditorHistory.same(classic,TouchLayout.upgradeSaved(old(classic),false,web)),name+" custom controls unchanged");
   TouchLayout empty=new TouchLayout();check(TouchLayout.upgradeSaved(old(empty),false,web).controls.isEmpty(),name+" intentionally empty layout remains empty");
   classic=web?TouchLayout.classicWebDefault():TouchLayout.classicRgssDefault();check(EditorHistory.same(classic,TouchLayout.upgradeSaved(classic.toJson(),false,web)),name+" explicitly saved classic v2 retained");
   JSONObject uncertain=old(classic);uncertain.getJSONArray("controls").getJSONObject(0).put("customMetadata",true);check(EditorHistory.same(classic,TouchLayout.upgradeSaved(uncertain,false,web)),name+" unknown v1 properties do not trigger migration");
   JSONObject damaged=old(classic);damaged.getJSONArray("controls").getJSONObject(0).remove("opacity");check(EditorHistory.same(classic,TouchLayout.upgradeSaved(damaged,false,web)),name+" damaged v1 row not auto-converted");
   check(TouchLayout.upgradeSaved(old(classic),false,web).toJson().getInt("version")==2,name+" migration writes schema v2");
  }
  TouchLayout one=TouchLayout.oneshotDefault();check(EditorHistory.same(one,TouchLayout.upgradeSaved(old(one),true,false)),"OneShot layout unchanged");
 }
}
