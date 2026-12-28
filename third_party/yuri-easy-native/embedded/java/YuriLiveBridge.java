package org.easyrpg.player.player;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

/** Called from SDL's native game thread. All IPC/model work runs elsewhere. */
public final class YuriLiveBridge {
    private static final Uri BROKER=Uri.parse("content://yuri.vnsvault.easyrpg.bridge");
    private static final int MAX_ROWS=200000,MAX_PENDING=24,WAIT_MS=1800;
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final ExecutorService loader=Executors.newSingleThreadExecutor();
    private static final LinkedHashMap<String,String> saved=new LinkedHashMap<>(16,.75f,true);
    private static final HashSet<String> targets=new HashSet<>();
    private static final LinkedHashMap<String,Long> pending=new LinkedHashMap<>();
    private static final LinkedHashMap<String,Long> rejected=new LinkedHashMap<>();
    private static Context context;
    private static String id="",source="",target="",token="";
    private static boolean enabled,loading,scheduled,wrap,display=true;
    private static long generation,configRevision,fontRevision,loadingDeadline;
    private static String pendingFont="",fontStatus="Chưa đổi font";
    private static int pendingFontSize=12;
    private static boolean fontHookSeen,notifyFont;
    private YuriLiveBridge() {}

    public static synchronized void start(Context c,String gameId,String from,String to,String session,boolean live) {
        start(c,gameId,from,to,session,live,false);
    }
    public static synchronized void start(Context c,String gameId,String from,String to,String session,boolean live,boolean wordWrap) {
        start(c,gameId,from,to,session,live,wordWrap,true,0);
    }
    public static void start(Context c,String gameId,String from,String to,String session,boolean live,boolean wordWrap,boolean useSaved,long revision) {
        long gen;
        synchronized(YuriLiveBridge.class){
        wrap=wordWrap;display=useSaved;configRevision=revision;
        generation++;context=c.getApplicationContext();id=gameId;source=from;target=to;token=session;
        enabled=live&&useSaved;loading=useSaved;scheduled=false;saved.clear();targets.clear();pending.clear();rejected.clear();
        pendingFont="";fontStatus="Chưa đổi font";fontHookSeen=false;
        gen=generation;
        }
        // Only called from the preparation worker, before the player starts.
        if(useSaved)load(gen,c,gameId,from,to,session);
    }
    /** Same game/pair only: preserve ready cache and reject callbacks from previous provider generation. */
    public static synchronized void reconfigure(Context c,String game,String from,String to,String session,long revision,boolean live,boolean wordWrap,boolean useSaved) {
        if(!game.equals(id)||!session.equals(token)||context==null)return; // closed Activity cannot resurrect a session
        if(!from.equals(source)||!to.equals(target)){saved.clear();targets.clear();source=from;target=to;}
        boolean reload=useSaved;generation++;configRevision=revision;
        enabled=live&&useSaved;wrap=wordWrap;display=useSaved;loading=reload;loadingDeadline=android.os.SystemClock.elapsedRealtime()+WAIT_MS;scheduled=false;pending.clear();rejected.clear();
        if(!useSaved){saved.clear();targets.clear();return;}
        long gen=generation;if(reload)loader.execute(()->load(gen,c,game,from,to,session));
    }
    public static synchronized void requestFont(String path,int size){requestFont(path,size,false);}
    public static synchronized void requestFont(String path,int size,boolean notify){
        if(path==null||path.isEmpty()||path.indexOf('\n')>=0||size<10||size>14)return;
        pendingFont=path;pendingFontSize=size;fontRevision++;notifyFont=notify;fontStatus="Đang chờ câu thoại tiếp theo";
    }
    /** JNI polls this only on the SDL game thread at safe dialogue/page boundaries. */
    public static synchronized String fontRequest(){
        fontHookSeen=true;return pendingFont.isEmpty()?null:fontRevision+"\n"+pendingFontSize+"\n"+pendingFont;
    }
    public static synchronized void fontApplied(long revision,boolean ok){
        if(revision!=fontRevision)return;pendingFont="";fontStatus=ok?"Đã nạp font cho thoại tiếp theo":"Không nạp được font, giữ font trước đó";
        if(notifyFont&&context!=null){Context c=context;String status=fontStatus;new android.os.Handler(android.os.Looper.getMainLooper()).post(()->android.widget.Toast.makeText(c,status,android.widget.Toast.LENGTH_SHORT).show());}notifyFont=false;
    }
    public static synchronized String fontStatus(){return fontStatus;}
    public static synchronized boolean currentSession(String game,String session){return context!=null&&game.equals(id)&&session.equals(token);}
    public static synchronized boolean fontHookSeen(){return fontHookSeen;}
    public static synchronized void stop() {
        generation++;enabled=false;display=false;wrap=false;loading=false;pendingFont="";fontHookSeen=false;scheduled=false;pending.clear();rejected.clear();saved.clear();targets.clear();context=null;id="";token="";
    }
    public static synchronized boolean wordWrap(){return wrap&&display;}
    private static void load(long gen,Context c,String game,String from,String to,String session) {
        LinkedHashMap<String,String> result=new LinkedHashMap<>();
        Uri uri=BROKER.buildUpon().appendPath("dictionary").appendPath(game).appendPath(session).appendPath(from).appendPath(to).build();
        try(InputStream in=c.getContentResolver().openInputStream(uri);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            if(in!=null){byte[] buffer=new byte[65536];int n,total=0;while((n=in.read(buffer))!=-1){total+=n;if(total>32*1024*1024)throw new java.io.IOException("Dictionary too large");bytes.write(buffer,0,n);}
            JSONObject data=new JSONObject(bytes.toString("UTF-8"));Iterator<String> it=data.keys();while(it.hasNext()&&result.size()<MAX_ROWS){String k=it.next(),v=data.optString(k,"");if(!v.isEmpty())result.put(k,v);}}
        }catch(Exception ignored){}
        synchronized(YuriLiveBridge.class){if(gen!=generation)return;result.forEach(YuriLiveBridge::remember);pending.keySet().removeAll(result.keySet());loading=false;schedule();}
    }
    private static void remember(String key,String value) {
        saved.put(key,value);targets.add(value);
        if(saved.size()>MAX_ROWS){saved.remove(saved.keySet().iterator().next());targets.clear();targets.addAll(saved.values());}
    }
    /** JNI protocol: null=defer event once (no game thread blocking), empty=source, UTF-8 bytes=translated. */
    public static synchronized byte[] lookup(byte[] utf8) {
        if(!display||context==null||utf8==null||utf8.length==0||utf8.length>16384)return new byte[0];
        String line=new String(utf8,StandardCharsets.UTF_8);
        String tr=saved.get(line);if(tr!=null)return tr.getBytes(StandardCharsets.UTF_8);
        if(targets.contains(line)||line.trim().isEmpty())return new byte[0];
        if(loading&&android.os.SystemClock.elapsedRealtime()<loadingDeadline)return null; // bounded in-game pair reload
        if(!enabled)return new byte[0];
        long now=android.os.SystemClock.elapsedRealtime();
        Long until=rejected.get(line);if(until!=null&&until>now)return new byte[0];
        Long start=pending.get(line);
        if(start!=null){if(now-start<WAIT_MS)return null;pending.remove(line);reject(line,now+30000);return new byte[0];}
        if(pending.size()>=MAX_PENDING)return new byte[0];
        pending.put(line,now);schedule();return null;
    }
    private static void reject(String line,long until){
        rejected.put(line,until);while(rejected.size()>512)rejected.remove(rejected.keySet().iterator().next());
    }
    private static synchronized void schedule(){
        if(scheduled||loading||!enabled||pending.isEmpty()||context==null)return;
        scheduled=true;final long gen=generation,revision=configRevision;final Context c=context;final String game=id,from=source,to=target,session=token;
        worker.execute(()->pump(gen,c,game,from,to,session,revision));
    }
    private static void pump(long gen,Context c,String game,String from,String to,String session,long revision){
        ArrayList<String> lines;
        synchronized(YuriLiveBridge.class){if(gen!=generation)return;lines=new ArrayList<>(pending.keySet());if(lines.size()>12)lines=new ArrayList<>(lines.subList(0,12));}
        Bundle args=new Bundle();args.putString("source",from);args.putString("target",to);args.putString("token",session);args.putLong("revision",revision);args.putStringArrayList("texts",lines);
        Bundle response=null;try{response=c.getContentResolver().call(BROKER,"translate",game,args);}catch(Exception ignored){}
        synchronized(YuriLiveBridge.class){
            if(gen!=generation)return;scheduled=false;
            long now=android.os.SystemClock.elapsedRealtime();
            if(response!=null){
                String json=response.getString("translations","{}");
                try{JSONObject values=new JSONObject(json);for(String line:lines){String v=values.optString(line,"");if(!v.isEmpty())remember(line,v);}}catch(Exception ignored){}
                if(!response.getBoolean("enabled",false))enabled=false;
            }
            for(String line:lines){pending.remove(line);if(!saved.containsKey(line))reject(line,now+1000);}
            schedule();
        }
    }
}
