package yuri.vnsvault.renpy;

import org.json.*;
import java.util.UUID;

/** In-process, bounded mailbox. Game thread alone reads and changes actual Python store values. */
public final class NativeTrainerBridge {
 private static volatile boolean enabled=false;
 private static volatile long epoch=0, stamp=0;
 private static volatile String state="", command="";
 private static String outstanding="";
 private static long deadline=0;
 private static volatile long snapshotDemandUntil=0;
 public static synchronized void configure(boolean value){setEnabled(value);}
 public static synchronized void setEnabled(boolean value){enabled=value;epoch++;state="";command="";stamp=0;outstanding="";deadline=0;snapshotDemandUntil=0;}
 public static boolean isEnabled(){return enabled;}
 public static long epoch(){return epoch;}
 // Only scan the game store when a visible panel/pending command consumes it.
 static void requestSnapshot(){snapshotDemandUntil=System.currentTimeMillis()+2500;}
 public static boolean snapshotRequested(){return enabled&&System.currentTimeMillis()<=snapshotDemandUntil;}
 public static synchronized String takeCommand(){if(!enabled)return "";if(System.currentTimeMillis()>deadline){command="";return "";}String c=command;command="";return c;}
 public static synchronized void publish(String snapshot){
  if(!enabled||snapshot==null||snapshot.length()>2*1024*1024)return;
  try{
   JSONObject j=new JSONObject(snapshot);
   if(j.optLong("epoch",-1)!=epoch)return;
   state=snapshot;stamp=System.currentTimeMillis();
   if(!outstanding.isEmpty()&&outstanding.equals(j.optString("ack"))){outstanding="";deadline=0;}
  }catch(JSONException ignored){}
 }
 static JSONObject snapshot()throws Exception{
  requestSnapshot();
  if(!enabled)throw new IllegalStateException("Trainer đang tắt");
  if(state.isEmpty()||System.currentTimeMillis()-stamp>10000)throw new IllegalStateException("Vào game để cập nhật danh sách biến");
  return new JSONObject(state);
 }
 static synchronized String submit(String action,String key,Object value,JSONObject displayed)throws Exception{
  JSONObject fresh=snapshot();
  if(!fresh.optBoolean("ready"))throw new IllegalStateException("Hãy vào màn chơi hoặc tải save");
  if(!fresh.optString("session").equals(displayed.optString("session")))throw new IllegalStateException("Game vừa đổi phiên, hãy làm mới Trainer");
  if(!("set".equals(action)||"lock".equals(action)||"unlock".equals(action)||"reset".equals(action)))throw new IllegalArgumentException("Thao tác không hợp lệ");
  long now=System.currentTimeMillis();
  if(!outstanding.isEmpty()&&now<=deadline)throw new IllegalStateException("Đang chờ lệnh trước");
  requestSnapshot();
  String id=UUID.randomUUID().toString();
  deadline=now+15000;outstanding=id;
  command=new JSONObject().put("epoch",epoch).put("session",fresh.getString("session")).put("id",id).put("expires",deadline).put("action",action).put("key",key).put("value",value==null?JSONObject.NULL:value).toString();
  return id;
 }
 private NativeTrainerBridge(){}
}
