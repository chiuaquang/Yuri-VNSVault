package yuri.vnsvault.vn;
import java.util.*;
public class KeyPoolTest {
 static int count;
 static void check(boolean b){if(!b)throw new AssertionError("check "+count);count++;}
 public static void main(String[] args)throws Exception{
  check(ModelSettings.parseKeys(" a\nb\na\n").equals(Arrays.asList("a","b")));
  check(ModelSettings.validEndpoint("https://api.example.test/v1"));
  check(!ModelSettings.validEndpoint("http://example.test/v1"));
  check(!ModelSettings.validEndpoint("https://user@example.test/v1"));
  check(ProviderFailure.http(429,null,"{\"code\":\"insufficient_quota\"}").quota);
  check(!ProviderFailure.http(429,null,"rate_limit").quota);
  check(ProviderFailure.http(456,null).stop);
  KeyPool pool=new KeyPool(Arrays.asList("a","b"));
  List<String> attempts=new ArrayList<>();
  String r=pool.run(key->{attempts.add(key);if(key.equals("a"))throw ProviderFailure.http(429,null,"insufficient_quota");return key;});
  check(r.equals("b")&&attempts.equals(Arrays.asList("a","b")));
  check(pool.run(key->key).equals("b"));
  try{pool.run(key->{throw ProviderFailure.http(429,null,"rate_limit");});throw new AssertionError();}catch(ProviderFailure e){check(!e.quota);}
  check(pool.run(key->key).equals("b"));
  try{pool.run(key->{throw ProviderFailure.http(456,null,"");});throw new AssertionError();}catch(ProviderFailure e){check(e.stop);}
  check(!RenpySourceFilter.englishScript("これは日本語です"));
  check(!RenpySourceFilter.englishScript("Đây là tiếng Việt"));
  check(RenpySourceFilter.englishScript("This is English."));
  System.out.println("KeyPool/ModelSettings and source filter: "+count+" checks passed");
 }
}
