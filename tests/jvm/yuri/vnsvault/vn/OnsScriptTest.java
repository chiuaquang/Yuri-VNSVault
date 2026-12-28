package yuri.vnsvault.vn;
import java.io.*;import java.nio.charset.*;import java.nio.file.*;import java.util.*;
public final class OnsScriptTest{
 static int pass;
 static void check(boolean good,String what){if(!good)throw new AssertionError(what);System.out.println("PASS "+what);pass++;}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("yuri-ons").toFile(),f=new File(root,"0.txt");
  String raw="; comment\r\n*define\r\ncaption \"Title command\"\n game\n*start\n`Hello there@\n`Second line`\n\"Quoted text\"\nselect \"Yes\",*yes,\"No\",*no\nmov $1,\"internal string\"\n`Dollar $2@\n`Tag [name]@\n`Try again!w30@\n*yes\nend\n";Files.write(f.toPath(),raw.getBytes(StandardCharsets.UTF_8));
  // Real native parser chooses numbered text files first and gathers all numbers.
  File next=new File(root,"01.txt");Files.write(next.toPath(),"`Chapter two\\\n".getBytes(StandardCharsets.UTF_8));File duplicate=new File(root,"1.txt");Files.write(duplicate.toPath(),"`Preferred chapter\\\n".getBytes(StandardCharsets.UTF_8));
  Game g=Game.detect(root);check(g!=null&&g.engine.equals("NScripter"),"Recognized ONScript");
  check(OnsScript.files(g).equals(Arrays.asList(f,duplicate)),"Numbered scripts match native priority; no duplicate");
  Map<String,String> rows=new LinkedHashMap<>();rows.put("Hello there","Chào bạn");rows.put("Second line","Dòng thứ hai");rows.put("Quoted text","Đã trích");rows.put("Yes","Có");rows.put("No","Không");rows.put("Preferred chapter","Chương kế tiếp");
  Set<String> extracted=new HashSet<>();OnsScript.transform(f,(s,c)->{extracted.add(s);return s;},null);
  check(extracted.containsAll(Arrays.asList("Hello there","Quoted text","Second line","Yes","No"))&&!extracted.contains("Title command")&&!extracted.contains("internal string")&&!extracted.contains("Dollar $2")&&!extracted.contains("Tag [name]"),"Explicit dialogue/choice extraction skips command arguments and control tokens");
  Map<String,String> runtime=OnsScript.runtime(g,rows);
  check(runtime.get("DHello there@").equals("Chào bạn@")&&runtime.get("DSecond line").equals("Dòng thứ hai")&&runtime.get("D\"Quoted text\"").equals("\"Đã trích\""),"Exact display token substitution keeps waits and quotation boundaries");
  check(runtime.get("CYes").equals("Có")&&runtime.get("CNo").equals("Không"),"Choice labels translated independently from jump labels");
  check(runtime.get("DPreferred chapter\\").equals("Chương kế tiếp\\"),"Multi-file saved translation selected");
  check(raw.equals(Files.readString(f.toPath())),"Runtime does not alter original script");
  String exported=new String(OnsScript.transform(f,(s,c)->rows.getOrDefault(s,s),null).bytes,StandardCharsets.UTF_8);
  check(exported.contains("`Chào bạn@\n")&&exported.contains("select \"Có\",*yes,\"Không\",*no")&&exported.contains("mov $1,\"internal string\"")&&exported.startsWith("; comment\r\n*define\r\n"),"Optional exported patch preserves command text and CRLF");
  Map<String,String> invalid=new HashMap<>();invalid.put("Hello there","Đừng @goto *bad");check(!OnsScript.runtime(g,invalid).containsKey("DHello there@"),"Reject added executable controls");
  Files.write(next.toPath(),"`Ignored\n".getBytes(StandardCharsets.UTF_8));Files.write(duplicate.toPath(),"textgosub *handler\n".getBytes(StandardCharsets.UTF_8));boolean rejected=false;try{OnsScript.runtime(g,rows);}catch(IOException e){rejected=true;}check(rejected,"Reject custom text callback engine behavior");
  for(String command:new String[]{"getcselstr $0,0","getlog $0,0","getlogtext $0,0","if %1=1 gettext $0","csel \"Yes\",*yes"}){
   Files.write(duplicate.toPath(),command.getBytes(StandardCharsets.UTF_8));boolean blocked=false;
   try{OnsScript.catalog(g);}catch(IOException e){blocked=true;}
   check(blocked,"Reject logic-facing display/history command: "+command);
  }
  File encrypted=Files.createTempDirectory("yuri-ons-encrypted").toFile(),ef=new File(encrypted,"nscr_sec.dat");byte[] data=raw.getBytes(StandardCharsets.UTF_8);OnsScript.cipher(data,ef.getName());Files.write(ef.toPath(),data);
  Game eg=Game.detect(encrypted);check(OnsScript.runtime(eg,rows).get("DHello there@").equals("Chào bạn@")&&Arrays.equals(data,Files.readAllBytes(ef.toPath())),"Built-in five-byte encoded script read without rewriting");
  File legacy=Files.createTempDirectory("yuri-ons-legacy").toFile();Files.write(new File(legacy,"0.txt").toPath(),"*start\nこんにちは@\n".getBytes(Charset.forName("windows-31j")));
  boolean noLegacy=false;try{OnsScript.runtime(Game.detect(legacy),rows);}catch(IOException e){noLegacy=true;}check(noLegacy,"Legacy non-UTF8 games remain original");
  File output=args.length>0?new File(args[0]):new File(root,"test.bin");OnsScript.write(output,runtime);check(output.length()>8,"Generated native data-only dictionary");System.out.println("OnsScriptTest: "+pass+" checks passed");
 }
}
