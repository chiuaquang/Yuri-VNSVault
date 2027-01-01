package com.onscripter;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Point;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.view.KeyEvent;
import android.view.MotionEvent;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

class DemoRenderer extends GLSurfaceView_SDL.Renderer {
    public DemoRenderer(@NonNull ONScripterView.Builder builder) {
        mBuilder = builder;
        gameWidth=builder.initialWidth;gameHeight=builder.initialHeight;

        // Get the tree uri if supported
        if (ContentResolver.SCHEME_CONTENT.equals(builder.uri.getScheme())) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mTreeUri = DocumentsContract.buildDocumentUriUsingTree(builder.uri,
                        DocumentsContract.getTreeDocumentId(builder.uri));
                mGameDirectory = DocumentsContract.getDocumentId(builder.uri);
            } else {
                throw new IllegalStateException("Uri game path is incorrect, content scheme " +
                        "cannot be used for lower than lollipop");
            }
        } else {
            if (builder.uri.getPath() == null) {
                throw new NullPointerException("Cannot have null path for game uri "
                        + builder.uri.toString());
            }
            mTreeUri = null;
            mGameDirectory = builder.uri.getPath();
        }
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        // Set background to black when nothing is drawn
        gl.glEnable(GL10.GL_DEPTH_TEST);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        final Point size = getScaledDimensions(w, h);
        nativeResize(size.x, size.y);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if(mBuilder.diagnostics!=null)try{mBuilder.diagnostics.checkpoint("native-entry");}catch(Exception ignored){}
        nativeInitJavaCallbacks();

        // Calls main() and never returns, hehe - we'll call eglSwapBuffers() from native code
        doNativeInit();
    }

    void doNativeInit() {
        final List<String> flags = new ArrayList<>();
        flags.add("--language");
        flags.add(Locale.getDefault().getLanguage());
        if (mTreeUri != null) {
            flags.add("--use-java-io");
        }
        if (mBuilder.renderOutline) {
            flags.add("--render-font-outline");
        }
        if (mBuilder.readParentAssets) {
            flags.add("--use-parent-resources");
        }
        if (mBuilder.useHQAudio) {
            flags.add("--audio-hq");
        }
        if (mBuilder.fontPath != null) {
            flags.add("-f");
            flags.add(mBuilder.fontPath);
        }
        if (mBuilder.yuriSavedTranslations != null) {
            flags.add("--yuri-saved-translations");
            flags.add(mBuilder.yuriSavedTranslations);
        }
        if(mBuilder.yuriLiveLookup!=null){flags.add("--yuri-live-translations");}
        if (mBuilder.screenshotPath != null) {
            flags.add("--screenshot-path");
            flags.add(mBuilder.screenshotPath);
        }

        // If uses file scheme send the directory
        nativeInit(mTreeUri != null ? null : mGameDirectory, flags.toArray(new String[0]));
        if(mBuilder.diagnostics!=null)try{mBuilder.diagnostics.checkpoint("native-return");}catch(Exception ignored){}
    }

    // Called from native code, returns 1 on success, 0 when GL context lost
    // (user put app to background)
    @Keep
    public int swapBuffers() {
        return super.SwapBuffers() ? 1 : 0;
    }

    public void exitApp() {
        nativeDone();
    };

    Point getScaledDimensions(int containerWidth, int containerHeight) {
        final Point size = new Point(containerWidth, containerHeight);
        if(containerWidth<=0||containerHeight<=0)return size;
        int gameWidth = gameWidth();
        int gameHeight = gameHeight();
        if (gameWidth > 0 && gameHeight > 0) {
            float containerRatio = containerWidth * 1f / containerHeight;
            float gameRatio = gameWidth * 1f / gameHeight;

            if (gameRatio > containerRatio) {
                // Use container's width
                size.y = (int) (containerWidth / gameRatio);
            } else {
                // Use container's height
                size.x = (int) (containerHeight * gameRatio);
            }
        }
        return size;
    }

    private volatile int gameWidth,gameHeight;
    int gameWidth(){return gameWidth;} int gameHeight(){return gameHeight;}
    // Called from native onReady on the interpreter thread, before the UI callback.
    void readGameDimensions(){int w=nativeGetWidth(),h=nativeGetHeight();if(w>0&&h>0){gameWidth=w;gameHeight=h;}}

    private native void nativeInitJavaCallbacks();
    private native void nativeInit(String path, String[] arg);
    private native void nativeResize(int w, int h);
    private native void nativeDone();
    native int nativeGetWidth();
    native int nativeGetHeight();

    private final static String TAG = "DemoRenderer";

    @NonNull
    final String mGameDirectory;
    @Nullable
    final Uri mTreeUri;
    @NonNull
    final ONScripterView.Builder mBuilder;
}

class DemoGLSurfaceView extends GLSurfaceView_SDL {
    public DemoGLSurfaceView(@NonNull ONScripterView.Builder builder) {
        super(builder.context);
        nativeInitJavaCallbacks();
        mRenderer = new DemoRenderer(builder);
        setRenderer(mRenderer);
        mExitted = false;
        // Native opens the script once on its GL thread.
        // The bounded header estimate provides the initial view aspect ratio.
    }

    private final OnsInputState input=new OnsInputState(new OnsInputState.Sink(){
        public void mouse(int x,int y,int action){if(!mExitted)nativeMouse(x,y,action);}
        public void key(int code,int action){if(!mExitted)nativeKey(code,action);}
    });

    @Override
    public boolean onTouchEvent(final MotionEvent event) {
        if(mExitted)return true;
        final int action=event.getActionMasked();
        final int index=event.getActionIndex();
        switch(action){
            case MotionEvent.ACTION_DOWN:
                input.begin(event.getPointerId(index),(int)event.getX(index),(int)event.getY(index));
                break;
            case MotionEvent.ACTION_MOVE:
                if(input.pointer()>=0){
                    int active=event.findPointerIndex(input.pointer());
                    if(active<0)input.cancelPointer();
                    else input.move(input.pointer(),(int)event.getX(active),(int)event.getY(active));
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                input.end(event.getPointerId(index),(int)event.getX(index),(int)event.getY(index));
                break;
            case MotionEvent.ACTION_CANCEL:
                input.cancelPointer();
                break;
            default: // The engine has one mouse; ignore extra fingers.
                break;
        }
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused&&input!=null)input.releaseAll();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        final Point size = mExitted ? mLastGameSize : mRenderer.getScaledDimensions(
                MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.getSize(heightMeasureSpec));
        if (size.x > 0 && size.y > 0) {
            mLastGameSize = size;
        }
        setMeasuredDimension(size.x, size.y);
    }

    public void exitApp() {
        input.releaseAll();
        mExitted = true;
        mRenderer.exitApp();
    };

    @Override
    public boolean onKeyDown(int keyCode, final KeyEvent event) {
        if(keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            Activity activity = (Activity) this.getContext();
            AudioManager audio = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
            int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    + (keyCode == KeyEvent.KEYCODE_VOLUME_UP ? 1 : (-1));
            if (volume >= 0 && volume <= audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, AudioManager.FLAG_SHOW_UI);
            }
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_MENU) {
            super.onKeyDown(keyCode, event);
            return false;
        }
        if(!mExitted)input.keyDown(keyCode);
        return true;
    }

    @Override
    public boolean onKeyUp(int keyCode, final KeyEvent event) {
        if(keyCode == KeyEvent.KEYCODE_MENU){
            super.onKeyUp(keyCode, event);
            return false;
        }
        if(!mExitted)input.keyUp(keyCode);
        return true;
    }

    @Override
    public void onPause() {
        input.releaseAll();
        triggerKeyEvent(0, 3); // send SDL_ACTIVEEVENT

        // Some games require saving the gloval again when going to overview to save last file
        queueEvent(mSaveGameSettingsRunnable);
        super.onPause();
    }

    @Override
    public void onResume() {
        super.onResume();
        triggerKeyEvent(0, 3); // send SDL_ACTIVEEVENT
    }

    protected void triggerKeyEvent(int keyCode, int down) {
        if (!mExitted) {
            nativeKey(keyCode, down);
        }
    }

    protected void onFinish() {
        mExitted = true;
    }

    @NonNull
    protected String getGamePath() {
        return mRenderer.mGameDirectory;
    }

    @Nullable
    protected Uri getTreeUri() {
        return mRenderer.mTreeUri;
    }

    private final Runnable mSaveGameSettingsRunnable = new Runnable() {
        @Override
        public void run() {
            nativeSaveGameSettings();
        }
    };

    private Point mLastGameSize=new Point(0,0);
    private volatile boolean mExitted;

    DemoRenderer mRenderer;

    private native void nativeSaveGameSettings();
    private native int nativeInitJavaCallbacks();
    private native void nativeMouse( int x, int y, int action );
    private native void nativeKey( int keyCode, int down );
}
