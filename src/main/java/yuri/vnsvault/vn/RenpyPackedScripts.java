package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.InflaterInputStream;

/** Read only Ren'Py script records, including RPA indexes and RPYC ASTs.
 * Pickle is interpreted as inert data; no Python VM, reflection, imports,
 * callable invocation, extraction to disk, or execution of game code. */
final class RenpyPackedScripts {
 static final int LIMIT=32*1024*1024, MAX_FILES=20000;
 static final byte[] RPC="RENPY RPC2".getBytes(StandardCharsets.US_ASCII);
 static byte[] inflate(byte[] b,int start,int len)throws IOException{
  if(start<0||len<0||start>b.length||len>b.length-start)throw new IOException("Kích thước script sai");
  try(InputStream in=new InflaterInputStream(new ByteArrayInputStream(b,start,len));ByteArrayOutputStream o=new ByteArrayOutputStream()){
   byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1){TranslationCore.checkInterrupted();if(n>LIMIT-o.size())throw new IOException("Script giải nén quá lớn");o.write(buf,0,n);}return o.toByteArray();
  }
 }
 static long le(byte[] b,int i){return (b[i]&255L)|((b[i+1]&255L)<<8)|((b[i+2]&255L)<<16)|((b[i+3]&255L)<<24);}
 static byte[] pickleData(byte[] b)throws IOException{
  boolean rpc=b.length>=RPC.length;
  for(int i=0;rpc&&i<RPC.length;i++)rpc=b[i]==RPC[i];
  if(!rpc)return inflate(b,0,b.length);
  int first=-1,firstLen=0;
  for(int i=RPC.length;i+12<=b.length&&i<1024;i+=12){long slot=le(b,i),offset=le(b,i+4),size=le(b,i+8);
   if(slot==0)break;if(offset<34||offset>b.length||size>b.length-offset)throw new IOException("Bảng RPYC sai");
   if(slot==1){first=(int)offset;firstLen=(int)size;}
  }
  if(first<0)throw new IOException("Không có AST RPYC");return inflate(b,first,firstLen);
 }
 static final class Global {final String name;Global(String n){name=n;}}
 static final class Node {
  final String kind;final Object args;Object state;List<Object> items;Map<Object,Object> entries;
  Node(String k,Object a){kind=k;args=a;}
 }

 static final class Reader {
  static final Object MARK=new Object();final byte[] b;int p,containerEntries;final ArrayList<Object> s=new ArrayList<>();final Map<Integer,Object> memo=new HashMap<>();
  Reader(byte[] b){this.b=b;}
  IOException bad(){return new IOException("Dữ liệu pickle không hợp lệ tại "+p);}
  int u()throws IOException{if(p==b.length)throw bad();return b[p++]&255;}
  long num(int n)throws IOException{long v=0;for(int i=0;i<n;i++)v|=(long)u()<<(8*i);return v;}
  byte[] bytes(long n)throws IOException{if(n<0||n>LIMIT||n>b.length-p)throw bad();byte[] r=Arrays.copyOfRange(b,p,p+(int)n);p+=(int)n;return r;}
  String line()throws IOException{int start=p;while(u()!=10)if(p-start>1024*1024)throw bad();return new String(b,start,p-start-1,StandardCharsets.ISO_8859_1);}
  void push(Object a)throws IOException{if(s.size()>200000)throw bad();s.add(a);}
  Object pop()throws IOException{if(s.isEmpty())throw bad();return s.remove(s.size()-1);}
  Object top()throws IOException{if(s.isEmpty())throw bad();return s.get(s.size()-1);}
  // REDUCE may copy a memoized collection many times. Bound expanded item
  // count too, rather than just compressed bytes/opcode count.
  void charge(int count)throws IOException{if(count<0||count>2000000-containerEntries)throw bad();int old=containerEntries;containerEntries+=count;if((old>>>12)!=(containerEntries>>>12))TranslationCore.checkInterrupted();}
  List<Object> marked()throws IOException{int i=s.lastIndexOf(MARK);if(i<0)throw bad();charge(s.size()-i-1);List<Object> m=new ArrayList<>(s.subList(i+1,s.size()));s.subList(i,s.size()).clear();return m;}
  void put(int i)throws IOException{if(i<0||i>1000000||memo.size()>1000000)throw bad();memo.put(i,top());}
  void get(int i)throws IOException{if(!memo.containsKey(i))throw bad();push(memo.get(i));}
  @SuppressWarnings("unchecked") void add(Object a,Object v)throws IOException{
   charge(1);if(a instanceof List)((List<Object>)a).add(v);
   else if(a instanceof Node){Node n=(Node)a;if(n.items==null)n.items=new ArrayList<>();n.items.add(v);}
   else throw bad();
  }
  @SuppressWarnings("unchecked") void set(Object a,Object k,Object v)throws IOException{
   charge(1);Map<Object,Object> m;
   if(a instanceof Map)m=(Map<Object,Object>)a;
   else if(a instanceof Node){Node n=(Node)a;if(n.entries==null)n.entries=new LinkedHashMap<>();m=n.entries;}
   else throw bad();
   // Object keys are not evaluated, nor are recursive structures hashed.
   if(k instanceof String||k instanceof Number||k instanceof Boolean||k instanceof byte[]||k instanceof Global||k instanceof Node||k instanceof Object[]||k==null)m.put(k,v);
  }
  boolean listKind(String k){return k.equals("builtins.list")||k.equals("__builtin__.list")||k.equals("builtins.set")||k.equals("__builtin__.set")||k.equals("builtins.frozenset")||k.equals("__builtin__.frozenset")||k.endsWith(".RevertableList")||k.endsWith(".RevertableSet");}
  boolean mapKind(String k){return k.equals("builtins.dict")||k.equals("__builtin__.dict")||k.equals("collections.OrderedDict")||k.equals("collections.defaultdict")||k.equals("collections.Counter")||k.endsWith(".RevertableDict");}
  void listData(Object target,Object value)throws IOException{for(Object v:array(value))add(target,v);}
  void mapData(Object target,Object value)throws IOException{
   if(value instanceof Map){for(Map.Entry<?,?> e:((Map<?,?>)value).entrySet())set(target,e.getKey(),e.getValue());}
   else for(Object v:array(value)){charge(1);List<?> pair=array(v);if(pair.size()==2)set(target,pair.get(0),pair.get(1));}
  }
  Object[] tuple(Object x)throws IOException{if(!(x instanceof Object[]))throw bad();return (Object[])x;}
  String global(Object a){return a instanceof Global?((Global)a).name:"";}
  Object construct(Object cls,Object args)throws IOException{
   String kind=global(cls);Object[] a=tuple(args);
   if(kind.equals("_codecs.encode")&&a.length==2&&a[0] instanceof String&&"latin1".equals(str(a[1])))return ((String)a[0]).getBytes(StandardCharsets.ISO_8859_1);
   if((kind.equals("builtins.bytes")||kind.equals("__builtin__.bytes"))&&a.length==0)return new byte[0];
   // Python 2 and 3 use REDUCE/NEWOBJ followed by APPENDS/SETITEMS for
   // containers, including OrderedDict and custom screen objects. Keep their
   // contents as inert records; never call constructors, factories or setters.
   if((kind.equals("copy_reg._reconstructor")||kind.equals("copyreg._reconstructor"))&&a.length>0){
    Node n=new Node(global(a[0]),args);
    if(a.length>2){String base=global(a[1]);if(listKind(base))listData(n,a[2]);else if(mapKind(base))mapData(n,a[2]);}
    return n;
   }
   if(listKind(kind)){List<Object> result=new ArrayList<>();if(a.length>0)listData(result,a[0]);return result;}
   if(mapKind(kind)){Map<Object,Object> result=new LinkedHashMap<>();int data=kind.equals("collections.defaultdict")?1:0;if(a.length>data)mapData(result,a[data]);return result;}
   return new Node(kind,args);
  }
  Object read()throws IOException{
   int ops=0;
   while(p<b.length&&++ops<4000000){if((ops&4095)==0)TranslationCore.checkInterrupted();int op=u();switch(op){
    case 0x80:if(u()>5)throw bad();break;case 0x95:{long n=num(8);if(n<0||n>b.length-p)throw bad();break;}
    case '.':return pop();case '(':push(MARK);break;case 'N':push(null);break;case 0x88:push(Boolean.TRUE);break;case 0x89:push(Boolean.FALSE);break;
    case '}':push(new LinkedHashMap<Object,Object>());break;case ']':push(new ArrayList<Object>());break;case ')':push(new Object[0]);break;
    case 'X':push(new String(bytes(num(4)),StandardCharsets.UTF_8));break;case 0x8c:push(new String(bytes(u()),StandardCharsets.UTF_8));break;case 0x8d:push(new String(bytes(num(8)),StandardCharsets.UTF_8));break;
    case 'T':case 'B':push(bytes(num(4)));break;case 'U':case 'C':push(bytes(u()));break;case 0x8e:case 0x96:push(bytes(num(8)));break;
    case 'K':push((long)u());break;case 'M':push(num(2));break;case 'J':push((long)(int)num(4));break;
    case 0x8a:case 0x8b:{long n=op==0x8a?u():num(4);if(n>8){bytes(n);push(0L);break;}long v=num((int)n);if(n>0&&n<8&&(v&(1L<<(n*8-1)))!=0)v|=(-1L)<<(n*8);push(v);break;}
    case 'I':case 'L':{String n=line().replaceFirst("L$","");try{push(Long.parseLong(n));}catch(NumberFormatException e){push(0L);}break;}
    case 'G':num(8);push(0L);break;case 'F':line();push(0L);break;
    case 'V':push(line());break;case 'S':{String v=line();if(v.length()<2)throw bad();push(RenpyLocalization.decode(v.substring(1,v.length()-1)));break;}
    case 0x85:push(new Object[]{pop()});break;case 0x86:{Object z=pop(),a=pop();push(new Object[]{a,z});break;}case 0x87:{Object z=pop(),a=pop(),c=pop();push(new Object[]{c,a,z});break;}
    case 't':push(marked().toArray());break;case 'l':push(marked());break;
    case 'd':{List<Object> m=marked();if(m.size()%2!=0)throw bad();Map<Object,Object> d=new LinkedHashMap<>();for(int j=0;j<m.size();j+=2)set(d,m.get(j),m.get(j+1));push(d);break;}
    case 'a':{Object v=pop();add(top(),v);break;}case 'e':{List<Object> m=marked();for(Object v:m)add(top(),v);break;}
    case 's':{Object v=pop(),k=pop();set(top(),k,v);break;}case 'u':{List<Object> m=marked();if(m.size()%2!=0)throw bad();for(int j=0;j<m.size();j+=2)set(top(),m.get(j),m.get(j+1));break;}
    case 'q':put(u());break;case 'r':put((int)num(4));break;case 0x94:put(memo.size());break;case 'p':put(Integer.parseInt(line()));break;case 'h':get(u());break;case 'j':get((int)num(4));break;case 'g':get(Integer.parseInt(line()));break;
    case 'c':push(new Global(line()+"."+line()));break;case 0x93:{Object name=pop(),mod=pop();push(new Global(str(mod)+"."+str(name)));break;}
    case 'R':case 0x81:{Object a=pop(),cls=pop();push(construct(cls,a));break;}
    case 0x92:{pop();Object a=pop(),cls=pop();push(construct(cls,a));break;}
    case 'b':{Object state=pop(),node=top();if(node instanceof Node)((Node)node).state=state;break;}
    case 'i':{String k=line()+"."+line();push(new Node(k,marked().toArray()));break;}
    case 'o':{List<Object> m=marked();if(m.isEmpty())throw bad();push(new Node(global(m.remove(0)),m.toArray()));break;}
    case '0':pop();break;case '1':marked();break;case '2':push(top());break;
    case 0x8f:push(new ArrayList<Object>());break;case 0x90:{List<Object> m=marked();for(Object v:m)add(top(),v);break;}case 0x91:push(marked().toArray());break;
    default:throw new IOException("Opcode pickle chưa hỗ trợ: "+op);
   }}throw bad();
  }
 }
 static String str(Object o){return o instanceof String?(String)o:o instanceof byte[]?new String((byte[])o,StandardCharsets.UTF_8):"";}
 static byte[] prefix(Object o)throws IOException{if(o==null)return new byte[0];if(o instanceof byte[])return (byte[])o;if(o instanceof String)return ((String)o).getBytes(StandardCharsets.ISO_8859_1);throw new IOException("Prefix RPA sai");}
 static Object field(Node n,String k){return lookup(n.state,k);}
 static Object lookup(Object state,String k){if(state instanceof Map){Map<?,?> m=(Map<?,?>)state;Object x=m.get(k);if(x!=null)return x;for(Map.Entry<?,?> e:m.entrySet())if(k.equals(str(e.getKey())))return e.getValue();}else if(state instanceof Object[]){for(Object x:(Object[])state){if(x instanceof Map||x instanceof Node){Object f=lookup(x,k);if(f!=null)return f;}}}else if(state instanceof Node){Node n=(Node)state;if(n.entries!=null)return lookup(n.entries,k);}return null;}
 static List<?> array(Object o){return o instanceof List?(List<?>)o:o instanceof Object[]?Arrays.asList((Object[])o):o instanceof Node&&((Node)o).items!=null?((Node)o).items:Collections.emptyList();}
 static String expr(Object o){
  if(o instanceof Node){Node n=(Node)o;if(n.kind.endsWith(".PyExpr")){List<?> a=array(n.args);return a.isEmpty()?"":str(a.get(0));}}
  return str(o);
 }
 static String quoted(String s){s=s.trim();if(s.startsWith("_(")&&s.endsWith(")"))s=s.substring(2,s.length()-1).trim();if(s.length()>1&&(s.charAt(0)=='u'||s.charAt(0)=='U'))s=s.substring(1);if(s.length()<2||!(s.charAt(0)=='"'||s.charAt(0)=='\'')||s.charAt(s.length()-1)!=s.charAt(0))return "";
  MatcherHelper check=new MatcherHelper(s);return check.valid?RenpyLocalization.decode(s.substring(1,s.length()-1)):"";}
 static final class MatcherHelper {final boolean valid;MatcherHelper(String s){valid=RenpyLocalization.QUOTE.matcher(s).matches();}}
 static void row(TranslationCore.Catalog c,String t,String context){if(c.context.size()<200000&&TranslationCore.safeSource(t,context))c.context.putIfAbsent(t,context);}
 /** Verified native ID and simple say shape. Do not reconstruct Python,
  * arbitrary expressions, attributes, arguments or multi-command blocks. */
 static final class DialogueRef {
  final String path,id,text,who,transition; final boolean interact;
  DialogueRef(String p,String i,String t,String w,String x,boolean n){path=p;id=i;text=t;who=w;transition=x;interact=n;}
  String statement(String translated){return "    "+(who.isEmpty()?"":who+" ")+"\""+RenpyLocalization.encode(translated,'"')+"\""+(interact?"":" nointeract")+(transition.isEmpty()?"":" with "+transition)+"\n";}
 }
 static final class StringRef {
  final String path,old,text;
  StringRef(String p,String o,String t){path=p;old=o;text=t;}
 }
 static boolean empty(Object o){return o==null||o instanceof List&&((List<?>)o).isEmpty()||o instanceof Object[]&&((Object[])o).length==0||o instanceof String&&((String)o).isEmpty();}
 static boolean safeName(String s){return s.matches("[A-Za-z_][A-Za-z0-9_.]*");}
 static void dialogue(TranslationCore.Catalog c,Node translate,Node say,String path,String context){
  Object speaker=field(say,"who");if(speaker!=null&&!(speaker instanceof String)&&!(speaker instanceof byte[]))return;
  String id=str(field(translate,"identifier")),text=str(field(say,"what")),who=str(speaker);
  if(!id.matches("[A-Za-z_][A-Za-z0-9_]*")||!TranslationCore.safeSource(text,context)||!who.isEmpty()&&!safeName(who)&&!RenpyLocalization.QUOTE.matcher(who).matches())return;
  if(!empty(field(say,"attributes"))||!empty(field(say,"temporary_attributes"))||!empty(field(say,"arguments"))||!empty(field(say,"atl")))return;
  if(say!=translate&&!empty(field(say,"identifier"))||Boolean.TRUE.equals(field(say,"explicit_identifier")))return;
  Object transitionValue=field(say,"with_");String transition=expr(transitionValue);if(transitionValue!=null&&(transition.isEmpty()||!safeName(transition)))return;
  Object interact=field(say,"interact");if(interact!=null&&!(interact instanceof Boolean))return;if(c.packedDialogue.size()>=200000&&!c.packedDialogue.containsKey(text))return;
  List<DialogueRef> refs=c.packedDialogue.computeIfAbsent(text,k->new ArrayList<>());if(refs.size()<2048&&c.packedRefCount<250000){refs.add(new DialogueRef(path,id,text,who,transition,!Boolean.FALSE.equals(interact)));c.packedRefCount++;}
 }
 static final Set<String> AST_SKIP=new HashSet<>(Arrays.asList("next","after","filename","linenumber","arguments","parameters","code","expression","condition","who","what","old","new","identifier","alternate","language","name","with_","rollback","bytecode"));
 static class Work {final Object o;Work(Object o){this.o=o;}}
 static void scanAst(Object pickle,boolean localized,Set<String> languages,String path,TranslationCore.Catalog c)throws IOException{
  List<?> root=array(pickle);if(root.size()<2)throw new IOException("Không nhận diện AST");
  ArrayDeque<Work> q=new ArrayDeque<>();q.add(new Work(root.get(1)));Set<Object> seen=Collections.newSetFromMap(new IdentityHashMap<>());
  int n=0;while(!q.isEmpty()){if(++n%2048==0)TranslationCore.checkInterrupted();if(n>1000000)throw new IOException("AST quá lớn");Object x=q.removeLast().o;if(x==null||x instanceof String||x instanceof byte[]||x instanceof Number||x instanceof Global||!seen.add(x))continue;
   if(x instanceof Node){Node a=(Node)x;String kind=a.kind;String lang=str(field(a,"language")).toLowerCase(Locale.ROOT);Object line=field(a,"linenumber");if(!(line instanceof Number)){List<?> loc=array(field(a,"location"));if(loc.size()>1)line=loc.get(1);}String context=path+":"+Math.max(1,line instanceof Number?((Number)line).intValue():1);
    if((kind.equals("renpy.ast.Translate")||kind.equals("renpy.ast.TranslateSay")||kind.equals("renpy.ast.TranslateString"))&&(!lang.isEmpty()&&!languages.contains(lang)||localized&&lang.isEmpty()))continue;
    if(kind.equals("renpy.ast.Translate")){List<?> block=array(field(a,"block"));if(block.size()==1&&block.get(0) instanceof Node&&((Node)block.get(0)).kind.equals("renpy.ast.Say"))dialogue(c,a,(Node)block.get(0),path,context);}
    if(kind.equals("renpy.ast.TranslateSay"))dialogue(c,a,a,path,context);
    if(kind.equals("renpy.ast.Say")||kind.equals("renpy.ast.TranslateSay"))row(c,str(field(a,"what")),context);
    else if(kind.equals("renpy.ast.Menu"))for(Object it:array(field(a,"items"))){List<?> parts=array(it);if(!parts.isEmpty())row(c,str(parts.get(0)),context);}
    else if(kind.equals("renpy.ast.TranslateString")&&localized){
     String text=str(field(a,"new")),old=str(field(a,"old"));row(c,text,context);
     if(c.context.containsKey(text)&&!old.isEmpty()){
      c.packedOldKeys.computeIfAbsent(text,k->new LinkedHashSet<>()).add(old);
      List<StringRef> refs=c.packedStrings.computeIfAbsent(text,k->new ArrayList<>());if(refs.size()<2048&&c.packedRefCount<250000){refs.add(new StringRef(path,old,text));c.packedRefCount++;}
     }
    }
    else if(kind.equals("renpy.sl2.slast.SLDisplayable")){
     String name=str(field(a,"name"));Object d=field(a,"displayable");String function=d instanceof Global?((Global)d).name:"";
     if(name.equals("text")||name.equals("textbutton")||name.equals("label")||function.endsWith(".Text")||function.endsWith(".TextButton")){List<?> args=array(field(a,"positional"));if(!args.isEmpty())row(c,quoted(expr(args.get(0))),context);}
    }
    if(kind.startsWith("renpy.ast.")||kind.startsWith("renpy.sl2."))q.add(new Work(a.state));
    // Custom collection subclasses may contain real AST child nodes. Walk
    // serialized container data, not arbitrary class constructor/state/code.
    if(a.items!=null)q.add(new Work(a.items));if(a.entries!=null)q.add(new Work(a.entries));
   }else if(x instanceof Map){for(Map.Entry<?,?> e:((Map<?,?>)x).entrySet())if(!AST_SKIP.contains(str(e.getKey())))q.add(new Work(e.getValue()));}
   else if(x instanceof List||x instanceof Object[])for(Object o:array(x))q.add(new Work(o));
  }
 }
 static boolean relevant(String raw,boolean local,Set<String> names){
  String p=raw.replace('\\','/').toLowerCase(Locale.ROOT);if(p.startsWith("game/"))p=p.substring(5);
  if(p.startsWith("/")||p.contains(":")||Arrays.asList(p.split("/")).contains(".."))return false;
  String[] parts=p.split("/");for(String part:parts)if(part.equals("cache")||part.equals("saves")||part.equals("zz_vietnamese_lang.rpy")||part.equals("zz_vietnamese_lang.rpyc")||part.startsWith("zz_yuri")||part.startsWith("zz_lx")||part.startsWith("yuri_generated"))return false;
  if(p.startsWith("tl/"))return local&&parts.length>2&&names.contains(parts[1]);
  return !local;
 }
 static String normalizedPath(String p){p=p.replace('\\','/');return p.startsWith("game/")?p.substring(5):p;}
 static boolean script(String n){String p=n.toLowerCase(Locale.ROOT);return p.endsWith(".rpy")||p.endsWith(".rpyc");}
 static final class Source {final File file;final String path;final List<?> slices;final long key,header,index;
  Source(File file,String path,List<?> slices,long key,long header,long index){this.file=file;this.path=path;this.slices=slices;this.key=key;this.header=header;this.index=index;}
  byte[] read()throws IOException{if(slices==null)return TranslationCore.bytes(file);
   try(RandomAccessFile r=new RandomAccessFile(file,"r");ByteArrayOutputStream out=new ByteArrayOutputStream()){
    for(Object v:slices){List<?> a=array(v);if(a.size()<2||!(a.get(0) instanceof Number)||!(a.get(1) instanceof Number))throw new IOException("Mục RPA sai");long start=((Number)a.get(0)).longValue()^key,len=((Number)a.get(1)).longValue()^key;byte[] pre=a.size()>2?prefix(a.get(2)):new byte[0];
     if(start<header||start>index||len<0||len>index-start||len+pre.length>LIMIT-out.size())throw new IOException("Script RPA quá lớn hoặc sai offset");
     out.write(pre);r.seek(start);byte[] buf=new byte[32768];while(len>0){TranslationCore.checkInterrupted();int n=(int)Math.min(len,buf.length);r.readFully(buf,0,n);out.write(buf,0,n);len-=n;}
    }return out.toByteArray();
   }
  }
 }
 static void archive(File file,boolean local,Set<String> names,Map<String,Source> files)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(file,"r")){
   StringBuilder h=new StringBuilder();int ch;while((ch=r.read())>=0&&ch!='\n'&&h.length()<100)h.append((char)ch);
   String[] p=h.toString().trim().split(" +");if(ch!='\n'||p.length<2||(!p[0].equals("RPA-3.0")&&!p[0].equals("RPA-2.0")))throw new IOException("Phiên bản RPA chưa hỗ trợ");
   long index=Long.parseUnsignedLong(p[1],16),key=p[0].equals("RPA-3.0")&&p.length==3?Long.parseUnsignedLong(p[2],16):0,header=r.getFilePointer();
   if(index<header||index>=r.length()||r.length()-index>LIMIT)throw new IOException("Index RPA sai");
   byte[] b=new byte[(int)(r.length()-index)];r.seek(index);r.readFully(b);Object v=new Reader(inflate(b,0,b.length)).read();if(!(v instanceof Map))throw new IOException("Index RPA không hợp lệ");
   for(Map.Entry<?,?> e:((Map<?,?>)v).entrySet()){TranslationCore.checkInterrupted();String n=normalizedPath(str(e.getKey()));if(script(n)&&relevant(n,local,names)&&files.size()<MAX_FILES){List<?> slices=array(e.getValue());if(!slices.isEmpty())files.putIfAbsent(n,new Source(file,n,slices,key,header,index));}}
  }
 }
 static void walk(File root,File dir,boolean local,Set<String> names,Map<String,Source> files,List<File> archives,int depth)throws IOException{
  TranslationCore.checkInterrupted();if(depth>24||files.size()>MAX_FILES)return;File[] fs=dir.listFiles();if(fs==null)return;Arrays.sort(fs,Comparator.comparing(File::getName));
  for(File f:fs){TranslationCore.checkInterrupted();if(!f.getCanonicalFile().equals(f.getAbsoluteFile()))continue;String relative=root.toURI().relativize(f.toURI()).getPath(),n=f.getName().toLowerCase(Locale.ROOT);
   if(f.isDirectory()){if(Arrays.asList("saves","cache","images","audio","movie","movies","fonts").contains(n))continue;if(n.equals("tl")&&!local)continue;walk(root,f,local,names,files,archives,depth+1);}
   else if(n.endsWith(".rpa")&&archives.size()<128){if(!relative.startsWith("tl/")||relevant(relative,local,names))archives.add(f);}
   else if(script(n)&&relevant(relative,local,names))files.putIfAbsent(relative,new Source(f,relative,null,0,0,0));
  }
 }
 /** Returns true if a source language exists (including compiled-only, unreadable source). */
 static final class Cached {
  final String stamp;final TranslationCore.Catalog catalog;
  Cached(String s,TranslationCore.Catalog c){stamp=s;catalog=c;}
 }
 static final LinkedHashMap<String,Cached> CACHE=new LinkedHashMap<>(4,.75f,true);
 static void merge(TranslationCore.Catalog into,TranslationCore.Catalog from){
  for(Map.Entry<String,String> row:from.context.entrySet())into.context.putIfAbsent(row.getKey(),row.getValue());
  into.errors.addAll(from.errors);
  for(Map.Entry<String,Set<String>> row:from.packedOldKeys.entrySet())into.packedOldKeys.computeIfAbsent(row.getKey(),k->new LinkedHashSet<>()).addAll(row.getValue());
  for(Map.Entry<String,List<DialogueRef>> row:from.packedDialogue.entrySet())into.packedDialogue.computeIfAbsent(row.getKey(),k->new ArrayList<>()).addAll(row.getValue());
  for(Map.Entry<String,List<StringRef>> row:from.packedStrings.entrySet())into.packedStrings.computeIfAbsent(row.getKey(),k->new ArrayList<>()).addAll(row.getValue());
 }
 static boolean append(Game g,TranslationCore.Catalog c,boolean local,Set<String> names)throws IOException{return appendMatched(g,c,local,names,null);}
 static void mergeMatched(TranslationCore.Catalog into,TranslationCore.Catalog from,Set<String> keys){
  if(keys==null){merge(into,from);return;}into.errors.addAll(from.errors);
  for(String key:keys){if(from.context.containsKey(key))into.context.putIfAbsent(key,from.context.get(key));
   if(from.packedOldKeys.containsKey(key))into.packedOldKeys.computeIfAbsent(key,k->new LinkedHashSet<>()).addAll(from.packedOldKeys.get(key));
   if(from.packedDialogue.containsKey(key))into.packedDialogue.computeIfAbsent(key,k->new ArrayList<>()).addAll(from.packedDialogue.get(key));
   if(from.packedStrings.containsKey(key))into.packedStrings.computeIfAbsent(key,k->new ArrayList<>()).addAll(from.packedStrings.get(key));}
 }
 static boolean appendMatched(Game g,TranslationCore.Catalog c,boolean local,Set<String> names,Set<String> matches)throws IOException{
  File root=new Game.Probe(g.root()).find("game");if(root==null||!root.isDirectory())return false;Map<String,Source> files=new LinkedHashMap<>();List<File> archives=new ArrayList<>();walk(root,root,local,names,files,archives,0);
  for(File f:archives)try{archive(f,local,names,files);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){if(!local)c.errors.add(f.getName()+": "+e.getMessage());}
  boolean has=!files.isEmpty();int failures=0;
  String cacheKey=root.getCanonicalPath()+"|"+local+"|"+String.join(",",new TreeSet<>(names));StringBuilder stamp=new StringBuilder();
  for(Source f:files.values())stamp.append(f.path).append('|').append(f.file.length()).append('|').append(f.file.lastModified()).append(';');
  String signature=stamp.toString();synchronized(CACHE){Cached hit=CACHE.get(cacheKey);if(hit!=null&&hit.stamp.equals(signature)){mergeMatched(c,hit.catalog,matches);return has;}}
  TranslationCore.Catalog decoded=new TranslationCore.Catalog();
  for(Source f:files.values()){TranslationCore.checkInterrupted();String p=f.path,lower=p.toLowerCase(Locale.ROOT);if(lower.endsWith(".rpyc")&&files.containsKey(p.substring(0,p.length()-1)))continue;
   // Loose .rpy is handled by the existing parser to preserve original line paths.
   if(f.slices==null&&lower.endsWith(".rpy"))continue;
   try{byte[] b=f.read();if(lower.endsWith(".rpyc"))scanAst(new Reader(pickleData(b)).read(),local,names,p,decoded);
    else TranslationCore.renText(new String(b,StandardCharsets.UTF_8),p,(t,ctx)->{row(decoded,t,ctx);return t;},local,names);
   }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){if(failures++<10)decoded.errors.add(p+": "+e.getMessage());}
  }mergeMatched(c,decoded,matches);if(decoded.errors.isEmpty()&&decoded.context.size()<=100000)synchronized(CACHE){CACHE.put(cacheKey,new Cached(signature,decoded));while(CACHE.size()>2)CACHE.remove(CACHE.keySet().iterator().next());}return has;
 }
}
