package com.hatkid.mkxpz.touch;

import android.view.KeyEvent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

public final class VirtualControlsTest {
    static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);System.out.println("PASS "+what);}
    public static void main(String[] args)throws Exception{
        Set<Integer> all=new HashSet<>();
        for(Object[] item:TouchLayout.WEB_KEYS){
            int key=(Integer)item[1];all.add(key);
            check(WebKeySpec.forAndroid(key)!=null,"DOM mapping "+item[0]);
        }
        check(all.size()==TouchLayout.WEB_KEYS.length,"unique literal key choices");
        for(int i=0;i<26;i++){
            int code=KeyEvent.KEYCODE_A+i;
            WebKeySpec spec=WebKeySpec.forAndroid(code);
            check(all.contains(code)&&spec.number==65+i&&spec.code.equals("Key"+(char)('A'+i)),"A-Z code "+(char)('A'+i));
        }
        for(int i=0;i<10;i++){
            WebKeySpec spec=WebKeySpec.forAndroid(KeyEvent.KEYCODE_0+i);
            check(spec.number==48+i&&spec.key.equals(""+i)&&spec.code.equals("Digit"+i),"number "+i);
        }
        for(int i=0;i<12;i++)check(WebKeySpec.forAndroid(KeyEvent.KEYCODE_F1+i).number==112+i,"function key F"+(i+1));
        Set<Integer> rgss=new HashSet<>();
        for(Object[] item:TouchLayout.KEYS)rgss.add((Integer)item[1]);
        check(rgss.containsAll(all),"all literal keys available on RGSS");
        check(WebKeySpec.forAndroid(-1)==null,"invalid key rejected");
        TouchLayout web=TouchLayout.webDefault(),nativeLayout=TouchLayout.genericDefault();
        check(web.controls.size()==7&&web.controls.get(1).key==KeyEvent.KEYCODE_ENTER&&TouchControl.WIDE.equals(web.controls.get(1).shape)&&TouchControl.SEGMENTED.equals(web.controls.get(0).shape),"MV/MZ modern layout has wide Enter and segmented D-pad");
        check(TouchLayout.classicWebDefault().controls.size()==5,"classic web preset available");
        check(nativeLayout.controls.size()==7&&nativeLayout.controls.get(3).key==KeyEvent.KEYCODE_Z,"RGSS modern default sends literal Z");
        check(TouchLayout.classicRgssDefault().controls.size()==12,"classic RGSS preset retains all old keys");
        TouchControl added=new TouchControl(TouchControl.BUTTON,KeyEvent.KEYCODE_T,"My T",.35f,.44f,74);
        web.controls.add(added);added.toggle=true;added.opacity=55;
        TouchLayout copy=TouchLayout.fromJson(new JSONObject(web.toJson().toString()));
        TouchControl got=copy.controls.get(copy.controls.size()-1);
        check(TouchControl.WIDE.equals(copy.controls.get(1).shape)&&TouchControl.SEGMENTED.equals(copy.controls.get(0).shape),"custom shape roundtrip");
        check(got.key==added.key&&got.label.equals(added.label)&&got.x==added.x&&got.y==added.y&&got.toggle&&got.opacity==55&&got.size==74,"custom control position/size/label/toggle/alpha survives JSON");
        check(!TouchLayout.webId("game1").equals(TouchLayout.webId("game2"))&&!TouchLayout.webId("game1").equals("game1"),"separate web game and RGSS identifiers");
        TouchControl invalid=TouchControl.fromJson(new JSONObject("{\"x\":99,\"y\":-1,\"size\":9000,\"opacity\":-1}"));
        check(invalid.x==.98f&&invalid.y==.02f&&invalid.size==290&&invalid.opacity==5,"clamp damaged layout fields");
        JSONArray rows=new JSONArray();
        for(int i=0;i<150;i++)rows.put(added.toJson());
        check(TouchLayout.fromJson(new JSONObject().put("controls",rows)).controls.size()==TouchLayout.MAX_CONTROLS,"bounded layout size");
        check(TouchLayout.fromJson(new JSONObject().put("controls",new JSONArray())).controls.isEmpty(),"zero custom controls retained");
        List<String> sent=new ArrayList<>();
        HeldKeys held=new HeldKeys((k,d)->sent.add(k+":"+d));
        held.down(65);held.down(65);held.up(65);held.up(65);held.up(65);
        check(sent.equals(Arrays.asList("65:true","65:false")),"multipointer key releases only once");
        sent.clear();held.down(16);held.down(90);held.down(90);held.releaseAll();held.releaseAll();
        check(sent.size()==4&&sent.contains("16:false")&&sent.contains("90:false"),"all held modifiers and keys released after hide/pause");
    }
}
