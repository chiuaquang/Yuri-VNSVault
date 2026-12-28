package yuri.vnsvault.vn;
public class EasyRpgWebPolicyTest {
 static int passed;
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);passed++;System.out.println("PASS "+message);}
 public static void main(String[] args){
  String host="http://127.0.0.1:12345",p=host+"/__tsumigeya__/easyrpg/index.wasm";
  boolean easy=EasyRpgWebPolicy.enabled("RPG Maker 2000/2003",true);
  check(easy&&EasyRpgWebPolicy.nativeGet(easy,host,p,"GET"),"EasyRPG native GET after cookie success");
  check(EasyRpgWebPolicy.nativeGet(easy,host,p,"HEAD"),"EasyRPG native HEAD continues standard WebView");
  check(!EasyRpgWebPolicy.enabled("RPG Maker 2000/2003",false)&&!EasyRpgWebPolicy.enabled("RPG Maker 2000/2003",null),"Cookie failure retains proxy");
  check(!EasyRpgWebPolicy.enabled("RPG Maker MV",true)&&!EasyRpgWebPolicy.enabled("TyranoScript",true),"Other engines retain old network path");
  check(!EasyRpgWebPolicy.nativeGet(false,host,p,"GET"),"Disabled path retains loopback proxy");
  check(!EasyRpgWebPolicy.nativeGet(easy,host,host+"/__tsumigeya__/save/a","GET"),"Save bridge unaffected");
  check(!EasyRpgWebPolicy.nativeGet(easy,host,"https://example.org/__tsumigeya__/easyrpg/index.js","GET"),"External hosts excluded");
  check(!EasyRpgWebPolicy.nativeGet(easy,host,host+"0/__tsumigeya__/easyrpg/index.js","GET"),"Different port excluded");
  check(!EasyRpgWebPolicy.nativeGet(easy,host,p,"POST"),"Native GET gate excludes write requests");
  check(EasyRpgWebPolicy.fallback(easy,true,403)&&!EasyRpgWebPolicy.fallback(easy,false,403)&&!EasyRpgWebPolicy.fallback(easy,true,404),"Only critical authorization failure falls back");
  System.out.println("EasyRpgWebPolicyTest: "+passed+" checks passed");
 }
}
