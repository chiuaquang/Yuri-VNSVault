package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import yuri.vnsvault.shared.TranslationStorage;

public class TranslationImportTest {
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);System.out.println("PASS "+message);}
 static Map<String,String> read(String text)throws Exception{
  Map<String,String> result=new LinkedHashMap<>();
  TranslationImport.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),result::put);
  return result;
 }
 public static void main(String[] args)throws Exception{
  check("Tiếng Việt".equals(read("\ufeff{\"English\":\"Tiếng Việt\"}").get("English")),"JSON BOM and Vietnamese Unicode");
  check("Nhập".equals(read("[{\"source\":\"Open\",\"target\":\"Nhập\",\"extra\":{\"meta\":[null,1,true]}}]").get("Open")),"row format and ignored nested metadata");
  check("Xin chào, bạn!".equals(read("\"Hello, friend!\",\"Xin chào, bạn!\"\r\n").get("Hello, friend!")),"CSV commas in quotes");
  check("Dòng mới".equals(read("Hello, friend!\tDòng mới\r\n").get("Hello, friend!")),"TSV commas in source");
  check(read("{\"Good\":\"Tốt\",\"Huge\":\""+"z".repeat(20000)+"\"}").equals(Collections.singletonMap("Good","Tốt")),"oversized row safely skipped without losing next rows");
  boolean bad=false;try{read("{\"word\":\"từ\"}junk");}catch(IOException e){bad=true;}check(bad,"malformed JSON rejects entire import before storage");
  String repeated=",\"unmatched\":\""+"a".repeat(4096)+"\"";
  byte[] row=repeated.getBytes(StandardCharsets.UTF_8);
  // Generate an external file >32 MiB with just one retained key. No full input
  // string (or all unrelated rows) is ever allocated.
  InputStream stream=new InputStream(){
   int section=0,index=0,remaining=9000;byte[] first="{\"Keep\":\"Giữ\"".getBytes(StandardCharsets.UTF_8);
   public int read(){if(section==0){if(index<first.length)return first[index++]&255;section=1;index=0;}
    if(section==1){if(index<row.length)return row[index++]&255;if(--remaining>0){index=0;return row[index++]&255;}section=2;return '}';}return -1;}
  };
  Map<String,String> kept=new LinkedHashMap<>();TranslationImport.read(stream,(k,v)->{if(k.equals("Keep"))kept.put(k,v);});
  check(kept.equals(Collections.singletonMap("Keep","Giữ")),"stream over 35 MiB, retain only matched entry");
  File root=java.nio.file.Files.createTempDirectory("yuri-import-limit").toFile();
  File dict=new File(root,"dictionary.json");TranslationStorage.write(dict,"{\"Keep\":\"Giữ\"}");
  String before=new String(java.nio.file.Files.readAllBytes(dict.toPath()),StandardCharsets.UTF_8);
  boolean limit=false;try{TranslationStorage.write(dict,"{\"Keep\":\"Giữ\",\"Extra\":\""+"a".repeat(32*1024*1024)+"\"}");}catch(IOException e){limit=true;}
  check(limit&&before.equals(new String(java.nio.file.Files.readAllBytes(dict.toPath()),StandardCharsets.UTF_8)),"combined dictionary size limit preserves original bytes");
  boolean utf8Limit=false;try{TranslationStorage.write(dict,"\""+ "đ".repeat(17*1024*1024)+"\"");}catch(IOException e){utf8Limit=true;}
  check(utf8Limit&&before.equals(new String(java.nio.file.Files.readAllBytes(dict.toPath()),StandardCharsets.UTF_8))&&root.list().length==1,"multibyte UTF-8 overflow removes staged file, preserves prior bytes");
  dict.delete();root.delete();
 }
}
