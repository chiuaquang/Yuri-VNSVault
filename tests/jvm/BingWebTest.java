package yuri.vnsvault.vn;
public final class BingWebTest {
 public static void main(String[] args)throws Exception{
  BingWeb.Session s=BingWeb.parseSession("<div id=\"rich_tta\" data-iid=\"translator.123\"></div> IG:\"ABC123\";var params_AbusePreventionHelper = [12345,\"fixture-token\",3600000];");
  if(!"ABC123".equals(s.ig)||!"translator.123".equals(s.iid))throw new AssertionError("session parsing");
  String form=BingWeb.form(s,"Hi & xin chào","auto","vi");
  if(!form.contains("fromLang=auto-detect")||!form.contains("to=vi")||!form.contains("Hi+%26+xin+ch%C3%A0o"))throw new AssertionError("form escaping");
  if(!"zh-Hans".equals(BingWeb.language("zh-CN",false)))throw new AssertionError("language mapping");
  if(!"Xin chào".equals(BingWeb.parseTranslation("[{\"translations\":[{\"text\":\"Xin chào\",\"to\":\"vi\"}]}]")))throw new AssertionError("response parse");
  for(int status:new int[]{302,401,403,429})if(!BingWeb.failure(status).stop)throw new AssertionError("must stop on HTTP "+status);
  try{BingWeb.parseTranslation("{\"statusCode\":401}");throw new AssertionError("accepted rejection");}catch(ProviderFailure e){if(!e.stop)throw e;}
  try{BingWeb.parseSession("<html>unexpected page</html>");throw new AssertionError("accepted missing session");}catch(ProviderFailure e){if(!e.stop)throw e;}
  if(args.length>0)BingWeb.parseSession(new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0])),java.nio.charset.StandardCharsets.UTF_8));
  System.out.println("PASS Bing web parser, escaped form, language codes, reject/stop, missing session");
 }
}
