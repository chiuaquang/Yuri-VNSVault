package yuri.vnsvault.vn;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Read model identifiers from an OpenAI-compatible endpoint without downloading weights. */
final class AiModelCatalog {
 static URL modelsUrl(String endpoint)throws IOException {
  String raw=endpoint==null?"":endpoint.trim();
  if(!ModelSettings.validEndpoint(raw))throw new IOException("Endpoint phải dùng HTTPS hoặc localhost.");
  URL u=new URL(raw);
  if(u.getQuery()!=null||u.getRef()!=null)throw new IOException("Endpoint không chứa query hoặc fragment.");
  String base=raw.replaceAll("/+$","").replaceFirst("/chat/completions$","").replaceFirst("/models$","");
  return new URL(base+"/models");
 }
 static boolean sameOrigin(String first,String second){
  try{URL a=modelsUrl(first),b=modelsUrl(second);return a.getProtocol().equalsIgnoreCase(b.getProtocol())&&a.getHost().equalsIgnoreCase(b.getHost())&&port(a)==port(b);}
  catch(Exception e){return false;}
 }
 private static int port(URL u){return u.getPort()<0?u.getDefaultPort():u.getPort();}
 static List<String> keysFor(String endpoint,String supplied,ModelSettings.Profile saved){
  List<String> keys=ModelSettings.parseKeys(supplied);
  return keys.isEmpty()&&saved!=null&&sameOrigin(endpoint,saved.endpoint)?saved.keys:keys;
 }
 static List<String> parse(String response)throws Exception {
  JSONArray data=new JSONObject(response).getJSONArray("data");TreeSet<String> result=new TreeSet<>();
  for(int i=0;i<data.length();i++){JSONObject obj=data.optJSONObject(i);if(obj==null)continue;String id=obj.optString("id","").trim();if(!id.isEmpty()&&id.length()<=512&&id.chars().noneMatch(Character::isISOControl))result.add(id);}
  if(result.isEmpty())throw new IOException("API không trả model nào.");
  return new ArrayList<>(result);
 }
 static List<String> fetch(String endpoint,List<String> keys)throws Exception {
  URL url=modelsUrl(endpoint);
  return new KeyPool(keys).run(key->{
   HttpURLConnection c=(HttpURLConnection)url.openConnection();
   try{
    c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestMethod("GET");c.setRequestProperty("Accept","application/json");
    if(!key.isEmpty())c.setRequestProperty("Authorization","Bearer "+key);
    int status=c.getResponseCode();boolean ok=status>=200&&status<300;
    String response=read(ok?c.getInputStream():c.getErrorStream());
    if(!ok)throw ProviderFailure.http(status,c.getHeaderField("Location"),response);
    return parse(response);
   }finally{c.disconnect();}
  });
 }
 private static String read(InputStream in)throws IOException {
  if(in==null)return "";
  try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buffer=new byte[8192];int n;
   while((n=input.read(buffer))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("Danh sách model quá lớn.");out.write(buffer,0,n);}
   return new String(out.toByteArray(),StandardCharsets.UTF_8);
  }
 }
}
