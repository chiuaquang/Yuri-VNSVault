package yuri.vnsvault.renpy;
import org.json.*;
/** Tests mailbox session identity and command acknowledgement without an Android device. */
public final class NativeTrainerBridgeTest {
 private static int count;
 private static void ok(boolean v,String s){if(!v)throw new AssertionError(s);count++;System.out.println("PASS "+s);}
 private static JSONObject snapshot(String session,String ack,long epoch)throws Exception{
  return new JSONObject().put("ready",true).put("session",session).put("epoch",epoch).put("ack",ack).put("variables",new JSONArray());
 }
 public static void main(String[] args)throws Exception{
  NativeTrainerBridge.configure(true);long e=NativeTrainerBridge.epoch();
  ok(!NativeTrainerBridge.snapshotRequested(),"Idle trainer has no scan demand");NativeTrainerBridge.requestSnapshot();ok(NativeTrainerBridge.snapshotRequested(),"Open trainer requests snapshot");
  JSONObject initial=snapshot("game-1","",e);NativeTrainerBridge.publish(initial.toString());
  ok(NativeTrainerBridge.snapshot().getString("session").equals("game-1"),"Trainer publishes game snapshot");
  NativeTrainerBridge.publish(snapshot("stale","",e-1).toString());
  ok(NativeTrainerBridge.snapshot().getString("session").equals("game-1"),"Trainer rejects old epoch");
  String id=NativeTrainerBridge.submit("set","[\"store\",\"gold\"]",99,initial);
  JSONObject c=new JSONObject(NativeTrainerBridge.takeCommand());
  ok(c.getString("id").equals(id)&&c.getInt("value")==99&&NativeTrainerBridge.takeCommand().isEmpty(),"Trainer single-use command");
  boolean pending=false;try{NativeTrainerBridge.submit("lock","gold",20,initial);}catch(IllegalStateException expected){pending=true;}
  ok(pending,"Trainer blocks overwriting pending command");
  NativeTrainerBridge.publish(snapshot("game-1",id,e).toString());
  ok(!NativeTrainerBridge.submit("reset","",null,initial).isEmpty(),"Trainer allows next command after ACK");
  NativeTrainerBridge.publish(snapshot("game-2","",e).toString());
  boolean stale=false;try{NativeTrainerBridge.submit("reset","",null,initial);}catch(IllegalStateException expected){stale=true;}
  ok(stale,"Trainer rejects stale displayed session");
  NativeTrainerBridge.setEnabled(false);
  ok(!NativeTrainerBridge.isEnabled()&&!NativeTrainerBridge.snapshotRequested()&&NativeTrainerBridge.takeCommand().isEmpty()&&NativeTrainerBridge.epoch()!=e,"Trainer disabled clears pending command");
  System.out.println("TOTAL NATIVE TRAINER BRIDGE PASS: "+count);
 }
}
