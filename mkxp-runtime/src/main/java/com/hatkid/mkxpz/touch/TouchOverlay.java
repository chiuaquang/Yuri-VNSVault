package com.hatkid.mkxpz.touch;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.hatkid.mkxpz.R;
import com.hatkid.mkxpz.ui.Ui;

import org.libsdl.app.SDLActivity;

/**
 * On-screen controls drawn from a {@link TouchLayout}. Play mode sends keys (and
 * mouse events in mouse mode) to the game; edit mode lets the player move,
 * resize, fade, add and remove controls.
 */
public class TouchOverlay extends FrameLayout
{
    public interface Listener
    {
        void onLayoutSaved(TouchLayout layout);
        void onEditorClosed();
    }

    public interface KeySink { void send(int key,boolean down); }
    private final KeySink webSink;
    private final boolean web;
    private final HeldKeys pressedKeys;
    private final Context ctx;
    private final String gameId;
    private final boolean oneshot;
    private TouchLayout layout;
    private VirtualPointerView pointerView;
    private Listener listener;

    /** Global multipliers from the launcher settings. */
    private float globalOpacity = 0.3f;
    private float globalScale = 1f;
    private boolean diagonal;

    private boolean editing;
    private boolean autoHidden;
    private TouchControl selected;
    private FrameLayout editorPanel;
    private View undoIcon,editIcon;
    private TextView selectedCount;
    private EditorHistory history;
    private EditorHistory.Snapshot dragBefore;
    private int dragPointer=-1;
    private boolean panelMoved;
    private float panelFractionX,panelFractionY;
    private int panelWidth,panelHeight;
    private float panelDragX,panelDragY,panelStartX,panelStartY;
    private boolean panelDragging;
    private LinearLayout keyboardPanel;
    private boolean keyboardOnly;
    private int keyboardPage=KeyboardPages.LETTERS;
    private long keyboardGeneration,keyboardReleaseEpoch;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    // pointer id -> what it is holding
    private final SparseArray<TouchControl> held = new SparseArray<>();
    private final SparseArray<int[]> dpadKeys = new SparseArray<>();
    private int mousePointer = -1;
    private boolean mouseRight;
    private float dragDx, dragDy,dragStartX,dragStartY;
    private boolean dragMoved;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable longPress;

    public TouchOverlay(Context c, String gameId, boolean oneshot)
    {
        this(c,gameId,oneshot,null);
    }

    /** The same editor can send DOM events to a WebView instead of SDL. */
    public TouchOverlay(Context c,String gameId,boolean oneshot,KeySink webSink) {
        super(c);
        ctx = c;
        this.webSink=webSink;
        this.web=webSink!=null;
        this.pressedKeys=new HeldKeys((key,down)->{if(web)webSink.send(key,down);else if(down)SDLActivity.onNativeKeyDown(key);else SDLActivity.onNativeKeyUp(key);});
        this.gameId = web?TouchLayout.webId(gameId):gameId;
        this.oneshot = oneshot;
        setWillNotDraw(false);
        layout = loadLayout();
        stroke.setStyle(Paint.Style.STROKE);
        textP.setTextAlign(Paint.Align.CENTER);
        textP.setFakeBoldText(true);
    }

    private TouchLayout loadLayout() {
        TouchLayout out=TouchLayout.load(ctx,gameId,oneshot,web);
        if(web){out.mouseMode=false;out.controls.removeIf(c->TouchControl.MOUSE.equals(c.type)||
            (TouchControl.BUTTON.equals(c.type)&&WebKeySpec.forAndroid(c.key)==null));}
        return out;
    }

    public void setListener(Listener l) { listener = l; }

    public void setGlobal(int opacityPct, int scalePct, boolean diagonal)
    {
        globalOpacity = Math.max(5, opacityPct) / 100f;
        globalScale = Math.max(30, scalePct) / 100f;
        this.diagonal = diagonal;
        invalidate();
    }

    public boolean isDiagonal(){return diagonal;}
    public void setDiagonal(boolean enabled){
        if(diagonal==enabled)return;
        releaseAll();diagonal=enabled;invalidate();
    }

    public TouchLayout getLayout() { return layout; }
    /** Effective hit bounds in parent coordinates, including the hit slop. */
    public java.util.ArrayList<int[]> menuObstacles(int width,int height)
    {
        java.util.ArrayList<int[]> out=new java.util.ArrayList<>();
        for(TouchControl c:layout.controls){
            float rx=radiusX(c)*1.15f,r=radius(c)*1.15f,cx=clampPixels(c.x*width,rx/1.15f,width),cy=clampPixels(c.y*height,r/1.15f,height);
            if(!Float.isFinite(r)||!Float.isFinite(cx)||!Float.isFinite(cy)||r<=0)continue;
            out.add(new int[]{(int)Math.floor(cx-rx),(int)Math.floor(cy-r),(int)Math.ceil(cx+rx),(int)Math.ceil(cy+r)});
        }
        return out;
    }


    /** Pointer view sits below the controller; route uncovered touches directly so
     * a virtual key and a mouse gesture can be active on separate fingers. */
    public void setPointerView(VirtualPointerView pointer){
        if(pointerView!=null&&pointerView!=pointer)pointerView.enable(false);
        pointerView=pointer;
        if(pointer!=null&&!web)pointer.enable(layout.mouseMode&&!editing);
    }

    public boolean isMouseMode() { return layout.mouseMode; }

    public void setMouseMode(boolean on)
    {
        if(web||layout.mouseMode==on)return;
        EditorHistory.Snapshot before=editing?historySnapshot():null;
        layout.mouseMode=on;
        if(editing)record(before);else {
            layout.save(ctx,gameId);
            if(pointerView!=null)pointerView.enable(on);
        }
        invalidate();
    }

    /** Hidden while a physical controller / keyboard is used. */
    public void setAutoHidden(boolean hidden)
    {
        if (autoHidden == hidden)
            return;
        autoHidden = hidden;
        if (hidden)
            releaseAll();
        invalidate();
    }

    public boolean isAutoHidden() { return autoHidden; }

    // ------------------------------------------------------------ geometry

    private float px(TouchControl c) { return clampPixels(c.x*getWidth(),radiusX(c),getWidth()); }
    private float py(TouchControl c) { return clampPixels(c.y*getHeight(),radius(c),getHeight()); }
    static float clampPixels(float value,float r,int extent) {
        float pad=Math.min(Math.max(0,r),extent/2f);
        return Math.max(pad,Math.min(extent-pad,value));
    }
    private float radius(TouchControl c) { return Ui.dp(ctx, c.size) * (editing ? 1f : globalScale) / 2f; }
    private float radiusX(TouchControl c){return c.rectangular()?Ui.dp(ctx,c.widthDp())*(editing?1f:globalScale)/2f:radius(c);}

    private TouchControl hit(float x, float y)
    {
        TouchControl best = null;
        float bestD = Float.MAX_VALUE;
        for (TouchControl c : layout.controls) {
            float r = radius(c) * 1.15f;
            float dx = x - px(c), dy = y - py(c);
            float d = dx * dx + dy * dy;
            boolean inside=c.rectangular()?Math.abs(dx)<=radiusX(c)*1.15f&&Math.abs(dy)<=r:d<=r*r;
            if (inside && (d < bestD || (editing && d==bestD && c==selected))) {
                best = c;
                bestD = d;
            }
        }
        return best;
    }

    // -------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas canvas)
    {
        super.onDraw(canvas);
        if ((autoHidden && !editing)||keyboardOnly)
            return;
        if (getVisibility() != VISIBLE)
            return;
        if(editing){
            int step=Math.max(1,Ui.dp(ctx,16));
            fill.setColor(0x39000000);
            canvas.drawRect(0,0,getWidth(),getHeight(),fill);
            fill.setStrokeWidth(Math.max(1,Ui.dp(ctx,1)));
            for(int x=0,i=0;x<getWidth();x+=step,i++){
                fill.setColor(i%4==0?0x55FFFFFF:0x35FFFFFF);canvas.drawLine(x,0,x,getHeight(),fill);
            }
            for(int y=0,i=0;y<getHeight();y+=step,i++){
                fill.setColor(i%4==0?0x55FFFFFF:0x35FFFFFF);canvas.drawLine(0,y,getWidth(),y,fill);
            }
        }
        for (TouchControl c : layout.controls)
            drawControl(canvas, c);
        if(editing&&dragMoved&&selected!=null){
            fill.setColor(0xBBFFFFFF);fill.setStrokeWidth(Math.max(1,Ui.dp(ctx,1)));
            canvas.drawLine(px(selected),0,px(selected),getHeight(),fill);
            canvas.drawLine(0,py(selected),getWidth(),py(selected),fill);
        }
        if (layout.mouseMode && !editing && pointerView==null) {
            textP.setTextSize(Ui.dp(ctx, 11));
            textP.setColor(0x99FFFFFF);
            canvas.drawText("🖱", getWidth() / 2f, Ui.dp(ctx, 62), textP);
        }
    }

    private void drawControl(Canvas cv, TouchControl c)
    {
        float cx = px(c), cy = py(c), r = radius(c);
        float a = editing ? Math.max(0.35f, c.opacity / 100f) : globalOpacity * c.opacity / 100f;
        boolean on = c.pressed || c.latched;
        int alpha = (int) (255 * Math.min(1f, a * (on ? 1.8f : 1f)));
        fill.setColor(on ? Color.WHITE : 0xFF202020);
        fill.setAlpha(on ? alpha / 2 : alpha);
        stroke.setColor(c == selected ? 0xFFF5C542 : Color.WHITE);
        stroke.setAlpha(c == selected ? 255 : alpha);
        stroke.setStrokeWidth(Ui.dp(ctx, c == selected ? 3 : 1.5f));
        textP.setColor(Color.WHITE);
        textP.setAlpha(Math.min(255, alpha + 60));

        if (TouchControl.DPAD.equals(c.type)) {
            if(TouchControl.SEGMENTED.equals(c.shape)){
                float half=r*.30f,tip=r*.72f;android.graphics.Path arrow=new android.graphics.Path();
                for(int j=0;j<4;j++){cv.save();cv.rotate(j*90,cx,cy);arrow.reset();arrow.moveTo(cx-half,cy-r*.73f);arrow.lineTo(cx,cy-r);arrow.lineTo(cx+half,cy-r*.73f);arrow.lineTo(cx+half,cy-r*.16f);arrow.lineTo(cx-half,cy-r*.16f);arrow.close();cv.drawPath(arrow,fill);if(editing)cv.drawPath(arrow,stroke);cv.restore();}
                textP.setTextSize(r*.24f);cv.drawText("▲",cx,cy-tip+r*.12f,textP);cv.drawText("▼",cx,cy+tip+r*.12f,textP);cv.drawText("◀",cx-tip,cy+r*.12f,textP);cv.drawText("▶",cx+tip,cy+r*.12f,textP);return;
            }
            float w = r * 0.36f;
            // cross
            rect.set(cx - w, cy - r, cx + w, cy + r);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, fill);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, stroke);
            rect.set(cx - r, cy - w, cx + r, cy + w);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, fill);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, stroke);
            textP.setTextSize(w * 0.9f);
            float o = r * 0.72f;
            cv.drawText("▲", cx, cy - o + w * 0.3f, textP);
            cv.drawText("▼", cx, cy + o + w * 0.3f, textP);
            cv.drawText("◀", cx - o, cy + w * 0.3f, textP);
            cv.drawText("▶", cx + o, cy + w * 0.3f, textP);
            return;
        }
        if (TouchControl.MOUSE.equals(c.type) && layout.mouseMode)
            fill.setColor(0xFFF5C542);
        if(c.rectangular()){
            float rx=radiusX(c);rect.set(cx-rx,cy-r,cx+rx,cy+r);
            float rounding=TouchControl.RECTANGLE.equals(c.shape)?0:Math.min(Math.min(r,rx)*.35f,Ui.dp(ctx,12));
            if(TouchControl.WIDE.equals(c.shape))rounding=Ui.dp(ctx,4);
            cv.drawRoundRect(rect,rounding,rounding,fill);cv.drawRoundRect(rect,rounding,rounding,stroke);
        }else{cv.drawCircle(cx,cy,r,fill);cv.drawCircle(cx,cy,r,stroke);}
        String t = TouchControl.MOUSE.equals(c.type) ? "🖱" : c.label;
        float ts = r * (c.rectangular()?0.70f:t.length() <= 2 ? 0.75f : t.length() <= 5 ? 0.56f : 0.34f);
        textP.setTextSize(ts);
        float available=radiusX(c)*1.72f;
        float measured=textP.measureText(t);
        if(measured>available&&measured>0){ts*=available/measured;textP.setTextSize(ts);}
        cv.drawText(t, cx, cy + ts * 0.35f, textP);
        if (c.toggle) {
            textP.setTextSize(r * 0.28f);
            cv.drawText(c.latched ? "●" : "○", cx, cy + r * 0.75f, textP);
        }
    }

    // ---------------------------------------------------------------- input

    private void keyDown(int code) { if(web)pressedKeys.down(code);else for(int key:KeyboardPages.nativeSequence(code))pressedKeys.down(key); }
    private void keyUp(int code) { if(web)pressedKeys.up(code);else{int[] keys=KeyboardPages.nativeSequence(code);for(int i=keys.length-1;i>=0;i--)pressedKeys.up(keys[i]);} }
    public void releasePressed() { releaseAll(); }
    @Override protected void onVisibilityChanged(View changed,int visibility){
        super.onVisibilityChanged(changed,visibility);
        if(visibility!=VISIBLE&&layout!=null) releaseAll();
    }
    @Override protected void onDetachedFromWindow(){
        if(layout!=null)releaseAll();
        super.onDetachedFromWindow();
    }

    private void press(TouchControl c, int pointerId, float x, float y)
    {
        // Two fingers on the same control shouldn't execute a toggle twice.
        for(int i=0;i<held.size();i++)if(held.valueAt(i)==c)return;
        held.put(pointerId, c);
        if(c.haptic)performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        if (TouchControl.DPAD.equals(c.type)) {
            updateDpad(c, pointerId, x, y);
            return;
        }
        if (TouchControl.MOUSE.equals(c.type)) {
            c.pressed = true;
            setMouseMode(!layout.mouseMode);
            return;
        }
        c.pressed = true;
        if (c.toggle) {
            c.latched = !c.latched;
            if (c.latched) keyDown(c.key); else keyUp(c.key);
        } else {
            keyDown(c.key);
        }
        invalidate();
    }

    private void release(int pointerId)
    {
        TouchControl c = held.get(pointerId);
        held.remove(pointerId);
        if (c == null)
            return;
        if (TouchControl.DPAD.equals(c.type)) {
            int[] keys = dpadKeys.get(pointerId);
            if (keys != null)
                for (int k : keys)
                    keyUp(k);
            dpadKeys.remove(pointerId);
            c.pressed = false;
        } else {
            c.pressed = false;
            if (!c.toggle && !TouchControl.MOUSE.equals(c.type))
                keyUp(c.key);
        }
        invalidate();
    }

    private void updateDpad(TouchControl c, int pointerId, float x, float y)
    {
        float dx = x - px(c), dy = y - py(c);
        float dead = radius(c) * 0.2f;
        java.util.ArrayList<Integer> want = new java.util.ArrayList<>();
        if (Math.hypot(dx, dy) > dead) {
            double ang = Math.toDegrees(Math.atan2(dy, dx)); // 0 = right, 90 = down
            if (diagonal) {
                if (ang > -67.5 && ang < 67.5) want.add(KeyEvent.KEYCODE_DPAD_RIGHT);
                if (ang > 112.5 || ang < -112.5) want.add(KeyEvent.KEYCODE_DPAD_LEFT);
                if (ang > 22.5 && ang < 157.5) want.add(KeyEvent.KEYCODE_DPAD_DOWN);
                if (ang < -22.5 && ang > -157.5) want.add(KeyEvent.KEYCODE_DPAD_UP);
            } else {
                if (ang >= -45 && ang < 45) want.add(KeyEvent.KEYCODE_DPAD_RIGHT);
                else if (ang >= 45 && ang < 135) want.add(KeyEvent.KEYCODE_DPAD_DOWN);
                else if (ang >= -135 && ang < -45) want.add(KeyEvent.KEYCODE_DPAD_UP);
                else want.add(KeyEvent.KEYCODE_DPAD_LEFT);
            }
        }
        int[] old = dpadKeys.get(pointerId, new int[0]);
        for (int k : old)
            if (!want.contains(k))
                keyUp(k);
        int[] now = new int[want.size()];
        for (int i = 0; i < now.length; i++) {
            now[i] = want.get(i);
            boolean had = false;
            for (int k : old) had |= k == now[i];
            if (!had)
                keyDown(now[i]);
        }
        dpadKeys.put(pointerId, now);
        boolean p = now.length > 0;
        if (p != c.pressed) {
            c.pressed = p;
            invalidate();
        }
    }

    private void releaseAll()
    {
        keyboardReleaseEpoch++;
        if(pointerView!=null)pointerView.release();
        for (int i = held.size() - 1; i >= 0; i--)
            release(held.keyAt(i));
        for (TouchControl c : layout.controls)
            if (c.latched) {
                c.latched = false;
                keyUp(c.key);
            }
        if (longPress != null) {handler.removeCallbacks(longPress);longPress=null;}
        if (mousePointer >= 0) {
            SDLActivity.onNativeMouse(mouseRight ? 2 : 1, MotionEvent.ACTION_UP, 0, 0, false);
            mousePointer = -1;
        }
        // Also release any key held by a quick keyboard child.
        pressedKeys.releaseAll();
        invalidate();
    }

    private void mouse(int action, float x, float y)
    {
        // the SDL surface has the same size and position as this overlay
        int button = mouseRight ? 2 : 1;
        SDLActivity.onNativeMouse(action == MotionEvent.ACTION_MOVE ? 0 : button, action, x, y, false);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e)
    {
        if (getVisibility() != VISIBLE)
            return false;
        if (editing)
            return editTouch(e);
        if (autoHidden||keyboardOnly)
            return false;
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float x = e.getX(idx), y = e.getY(idx);
                TouchControl c = hit(x, y);
                if (c != null) {
                    press(c, pid, x, y);
                    return true;
                }
                if(pointerView!=null&&pointerView.isPointerEnabled()){
                    pointerView.begin(pid,x,y);
                    return true;
                }
                if (pointerView==null && layout.mouseMode && mousePointer < 0) {
                    mousePointer = pid;
                    mouseRight = false;
                    mouse(MotionEvent.ACTION_MOVE, x, y);
                    mouse(MotionEvent.ACTION_DOWN, x, y);
                    final float fx = x, fy = y;
                    longPress = () -> {
                        // long press: turn it into a right click
                        mouse(MotionEvent.ACTION_UP, fx, fy);
                        mouseRight = true;
                        mouse(MotionEvent.ACTION_DOWN, fx, fy);
                    };
                    handler.postDelayed(longPress, 550);
                    return true;
                }
                // first finger outside the controls: let the game get it
                return action == MotionEvent.ACTION_POINTER_DOWN;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    float x = e.getX(i), y = e.getY(i);
                    if(pointerView!=null&&pointerView.ownsPointer(id)){
                        pointerView.move(id,x,y);continue;
                    }
                    if (id == mousePointer) {
                        if (longPress != null)
                            handler.removeCallbacks(longPress);
                        mouse(MotionEvent.ACTION_MOVE, x, y);
                        continue;
                    }
                    TouchControl c = held.get(id);
                    if (c == null)
                        continue;
                    if (TouchControl.DPAD.equals(c.type)) {
                        updateDpad(c, id, x, y);
                    } else if (!c.toggle && !TouchControl.MOUSE.equals(c.type)) {
                        // slide from one button to another
                        TouchControl n = hit(x, y);
                        if (n != null && n != c && TouchControl.BUTTON.equals(n.type) && !n.toggle) {
                            release(id);
                            press(n, id, x, y);
                        }
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (action == MotionEvent.ACTION_CANCEL) {
                    releaseAll();
                    return true;
                }
                if(pointerView!=null&&pointerView.ownsPointer(pid)){
                    pointerView.finish(pid,e.getX(idx),e.getY(idx));
                }else if (pid == mousePointer) {
                    if (longPress != null)
                        handler.removeCallbacks(longPress);
                    mouse(MotionEvent.ACTION_UP, e.getX(idx), e.getY(idx));
                    mousePointer = -1;
                    mouseRight = false;
                } else {
                    release(pid);
                }
                return true;
        }
        return true;
    }

    /** Live keyboard sends actual game keys, not IME text. Layouts from MIT JoiPad. */
    public boolean isKeyboardOpen(){return keyboardPanel!=null;}
    public void closeKeyboard(){
        if(keyboardPanel==null)return;
        keyboardGeneration++;releaseAll();removeView(keyboardPanel);keyboardPanel=null;
        if(keyboardOnly){keyboardOnly=false;setVisibility(GONE);}
    }
    private void keyboardKey(LinearLayout row,String label,int key){
        TextView b=Ui.text(ctx,label.trim(),14,Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.rounded(key==KeyEvent.KEYCODE_SWITCH_CHARSET?0xDD4A4A4A:0xDD303030,Ui.dp(ctx,5)));
        b.setSingleLine(true);b.setTextSize(13);b.setFocusable(true);b.setClickable(true);
        b.setContentDescription(key==KeyEvent.KEYCODE_SWITCH_CHARSET?"Đổi bàn phím sang "+label.trim():label.trim());
        float weight=key==KeyEvent.KEYCODE_SPACE?3f:key==KeyEvent.KEYCODE_SWITCH_CHARSET?1.2f:1f;
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,Ui.dp(ctx,36),weight);
        lp.setMargins(Ui.dp(ctx,2),Ui.dp(ctx,2),Ui.dp(ctx,2),Ui.dp(ctx,2));
        row.addView(b,lp);
        if(key==KeyEvent.KEYCODE_SWITCH_CHARSET){
            b.setOnClickListener(v->switchKeyboard(KeyboardPages.nextCharset(keyboardPage)));return;
        }
        final long generation=keyboardGeneration;
        final int[] keys=web?new int[]{key}:KeyboardPages.nativeSequence(key);
        final long[] fingerEpoch={-1};
        b.setOnClickListener(v->{
            if(keyboardPanel==null||keyboardGeneration!=generation)return;
            long epoch=keyboardReleaseEpoch;
            for(int code:keys)keyDown(code);
            handler.postDelayed(()->{
                if(keyboardGeneration==generation&&keyboardReleaseEpoch==epoch)
                    for(int i=keys.length-1;i>=0;i--)keyUp(keys[i]);
            },70);
        });
        b.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(keyboardGeneration==generation&&fingerEpoch[0]!=keyboardReleaseEpoch){
                        fingerEpoch[0]=keyboardReleaseEpoch;v.setAlpha(.55f);for(int code:keys)keyDown(code);
                    }
                    return true;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                    if(fingerEpoch[0]>=0){
                        long epoch=fingerEpoch[0];fingerEpoch[0]=-1;v.setAlpha(1f);
                        if(keyboardGeneration==generation&&keyboardReleaseEpoch==epoch)
                            for(int i=keys.length-1;i>=0;i--)keyUp(keys[i]);
                    }
                    return true;
                default:return true;
            }
        });
    }
    private void switchKeyboard(int page){
        if(keyboardPanel==null)return;
        // Rebuild only the keyboard, never deliver charset switching as a game key.
        keyboardGeneration++;releaseAll();keyboardPage=page;keyboardPanel.removeAllViews();
        LinearLayout header=new LinearLayout(ctx);
        header.addView(tb("Đóng bàn phím",v->closeKeyboard()));
        header.addView(tb(page==KeyboardPages.FUNCTIONS?"ABC":"F1–F12",v->switchKeyboard(
            keyboardPage==KeyboardPages.FUNCTIONS?KeyboardPages.LETTERS:KeyboardPages.FUNCTIONS)));
        keyboardPanel.addView(header);
        for(java.util.Map<Integer,String> keys:KeyboardPages.rows(page)){
            LinearLayout row=new LinearLayout(ctx);
            for(java.util.Map.Entry<Integer,String> entry:keys.entrySet())keyboardKey(row,entry.getValue(),entry.getKey());
            keyboardPanel.addView(row);
        }
    }
    public void toggleKeyboard(){
        if(keyboardPanel!=null){closeKeyboard();return;}
        if(editing)return;
        releaseAll();
        keyboardOnly=getVisibility()!=VISIBLE;
        setVisibility(VISIBLE);
        keyboardPanel=new LinearLayout(ctx);
        keyboardPanel.setOrientation(LinearLayout.VERTICAL);
        keyboardPanel.setBackgroundColor(0xE0151515);
        switchKeyboard(KeyboardPages.LETTERS);
        addView(keyboardPanel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
    }

    // --------------------------------------------------------------- editor

    public boolean isEditing() { return editing; }

    public void startEditor()
    {
        if (editing)
            return;
        closeKeyboard();
        releaseAll();
        if(pointerView!=null)pointerView.enable(false);
        editing = true;
        history=new EditorHistory(layout);
        dragBefore=null;dragPointer=-1;
        setVisibility(VISIBLE);
        buildEditorPanel();
        select(null);
        invalidate();
    }

    public void stopEditor(boolean save)
    {
        if (!editing)
            return;
        if(dragBefore!=null)finishDrag(false);
        if(save&&!layout.save(ctx,gameId)){
            android.widget.Toast.makeText(ctx,"Không lưu được phím ảo",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        editing = false;
        if (save) {
            if (listener != null)
                listener.onLayoutSaved(layout);
        } else {
            layout = history!=null?EditorHistory.copy(history.original().layout):loadLayout();
        }
        if (editorPanel != null) {
            removeView(editorPanel);editorPanel=null;
        }
        history=null;undoIcon=null;editIcon=null;selectedCount=null;
        selected = null;
        invalidate();
        if(pointerView!=null&&!web)pointerView.enable(layout.mouseMode);
        if (listener != null)
            listener.onEditorClosed();
    }

    private Button tb(String text, View.OnClickListener l)
    {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.WHITE);
        b.setBackground(Ui.rounded(0xCC333333, Ui.dp(ctx, 6)));
        b.setPadding(Ui.dp(ctx, 8), 0, Ui.dp(ctx, 8), 0);
        b.setMinHeight(0);
        b.setMinimumHeight(Ui.dp(ctx, 34));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 34));
        lp.setMargins(Ui.dp(ctx, 3), 0, Ui.dp(ctx, 3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    /** Compact, movable cluster. Transparent gaps still let the user drag game controls. */
    private void buildEditorPanel(){
        editorPanel=new FrameLayout(ctx);
        editorPanel.setClipChildren(false);
        editorPanel.setClickable(false);
        editorPanel.setContentDescription("Công cụ chỉnh phím ảo");
        int d=Ui.dp(ctx,36),g=Ui.dp(ctx,4),step=d+g;
        panelWidth=2*step+d;panelHeight=step+d;
        undoIcon=editorIcon("↶","Hoàn tác",0,0,d,()->undo());
        editorIcon("✓","Lưu phím ảo",2*step,Ui.dp(ctx,3),d,()->stopEditor(true));
        editorIcon("+","Tạo phím ảo",0,step,d,this::addDialog);
        editorIcon("×","Hủy thay đổi",step,step,d,()->stopEditor(false));
        editIcon=editorIcon("✎","Chỉnh phím đang chọn",2*step,step,d,()->{if(selected!=null)editDialog(selected);});
        selectedCount=Ui.text(ctx,"0",15,Color.WHITE);
        selectedCount.setGravity(Gravity.CENTER);
        selectedCount.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        selectedCount.setShadowLayer(Ui.dp(ctx,2),0,Ui.dp(ctx,1),Color.BLACK);
        selectedCount.setContentDescription("0 phím đang chọn. Kéo để di chuyển cụm nút; chạm để mở tùy chọn.");
        selectedCount.setFocusable(true);selectedCount.setClickable(true);
        selectedCount.setOnClickListener(v->editorOptions());
        FrameLayout.LayoutParams countParams=new FrameLayout.LayoutParams(d,d,Gravity.TOP|Gravity.LEFT);
        countParams.leftMargin=step;editorPanel.addView(selectedCount,countParams);
        selectedCount.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    panelDragging=false;panelDragX=e.getRawX();panelDragY=e.getRawY();
                    panelStartX=editorPanel.getLeft();panelStartY=editorPanel.getTop();return true;
                case MotionEvent.ACTION_MOVE:
                    float dx=e.getRawX()-panelDragX,dy=e.getRawY()-panelDragY;
                    if(!panelDragging&&Math.hypot(dx,dy)>Ui.dp(ctx,5))panelDragging=true;
                    if(panelDragging&&editorPanel!=null){
                        int nx=EditorPanelGeometry.clamp(Math.round(panelStartX+dx),getWidth(),panelWidth);
                        int ny=EditorPanelGeometry.clamp(Math.round(panelStartY+dy),getHeight(),panelHeight);
                        panelMoved=true;
                        panelFractionX=nx/(float)Math.max(1,getWidth()-panelWidth);
                        panelFractionY=ny/(float)Math.max(1,getHeight()-panelHeight);
                        movePanel(nx,ny);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if(!panelDragging)v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:return true;
                default:return true;
            }
        });
        setTooltip(selectedCount,"Tùy chọn · kéo để di chuyển");
        addView(editorPanel,new FrameLayout.LayoutParams(panelWidth,panelHeight,Gravity.TOP|Gravity.LEFT));
        positionEditorPanel();
    }

    private View editorIcon(String glyph,String description,int x,int y,int size,Runnable click){
        android.widget.ImageButton icon=new android.widget.ImageButton(ctx);
        int drawable=0;
        switch(glyph){
            case "↶":drawable=R.drawable.mdi_undo;break;
            case "✓":drawable=R.drawable.mdi_check_bold;break;
            case "×":drawable=R.drawable.mdi_close;break;
            case "+":drawable=R.drawable.mdi_plus;break;
            case "✎":drawable=R.drawable.mdi_pencil_outline;break;
        }
        icon.setImageDrawable(drawable==0?new EditorSymbol(glyph):ctx.getDrawable(drawable));
        icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        int pad=Ui.dp(ctx,8);icon.setPadding(pad,pad,pad,pad);
        icon.setContentDescription(description);
        icon.setFocusable(true);icon.setClickable(true);setTooltip(icon,description);
        android.graphics.drawable.GradientDrawable idle=new android.graphics.drawable.GradientDrawable();
        idle.setShape(android.graphics.drawable.GradientDrawable.OVAL);idle.setColor(0xB5222222);
        android.graphics.drawable.GradientDrawable down=new android.graphics.drawable.GradientDrawable();
        down.setShape(android.graphics.drawable.GradientDrawable.OVAL);down.setColor(0xDD555555);
        android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed},down);bg.addState(new int[]{},idle);
        icon.setBackground(bg);icon.setOnClickListener(v->click.run());
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(size,size,Gravity.TOP|Gravity.LEFT);
        lp.leftMargin=x;lp.topMargin=y;editorPanel.addView(icon,lp);
        return icon;
    }
    /** Original line icons, independent of keyboard fonts and glyph fallback. */
    private static final class EditorSymbol extends android.graphics.drawable.Drawable{
        private final String glyph;
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        EditorSymbol(String glyph){this.glyph=glyph;ink.setColor(Color.WHITE);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(3);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);}
        @Override public void draw(Canvas canvas){
            android.graphics.Rect b=getBounds();canvas.save();canvas.translate(b.left,b.top);canvas.scale(b.width()/24f,b.height()/24f);
            android.graphics.Path p=new android.graphics.Path();
            switch(glyph){
                case "↶":
                    p.moveTo(21,17);p.cubicTo(20,8,12,6,5,12);canvas.drawPath(p,ink);
                    p.reset();p.moveTo(5,5);p.lineTo(5,12);p.lineTo(12,12);break;
                case "✓":
                    p.moveTo(4,12);p.lineTo(10,18);p.lineTo(21,6);break;
                case "×":
                    p.moveTo(5,5);p.lineTo(19,19);p.moveTo(19,5);p.lineTo(5,19);break;
                case "+":
                    p.moveTo(12,4);p.lineTo(12,20);p.moveTo(4,12);p.lineTo(20,12);break;
                case "✎":
                    p.moveTo(5,19);p.lineTo(6,13);p.lineTo(16,3);p.lineTo(21,8);p.lineTo(11,18);p.close();
                    p.moveTo(13,6);p.lineTo(18,11);break;
            }
            canvas.drawPath(p,ink);canvas.restore();
        }
        @Override public void setAlpha(int alpha){ink.setAlpha(alpha);}
        @Override public void setColorFilter(android.graphics.ColorFilter f){ink.setColorFilter(f);}
        @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
        @Override public int getIntrinsicWidth(){return 24;}
        @Override public int getIntrinsicHeight(){return 24;}
    }

    private static void setTooltip(View v,String description){v.setTooltipText(description);}

    private void movePanel(int x,int y){
        if(editorPanel==null)return;
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)editorPanel.getLayoutParams();
        if(lp.leftMargin!=x||lp.topMargin!=y){lp.leftMargin=x;lp.topMargin=y;editorPanel.setLayoutParams(lp);}
    }
    private void positionEditorPanel(){
        if(editorPanel==null||getWidth()<=0||getHeight()<=0)return;
        if(panelMoved){
            movePanel(EditorPanelGeometry.clamp(Math.round(panelFractionX*Math.max(0,getWidth()-panelWidth)),getWidth(),panelWidth),
                EditorPanelGeometry.clamp(Math.round(panelFractionY*Math.max(0,getHeight()-panelHeight)),getHeight(),panelHeight));
        }else{
            int[] p=EditorPanelGeometry.initial(getWidth(),getHeight(),panelWidth,panelHeight,Ui.dp(ctx,8),menuObstacles(getWidth(),getHeight()));
            movePanel(p[0],p[1]);
        }
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(editing)post(this::positionEditorPanel);
    }

    private void editorOptions(){
        finishDrag(true);
        java.util.ArrayList<String> choices=new java.util.ArrayList<>();
        choices.add("Khôi phục bố cục mặc định");
        choices.add("Đưa cụm công cụ về vị trí tự động");
        if(!oneshot)choices.add("Bố cục RPG Maker cổ điển");
        if(selected!=null)choices.add("Xóa phím đang chọn");
        if(!web)choices.add(layout.mouseMode?"Tắt chế độ chuột":"Bật chế độ chuột");
        Ui.dialog(ctx).setTitle("Tùy chọn chỉnh phím").setItems(choices.toArray(new String[0]),(d,w)->{
            String s=choices.get(w);
            if(w==0){
                EditorHistory.Snapshot before=historySnapshot();
                layout=web?TouchLayout.webDefault():oneshot?TouchLayout.oneshotDefault():TouchLayout.genericDefault();
                select(null);record(before);
            }else if(w==1){panelMoved=false;positionEditorPanel();}
            else if(s.startsWith("Bố cục")){EditorHistory.Snapshot before=historySnapshot();layout=web?TouchLayout.classicWebDefault():TouchLayout.classicRgssDefault();select(null);record(before);}
            else if(s.startsWith("Xóa"))deleteSelected();
            else if(!web)setMouseMode(!layout.mouseMode);
        }).setNegativeButton(R.string.cancel,null).show();
    }

    private EditorHistory.Snapshot historySnapshot(){return EditorHistory.snapshot(layout,selected);}
    private void record(EditorHistory.Snapshot before){if(history!=null)history.record(before,layout);refreshEditorPanel();}
    private void undo(){
        finishDrag(true);
        if(history==null)return;
        EditorHistory.Snapshot state=history.pop();
        if(state!=null){layout=EditorHistory.copy(state.layout);select(state.selection(layout));}
        refreshEditorPanel();
    }
    private void deleteSelected(){
        finishDrag(true);
        if(selected==null)return;
        EditorHistory.Snapshot before=historySnapshot();
        layout.controls.remove(selected);select(null);record(before);
    }
    private void refreshEditorPanel(){
        if(undoIcon!=null){boolean active=history!=null&&history.canUndo();undoIcon.setEnabled(active);undoIcon.setAlpha(active?1f:.4f);}
        if(editIcon!=null){editIcon.setEnabled(selected!=null);editIcon.setAlpha(selected!=null?1f:.4f);}
        if(selectedCount!=null){
            selectedCount.setText(selected==null?"0":"1");
            selectedCount.setContentDescription((selected==null?"0 phím đang chọn":("1 phím đang chọn: "+(TouchControl.DPAD.equals(selected.type)?"D-pad":selected.label)))+
                ". Kéo để di chuyển cụm nút; chạm để mở tùy chọn.");
        }
        invalidate();
    }

    private void select(TouchControl c){selected=c;refreshEditorPanel();}

    private void finishDrag(boolean keep){
        if(dragBefore!=null){
            if(keep)record(dragBefore);
            else{layout=EditorHistory.copy(dragBefore.layout);select(dragBefore.selection(layout));}
        }
        dragBefore=null;dragPointer=-1;dragMoved=false;
    }
    private boolean editTouch(MotionEvent e)
    {
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                finishDrag(false);
                TouchControl c=hit(e.getX(),e.getY());
                select(c);
                if(c!=null){dragPointer=e.getPointerId(0);dragBefore=historySnapshot();dragStartX=e.getX();dragStartY=e.getY();dragDx=px(c)-dragStartX;dragDy=py(c)-dragStartY;}
                return true;
            case MotionEvent.ACTION_MOVE:
                int i=e.findPointerIndex(dragPointer);
                if(i>=0&&selected!=null&&getWidth()>0&&getHeight()>0){
                    if(!dragMoved&&Math.hypot(e.getX(i)-dragStartX,e.getY(i)-dragStartY)<=Ui.dp(ctx,4))return true;
                    dragMoved=true;
                    float step=Math.max(1,Ui.dp(ctx,16)),r=radius(selected);
                    selected.x=clampPixels(Math.round((e.getX(i)+dragDx)/step)*step,radiusX(selected),getWidth())/getWidth();
                    selected.y=clampPixels(Math.round((e.getY(i)+dragDy)/step)*step,r,getHeight())/getHeight();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_POINTER_UP:
                if(dragPointer==e.getPointerId(e.getActionIndex()))finishDrag(true);
                return true;
            case MotionEvent.ACTION_CANCEL:
                finishDrag(false);return true;
            default:return true;
        }
    }

    private void addDialog()
    {
        finishDrag(true);
        if(layout.controls.size()>=TouchLayout.MAX_CONTROLS){android.widget.Toast.makeText(ctx,"Tối đa "+TouchLayout.MAX_CONTROLS+" phím",android.widget.Toast.LENGTH_SHORT).show();return;}
        final Object[][] choices=web?TouchLayout.WEB_KEYS:TouchLayout.KEYS;
        final int offset=web?1:2;
        String[] names = new String[choices.length + offset];
        names[0] = "D-pad";
        if(!web)names[1] = ctx.getString(R.string.touch_mouse_button);
        for (int i = 0; i < choices.length; i++)
            names[i + offset] = (String) choices[i][0];
        Ui.dialog(ctx).setTitle(R.string.touch_add).setItems(names, (d, which) -> {
            TouchControl c;
            if (which == 0)
                c = new TouchControl(TouchControl.DPAD, 0, "", 0.5f, 0.5f, 150);
            else if (!web && which == 1)
                c = new TouchControl(TouchControl.MOUSE, 0, "", 0.5f, 0.5f, 50);
            else {
                Object[] k = choices[which - offset];
                String label = ((String) k[0]).replaceAll(" \\(.*\\)", "");
                c = new TouchControl(TouchControl.BUTTON, (Integer) k[1], label, 0.5f, 0.5f, 54);
            }
            EditorHistory.Snapshot before=historySnapshot();
            layout.controls.add(c);select(c);record(before);
        }).setNegativeButton(R.string.cancel, null).show();
    }

    /** Edit a selected button, D-pad or mouse toggle. Changes are applied as one undo step. */
    private void editDialog(TouchControl c){
        finishDrag(true);
        LinearLayout box=new LinearLayout(ctx);box.setOrientation(LinearLayout.VERTICAL);
        int p=Ui.dp(ctx,18);box.setPadding(p,Ui.dp(ctx,8),p,0);
        EditText name=new EditText(ctx);CheckBox toggle=new CheckBox(ctx);
        CheckBox haptic=new CheckBox(ctx);haptic.setText("Rung khi bấm");haptic.setChecked(c.haptic);
        android.widget.Spinner shape=new android.widget.Spinner(ctx);
        boolean button=TouchControl.BUTTON.equals(c.type);
        if(button){
            name.setSingleLine(true);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
            name.setText(c.label);box.addView(name);
            toggle.setText(R.string.touch_toggle);toggle.setChecked(c.toggle);box.addView(toggle);
            box.addView(Ui.text(ctx,"Hình dáng phím",14,Color.WHITE));
            android.widget.ArrayAdapter<String> shapes=new android.widget.ArrayAdapter<>(ctx,android.R.layout.simple_spinner_item,new String[]{"Tròn","Chữ nhật","Chữ nhật bo góc","Nút ngang cổ điển"});
            shapes.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);shape.setAdapter(shapes);
            shape.setSelection(TouchControl.RECTANGLE.equals(c.shape)?1:TouchControl.ROUNDED.equals(c.shape)?2:TouchControl.WIDE.equals(c.shape)?3:0);
            box.addView(shape);
        }
        box.addView(haptic);
        String sizeTitle=button?"Chiều cao":ctx.getString(R.string.touch_size);
        TextView sizeLabel=Ui.text(ctx,sizeTitle+" · "+Math.round(c.size)+" dp",14,Color.WHITE);
        SeekBar size=new SeekBar(ctx);size.setMax(260);size.setProgress(Math.round(c.size)-30);
        TextView alphaLabel=Ui.text(ctx,ctx.getString(R.string.touch_opacity)+" · "+c.opacity+"%",14,Color.WHITE);
        SeekBar alpha=new SeekBar(ctx);alpha.setMax(95);alpha.setProgress(c.opacity-5);
        size.setOnSeekBarChangeListener(new EditorSeek(v->sizeLabel.setText(sizeTitle+" · "+(v+30)+" dp")));
        alpha.setOnSeekBarChangeListener(new EditorSeek(v->alphaLabel.setText(ctx.getString(R.string.touch_opacity)+" · "+(v+5)+"%")));
        box.addView(sizeLabel);box.addView(size);
        TextView widthLabel=Ui.text(ctx,"Chiều rộng · "+Math.round(c.widthDp())+" dp",14,Color.WHITE);
        SeekBar width=new SeekBar(ctx);width.setMax(260);width.setProgress(Math.round(c.widthDp())-30);
        width.setOnSeekBarChangeListener(new EditorSeek(v->widthLabel.setText("Chiều rộng · "+(v+30)+" dp")));
        if(button){
            box.addView(widthLabel);box.addView(width);
            android.widget.AdapterView.OnItemSelectedListener geometry=new android.widget.AdapterView.OnItemSelectedListener(){
                public void onItemSelected(android.widget.AdapterView<?> parent,View view,int pos,long id){
                    width.setEnabled(pos!=0);widthLabel.setAlpha(pos==0?.58f:1f);
                }
                public void onNothingSelected(android.widget.AdapterView<?> parent){}
            };
            shape.setOnItemSelectedListener(geometry);width.setEnabled(shape.getSelectedItemPosition()!=0);
        }
        box.addView(alphaLabel);box.addView(alpha);
        android.widget.ScrollView scroller=new android.widget.ScrollView(ctx);scroller.addView(box);scroller.setFillViewport(false);
        Ui.dialog(ctx).setTitle(R.string.touch_edit_button).setView(scroller)
            .setPositiveButton(android.R.string.ok,(d,w)->{
                if(!editing||selected!=c)return;
                EditorHistory.Snapshot before=historySnapshot();
                if(button){
                    c.label=name.getText().toString().trim();c.toggle=toggle.isChecked();
                    String[] styles={TouchControl.CIRCLE,TouchControl.RECTANGLE,TouchControl.ROUNDED,TouchControl.WIDE};
                    c.shape=styles[Math.max(0,Math.min(3,shape.getSelectedItemPosition()))];
                    c.width=c.rectangular()?30+width.getProgress():0;
                }
                c.haptic=haptic.isChecked();c.size=30+size.getProgress();c.opacity=5+alpha.getProgress();record(before);
            })
            .setNeutralButton(R.string.touch_delete,(d,w)->{if(selected==c)deleteSelected();})
            .setNegativeButton(R.string.cancel,null).show();
    }

    private static class EditorSeek implements SeekBar.OnSeekBarChangeListener{
        interface Change{void update(int value);}
        final Change change;EditorSeek(Change c){change=c;}
        @Override public void onProgressChanged(SeekBar bar,int n,boolean user){change.update(n);}
        @Override public void onStartTrackingTouch(SeekBar bar){}
        @Override public void onStopTrackingTouch(SeekBar bar){}
    }
}
