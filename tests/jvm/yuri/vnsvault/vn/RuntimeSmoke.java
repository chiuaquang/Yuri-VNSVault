package yuri.vnsvault.vn;
import java.io.*;import android.content.Context;
public class RuntimeSmoke {public static void main(String[] args)throws Exception {File base=new File(args[0]);Game g=Game.detect(new File(base,"Ren"));g.port=34921;try(LocalServer s=new LocalServer(new Context(new File(base,"app"),new File("src/main/assets")),g)){System.out.println(s.url());System.out.flush();Thread.sleep(180000);}}}
