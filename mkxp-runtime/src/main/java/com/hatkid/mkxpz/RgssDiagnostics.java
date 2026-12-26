package com.hatkid.mkxpz;

import android.app.Activity;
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
            byte[] current=read(ctx,gameId);
            if(current.length>0){out.write("\n--------- Lỗi RGSS đã lưu trước khi thoát\n".getBytes(StandardCharsets.UTF_8));out.write(current);out.write('\n');}
        }catch(Exception ignored){}
    }
    public static void show(Activity a,String gameId){
        try{
            byte[] content=read(a,gameId);
            if(content.length==0){
                new AlertDialog.Builder(a).setTitle("Nhật ký lỗi lần trước")
                    .setMessage("Chưa có lỗi script được lưu cho game này. Nếu game tự thoát, mở lại màn hình này sau lần lỗi tiếp theo. Không cần mở game để xem nhật ký đã lưu.")
                    .setPositiveButton("Đóng",null).show();return;
            }
            String body=new String(content,StandardCharsets.UTF_8);
            new AlertDialog.Builder(a).setTitle("Nhật ký lỗi lần trước")
                .setMessage(body).setNegativeButton("Đóng",null)
                .setPositiveButton("Chia sẻ",(d,w)->{
                    File f=fileFor(a,gameId);if(f==null||!f.isFile())return;
                    Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM,FilesProvider.uriFor(a,f))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try{a.startActivity(Intent.createChooser(share,"Chia sẻ nhật ký lỗi"));}
                    catch(Exception e){Toast.makeText(a,"Không mở được chia sẻ",Toast.LENGTH_SHORT).show();}
                }).show();
        }catch(Exception e){Toast.makeText(a,"Không đọc được nhật ký lỗi",Toast.LENGTH_SHORT).show();}
    }
}
