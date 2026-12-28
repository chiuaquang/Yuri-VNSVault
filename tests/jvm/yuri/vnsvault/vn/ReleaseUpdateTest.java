package yuri.vnsvault.vn;
import org.json.*;
public class ReleaseUpdateTest {
 static void check(boolean cond,String desc){if(!cond)throw new AssertionError(desc);System.out.println("PASS "+desc);}
 static JSONObject fixture(String tag)throws Exception{
  String n="Yuri-VNSVault-"+tag+"-arm64.apk",url=ReleaseUpdate.REPO+"/releases/download/"+tag+"/"+n;
  return new JSONObject().put("tag_name",tag).put("draft",false).put("prerelease",false).put("body","## Sửa lỗi\n- Giảm lag").put("assets",new JSONArray().put(new JSONObject().put("state","uploaded").put("name",n).put("size",50000000).put("browser_download_url",url)));
 }
 static boolean rejected(JSONObject obj){try{ReleaseUpdate.parse(obj.toString());return false;}catch(Exception expected){return true;}}
 public static void main(String[] args)throws Exception{
  check(ReleaseUpdate.newer("0.2.49","v0.2.50"),"VersionName comparison independent of versionCode");
  check(ReleaseUpdate.newer("0.2.99","0.2.100")&&!ReleaseUpdate.newer("0.2.100","0.2.99"),"Numeric comparison across digit widths");
  check(!ReleaseUpdate.newer("0.2.49","v0.2.49"),"Same release does not trigger a notification");
  check(!ReleaseUpdate.newer("0.2.49","0.2.50-beta")&&!ReleaseUpdate.newer("0.2.49","bogus"),"Invalid/pre-release tags never trigger");
  JSONObject obj=fixture("v0.2.50");ReleaseUpdate.Info info=ReleaseUpdate.parse(obj.toString());
  check(info.tag.equals("v0.2.50")&&info.notes.contains("Giảm lag")&&info.page.endsWith("/releases/tag/v0.2.50")&&info.apk.endsWith("Yuri-VNSVault-v0.2.50-arm64.apk")&&info.bytes==50000000,"Notice uses real version, release notes, size and exact official URL");
  check(rejected(fixture("v0.2.50").put("draft",true))&&rejected(fixture("v0.2.50").put("prerelease",true)),"Draft and prerelease unavailable");
  check(rejected(fixture("v0.2.50").put("assets",new JSONArray())),"No update notification without uploaded main APK");
  JSONObject spoof=fixture("v0.2.50");spoof.getJSONArray("assets").getJSONObject(0).put("browser_download_url","https://evil.example/Yuri-VNSVault-v0.2.50-arm64.apk");
  check(rejected(spoof),"Reject unverified download URL; no arbitrary APK");
  JSONObject pending=fixture("v0.2.50");pending.getJSONArray("assets").getJSONObject(0).put("state","new");
  check(rejected(pending),"Do not announce incomplete upload");
  check(ReleaseUpdate.snoozed("0.2.50","0.2.50",2000,1000)&&!ReleaseUpdate.snoozed("0.2.51","0.2.50",2000,1000),"Dismissed notice respects version-specific snooze");
  check(!ReleaseUpdate.snoozed("0.2.50","0.2.50",1000+ReleaseUpdate.SNOOZE_INTERVAL,1000),"Reminder allowed after snooze expires");
  check(!ReleaseUpdate.due(2000,1000,ReleaseUpdate.SUCCESS_INTERVAL)&&ReleaseUpdate.due(2000,3000,ReleaseUpdate.SUCCESS_INTERVAL),"Periodic backoff and clock rollback");
  check(ReleaseUpdate.due(1000+ReleaseUpdate.RETRY_INTERVAL,1000,ReleaseUpdate.RETRY_INTERVAL),"Offline/network failure can retry later");
  check(ReleaseUpdate.SUCCESS_INTERVAL==600000L&&ReleaseUpdate.RETRY_INTERVAL==120000L,"Active-app checks every 10 minutes and retry after 2 minutes");
  check(ReleaseUpdate.foregroundInterval(true,true)==60000L&&ReleaseUpdate.foregroundInterval(false,true)==600000L,"Open/resume refreshes promptly; focus changes do not send repeated requests");
  check(ReleaseUpdate.due(100000L,0,ReleaseUpdate.foregroundInterval(true,false)),"Cold launch can start immediately");
  check(!ReleaseUpdate.due(100002,100000,ReleaseUpdate.foregroundInterval(true,true)),"No repeated GitHub requests every two seconds");
  long now=1_000_000_000L,backoff=ReleaseUpdate.rateLimitUntil(now,"7200",null);
  check(backoff==now+7200000L&&ReleaseUpdate.blocked(now,backoff)&&!ReleaseUpdate.blocked(backoff,backoff),"HTTP rate-limit delay honored until expiration");
  check(ReleaseUpdate.rateLimitUntil(now,"bad",null)==now+3600000L,"Malformed HTTP retry header uses safe one-hour cooldown");

  if(args.length>0){ReleaseUpdate.Info actual=ReleaseUpdate.parse(java.nio.file.Files.readString(java.nio.file.Paths.get(args[0])));check(actual.tag.equals("v"+actual.version),"Current public release metadata parses");}
 }
}
