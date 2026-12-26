package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
/** Read only localized TES/WF event containers; never interpret Ruby scripts or modify source archives. */
final class TesEnglish {
 static final int LIMIT=64*1024*1024;
 static final Pattern KEY=Pattern.compile("(?m)^\\s*def self\\.make_key\\s*\\r?\\n\\s*str\\s*=\\s*\\[([\\s\\dA-Fa-fxX,]+)\\]\\.pack\\(\"C\\*\"\\)");
 static byte[] inflate(byte[] b,int offset,int maximum)throws IOException{try(InflaterInputStream in=new InflaterInputStream(new ByteArrayInputStream(b,offset,b.length-offset));ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] chunk=new byte[32768];int n;while((n=in.read(chunk))!=-1){TranslationCore.checkInterrupted();if(n>maximum-out.size())throw new IOException("TES vượt giới hạn dung lượng");out.write(chunk,0,n);}return out.toByteArray();}}
 static byte[] extractKey(byte[] scripts)throws IOException{
  MarshalScanner ms=new MarshalScanner(scripts);MarshalScanner.Node root=ms.parse();byte[] result=null;
  for(MarshalScanner.Node script:root.list){TranslationCore.checkInterrupted();if(script.list.size()!=3)continue;byte[] z=ms.binary(script.list.get(2));String text=new String(inflate(z,0,4*1024*1024),StandardCharsets.UTF_8);
   if(!text.contains("WFRGSS_CompSaveEXVXAce")||!text.contains("def self.make_key"))continue;
   Matcher matcher=KEY.matcher(text);if(!matcher.find())continue;String[] pieces=matcher.group(1).trim().split("\\s*,\\s*");if(pieces.length!=32)throw new IOException("TES: cấu trúc make_key không hỗ trợ");
   byte[] k=new byte[32];for(int i=0;i<32;i++){String part=pieces[i].trim();int v;try{v=part.matches("0[xX][0-9A-Fa-f]{1,2}")?Integer.parseInt(part.substring(2),16):Integer.parseInt(part);}catch(NumberFormatException e){throw new IOException("TES: make_key không hợp lệ");}if(v<0||v>255)throw new IOException("TES: make_key không hợp lệ");k[i]=(byte)(v^((2*i+1)&255));}
   if(result!=null&&!Arrays.equals(result,k))throw new IOException("TES: nhiều định dạng make_key");result=k;
  }
  if(result==null)throw new IOException("TES: không tìm thấy khóa định dạng trong script game");return result;
 }
 static long crc(byte[] b,int offset){CRC32 c=new CRC32();c.update(b,offset,b.length-offset);return c.getValue();}
 static byte[] decode(byte[] raw,byte[] key)throws IOException{
  MarshalScanner s=new MarshalScanner(raw);MarshalScanner.Node header=s.parsePrefix();if(!"Game_SaveComp".equals(header.cls))throw new IOException("TES header không hỗ trợ");
  MarshalScanner.Node checksum=header.fields.get("@checksum");if(checksum==null||!(checksum.type.equals("i")||checksum.type.equals("l")))throw new IOException("TES thiếu CRC");
  byte[] iv=s.binary(header.fields.get("@iv"));MarshalScanner.Node payload=s.parsePrefix();if(s.pos!=raw.length)throw new IOException("TES dư dữ liệu");byte[] cipher=s.binary(payload);
  if(iv.length!=32||cipher.length==0||cipher.length%32!=0||crc(cipher,0)!=(checksum.n&0xffffffffL))throw new IOException("TES lỗi CRC hoặc kích thước");
  byte[] decrypted=Rijndael256.decrypt(cipher,key,iv);int off=(decrypted[0]&255)-32;if(off<1||off>224||off>=decrypted.length)throw new IOException("TES padding không hợp lệ");
  byte[] plain=inflate(decrypted,off,LIMIT);if(plain.length<34)throw new IOException("TES thiếu dữ liệu");
  MarshalScanner checksumReader=new MarshalScanner(plain);MarshalScanner.Node inner=checksumReader.parsePrefix();if(checksumReader.pos>32||!(inner.type.equals("i")||inner.type.equals("l"))||crc(plain,32)!=(inner.n&0xffffffffL))throw new IOException("TES lỗi CRC bên trong");
  return Arrays.copyOfRange(plain,32,plain.length);
 }
 static LinkedHashMap<String,String> english(byte[] payload)throws IOException{
  MarshalScanner sc=new MarshalScanner(payload,true);MarshalScanner.Node root=sc.parse();if(root.list.size()!=2)throw new IOException("TES dữ liệu không hỗ trợ");
  MarshalScanner.Node scenarios=root.list.get(1);if(!scenarios.type.equals("{")&&!scenarios.type.equals("}"))throw new IOException("TES thiếu scenario");
  LinkedHashMap<String,String> out=new LinkedHashMap<>();int count=0;
  for(int i=0;i<scenarios.keys.size();i++){TranslationCore.checkInterrupted();String k=scenarios.keys.get(i).s;if(k==null||!k.endsWith("_en"))continue;count++;List<MarshalScanner.Field> fields=new ArrayList<>();sc.collect(scenarios.list.get(i),"",Collections.newSetFromMap(new IdentityHashMap<>()),fields);for(MarshalScanner.Field f:fields)if(RenpySourceFilter.englishScript(f.text))out.putIfAbsent(f.text,"TES English • "+k+f.context);}
  if(count==0)throw new IOException("TES không có scenario English");return out;
 }
 static File main(Game g)throws IOException{Game.Probe probe=new Game.Probe(g.root());for(String name:new String[]{"Arc/main.rvdata2","Data/main.rvdata2"}){File f=probe.find(name);if(f!=null&&f.isFile()){File checked=RenpyLocalization.safe(g.root(),f);try(InputStream in=new FileInputStream(checked)){byte[] b=new byte[32];int n=in.read(b);if(n>=18&&b[0]==4&&b[1]==8&&b[2]=='o'&&b[3]==':'&&b[4]==18&&new String(b,5,13,StandardCharsets.US_ASCII).equals("Game_SaveComp"))return checked;}}}return null;}
 static byte[] scripts(Game g)throws Exception{File f=new Game.Probe(g.root()).find("Data/Scripts.rvdata2");if(f!=null&&f.isFile())return TranslationCore.bytes(RenpyLocalization.safe(g.root(),f));com.hatkid.mkxpz.analyzer.RgssArchive ar=TranslationCore.rgssArchive(g);if(ar!=null)for(com.hatkid.mkxpz.analyzer.RgssArchive.Entry e:ar.entries)if(e.name.replace('\\','/').equalsIgnoreCase("Data/Scripts.rvdata2")&&e.size>0&&e.size<=32*1024*1024&&e.offset>=0&&e.offset+e.size<=ar.file.length())return ar.read(e);throw new IOException("TES: thiếu Data/Scripts.rvdata2");}
 static boolean has(Game g){try{return g.engine.equals("RPG Maker VX Ace")&&main(g)!=null;}catch(IOException e){return false;}}
 static boolean append(Game g,TranslationCore.Catalog catalog)throws Exception{
  if(!g.engine.equals("RPG Maker VX Ace"))return false;File f=main(g);if(f==null)return false;
  byte[] key=extractKey(scripts(g));try{catalog.context.putAll(english(decode(TranslationCore.bytes(f),key)));return true;}finally{Arrays.fill(key,(byte)0);}
 }
}
