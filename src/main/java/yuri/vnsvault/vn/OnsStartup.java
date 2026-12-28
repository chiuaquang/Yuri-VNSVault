package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Estimate the initial display aspect from only the script header.
 * The native interpreter still validates and opens the script on its own GL thread.
 * No flags are guessed for original encoding and no original files are changed. */
final class OnsStartup {
 static final int MAX_HEADER=16384;
 private static final Pattern MODE=Pattern.compile("(?i)^mode(800|400|320)(?![0-9])");
 private static final Pattern CUSTOM=Pattern.compile("^[sS]([0-9]{1,5})[ ,\\t]+([0-9]{1,5})(?![0-9])");
 private OnsStartup(){}
 static int[] normal(){return new int[]{640,480};}
 static int[] dimensions(Game game) throws IOException {
  List<File> files=OnsScript.files(game);if(files.isEmpty())return normal();
  File first=files.get(0);byte[] bytes=new byte[MAX_HEADER];int used=0;
  try(InputStream in=new FileInputStream(first)){
   while(used<bytes.length){int n=in.read(bytes,used,bytes.length-used);if(n<0)break;used+=n;}
  }
  return dimensions(Arrays.copyOf(bytes,used),first.getName());
 }
 static int[] dimensions(byte[] prefix,String name){
  byte[] bytes=prefix.clone();OnsScript.cipher(bytes,name);
  String head=new String(bytes,StandardCharsets.ISO_8859_1);
  int comment=head.indexOf(';');if(comment<0)return normal();
  int end=comment+1;while(end<head.length()&&head.charAt(end)!='\r'&&head.charAt(end)!='\n')end++;
  String config=head.substring(comment+1,end).trim();
  if(config.startsWith("$"))config=config.substring(1).trim();
  Matcher m=MODE.matcher(config);if(m.find()){int w=Integer.parseInt(m.group(1));return new int[]{w,w*3/4};}
  m=CUSTOM.matcher(config);if(m.find()){
   int w=Integer.parseInt(m.group(1)),h=Integer.parseInt(m.group(2));
   // Avoid malformed or unreasonable hints. Native open remains authoritative.
   if(w>=160&&h>=120&&w<=8192&&h<=8192)return new int[]{w,h};
  }
  return normal();
 }
}
