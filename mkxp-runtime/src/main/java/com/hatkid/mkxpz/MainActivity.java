package com.hatkid.mkxpz;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.os.storage.OnObbStateChangeListener;
import android.os.storage.StorageManager;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.RelativeLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import com.hatkid.mkxpz.filemanager.FileManagerActivity;
import com.hatkid.mkxpz.gamepad.Gamepad;
import com.hatkid.mkxpz.gamepad.GamepadConfig;
import com.hatkid.mkxpz.analyzer.GameAnalyzer;
import com.hatkid.mkxpz.touch.TouchLayout;
import com.hatkid.mkxpz.touch.TouchOverlay;
import com.hatkid.mkxpz.touch.VirtualPointerView;
import com.hatkid.mkxpz.oneshot.OneshotBridge;
import com.hatkid.mkxpz.ui.BackHandler;
import com.hatkid.mkxpz.ui.QuickGameMenu;
import com.hatkid.mkxpz.ui.Ui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * Runs one game with mkxp-z (SDL). Lives in its own process (":game") so the
 * HACK of exiting the process on quit (Ruby cannot be re-initialized) does
 * not kill the launcher.
 */
public class MainActivity extends SDLActivity
{
    public static final String EXTRA_GAME_PATH = "mkxpz.game_path";
    public static final String EXTRA_GAME_TITLE = "mkxpz.game_title";
    public static final String EXTRA_GAME_ID = "mkxpz.game_id";
    public static final String EXTRA_RGSS = "mkxpz.rgss";
    public static final String EXTRA_SCRIPTS = "mkxpz.scripts";
    public static final String EXTRA_ONESHOT = "mkxpz.oneshot";
    public static final String ACTION_OPEN_JOURNAL = "com.hatkid.mkxpz.OPEN_JOURNAL";

    private static final String TAG = "mkxp-z[Activity]";

    /** Read from native code (main.cpp) when the SDL thread starts. */
    private static String GAME_PATH = AppPaths.traditional().getAbsolutePath();
    private static String OBB_MAIN_FILENAME;
    private static String CONFIG_PATH;
    private static boolean DEBUG = false;

    protected boolean mStarted = false;

    private StorageManager mStorageManager;

    // In-screen gamepad
    private final Gamepad mGamepad = new Gamepad();
    private boolean mGamepadInvisible = false;
    private boolean mGamepadWanted = true;
    // On-screen touch controls (editable, per game)
    private TouchOverlay mTouch;
    private VirtualPointerView mPointer;
    private String mGameId = "default";
    private JSONObject mAnalysis;

    // In-game Android menu
    private QuickGameMenu mDrawer;
    private RgssCaption mCaption;
    private ImageButton mMenuButton;
    private FloatingYuriMenu mFloatingMenu;
    private BackHandler mBack;

    private boolean mIsOneShot;
    private String mGameTitle = "mkxp-z";
    private RgssGameLock mSaveLock;
    private OneshotBridge mOneshot;

    public static MainActivity instance()
    {
        return (MainActivity) mSingleton;
    }

    private void runSDLThread()
    {
        if (!mStarted)
            Log.i(TAG, "Game path: " + GAME_PATH);

        mStarted = true;

        // Run (resume) native SDL thread
        if (mHasMultiWindow)
            resumeNativeThread();
    }

    OnObbStateChangeListener obbListener = new OnObbStateChangeListener()
    {
        @Override
        public void onObbStateChange(String path, int state)
        {
            super.onObbStateChange(path, state);
            Log.v(TAG, "OBB state of " + path + " changed to " + state);

            switch (state) {
                case OnObbStateChangeListener.MOUNTED:
                    GAME_PATH = mStorageManager.getMountedObbPath(path);
                    break;
                case OnObbStateChangeListener.UNMOUNTED:
                    break;
                default:
                    Log.e(TAG, "Failed to mount OBB " + path + ": Got state " + state);
                    break;
            }
            runSDLThread();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        try {
            String id=getIntent()==null?"default":getIntent().getStringExtra(EXTRA_GAME_ID);
            mSaveLock=RgssGameLock.acquire(this,id==null?"default":id);
        } catch(Exception e) {
            super.onCreate(savedInstanceState);
            Toast.makeText(this,"Không mở game: "+e.getMessage(),Toast.LENGTH_LONG).show();
            finish();return;
        }
        // Everything the native side reads at startup must be ready before
        // SDLActivity.onCreate() (which loads the libraries).
        prepareLaunch(getIntent());
        RgssDiagnostics.checkpoint(this,mGameId,"SDL Activity starting");
        super.onCreate(savedInstanceState);
        RgssDiagnostics.checkpoint(this,mGameId,"SDL Activity ready");

        mStorageManager = (StorageManager) getSystemService(STORAGE_SERVICE);
        OBB_MAIN_FILENAME = getObbDir() + "/main.1." + getPackageName() + ".obb";

        try {
            ActivityInfo actInfo = getPackageManager().getActivityInfo(getComponentName(), PackageManager.GET_META_DATA);
            if (actInfo.metaData != null)
                DEBUG = actInfo.metaData.getBoolean("mkxp_debug");
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Failed to read debug flag: " + e);
        }

        if (mLayout == null)
            return; // broken libraries, SDL shows the error

        // In-screen gamepad
        mGamepadWanted = Prefs.get(this).getBoolean("show_gamepad_"+mGameId,Prefs.showGamepad(this));
        mGamepadInvisible = (isAndroidTV() || isChromebook());
        GamepadConfig gpadConfig = new GamepadConfig();
        gpadConfig.opacity = Prefs.gamepadOpacity(this);
        gpadConfig.scale = Prefs.gamepadScale(this);
        gpadConfig.diagonalMovement = Prefs.gamepadDiagonal(this);
        if (mIsOneShot) {
            gpadConfig.labels.put(gpadConfig.keycodeC, "OK");
            gpadConfig.labels.put(gpadConfig.keycodeB, "BACK");
            gpadConfig.labels.put(gpadConfig.keycodeA, "RUN");
            gpadConfig.labels.put(gpadConfig.keycodeX, "MENU");
            gpadConfig.labels.put(gpadConfig.keycodeY, "ITEMS");
            gpadConfig.labels.put(gpadConfig.keycodeR, "FAST");
        }
        // Physical controllers still go through Gamepad; its fixed on-screen
        // layout is replaced by the editable TouchOverlay.
        mGamepad.init(gpadConfig, true);
        mGamepad.setOnKeyDownListener(SDLActivity::onNativeKeyDown);
        mGamepad.setOnKeyUpListener(SDLActivity::onNativeKeyUp);
        mGamepad.attachTo(this, mLayout);
        mGamepad.setVisible(false);

        mPointer=new VirtualPointerView(this,(action,button,x,y)->dispatchVirtualMouse(action,button,x,y));
        mLayout.addView(mPointer,new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT,RelativeLayout.LayoutParams.MATCH_PARENT));
        mTouch = new TouchOverlay(this, mGameId, mIsOneShot);
        mTouch.setPointerView(mPointer);
        mTouch.setGlobal(Prefs.gamepadOpacity(this), Prefs.gamepadScale(this), Prefs.get(this).getBoolean("gamepad_diagonal_"+mGameId,Prefs.gamepadDiagonal(this)));
        mTouch.setListener(new TouchOverlay.Listener() {
            @Override public void onLayoutSaved(TouchLayout layout) {
                Toast.makeText(MainActivity.this, R.string.touch_done, Toast.LENGTH_SHORT).show();
                if(mFloatingMenu!=null)mFloatingMenu.reposition();
            }
            @Override public void onEditorClosed() {
                mTouch.setVisibility(mGamepadWanted ? android.view.View.VISIBLE : android.view.View.GONE);
                if (mMenuButton != null) mMenuButton.setVisibility(android.view.View.VISIBLE);
                if(mFloatingMenu!=null)mFloatingMenu.reposition();
            }
        });
        mLayout.addView(mTouch, new RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT));
        if (!mGamepadWanted || mGamepadInvisible)
            mTouch.setVisibility(android.view.View.GONE);

        buildOverlay();
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        if (assistDirectory() != null) translationBridge("attach");

        if (mIsOneShot) {
            mOneshot = new OneshotBridge(this, new File(GAME_PATH), (RelativeLayout) mLayout);
            // The drawer was built by buildOverlay() before the bridge existed:
            // rebuild it so the OneShot section (journal, desktop) shows up.
            rebuildDrawer();
        }

        mBack = new BackHandler(this, () -> {
            onGameBack();
            return true;
        });

        handleIntentAction(getIntent());
    }

    /** Resolves the game folder and writes the launcher config for mkxp-z. */
    private void prepareLaunch(Intent intent)
    {
        String path = intent == null ? null : intent.getStringExtra(EXTRA_GAME_PATH);
        if (path == null)
            path = AppPaths.traditional().getAbsolutePath();
        GAME_PATH = path;

        String title = intent == null ? null : intent.getStringExtra(EXTRA_GAME_TITLE);
        mGameTitle = title == null ? new File(path).getName() : title;
        mIsOneShot = intent != null && intent.getBooleanExtra(EXTRA_ONESHOT, false);
        int rgss = intent == null ? 0 : intent.getIntExtra(EXTRA_RGSS, 0);
        String scripts = intent == null ? null : intent.getStringExtra(EXTRA_SCRIPTS);
        String id = intent == null ? null : intent.getStringExtra(EXTRA_GAME_ID);
        if (id == null)
            id = "default";
        mGameId = id;

        // Game analyzer: engine, scripts file and compatibility patches
        try {
            mAnalysis = GameAnalyzer.loadOrAnalyze(this, new File(path), id, false);
            if (rgss <= 0)
                rgss = mAnalysis.optInt("rgssVersion", 0);
            // Game.ini missing or pointing at the wrong scripts file: write a
            // working one (the original is kept as Game.ini.orig)
            if (!"ok".equals(mAnalysis.optString("iniStatus", "ok"))) {
                if (title != null && !title.isEmpty())
                    mAnalysis.put("title", title);
                String st = GameAnalyzer.ensureIni(new File(path), mAnalysis);
                Log.i(TAG, "Game.ini: " + st);
                try (OutputStream o = new FileOutputStream(GameAnalyzer.fileFor(this, id))) {
                    o.write(mAnalysis.toString(2).getBytes("UTF-8"));
                } catch (Exception ignored) {}
            }
            // and tell mkxp-z directly in any case (read-only folders, archives)
            if (scripts == null && mAnalysis.has("scripts"))
                scripts = mAnalysis.optString("scripts");
            if ("oneshot".equals(mAnalysis.optString("game")))
                mIsOneShot = true;
        } catch (Exception e) {
            Log.w(TAG, "Game analysis failed", e);
        }

        try {
            long startupConfig=android.os.SystemClock.elapsedRealtime();
            JSONObject conf = new JSONObject();
            conf.put("gameFolder", new File(path).getAbsolutePath());
            if (rgss > 0)
                conf.put("rgssVersion", rgss);
            if (scripts != null)
                conf.put("gameScripts", scripts);
            if (title != null) {
                conf.put("gameTitle", title);
                conf.put("windowTitle", title);
            }
            JSONArray preload = new JSONArray();
            // As in Tsumigeya's preload pipeline, install platform adapters
            // before game or assistance scripts. Only runtime-private files
            // are written; the user's original game scripts stay untouched.
            // Associate a retained diagnostic with this exact game, not with
            // the next game the user opens after a crash.
            int recovery=RgssDiagnostics.startupRecovery(this,mGameId);
            com.hatkid.mkxpz.RgssDiagnostics.markGame(this,mGameId);
            File bootLog = new File(AppPaths.runtime(this), "rgss-boot.log");
            try { android.system.Os.setenv("YURI_RGSS_BOOT_LOG",bootLog.getAbsolutePath(),true); } catch (Exception ignored) {}
            try (FileOutputStream clear = new FileOutputStream(bootLog)) {
                clear.write("Preparing RGSS runtime\n".getBytes("UTF-8"));
            }
            if (getApplicationInfo().nativeLibraryDir != null) {
                File crypto = new File(getApplicationInfo().nativeLibraryDir,"libyuri_wfcrypt.so");
                File pathFile = new File(AppPaths.runtime(this),"rgss_wfcrypt.path");
                try (FileOutputStream pathOut = new FileOutputStream(pathFile)) {
                    if (crypto.isFile()) pathOut.write(crypto.getAbsolutePath().getBytes("UTF-8"));
                }
            }
            try(FileOutputStream traceLevel=new FileOutputStream(new File(AppPaths.runtime(this),"rgss_trace_detail"))){
                traceLevel.write(intent!=null&&intent.getBooleanExtra("yuri.rgss_compatibility",false)?'1':'0');
            }
            File boot = extractAsset("patches/rgss_boot.rb", "rgss_boot.rb");
            if (boot != null) preload.put(boot.getAbsolutePath());
            // save_data writes through Ruby, load_data uses a case-sensitive
            // virtual filesystem. Safely recover existing loose custom saves
            // for XP, VX and VX Ace without changing resource loading.
            File saveCompat = extractAsset("patches/rgss_save_compat.rb", "rgss_save_compat.rb");
            if (saveCompat != null) preload.put(saveCompat.getAbsolutePath());
            if(rgss==3){
                File legacy=extractAsset("patches/rgss_legacy_compat.rb","rgss_legacy_compat.rb");
                if(legacy!=null)preload.put(legacy.getAbsolutePath());
            }
            if (mAnalysis != null && GameAnalyzer.contains(mAnalysis.optJSONArray("patches"), "win32api")) {
                File script = extractAsset("patches/win32api.rb", "patch_win32api.rb");
                if (script != null) preload.put(script.getAbsolutePath());
            }
            String yuriAssist = intent == null ? null : intent.getStringExtra("yuri.assist_path");
            if(yuriAssist!=null && new File(yuriAssist).isFile()) preload.put(yuriAssist);
            // Real fullscreen: hides status and navigation bars (immersive)
            conf.put("fullscreen", true);
            // Compatibility launch is a one-shot experiment (no whole-tree
            // PhysFS enumeration or game-assistance preload) for stuck games.
            boolean compatibility = intent != null && intent.getBooleanExtra("yuri.rgss_compatibility", false);
            boolean wfcrypt = mAnalysis != null && mAnalysis.optJSONObject("features") != null
                    && mAnalysis.optJSONObject("features").optInt("wfcrypt") > 0;
            // WFcrypt titles with many loose resources stalled in the native
            // recursive PhysFS cache in 0.2.31. Restore fast startup; the
            // lazy bitmap fallback handles exact missing-path casing errors.
            conf.put("pathCache", RgssRenderSettings.initialPathCache(wfcrypt));
            if (compatibility) conf.put("enableBlitting", false);
            // Mobile GPU drivers often need these to draw tilemaps/text right.
            conf.put("subImageFix", !compatibility && Prefs.gpuFix(this));
            if (mIsOneShot) {
                File script = extractAsset("oneshot/oneshot_android.rb", "oneshot_android.rb");
                if (script != null)
                    preload.put(script.getAbsolutePath());
                // OneShot always runs at 60 FPS with its own pacing
                conf.put("fixedFramerate", 60);
                conf.put("frameSkip", false);
                conf.put("smoothScaling", false);
            }
            RgssRenderSettings.apply(this,id,conf,mIsOneShot,compatibility);
            RgssRenderSettings.applyStartupRecovery(conf,recovery);
            if (!conf.optBoolean("pathCache",true)) {
                File caseFallback=extractAsset("patches/rgss_resource_case.rb","rgss_resource_case.rb");
                if(caseFallback!=null)preload.put(caseFallback.getAbsolutePath());
                Log.i(TAG,"RGSS: lazy graphics case fallback; no full resource scan");
            }
            try {preload.put(RgssRenderSettings.preload(this,conf).getAbsolutePath());}
            catch(java.io.IOException e){Log.w(TAG,"Renderer preload unavailable",e);}
            if (preload.length() > 0)
                conf.put("preloadScript", preload);

            // Shared Download/Yuri VNSVault/RTP is preferred. Keep old private
            // and /mkxp-z locations as fallback; never combine different editions.
            JSONArray rtp = new JSONArray();
            int rv = rgss > 0 ? rgss : 1;
            String rtpName = rv == 3 ? "RPGVXAce" : rv == 2 ? "RPGVX" : "Standard";
            File selectedRtp=AppPaths.rtpDirectory(this,rtpName);
            if(selectedRtp!=null)rtp.put(selectedRtp.getAbsolutePath());
            // Selected font is mounted as a resource-only private RTP root.
            // mkxp enumerates Fonts/*.ttf and *.otf before loading game Ruby.
            if(!compatibility && intent!=null){
                java.util.Set<String> mountedFonts=new java.util.HashSet<>();
                java.util.ArrayList<String> candidates=intent.getStringArrayListExtra("yuri.font_mounts");
                if(candidates==null)candidates=new java.util.ArrayList<>();
                // Accept the old launch extras too. Do not mount unbounded paths.
                final int maxYuriFontMounts=8;
                final long maxImportedFontBytes=32L*1024*1024;long importedFontBytes=0;
                candidates=new java.util.ArrayList<>(candidates.subList(0,Math.min(maxYuriFontMounts,candidates.size())));
                for(String extra:new String[]{"yuri.font_mount","yuri.font_fallback_mount"})candidates.add(intent.getStringExtra(extra));
                for(String mount:candidates){
                    if(mount!=null&&mountedFonts.size()<maxYuriFontMounts)try{
                        File root=new File(getFilesDir(),"yuri-fonts").getCanonicalFile(),fontRoot=new File(mount).getCanonicalFile();
                        if(!root.equals(fontRoot.getParentFile())||!fontRoot.getName().matches("noto-sans|noto-serif|[a-f0-9]{64}")||!new File(fontRoot,"Fonts").isDirectory()||mountedFonts.contains(fontRoot.getPath()))continue;
                        boolean imported=fontRoot.getName().matches("[a-f0-9]{64}");
                        if(imported){
                            File fontsDir=new File(fontRoot,"Fonts").getCanonicalFile();long count=0;
                            if(!fontRoot.equals(fontsDir.getParentFile()))continue;
                            for(String ext:new String[]{".ttf",".otf"}){
                                File face=new File(fontsDir,"Yuri-"+fontRoot.getName()+ext);
                                if(face.isFile()&&fontsDir.equals(face.getCanonicalFile().getParentFile()))count+=face.length();
                            }
                            if(count<=0||count>12L*1024*1024||count>maxImportedFontBytes-importedFontBytes)continue;
                            importedFontBytes+=count;
                        }
                        mountedFonts.add(fontRoot.getPath());rtp.put(fontRoot.getPath());
                    }catch(java.io.IOException ignored){}
                }
            }
            if (rtp.length() > 0) conf.put("RTP",rtp);

            File out = new File(AppPaths.runtime(this), "launch_" + id + ".json");
            try (OutputStream os = new FileOutputStream(out)) {
                os.write(conf.toString(2).getBytes("UTF-8"));
            }
            CONFIG_PATH = out.getAbsolutePath();
            RgssDiagnostics.config(this,mGameId,rgss,conf.optBoolean("pathCache",true),compatibility,wfcrypt,yuriAssist!=null);
            RgssDiagnostics.recoveryConfig(this,mGameId,recovery);
            RgssDiagnostics.checkpoint(this,mGameId,"Launcher configuration ready");
            Log.i(TAG,"RGSS config prepared in "+(android.os.SystemClock.elapsedRealtime()-startupConfig)+" ms");
            Log.i(TAG, "RGSS startup config: "+rgss+"; scripts="+scripts+"; RTP directories="+rtp.length()+"; preload="+preload.length()+"; compatibility="+compatibility+"; wfcrypt="+wfcrypt+"; pathCache="+conf.optBoolean("pathCache",true));
        } catch (Exception e) {
            Log.e(TAG, "Cannot write launcher config", e);
            CONFIG_PATH = null;
        }
    }

    private File extractAsset(String asset, String name)
    {
        File out = new File(AppPaths.runtime(this), name);
        try (InputStream in = getAssets().open(asset); OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[16384];
            int r;
            while ((r = in.read(buf)) > 0)
                os.write(buf, 0, r);
            return out;
        } catch (Exception e) {
            Log.e(TAG, "Cannot extract " + asset, e);
            return null;
        }
    }

    private static volatile boolean sShowFps;
    private android.widget.TextView mFpsView;
    private final android.os.Handler fpsHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable fpsCheck=new Runnable(){
        @Override public void run(){
            if(!sShowFps||mFpsView==null||isFinishing()||isDestroyed())return;
            File dir=assistDirectory();
            if(dir!=null){
                File f=new File(dir,"fps.json");
                JSONObject health=RgssHealth.read(dir);String issue=RgssHealth.error(health);
                if(!issue.isEmpty()&&"failed".equals(health.optString("state"))){mFpsView.setText("Lỗi trợ giúp RGSS");fpsHandler.postDelayed(this,1000);return;}
                try{
                    if(f.isFile()&&f.length()<=512){
                        JSONObject value=new JSONObject(new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8));
                        double fps=value.optDouble("fps",-1),age=System.currentTimeMillis()/1000.0-value.optDouble("updated",0);
                        mFpsView.setText(age>=-1&&age<=3&&fps>=0&&fps<=1000?Math.round(fps)+("update".equals(value.optString("source"))?" update/s":" FPS"):"Đang đo FPS…");
                    }else mFpsView.setText(RgssHealth.waiting(health));
                }catch(Exception ignored){mFpsView.setText(RgssHealth.waiting(health));}
            }else if(!mIsOneShot)mFpsView.setText("FPS không có trong chế độ tương thích");
            fpsHandler.postDelayed(this,1000);
        }
    };
    private void refreshFpsTimer(){
        fpsHandler.removeCallbacks(fpsCheck);
        if(sShowFps)fpsHandler.post(fpsCheck);
    }

    /** Called by the Ruby layer about once per second ("fps" bridge command). */
    public void reportFps(final String fps)
    {
        if (!sShowFps || mFpsView == null)
            return;
        runOnUiThread(() -> mFpsView.setText(fps + " FPS"));
    }

    /** Exit metadata survives a native crash. Only include prior RGSS process
     * records when the owner explicitly exports the game log. No raw traces,
     * system-wide logs, saved text, or other applications' exit histories. */
    private void appendPriorRgssExit(OutputStream out) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager)getSystemService(ACTIVITY_SERVICE);
            if (am == null) return;
            java.util.List<android.app.ApplicationExitInfo> exits =
                am.getHistoricalProcessExitReasons(getPackageName(), 0, 12);
            int included=0;
            for (android.app.ApplicationExitInfo record: exits) {
                if (!(getPackageName()+":rgss").equals(record.getProcessName())) continue;
                if (record.getPid()==android.os.Process.myPid() || included>=3) continue;
                String time = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date(record.getTimestamp()));
                String reason;
                switch (record.getReason()) {
                    case android.app.ApplicationExitInfo.REASON_EXIT_SELF: reason="EXIT_SELF"; break;
                    case android.app.ApplicationExitInfo.REASON_PACKAGE_UPDATED: reason="PACKAGE_UPDATED"; break;
                    case android.app.ApplicationExitInfo.REASON_CRASH: reason="JAVA_CRASH"; break;
                    case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE: reason="NATIVE_CRASH"; break;
                    case android.app.ApplicationExitInfo.REASON_LOW_MEMORY: reason="LOW_MEMORY"; break;
                    case android.app.ApplicationExitInfo.REASON_SIGNALED: reason="SIGNAL"; break;
                    case android.app.ApplicationExitInfo.REASON_ANR: reason="ANR"; break;
                    default: reason="OTHER("+record.getReason()+")";
                }
                String line="Previous RGSS exit: "+time+" "+reason+" status="+record.getStatus()
                    +" pssKB="+record.getPss()+" rssKB="+record.getRss()+"\n";
                out.write(line.getBytes(java.nio.charset.StandardCharsets.UTF_8)); included++;
            }
        } catch (Exception ignored) {
            // Log export must still work when Android denies or omits history.
        }
    }

    /** Saves this game's log (logcat) to Documents and offers to share it. */
    private void exportLog()
    {
        new Thread(() -> {
            File out = new File(AppPaths.documents(this), "mkxp-z-log.txt");
            try {
                String[] cmd = Build.VERSION.SDK_INT >= 24
                    ? new String[] {"logcat", "-d", "-v", "time", "--pid=" + android.os.Process.myPid()}
                    : new String[] {"logcat", "-d", "-v", "time"};
                Process proc = Runtime.getRuntime().exec(cmd);
                try (InputStream in = proc.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                    String header = "mkxp-z " + Build.MANUFACTURER + " " + Build.MODEL + " Android "
                        + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\nGame: " + GAME_PATH + "\n\n";
                    os.write(header.getBytes("UTF-8"));
                    appendPriorRgssExit(os);
                    com.hatkid.mkxpz.RgssDiagnostics.append(this,mGameId,os);
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = in.read(buf)) > 0)
                        os.write(buf, 0, r);
                    File boot = new File(AppPaths.runtime(this), "rgss-boot.log");
                    if (boot.isFile()) {
                        os.write("\n\n--------- Yuri RGSS boot trace\n".getBytes("UTF-8"));
                        try (InputStream trace = new java.io.FileInputStream(boot)) {
                            int remaining = 128 * 1024;
                            while (remaining > 0 && (r = trace.read(buf, 0, Math.min(buf.length, remaining))) > 0) {
                                os.write(buf, 0, r);
                                remaining -= r;
                            }
                        }
                    }
                }
                runOnUiThread(() -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_STREAM, com.hatkid.mkxpz.provider.FilesProvider.uriFor(this, out));
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(Intent.createChooser(share, getString(R.string.export_log)));
                    } catch (Exception e) {
                        android.widget.Toast.makeText(this, out.getAbsolutePath(), android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Ui.error(this, String.valueOf(e.getMessage())));
            }
        }, "mkxpz-log").start();
    }

    /**
     * Games run at 60 FPS: on 90/120 Hz screens, ask for a 60 Hz mode so
     * every frame is shown for the same time (no judder / stutter).
     */
    private void preferSixtyHertz()
    {
        try {
            if (Build.VERSION.SDK_INT >= 23) {
                android.view.Display d = getWindowManager().getDefaultDisplay();
                android.view.Display.Mode cur = d.getMode();
                for (android.view.Display.Mode m : d.getSupportedModes()) {
                    if (m.getPhysicalWidth() == cur.getPhysicalWidth()
                        && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && Math.abs(m.getRefreshRate() - 60f) < 1f) {
                        android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                        if (lp.preferredDisplayModeId != m.getModeId()) {
                            lp.preferredDisplayModeId = m.getModeId();
                            getWindow().setAttributes(lp);
                        }
                        break;
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= 30 && mSurface != null) {
                android.view.Surface s = mSurface.getHolder().getSurface();
                if (s != null && s.isValid())
                    s.setFrameRate(60f, android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Cannot set 60 Hz: " + t);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus)
    {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus)
            preferSixtyHertz();
        else if(mTouch!=null)mTouch.releasePressed();
    }

    /** SDL mouse events use the actual surface's pixel coordinates. */
    private void dispatchVirtualMouse(int action,int button,float x,float y){
        if(mSurface==null||mPointer==null)return;
        int converted;
        switch(action){
            case VirtualPointerView.MOVE:converted=MotionEvent.ACTION_MOVE;break;
            case VirtualPointerView.DOWN:converted=MotionEvent.ACTION_DOWN;break;
            case VirtualPointerView.UP:converted=MotionEvent.ACTION_UP;break;
            default:return; // SDL generates click/context behavior from real buttons.
        }
        int[] origin=new int[2],surface=new int[2];mPointer.getLocationOnScreen(origin);mSurface.getLocationOnScreen(surface);
        float sx=Math.max(0,Math.min(Math.max(0,mSurface.getWidth()-1),x+origin[0]-surface[0]));
        float sy=Math.max(0,Math.min(Math.max(0,mSurface.getHeight()-1),y+origin[1]-surface[1]));
        SDLActivity.onNativeMouse(button,converted,sx,sy,false);
    }

    private void buildOverlay()
    {
        sShowFps = Prefs.get(this).getBoolean("show_fps", false);
        mFpsView = new android.widget.TextView(this);
        mFpsView.setTextColor(0xFF00FF00);
        mFpsView.setTextSize(12);
        mFpsView.setBackgroundColor(0x88000000);
        mFpsView.setPadding(Ui.dp(this, 6), Ui.dp(this, 2), Ui.dp(this, 6), Ui.dp(this, 2));
        mFpsView.setText("-- FPS");
        mFpsView.setVisibility(sShowFps ? android.view.View.VISIBLE : android.view.View.GONE);
        RelativeLayout.LayoutParams flp = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        flp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);
        flp.setMargins(0, Ui.dp(this, 4), Ui.dp(this, 4), 0);
        mLayout.addView(mFpsView, flp);
        refreshFpsTimer();

        // Circular quick-control launcher, shared look with MV/MZ. Keep drag support.
        mMenuButton = QuickGameMenu.iconButton(this,QuickGameMenu.PAD,"Mở điều khiển game",false);
        mMenuButton.setId(android.view.View.generateViewId());
        mMenuButton.setOnClickListener(v -> {if(mTouch!=null)mTouch.releasePressed();if(!mDrawer.isOpen()&&!mGamepadWanted&&mTouch!=null){mGamepadWanted=true;Prefs.get(this).edit().putBoolean("show_gamepad_"+mGameId,true).apply();mTouch.setVisibility(android.view.View.VISIBLE);}rebuildDrawer();mDrawer.setAnchor(mMenuButton);mDrawer.toggle();});
        int menuSize=Ui.dp(this,mIsOneShot?40:32);
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(menuSize,menuSize);
        lp.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        // Keep OneShot's adjacent journal button in its established special layout.
        lp.addRule(mIsOneShot?RelativeLayout.CENTER_HORIZONTAL:RelativeLayout.ALIGN_PARENT_LEFT);
        lp.setMargins(0,Ui.dp(this,6),0,0);
        mLayout.addView(mMenuButton,lp);
        if(!mIsOneShot&&mLayout instanceof RelativeLayout)mFloatingMenu=new FloatingYuriMenu(this,(RelativeLayout)mLayout,mMenuButton,mFpsView,mTouch,mGameId);
        File captionDir=assistDirectory();
        if(captionDir!=null&&mLayout instanceof RelativeLayout)mCaption=new RgssCaption(this,(RelativeLayout)mLayout,captionDir,mMenuButton);

        mDrawer = new QuickGameMenu(this);
        mDrawer.setOnRefresh(this::rebuildDrawer);mDrawer.setOnVisibility(open->mMenuButton.setVisibility(open||mTouch.isEditing()?android.view.View.GONE:android.view.View.VISIBLE));
        mDrawer.setOnToolsVisibility(open->{if(open){mTouch.closeKeyboard();mTouch.setVisibility(android.view.View.GONE);mPointer.enable(false);}else {mTouch.setVisibility(mGamepadWanted?android.view.View.VISIBLE:android.view.View.GONE);mPointer.enable(mTouch.isMouseMode()&&!mTouch.isEditing());}});
        mLayout.addView(mDrawer, new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rebuildDrawer();
    }

    /** View id of the round launcher, so adjacent overlay buttons stay aligned. */
    public int menuButtonId()
    {
        return mMenuButton != null ? mMenuButton.getId() : android.view.View.NO_ID;
    }

    public void rebuildDrawer()
    {
        if(mDrawer==null||mTouch==null)return;
        java.util.ArrayList<QuickGameMenu.Action> quick=new java.util.ArrayList<>(),tools=new java.util.ArrayList<>();
        quick.add(new QuickGameMenu.Action(QuickGameMenu.CURSOR,mTouch.isMouseMode()?"Tắt con trỏ":"Bật con trỏ",()->mTouch.setMouseMode(!mTouch.isMouseMode()),mTouch.isMouseMode()));
        quick.add(new QuickGameMenu.Action(QuickGameMenu.STAR,"Công cụ trò chơi",null));
        quick.add(new QuickGameMenu.Action(mGamepadWanted?QuickGameMenu.PAD_HIDDEN:QuickGameMenu.PAD,getString(mGamepadWanted?R.string.hide_gamepad:R.string.show_gamepad),()->{
            mGamepadWanted=!mGamepadWanted;Prefs.get(this).edit().putBoolean("show_gamepad_"+mGameId,mGamepadWanted).apply();mTouch.closeKeyboard();mTouch.setVisibility(mGamepadWanted?android.view.View.VISIBLE:android.view.View.GONE);
        }));
        quick.add(new QuickGameMenu.Action(mTouch.isDiagonal()?QuickGameMenu.DIAGONAL:QuickGameMenu.FOUR,mTouch.isDiagonal()?"Chuyển 4 hướng":"Chuyển 8 hướng",()->{boolean next=!mTouch.isDiagonal();mTouch.setDiagonal(next);Prefs.get(this).edit().putBoolean("gamepad_diagonal_"+mGameId,next).apply();},mTouch.isDiagonal()));
        quick.add(new QuickGameMenu.Action(QuickGameMenu.EDIT,"Tạo / chỉnh phím ảo",()->{if(mMenuButton!=null)mMenuButton.setVisibility(android.view.View.GONE);mTouch.startEditor();}));
        quick.add(new QuickGameMenu.Action(QuickGameMenu.KEYBOARD,mTouch.isKeyboardOpen()?"Đóng bàn phím":"Bàn phím",mTouch::toggleKeyboard,mTouch.isKeyboardOpen()));
        quick.add(new QuickGameMenu.Action(QuickGameMenu.RESET,"Khởi động lại F12",this::requestGameReset));
        File assist=assistDirectory();
        if(assist!=null){
            tools.add(new QuickGameMenu.Action(QuickGameMenu.TRANSLATE,"Việt hóa trực tiếp",()->translationBridge("show")));
            tools.add(new QuickGameMenu.Action(QuickGameMenu.TRAINER,"Trainer",()->YuriTrainer.show(this,assist)));
            tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Trạng thái dịch",()->{
                JSONObject health=RgssHealth.read(assist);String issue=RgssHealth.error(health);
                String status=!issue.isEmpty()?issue:"ready".equals(health.optString("state"))?
                    ("Ruby đã nạp cầu nối • "+health.optString("backend","mkxp-z")+"\nTrạng thái: "+("frame".equals(health.optString("stage"))?"Đã nhận khung hình":"Chờ khung hình đầu")):RgssHealth.waiting(health);
                if(health.has("loadedRows"))status+="\nEngine: "+health.optString("edition","?")+" · "+health.optString("source","?")+" → "+health.optString("target","?")+
                    "\nĐã nạp: "+health.optInt("loadedRows")+" mục từ điển"+ "\nHiển thị: "+(health.optBoolean("translation")?health.optString("displayMode","translated"):"Đã tắt")+
                    "\nHook thoại: "+(health.optBoolean("legacyHook")?"Có":"Chưa nhận diện")+(health.optBoolean("essentialsHook")?" · Pokémon Essentials":"")+
                    "\nGhi nhận: "+health.optInt("recentKeys")+" câu gần đây";
                Ui.dialog(this).setTitle("Kiểm tra dịch / Trainer").setMessage(status).setPositiveButton("OK",null).show();
            }));
        }else tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Trợ giúp tương thích",()->Toast.makeText(this,"Thoát game rồi mở chế độ bình thường để sử dụng.",Toast.LENGTH_LONG).show()));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Yuri AI",()->{try{android.content.Intent chat=new android.content.Intent();chat.setClassName("yuri.vnsvault.vn","yuri.vnsvault.vn.YuriChatActivity");chat.putExtra("YURI_CHAT_GAME_ID",mGameId);startActivity(chat);}catch(RuntimeException e){Toast.makeText(this,"Không mở được Yuri AI",Toast.LENGTH_SHORT).show();}}));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.SETTINGS,"Hình ảnh / hiệu năng",()->RgssRenderSettings.show(this,mGameId,()->rebuildDrawer())));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.AUDIO,"Âm lượng",this::showGameVolume));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.ROTATE,"Xoay màn hình",()->setRequestedOrientation(getRequestedOrientation()==ActivityInfo.SCREEN_ORIENTATION_PORTRAIT?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.RESET,"Khởi động lại F12",this::requestGameReset));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.FPS,sShowFps?"Ẩn FPS":"Hiện FPS",()->{
            sShowFps=!sShowFps;Prefs.get(this).edit().putBoolean("show_fps",sShowFps).apply();
            if(mFpsView!=null)mFpsView.setVisibility(sShowFps?android.view.View.VISIBLE:android.view.View.GONE);refreshFpsTimer();if(mFloatingMenu!=null)mLayout.post(mFloatingMenu::reposition);
        },sShowFps));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.FILE,"Xuất nhật ký",this::exportLog));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Phân tích game",()->{
            JSONObject a=mAnalysis!=null?mAnalysis:GameAnalyzer.loadOrAnalyze(this,new File(GAME_PATH),mGameId,false);
            Ui.dialog(this).setTitle(R.string.game_analysis).setMessage(GameAnalyzer.summary(a)+"\n\n"+GameAnalyzer.fileFor(this,mGameId).getAbsolutePath()).setPositiveButton(android.R.string.ok,null).show();
        }));
        tools.add(new QuickGameMenu.Action(QuickGameMenu.FOLDER,"Quản lý tệp",()->{
            Intent i=new Intent(this,FileManagerActivity.class);i.putExtra(FileManagerActivity.EXTRA_FROM_GAME,true);File start=mIsOneShot?AppPaths.documents(this):new File(GAME_PATH);i.putExtra(FileManagerActivity.EXTRA_START_PATH,start.getAbsolutePath());startActivity(i);
        }));
        if(mOneshot!=null){tools.add(new QuickGameMenu.Action(QuickGameMenu.FILE,getString(R.string.journal),mOneshot::toggleJournal));tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,getString(R.string.desktop),mOneshot::showDesktop));}
        tools.add(new QuickGameMenu.Action(QuickGameMenu.EXIT,"Thoát game",this::requestQuit));
        mDrawer.setControls(quick,tools);
    }

    private File assistDirectory() {
        Intent intent=getIntent();
        if(intent==null || intent.getBooleanExtra("yuri.rgss_compatibility",false))return null;
        String path=intent.getStringExtra("yuri.assist_path");
        return path!=null && new File(path).isFile()?new File(path).getParentFile():null;
    }

    // Launcher implementation stays in the app module; the runtime is an Android
    // library, so the narrow reflective boundary avoids a circular dependency.
    private void translationBridge(String action) {
        File dir=assistDirectory();
        if(dir==null)return;
        try {
            Class<?> bridge=Class.forName("yuri.vnsvault.vn.RgssTranslationUi");
            bridge.getMethod(action, Activity.class, File.class).invoke(null,this,dir);
        } catch(Exception e) {
            Log.w(TAG,"Yuri RGSS translation bridge: "+action,e);
            if("show".equals(action))Toast.makeText(this,"Không mở được Việt hóa; thử lại từ thư viện.",Toast.LENGTH_LONG).show();
        }
    }

    private void showGameVolume() {
        android.media.AudioManager manager=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
        if(manager==null)return;
        manager.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,android.media.AudioManager.ADJUST_SAME,android.media.AudioManager.FLAG_SHOW_UI);
    }

    private void requestGameReset() {
        Ui.confirm(this,"Khởi động lại game?","Tiến độ chưa lưu có thể mất. Yuri gửi phím F12; một số game có thể vô hiệu hóa chức năng này.",()->{
            if(!mStarted)return;
            SDLActivity.onNativeKeyDown(KeyEvent.KEYCODE_F12);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->SDLActivity.onNativeKeyUp(KeyEvent.KEYCODE_F12),80);
        });
    }

    private long mLastBack;

    /**
     * Back (gesture, button or key): close overlays, else toggle the in-game
     * menu. Debounced because some Android versions deliver both the key
     * event and the predictive back callback.
     */
    private void onGameBack()
    {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - mLastBack < 400)
            return;
        mLastBack = now;
        if(mTouch!=null&&mTouch.isEditing()){mTouch.stopEditor(false);return;}
        if(mTouch!=null&&mTouch.isKeyboardOpen()){mTouch.closeKeyboard();rebuildDrawer();return;}
        if (mOneshot != null && mOneshot.onBack())
            return;
        if (mDrawer != null){if(!mDrawer.back()){rebuildDrawer();mDrawer.setAnchor(mMenuButton);mDrawer.open();}}
    }

    /** Game drawer "Quit": games that block exiting get an in-game quit request. */
    private void requestQuit()
    {
        if (mOneshot != null && !OneshotBridge.allowExit) {
            nativeRequestQuit();
            return;
        }
        Ui.confirm(this, getString(R.string.quit), getString(R.string.quit_confirm), ()->{RgssDiagnostics.event(this,mGameId,"userQuit",0);finish();});
    }

    public static native void nativeRequestQuit();

    public OneshotBridge oneshot()
    {
        return mOneshot;
    }

    public Gamepad gamepad()
    {
        return mGamepad;
    }

    public TouchOverlay touch()
    {
        return mTouch;
    }

    public boolean gamepadWanted()
    {
        return mGamepadWanted;
    }

    @Override
    protected void onNewIntent(Intent intent)
    {
        super.onNewIntent(intent);
        String path = intent == null ? null : intent.getStringExtra(EXTRA_GAME_PATH);
        if (path != null && !path.equals(GAME_PATH)) {
            // Only one game can run per process (Ruby cannot be restarted)
            android.widget.Toast.makeText(this, getString(R.string.another_game_running, mGameTitle),
                android.widget.Toast.LENGTH_LONG).show();
        }
        handleIntentAction(intent);
    }

    private void handleIntentAction(Intent intent)
    {
        if (intent != null && ACTION_OPEN_JOURNAL.equals(intent.getAction()) && mOneshot != null)
            mOneshot.openJournal();
    }

    @Override
    protected void onStart()
    {
        super.onStart();

        if (!mStarted) {
            if (new File(OBB_MAIN_FILENAME).exists() && getIntent().getStringExtra(EXTRA_GAME_PATH) == null) {
                Log.v(TAG, "Main OBB file found, starting with main OBB mount");
                mStorageManager.mountObb(OBB_MAIN_FILENAME, null, obbListener);
            } else {
                runSDLThread();
            }
        } else {
            runSDLThread();
        }
    }

    @Override
    protected void onNativeMainReturned(int status) {
        RgssDiagnostics.event(this,mGameId,"nativeReturned",status);
    }

    @Override
    protected void onResume(){
        super.onResume();
        if(mPointer!=null&&mTouch!=null)mPointer.enable(mTouch.isMouseMode()&&!mTouch.isEditing());
    }

    @Override
    protected void onPause(){
        if(mTouch!=null)mTouch.releasePressed();if(mDrawer!=null)mDrawer.close();if(mPointer!=null)mPointer.enable(false);
        super.onPause();
    }

    @Override
    protected void onDestroy()
    {
        if(mTouch!=null)mTouch.releasePressed();
        RgssDiagnostics.event(this,mGameId,"activityDestroyed",isChangingConfigurations()?1:0);
        fpsHandler.removeCallbacks(fpsCheck);
        if(mCaption!=null){mCaption.close();mCaption=null;}
        if(mFloatingMenu!=null){mFloatingMenu.close();mFloatingMenu=null;}
        if (assistDirectory() != null) translationBridge("detach");
        if (mBack != null)
            mBack.unregister();
        if (mOneshot != null)
            mOneshot.onDestroy();
        super.onDestroy();
        if(mSaveLock!=null)try{mSaveLock.close();}catch(Exception ignored){}

        // HACK: Exiting the JVM (process) since Ruby does not like being
        // re-initialized in the same process. The game runs in ":game", so
        // the launcher is not affected.
        System.exit(0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed()
    {
        if (mBack != null)
            mBack.handle();
        else
            super.onBackPressed();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent evt)
    {
        int code = evt.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK) {
            // Pre-Android 13 back key: open the in-game menu instead of quitting
            if (evt.getAction() == KeyEvent.ACTION_UP && mDrawer != null)
                onGameBack();
            return true;
        }

        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN
            && code != KeyEvent.KEYCODE_VOLUME_MUTE) {
            // Hide gamepad view on physical key events
            if (!mGamepadInvisible && evt.getDevice() != null && !evt.getDevice().isVirtual()) {
                if (mTouch != null) mTouch.setAutoHidden(true);
                mGamepadInvisible = true;
            }
        }

        if (mGamepad.processGamepadEvent(evt))
            return true;

        return super.dispatchKeyEvent(evt);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent evt)
    {
        if (mGamepadInvisible && mGamepadWanted) {
            if (mTouch != null) mTouch.setAutoHidden(false);
            mGamepadInvisible = false;
        }
        return super.dispatchTouchEvent(evt);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent evt)
    {
        if (mGamepad.processDPadEvent(evt))
            return true;
        return super.onGenericMotionEvent(evt);
    }

    @Override
    public void loadLibraries() {
        for(String lib:getLibraries()){
            RgssDiagnostics.checkpoint(this,mGameId,"Loading native library: "+lib);
            org.libsdl.app.SDL.loadLibrary(lib,this);
        }
        RgssDiagnostics.checkpoint(this,mGameId,"Native libraries ready");
    }

    /** Arguments for native mkxp-z (main.cpp / config.cpp). */
    @Override
    protected String[] getArguments()
    {
        RgssDiagnostics.checkpoint(this,mGameId,"Entering SDL native main");
        java.util.ArrayList<String> args = new java.util.ArrayList<>();
        if (DEBUG)
            args.add("debug");
        if (CONFIG_PATH != null)
            args.add("--conf=" + CONFIG_PATH);
        return args.toArray(new String[0]);
    }

    // ---------------------------------------------------------------------
    // Static methods called from native code (JNI)
    // ---------------------------------------------------------------------

    /** systemImpl.cpp: current device locale tag (e.g. "es_CO"). */
    @SuppressWarnings("unused")
    private static String getSystemLanguage()
    {
        return Locale.getDefault().toString();
    }

    /** systemImpl.cpp: "user name" = player name from settings or the device name. */
    @SuppressWarnings("unused")
    public static String getUserName()
    {
        Context ctx = getContext();
        return ctx == null ? "Android" : Prefs.playerName(ctx);
    }

    /**
     * android-binding.cpp: generic bridge used by the Ruby compatibility
     * layers (Android.bridge). Called without the Ruby GVL, may block.
     */
    @SuppressWarnings("unused")
    public static byte[] bridge(String cmd, byte[] arg)
    {
        String a;
        try {
            a = new String(arg == null ? new byte[0] : arg, "UTF-8");
        } catch (Exception e) {
            a = "";
        }
        String result;
        try {
            result = OneshotBridge.handle(instance(), cmd, a);
        } catch (Throwable t) {
            Log.e(TAG, "bridge(" + cmd + ") failed", t);
            result = "";
        }
        try {
            return (result == null ? "" : result).getBytes("UTF-8");
        } catch (Exception e) {
            return new byte[0];
        }
    }

    @SuppressWarnings("unused")
    private static boolean hasVibrator()
    {
        Vibrator vib = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
        return vib != null && vib.hasVibrator();
    }

    @SuppressWarnings({"unused", "deprecation"})
    public static void vibrate(int duration)
    {
        Vibrator vib = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (vib == null)
            return;
        if (Build.VERSION.SDK_INT >= 26)
            vib.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE));
        else
            vib.vibrate(duration);
    }

    @SuppressWarnings("unused")
    private static void vibrateStop()
    {
        Vibrator vib = (Vibrator) getContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (vib != null)
            vib.cancel();
    }

    @SuppressWarnings("unused")
    private static boolean inMultiWindow(Activity activity)
    {
        return Build.VERSION.SDK_INT >= 24 && activity.isInMultiWindowMode();
    }

    public static String gamePath()
    {
        return GAME_PATH;
    }
}
