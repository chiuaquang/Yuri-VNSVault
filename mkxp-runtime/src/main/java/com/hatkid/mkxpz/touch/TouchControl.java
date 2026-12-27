package com.hatkid.mkxpz.touch;

import org.json.JSONException;
import org.json.JSONObject;

/** One on-screen control: the D-pad, a key button or the mouse toggle. */
public class TouchControl
{
    public static final String DPAD = "dpad";
    public static final String BUTTON = "button";
    public static final String MOUSE = "mouse";

    public String type = BUTTON;
    public static final String CIRCLE="circle", WIDE="wide", RECTANGLE="rectangle", ROUNDED="rounded", SEGMENTED="segmented";
    public String shape=CIRCLE;
    /** Android key code sent to the game (BUTTON only). */
    public int key;
    public String label = "";
    /** Centre, as a fraction of the screen width / height. */
    public float x;
    public float y;
    /** Diameter in dp. */
    public float size = 56;
    /** Independent width for rectangular buttons; zero preserves the old automatic width. */
    public float width = 0;
    /** Optional platform haptic feedback for this physical control. */
    public boolean haptic;
    public boolean rectangular() {
        return BUTTON.equals(type)&&(WIDE.equals(shape)||RECTANGLE.equals(shape)||ROUNDED.equals(shape));
    }
    public float widthDp() {
        if (!rectangular()) return size;
        return width>0?width:(WIDE.equals(shape)?size*2.8f:size);
    }
    /** 0..100 */
    public int opacity = 100;
    /** Tap once to hold the key down, tap again to release (e.g. RUN). */
    public boolean toggle;

    // runtime state
    transient boolean pressed;
    transient boolean latched;

    public TouchControl() {}

    public TouchControl(String type, int key, String label, float x, float y, float size)
    {
        this.type = type;
        this.key = key;
        this.label = label;
        this.x = x;
        this.y = y;
        this.size = size;
    }

    public JSONObject toJson() throws JSONException
    {
        JSONObject o = new JSONObject();
        o.put("type", type);
        if(!CIRCLE.equals(shape))o.put("shape",shape);
        o.put("key", key);
        o.put("label", label);
        o.put("x", (double) x);
        o.put("y", (double) y);
        o.put("size", (double) size);
        if(rectangular()&&width>0)o.put("width", (double)width);
        if(haptic)o.put("haptic",true);
        o.put("opacity", opacity);
        o.put("toggle", toggle);
        return o;
    }

    private static float bounded(double v,float lo,float hi,float fallback) {
        return Double.isFinite(v)?(float)Math.max(lo,Math.min(hi,v)):fallback;
    }

    public static TouchControl fromJson(JSONObject o)
    {
        TouchControl c = new TouchControl();
        c.type = o.optString("type", BUTTON);
        String style=o.optString("shape",CIRCLE);
        c.shape=TouchControl.BUTTON.equals(c.type)&&(WIDE.equals(style)||RECTANGLE.equals(style)||ROUNDED.equals(style))?style:TouchControl.DPAD.equals(c.type)&&SEGMENTED.equals(style)?SEGMENTED:CIRCLE;
        c.key = o.optInt("key", 0);
        c.label = o.optString("label", "");
        if(c.label.length()>24) c.label=c.label.substring(0,24);
        c.x = bounded(o.optDouble("x", 0.5),0.02f,0.98f,0.5f);
        c.y = bounded(o.optDouble("y", 0.5),0.02f,0.98f,0.5f);
        c.size = bounded(o.optDouble("size", 56),30,290,56);
        c.width = c.rectangular()&&o.optDouble("width",0)>0?bounded(o.optDouble("width",0),30,290,0):0;
        c.haptic = o.optBoolean("haptic",false);
        c.opacity = Math.max(5,Math.min(100,o.optInt("opacity", 100)));
        c.toggle = o.optBoolean("toggle", false);
        return c;
    }
}
