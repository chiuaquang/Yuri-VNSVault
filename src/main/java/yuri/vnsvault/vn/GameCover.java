package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.InflaterInputStream;
import org.json.JSONObject;

/** Best-effort local artwork, without executing game scripts or modifying game assets. */
final class GameCover {
 private static final int MAX_IMAGE = 24 * 1024 * 1024, MAX_PICKLE = 16 * 1024 * 1024;
 private static final String[] EXT = {".png",".webp",".jpg",".jpeg",".gif",".bmp"};
 private static final String[] EXPLICIT = {"cover","poster","banner","thumbnail","folder"};
 private static final String[] REN = {"game/gui/main_menu","game/images/cover","game/images/title","game/gui/title","game/main_menu","game/images/title_screen","game/images/mainmenu","game/images/main_menu","game/gui/main_menu_background","game/gui/mainmenu","game/gui/title_bg","game/gui/window_icon","game/icon","game/images/icon"};
 static boolean valid(String path){return path!=null&&!path.isEmpty()&&image(new File(path));}
 private static boolean image(File f){
  if(!f.isFile()||f.length()<8||f.length()>MAX_IMAGE)return false;
  try(InputStream in=new FileInputStream(f)){byte[] b=new byte[16];int n=in.read(b);return n>=8&&extension(b)!=null;}catch(Exception e){return false;}
 }
 private static String extension(byte[] b){
  if(b.length<8)return null;
  if((b[0]&255)==137&&b[1]=='P'&&b[2]=='N'&&b[3]=='G'&&b[4]==13&&b[5]==10&&b[6]==26&&b[7]==10)return ".png";
  if((b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255)return ".jpg";
  if(b.length>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P')return ".webp";
  if(b[0]=='G'&&b[1]=='I'&&b[2]=='F'&&b[3]=='8')return ".gif";
  if(b[0]=='B'&&b[1]=='M')return ".bmp";
  return null;
 }
 private static boolean relative(String p){return p!=null&&!p.startsWith("/")&&!p.startsWith("\\")&&!p.contains(":")&&!p.contains("\\")&&!Arrays.asList(p.split("/")).contains("..");}
 private static File exact(Game.Probe p,String name){if(!relative(name))return null;File f=p.find(name);return f!=null&&image(f)?f:null;}
 private static File candidate(Game.Probe p,String name){File f=exact(p,name);if(f!=null)return f;for(String ext:EXT){f=exact(p,name+ext);if(f!=null)return f;}return null;}
 private static File first(Game.Probe p,String... names){for(String n:names){File f=candidate(p,n);if(f!=null)return f;}return null;}
 private static String small(File f,int limit)throws IOException{
  try(InputStream in=new FileInputStream(f)){return new String(readBound(in,limit),StandardCharsets.UTF_8);}
 }
 private static byte[] readBound(InputStream in,int limit)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
  while((n=in.read(b))!=-1){if(n>limit-out.size())throw new IOException("data too large");out.write(b,0,n);}return out.toByteArray();
 }
 private static final Pattern REN_MENU=Pattern.compile("(?m)^\\s*(?:define|default)?\\s*gui\\.main_menu_background\\s*=\\s*(['\"])([^'\"\\r\\n]+)\\1");
 private static final Pattern REN_ICON=Pattern.compile("(?m)^\\s*(?:define|default)?\\s*config\\.window_icon\\s*=\\s*(['\"])([^'\"\\r\\n]+)\\1");
 private static File renDeclared(Game.Probe p,Pattern pattern){
  for(String script:new String[]{"game/gui.rpy","game/options.rpy","game/screens.rpy","game/script.rpy"}){
   File f=p.find(script);if(f==null||!f.isFile())continue;
   try{Matcher m=pattern.matcher(small(f,1024*1024));while(m.find()){File img=exact(p,"game/"+m.group(2));if(img!=null)return img;}}catch(IOException ignored){}
  }return null;
 }
 static File findLoose(Game g){
  if(g.packedAsar())return null; // Do not scan unrelated files beside a directly linked ASAR.
  try{
   Game.Probe p=new Game.Probe(g.root()); File f;
   for(String prefix:new String[]{"","www/","game/","game/gui/","game/images/"})for(String name:EXPLICIT){f=candidate(p,prefix+name);if(f!=null)return f;}
   if(g.engine.startsWith("Ren'Py")){
    f=renDeclared(p,REN_MENU);if(f!=null)return f;
    f=first(p,REN);if(f!=null)return f;
    f=renDeclared(p,REN_ICON);if(f!=null)return f;
   }else if(g.engine.startsWith("RPG Maker M")){
    for(String prefix:new String[]{"","www/"})try{
     File sys=p.find(prefix+"data/System.json");
     if(sys!=null&&sys.isFile()){
      String name=new JSONObject(small(sys,2*1024*1024)).optString("title1Name");
      if(!name.isEmpty()&&relative(name)){f=candidate(p,prefix+"img/titles1/"+name);if(f!=null)return f;}
     }
    }catch(Exception ignored){}
   }else if(Game.rgss(g.engine)||g.engine.equals("RPG Maker 2000/2003")){
    for(String folder:new String[]{"Graphics/Titles","Graphics/Titles1","Title"}){
     f=first(p,folder+"/Title",folder+"/title1",folder+"/main_menu");if(f!=null)return f;
     File dir=p.find(folder);File[] files=dir==null?null:dir.listFiles();if(files!=null&&files.length<=4096){
      Arrays.sort(files,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
      for(File child:files){f=exact(p,folder+"/"+child.getName());if(f!=null)return f;}
     }
    }
   }else if(g.engine.equals("TyranoScript")){
    for(String prefix:new String[]{"","www/"}){f=first(p,prefix+"data/bgimage/title",prefix+"data/bgimage/main_menu",prefix+"data/image/title",prefix+"data/system/title");if(f!=null)return f;}
   }
   return first(p,"title","main_menu","www/title","www/main_menu","www/icon/icon","icon/icon","icon","game/icon","game/gui/window_icon","game/window_icon","game/gui/icon");
  }catch(Exception ignored){return null;}
 }
 static boolean refresh(Game g,File cacheDir){
  if(valid(g.cover))return false;
  File f=findLoose(g);
  if(f!=null){g.cover=f.getAbsolutePath();return true;}
  if(g.packedAsar())try{f=asarCover(g,cacheDir);if(f!=null){g.cover=f.getAbsolutePath();return true;}}catch(Exception ignored){}
  if(g.engine.startsWith("Ren'Py")&&!g.engine.equals("Ren'Py Web"))try{
   f=archiveCover(g,cacheDir);if(f!=null){g.cover=f.getAbsolutePath();return true;}
  }catch(Exception ignored){}
  return false;
 }
 // Only cache one validated cover in app-private storage, never unpack the game.
 private static File asarCover(Game game,File cacheDir)throws Exception{
  Asar.Reader reader=Asar.open(game);List<Asar.Entry> candidates=new ArrayList<>();
  for(Asar.Entry e:reader.layout.entries)if(e.name.startsWith(reader.layout.webPrefix)&&rank(e.name)>0&&e.size>=8&&e.size<=MAX_IMAGE)candidates.add(e);
  candidates.sort(Comparator.<Asar.Entry>comparingInt(e->rank(e.name)).reversed().thenComparing(e->e.name));
  int tried=0;for(Asar.Entry e:candidates){if(tried++>=16)break;
   try(InputStream in=reader.open(e,0,e.size)){
    byte[] data=readBound(in,MAX_IMAGE);String ext=extension(data);if(ext==null)continue;
    if(!cacheDir.isDirectory()&&!cacheDir.mkdirs())return null;
    String id=game.id!=null&&game.id.matches("[A-Za-z0-9_-]{1,80}")?game.id:UUID.randomUUID().toString();
    File target=new File(cacheDir,id+"-auto"+ext),tmp=File.createTempFile("cover-",".tmp",cacheDir);
    try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);}if(!tmp.renameTo(target))return null;return target;}finally{tmp.delete();}
   }catch(IOException ignored){}
  }return null;
 }
 private static int rank(String path){
  String s=path.toLowerCase(Locale.ROOT).replace('\\','/');
  if(!relative(s))return 0;
  int i=s.lastIndexOf('.');if(i<0||!Arrays.asList(EXT).contains(s.substring(i)))return 0;
  String stem=s.substring(0,i),base=stem.substring(stem.lastIndexOf('/')+1);
  if(base.equals("cover")||base.equals("poster"))return 100;
  if(stem.endsWith("gui/main_menu")||base.equals("main_menu")||base.equals("mainmenu")||base.equals("main_menu_background")||base.equals("menu_bg"))return 90;
  if(base.equals("title")||base.equals("title_screen")||base.equals("title_bg")||base.equals("title_background"))return 80;
  if(base.equals("banner")||base.equals("thumbnail"))return 70;
  if(stem.endsWith("gui/window_icon")||base.equals("window_icon"))return 60;
  if(base.equals("icon"))return 50;return 0;
 }
 private static final class Art {
  File archive; long offset,length; byte[] prefix; int score;
  Art(File a,long o,long n,byte[] p,int r){archive=a;offset=o;length=n;prefix=p;score=r;}
 }
 private static File archiveCover(Game game,File cacheDir)throws IOException{
  Game.Probe p=new Game.Probe(game.root());File dir=p.find("game");File[] files=dir==null?null:dir.listFiles();if(files==null||files.length>8192)return null;
  Arrays.sort(files,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));List<Art> arts=new ArrayList<>();int scanned=0;
  for(File file:files){if(!file.getName().toLowerCase(Locale.ROOT).endsWith(".rpa")||scanned++>=16)continue;
   File safe=p.find("game/"+file.getName());if(safe==null||!safe.isFile())continue;
   try{rpa(safe,arts);}catch(IOException|RuntimeException ignored){}
  }
  arts.sort((a,b)->Integer.compare(b.score,a.score));
  for(Art a:arts){try(RandomAccessFile in=new RandomAccessFile(a.archive,"r")){
   byte[] data=new byte[(int)a.length+a.prefix.length];System.arraycopy(a.prefix,0,data,0,a.prefix.length);in.seek(a.offset);in.readFully(data,a.prefix.length,(int)a.length);
   String ext=extension(data);if(ext==null)continue;
   if(!cacheDir.isDirectory()&&!cacheDir.mkdirs())return null;
   String id=game.id!=null&&game.id.matches("[A-Za-z0-9_-]{1,80}")?game.id:UUID.randomUUID().toString();
   File target=new File(cacheDir,id+"-auto"+ext),tmp=File.createTempFile("cover-",".tmp",cacheDir);
   try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(data);}if(!tmp.renameTo(target))return null;return target;}finally{tmp.delete();}
  }catch(IOException ignored){}}
  return null;
 }
 @SuppressWarnings("unchecked")
 private static void rpa(File file,List<Art> arts)throws IOException{
  try(RandomAccessFile in=new RandomAccessFile(file,"r")){
   StringBuilder h=new StringBuilder();int c;while((c=in.read())!=-1&&c!='\n'&&h.length()<80)h.append((char)c);
   if(c!='\n')return;String[] parts=h.toString().trim().split(" +");if(parts.length<2)return;
   boolean v3=parts[0].equals("RPA-3.0");if(!v3&&!parts[0].equals("RPA-2.0")||v3&&parts.length!=3)return;
   long offset=Long.parseUnsignedLong(parts[1],16),key=v3?Long.parseUnsignedLong(parts[2],16):0,header=in.getFilePointer();
   if(offset<header||offset>=in.length()||in.length()-offset>MAX_PICKLE)return;
   byte[] compressed=new byte[(int)(in.length()-offset)];in.seek(offset);in.readFully(compressed);
   Object obj;try(InputStream z=new InflaterInputStream(new ByteArrayInputStream(compressed))){obj=new Pickle(readBound(z,MAX_PICKLE)).parse();}
   if(!(obj instanceof Map))return;
   for(Map.Entry<?,?> ent:((Map<?,?>)obj).entrySet()){
    String name=Pickle.str(ent.getKey());int score=rank(name);if(score==0||!(ent.getValue() instanceof List))continue;
    List<?> list=(List<?>)ent.getValue();if(list.size()!=1||!(list.get(0) instanceof Object[]))continue;
    Object[] t=(Object[])list.get(0);if(t.length<2||!(t[0] instanceof Long)||!(t[1] instanceof Long))continue;
    long pos=(Long)t[0]^key,len=(Long)t[1]^key;byte[] prefix=t.length>2?Pickle.bytes(t[2]):new byte[0];
    if(prefix==null||len<0||len>MAX_IMAGE-prefix.length||pos<header||pos>offset||len>offset-pos)continue;
    if(arts.size()<256)arts.add(new Art(file,pos,len,prefix,score));
   }
  }
 }
 /** Limited data-only pickle reader. No class loading, application callbacks or object construction. */
 private static final class Pickle {
  final byte[] b;int i;final List<Object> s=new ArrayList<>();final Map<Integer,Object> memo=new HashMap<>();static final Object MARK=new Object();
  Pickle(byte[] data){b=data;}
  int u()throws IOException{if(i>=b.length)throw new EOFException();return b[i++]&255;}
  long le(int n)throws IOException{long v=0;for(int j=0;j<n;j++)v|=(long)u()<<(8*j);return v;}
  byte[] raw(long n)throws IOException{if(n<0||n>1024*1024||n>b.length-i)throw new IOException("pickle size");byte[] value=Arrays.copyOfRange(b,i,i+(int)n);i+=(int)n;return value;}
  String line()throws IOException{int start=i;while(u()!=10){if(i-start>1024*1024)throw new IOException("pickle line");}return new String(b,start,i-start-1,StandardCharsets.ISO_8859_1);}
  void push(Object o)throws IOException{if(s.size()>=100000)throw new IOException("stack");s.add(o);}
  Object pop()throws IOException{if(s.isEmpty())throw new IOException("stack");return s.remove(s.size()-1);}
  Object top()throws IOException{if(s.isEmpty())throw new IOException("stack");return s.get(s.size()-1);}
  List<Object> marked()throws IOException{int j=s.lastIndexOf(MARK);if(j<0)throw new IOException("mark");List<Object> result=new ArrayList<>(s.subList(j+1,s.size()));s.subList(j,s.size()).clear();return result;}
  void put(int key)throws IOException{if(memo.size()>200000||key<0||key>500000)throw new IOException("memo");memo.put(key,top());}
  void get(int key)throws IOException{if(!memo.containsKey(key))throw new IOException("memo");push(memo.get(key));}
  static String str(Object o){return o instanceof String?(String)o:o instanceof byte[]?new String((byte[])o,StandardCharsets.UTF_8):"";}
  static byte[] bytes(Object o){return o instanceof byte[]?(byte[])o:o instanceof String?((String)o).getBytes(StandardCharsets.ISO_8859_1):o==null?new byte[0]:null;}
  @SuppressWarnings("unchecked") Object parse()throws IOException{
   int operations=0;while(i<b.length&&operations++<2000000){
    int op=u();switch(op){
     case 0x80:u();break;case 0x95:long frame=le(8);if(frame<0||frame>b.length-i)throw new IOException("frame");break;
     case '.':return pop();case '(':push(MARK);break;case 'N':push(null);break;
     case '}':push(new LinkedHashMap<Object,Object>());break;case ']':push(new ArrayList<Object>());break;case ')':push(new Object[0]);break;
     case 'X':push(new String(raw(le(4)),StandardCharsets.UTF_8));break;case 0x8c:push(new String(raw(u()),StandardCharsets.UTF_8));break;case 0x8d:push(new String(raw(le(8)),StandardCharsets.UTF_8));break;
     case 'T':case 'B':push(raw(le(4)));break;case 'U':case 'C':push(raw(u()));break;case 0x8e:push(raw(le(8)));break;
     case 'K':push((long)u());break;case 'M':push(le(2));break;case 'J':push((long)(int)le(4));break;
     case 0x8a:case 0x8b:{long n=op==0x8a?u():le(4);if(n>8)throw new IOException("long");long l=le((int)n);if(n>0&&n<8&&(l&(1L<<(n*8-1)))!=0)l|=(-1L)<<(n*8);push(l);break;}
     case 'I':push(Long.parseLong(line()));break;
     case 0x85:{Object a=pop();push(new Object[]{a});break;}case 0x86:{Object z=pop(),a=pop();push(new Object[]{a,z});break;}case 0x87:{Object c=pop(),z=pop(),a=pop();push(new Object[]{a,z,c});break;}
     case 't':push(marked().toArray());break;
     case 'a':{Object value=pop();((List<Object>)top()).add(value);break;}
     case 'e':{List<Object> m=marked();((List<Object>)top()).addAll(m);break;}
     case 's':{Object value=pop(),key=pop();if(!(key instanceof String)&&!(key instanceof byte[]))throw new IOException("dict key");((Map<Object,Object>)top()).put(key,value);break;}
     case 'u':{List<Object> m=marked();if(m.size()%2!=0)throw new IOException("dict");Map<Object,Object> map=(Map<Object,Object>)top();for(int j=0;j<m.size();j+=2){Object key=m.get(j);if(!(key instanceof String)&&!(key instanceof byte[]))throw new IOException("dict key");map.put(key,m.get(j+1));}break;}
     case 'q':put(u());break;case 'r':put((int)le(4));break;case 0x94:put(memo.size());break;case 'h':get(u());break;case 'j':get((int)le(4));break;
     case 'c':{String global=line()+"."+line();if(!global.equals("_codecs.encode")&&!global.equals("__builtin__.bytes")&&!global.equals("builtins.bytes"))throw new IOException("global");push(global);break;}
     case 'R':{Object args=pop(),fn=pop();if(!(args instanceof Object[]))throw new IOException("reduce");Object[] arr=(Object[])args;
      if("_codecs.encode".equals(fn)&&arr.length==2&&"latin1".equals(str(arr[1]))&&arr[0] instanceof String)push(bytes(arr[0]));
      else if(("__builtin__.bytes".equals(fn)||"builtins.bytes".equals(fn))&&arr.length==0)push(new byte[0]);else throw new IOException("reduce");break;}
     default:throw new IOException("unsupported pickle opcode "+op);
    }
   }throw new IOException("incomplete pickle");
  }
 }
}
