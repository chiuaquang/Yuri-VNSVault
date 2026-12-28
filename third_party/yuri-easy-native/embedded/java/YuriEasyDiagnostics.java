package org.easyrpg.player.player;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** Sends fixed diagnostic events only; no engine text/log/save or raw error. */
final class YuriEasyDiagnostics {
    private static final Uri BRIDGE=Uri.parse("content://yuri.vnsvault.easyrpg.bridge");
    private YuriEasyDiagnostics(){}
    static void note(Context c,String id,String token,String event,int status){
        if(id==null||token==null)return;
        try{
            if("launcher-created".equals(event)&&android.os.Build.VERSION.SDK_INT>=30){
                try{android.app.ActivityManager am=c.getSystemService(android.app.ActivityManager.class);if(am!=null){am.setProcessStateSummary(("YURI-EASY:"+java.util.UUID.fromString(token)).getBytes(java.nio.charset.StandardCharsets.UTF_8));status=1;}}catch(Exception ignored){}
            }
            Bundle extras=new Bundle();extras.putString("token",token);extras.putString("event",event);extras.putInt("status",status);
            c.getContentResolver().call(BRIDGE,"diagnostic",id,extras);
        }catch(Exception ignored){/* Diagnostics must not prevent gameplay. */}
    }
    static void note(Activity activity,String event,int status){
        Intent i=activity.getIntent();if(i==null)return;
        note(activity,i.getStringExtra("YURI_GAME_ID"),i.getStringExtra("YURI_TOKEN"),event,status);
    }
}
