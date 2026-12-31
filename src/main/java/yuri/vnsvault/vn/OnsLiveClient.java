package yuri.vnsvault.vn;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import java.io.IOException;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.LiveChoices;

/** IPC used only by the ONS preparation/provider worker, never JNI/GL. */
final class OnsLiveClient {
 static final class Settings {
  final String source,target,choice;final boolean translation,requested,approved;
  Settings(Bundle b){
   source=b.getString("source","auto");target=b.getString("target","vi");choice=b.getString("choice","mlkit");
   translation=b.getBoolean("translation");requested=b.getBoolean("requested");approved=b.getBoolean("approved");
  }
 }
 static Bundle call(Context c,Game g,String method,Bundle b)throws IOException{
  Uri uri=Uri.parse("content://"+c.getPackageName()+".onsTranslation");
  Bundle out=c.getContentResolver().call(uri,method,g.id,b);
  if(out==null)throw new IOException("Không kết nối được phiên dịch NScripter");
  return out;
 }
 static Settings prepare(Context c,Game g)throws IOException{
  Bundle out=call(c,g,"prepare",null);
  if(!out.getBoolean("ok"))throw new IOException(out.getString("error","Không đọc được cấu hình NScripter"));
  return new Settings(out);
 }
 static OnsLiveTranslation.Backend open(Context c,Game g,Settings settings)throws Exception{
  Context app=c.getApplicationContext();String key=UUID.randomUUID().toString();
  Bundle args=new Bundle();args.putString("session",key);args.putString("source",settings.source);args.putString("target",settings.target);args.putString("choice",settings.choice);
  Bundle opened=call(app,g,"open",args);
  if(!opened.getBoolean("ok"))throw new IOException(opened.getString("error","Không mở được dịch trực tiếp NScripter"));
  return new OnsLiveTranslation.Backend(){
   volatile boolean enabled=true,busy;volatile String status="";
   Bundle base(){Bundle b=new Bundle();b.putString("session",key);return b;}
   public Map<String,String> translate(List<String> lines,java.util.function.BooleanSupplier changed)throws Exception{
    if(!enabled||changed.getAsBoolean())return Collections.emptyMap();
    Bundle request=base();request.putStringArrayList("lines",new ArrayList<>(lines));
    Bundle out=call(app,g,"translate",request);status=out.getString("error","");busy=out.getBoolean("busy");
    if(out.getBoolean("stop")||!out.getBoolean("ok"))enabled=false;
    JSONObject values=new JSONObject(out.getString("translations","{}"));
    Map<String,String> found=new LinkedHashMap<>();
    for(Iterator<String> it=values.keys();it.hasNext();){String k=it.next();Object value=values.opt(k);if(value instanceof String)found.put(k,(String)value);}
    return found;
   }
   public boolean enabled(){return enabled;}
   public String status(){return status;}
   public boolean busy(){return busy;}
   // The current row always leads, with small adjacent batches; avoid paid
   // prefetching an entire game and never wait for provider on render.
   public int ahead(){String kind=LiveChoices.provider(settings.choice);return kind.equals("mlkit")?4:LiveChoices.ai(kind)||kind.equals("index")?4:2;}
   public void close()throws IOException{enabled=false;call(app,g,"close",base());}
  };
 }
}
