package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;

/** Typed, bounded LCF conversion following liblcf's MIT schema and custom
 * EventCommand/MoveCommand/TreeMap readers. Fields other than known strings
 * and their enclosing lengths remain byte-identical. Native exports are UTF8
 * EasyRPG projects, not Windows-1252 patches for the stock RPG Maker player. */
final class EasyLcfNative {
 static final Charset UTF8=StandardCharsets.UTF_8;
 static final int MAX=64*1024*1024, LIMIT=100000;
 private final Charset from;private final Map<String,String> dict;private final boolean transcode;
 EasyLcfNative(Charset from,Map<String,String> dict){this.from=from;this.dict=dict;transcode=!UTF8.equals(from);}
 static byte[] bytes(File f)throws IOException{if(!f.isFile()||f.length()<0||f.length()>MAX)throw new IOException("Tệp LCF không hợp lệ hoặc quá 64 MB: "+f.getName());return Files.readAllBytes(f.toPath());}
 static byte[] copy(OfflineSave.Cursor c,int a){return Arrays.copyOfRange(c.b,a,c.p);}
 static byte[] concat(byte[] first,byte[] second)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(first);out.write(second);return out.toByteArray();}
 static void number(ByteArrayOutputStream b,OfflineSave.Cursor c)throws IOException{int start=c.p;c.number();b.write(copy(c,start));}
 static final class Chunk {final int id;final EasyLcfSchema.Field field;final byte[] original,whole;byte[] patched;Chunk(int id,EasyLcfSchema.Field f,byte[] original,byte[] whole){this.id=id;field=f;this.original=original;this.whole=whole;patched=original;}}
 static boolean display(String structure,EasyLcfSchema.Field field){
  String f=field.name;
  switch(structure){
   case "Actor": return f.equals("name")||f.equals("title")||f.equals("skill_name");
   case "Skill": return Arrays.asList("name","description","using_message1","using_message2").contains(f);
   case "Item": return f.equals("name")||f.equals("description");
   case "Attribute":case "Class":case "Enemy": return f.equals("name");
   case "State":return f.equals("name")||Arrays.asList("message_actor","message_enemy","message_already","message_affected","message_recovery").contains(f);
   case "Terms":return EasyRpgTranslation.TERMS.containsValue(f);
   default:return false;
  }
 }
 private byte[] string(byte[] data,boolean translate)throws IOException{
  String s=EasyRpgTranslation.decoded(data,from);if(s==null)throw new IOException("Chuỗi LCF không đọc được theo "+from.name());
  if(translate&&EasyRpgTranslation.clean(s)&&TranslationCore.useful(s)){
   String t=dict.get(s);if(TranslationCore.valid(s,t)&&EasyRpgTranslation.clean(t))s=t;
  }
  return s.getBytes(UTF8);
 }
 private byte[] struct(OfflineSave.Cursor c,String type,boolean eof,int depth)throws IOException{
  if(depth>35)throw new IOException("LCF cấu trúc quá sâu");
  List<Chunk> chunks=new ArrayList<>();byte[] terminator=new byte[0];Map<String,Integer> sizes=new HashMap<>();boolean ended=false;
  while(c.p<c.b.length){TranslationCore.checkInterrupted();int start=c.p,id=c.number();if(id==0){terminator=copy(c,start);ended=true;break;}
   if(id<0||chunks.size()>=LIMIT)throw new IOException("LCF chunk count lỗi");
   byte[] data=c.take(c.number());EasyLcfSchema.Field f=EasyLcfSchema.get(type,id);Chunk row=new Chunk(id,f,data,copy(c,start));chunks.add(row);
   if(f==null){
    // Unknown extensions are byte-preserved. A legacy non-ASCII unknown
    // field may contain strings, so never claim a safe UTF8 conversion.
    if(transcode)for(byte v:data)if(v<0)throw new IOException("LCF trường mở rộng chưa biết: "+type+" 0x"+Integer.toHexString(id));
    continue;
   }
   if(f.size)continue;
   row.patched=field(type,f,data,depth+1);
   if(!Arrays.equals(row.patched,data))sizes.put(f.name,row.patched.length);
  }
  if(!ended&&!eof)throw new IOException("LCF thiếu kết thúc "+type);
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  for(Chunk row:chunks){if(row.field!=null&&row.field.size&&sizes.containsKey(row.field.name)&&
      (row.field.type.equals("Vector<EventCommand>")||row.field.type.equals("Vector<MoveCommand>")))row.patched=OfflineSave.enc(sizes.get(row.field.name));
   if(Arrays.equals(row.original,row.patched))out.write(row.whole);else{OfflineSave.varint(out,row.id);OfflineSave.varint(out,row.patched.length);out.write(row.patched);}
  }
  out.write(terminator);return out.toByteArray();
 }
 private byte[] field(String structure,EasyLcfSchema.Field f,byte[] data,int depth)throws IOException{
  String type=f.type;
  if(type.equals("String")||type.equals("DBString"))return string(data,display(structure,f));
  OfflineSave.Cursor c=new OfflineSave.Cursor(data);byte[] out;
  if(type.equals("Vector<EventCommand>"))out=events(c);
  else if(type.equals("Vector<MoveCommand>"))out=moves(c);
  else if(type.startsWith("Array<")){
   String inner=type.substring(6,type.length()-1);int colon=inner.indexOf(':');if(colon>=0)inner=inner.substring(0,colon);
   if(!EasyLcfSchema.STRUCTS.contains(inner))throw new IOException("LCF mảng chưa hỗ trợ "+inner);
   out=array(c,inner,depth);
  }else if(EasyLcfSchema.STRUCTS.contains(type))out=struct(c,type,false,depth);
  else return data; // Typed non-text scalar/vector/raw structure.
  if(c.p!=c.b.length)throw new IOException("LCF dư dữ liệu "+structure+"."+f.name);
  return out;
 }
 private byte[] array(OfflineSave.Cursor c,String inner,int depth)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();int start=c.p,count=c.number();out.write(copy(c,start));
  if(count<0||count>LIMIT)throw new IOException("LCF số phần tử lỗi");
  for(int i=0;i<count;i++){TranslationCore.checkInterrupted();if(EasyLcfSchema.INDEXED.contains(inner))number(out,c);out.write(struct(c,inner,false,depth+1));}
  return out.toByteArray();
 }
 private static final class Command {
  final int code,indent,option;final byte[] prefix,text,suffix;boolean display;
  Command(int code,int indent,int option,byte[] prefix,byte[] text,byte[] suffix){this.code=code;this.indent=indent;this.option=option;this.prefix=prefix;this.text=text;this.suffix=suffix;}
 }
 private byte[] events(OfflineSave.Cursor c)throws IOException{
  List<Command> commands=new ArrayList<>();byte[] tail=null;
  while(c.p<c.b.length){TranslationCore.checkInterrupted();int start=c.p,code=c.number();
   if(code==0){for(int i=start;i<c.b.length;i++)if(c.b[i]!=0)throw new IOException("LCF event terminator lỗi");tail=Arrays.copyOfRange(c.b,start,c.b.length);c.p=c.b.length;break;}
   if(code<0||commands.size()>=LIMIT)throw new IOException("LCF event code lỗi");
   int indent=c.number();byte[] prefix=copy(c,start),text=c.take(c.number());start=c.p;int count=c.number(),option=-1;
   if(count<0||count>10000||count>c.b.length-c.p)throw new IOException("LCF event params lỗi");
   int[] values=new int[count];for(int i=0;i<count;i++){values[i]=c.number();if(i==0)option=values[i];}
   byte[] suffix=copy(c,start);
   if(code==11330)suffix=packedMove(values,suffix);
   commands.add(new Command(code,indent,option,prefix,text,suffix));
  }
  if(tail==null)throw new IOException("LCF event thiếu kết thúc");
  for(int i=0;i<commands.size();i++){Command cmd=commands.get(i);
   if(cmd.code==10110){int end=i+1;while(end<commands.size()&&commands.get(end).code==20110)end++;if(end-i<=4)for(int j=i;j<end;j++)commands.get(j).display=true;i=end-1;}
   else if(cmd.code==10140&&i+1<commands.size()){
    int indent=commands.get(i+1).indent;List<Command> options=new ArrayList<>();boolean end=false;
    for(int j=i+1;j<commands.size()&&j-i<=10000;j++){Command opt=commands.get(j);if(opt.indent==indent){if(opt.code==20140&&opt.option>=0&&opt.option<4)options.add(opt);if(opt.code==20141){end=true;break;}}}
    if(end&&!options.isEmpty()&&options.size()<=4)for(Command opt:options)opt.display=true;
   }
  }
  ByteArrayOutputStream out=new ByteArrayOutputStream();for(Command cmd:commands){byte[] text=string(cmd.text,cmd.display);out.write(cmd.prefix);OfflineSave.varint(out,text.length);out.write(text);out.write(cmd.suffix);}out.write(tail);return out.toByteArray();
 }
 // Force Move Event (11330) has resource names packed into the integer
 // parameter vector, not into EventCommand.string. Player's DecodeMove and
 // DecodeString use nested BER byte integers and the project codepage.
 private static final class Packed {
  final int[] values;int p;Packed(int[] values){this.values=values;}
  int next()throws IOException{if(p>=values.length)throw new EOFException("MoveEvent params");return values[p++];}
  int berByte()throws IOException{int n=next();if(n< -128||n>255)throw new IOException("MoveEvent byte lỗi");return n&255;}
  int ber()throws IOException{int v=0;for(int i=0;i<5;i++){int b=berByte();v=(v<<7)|(b&127);if((b&128)==0)return v;}throw new IOException("MoveEvent integer lỗi");}
 }
 private byte[] packedMove(int[] values,byte[] original)throws IOException{
  if(values.length<4)throw new IOException("MoveEvent thiếu tham số");Packed in=new Packed(values);List<Integer> out=new ArrayList<>();
  for(int i=0;i<4;i++)out.add(in.next());
  while(in.p<values.length){int code=in.next();out.add(code);if(code<0||code>41)throw new IOException("MoveEvent code chưa hỗ trợ");
   if(code==34||code==35){int n=in.ber();if(n<0||n>values.length-in.p)throw new IOException("MoveEvent resource length lỗi");
    byte[] raw=new byte[n];for(int i=0;i<n;i++)raw[i]=(byte)in.berByte();byte[] str=string(raw,false);
    for(byte b:OfflineSave.enc(str.length))out.add(b&255);for(byte b:str)out.add(b&255);
   }
   int count=(code==32||code==33||code==34)?1:code==35?3:0;
   for(int i=0;i<count;i++){int start=in.p;in.ber();for(int j=start;j<in.p;j++)out.add(values[j]);}
  }
  if(!transcode)return original;
  boolean same=out.size()==values.length;for(int i=0;same&&i<values.length;i++)same=out.get(i)==values[i];if(same)return original;
  if(out.size()>10000)throw new IOException("MoveEvent params quá lớn");
  ByteArrayOutputStream b=new ByteArrayOutputStream();OfflineSave.varint(b,out.size());for(int n:out)OfflineSave.varint(b,n);return b.toByteArray();
 }
 private byte[] moves(OfflineSave.Cursor c)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();int count=0;
  while(c.p<c.b.length){TranslationCore.checkInterrupted();int start=c.p,code=c.number();out.write(copy(c,start));if(++count>LIMIT||code<0||code>41)throw new IOException("LCF move command chưa hỗ trợ");
   if(code==34||code==35){byte[] str=string(c.take(c.number()),false);OfflineSave.varint(out,str.length);out.write(str);for(int i=0;i<(code==34?1:3);i++)number(out,c);}
   else if(code==32||code==33)number(out,c);
  }
  return out.toByteArray();
 }
 byte[] patch(byte[] original,String header)throws IOException{
  OfflineSave.Cursor c=new OfflineSave.Cursor(original);ByteArrayOutputStream out=new ByteArrayOutputStream();int start=c.p;
  String h=new String(c.take(c.number()),UTF8);if(!h.equals(header))throw new IOException("Không đúng định dạng "+header);out.write(copy(c,start));
  if(header.equals("LcfMapTree")){
   out.write(array(c,"MapInfo",0));start=c.p;int count=c.number();if(count<0||count>LIMIT)throw new IOException("LCF map order lỗi");
   for(int i=0;i<count;i++)c.number();c.number();out.write(copy(c,start));out.write(struct(c,"Start",false,0));
  }else out.write(struct(c,header.equals("LcfDataBase")?"Database":"Map",header.equals("LcfDataBase"),0));
  if(c.p!=c.b.length)throw new IOException("LCF còn dữ liệu đuôi không nhận diện");
  byte[] result=out.toByteArray();if(result.length>MAX)throw new IOException("Tệp LCF mới quá lớn");return result;
 }
 static byte[] ini(File ini,Charset from)throws IOException{
  if(ini==null)return "[EasyRPG]\nEncoding=65001\n".getBytes(UTF8);
  if(ini.length()>65536)throw new IOException("RPG_RT.ini quá lớn");
  String decoded=EasyRpgTranslation.decoded(Files.readAllBytes(ini.toPath()),from);if(decoded==null)throw new IOException("Không đọc được RPG_RT.ini");
  if(decoded.startsWith("\ufeff"))decoded=decoded.substring(1);
  boolean easy=false,found=false,encoding=false;StringBuilder out=new StringBuilder();
  for(String line:decoded.split("\\r?\\n",-1)){String trim=line.trim();if(trim.startsWith("[")){if(easy&&!encoding)out.append("Encoding=65001\n");easy=trim.equalsIgnoreCase("[EasyRPG]");if(easy){found=true;encoding=false;}}
   if(easy&&trim.matches("(?i)^Encoding\\s*=.*")){if(!encoding)out.append("Encoding=65001\n");encoding=true;}
   else out.append(line).append('\n');
  }
  if(!found)out.append("[EasyRPG]\nEncoding=65001\n");else if(easy&&!encoding)out.append("Encoding=65001\n");
  return out.toString().getBytes(UTF8);
 }
}
