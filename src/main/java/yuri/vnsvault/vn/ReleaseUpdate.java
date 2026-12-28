package yuri.vnsvault.vn;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Public release metadata only; no personal data, credentials or APK execution. */
final class ReleaseUpdate {
 static final String REPO="https://github.com/chiuaquang/Yuri-VNSVault";
 static final String ENDPOINT="https://api.github.com/repos/chiuaquang/Yuri-VNSVault/releases/latest";
 // Foreground: fresh launch/resume can recheck promptly, but repeated
 // focus changes must not flood the unauthenticated GitHub API.
 static final long SUCCESS_INTERVAL=10L*60*1000, RETRY_INTERVAL=2L*60*1000, OPEN_INTERVAL=60L*1000,
  RATE_LIMIT_INTERVAL=60L*60*1000, SNOOZE_INTERVAL=24L*60*60*1000, READY_RETRY_INTERVAL=2000L;
 static final class RateLimited extends IOException {
  final long until;
  RateLimited(long until){super("GitHub giới hạn truy cập");this.until=until;}
 }
 static final int MAX_RESPONSE=256*1024;
 static final class Info {
  final String version,tag,notes,page,apk,plugin;
  final long bytes;
  Info(String version,String tag,String notes,String page,String apk,String plugin,long bytes){this.version=version;this.tag=tag;this.notes=notes;this.page=page;this.apk=apk;this.plugin=plugin;this.bytes=bytes;}
 }
 static String version(String raw){
  if(raw==null)return null;
  if(raw.startsWith("v"))raw=raw.substring(1);
  // Only official numeric releases. Do not interpret arbitrary tags or prereleases.
  return raw.matches("(?:0|[1-9][0-9]{0,5})\\.(?:0|[1-9][0-9]{0,5})\\.(?:0|[1-9][0-9]{0,5})")?raw:null;
 }
 static boolean newer(String installed,String remote){
  String a=version(installed),b=version(remote);if(a==null||b==null)return false;
  String[] aa=a.split("\\."),bb=b.split("\\.");
  for(int i=0;i<3;i++){int x=Integer.parseInt(aa[i]),y=Integer.parseInt(bb[i]);if(x!=y)return y>x;}
  return false;
 }
 static boolean due(long now,long prior,long interval){return prior<=0||now<prior||now-prior>=interval;}
 static long foregroundInterval(boolean freshResume,boolean priorSuccess){
  return priorSuccess?(freshResume?OPEN_INTERVAL:SUCCESS_INTERVAL):RETRY_INTERVAL;
 }
 // A newly created activity checks once immediately, even after a prior ordinary
 // network/metadata error. A GitHub rate limit is still authoritative.
 static boolean foregroundDue(long now,long prior,boolean coldOpen,boolean freshResume,boolean priorSuccess){
  return coldOpen||due(now,prior,foregroundInterval(freshResume,priorSuccess));
 }
 static boolean shouldOffer(boolean manual,boolean automatic,String version,String offeredThisResume,String ignored,long now,long snoozeAt){
  return manual||(automatic&&!version.equals(offeredThisResume)&&!snoozed(version,ignored,now,snoozeAt));
 }
 static boolean blocked(long now,long until){return until>now&&until-now<=24L*60*60*1000;}
 static long rateLimitUntil(long now,String retryAfter,String resetEpoch){
  long delay=RATE_LIMIT_INTERVAL;
  try{long sec=Long.parseLong(retryAfter);if(sec>0&&sec<=86400)delay=Math.max(delay,sec*1000);}catch(Exception ignored){}
  try{long sec=Long.parseLong(resetEpoch);long nowSec=now/1000;if(sec>nowSec&&sec-nowSec<=86400)delay=Math.max(delay,(sec-nowSec)*1000);}catch(Exception ignored){}
  return now+Math.min(delay,24L*60*60*1000);
 }
 static boolean snoozed(String version,String ignored,long now,long snoozeAt){return version.equals(ignored)&&!due(now,snoozeAt,SNOOZE_INTERVAL);}
 static Info parse(String json)throws Exception{
  JSONObject obj=new JSONObject(json);
  String tag=obj.optString("tag_name",""),version=version(tag);
  if(version==null||!tag.equals("v"+version)||obj.optBoolean("draft",true)||obj.optBoolean("prerelease",true))throw new IOException("Không tìm thấy bản phát hành ổn định");
  String page=REPO+"/releases/tag/"+tag;
  String mainStem="Yuri-VNSVault-"+tag,pluginStem="Yuri-RenPy-Plugin-"+tag;
  String mainName=mainStem+"-arm64.apk",pluginName=pluginStem+"-arm64.apk";
  String apk=null,plugin=null;long bytes=0;
  JSONArray assets=obj.optJSONArray("assets");if(assets!=null)for(int i=0;i<Math.min(assets.length(),100);i++){
   JSONObject asset=assets.optJSONObject(i);if(asset==null||!"uploaded".equals(asset.optString("state")))continue;
   String name=asset.optString("name"),url=asset.optString("browser_download_url");
   long size=asset.optLong("size",0);
   // Construct/verify exact URLs for this repository. Never open arbitrary
   // links supplied in a changelog or third-party release metadata.
   if(size<=0||!url.equals(REPO+"/releases/download/"+tag+"/"+name))continue;
   if(name.equals(mainName)||(apk==null&&name.equals(mainStem+".apk"))){apk=url;bytes=size;}
   else if(name.equals(pluginName)||(plugin==null&&name.equals(pluginStem+".apk"))){plugin=url;}
  }
  if(apk==null)throw new IOException("Bản phát hành chưa có APK Yuri VNSVault");
  String notes=obj.optString("body","").replace("\r","").replaceAll("(?m)^#{1,6}\\s+","").replace("**","").trim();
  if(notes.length()>8000)notes=notes.substring(0,8000)+"… (Xem đầy đủ trong Chi tiết)";
  return new Info(version,tag,notes,page,apk,plugin,bytes);
 }
 // Save only validated public release data for a notification tap. Re-validate
 // exact repository URLs on read; keep short TTL to avoid stale offers.
 static String notificationCache(Info info)throws Exception{
  return new JSONObject().put("tag",info.tag).put("notes",info.notes).put("apk",info.apk).put("bytes",info.bytes).put("plugin",info.plugin==null?"":info.plugin).toString();
 }
 static Info cachedNotification(String raw,long now,long checkedAt)throws Exception{
  if(raw==null||raw.length()>MAX_RESPONSE||checkedAt<=0||now<checkedAt||now-checkedAt>RATE_LIMIT_INTERVAL)return null;
  JSONObject obj=new JSONObject(raw);
  String tag=obj.optString("tag"),v=version(tag),apk=obj.optString("apk"),plugin=obj.optString("plugin");
  if(v==null||!tag.equals("v"+v)||obj.optLong("bytes",0)<=0)return null;
  String prefix=REPO+"/releases/download/"+tag+"/";
  String stem=prefix+"Yuri-VNSVault-"+tag;
  if(!apk.equals(stem+"-arm64.apk")&&!apk.equals(stem+".apk"))return null;
  stem=prefix+"Yuri-RenPy-Plugin-"+tag;
  if(!plugin.equals(stem+"-arm64.apk")&&!plugin.equals(stem+".apk"))plugin=null;
  String notes=obj.optString("notes");if(notes.length()>8000)notes=notes.substring(0,8000);
  return new Info(v,tag,notes,REPO+"/releases/tag/"+tag,apk,plugin,obj.optLong("bytes"));
 }
 static Info check()throws Exception{
  HttpURLConnection conn=(HttpURLConnection)new URL(ENDPOINT).openConnection();
  conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);conn.setConnectTimeout(6500);conn.setReadTimeout(6500);
  conn.setRequestProperty("Accept","application/vnd.github+json");conn.setRequestProperty("User-Agent","Yuri-VNSVault-Update");
  try{
   int status=conn.getResponseCode();
   if(status==403||status==429)throw new RateLimited(rateLimitUntil(System.currentTimeMillis(),conn.getHeaderField("Retry-After"),conn.getHeaderField("X-RateLimit-Reset")));
   if(status!=200)throw new IOException("GitHub HTTP "+status);
   try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] data=new byte[4096];int n;
    while((n=in.read(data))!=-1){if(out.size()+n>MAX_RESPONSE)throw new IOException("Phản hồi cập nhật quá lớn");out.write(data,0,n);}
    return parse(new String(out.toByteArray(),StandardCharsets.UTF_8));
   }
  }finally{conn.disconnect();}
 }
}
