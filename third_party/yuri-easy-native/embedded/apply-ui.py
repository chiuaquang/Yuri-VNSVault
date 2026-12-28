#!/usr/bin/env python3
"""Patch pinned EasyRPG Java during stage generation; preserve native JNI ABI/lifecycle."""
from pathlib import Path
import sys
root=Path(sys.argv[1])
activity=root/'org/easyrpg/player/player/EasyRpgPlayerActivity.java'
menu=root/'org/easyrpg/player/button_mapping/MenuButton.java'
s=activity.read_text()
def replace_once(s,a,b):
    if s.count(a)!=1: raise SystemExit("Unexpected Java anchor: "+a[:100])
    return s.replace(a,b,1)
s=replace_once(s,'    private boolean uiVisible = true;','''    private boolean uiVisible = true;
    private YuriEasyMenu yuriMenu;

''')
a='''    public void openOrCloseMenu() {
        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START);
        } else {
            drawer.openDrawer(GravityCompat.START);
        }
    }'''
b='''    public void openOrCloseMenu() {
        if (drawer == null || mLayout == null || mBrokenLibraries || isFinishing()) return;
        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START);
            return;
        }
        if (yuriMenu != null && yuriMenu.isOpen()) {
            yuriMenu.close();
            return;
        }
        // Release any finger-held D-pad/keys before overlay input takes focus.
        // The menu button is not an SDL key and its release would recurse.
        if (inputLayout != null) for (VirtualButton b : inputLayout.getButtonList()) {
            if (b.getKeyCode() != org.easyrpg.player.button_mapping.MenuButton.MENU_BUTTON_KEY) b.onReleased();
        }
        try {
            if (yuriMenu == null) {
                yuriMenu = new YuriEasyMenu(this);
                mLayout.addView(yuriMenu, new RelativeLayout.LayoutParams(-1,-1));
            }
            boolean anchorLeft = true;
            if (inputLayout != null && mLayout.getWidth() > 0) for (VirtualButton b : inputLayout.getButtonList()) {
                if (b.getKeyCode() == org.easyrpg.player.button_mapping.MenuButton.MENU_BUTTON_KEY) {
                    anchorLeft = b.getLeft() + b.getWidth()/2 < mLayout.getWidth()/2;
                    break;
                }
            }
            java.util.List<YuriEasyMenu.Action> controls = new java.util.ArrayList<>();
            controls.add(new YuriEasyMenu.Action(uiVisible ? YuriEasyMenu.HIDE_PAD : YuriEasyMenu.PAD,
                    uiVisible ? "Ẩn phím ảo" : "Hiện phím ảo", "Giữ nút menu", () -> {
                uiVisible = !uiVisible; showInputLayout();
            }));
            controls.add(new YuriEasyMenu.Action(YuriEasyMenu.EDIT,"Chỉnh phím","Sửa vị trí và kích thước",this::editLayout));
            controls.add(new YuriEasyMenu.Action(YuriEasyMenu.FPS,"Bật / tắt FPS","Thông số thật của engine",EasyRpgPlayerActivity::toggleFps));
            java.util.List<YuriEasyMenu.Action> tools = new java.util.ArrayList<>();
            if (getIntent().hasExtra("YURI_GAME_ID")) {
                tools.add(new YuriEasyMenu.Action(YuriEasyMenu.TRANSLATE,"Dịch / Font","Ngôn ngữ, model, xuống dòng",this::openYuriConfiguration));
            }
            tools.add(new YuriEasyMenu.Action(YuriEasyMenu.SETTINGS,"Cài đặt","Cài đặt engine EasyRPG",EasyRpgPlayerActivity::openSettings));
            tools.add(new YuriEasyMenu.Action(YuriEasyMenu.INFO,"Báo lỗi","Chọn có chia sẻ log và save",this::confirmYuriReport));
            tools.add(new YuriEasyMenu.Action(YuriEasyMenu.RESET,"Chơi lại","Xác nhận trước khi reset",this::showResetGameDialog));
            tools.add(new YuriEasyMenu.Action(YuriEasyMenu.EXIT,"Thoát game","Xác nhận trước khi thoát",this::showEndGameDialog));
            yuriMenu.open(anchorLeft,controls,tools);
        } catch (RuntimeException error) {
            // Retain the original upstream menu if the optional UI cannot render.
            if (yuriMenu != null) yuriMenu.close();
            Log.w("YuriEasyRPG","Menu fallback");
            drawer.openDrawer(GravityCompat.START);
        }
    }

    private void openYuriConfiguration() {
        String id=getIntent().getStringExtra("YURI_GAME_ID");
        if(id==null)return;
        new AlertDialog.Builder(this).setTitle("Yuri · Việt hóa")
                .setMessage("Lưu game trước khi về Yuri. Cặp ngôn ngữ, model dịch, font và tự xuống dòng được áp dụng khi khởi chạy lại game.")
                .setNegativeButton("Quay lại game",null)
                .setPositiveButton("Đã lưu, mở Yuri",(d,w)->{
                    try {
                        Intent main=new Intent().setClassName(getPackageName(),"yuri.vnsvault.vn.MainActivity");
                        main.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        main.putExtra("YURI_EASY_SETTINGS",id);
                        startActivity(main);
                    } catch(ActivityNotFoundException e) {
                        new AlertDialog.Builder(this).setTitle("Không mở được Yuri")
                                .setMessage("Hãy thoát game sau khi lưu rồi mở Xưởng Việt hóa trong thư viện.")
                                .setPositiveButton("Đóng",null).show();
                    }
                }).show();
    }
    private void confirmYuriReport() {
        new AlertDialog.Builder(this).setTitle("Báo lỗi EasyRPG")
                .setMessage("Trình báo lỗi gốc có thể đính kèm nhật ký và các tệp lưu game vào bản nháp email. Anh có thể xem hoặc bỏ tệp trước khi gửi.")
                .setNegativeButton("Hủy",null).setPositiveButton("Tiếp tục",(d,w)->reportBug()).show();
    }'''
s=replace_once(s,a,b)
# Back on pre-33 should toggle only once per physical press.
s=replace_once(s,'''        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            backPressed();
            return false;
        }''','''        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_UP) backPressed();
            return true;
        }''')
# Keep menu accessible when all virtual game keys are hidden or a custom layout removed it.
start=s.index('    public void showInputLayout() {');end=s.index('    public void updateScreenPosition()',start)
s=s[:start]+'''    public void showInputLayout() {
        if (mLayout == null) return;
        if (inputLayout != null) {
            for (VirtualButton b : inputLayout.getButtonList()) mLayout.removeView(b);
        }
        int display_mode=getResources().getConfiguration().orientation;
        inputLayout=display_mode==Configuration.ORIENTATION_LANDSCAPE ?
                SettingsManager.getInputLayoutHorizontal(this) : SettingsManager.getInputLayoutVertical(this);
        boolean hasMenu=false;
        for (VirtualButton b : inputLayout.getButtonList()) {
            boolean isMenu=b.getKeyCode()==org.easyrpg.player.button_mapping.MenuButton.MENU_BUTTON_KEY;
            if (isMenu) hasMenu=true;
            if (!uiVisible && !isMenu) continue;
            if (b.getParent()!=mLayout) {
                if (b.getParent() instanceof ViewGroup) ((ViewGroup)b.getParent()).removeView(b);
                mLayout.addView(b);
            }
            Helper.setLayoutPosition(this,b,b.getPosX(),b.getPosY());
        }
        if (!hasMenu) {
            org.easyrpg.player.button_mapping.MenuButton fallback=new org.easyrpg.player.button_mapping.MenuButton(this,0.01,0.01,85);
            inputLayout.add(fallback);
            mLayout.addView(fallback);Helper.setLayoutPosition(this,fallback,fallback.getPosX(),fallback.getPosY());
        }
        if (yuriMenu != null && yuriMenu.isOpen()) yuriMenu.bringToFront();
    }

'''+s[end:]
# Preserve any existing .53 onDestroy save/session patch. Close the Java menu on pause.
if 'protected void onPause()' not in s:
    a='''    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {'''
    b='''    @Override
    protected void onPause() {
        if (yuriMenu != null) yuriMenu.close();
        super.onPause();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {'''
    s=replace_once(s,a,b)
# Use Vietnamese for the two consequential existing native dialogs.
s=replace_once(s,'''alertDialogBuilder.setMessage(R.string.do_want_reset).setCancelable(false)
            .setPositiveButton(R.string.yes, (dialog, id) -> resetGame()).setNegativeButton(R.string.no, (dialog, id) -> dialog.cancel());''','''alertDialogBuilder.setMessage("Khởi động lại trò chơi? Tiến độ chưa lưu sẽ bị mất.").setCancelable(false)
            .setPositiveButton("Chơi lại", (dialog, id) -> resetGame()).setNegativeButton("Hủy", (dialog, id) -> dialog.cancel());''')
s=replace_once(s,'''alertDialogBuilder.setMessage(R.string.do_want_quit).setCancelable(false)
                .setPositiveButton(R.string.yes, (dialog, id) -> endGame()).setNegativeButton(R.string.no, (dialog, id) -> dialog.cancel());''','''alertDialogBuilder.setMessage("Thoát trò chơi? Hãy lưu tiến độ trước khi thoát.").setCancelable(false)
                .setPositiveButton("Thoát game", (dialog, id) -> endGame()).setNegativeButton("Hủy", (dialog, id) -> dialog.cancel());''')
activity.write_text(s)
# The upstream movable menu button retains its location, size, editor placement and touch semantics.
s=menu.read_text()
s=replace_once(s,'    public static final int MENU_BUTTON_KEY = -2;','''    public static final int MENU_BUTTON_KEY = -2;
    private boolean yuriArmed;
    private final android.graphics.Paint yuriPaint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);''')
s=replace_once(s,'        super(activity, MENU_BUTTON_KEY, posX, posY, size);','''        super(activity, MENU_BUTTON_KEY, posX, posY, size);
        setContentDescription("Mở điều khiển Yuri");
        setFocusable(true);
        setClickable(true);
        if(android.os.Build.VERSION.SDK_INT>=26)setTooltipText("Điều khiển Yuri");
        setOnClickListener(v->{if(!debug_mode&&activity instanceof EasyRpgPlayerActivity)
            EasyRpgPlayerActivity.staticOpenOrCloseMenu((EasyRpgPlayerActivity)activity);});''')
start=s.index('    @Override\n    protected void onDraw(Canvas canvas) {');end=s.index('    @Override\n    public void onPressed()',start)
s=s[:start]+'''    @Override
    protected void onDraw(Canvas canvas) {
        int size=realSize;
        if(size<=0)return;
        int alpha=debug_mode?255:Math.max(0,Math.min(255,255-SettingsManager.getLayoutTransparency()));
        yuriPaint.setStyle(android.graphics.Paint.Style.FILL);
        yuriPaint.setColor(android.graphics.Color.rgb(32,35,42));yuriPaint.setAlpha(alpha*8/10);
        canvas.drawCircle(size/2f,size/2f,size*.46f,yuriPaint);
        yuriPaint.setColor(android.graphics.Color.WHITE);yuriPaint.setAlpha(alpha);
        yuriPaint.setStrokeCap(android.graphics.Paint.Cap.ROUND);yuriPaint.setStrokeWidth(Math.max(2,size/12f));
        for(int i=-1;i<=1;i++)canvas.drawLine(size*.28f,size*.5f+i*size*.15f,size*.72f,size*.5f+i*size*.15f,yuriPaint);
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent event) {
        if (!debug_mode && event.getActionMasked()==android.view.MotionEvent.ACTION_CANCEL) {
            yuriArmed=false;return true;
        }
        return super.onTouchEvent(event);
    }

'''+s[end:]
s=replace_once(s,'''        if (!debug_mode) {
            if (!isPressed) {''','''        if (!debug_mode) {
            yuriArmed=true;
            if (!isPressed) {''')
s=replace_once(s,'''        if (!debug_mode) {
            EasyRpgPlayerActivity.staticOpenOrCloseMenu((EasyRpgPlayerActivity) activity);
        }''','''        if (!debug_mode && yuriArmed) {
            yuriArmed=false;
            performClick();
        }''')
menu.write_text(s)
print("Yuri EasyRPG in-game menu Java overlay applied")
