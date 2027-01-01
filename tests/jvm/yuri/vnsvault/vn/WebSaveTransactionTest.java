package yuri.vnsvault.vn;
import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;
/** Save bridge failures must not pretend success or overwrite a complete slot. */
public final class WebSaveTransactionTest {
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);System.out.println("PASS "+what);}
 static HttpURLConnection request(LocalServer server,String url,String method,Map<String,String> headers)throws Exception {
  HttpURLConnection connection=(HttpURLConnection)new URL(url).openConnection();connection.setRequestMethod(method);connection.setRequestProperty("Cookie",server.cookie());for(Map.Entry<String,String> h:headers.entrySet())connection.setRequestProperty(h.getKey(),h.getValue());return connection;
 }
 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("yuri-web-save").toFile(),root=new File(tmp,"mv");root.mkdirs();
  SavedTranslationLaunchTest.write(new File(root,"index.html"),"<html><head></head><body></body></html>");SavedTranslationLaunchTest.write(new File(root,"js/rpg_core.js"),"// fixture");
  android.content.Context ctx=new android.content.Context(new File(tmp,"app"),new File("src/main/assets"));android.os.Environment.downloads=new File(tmp,"Download");
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(ctx,Game.detect(root),true)){
   String path="/__tsumigeya__/save/common.rpgsave",url=server.host()+path;Map<String,String> auth=Collections.singletonMap("X-Tsumigeya-Token",server.token);
   HttpURLConnection request=request(server,url,"PUT",auth);request.setDoOutput(true);try(OutputStream out=request.getOutputStream()){out.write("complete".getBytes(StandardCharsets.UTF_8));}check(request.getResponseCode()==200,"Authenticated MV common save writes through actual HTTP");request.disconnect();
   request=request(server,url,"GET",auth);check(CoreTest.body(request).equals("complete"),"Actual HTTP saved bytes returned");request.disconnect();
   File save=new File(server.saves,"common.rpgsave");Map<String,String> shortHeaders=new HashMap<>();shortHeaders.put("x-tsumigeya-token",server.token);shortHeaders.put("content-length","20");
   try{server.serveSave(path,"PUT",shortHeaders,new ByteArrayInputStream(new byte[]{1,2}),new ByteArrayOutputStream(),false);throw new AssertionError("truncated save accepted");}catch(EOFException expected){check(Files.readString(save.toPath()).equals("complete"),"Interrupted write preserves last complete save");}
   check(Arrays.stream(server.saves.listFiles()).noneMatch(f->f.getName().startsWith("save-")&&f.getName().endsWith(".tmp")),"Interrupted write leaves no temporary save");
   File directory=new File(server.saves,"bad.rpgsave");directory.mkdirs();request=request(server,server.host()+"/__tsumigeya__/save/bad.rpgsave","DELETE",auth);check(request.getResponseCode()==409&&directory.isDirectory(),"Cannot delete directory as slot or claim success");request.disconnect();
   request=request(server,url,"GET",Collections.emptyMap());check(request.getResponseCode()==403,"Save token required even with session cookie");request.disconnect();
   request=request(server,url,"DELETE",auth);check(request.getResponseCode()==200&&!save.exists(),"Real deletion returns success only after slot is gone");request.disconnect();
   request=request(server,url,"GET",auth);check(request.getResponseCode()==404,"Missing save gives normal 404");request.disconnect();
  }
 }
}
