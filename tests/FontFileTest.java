import java.io.*;
import java.nio.file.*;
import yuri.vnsvault.shared.FontFile;
public final class FontFileTest {
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);System.out.println("PASS "+label);}
 public static void main(String[] args)throws Exception{
  File base=new File("src/main/assets/yuri-fonts");
  for(String name:new String[]{"NotoSans-Regular.ttf","NotoSerif-Regular.ttf"}){
   File f=new File(base,name);FontFile info=FontFile.inspect(f);check(info.vietnamese&&"ttf".equals(info.extension)&&info.family.startsWith("Noto"),name+" complete Vietnamese glyph coverage");
   check(FontFile.hash(f).matches("[a-f0-9]{64}"),"dedup SHA-256");
  }
  File tmp=File.createTempFile("font-test-",".ttf");
  try{
   Files.write(tmp.toPath(),new byte[80]);
   boolean rejected=false;try{FontFile.inspect(tmp);}catch(IOException e){rejected=true;}check(rejected,"renamed arbitrary file rejected");
   byte[] bytes=Files.readAllBytes(new File(base,"NotoSans-Regular.ttf").toPath());bytes[20]=(byte)0xff;bytes[21]=(byte)0xff;bytes[22]=(byte)0xff;bytes[23]=(byte)0xff;Files.write(tmp.toPath(),bytes);
   rejected=false;try{FontFile.inspect(tmp);}catch(IOException e){rejected=true;}check(rejected,"out-of-range SFNT table rejected");
   rejected=false;try{FontFile.copy(new ByteArrayInputStream(new byte[FontFile.MAX_BYTES+1]),tmp);}catch(IOException e){rejected=true;}check(rejected,"font import size cap");
  }finally{tmp.delete();}
 }
}
