package com.hatkid.mkxpz;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.os.Build;
import android.util.AtomicFile;
import org.json.JSONObject;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;
import com.hatkid.mkxpz.provider.FilesProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Per-game fatal-error report, captured before the resource is torn down.
 * Never starts the game, scans storage, uploads, or shares automatically. */
public final class RgssDiagnostics {
    private static final int LIMIT = 32 * 1024;
    private RgssDiagnostics() {}
    static boolean validId(String id) {return id!=null && id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,127}");}
    public static void markGame(Context ctx, String id) {
        File marker = new File(AppPaths.runtime(ctx), "rgss_error_game");
        try(FileOutputStream out=new FileOutputStream(marker)){
            // Invalid IDs must disable capture rather than reuse a stale game.
            out.write((validId(id)?id:"!").getBytes(StandardCharsets.UTF_8));
        }catch(Exception ignored){marker.delete();}
        if(!validId(id))return;
        synchronized(RgssDiagnostics.class){
            try{
                File current=sessionFile(ctx,id,"session.json"),previous=sessionFile(ctx,id,"previous.json");
                JSONObject before=readSession(current);
                if(before!=null)writeSession(previous,before);
                String version="";
                try{version=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName;}catch(Exception ignored){}
                writeSession(current,new JSONObject().put("pid",android.os.Process.myPid()).put("started",System.currentTimeMillis())
                    .put("appVersion",version).put("androidSdk",Build.VERSION.SDK_INT).put("model",Build.MODEL));
            }catch(Exception ignored){}
        }
    }
    static File sessionFile(Context ctx,String gameId,String suffix){
        if(!validId(gameId))return null;
        File dir=new File(AppPaths.runtime(ctx),"rgss-errors");dir.mkdirs();
        File result=new File(dir,gameId+"."+suffix);
        try{
            if(!dir.getCanonicalFile().equals(dir.getAbsoluteFile())||!result.getCanonicalFile().equals(result.getAbsoluteFile()))return null;
            return result;
        }catch(Exception e){return null;}
    }
    private static JSONObject readSession(File file){
        if(file==null||!file.isFile()||file.length()>4096)return null;
        try{return new JSONObject(new String(java.nio.file.Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));}
        catch(Exception e){return null;}
    }
    private static void writeSession(File file,JSONObject session)throws Exception{
        if(file==null)return;
        AtomicFile atomic=new AtomicFile(file);FileOutputStream out=null;
        try{out=atomic.startWrite();out.write(session.toString().getBytes(StandardCharsets.UTF_8));atomic.finishWrite(out);}
        catch(Exception e){if(out!=null)atomic.failWrite(out);throw e;}
    }
    /** Distinguish native return (including exit code 0), user-requested quit,
     * and Android lifecycle teardown. Called before the activity exits. */
    public static synchronized void event(Context ctx,String id,String stage,int status){
        if(!stage.equals("nativeReturned")&&!stage.equals("activityDestroyed")&&!stage.equals("userQuit"))return;
        try{
            File f=sessionFile(ctx,id,"session.json");JSONObject s=readSession(f);
            if(s==null||s.optInt("pid",-1)!=android.os.Process.myPid())return;
            s.put(stage,System.currentTimeMillis()).put(stage+"Status",status);
            writeSession(f,s);
        }catch(Exception ignored){}
    }
    public static synchronized void config(Context ctx,String id,int rgssVersion,boolean pathCache,boolean compatibility,boolean wfcrypt,boolean assist){
        try{
            File f=sessionFile(ctx,id,"session.json");JSONObject s=readSession(f);
            if(s==null||s.optInt("pid",-1)!=android.os.Process.myPid())return;
            s.put("rgssVersion",rgssVersion).put("pathCache",pathCache).put("compatibility",compatibility)
                .put("wfcrypt",wfcrypt).put("assist",assist);
            writeSession(f,s);
        }catch(Exception ignored){}
    }
    private static String time(long ms){
        if(ms<=0)return "chưa ghi";
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT).format(new java.util.Date(ms));
    }
    private static String exitReason(int reason){
        switch(reason){
            case ApplicationExitInfo.REASON_EXIT_SELF:return "EXIT_SELF (tiến trình tự kết thúc)";
            case ApplicationExitInfo.REASON_SIGNALED:return "SIGNALED";
            case ApplicationExitInfo.REASON_LOW_MEMORY:return "LOW_MEMORY";
            case ApplicationExitInfo.REASON_CRASH:return "JAVA_CRASH";
            case ApplicationExitInfo.REASON_CRASH_NATIVE:return "NATIVE_CRASH";
            case ApplicationExitInfo.REASON_ANR:return "ANR";
            case ApplicationExitInfo.REASON_PACKAGE_UPDATED:return "PACKAGE_UPDATED";
            default:return "Android reason="+reason;
        }
    }
    private static void describe(Context ctx,JSONObject session,StringBuilder out)throws Exception{
        if(session==null)return;
        int pid=session.optInt("pid",-1);long started=session.optLong("started",0);
        out.append("Phiên chơi: ").append(time(started)).append(" (PID ").append(pid).append(")\n");
        out.append("Yuri ").append(session.optString("appVersion","?")).append(" · Android API ").append(session.optInt("androidSdk",0)).append(" · ").append(session.optString("model","?")).append('\n');
        if(session.has("rgssVersion"))out.append("RGSS ").append(session.optInt("rgssVersion")).append(" · pathCache=").append(session.optBoolean("pathCache")).append(" · compatibility=").append(session.optBoolean("compatibility")).append(" · wfcrypt=").append(session.optBoolean("wfcrypt")).append(" · assist=").append(session.optBoolean("assist")).append('\n');
        if(session.has("userQuit"))out.append("Người dùng yêu cầu thoát: ").append(time(session.optLong("userQuit"))).append('\n');
        if(session.has("nativeReturned"))out.append("Engine kết thúc: ").append(time(session.optLong("nativeReturned"))).append(" · status=").append(session.optInt("nativeReturnedStatus")).append('\n');
        if(session.has("activityDestroyed"))out.append("Activity bị đóng: ").append(time(session.optLong("activityDestroyed"))).append(" · configuration=").append(session.optInt("activityDestroyedStatus")==1).append('\n');
        if(Build.VERSION.SDK_INT>=30&&pid>0){
            try{
                ActivityManager mgr=(ActivityManager)ctx.getSystemService(Context.ACTIVITY_SERVICE);boolean found=false;
                if(mgr!=null)for(ApplicationExitInfo record:mgr.getHistoricalProcessExitReasons(ctx.getPackageName(),pid,8)){
                    if(record.getPid()!=pid||record.getTimestamp()<started||!(ctx.getPackageName()+":rgss").equals(record.getProcessName()))continue;
                    out.append("Android: ").append(exitReason(record.getReason())).append(" · status=").append(record.getStatus()).append(" · ").append(time(record.getTimestamp())).append(" · RSS KB=").append(record.getRss()).append('\n');found=true;break;
                }
                if(!found)out.append("Android chưa có lý do thoát cho phiên này.\n");
            }catch(Exception ignored){out.append("Không đọc được lý do thoát từ Android.\n");}
        }
        out.append('\n');
    }
    static String report(Context ctx,String id)throws Exception{
        if(!validId(id))return "";
        StringBuilder out=new StringBuilder();
        JSONObject session=readSession(sessionFile(ctx,id,"session.json")),previous=readSession(sessionFile(ctx,id,"previous.json"));
        describe(ctx,session,out);if(previous!=null){out.append("Phiên trước đó: \n");describe(ctx,previous,out);}
        // Boot checkpoint is global to the single RGSS process. Include it
        // only if the exact game marker and session match, never another game.
        try {
            File runtime=AppPaths.runtime(ctx);
            File marker=new File(runtime,"rgss_error_game"),boot=new File(runtime,"rgss-boot.log");
            if(session!=null&&marker.isFile()&&marker.length()<=129
              && id.equals(new String(java.nio.file.Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).trim())
              && boot.isFile()&&boot.lastModified()+1000>=session.optLong("started")&&boot.length()<=LIMIT*4L){
                byte[] lines=java.nio.file.Files.readAllBytes(boot.toPath());
                out.append("Checkpoint khởi động RGSS:\n").append(new String(lines,Math.max(0,lines.length-LIMIT),Math.min(lines.length,LIMIT),StandardCharsets.UTF_8)).append("\n");
            }
        }catch(Exception ignored){}
        byte[] script=read(ctx,id);
        if(script.length>0)out.append("Lỗi script đã lưu: \n").append(new String(script,StandardCharsets.UTF_8));
        else if(out.length()>0)out.append("Không có lỗi script được ghi. Lý do thoát trên không nhất thiết là nguyên nhân gốc.\n");
        return out.toString();
    }
    public static File fileFor(Context ctx,String gameId){
        if(!validId(gameId))return null;
        File dir=new File(AppPaths.runtime(ctx),"rgss-errors");
        File result=new File(dir,gameId+".txt");
        try{
            if(!dir.getCanonicalFile().equals(dir.getAbsoluteFile())||!result.getCanonicalFile().equals(result.getAbsoluteFile()))return null;
            return result;
        }catch(Exception e){return null;}
    }
    static byte[] read(Context ctx,String gameId)throws Exception{
        File f=fileFor(ctx,gameId);
        if(f==null||!f.isFile())return new byte[0];
        try(FileInputStream input=new FileInputStream(f);java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int n;
            while(out.size()<LIMIT&&(n=input.read(buffer,0,Math.min(buffer.length,LIMIT-out.size())))>0)out.write(buffer,0,n);
            return out.toByteArray();
        }
    }
    public static void append(Context ctx,String gameId,OutputStream out) {
        try{
            String current=report(ctx,gameId);
            if(!current.isEmpty()){out.write("\n--------- Nhật ký phiên RGSS và lỗi đã lưu\n".getBytes(StandardCharsets.UTF_8));out.write(current.getBytes(StandardCharsets.UTF_8));out.write('\n');}
        }catch(Exception ignored){}
    }
    public static void show(Activity a,String gameId){
        try{
            String body=report(a,gameId);
            if(body.isEmpty()){
                new AlertDialog.Builder(a).setTitle("Nhật ký lỗi lần trước")
                    .setMessage("Chưa có phiên chơi được ghi trên phiên bản này. Hãy mở game một lần; sau khi thoát, xem lại ở đây mà không cần mở game.")
                    .setPositiveButton("Đóng",null).show();return;
            }
            new AlertDialog.Builder(a).setTitle("Nhật ký lỗi lần trước")
                .setMessage(body).setNegativeButton("Đóng",null)
                .setPositiveButton("Chia sẻ",(d,w)->{
                    try{
                        File f=sessionFile(a,gameId,"report.txt");if(f==null)return;
                        try(FileOutputStream out=new FileOutputStream(f)){out.write(body.getBytes(StandardCharsets.UTF_8));}
                        Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_STREAM,FilesProvider.uriFor(a,f))
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        a.startActivity(Intent.createChooser(share,"Chia sẻ nhật ký lỗi"));
                    }catch(Exception e){Toast.makeText(a,"Không mở được chia sẻ",Toast.LENGTH_SHORT).show();}
                }).show();
        }catch(Exception e){Toast.makeText(a,"Không đọc được nhật ký lỗi",Toast.LENGTH_SHORT).show();}
    }
}
