package yuri.vnsvault.vn;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.json.*;

/**
 * The native EasyRPG Player UTF-8 PO interface (Language/LANG).
 * Read only documented LCF chunks to identify display text; never re-encode
 * the original game's database, map, asset paths, scripts or save files.
 * LCF chunk IDs and message grouping follow EasyRPG/liblcf and Player's
 * translation.cpp, MIT and GPLv3 respectively.
 */
final class EasyRpgTranslation {
 static final String LANGUAGE="Yuri-VNSVault", LDB="RPG_RT.ldb.po", COMMON="RPG_RT.ldb.common.po", BATTLE="RPG_RT.ldb.battle.po", LMT="RPG_RT.lmt.po";
 static final String HEADER="msgid \"\"\nmsgstr \"\"\n\"Content-Type: text/plain; charset=UTF-8\\n\"\n\n";
 private static final Pattern MAP=Pattern.compile("(?i)Map([0-9]{1,5})\\.lmu");
 private static final int MESSAGE=10110, CONTINUATION=20110, CHOICE=10140, CHOICE_ITEM=20140, CHOICE_END=20141;
 private static final int LIMIT=100000;
 private static final Charset LATIN=Charset.forName("windows-1252"), JAPANESE=Charset.forName("windows-31j");
 private static final Set<String> RAW_CONTROL=new HashSet<>(Arrays.asList("<easyrpg:new_page>","<easyrpg:delete_page>"));
 static List<File> files(Game g){return files(g.root());}
 static List<File> files(File root){
  ArrayList<File> out=new ArrayList<>();File[] a=root.listFiles();if(a==null)return out;
  Arrays.sort(a,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER).thenComparing(File::getName));
  for(File f:a){TranslationCore.checkInterrupted();String n=f.getName();if((n.equalsIgnoreCase("RPG_RT.ldb")||MAP.matcher(n).matches())&&f.isFile()&&!java.nio.file.Files.isSymbolicLink(f.toPath()))out.add(f);}
  return out;
 }
 static File db(File root){for(File f:files(root))if(f.getName().equalsIgnoreCase("RPG_RT.ldb"))return f;return null;}
 static String mapPo(String name){Matcher m=MAP.matcher(name);if(!m.matches())return null;int id=Integer.parseInt(m.group(1));return id>0?String.format(Locale.ROOT,"Map%04d.po",id):null;}
 interface RawConsumer {void row(int id,OfflineSave.Seq seq)throws Exception;}
 static void records(byte[] b,RawConsumer consume)throws Exception{if(b==null)return;OfflineSave.Cursor r=new OfflineSave.Cursor(b);int count=r.number();if(count<0||count>LIMIT)throw new IOException("LCF array count lỗi");
  for(int i=0;i<count;i++){TranslationCore.checkInterrupted();int id=r.number();OfflineSave.Seq seq=OfflineSave.seq(r,false);if(!seq.terminator)throw new IOException("LCF row incomplete");consume.row(id,seq);}
  if(r.p!=b.length)throw new IOException("LCF array trailing data");
 }
 static final class Raw {final String file,context,location;final List<byte[]> lines;Raw(String file,String ctx,String loc,List<byte[]> rows){this.file=file;context=ctx;location=loc;lines=rows;}}
 static void value(List<Raw> out,String ctx,String location,byte[] bytes){if(bytes!=null&&bytes.length>0&&bytes.length<=32768)out.add(new Raw(LDB,ctx,location,Collections.singletonList(bytes)));}
 static final Map<Integer,String> TERMS=terms();
 static Map<Integer,String> terms(){Map<Integer,String> out=new HashMap<>();Object[] entries={
   0x01,"encounter",0x02,"special_combat",0x03,"escape_success",0x04,"escape_failure",0x05,"victory",0x06,"defeat",0x07,"exp_received",0x08,"gold_recieved_a",
   0x09,"gold_recieved_b",0x0A,"item_recieved",0x0B,"attacking",0x0C,"enemy_critical",0x0D,"actor_critical",0x0E,"defending",0x0F,"observing",0x10,"focus",
   0x11,"autodestruction",0x12,"enemy_escape",0x13,"enemy_transform",0x14,"enemy_damaged",0x15,"enemy_undamaged",0x16,"actor_damaged",0x17,"actor_undamaged",0x18,"skill_failure_a",
   0x19,"skill_failure_b",0x1A,"skill_failure_c",0x1B,"dodge",0x1C,"use_item",0x1D,"hp_recovery",0x1E,"parameter_increase",0x1F,"parameter_decrease",0x20,"enemy_hp_absorbed",
   0x21,"actor_hp_absorbed",0x22,"resistance_increase",0x23,"resistance_decrease",0x24,"level_up",0x25,"skill_learned",0x26,"battle_start",0x27,"miss",0x29,"shop_greeting1",
   0x2A,"shop_regreeting1",0x2B,"shop_buy1",0x2C,"shop_sell1",0x2D,"shop_leave1",0x2E,"shop_buy_select1",0x2F,"shop_buy_number1",0x30,"shop_purchased1",0x31,"shop_sell_select1",
   0x32,"shop_sell_number1",0x33,"shop_sold1",0x36,"shop_greeting2",0x37,"shop_regreeting2",0x38,"shop_buy2",0x39,"shop_sell2",0x3A,"shop_leave2",0x3B,"shop_buy_select2",
   0x3C,"shop_buy_number2",0x3D,"shop_purchased2",0x3E,"shop_sell_select2",0x3F,"shop_sell_number2",0x40,"shop_sold2",0x43,"shop_greeting3",0x44,"shop_regreeting3",0x45,"shop_buy3",
   0x46,"shop_sell3",0x47,"shop_leave3",0x48,"shop_buy_select3",0x49,"shop_buy_number3",0x4A,"shop_purchased3",0x4B,"shop_sell_select3",0x4C,"shop_sell_number3",0x4D,"shop_sold3",
   0x50,"inn_a_greeting_1",0x51,"inn_a_greeting_2",0x52,"inn_a_greeting_3",0x53,"inn_a_accept",0x54,"inn_a_cancel",0x55,"inn_b_greeting_1",0x56,"inn_b_greeting_2",0x57,"inn_b_greeting_3",
   0x58,"inn_b_accept",0x59,"inn_b_cancel",0x5C,"possessed_items",0x5D,"equipped_items",0x5F,"gold",0x65,"battle_fight",0x66,"battle_auto",0x67,"battle_escape",
   0x68,"command_attack",0x69,"command_defend",0x6A,"command_item",0x6B,"command_skill",0x6C,"menu_equipment",0x6E,"menu_save",0x70,"menu_quit",0x72,"new_game",
   0x73,"load_game",0x75,"exit_game",0x76,"status",0x77,"row",0x78,"order",0x79,"wait_on",0x7A,"wait_off",0x7B,"level",
   0x7C,"health_points",0x7D,"spirit_points",0x7E,"normal_status",0x7F,"exp_short",0x80,"lvl_short",0x81,"hp_short",0x82,"sp_short",0x83,"sp_cost",
   0x84,"attack",0x85,"defense",0x86,"spirit",0x87,"agility",0x88,"weapon",0x89,"shield",0x8A,"armor",0x8B,"helmet",
   0x8C,"accessory",0x92,"save_game_message",0x93,"load_game_message",0x94,"file",0x97,"exit_game_message",0x98,"yes",0x99,"no",0xA1,"maniac_item_received_a",
   0xA2,"maniac_level_up_a",0xA3,"maniac_level_up_b",0xA4,"maniac_level_up_c",0xA5,"maniac_exp_received_a",0xA6,"maniac_skill_learned_a",0xC8,"easyrpg_item_number_separator",0xC9,"easyrpg_skill_cost_separator",0xCA,"easyrpg_equipment_arrow",
   0xCB,"easyrpg_status_scene_name",0xCC,"easyrpg_status_scene_class",0xCD,"easyrpg_status_scene_title",0xCE,"easyrpg_status_scene_condition",0xCF,"easyrpg_status_scene_front",0xD0,"easyrpg_status_scene_back",0xD1,"easyrpg_order_scene_confirm",0xD2,"easyrpg_order_scene_redo",
   0xD3,"easyrpg_battle2k3_double_attack",0xD4,"easyrpg_battle2k3_defend",0xD5,"easyrpg_battle2k3_observe",0xD6,"easyrpg_battle2k3_charge",0xD7,"easyrpg_battle2k3_selfdestruct",0xD8,"easyrpg_battle2k3_escape",0xD9,"easyrpg_battle2k3_special_combat_back",0xDA,"easyrpg_battle2k3_skill",
   0xDB,"easyrpg_battle2k3_item",
  };for(int i=0;i<entries.length;i+=2)out.put((Integer)entries[i],(String)entries[i+1]);return out;}
 static void dbRows(OfflineSave.Seq root,List<Raw> rows)throws Exception{
  String[] tables={"actors","skills","items","enemies","","","","states"};
  for(int i=0;i<tables.length;i++){String t=tables[i];if(t.isEmpty())continue;final int field=11+i;
   records(root.field(field),(id,row)->{String loc="RPG_RT.ldb/"+t+"/"+id+"/";
    value(rows,t+".name",loc+"name",row.field(1));
    if(field==11){value(rows,t+".title",loc+"title",row.field(2));value(rows,t+".skill_name",loc+"skill_name",row.field(0x43));}
    if(field==12||field==13)value(rows,t+".description",loc+"description",row.field(2));
    if(field==12){value(rows,t+".using_message1",loc+"using_message1",row.field(3));value(rows,t+".using_message2",loc+"using_message2",row.field(4));}
    if(field==18){String[] msg={"message_actor","message_enemy","message_already","message_affected","message_recovery"};for(int j=0;j<msg.length;j++)value(rows,t+"."+msg[j],loc+msg[j],row.field(0x33+j));}
   });
  }
  records(root.field(0x11),(id,row)->value(rows,"attributes.name","RPG_RT.ldb/attributes/"+id+"/name",row.field(1)));
  records(root.field(0x1E),(id,row)->value(rows,"classes.name","RPG_RT.ldb/classes/"+id+"/name",row.field(1)));
  byte[] terms=root.field(0x15);if(terms!=null){OfflineSave.Seq seq=OfflineSave.seq(new OfflineSave.Cursor(terms),true);for(OfflineSave.Chunk f:seq.fields){String name=TERMS.get(f.id);if(name!=null)value(rows,"terms."+name,"RPG_RT.ldb/terms/"+name,f.b);}}
  records(root.field(0x19),(id,row)->eventRows(row.field(0x16),COMMON,"RPG_RT.ldb/common/"+id,rows));
  records(root.field(0x0F),(id,row)->records(row.field(0x0B),(page,p)->eventRows(p.field(0x0C),BATTLE,"RPG_RT.ldb/battle/"+id+"/"+page,rows)));
 }
 static void mapRows(File file,List<Raw> rows)throws Exception{
  String po=mapPo(file.getName());if(po==null)return;
  OfflineSave.Seq map=selectedChunks(file,"LcfMapUnit",Collections.singleton(0x51));
  records(map.field(0x51),(id,event)->records(event.field(5),(page,p)->eventRows(p.field(0x34),po,file.getName()+"/dialogue/"+id+"/"+page,rows)));
 }
 static final class Cmd {int code,indent,option;byte[] text;Cmd(int code,int indent,byte[] text,int option){this.code=code;this.indent=indent;this.text=text;this.option=option;}}
 static void eventRows(byte[] data,String po,String location,List<Raw> rows)throws Exception{
  if(data==null)return;
  OfflineSave.Cursor c=new OfflineSave.Cursor(data);ArrayList<Cmd> cmds=new ArrayList<>();
  boolean ended=false;
  while(c.p<data.length){TranslationCore.checkInterrupted();int code=c.number();if(code==0){ended=true;break;}if(code<0||cmds.size()>=LIMIT)throw new IOException("LCF commands count lỗi");
   int ind=c.number(),len=c.number();byte[] raw=c.take(len);int params=c.number();if(params<0||params>10000||params>data.length-c.p)throw new IOException("LCF command params lỗi");
   int first=0;for(int k=0;k<params;k++){int n=c.number();if(k==0)first=n;}
   cmds.add(new Cmd(code,ind,raw,first));
  }
  if(!ended)throw new IOException("LCF commands thiếu kết thúc");for(;c.p<data.length;c.p++)if(data[c.p]!=0)throw new IOException("LCF commands tail lỗi");
  for(int i=0;i<cmds.size();i++){TranslationCore.checkInterrupted();Cmd cmd=cmds.get(i);ArrayList<byte[]> lines=new ArrayList<>();
   if(cmd.code==MESSAGE){lines.add(cmd.text);int j=i+1;while(j<cmds.size()&&cmds.get(j).code==CONTINUATION){lines.add(cmds.get(j++).text);}if(lines.size()<=4)rows.add(new Raw(po,"",location+"/message/"+i,lines));i=j-1;
   }else if(cmd.code==CHOICE&&i+1<cmds.size()){
    // Match the option group exactly as the Player does, while never changing
    // choice branches. Keep scanning normally so nested messages are captured.
    int indent=cmds.get(i+1).indent;boolean end=false;for(int j=i+1;j<cmds.size()&&j-i<=10000;j++){Cmd option=cmds.get(j);if(option.indent==indent){if(option.code==CHOICE_ITEM&&option.option>=0&&option.option<4)lines.add(option.text);if(option.code==CHOICE_END){end=true;break;}}}
    if(end&&!lines.isEmpty()&&lines.size()<=4)rows.add(new Raw(po,"",location+"/choice/"+i,lines));
   }
  }
 }
 static Charset charsetFor(int page){try{return page==65001?StandardCharsets.UTF_8:page==932?JAPANESE:page==936?Charset.forName("GBK"):page==949?Charset.forName("x-windows-949"):page==950?Charset.forName("Big5"):Charset.forName("windows-"+page);}catch(Exception e){return null;}}
 static Charset iniCharset(File root){
  File[] fs=root.listFiles();if(fs==null)return null;for(File f:fs){if(!f.getName().equalsIgnoreCase("RPG_RT.ini")||!f.isFile()||f.length()>65536||java.nio.file.Files.isSymbolicLink(f.toPath()))continue;
   try{boolean section=false;for(String raw:new String(TranslationCore.bytes(f),StandardCharsets.ISO_8859_1).split("\\r?\\n")){
    String s=raw.trim();if(s.startsWith("[")){section=s.equalsIgnoreCase("[EasyRPG]");continue;}if(section){Matcher m=Pattern.compile("(?i)^Encoding\\s*=\\s*(\\d+)\\s*$").matcher(s);if(m.matches())return charsetFor(Integer.parseInt(m.group(1)));}
   }}catch(Exception ignored){}
  }return null;
 }
 static String decoded(byte[] raw,Charset c){try{return c.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();}catch(CharacterCodingException e){return null;}}
 static Charset guess(File root,List<Raw> rows){
  Charset explicit=iniCharset(root);if(explicit!=null)return explicit;
  int utf=0,utfBad=0,kana=0,kanji=0,jpBad=0,high=0;
  sample: for(Raw r:rows)for(byte[] b:r.lines){boolean nonAscii=false;for(byte x:b)if(x<0){nonAscii=true;break;}if(!nonAscii)continue;high++;
   String a=decoded(b,StandardCharsets.UTF_8);if(a==null)utfBad++;else utf++;
   String j=decoded(b,JAPANESE);if(j==null)jpBad++;else for(int cp:j.codePoints().toArray()){if(cp>=0x3040&&cp<=0x30ff)kana++;else if(cp>=0x3400&&cp<=0x9fff)kanji++;}
   if(high>=1000)break sample;
  }
  if(utf>0&&utfBad==0)return StandardCharsets.UTF_8;
  if(jpBad==0&&(kana>=2||kanji>=4))return JAPANESE;
  return LATIN;
 }
 private static final Set<Integer> DB_TEXT=new HashSet<>(Arrays.asList(11,12,13,14,15,17,18,21,25,30));
 private static final long MAX_LCF=256L*1024*1024, MAX_TEXT=32L*1024*1024;
 private static int number(DataInputStream in)throws IOException{int v=0;for(int i=0;i<5;i++){int b=in.readUnsignedByte();v=(v<<7)|(b&127);if((b&128)==0)return v;}throw new IOException("LCF integer lỗi");}
 // Skip non-text layers/animation/chipset chunks directly from the file;
 // avoid allocating the complete Map/Database only to discard media data.
 static OfflineSave.Seq selectedChunks(File f,String header,Set<Integer> wanted)throws IOException{
  if(f.length()>MAX_LCF)throw new IOException("LCF quá lớn (>256 MB): "+f.getName());
  OfflineSave.Seq out=new OfflineSave.Seq();long kept=0;
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f),65536))){
   int size=number(in);if(size!=header.getBytes(StandardCharsets.UTF_8).length)throw new IOException("Không đúng định dạng "+header);
   byte[] magic=new byte[size];in.readFully(magic);if(!header.equals(new String(magic,StandardCharsets.UTF_8)))throw new IOException("Không đúng định dạng "+header);
   for(int i=0;i<LIMIT;i++){
    TranslationCore.checkInterrupted();in.mark(5);if(in.read()<0)break;in.reset();int id=number(in);if(id==0){out.terminator=true;break;}
    if(i==LIMIT-1)throw new IOException("LCF quá nhiều chunk");int len=number(in);if(id<0||len<0||len>f.length())throw new IOException("Kích thước chunk LCF không hợp lệ");
    if(wanted.contains(id)){
     kept+=len;if(kept>MAX_TEXT)throw new IOException("Chunk thoại LCF vượt giới hạn 32 MB");
     byte[] data=new byte[len];in.readFully(data);out.fields.add(new OfflineSave.Chunk(id,data));
    }else{
     int remaining=len;while(remaining>0){TranslationCore.checkInterrupted();int n=in.skipBytes(remaining);if(n<=0){in.readUnsignedByte();n=1;}remaining-=n;}
    }
   }
  }return out;
 }
 static Charset charset(File root){File db=db(root);if(db!=null)try{return guess(root,read(db));}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}Charset init=iniCharset(root);return init==null?LATIN:init;}
 static List<Raw> read(File f)throws Exception{ArrayList<Raw> rows=new ArrayList<>();if(f.getName().equalsIgnoreCase("RPG_RT.ldb"))dbRows(selectedChunks(f,"LcfDataBase",DB_TEXT),rows);else mapRows(f,rows);return rows;}
 // One directory listing and one database parse per workshop extraction.
 static void extractGame(Game game,TranslationCore.Mapper add,List<String> errors){
  List<File> sources=files(game);File db=null;for(File f:sources)if(f.getName().equalsIgnoreCase("RPG_RT.ldb")){db=f;break;}
  Charset cs=iniCharset(game.root());if(cs==null)cs=LATIN;
  if(db==null)errors.add("EasyRPG: thiếu RPG_RT.ldb. Chọn đúng thư mục gốc của game.");
  else try{List<Raw> rows=read(db);cs=guess(game.root(),rows);extractRows(rows,cs,add);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){errors.add(db.getName()+": "+e.getMessage());}
  boolean map=false;for(File f:sources)if(f!=db&&mapPo(f.getName())!=null){map=true;try{extract(f,cs,add);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){errors.add(f.getName()+": "+e.getMessage());}}
  if(!map)errors.add("EasyRPG: không tìm thấy Map*.lmu chứa hội thoại bản đồ.");
 }
 static boolean clean(String s){if(s==null||s.length()>16384||s.indexOf('\r')>=0||s.indexOf('\n')>=0)return false;for(int i=0;i<s.length();i++){char ch=s.charAt(i);if(ch<32||ch==127||ch=='\ufffd')return false;}return !RAW_CONTROL.contains(s);}
 static void extract(File f,Charset cs,TranslationCore.Mapper add)throws Exception{extractRows(read(f),cs,add);}
 static void extractRows(List<Raw> rows,Charset cs,TranslationCore.Mapper add){
  for(Raw row:rows){TranslationCore.checkInterrupted();ArrayList<String> lines=decode(row,cs);if(lines==null)continue;for(int i=0;i<lines.size();i++){String s=lines.get(i);if(TranslationCore.useful(s))add.map(s,row.location+"/"+(i+1));}}
 }
 static ArrayList<String> decode(Raw row,Charset cs){ArrayList<String> out=new ArrayList<>();for(byte[] raw:row.lines){String s=decoded(raw,cs);if(!clean(s))return null;out.add(s);}return out;}
 static String quoted(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n")+"\"";}
 static class Po{
  StringBuilder body=new StringBuilder(HEADER);final Set<String> keys=new HashSet<>();
  void row(Raw r,Charset cs,Map<String,String> dict){
   ArrayList<String> original=decode(r,cs);if(original==null)return;
   ArrayList<String> translated=new ArrayList<>();
   boolean changed=false;for(String s:original){String t=dict.get(s);if(TranslationCore.valid(s,t)&&clean(t)){translated.add(t);changed|=!s.equals(t);}else translated.add(s);}
   if(!changed)return;String key=String.join("\n",original),val=String.join("\n",translated);
   if(key.isEmpty()||!keys.add(r.context+'\0'+key))return;
   if(body.length()>16*1024*1024)return;
   if(!r.context.isEmpty())body.append("msgctxt ").append(quoted(r.context)).append('\n');
   body.append("msgid ").append(quoted(key)).append("\nmsgstr ").append(quoted(val)).append("\n\n");
  }
  byte[] bytes(){return body.toString().getBytes(StandardCharsets.UTF_8);}
 }
 static final class Plan {
  final File root,db;final Map<String,File> maps=new LinkedHashMap<>();final Map<String,String> dict;Charset cs;final String lang;final File font;final String target;
  Map<String,byte[]> dbPo; // one database parse, all native catalogs
  final Map<String,byte[]> cache=new LinkedHashMap<String,byte[]>(4,.75f,true){protected boolean removeEldestEntry(Map.Entry<String,byte[]> e){return size()>3;}};
  Plan(File root,Map<String,String> dict,String target,File font){this.root=root;this.dict=new HashMap<>(dict);this.target=target;this.font=font;
   File d=null;for(File f:files(root)){if(f.getName().equalsIgnoreCase("RPG_RT.ldb")){if(d==null)d=f;}else{String name=mapPo(f.getName());if(name!=null)maps.putIfAbsent(name.toLowerCase(Locale.ROOT),f);}}
   db=d;String id=LANGUAGE;File language=null;File[] f=root.listFiles();if(f!=null)for(File dir:f)if(dir.getName().equalsIgnoreCase("Language")&&dir.isDirectory()&&!java.nio.file.Files.isSymbolicLink(dir.toPath())){language=dir;break;}
   if(language!=null){Set<String> occupied=new HashSet<>();File[] dirs=language.listFiles();if(dirs!=null)for(File dir:dirs)occupied.add(dir.getName().toLowerCase(Locale.ROOT));for(int i=2;occupied.contains(id.toLowerCase(Locale.ROOT));i++)id=LANGUAGE+"-"+i;}
   lang=id;
  }
  String prefix(){return "Language/"+lang+"/";}
  String languageCode(){if("vi".equals(target))return "vi_VN";if("ja".equals(target))return "ja_JP";if("ko".equals(target))return "ko_KR";if("zh".equals(target)||"zh-CN".equals(target))return "zh_CN";if("zh-TW".equals(target))return "zh_TW";if("ru".equals(target))return "ru_RU";return "en_US";}
  byte[] meta(){return ("[Language]\nName=Yuri ("+target.replaceAll("[^A-Za-z0-9-]","")+")\nCode="+languageCode()+"\nDescription=Yuri VNSVault\n").getBytes(StandardCharsets.UTF_8);}
  String fontName(boolean second){String ext=font!=null&&font.getName().toLowerCase(Locale.ROOT).endsWith(".otf")?".otf":".ttf";return "Font"+(second?"2":"")+ext;}
  JSONObject addIndex(JSONObject root)throws JSONException{
   JSONObject languages=root.optJSONObject("language");if(languages==null)languages=new JSONObject().put("_dirname","Language");
   // Keep the spelling and all pre-existing translations in the original index.
   JSONObject node=new JSONObject().put("_dirname",lang).put("meta.ini","Meta.ini");
   for(String name:Arrays.asList(LDB,COMMON,BATTLE,LMT))node.put(name.toLowerCase(Locale.ROOT),name);
   for(String n:maps.keySet())node.put(n,mapPo(maps.get(n).getName()));
   if(font!=null&&font.isFile()){JSONObject fonts=new JSONObject().put("_dirname","Font").put("font",fontName(false)).put("font2",fontName(true));node.put("font",fonts);}
   languages.put(lang.toLowerCase(Locale.ROOT),node);root.put("language",languages);return root;
  }
  String relative(String path){String[] parts=path.split("/",3);if(parts.length!=3||!parts[0].equalsIgnoreCase("Language")||!parts[1].equalsIgnoreCase(lang))return null;String r=parts[2].toLowerCase(Locale.ROOT);if(r.contains("..")||r.startsWith("/")||r.contains("\\"))return null;return r;}
  File font(String path){String r=relative(path);return r!=null&&(r.equals("font/"+fontName(false).toLowerCase(Locale.ROOT))||r.equals("font/"+fontName(true).toLowerCase(Locale.ROOT)))?font:null;}
  synchronized byte[] resource(String path){String r=relative(path);if(r==null)return null;
   if(r.equals("meta.ini"))return meta();if(r.equals(LMT.toLowerCase(Locale.ROOT)))return new Po().bytes();
   if(Arrays.asList(LDB.toLowerCase(Locale.ROOT),COMMON.toLowerCase(Locale.ROOT),BATTLE.toLowerCase(Locale.ROOT)).contains(r)){prepareDatabase();return dbPo.get(r);}
   File map=maps.get(r);if(map==null)return null;byte[] previous=cache.get(r);if(previous!=null)return previous;
   prepareDatabase();Po po=new Po();try{for(Raw row:read(map))po.row(row,cs,dict);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}
   byte[] b=po.bytes();cache.put(r,b);return b;
  }
  // Called only when the runtime requests a native PO file: parse the LDB
  // once, use the same rows for encoding inference and for all three PO files.
  private void prepareDatabase(){if(dbPo!=null)return;Map<String,Po> builders=new HashMap<>();for(String f:Arrays.asList(LDB,COMMON,BATTLE))builders.put(f,new Po());
   cs=iniCharset(root);if(cs==null)cs=LATIN;
   if(db!=null)try{List<Raw> rows=read(db);cs=guess(root,rows);for(Raw row:rows){Po po=builders.get(row.file);if(po!=null)po.row(row,cs,dict);}}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){android.util.Log.w("YuriEasyRPG","Cannot read database translation",e);}
   dbPo=new HashMap<>();for(Map.Entry<String,Po> e:builders.entrySet())dbPo.put(e.getKey().toLowerCase(Locale.ROOT),e.getValue().bytes());
  }
  void writeZip(File dest)throws IOException{try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(dest))){ArrayList<String> entries=new ArrayList<>(Arrays.asList("Meta.ini",LDB,COMMON,BATTLE,LMT));for(File f:maps.values())entries.add(mapPo(f.getName()));
    for(String file:entries){TranslationCore.checkInterrupted();String path=prefix()+file;byte[] b=resource(path);if(b==null)continue;z.putNextEntry(new ZipEntry(path));z.write(b);z.closeEntry();}
   }}
 }
}
