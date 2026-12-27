package yuri.vnsvault.vn;
import java.io.*;import java.nio.*;import java.nio.charset.*;import java.util.*;
/** Ruby Marshal 4.8 reader retaining original field byte ranges; writes only UTF-8 string payloads. */
final class MarshalScanner {
 static final class Node {String type="",s,cls;long n;Node eventCode,eventParams;int start=-1,end=-1;Map<String,Node> fields=Collections.emptyMap();List<Node> list=Collections.emptyList(),keys=Collections.emptyList();boolean utf8=true;}
 static final class Field {final String text,context;final int start,end;final boolean writableUtf8;Field(String t,String c,int s,int e,boolean writable){text=t;context=c;start=s;end=e;writableUtf8=writable;}}
 final byte[] bytes;final boolean compact;int pos;List<String> syms=new ArrayList<>();List<Node> objs=new ArrayList<>();MarshalScanner(byte[] b){this(b,false);}MarshalScanner(byte[] b,boolean compact){bytes=b;this.compact=compact;}
 static final String[] TYPES=new String[128];static final Node[] SMALL=new Node[512];static final Node NIL=new Node(),TRUE=new Node(),FALSE=new Node();static{for(int i=0;i<TYPES.length;i++)TYPES[i]=String.valueOf((char)i);for(int i=0;i<SMALL.length;i++){Node n=new Node();n.type="i";n.n=i-128;SMALL[i]=n;}NIL.type="0";TRUE.type="T";FALSE.type="F";}
 int read()throws IOException{if(pos>=bytes.length)throw new EOFException();return bytes[pos++]&255;}int number()throws IOException{int n=(byte)read();if(n==0)return 0;if(n>4)return n-5;if(n< -4)return n+5;int v=0;for(int i=0;i<Math.abs(n);i++)v|=read()<<(8*i);if(n<0&&n>-4)v|=(-1)<<(8*-n);return v;}
 int count()throws IOException{int n=number();if(n<0||n>1000000)throw new IOException("Invalid Marshal count");return n;}
 byte[] raw()throws IOException{int n=number();if(n<0||n>bytes.length-pos)throw new IOException("Invalid string size");byte[] b=Arrays.copyOfRange(bytes,pos,pos+n);pos+=n;return b;}
 String sym()throws IOException{int t=read();if(t==':'){String s=new String(raw(),StandardCharsets.UTF_8);syms.add(s);return s;}if(t==';'){int i=number();if(i<0||i>=syms.size())throw new IOException("Bad symbol link");return syms.get(i);}throw new IOException("Expected symbol");}
 Node parsePrefix()throws IOException{syms.clear();objs.clear();if(read()!=4||read()!=8)throw new IOException("Not Ruby Marshal 4.8");return value(0);}
 Node parse()throws IOException{Node n=parsePrefix();if(pos!=bytes.length)throw new IOException("Trailing bytes");return n;}
 byte[] binary(Node n)throws IOException{if(n==null||n.start<0||!n.type.equals("\""))throw new IOException("Expected Marshal string");int old=pos;try{pos=n.start+1;return raw();}finally{pos=old;}}
 /** Some legacy Japanese XP/VX plug-ins wrote CP932 without an encoding
  * flag. Only keep strictly decoded Japanese-looking strings for extraction;
  * they remain dictionary-only and are never rewritten as UTF-8 in native Data. */
 static String legacyJapanese(byte[] raw){
  if(raw.length==0||raw.length>16384)return null;
  try{String decoded=Charset.forName("windows-31j").newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw)).toString();
   boolean japanese=decoded.codePoints().anyMatch(c->{Character.UnicodeScript script=Character.UnicodeScript.of(c);return script==Character.UnicodeScript.HIRAGANA||script==Character.UnicodeScript.KATAKANA||script==Character.UnicodeScript.HAN;});
   return japanese?decoded:null;
  }catch(CharacterCodingException|IllegalArgumentException e){return null;}
 }
 Node value(int d)throws IOException{if(d>160)throw new IOException("Marshal nesting");if((pos&4095)==0)TranslationCore.checkInterrupted();int start=pos,t=read();if(compact){if(t=='0')return NIL;if(t=='T')return TRUE;if(t=='F')return FALSE;if(t=='i'){int v=number();if(v>=-128&&v<384)return SMALL[v+128];Node x=new Node();x.type="i";x.n=v;return x;}}Node n=new Node();n.type=t<128?TYPES[t]:String.valueOf((char)t);switch(t){case '0':case 'T':case 'F':return n;case 'i':n.n=number();return n;case ':':case ';':pos--;n.s=sym();return n;case '@':int id=number();if(id<0||id>=objs.size())throw new IOException("Bad object reference");return objs.get(id);case '"':objs.add(n);n.start=start;byte[] s=raw();n.end=pos;try{n.s=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(s)).toString();}catch(CharacterCodingException ex){n.utf8=false;n.s=legacyJapanese(s);}return n;case '[':objs.add(n);int len=count();n.list=new ArrayList<>(Math.min(len,4096));for(int i=0;i<len;i++)n.list.add(value(d+1));return n;case '{':case '}':objs.add(n);len=count();n.keys=new ArrayList<>(Math.min(len,4096));n.list=new ArrayList<>(Math.min(len,4096));for(int i=0;i<len;i++){n.keys.add(value(d+1));n.list.add(value(d+1));}if(t=='}')value(d+1);return n;case 'o':case 'S':n.cls=sym();objs.add(n);len=count();if(compact&&"RPG::EventCommand".equals(n.cls)){for(int i=0;i<len;i++){String k=sym();Node v=value(d+1);if(k.equals("@code"))n.eventCode=v;else if(k.equals("@parameters"))n.eventParams=v;}return n;}n.fields=new LinkedHashMap<>();for(int i=0;i<len;i++)n.fields.put(sym(),value(d+1));return n;case 'I':Node wrapped=value(d+1);len=count();for(int i=0;i<len;i++){String name=sym();Node v=value(d+1);if(name.equals("E")&&v.type.equals("F"))wrapped.utf8=false;if(name.equals("encoding")&&v.s!=null&&!v.s.equalsIgnoreCase("UTF-8"))wrapped.utf8=false;}return wrapped;case 'u':n.cls=sym();objs.add(n);raw();return n;case 'U':case 'd':n.cls=sym();objs.add(n);n.list=Collections.singletonList(value(d+1));return n;case 'C':case 'e':sym();return value(d+1);case 'f':case 'c':case 'm':case 'M':objs.add(n);raw();return n;case '/':objs.add(n);raw();read();return n;case 'l':objs.add(n);int sign=read();len=count();if(len>(bytes.length-pos)/2)throw new IOException("Bad bignum");if(len<=4){for(int j=0;j<len*2;j++)n.n|=(long)read()<<(8*j);if(sign=='-')n.n=-n.n;}else pos+=len*2;return n;default:throw new IOException("Unsupported Marshal tag "+(char)t);}}
 static final Set<String> TEXT=new HashSet<>(Arrays.asList("@name","@nickname","@description","@game_title","@currency_unit","@message1","@message2","@message3","@message4","@profile","@display_name"));
 static final Set<String> DISPLAY_CLASSES=new HashSet<>(Arrays.asList("RPG::Actor","RPG::Class","RPG::Skill","RPG::Item","RPG::Weapon","RPG::Armor","RPG::Enemy","RPG::State","RPG::BaseItem","RPG::UsableItem","RPG::EquipItem"));
 static final Set<String> SYSTEM_GROUPS=new HashSet<>(Arrays.asList("@elements","@skill_types","@weapon_types","@armor_types","@equip_types"));
 static final Set<String> TERM_ARRAYS=new HashSet<>(Arrays.asList("@basic","@params","@etypes","@commands","@messages"));
 static boolean displayField(Node n,String k){
  if(DISPLAY_CLASSES.contains(n.cls))return TEXT.contains(k)&&!k.equals("@display_name")&&!k.equals("@game_title")&&!k.equals("@currency_unit");
  if("RPG::Map".equals(n.cls))return k.equals("@display_name");
  if("RPG::System".equals(n.cls))return k.equals("@game_title")||k.equals("@currency_unit");
  // VX (RGSS2) stores terms as individual string ivars, while Ace
  // (RGSS3) stores arrays processed below. Restrict to the documented UI
  // properties so technical metadata is never collected.
  if("RPG::System::Terms".equals(n.cls))return k.matches("@(?:level|level_a|hp|hp_a|mp|mp_a|atk|def|spi|agi|weapon|armor[1-4]|weapon[12]|attack|skill|guard|item|equip|status|save|game_end|fight|escape|new_game|continue|shutdown|to_title|cancel|gold)");
  return "RPG::System::Words".equals(n.cls)&&k.matches("@(?:hp|sp|str|dex|agi|int|atk|pdef|mdef|weapon|armor[1-4]|attack|skill|guard|item|equip|gold)");
 }
 List<Field> fields()throws IOException{ArrayList<Field> out=new ArrayList<>();collect(parse(),"",Collections.newSetFromMap(new IdentityHashMap<>()),out);return out;}
 // Read valid UTF-8 bytes in visible fields even when legacy Ruby marks
 // the string US-ASCII or binary. Keep the original encoding tag intact:
 // such strings may use the runtime dictionary, but native export must not
 // inject a Vietnamese payload under an incompatible explicit tag.
 void add(Node n,String p,List<Field> out){if(n!=null&&n.start>=0&&n.s!=null&&TranslationCore.safeSource(n.s,p))out.add(new Field(n.s,p,n.start,n.end,n.utf8));}
 void addList(Node n,String p,List<Field> out){for(int i=0;i<n.list.size();i++)add(n.list.get(i),p+"/"+i,out);}
 void collect(Node n,String p,Set<Node> seen,List<Field> out){
  TranslationCore.checkInterrupted();if(!seen.add(n))return;
  if("RPG::MapInfo".equals(n.cls)||"RPG::Animation".equals(n.cls)||"RPG::Tileset".equals(n.cls))return;
  if("RPG::EventCommand".equals(n.cls)){
   Node code=n.eventCode!=null?n.eventCode:n.fields.get("@code"),params=n.eventParams!=null?n.eventParams:n.fields.get("@parameters");
   if(code!=null&&code.type.equals("i")&&params!=null&&!params.list.isEmpty()){
    long c=code.n;
    if(c==401||c==405||c==320||c==324||c==325||c==402||(c==101&&params.list.size()==1)){
     int i=c==320||c==324||c==325||c==402?1:0;
     if(params.list.size()>i)add(params.list.get(i),p+"/event "+c,out);
    }else if(c==102)addList(params.list.get(0),p+"/choice",out);
   }
   return; // never traverse any code/plugin/variable/comment parameters
  }
  for(Map.Entry<String,Node> e:n.fields.entrySet()){
   String k=e.getKey();Node child=e.getValue();
   if(displayField(n,k))add(child,p+"/"+k,out);
   else if(("RPG::System".equals(n.cls)&&SYSTEM_GROUPS.contains(k))||("RPG::System::Terms".equals(n.cls)&&TERM_ARRAYS.contains(k)))addList(child,p+"/"+k,out);
   else if(!TEXT.contains(k)&&!Arrays.asList("@note","@script","@scripts","@switches","@variables","@plugins").contains(k))collect(child,p+"/"+k,seen,out);
  }
  for(int i=0;i<n.list.size();i++)collect(n.list.get(i),p+"/"+i,seen,out);
 }
 /** A shared Marshal string referenced by any technical field must not be
  * rewritten in a patch even when the same object appears in dialogue. */
 void blockStrings(Node n,Set<Node> done,Set<Integer> blocked){
  if(n==null||!done.add(n))return;if(n.start>=0){blocked.add(n.start);return;}
  if(n.eventParams!=null)blockStrings(n.eventParams,done,blocked);
  for(Node child:n.fields.values())blockStrings(child,done,blocked);
  for(Node child:n.keys)blockStrings(child,done,blocked);
  for(Node child:n.list)blockStrings(child,done,blocked);
 }
 void unsafeReferences(Node n,Set<Node> seen,Set<Integer> blocked){
  if(n==null)return;TranslationCore.checkInterrupted();
  if(n.start>=0){blocked.add(n.start);return;}if(!seen.add(n))return;
  if("RPG::MapInfo".equals(n.cls)||"RPG::Animation".equals(n.cls)||"RPG::Tileset".equals(n.cls)){
   blockStrings(n,Collections.newSetFromMap(new IdentityHashMap<>()),blocked);return;
  }
  if("RPG::EventCommand".equals(n.cls)){
   Node code=n.eventCode!=null?n.eventCode:n.fields.get("@code"),params=n.eventParams!=null?n.eventParams:n.fields.get("@parameters");
   if(params==null)return;long c=code==null?-1:code.n;int allowed=c==401||c==405||(c==101&&params.list.size()==1)||c==102?0:c==320||c==324||c==325||c==402?1:-1;
   for(int i=0;i<params.list.size();i++)if(i!=allowed)blockStrings(params.list.get(i),Collections.newSetFromMap(new IdentityHashMap<>()),blocked);
   return;
  }
  for(Map.Entry<String,Node> entry:n.fields.entrySet()){
   String k=entry.getKey();Node child=entry.getValue();
   if(displayField(n,k)||("RPG::System".equals(n.cls)&&SYSTEM_GROUPS.contains(k))||("RPG::System::Terms".equals(n.cls)&&TERM_ARRAYS.contains(k)))continue;
   if(TEXT.contains(k)||Arrays.asList("@note","@script","@scripts","@switches","@variables","@plugins").contains(k))blockStrings(child,Collections.newSetFromMap(new IdentityHashMap<>()),blocked);
   else unsafeReferences(child,seen,blocked);
  }
  for(Node key:n.keys)blockStrings(key,Collections.newSetFromMap(new IdentityHashMap<>()),blocked);
  for(Node child:n.list)unsafeReferences(child,seen,blocked);
 }
 static void length(OutputStream out,int n)throws IOException{if(n==0){out.write(0);return;}if(n<123){out.write(n+5);return;}int count=0,temp=n;while(temp!=0){count++;temp>>>=8;}out.write(count);for(int i=0;i<count;i++)out.write((n>>>(8*i))&255);}
 byte[] patch(Map<String,String> dict)throws IOException{return patch(dict,"",false);}
 byte[] patch(Map<String,String> dict,String context,boolean englishOnly)throws IOException{Node root=parse();List<Field> fields=new ArrayList<>();collect(root,"",Collections.newSetFromMap(new IdentityHashMap<>()),fields);Set<Integer> blocked=new HashSet<>();unsafeReferences(root,Collections.newSetFromMap(new IdentityHashMap<>()),blocked);TreeMap<Integer,Field> changes=new TreeMap<>();for(Field f:fields)if(f.writableUtf8&&!blocked.contains(f.start)&&TranslationCore.safeSource(f.text,context+f.context)&&(!englishOnly||RenpySourceFilter.englishScript(f.text))&&dict.containsKey(f.text)&&!Objects.equals(f.text,dict.get(f.text))&&TranslationCore.valid(f.text,dict.get(f.text)))changes.put(f.start,f);ByteArrayOutputStream out=new ByteArrayOutputStream();int p=0;for(Field f:changes.values()){if(f.start<p)continue;out.write(bytes,p,f.start-p);byte[] replacement=dict.get(f.text).getBytes(StandardCharsets.UTF_8);out.write('"');length(out,replacement.length);out.write(replacement);p=f.end;}out.write(bytes,p,bytes.length-p);return out.toByteArray();}
}
