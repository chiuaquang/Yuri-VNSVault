package yuri.vnsvault.vn;
public final class NativePathTest {
 static int pass=0;
 static void check(boolean ok){if(!ok)throw new AssertionError();pass++;}
 public static void main(String[] args)throws Exception{
  check(EasyRpgNative.documentId("/storage/emulated/0/Download/Game").equals("primary:Download/Game"));
  check(EasyRpgNative.documentId("/storage/3465-3033/Trò chơi/Game").equals("3465-3033:Trò chơi/Game"));
  for(String in:new String[]{"/data/user/0/yuri/game","/storage/emulated/0/Android/data/x","/storage/emulated/0/Download/../x","/storage/emulated/0/Download//x","/storage/emulated/0/Download/x\\y","/storage/9999_BAD/Game","/storage/emulated/0/"}){try{EasyRpgNative.documentId(in);throw new AssertionError(in);}catch(java.io.IOException ok){pass++;}}
  System.out.println("EasyRPG native path tests: "+pass+" checks");
 }
}
