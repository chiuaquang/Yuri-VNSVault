package yuri.vnsvault.vn;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import org.json.*;

/** Public catalog metadata. A user must choose and confirm the matching work. */
final class Metadata {
 static final String AUTO="Tự động (nhiều nguồn)";
 static final String VNDB="VNDB", STEAM="Steam", DLSITE="DLsite", ITCH="itch.io";
 private static final String KANA="https://api.vndb.org/kana/";
 private static final Pattern DL_ID=Pattern.compile("(?i)\\b(?:RJ|VJ)[0-9]{6,10}\\b");
 private static final Pattern VN_ID=Pattern.compile("(?i)^v[0-9]+$");
 static class Work {
  String title="",creator="",date="",description="",id="",source="",cover="",category="",tags="",provider="",vnId="";
  List<String> previews=new ArrayList<>();
  String display(){return title+(creator.isEmpty()?"":"\n"+creator)+(date.isEmpty()?"":" · "+date)+"\n"+provider+(id.isEmpty()?"":" · "+id);}
 }
 static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
 static String val(JSONObject j,String name){if(j==null||j.isNull(name))return "";return j.optString(name,"").trim();}
 static String host(String s){try{return new URL(s).getHost().toLowerCase(Locale.ROOT);}catch(Exception e){return "";}}
 static boolean isHost(String s,String host){String h=host(s);return h.equals(host)||h.endsWith("."+host);}
 static String safeUrl(String s) {
  try{URL u=new URL(s);if(!"https".equalsIgnoreCase(u.getProtocol())||u.getHost().isEmpty()||u.getUserInfo()!=null||(u.getPort()!=-1&&u.getPort()!=443))return "";
   String h=u.getHost().toLowerCase(Locale.ROOT);if(h.equals("localhost")||h.endsWith(".localhost")||h.matches("[0-9.]+")||h.contains(":")||!h.contains("."))return "";
   return u.toString();
  }catch(Exception e){return "";}
 }
 static byte[] http(String address,String json,int max)throws Exception{
  String safe=safeUrl(address);if(safe.isEmpty())throw new IOException("Chỉ URL HTTPS công khai");
  URL u=new URL(safe);
  for(int redirects=0;redirects<5;redirects++){
   if(safeUrl(u.toString()).isEmpty())throw new IOException("Chỉ URL HTTPS công khai");
   try{for(InetAddress a:InetAddress.getAllByName(u.getHost()))if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||a.isMulticastAddress())throw new IOException("Địa chỉ mạng không công khai");}catch(UnknownHostException e){boolean proxy=false;ProxySelector selector=ProxySelector.getDefault();if(selector!=null)for(Proxy p:selector.select(u.toURI()))if(p.type()!=Proxy.Type.DIRECT)proxy=true;if(!proxy)throw e;}
   HttpURLConnection h=(HttpURLConnection)u.openConnection();
   try{
    h.setInstanceFollowRedirects(false);h.setConnectTimeout(10000);h.setReadTimeout(15000);h.setRequestProperty("User-Agent","YuriVNSVault/0.2 (metadata lookup)");
    if(json!=null){h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");h.setRequestProperty("Accept","application/json");try(OutputStream o=h.getOutputStream()){o.write(json.getBytes(StandardCharsets.UTF_8));}}
    int code=h.getResponseCode();
    if(code>=300&&code<400){String to=h.getHeaderField("Location");if(to==null)throw new IOException("Chuyển hướng không có đích");URL next=new URL(u,to);if(json!=null&&!next.getHost().equalsIgnoreCase(u.getHost()))throw new IOException("API chuyển sang máy chủ khác");u=next;continue;}
    if(code<200||code>=300){if(code==403||code==429)throw new IOException(u.getHost()+": HTTP "+code+" — nguồn giới hạn truy cập, hãy thử nguồn khác hoặc thử lại sau.");throw new IOException(u.getHost()+": HTTP "+code);}
    try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[65536];int n;while((n=in.read(b))>0){if(out.size()+n>max)throw new IOException("Phản hồi quá lớn");out.write(b,0,n);}return out.toByteArray();}
   }finally{h.disconnect();}
  }
  throw new IOException("Quá nhiều chuyển hướng");
 }
 static JSONObject json(String url,String body)throws Exception{return new JSONObject(new String(http(url,body,4*1024*1024),StandardCharsets.UTF_8));}
 static String plain(String s){return s.replaceAll("(?i)<br\\s*/?>","\n").replaceAll("<[^>]*>","").replace("&amp;","&").replace("&quot;","\"").replace("&#39;","'").replace("&#x27;","'").replace("&lt;","<").replace("&gt;",">").trim();}
 static String first(JSONArray a){return a==null?"":a.optString(0,"");}
 static String names(JSONArray a){if(a==null)return "";LinkedHashSet<String> n=new LinkedHashSet<>();for(int i=0;i<a.length();i++){String s=val(a.optJSONObject(i),"name");if(!s.isEmpty())n.add(s);}return String.join(", ",n);}
 static String steamId(String keyword){
  String q=keyword.trim();Matcher exact=Pattern.compile("(?i)^(?:steam:)?([0-9]{2,12})$").matcher(q);if(exact.matches())return exact.group(1);
  if(isHost(q,"steampowered.com")){Matcher url=Pattern.compile("/app/([0-9]{2,12})(?:/|$|[?#])").matcher(q);if(url.find())return url.group(1);}
  return "";
 }
 static String vnId(String keyword){String q=keyword.trim();if(VN_ID.matcher(q).matches())return q.toLowerCase(Locale.ROOT);if(isHost(q,"vndb.org")){Matcher m=Pattern.compile("(?i)/v([0-9]+)(?:/|$|[?#])").matcher(q);if(m.find())return "v"+m.group(1);}return "";}
 static String dlId(String keyword){Matcher m=DL_ID.matcher(keyword);return m.find()?m.group().toUpperCase(Locale.ROOT):"";}
 static String inferredProvider(String keyword){
  if(!steamId(keyword).isEmpty())return STEAM;
  if(!vnId(keyword).isEmpty())return VNDB;
  if(!dlId(keyword).isEmpty()||isHost(keyword,"dlsite.com"))return DLSITE;
  if(isHost(keyword,"itch.io"))return ITCH;
  return "";
 }
 static String seed(Game g,String provider){
  if(ITCH.equals(provider))return isHost(g.source,"itch.io")?g.source:"";
  if(provider.equals(AUTO)){if(!g.source.isEmpty()&&!inferredProvider(g.source).isEmpty())return g.source;if(!g.workId.isEmpty()&&!inferredProvider(g.workId).isEmpty())return g.workId;}
  if(STEAM.equals(provider)&&!steamId(g.workId).isEmpty())return g.workId;
  if(VNDB.equals(provider)&&!vnId(g.workId).isEmpty())return g.workId;
  if(DLSITE.equals(provider)&&!dlId(g.workId).isEmpty())return g.workId;
  return g.title;
 }
 static String hint(String provider){if(DLSITE.equals(provider))return "Tên game, mã RJ/VJ hoặc URL DLsite";if(ITCH.equals(provider))return "URL trang game itch.io";return "Tên game, ID hoặc URL tác phẩm";}
 static List<Work> search(String provider,String keyword)throws Exception{
  String q=keyword.trim();if(q.isEmpty())throw new IOException("Nhập tên trò chơi, mã tác phẩm hoặc URL.");
  if(AUTO.equals(provider)){String known=inferredProvider(q);if(!known.isEmpty())return search(known,q);return auto(q);}
  if(STEAM.equals(provider)){String id=steamId(q);if(!id.isEmpty())return Collections.singletonList(steam(id));return steamList(json("https://store.steampowered.com/api/storesearch/?term="+enc(q)+"&l=english&cc=US",null));}
  if(VNDB.equals(provider))return vnSearch(q);
  if(DLSITE.equals(provider))return dlSearch(q);
  if(ITCH.equals(provider)){String url=safeUrl(q);if(url.isEmpty()||!isHost(url,"itch.io")||host(url).equals("itch.io"))throw new IOException("Nhập URL HTTPS trang game, ví dụ https://tacgia.itch.io/tengame");Work w=og(url);w.provider=ITCH;w.cover="";return Collections.singletonList(w);}
  throw new IOException("Nguồn metadata không hỗ trợ");
 }
 static List<Work> auto(String q)throws Exception{
  ExecutorService executor=Executors.newFixedThreadPool(3);
  CompletionService<List<Work>> cs=new ExecutorCompletionService<>(executor);
  for(String p:new String[]{VNDB,STEAM,DLSITE})cs.submit(()->search(p,q));
  LinkedHashMap<String,Work> result=new LinkedHashMap<>();List<String> failures=new ArrayList<>();int complete=0;
  try{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(35);for(int i=0;i<3;i++){
    long left=end-System.nanoTime();if(left<=0)break;Future<List<Work>> f=cs.poll(left,TimeUnit.NANOSECONDS);if(f==null)break;
    try{for(Work w:f.get())result.putIfAbsent(w.source,w);complete++;}catch(ExecutionException ex){Throwable cause=ex.getCause();failures.add(cause==null?"Nguồn không phản hồi":String.valueOf(cause.getMessage()));}
   }
  }finally{executor.shutdownNow();}
  if(result.isEmpty()&&complete==0)throw new IOException("Các nguồn tìm kiếm không phản hồi. Kiểm tra mạng hoặc chọn một nguồn riêng. "+String.join("; ",failures));
  ArrayList<Work> a=new ArrayList<>(result.values());String key=titleKey(q);a.sort(Comparator.comparingInt(w->titleKey(w.title).equals(key)?0:titleKey(w.title).contains(key)?1:2));return a;
 }
 static String titleKey(String t){return t.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
 static List<Work> steamList(JSONObject j){
  ArrayList<Work> a=new ArrayList<>();JSONArray rows=j.optJSONArray("items");
  if(rows!=null)for(int i=0;i<Math.min(15,rows.length());i++){
   JSONObject x=rows.optJSONObject(i);if(x==null||x.optLong("id",0)<=0)continue;Work w=new Work();w.provider=STEAM;w.id="steam:"+x.optLong("id");w.title=val(x,"name");w.source="https://store.steampowered.com/app/"+x.optLong("id");if(!w.title.isEmpty())a.add(w);
  }return a;
 }
 static Work steam(String input)throws Exception{
  String id=steamId(input);if(id.isEmpty())throw new IOException("AppID Steam không hợp lệ");
  JSONObject wrapper=json("https://store.steampowered.com/api/appdetails?appids="+id+"&l=english",null).optJSONObject(id);
  if(wrapper==null||!wrapper.optBoolean("success"))throw new IOException("Không tìm thấy AppID Steam");
  return steamWork(id,wrapper.getJSONObject("data"));
 }
 static Work steamWork(String id,JSONObject x){
  Work w=new Work();w.provider=STEAM;w.id="steam:"+id;w.title=val(x,"name");w.creator=first(x.optJSONArray("developers"));w.description=plain(val(x,"short_description"));w.date=val(x.optJSONObject("release_date"),"date");w.source="https://store.steampowered.com/app/"+id;
  JSONObject descriptors=x.optJSONObject("content_descriptors");JSONArray content=descriptors==null?null:descriptors.optJSONArray("ids");
  boolean safe=x.optInt("required_age",99)<18&&content!=null;for(int i=0;safe&&i<content.length();i++){int type=content.optInt(i,-1);if(type==1||type==3||type==4||type==5||type<0)safe=false;}
  if(safe){w.cover=safeUrl(val(x,"header_image"));JSONArray shots=x.optJSONArray("screenshots");if(shots!=null)for(int f=0;f<Math.min(15,shots.length());f++){JSONObject ss=shots.optJSONObject(f);if(ss!=null)addPreview(w,ss.optString("path_full",ss.optString("path_thumbnail")));}}
  JSONArray genres=x.optJSONArray("genres");if(genres!=null){ArrayList<String> tags=new ArrayList<>();for(int i=0;i<genres.length();i++){String name=val(genres.optJSONObject(i),"description");if(!name.isEmpty()){tags.add(name);if(name.equalsIgnoreCase("RPG"))w.category="RPG";}}w.tags=String.join(", ",tags);}return w;
 }
 static JSONObject vnRequest(String keyword)throws JSONException{
  String id=vnId(keyword);JSONObject req=new JSONObject().put("filters",new JSONArray().put(!id.isEmpty()?"id":"search").put("=").put(!id.isEmpty()?id:keyword))
   .put("fields","id,title,alttitle,released,image.url,image.sexual,image.votecount,developers.name").put("results",15);
  if(id.isEmpty())req.put("sort","searchrank");else req.put("results",1).put("fields","id,title,alttitle,released,description,image.url,image.sexual,image.votecount,developers.name,screenshots.url,screenshots.sexual,screenshots.votecount");return req;
 }
 static List<Work> vnSearch(String keyword)throws Exception{return vnList(json(KANA+"vn",vnRequest(keyword).toString()));}
 static boolean safeImage(JSONObject im){return im!=null&&im.optInt("votecount",0)>0&&im.optDouble("sexual",2)==0&&!safeUrl(val(im,"url")).isEmpty();}
 static List<Work> vnList(JSONObject j){
  ArrayList<Work> a=new ArrayList<>();JSONArray results=j.optJSONArray("results");if(results==null)return a;
  for(int i=0;i<results.length();i++){JSONObject x=results.optJSONObject(i);if(x==null)continue;Work w=new Work();w.provider=VNDB;w.id=val(x,"id");if(!VN_ID.matcher(w.id).matches())continue;w.vnId=w.id;w.title=val(x,"title");w.date=val(x,"released");w.description=plain(val(x,"description"));JSONObject im=x.optJSONObject("image");if(safeImage(im))w.cover=safeUrl(val(im,"url"));w.creator=names(x.optJSONArray("developers"));JSONArray screenshots=x.optJSONArray("screenshots");if(screenshots!=null)for(int f=0;f<Math.min(20,screenshots.length());f++){JSONObject ss=screenshots.optJSONObject(f);if(safeImage(ss))addPreview(w,val(ss,"url"));}
   w.source="https://vndb.org/"+w.id;w.category="Visual Novel";if(!w.title.isEmpty())a.add(w);
  }return a;
 }
 static JSONObject dlRequest(String q)throws JSONException{
  String id=dlId(q);JSONObject req=new JSONObject().put("fields","id,title,released,extlinks.url,extlinks.name,producers.name,vns.id").put("results",15);
  if(!id.isEmpty())req.put("filters",new JSONArray().put("extlink").put("=").put(new JSONArray().put("dlsite").put(id)));
  else req.put("filters",new JSONArray().put("and").put(new JSONArray().put("search").put("=").put(q)).put(new JSONArray().put("extlink").put("=").put("dlsite"))).put("sort","searchrank");
  return req;
 }
 static List<Work> dlList(JSONObject j,String wanted){
  ArrayList<Work> a=new ArrayList<>();JSONArray results=j.optJSONArray("results");if(results==null)return a;
  for(int i=0;i<results.length();i++){JSONObject x=results.optJSONObject(i);if(x==null)continue;JSONArray links=x.optJSONArray("extlinks");if(links==null)continue;
   for(int k=0;k<links.length();k++){JSONObject link=links.optJSONObject(k);if(!"dlsite".equals(val(link,"name")))continue;String url=safeUrl(val(link,"url")),id=dlId(url);if(!isHost(url,"dlsite.com")||id.isEmpty()||!wanted.isEmpty()&&!wanted.equals(id))continue;
    Work w=new Work();w.provider=DLSITE;w.id=id;w.source=url;w.title=val(x,"title");w.date=val(x,"released");w.creator=names(x.optJSONArray("producers"));JSONArray vns=x.optJSONArray("vns");if(vns!=null&&vns.length()==1)w.vnId=val(vns.optJSONObject(0),"id");if(!w.title.isEmpty())a.add(w);
   }
  }return a;
 }
 static List<Work> dlSearch(String q)throws Exception{
  String id=dlId(q);Exception catalogFailure=null;
  try{List<Work> works=dlList(json(KANA+"release",dlRequest(q).toString()),id);if(!works.isEmpty()||id.isEmpty())return works;}catch(Exception e){catalogFailure=e;if(id.isEmpty())throw e;}
  String url=safeUrl(q);if(!isHost(url,"dlsite.com"))url="https://www.dlsite.com/maniax/work/=/product_id/"+id+".html";
  try{Work w=og(url);w.provider=DLSITE;w.id=id;w.cover="";return Collections.singletonList(w);}catch(Exception e){throw new IOException("Không tìm thấy mã "+id+" trong chỉ mục VNDB hoặc trang DLsite không truy cập được. "+e.getMessage(),catalogFailure);}
 }
 static Work enrich(Work w)throws Exception{
  if(STEAM.equals(w.provider))return steam(w.id);
  if(!w.vnId.isEmpty()){
   List<Work> list=vnSearch(w.vnId);if(!list.isEmpty()){Work n=list.get(0);if(VNDB.equals(w.provider))return n;
    w.description=n.description;w.cover=n.cover;w.previews=n.previews;w.category=n.category;if(w.creator.isEmpty())w.creator=n.creator;}
  }return w;
 }
 static String ogVal(String html,String name){Matcher tags=Pattern.compile("(?is)<meta\\b[^>]*>").matcher(html);while(tags.find()){String tag=tags.group();if(!Pattern.compile("(?i)(?:property|name)\\s*=\\s*['\"]"+Pattern.quote(name)+"['\"]").matcher(tag).find())continue;Matcher content=Pattern.compile("(?is)content\\s*=\\s*(['\"])(.*?)\\1").matcher(tag);if(content.find())return plain(content.group(2));}return "";}
 static Work og(String url)throws Exception{String html=new String(http(url,null,4*1024*1024),StandardCharsets.UTF_8);Work w=new Work();w.title=ogVal(html,"og:title");w.description=ogVal(html,"og:description");w.creator=ogVal(html,"author");w.source=url;if(w.title.isEmpty())throw new IOException("Không tìm được metadata công khai của tác phẩm");return w;}
 static void addPreview(Work w,String url){String safe=safeUrl(url);if(!safe.isEmpty()&&!safe.equals(w.cover)&&!w.previews.contains(safe)&&w.previews.size()<12)w.previews.add(safe);}
 static void apply(Game g,Work w,boolean title,boolean overwrite){if(title&&!w.title.isEmpty())g.title=w.title;if(!w.creator.isEmpty()&&(overwrite||g.creator.isEmpty()))g.creator=w.creator;if(!w.id.isEmpty())g.workId=w.id;if(!w.date.isEmpty()&&(overwrite||g.releaseDate.isEmpty()))g.releaseDate=w.date;if(!w.description.isEmpty()&&(overwrite||g.description.isEmpty()))g.description=w.description;if(!w.source.isEmpty())g.source=w.source;if(!w.tags.isEmpty()&&(overwrite||g.tags.isEmpty()))g.tags=w.tags;if(g.category.isEmpty()&&!w.category.isEmpty())g.category=w.category;if(!w.cover.isEmpty())g.remoteCover=w.cover;if(!w.previews.isEmpty())g.previewUrls=new JSONArray(w.previews).toString();}
 static void apply(Game g,Work w,boolean title){apply(g,w,title,false);}
}
