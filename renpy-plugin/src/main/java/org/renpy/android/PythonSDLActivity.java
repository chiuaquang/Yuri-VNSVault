package org.renpy.android;

import org.libsdl.app.SDLActivity;
import yuri.vnsvault.renpy.RenpyOverlay;
import yuri.vnsvault.renpy.NativeTrainerBridge;
import yuri.vnsvault.renpy.NativeTrainerUi;
import yuri.vnsvault.renpy.NativeTranslationBridge;
import yuri.vnsvault.shared.LiveChoices;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.View.OnSystemUiVisibilityChangeListener;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Toast;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

public class PythonSDLActivity extends SDLActivity {

    /**
     * This exists so python code can access this activity.
     */
    public static PythonSDLActivity mActivity = null;

    /**
     * The layout that contains the SDL view. VideoPlayer uses this to add
     * its own view on on top of the SDL view.
     */
    public FrameLayout mFrameLayout;

    /**
     * A layout that contains mLayout. This is a 3x3 grid, with the layout
     * in the center. The idea is that if someone wants to show an ad, they
     * can stick it in one of the other cells..
     */
    public LinearLayout mVbox;

    /**
     * This is set by the renpy.iap.Store when it's loaded. If it's not loadable, this
     * remains null;
     */
    public StoreInterface mStore = null;

    private File customLoaderPrivate;
    // A game-supplied loader may create symlinks in its own session. Never
    // follow them while deleting that isolated session.
    static void deleteLoaderSession(File f){
        if(!java.nio.file.Files.isSymbolicLink(f.toPath())&&f.isDirectory()){
            File[] children=f.listFiles();if(children!=null)for(File c:children)deleteLoaderSession(c);
        }
        f.delete();
    }
    public String mGamePath = "";
    public String mGameName = "";
    public String mEnginePath = "";
    public String mEngineVersion = "";
    public String mEngineZip = "";
    public View mLoadingContainer = null;
    public long sessionStartTime = 0;

    ResourceManager resourceManager;

    protected String[] getLibraries() {
        if (yuri.vnsvault.renpy.EnginePack.splitLegacy(mEngineVersion)) return yuri.vnsvault.renpy.EnginePack.SPLIT_LIBRARIES.clone();
        if ("7.8.4".equals(mEngineVersion)) return new String[]{"rencompat","renpython"};
        return new String[] {
            "renpython",
        };
    }

    @Override
    protected String[] getArguments() {
        if (mGamePath != null && !mGamePath.isEmpty()) {
            return new String[] { mGamePath };
        }
        return new String[0];
    }

    // Creates the IAP store, when needed. /////////////////////////////////////////

    public void createStore() {
        if (Constants.store.equals("none")) {
            return;
        }

        try {
            Class<?> cls = Class.forName("org.renpy.iap.Store");
            cls.getMethod("create", PythonSDLActivity.class).invoke(null, this);
        } catch (Exception e) {
            Log.e("PythonSDLActivity", "Failed to create store: " + e.toString());
        }
    }

    // GUI code. /////////////////////////////////////////////////////////////

    public void addView(View view, int index) {
        mVbox.addView(view, index, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, (float) 0.0));
    }

    public void removeView(View view) {
        mVbox.removeView(view);
    }

    @Override
    public void setContentView(View view) {
        mFrameLayout = new FrameLayout(this);
        mFrameLayout.addView(view);

        mVbox = new LinearLayout(this);
        mVbox.setOrientation(LinearLayout.VERTICAL);
        mVbox.addView(mFrameLayout, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, (float) 1.0));

        super.setContentView(mVbox);
    }


    // Overriding this makes SDL respect the orientation given in the Android
    // manifest.
    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        return;
    }

    // Code to unpack python and get things running ///////////////////////////

    public void recursiveDelete(File f) {
        if (f.isDirectory()) {
            for (File r : f.listFiles()) {
                recursiveDelete(r);
            }
        }
        f.delete();
    }

    /**
     * This determines if unpacking one the zip files included in
     * the .apk is necessary. If it is, the zip file is unpacked.
     */
    public void unpackData(final String archivePath, File target) {

        new File(target, "main.pyo").delete();

        boolean shouldUnpack = false;
        String data_version = "extracted_yuri9_live2d_core_" + archivePath.hashCode();
        String disk_version = null;
        String disk_version_fn = target.getAbsolutePath() + "/.version";

        try {
            byte buf[] = new byte[64];
            InputStream is = new FileInputStream(disk_version_fn);
            int len = is.read(buf);
            disk_version = new String(buf, 0, len);
            is.close();
        } catch (Exception e) {
            disk_version = "";
        }

        if (!data_version.equals(disk_version)) {
            shouldUnpack = true;
        }

        if (shouldUnpack) {
            Log.v("python", "Extracting " + archivePath + " assets.");

            recursiveDelete(new File(target, "lib"));
            recursiveDelete(new File(target, "renpy"));

            target.mkdirs();

            AssetExtract ae = new AssetExtract(this);
            if (!ae.extractTar(archivePath, target.getAbsolutePath())) {
                toastError("Không giải nén được runtime native.");
                throw new IllegalStateException("Runtime extraction failed");
            }

            try {
                new File(target, ".nomedia").createNewFile();
                FileOutputStream os = new FileOutputStream(disk_version_fn);
                os.write(data_version.getBytes());
                os.close();
            } catch (Exception e) {
                Log.w("python", e);
            }
        }

    }

    /**
     * Show an error using a toast. (Only makes sense from non-UI
     * threads.)
     */
    public void toastError(final String msg) {

        final Activity thisActivity = this;

        runOnUiThread(new Runnable () {
            public void run() {
                Toast.makeText(thisActivity, msg, Toast.LENGTH_LONG).show();
            }
        });

        // Wait to show the error.
        synchronized (this) {
            try {
                this.wait(1000);
            } catch (InterruptedException e) {
            }
        }
    }

    public native void nativeSetEnv(String variable, String value);

    public void preparePython() {
        Log.v("python", "Starting preparePython.");
        yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint("Preparing Python environment");

        mActivity = this;

        android.content.SharedPreferences prefs = getSharedPreferences("RenPlayPrefs", Context.MODE_PRIVATE);
        prefs.edit().putBoolean("enable_translation",false).commit();
        yuri.vnsvault.renpy.NativeTranslationBridge.configure(this,getIntent());
        yuri.vnsvault.renpy.NativeTrainerBridge.configure(getIntent().getBooleanExtra("USE_TRAINER",false));
        yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint("Translation and trainer bridges configured");
        if (prefs.getBoolean("hw_video", true)) {
            nativeSetEnv("RENPY_HW_VIDEO", "1");
        } else {
            nativeSetEnv("RENPY_HW_VIDEO", "0");
        }

        if (prefs.getBoolean("phone_variant", false)) {
            nativeSetEnv("RENPY_VARIANT", "mobile touch phone small");
        } else {
            nativeSetEnv("RENPY_VARIANT", "pc large");
        }

        if (prefs.getBoolean("model_rendering", true)) {
            nativeSetEnv("RENPY_GL_MODEL", "1");
        } else {
            nativeSetEnv("RENPY_GL_MODEL", "0");
        }

        if (prefs.getBoolean("force_recompile", false)) {
            nativeSetEnv("RENPY_RECOMPILE", "1");
        }

        resourceManager = new ResourceManager(this);

        File oldExternalStorage = new File(Environment.getExternalStorageDirectory(), getPackageName());
        File externalStorage = getExternalFilesDir(null);
        File path;

        if (externalStorage == null) {
            externalStorage = oldExternalStorage;
        }

        File privateDir = new File(mEnginePath, "private");
        String customDigest=getIntent().getStringExtra("ORIGINAL_LOADER_DIGEST");
        if(customDigest!=null&&!customDigest.isEmpty()){
            // Never alter the cached/shared stock runtime. The native Ren'Py
            // process loads the exact original source only in this session.
            try{
                File cache=getCacheDir().getCanonicalFile();
                File[] old=cache.listFiles();
                if(old!=null)for(File f:old)if(f.getName().startsWith("renpy-origin-loader-")&&f.lastModified()<System.currentTimeMillis()-24L*60*60*1000)
                    deleteLoaderSession(f);
                privateDir=java.nio.file.Files.createTempDirectory(cache.toPath(),"renpy-origin-loader-").toFile();
                customLoaderPrivate=privateDir;
                unpackData(mEnginePath + "/private.mp3",privateDir);
                yuri.vnsvault.shared.RenpyGameLoader.installOriginal(new File(mGamePath),mEngineVersion,customDigest,privateDir);
                yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint("Original game loader staged in isolated runtime");
                yuri.vnsvault.shared.RenpyGameLoader.Candidate candidate=yuri.vnsvault.shared.RenpyGameLoader.inspect(new File(mGamePath));
                if(candidate!=null)for(String info:yuri.vnsvault.shared.RenpyGameLoader.archiveDiagnostics(new File(mGamePath),candidate.extension))
                    yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint(info);

            }catch(Exception ex){
                yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint("Original game loader preparation failed");
                if(customLoaderPrivate!=null)deleteLoaderSession(customLoaderPrivate);
                customLoaderPrivate=null;toastError("Không chuẩn bị được loader Ren’Py gốc. Hãy kiểm tra lại bộ game và engine.");
                throw new IllegalStateException("Original game loader preparation failed",ex);
            }
        }else unpackData(mEnginePath + "/private.mp3", privateDir);
        yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint("Engine private extracted: renpy="+new File(privateDir,"renpy").isDirectory()+", lib="+new File(privateDir,"lib").isDirectory());

        nativeSetEnv("ANDROID_PRIVATE", privateDir.getAbsolutePath());
        String cubism=yuri.vnsvault.renpy.CubismCoreStore.pathFor(this,mEngineVersion);
        nativeSetEnv("YURI_CUBISM_CORE",cubism);
        nativeSetEnv("YURI_CUBISM_ERROR",yuri.vnsvault.renpy.CubismCoreStore.missingReason(this,mEngineVersion));
        yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint(cubism.isEmpty()?"Live2D Core not installed for selected API":"Live2D Core ready for selected API");
        if(yuri.vnsvault.renpy.EnginePack.legacy(mEngineVersion)){
            // The older MINE/RAPT runtimes take their game from the engine base directory.
            // Link only the game subdirectory, never copy or change original resources.
            File gameLink=new File(privateDir,"game");
            try{
                if(java.nio.file.Files.isSymbolicLink(gameLink.toPath()))java.nio.file.Files.delete(gameLink.toPath());
                if(gameLink.exists())throw new IOException("Unexpected game directory inside runtime");
                android.system.Os.symlink(new File(mGamePath,"game").getCanonicalPath(),gameLink.getAbsolutePath());
            }catch(Exception e){throw new IllegalStateException("Không liên kết được game legacy",e);}
            nativeSetEnv("ANDROID_ARGUMENT",privateDir.getAbsolutePath());
            nativeSetEnv("ANDROID_MASBASE",privateDir.getAbsolutePath());
            nativeSetEnv("ANDROID_PACK_FF1",privateDir.getAbsolutePath());
            nativeSetEnv("PYTHONOPTIMIZE","2");
            nativeSetEnv("PYTHONHOME",privateDir.getAbsolutePath());
            nativeSetEnv("PYTHONPATH",privateDir.getAbsolutePath()+":"+new File(privateDir,"lib").getAbsolutePath());
        }

        if (mGamePath != null && !mGamePath.isEmpty()) {
            nativeSetEnv("ANDROID_PUBLIC", mGamePath);
            if(yuri.vnsvault.renpy.EnginePack.official(mEngineVersion))
                nativeSetEnv("YURI_GAME_ROOT",mGamePath);
            

            File gameSave=new File(mGamePath,"game/saves");File saveDir=gameSave.isDirectory()?gameSave:new File(mGamePath,"saves");
            saveDir.mkdirs();nativeSetEnv("RENPY_SAVE_PATH",saveDir.getAbsolutePath());nativeSetEnv("YURI_SAVE_DIR",saveDir.getAbsolutePath());
        } else {
            nativeSetEnv("ANDROID_PUBLIC", externalStorage.getAbsolutePath());
        }
        nativeSetEnv("ANDROID_OLD_PUBLIC", mGamePath);

        nativeSetEnv("ANDROID_APK", mEngineZip);

        if (!mAllPacksReady) {
            Log.i("python", "Waiting for all packs to become ready.");
        }

        synchronized (this) {
            while (!mAllPacksReady) {
                try {
                    this.wait();
                } catch (InterruptedException e) { /* pass */ }
            }
        }

        Log.v("python", "Finished preparePython.");
        yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint("Python environment ready");

    };

    // App lifecycle.
    public ImageView mPresplash = null;

    Bitmap getBitmap(String assetName) {
        try {
            InputStream is = getAssets().open(assetName);
            Bitmap rv = BitmapFactory.decodeStream(is);
            is.close();

            return rv;
        } catch (IOException e) {
            return null;
        }
    }

    boolean mAllPacksReady = true;

    // The pack download progress bar.
    ProgressBar mProgressBar = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Log.v("python", "onCreate()");
        if (getIntent() != null) {
            if (getIntent().hasExtra("GAME_PATH")) mGamePath = getIntent().getStringExtra("GAME_PATH");
            if (getIntent().hasExtra("GAME_NAME")) mGameName = getIntent().getStringExtra("GAME_NAME");
            if (getIntent().hasExtra("ENGINE_PATH")) mEnginePath = getIntent().getStringExtra("ENGINE_PATH");
            if (getIntent().hasExtra("ENGINE_VERSION")) mEngineVersion = getIntent().getStringExtra("ENGINE_VERSION");
            if (getIntent().hasExtra("ENGINE_ZIP")) mEngineZip = getIntent().getStringExtra("ENGINE_ZIP");
            if (getIntent().hasExtra("ENGINE_LIB")) SDLActivity.mEngineLibPath = getIntent().getStringExtra("ENGINE_LIB");
        }
        SDLActivity.mSplitLegacy=yuri.vnsvault.renpy.EnginePack.splitLegacy(mEngineVersion);
        yuri.vnsvault.renpy.RenpyDiagnostics.begin(this,getIntent().getStringExtra("GAME_ID"),mGamePath,mEngineVersion,SDLActivity.mSplitLegacy);
        super.onCreate(savedInstanceState);
        yuri.vnsvault.renpy.NativePerformance.configure(this,getIntent().getStringExtra("GAME_ID"));
        yuri.vnsvault.renpy.RenpyDiagnostics.checkpoint(mLayout==null?"SDL layout unavailable":"SDL activity initialized");

        if (mLayout == null) {
            return;
        }

        // Initalize the store support.
        createStore();

        mAllPacksReady = true;

        String bitmapFilename;

        if (mAllPacksReady) {
            bitmapFilename = "android-presplash";
        } else {
            bitmapFilename = "android-downloading";
        }

        // Show the presplash.
        Bitmap presplashBitmap = getBitmap(bitmapFilename + ".png");

        if (presplashBitmap == null) {
            presplashBitmap = getBitmap(bitmapFilename + ".jpg");
        }

        if (presplashBitmap != null) {

            mPresplash = new ImageView(this);
            mPresplash.setBackgroundColor(presplashBitmap.getPixel(0, 0));
            mPresplash.setScaleType(ImageView.ScaleType.FIT_CENTER);
            mPresplash.setImageBitmap(presplashBitmap);

            mLayout.addView(mPresplash, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, ViewGroup.LayoutParams.FILL_PARENT));
        }

        if (!mAllPacksReady) {
            RelativeLayout.LayoutParams prlp = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.FILL_PARENT, 20);
            prlp.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
            prlp.leftMargin = 20;
            prlp.rightMargin = 20;
            prlp.bottomMargin = 20;

            mProgressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            mLayout.addView(mProgressBar, prlp);
        }

        createLoadingCard();
        int size=RenpyOverlay.dp(this,48);
        FrameLayout tr=RenpyOverlay.avatar(this,48,()->gameMenu());
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(size,size,Gravity.TOP|Gravity.RIGHT);
        tp.topMargin=RenpyOverlay.dp(this,8);tp.rightMargin=RenpyOverlay.dp(this,10);
        mFrameLayout.addView(tr,tp);
    }

    private void gameMenu(){
        boolean trainer=NativeTrainerBridge.isEnabled();
        boolean live=NativeTranslationBridge.isEnabled();
        RenpyOverlay.menu(this,"Yuri VNSVault","Ren’Py "+mEngineVersion+" • Trợ giúp trò chơi",
            new RenpyOverlay.Action("translate","Việt hóa trò chơi",live?(NativeTranslationBridge.isDictionaryOnly()?"Bản dịch đã lưu (ngoại tuyến)":"Đang dịch trực tiếp • "+NativeTranslationBridge.choiceLabel()):"Việt hóa đang tắt",this::translationMenu),
            new RenpyOverlay.Action("edit","Font / cỡ chữ",yuri.vnsvault.renpy.NativeFontSelection.label(),()->yuri.vnsvault.renpy.NativeFontSelection.open(this)),
            new RenpyOverlay.Action("status","Hiệu năng / FPS",yuri.vnsvault.renpy.NativePerformance.status(),()->yuri.vnsvault.renpy.NativePerformance.open(this)),
            new RenpyOverlay.Action("trainer","Cheat Mod • Trainer","Tiền, vật phẩm, thiện cảm và chỉ số",()->{
                if(!NativeTrainerBridge.isEnabled())RenpyOverlay.confirm(this,"Bật Cheat Mod?","Dành cho game một người chơi. Hãy sao lưu save trước khi thay đổi dữ liệu.", "Bật Cheat Mod",()->{NativeTrainerBridge.setEnabled(true);NativeTrainerUi.show(this);});
                else NativeTrainerUi.show(this);
            }),
            new RenpyOverlay.Action("switch",trainer?"Tắt Cheat Mod":"Bật Cheat Mod",trainer?"Đang bật • bỏ khóa khi tắt":"Đang tắt",trainer?RenpyOverlay.GREEN:RenpyOverlay.TEXT,()->{
                NativeTrainerBridge.setEnabled(!trainer);Toast.makeText(this,trainer?"Đã tắt Trainer và xóa khóa":"Đã bật Trainer",Toast.LENGTH_SHORT).show();gameMenu();
            }),
            new RenpyOverlay.Action("exit","Thoát về thư viện","Lưu tiến trình trước khi thoát",RenpyOverlay.RED,()->RenpyOverlay.confirm(this,"Thoát game?","Hãy lưu tiến trình trong game trước khi thoát.","Thoát game",()->{yuri.vnsvault.renpy.RenpyDiagnostics.requestedExit();finish();})));
    }

    private void translationMenu(){
        boolean on=NativeTranslationBridge.isEnabled();
        boolean only=NativeTranslationBridge.isDictionaryOnly();
        RenpyOverlay.menu(this,"Việt hóa Ren’Py",NativeTranslationBridge.label(NativeTranslationBridge.source())+" → "+NativeTranslationBridge.label(NativeTranslationBridge.target()),
            new RenpyOverlay.Action("switch",on?(only?"Tắt bản dịch đã lưu":"Tắt dịch trực tiếp"):(only?"Bật bản dịch đã lưu":"Bật dịch trực tiếp"),on?(only?"Bản dịch ngoại tuyến":"Đang bật"):"Đang tắt",on?RenpyOverlay.GREEN:RenpyOverlay.TEXT,()->{
                Runnable change=()->{NativeTranslationBridge.setEnabled(!on);Toast.makeText(this,on?"Đã tắt dịch":only?"Đã bật bản dịch đã lưu. Câu chưa dịch giữ nguyên văn bản gốc.":"Đã bật "+NativeTranslationBridge.choiceLabel()+". Chữ gốc vẫn hiển thị khi chờ.",Toast.LENGTH_LONG).show();translationMenu();};
                if(!on&&!only)NativeTranslationBridge.ensureModel(this,NativeTranslationBridge.choice(),NativeTranslationBridge.source(),NativeTranslationBridge.target(),change);else change.run();
            }),
            new RenpyOverlay.Action("chip",only?"Chuyển sang dịch trực tiếp":"Dịch vụ / Model",only?"Chọn model để dịch thêm câu mới (có thể dùng mạng/API)":NativeTranslationBridge.choiceLabel(),this::chooseTranslationModel),
            new RenpyOverlay.Action("save","Chỉ dùng bản dịch đã lưu",only?"Đang dùng • không gọi dịch vụ/model":"Ngoại tuyến • câu thiếu giữ nguyên",()->{NativeTranslationBridge.setDictionaryOnly();Toast.makeText(this,"Đã bật bản dịch đã lưu (ngoại tuyến)",Toast.LENGTH_SHORT).show();translationMenu();}),
            new RenpyOverlay.Action("translate","Ngôn ngữ gốc",NativeTranslationBridge.label(NativeTranslationBridge.source()),()->chooseTranslationLanguage(true)),
            new RenpyOverlay.Action("translate","Ngôn ngữ đích",NativeTranslationBridge.label(NativeTranslationBridge.target()),()->chooseTranslationLanguage(false)),
            new RenpyOverlay.Action("edit","Font / cỡ chữ",yuri.vnsvault.renpy.NativeFontSelection.label(),()->yuri.vnsvault.renpy.NativeFontSelection.open(this)),
            new RenpyOverlay.Action("edit","Chỉnh sửa bản dịch trực tiếp","Sửa câu vừa dịch và lưu vào từ điển",()->NativeTranslationBridge.openEditor(this)),
            new RenpyOverlay.Action("save","Xuất file .rpy ngay","Lưu bản dịch đã hoàn thành",()->{NativeTranslationBridge.exportRpyNow();Toast.makeText(this,"Đang xuất .rpy. Xem Trạng thái.",Toast.LENGTH_LONG).show();}),
            new RenpyOverlay.Action("status","Trạng thái / thử lại","Xem tiến độ và lỗi dịch",()->RenpyOverlay.confirm(this,"Trạng thái dịch",NativeTranslationBridge.status(),"Thử lại",()->{if(NativeTranslationBridge.isDictionaryOnly())NativeTranslationBridge.retry();else NativeTranslationBridge.ensureModel(this,NativeTranslationBridge.choice(),NativeTranslationBridge.source(),NativeTranslationBridge.target(),NativeTranslationBridge::retry);})));
    }

    private void chooseTranslationModel(){
        boolean wasOnly=NativeTranslationBridge.isDictionaryOnly();
        RenpyOverlay.select(this,wasOnly?"Chọn model để bật dịch trực tiếp":"Chọn dịch vụ / Model",LiveChoices.LABELS,wasOnly?-1:LiveChoices.index(NativeTranslationBridge.choice()),index->{
            String id=LiveChoices.IDS[index];Runnable change=()->{boolean ok=NativeTranslationBridge.setChoice(id);if(ok&&wasOnly)NativeTranslationBridge.setEnabled(true);Toast.makeText(this,ok?(wasOnly?"Đã chuyển sang dịch trực tiếp • ":"Đã chọn ")+LiveChoices.label(id)+"; câu đã dịch được giữ lại.":"Cặp ngôn ngữ chưa hỗ trợ dịch vụ.",Toast.LENGTH_LONG).show();translationMenu();};
            if(LiveChoices.online(id))RenpyOverlay.confirm(this,LiveChoices.label(id),"Chỉ văn bản cần dịch gửi tới dịch vụ đã chọn. Không gửi save hay file game.",wasOnly?"Bật dịch trực tiếp":"Chọn model",change);else NativeTranslationBridge.ensureModel(this,id,NativeTranslationBridge.source(),NativeTranslationBridge.target(),change);
        });
    }
    private void chooseTranslationLanguage(boolean from){
        String[] choices=NativeTranslationBridge.languages(from);int selected=NativeTranslationBridge.indexOf(from?NativeTranslationBridge.source():NativeTranslationBridge.target(),from);
        RenpyOverlay.select(this,from?"Ngôn ngữ gốc":"Ngôn ngữ đích",choices,selected,index->{String code=NativeTranslationBridge.codeAt(index,from),s=from?code:NativeTranslationBridge.source(),t=from?NativeTranslationBridge.target():code;Runnable change=()->{NativeTranslationBridge.setLanguages(s,t);translationMenu();};if(NativeTranslationBridge.isEnabled()&&!NativeTranslationBridge.isDictionaryOnly())NativeTranslationBridge.ensureModel(this,NativeTranslationBridge.choice(),s,t,change);else change.run();});
    }

    private void createLoadingCard() {
        TextView message=new TextView(this);message.setText("Đang mở "+mGameName+" • Ren’Py "+mEngineVersion);message.setTextColor(0xffffffff);message.setBackgroundColor(0xff141414);message.setGravity(Gravity.CENTER);mLoadingContainer=message;
        mLayout.addView(mLoadingContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /**
     * Called by Ren'Py to hide the presplash after start.
     */
    public void hidePresplash() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (mActivity.mLoadingContainer != null) {
                    mActivity.mLayout.removeView(mActivity.mLoadingContainer);

                    mActivity.mLoadingContainer = null;
                }

                if (mActivity.mPresplash != null) {
                    mActivity.mPresplash.animate().alpha(0f).setDuration(350).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            if (mActivity.mPresplash != null) {
                                mActivity.mLayout.removeView(mActivity.mPresplash);
                                mActivity.mPresplash = null;
                            }
                        }
                    }).start();
                }

                if (mActivity.mProgressBar != null) {
                    mActivity.mLayout.removeView(mActivity.mProgressBar);
                    mActivity.mProgressBar = null;
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        Log.v("python", "onDestroy()");

        yuri.vnsvault.renpy.NativeTranslationBridge.flush();
        super.onDestroy();

        if (mStore != null) {
            mStore.destroy();
        }
        yuri.vnsvault.renpy.RenpyDiagnostics.activityClosed();
        if(customLoaderPrivate!=null){deleteLoaderSession(customLoaderPrivate);customLoaderPrivate=null;}
        // Python may be initialized only once in a process. Next game starts clean.
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        Log.v("python", "onNewIntent()");
        String next=intent.getStringExtra("GAME_PATH");
        if(next!=null&&!next.equals(mGamePath)){Toast.makeText(this,"Hãy thoát game hiện tại trước khi mở game khác.",Toast.LENGTH_LONG).show();return;}
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        yuri.vnsvault.renpy.NativeTranslationBridge.reloadReviewedDictionary();
        if (mGamePath != null && !mGamePath.isEmpty()) {
            sessionStartTime = System.currentTimeMillis();
        }
    }

    @Override
    protected void onPause() {
        yuri.vnsvault.renpy.NativeTranslationBridge.flush();
        super.onPause();
        if (mGamePath != null && !mGamePath.isEmpty() && sessionStartTime > 0) {
            long sessionDuration = System.currentTimeMillis() - sessionStartTime;
            sessionStartTime = 0;
            try {
                File statFile = new File(getFilesDir(), "playtime_" + mGamePath.hashCode() + ".stat");
                long total = 0;
                long today = 0;
                String lastDate = "";
                String currentDate = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());

                if (statFile.exists()) {
                    BufferedReader br = new BufferedReader(new FileReader(statFile));
                    String line = br.readLine();
                    br.close();
                    if (line != null) {
                        String[] parts = line.split(":");
                        if (parts.length >= 3) {
                            total = Long.parseLong(parts[0]);
                            today = Long.parseLong(parts[1]);
                            lastDate = parts[2];
                        }
                    }
                }

                if (!currentDate.equals(lastDate)) {
                    today = 0;
                }

                total += sessionDuration;
                today += sessionDuration;

                FileWriter fw = new FileWriter(statFile);
                fw.write(total + ":" + today + ":" + currentDate);
                fw.close();
            } catch (Exception e) {
                Log.e("PythonSDLActivity", "Failed to save playtime", e);
            }
        }
    }

    public boolean mStopDone = true;

    @Override
    public void onStop() {
        Log.v("python", "onStop() start.");

        super.onStop();
        long startTime = System.currentTimeMillis();

        synchronized (this) {
            while (true) {
                if (mStopDone) {
                    break;
                }

                // Backstop.
                if (startTime + 8000 < System.currentTimeMillis()) {
                    break;
                }

                try {
                    this.wait(100);
                } catch (InterruptedException e) { /* pass */ }

            }
        }

        Log.v("python", "onStop() done.");
    }

    public void armOnStop () {
        Log.v("python", "armOnStop()");
        mStopDone = false;
    }

    public void finishOnStop() {
        Log.v("python", "finishOnStop()");

        synchronized (this) {
            mStopDone = true;
            this.notifyAll();
        }
    }

    // Support public APIs. ////////////////////////////////////////////////////

    public void openUrl(String url) {
        openURL(url);
    }

    public void openEditor(String file) {
		File f = new File(file);

		Uri uri = null;
		if (Build.VERSION.SDK_INT >= 24) {
			uri = RenPyFileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
		} else {
			uri = Uri.fromFile(f);
		}

		Intent i = new Intent(Intent.ACTION_VIEW);
		i.setDataAndType(uri, "text/plain");
		i.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    public void vibrate(double s) {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null) {
			if (Build.VERSION.SDK_INT >= 26) {
				v.vibrate(VibrationEffect.createOneShot((int) (1000 * s), VibrationEffect.DEFAULT_AMPLITUDE));
			} else {
				v.vibrate((int) (1000 * s));
			}
		}
    }

    public int getDPI() {
        DisplayMetrics metrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(metrics);
        return metrics.densityDpi;
    }

    public PowerManager.WakeLock wakeLock = null;

    public void setWakeLock(boolean active) {
        if (wakeLock == null) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            wakeLock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK, "Screen On");
            wakeLock.setReferenceCounted(false);
        }

        if (active) {
            wakeLock.acquire();
        } else {
            wakeLock.release();
        }
    }

    // Activity Requests ///////////////////////////////////////////////////////

    // The thought behind this is that this will make it possible to call
    // mActivity.startActivity(Intent, requestCode), then poll the fields on
    // this object until the response comes back.

    public int mActivityResultRequestCode = -1;
    public int mActivityResultResultCode = -1;
    public Intent mActivityResultResultData = null;

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent resultData) {
        if (mStore != null && mStore.onActivityResult(requestCode, resultCode, resultData)) {
            return;
        }

        Log.v("python", "onActivityResult(" + requestCode + ", " + resultCode + ", " + resultData.toString() + ")");

        mActivityResultRequestCode = requestCode;
        mActivityResultResultCode = resultCode;
        mActivityResultResultData = resultData;

        super.onActivityResult(requestCode, resultCode, resultData);
    }
}
