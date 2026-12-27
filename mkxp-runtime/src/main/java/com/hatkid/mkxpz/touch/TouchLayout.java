package com.hatkid.mkxpz.touch;

import android.content.Context;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** A set of touch controls, saved per game as JSON (files/touch/<game id>.json). */
public class TouchLayout
{
    public final List<TouchControl> controls = new ArrayList<>();
    /** Touches outside the controls act as a mouse (left click, long press = right). */
    public boolean mouseMode;

    /** Select a literal keyboard key or a standard RPG control. */
    public static final Object[][] KEYS = keyChoices(false);
    public static final Object[][] WEB_KEYS = keyChoices(true);
    private static Object[][] keyChoices(boolean web) {
        List<Object[]> keys = new ArrayList<>();
        if (!web) {
            keys.addAll(java.util.Arrays.asList(new Object[][]{
                {"A (Z)",KeyEvent.KEYCODE_Z},{"B (X)",KeyEvent.KEYCODE_X},{"C (C)",KeyEvent.KEYCODE_C},
                {"X (A)",KeyEvent.KEYCODE_A},{"Y (S)",KeyEvent.KEYCODE_S},{"Z (D)",KeyEvent.KEYCODE_D},
                {"L (Q)",KeyEvent.KEYCODE_Q},{"R (W)",KeyEvent.KEYCODE_W}
            }));
        }
        for(int i=0;i<26;i++) keys.add(new Object[]{String.valueOf((char)('A'+i)),KeyEvent.KEYCODE_A+i});
        for(int i=0;i<10;i++) keys.add(new Object[]{String.valueOf(i),KeyEvent.KEYCODE_0+i});
        keys.addAll(java.util.Arrays.asList(new Object[][]{
            {"Shift",KeyEvent.KEYCODE_SHIFT_LEFT},{"Ctrl",KeyEvent.KEYCODE_CTRL_LEFT},{"Alt",KeyEvent.KEYCODE_ALT_LEFT},
            {"Enter",KeyEvent.KEYCODE_ENTER},{"Esc",KeyEvent.KEYCODE_ESCAPE},{"Space",KeyEvent.KEYCODE_SPACE},
            {"Tab",KeyEvent.KEYCODE_TAB},{"Backspace",KeyEvent.KEYCODE_DEL},{"Delete",KeyEvent.KEYCODE_FORWARD_DEL},
            {"↑",KeyEvent.KEYCODE_DPAD_UP},{"↓",KeyEvent.KEYCODE_DPAD_DOWN},{"←",KeyEvent.KEYCODE_DPAD_LEFT},{"→",KeyEvent.KEYCODE_DPAD_RIGHT},
            {"Home",KeyEvent.KEYCODE_MOVE_HOME},{"End",KeyEvent.KEYCODE_MOVE_END},
            {"PgUp",KeyEvent.KEYCODE_PAGE_UP},{"PgDn",KeyEvent.KEYCODE_PAGE_DOWN},
            {"Insert",KeyEvent.KEYCODE_INSERT},{"-",KeyEvent.KEYCODE_MINUS},{"=",KeyEvent.KEYCODE_EQUALS},
            {"@",KeyEvent.KEYCODE_AT},{"#",KeyEvent.KEYCODE_POUND},{"+",KeyEvent.KEYCODE_NUMPAD_ADD},{"*",KeyEvent.KEYCODE_NUMPAD_MULTIPLY},
            {"Numpad /",KeyEvent.KEYCODE_NUMPAD_DIVIDE},{"(",KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN},{")",KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN},{"`",KeyEvent.KEYCODE_GRAVE},
            {",",KeyEvent.KEYCODE_COMMA},{".",KeyEvent.KEYCODE_PERIOD},{"/",KeyEvent.KEYCODE_SLASH},
            {";",KeyEvent.KEYCODE_SEMICOLON},{"[",KeyEvent.KEYCODE_LEFT_BRACKET},{"]",KeyEvent.KEYCODE_RIGHT_BRACKET},
            {"'",KeyEvent.KEYCODE_APOSTROPHE},{"\\",KeyEvent.KEYCODE_BACKSLASH}
        }));
        for(int i=0;i<12;i++) keys.add(new Object[]{"F"+(i+1),KeyEvent.KEYCODE_F1+i});
        return keys.toArray(new Object[0][]);
    }

    public static final int MAX_CONTROLS = 100;
    public static String webId(String gameId) { return "web-" + gameId; }

    public static File fileFor(Context c, String gameId)
    {
        File dir = new File(c.getFilesDir(), "touch");
        if (!dir.isDirectory())
            dir.mkdirs();
        return new File(dir, gameId.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
    }

    public static TouchLayout load(Context c, String gameId, boolean oneshot) {
        return load(c,gameId,oneshot,false);
    }

    public static TouchLayout load(Context c, String gameId, boolean oneshot, boolean web)
    {
        File f = fileFor(c, gameId);
        // AtomicFile may restore the .bak version. Bound the actual stream, not
        // the old base file length, so a recovered file cannot be truncated.
        if (f.isFile() || new File(f.getPath()+".bak").isFile()) {
            try (InputStream in = new android.util.AtomicFile(f).openRead(); ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] bytes=new byte[4096];int n;
                while((n=in.read(bytes))!=-1){if(out.size()+n>262144)throw new java.io.IOException("Touch layout too large");out.write(bytes,0,n);}
                JSONObject raw=new JSONObject(out.toString("UTF-8"));
                TouchLayout old=fromJson(raw),updated=upgradeSaved(raw,old,oneshot,web);
                // Only migrate a positively identified old stock template. Never
                // rewrite custom/empty layouts or an explicitly chosen classic v2 layout.
                if(updated!=old)updated.save(c,gameId);
                return updated;
            } catch (Exception ignored) {}
        }
        return web ? webDefault() : oneshot ? oneshotDefault() : genericDefault();
    }

    public static TouchLayout upgradeSaved(JSONObject raw,boolean oneshot,boolean web){
        return upgradeSaved(raw,fromJson(raw),oneshot,web);
    }
    private static TouchLayout upgradeSaved(JSONObject raw,TouchLayout old,boolean oneshot,boolean web){
        if(oneshot||raw.optInt("version",0)!=1)return old;
        JSONArray rows=raw.optJSONArray("controls");
        if(rows==null||rows.length()!=old.controls.size()||rows.length()==0)return old;
        // Unknown row properties indicate a custom/newer schema; be conservative.
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)return old;
            java.util.Iterator<String> keys=row.keys();while(keys.hasNext()){
                String key=keys.next();if(!java.util.Arrays.asList("type","key","label","x","y","size","opacity","toggle").contains(key))return old;
            }
            for(String key:new String[]{"type","key","label","x","y","size","opacity","toggle"})if(!row.has(key))return old;
            // Require an explicitly valid v1 row: do not migrate malformed values
            // that happen to normalize to a default during JSON decoding.
            TouchControl decoded=old.controls.get(i);
            if(!decoded.type.equals(row.optString("type"))||decoded.key!=row.optInt("key",-1)||!decoded.label.equals(row.optString("label"))||
               (float)row.optDouble("x",Double.NaN)!=decoded.x||(float)row.optDouble("y",Double.NaN)!=decoded.y||
               (float)row.optDouble("size",Double.NaN)!=decoded.size||row.optInt("opacity",-1)!=decoded.opacity||!(row.opt("toggle") instanceof Boolean))return old;
        }
        TouchLayout classic=web?classicWebDefault():classicRgssDefault();classic.mouseMode=old.mouseMode;
        if(!EditorHistory.same(old,classic))return old;
        TouchLayout modern=web?webDefault():genericDefault();modern.mouseMode=old.mouseMode;return modern;
    }

    public boolean save(Context c,String gameId) {
        android.util.AtomicFile atomic=new android.util.AtomicFile(fileFor(c,gameId));
        FileOutputStream out=null;
        try{
            byte[] bytes=toJson().toString(2).getBytes("UTF-8");
            out=atomic.startWrite();out.write(bytes);atomic.finishWrite(out);return true;
        }catch(Exception e){if(out!=null)atomic.failWrite(out);return false;}
    }

    public JSONObject toJson() throws Exception
    {
        JSONObject o = new JSONObject();
        o.put("version", 2);
        o.put("mouseMode", mouseMode);
        JSONArray a = new JSONArray();
        for (TouchControl t : controls)
            a.put(t.toJson());
        o.put("controls", a);
        return o;
    }

    public static TouchLayout fromJson(JSONObject o)
    {
        TouchLayout l = new TouchLayout();
        l.mouseMode = o.optBoolean("mouseMode", false);
        JSONArray a = o.optJSONArray("controls");
        if (a != null)
            for (int i = 0; i < Math.min(a.length(),MAX_CONTROLS); i++) {
                JSONObject c = a.optJSONObject(i);
                if (c != null) {
                    TouchControl t=TouchControl.fromJson(c);
                    if (TouchControl.DPAD.equals(t.type) || TouchControl.MOUSE.equals(t.type) ||
                        (TouchControl.BUTTON.equals(t.type) && t.key>0 && t.key<=1000)) l.controls.add(t);
                }
            }
        return l;
    }

    private static TouchControl b(int key, String label, float x, float y)
    {
        return new TouchControl(TouchControl.BUTTON, key, label, x, y, 54);
    }

    /** Standard RPG Maker layout: D-pad + A B C X Y Z L R + modifiers. */
    public static TouchLayout classicRgssDefault()
    {
        TouchLayout l = new TouchLayout();
        l.controls.add(new TouchControl(TouchControl.DPAD, 0, "", 0.13f, 0.68f, 150));
        l.controls.add(b(KeyEvent.KEYCODE_C, "C", 0.93f, 0.62f));
        l.controls.add(b(KeyEvent.KEYCODE_X, "B", 0.85f, 0.76f));
        l.controls.add(b(KeyEvent.KEYCODE_Z, "A", 0.77f, 0.88f));
        l.controls.add(b(KeyEvent.KEYCODE_A, "X", 0.85f, 0.48f));
        l.controls.add(b(KeyEvent.KEYCODE_S, "Y", 0.93f, 0.36f));
        l.controls.add(b(KeyEvent.KEYCODE_D, "Z", 0.77f, 0.62f));
        l.controls.add(b(KeyEvent.KEYCODE_Q, "L", 0.06f, 0.12f));
        l.controls.add(b(KeyEvent.KEYCODE_W, "R", 0.94f, 0.12f));
        l.controls.add(b(KeyEvent.KEYCODE_SHIFT_LEFT, "SHIFT", 0.06f, 0.30f));
        l.controls.add(b(KeyEvent.KEYCODE_CTRL_LEFT, "CTRL", 0.06f, 0.44f));
        l.controls.add(b(KeyEvent.KEYCODE_ALT_LEFT, "ALT", 0.14f, 0.30f));
        return l;
    }

    /** Web games keep the established confirm/cancel/run/space bindings. */
    public static TouchLayout classicWebDefault() {
        TouchLayout l=new TouchLayout();
        l.controls.add(new TouchControl(TouchControl.DPAD,0,"",0.20f,0.79f,130));
        l.controls.add(b(KeyEvent.KEYCODE_ENTER,"A",0.94f,0.78f));
        l.controls.add(b(KeyEvent.KEYCODE_ESCAPE,"B",0.85f,0.93f));
        l.controls.add(b(KeyEvent.KEYCODE_SHIFT_LEFT,"X",0.94f,0.60f));
        l.controls.add(b(KeyEvent.KEYCODE_SPACE,"Y",0.85f,0.78f));
        return l;
    }

    private static TouchControl shaped(String type,int key,String label,float x,float y,float size,String shape){
        TouchControl c=new TouchControl(type,key,label,x,y,size);c.shape=shape;return c;
    }
    /** Literal PC key labels and spacing, shared by MV/MZ and the RGSS family. */
    private static TouchLayout modernDefault(){
        TouchLayout l=new TouchLayout();
        l.controls.add(shaped(TouchControl.DPAD,0,"",.118f,.778f,132,TouchControl.SEGMENTED));
        l.controls.add(shaped(TouchControl.BUTTON,KeyEvent.KEYCODE_ENTER,"ENTER",.10f,.50f,40,TouchControl.WIDE));
        l.controls.add(shaped(TouchControl.BUTTON,KeyEvent.KEYCODE_ESCAPE,"ESCAPE",.855f,.50f,40,TouchControl.WIDE));
        l.controls.add(shaped(TouchControl.BUTTON,KeyEvent.KEYCODE_Z,"Z",.80f,.685f,54,TouchControl.CIRCLE));
        l.controls.add(shaped(TouchControl.BUTTON,KeyEvent.KEYCODE_X,"X",.89f,.685f,54,TouchControl.CIRCLE));
        l.controls.add(shaped(TouchControl.BUTTON,KeyEvent.KEYCODE_SHIFT_LEFT,"SHIFT LEFT",.80f,.86f,54,TouchControl.CIRCLE));
        l.controls.add(shaped(TouchControl.BUTTON,KeyEvent.KEYCODE_SPACE,"SPACE",.89f,.86f,54,TouchControl.CIRCLE));
        return l;
    }
    public static TouchLayout webDefault(){return modernDefault();}
    public static TouchLayout genericDefault(){return modernDefault();}

    /** OneShot: every key the PC version uses. */
    public static TouchLayout oneshotDefault()
    {
        TouchLayout l = new TouchLayout();
        l.controls.add(new TouchControl(TouchControl.DPAD, 0, "", 0.13f, 0.68f, 150));
        l.controls.add(b(KeyEvent.KEYCODE_C, "OK", 0.93f, 0.62f));        // ACTION
        l.controls.add(b(KeyEvent.KEYCODE_X, "BACK", 0.85f, 0.76f));      // CANCEL
        TouchControl run = b(KeyEvent.KEYCODE_Z, "RUN", 0.77f, 0.88f);    // RUN (hold)
        run.toggle = true;
        l.controls.add(run);
        l.controls.add(b(KeyEvent.KEYCODE_A, "MENU", 0.85f, 0.48f));      // MENU
        l.controls.add(b(KeyEvent.KEYCODE_S, "ITEMS", 0.93f, 0.36f));     // ITEMS
        l.controls.add(b(KeyEvent.KEYCODE_D, "DESEL", 0.77f, 0.62f));     // DEACTIVATE item
        l.controls.add(b(KeyEvent.KEYCODE_W, "FAST", 0.94f, 0.12f));      // fast text (R)
        l.controls.add(b(KeyEvent.KEYCODE_F1, "KEYS", 0.06f, 0.12f));     // F1: configure controls
        return l;
    }
}
