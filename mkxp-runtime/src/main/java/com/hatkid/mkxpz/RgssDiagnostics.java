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
import java.io.InputStream;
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
    /** Android may present /data/user/0 as an alias to /data/data.
     * Resolve the trusted app-private root first. Reject symlinks on
     * children, not legitimate aliases above the app's private root.
     */
    static File diagnosticChild(Context ctx,String name,boolean createDir) {
        if(name==null||!name.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,159}"))return null;
        try{
            File root=ctx.getFilesDir().getCanonicalFile();
            File runtime=new File(ctx.getFilesDir(),"runtime");
            if(!runtime.getCanonicalFile().equals(new File(root,"runtime"))||java.nio.file.Files.isSymbolicLink(runtime.toPath()))return null;
            File dir=new File(runtime,"rgss-errors");
            if(java.nio.file.Files.isSymbolicLink(dir.toPath())||!dir.getCanonicalFile().equals(new File(root,"runtime/rgss-errors")))return null;
            if(createDir&&!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())return null;
            File result=new File(dir,name);
            if(java.nio.file.Files.isSymbolicLink(result.toPath())||!result.getCanonicalFile().equals(new File(dir.getCanonicalFile(),name)))return null;
            // AtomicFile uses an adjacent .new/.bak, which must not be links.
            for(String tail:new String[]{".new",".bak"})if(java.nio.file.Files.isSymbolicLink(new File(dir,name+tail).toPath()))return null;
            return result;
        }catch(Exception e){return null;}
    }
    static File sessionFile(Context ctx,String gameId,String suffix){
        if(!validId(gameId)||!java.util.Arrays.asList("session.json","previous.json","report.txt").contains(suffix))return null;
        return diagnosticChild(ctx,gameId+"."+suffix,true);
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
    /** Inspect the previous session before markGame rotates it. No reboot loop:
     * only select safer flags on the next explicit game launch. */
    static int startupRecovery(Context ctx,String id){
        if(Build.VERSION.SDK_INT<30||!validId(id))return RgssStartupRecovery.NORMAL;
        JSONObject old=readSession(sessionFile(ctx,id,"session.json"));
        if(old==null)return RgssStartupRecovery.NORMAL;
        int previous=old.optInt("recoveryMode",0);
        try{
            File rt=AppPaths.runtime(ctx), marker=new File(rt,"rgss_error_game"),boot=new File(rt,"rgss-boot.log");
            if(!marker.isFile()||marker.length()>129||!id.equals(new String(java.nio.file.Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).trim()))return previous;
            // If the boot log is unavailable, do not infer that Ruby failed.
            if(!boot.isFile()||boot.length()>LIMIT*4L||boot.lastModified()+1000<old.optLong("started"))return previous;
            String trace=new String(java.nio.file.Files.readAllBytes(boot.toPath()),StandardCharsets.UTF_8);
            boolean reached=trace.contains("Ruby preload reached")||trace.contains("Yuri assistance installed");
            ActivityManager mgr=(ActivityManager)ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if(mgr==null)return previous;
            int pid=old.optInt("pid",-1);
            if(pid<=0)return previous;
            for(ApplicationExitInfo record:mgr.getHistoricalProcessExitReasons(ctx.getPackageName(),pid,8)){
                if(record.getPid()!=pid||!(ctx.getPackageName()+":rgss").equals(record.getProcessName())||record.getTimestamp()<old.optLong("started"))continue;
                boolean early=RgssStartupRecovery.earlyNative(old.optLong("started"),record.getTimestamp(),reached,
                    record.getReason()==ApplicationExitInfo.REASON_CRASH_NATIVE ||
                    (record.getReason()==ApplicationExitInfo.REASON_EXIT_SELF && record.getStatus()!=0 && !old.has("nativeReturned")),old.has("userQuit"));
                return RgssStartupRecovery.choose(previous,old.optBoolean("pathCache",true),early,
                    old.has("userQuit"),old.optBoolean("compatibility"));
            }
        }catch(Exception ignored){}
        return previous;
    }
    static synchronized void recoveryConfig(Context ctx,String id,int mode){
        try{File f=sessionFile(ctx,id,"session.json");JSONObject s=readSession(f);
            if(s!=null&&s.optInt("pid",-1)==android.os.Process.myPid()){s.put("recoveryMode",mode);writeSession(f,s);}
        }catch(Exception ignored){}
    }
    static synchronized void checkpoint(Context ctx,String id,String stage){
        if(!validId(id)||stage==null||!stage.matches("[A-Za-z0-9 ._:-]{1,120}"))return;
        try{
            File rt=AppPaths.runtime(ctx), marker=new File(rt,"rgss_error_game"),boot=new File(rt,"rgss-boot.log");
            if(!marker.isFile()||marker.length()>129||!id.equals(new String(java.nio.file.Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).trim()))return;
            if(boot.length()>LIMIT||java.nio.file.Files.isSymbolicLink(boot.toPath()))return;
            try(FileOutputStream out=new FileOutputStream(boot,true)){out.write((stage+"\n").getBytes(StandardCharsets.UTF_8));}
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
        if(session.optInt("recoveryMode",0)>0)out.append("Tự khôi phục khởi chạy: chế độ ").append(session.optInt("recoveryMode")).append('\n');
        if(session.has("userQuit"))out.append("Người dùng yêu cầu thoát: ").append(time(session.optLong("userQuit"))).append('\n');
        if(session.has("nativeReturned"))out.append("Engine kết thúc: ").append(time(session.optLong("nativeReturned"))).append(" · status=").append(session.optInt("nativeReturnedStatus")).append('\n');
        if(session.has("activityDestroyed"))out.append("Activity bị đóng: ").append(time(session.optLong("activityDestroyed"))).append(" · configuration=").append(session.optInt("activityDestroyedStatus")==1).append('\n');
        if(Build.VERSION.SDK_INT>=30&&pid>0){
            try{
                ActivityManager mgr=(ActivityManager)ctx.getSystemService(Context.ACTIVITY_SERVICE);boolean found=false;
                if(mgr!=null)for(ApplicationExitInfo record:mgr.getHistoricalProcessExitReasons(ctx.getPackageName(),pid,8)){
                    if(record.getPid()!=pid||record.getTimestamp()<started||!(ctx.getPackageName()+":rgss").equals(record.getProcessName()))continue;
                    out.append("Android: ").append(exitReason(record.getReason())).append(" · status=").append(record.getStatus()).append(" · ").append(time(record.getTimestamp())).append(" · RSS KB=").append(record.getRss()).append('\n');
                    if(Build.VERSION.SDK_INT>=31&&record.getReason()==ApplicationExitInfo.REASON_CRASH_NATIVE){
                        try(InputStream stream=record.getTraceInputStream()){
                            String stack=NativeCrashTrace.read(stream,pid);
                            out.append(stack.isEmpty()?"Android không còn backtrace native cho phiên này.\n":stack);
                        }catch(Exception ignored){out.append("Không đọc được backtrace native.\n");}
                    }
                    found=true;break;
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
        // One RGSS process owns the marker and boot log. Older builds could
        // fail to write session JSON on Android's aliased private-data path.
        // Recover the existing boot trace without making up a session PID.
        try {
            File runtime=AppPaths.runtime(ctx);
            File marker=new File(runtime,"rgss_error_game"),boot=new File(runtime,"rgss-boot.log");
            if(marker.isFile()&&marker.length()<=129
              && id.equals(new String(java.nio.file.Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).trim())){
                if(session==null){
                    out.append("Khôi phục nhật ký cũ cho game này (không có PID phiên).\n");
                    if(Build.VERSION.SDK_INT>=30){
                        try{
                            ActivityManager mgr=(ActivityManager)ctx.getSystemService(Context.ACTIVITY_SERVICE);
                            long since=marker.lastModified();int count=0;
                            if(mgr!=null)for(ApplicationExitInfo record:mgr.getHistoricalProcessExitReasons(ctx.getPackageName(),0,16)){
                                if(!((ctx.getPackageName()+":rgss").equals(record.getProcessName()))||record.getTimestamp()<since)continue;
                                out.append("Android gần đây (chưa đối chiếu PID): ").append(exitReason(record.getReason())).append(" · PID=").append(record.getPid()).append(" · status=").append(record.getStatus()).append(" · ").append(time(record.getTimestamp())).append(" · RSS KB=").append(record.getRss()).append('\n');
                                if(++count>=6)break;
                            }
                        }catch(Exception ignored){}
                    }
                }
                if(boot.isFile()&&(session==null||boot.lastModified()+1000>=session.optLong("started"))&&boot.length()<=LIMIT*4L){
                    byte[] lines=java.nio.file.Files.readAllBytes(boot.toPath());
                    out.append("Checkpoint khởi động/chạy RGSS:\n").append(new String(lines,Math.max(0,lines.length-LIMIT),Math.min(lines.length,LIMIT),StandardCharsets.UTF_8)).append("\n");
                }
            }
        }catch(Exception ignored){}
        byte[] script=read(ctx,id);
        if(script.length>0)out.append("Lỗi script đã lưu: \n").append(new String(script,StandardCharsets.UTF_8));
        else if(out.length()>0)out.append("Không có lỗi script được ghi. Lý do thoát trên không nhất thiết là nguyên nhân gốc.\n");
        return out.toString();
    }
    public static File fileFor(Context ctx,String gameId){
        if(!validId(gameId))return null;
        return diagnosticChild(ctx,gameId+".txt",false);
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
    /** Read a bounded native log for an already ended RGSS process only.
     * Caller runs this off the UI thread just before explicit sharing.
     */
    private static String recentNativeLog(Context ctx,String id){
        if(Build.VERSION.SDK_INT<30)return "";
        try{
            JSONObject session=readSession(sessionFile(ctx,id,"session.json"));
            File marker=new File(AppPaths.runtime(ctx),"rgss_error_game");
            boolean exact=session!=null;
            if(!exact&&(!marker.isFile()||marker.length()>129||!id.equals(new String(java.nio.file.Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).trim())))return "";
            long started=exact?session.optLong("started"):marker.lastModified();
            int pid=exact?session.optInt("pid",-1):0;
            if(started<=0||pid<0)return "";
            ActivityManager manager=(ActivityManager)ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if(manager==null)return "";
            ApplicationExitInfo selected=null;
            for(ApplicationExitInfo record:manager.getHistoricalProcessExitReasons(ctx.getPackageName(),pid,16)){
                if(!(ctx.getPackageName()+":rgss").equals(record.getProcessName())||record.getTimestamp()<started||
                    (exact&&record.getPid()!=pid)||record.getReason()==ApplicationExitInfo.REASON_PACKAGE_UPDATED)continue;
                selected=record;break;
            }
            if(selected==null)return "";
            final long lower=started,upper=selected.getTimestamp()+2000L;
            Process proc=new ProcessBuilder("logcat","-d","-v","epoch","--pid="+selected.getPid(),"-t","250","mkxp:D","AndroidRuntime:E","libc:E","*:S").redirectErrorStream(true).start();
            java.util.concurrent.FutureTask<String> read=new java.util.concurrent.FutureTask<>(()->{
                StringBuilder body=new StringBuilder();
                try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(proc.getInputStream(),StandardCharsets.UTF_8))){
                    String line;
                    while((line=reader.readLine())!=null){
                        // Never include records from a recycled PID.
                        String trimmed=line.trim();int space=trimmed.indexOf(' ');
                        if(space<=0)continue;
                        try{long at=(long)(Double.parseDouble(trimmed.substring(0,space))*1000.0);
                            if(at>=lower&&at<=upper&&body.length()<LIMIT)body.append(line).append('\n');
                        }catch(NumberFormatException ignored){}
                    }
                }
                return body.toString();
            });
            Thread reader=new Thread(read,"yuri-rgss-native-log");reader.setDaemon(true);reader.start();
            try{
                String lines=read.get(3,java.util.concurrent.TimeUnit.SECONDS);
                if(lines.isEmpty())return "";
                return "\nLog native mkxp (PID "+selected.getPid()+(exact?", khớp phiên":", ứng viên từ marker cũ")+"):\n"+lines;
            }finally{proc.destroyForcibly();}
        }catch(Exception ignored){return "";}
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
                .setNeutralButton("Sao chép",(d,w)->{
                    android.content.ClipboardManager clip=(android.content.ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
                    if(clip!=null){clip.setPrimaryClip(android.content.ClipData.newPlainText("Yuri RGSS",body));Toast.makeText(a,"Đã sao chép nhật ký",Toast.LENGTH_SHORT).show();}
                })
                .setPositiveButton("Chia sẻ",(d,w)->{
                    new Thread(()->{
                        try{
                            File f=sessionFile(a,gameId,"report.txt");if(f==null)throw new java.io.IOException("Đường dẫn lưu nhật ký không hợp lệ");
                            String full=body+recentNativeLog(a,gameId);
                            try(FileOutputStream out=new FileOutputStream(f)){out.write(full.getBytes(StandardCharsets.UTF_8));}
                            Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain")
                                .putExtra(Intent.EXTRA_STREAM,FilesProvider.uriFor(a,f))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            a.runOnUiThread(()->{
                                try{a.startActivity(Intent.createChooser(share,"Chia sẻ nhật ký lỗi"));}
                                catch(Exception e){Toast.makeText(a,"Không mở được chia sẻ",Toast.LENGTH_SHORT).show();}
                            });
                        }catch(Exception e){a.runOnUiThread(()->Toast.makeText(a,"Không mở được chia sẻ",Toast.LENGTH_SHORT).show());}
                    },"yuri-rgss-report").start();
                }).show();
        }catch(Exception e){Toast.makeText(a,"Không đọc được nhật ký lỗi",Toast.LENGTH_SHORT).show();}
    }
}
