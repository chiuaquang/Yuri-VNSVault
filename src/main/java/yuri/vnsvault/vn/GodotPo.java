package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.regex.*;
import yuri.vnsvault.shared.GameTextSafety;

/** Explicitly selected Godot gettext catalog, no game/script access and no runtime injection.
 * Only eligible singular entries are emitted into a NEW target-locale catalog. */
final class GodotPo {
 static final int MAX_BYTES=8*1024*1024, MAX_ENTRIES=50000, MAX_VALUE=16384;
 private static final Pattern FIELD=Pattern.compile("^(msgctxt|msgid_plural|msgid|msgstr(?:\\[[0-9]+\\])?)\\s+(.*)$");
 private static final Pattern SYMBOL=Pattern.compile("(?:[A-Z][A-Z0-9]*(?:[_./:-][A-Z0-9]+)+|[a-z][A-Za-z0-9]*[A-Z][A-Za-z0-9]*)");
 private static final Pattern FORMAT=Pattern.compile("%(?:[0-9]+\\$)?[-+ 0#]*(?:[0-9]+|\\*)?(?:\\.(?:[0-9]+|\\*))?[A-Za-z%]");
 private static final Pattern EXTRA=Pattern.compile(FORMAT.pattern()+"|"+GameTextSafety.PROTECTED.pattern()+"|\\r\\n|\\r|\\n");
 private static final Pattern LOCALE=Pattern.compile("[a-z]{2,3}(?:_[A-Za-z]{4})?(?:_[A-Z]{2}|_[0-9]{3})?");
 static final class Entry {
  final String id,context,translated;
  final List<String> comments;
  final boolean unsupported;
  Entry(String i,String c,String t,List<String> n,boolean u){id=i;context=c;translated=t;comments=new ArrayList<>(n);unsupported=u;}
  String source(boolean localized){return localized?translated:id;}
 }
 static final class Catalog {
  final List<Entry> entries;
  final String header;
  Catalog(List<Entry> e,String h){entries=Collections.unmodifiableList(e);header=h;}
  Map<String,Entry> eligible(boolean localized){
   LinkedHashMap<String,Entry> selected=new LinkedHashMap<>();
   Set<String> ambiguous=new HashSet<>(), nativeKeys=new HashSet<>();
   for(Entry e:entries){
    // A duplicate native key is invalid even when one entry is fuzzy.
    String nativeKey=e.context+"\u0004"+e.id;
    if(!nativeKeys.add(nativeKey))throw new IllegalArgumentException("Catalog có khóa msgid/msgctxt trùng.");
    if(e.unsupported||!sourceText(e.source(localized)))continue;
    // Literal msgids already carrying a format string must agree with the
    // selected existing localization before it can be used as a source.
    if(localized&&sourceText(e.id)&&!valid(e.id,e.translated))continue;
    String s=e.source(localized);
    if(selected.containsKey(s)){ambiguous.add(s);continue;}
    selected.put(s,e);
   }
   for(String s:ambiguous)selected.remove(s);
   return Collections.unmodifiableMap(selected);
  }
  Map<String,String> validated(boolean localized,Map<String,String> dictionary){
   LinkedHashMap<String,String> out=new LinkedHashMap<>();
   for(String s:eligible(localized).keySet()){
    String t=dictionary.get(s);
    if(t!=null&&!s.equals(t)&&valid(s,t))out.put(s,t);
   }
   return out;
  }
 }
 private static boolean sourceText(String s){
  if(s==null||!GameTextSafety.useful(maskFormat(s)))return false;
  String t=s.trim();
  if(SYMBOL.matcher(t).matches()||t.contains("res://")||t.contains("user://")||t.matches("[A-Z][A-Z0-9]{2,}")||
     t.matches("(?i)\\S+\\.(?:gd|gdc|tscn|tres|scn|res|pck|po|pot|mo|translation)$"))return false;
  return true;
 }
 static boolean valid(String s,String t){
  // Godot interpolation also uses %v and positional-looking bare percent text.
  // Unlike RPG Maker, require exact token order for every Godot row.
  return sourceText(s)&&t!=null&&GameTextSafety.valid(maskFormat(s),maskFormat(t))&&GameTextSafety.tokens(s).equals(GameTextSafety.tokens(t))
    &&extraTokens(s).equals(extraTokens(t));
 }
 private static String maskFormat(String text){return FORMAT.matcher(text).replaceAll("{YURI_GODOT_FORMAT}");}
 private static List<String> extraTokens(String s){
  ArrayList<String> out=new ArrayList<>();
  Matcher m=EXTRA.matcher(s);
  while(m.find())out.add(m.group());
  return out;
 }
 private static final class Builder{
  final Map<String,StringBuilder> fields=new LinkedHashMap<>();
  final List<String> comments=new ArrayList<>();
  String field;
  boolean obsolete;
  boolean hasId(){return fields.containsKey("msgid");}
  boolean completed(){for(String name:fields.keySet())if(name.startsWith("msgstr"))return true;return false;}
  Entry build()throws IOException{
   if(obsolete||fields.isEmpty())return null;
   if(!hasId()||!completed())throw bad("Thiếu msgid/msgstr");
   String id=fields.get("msgid").toString(),ctx=fields.containsKey("msgctxt")?fields.get("msgctxt").toString():"";
   String text=fields.containsKey("msgstr")?fields.get("msgstr").toString():"";
   boolean plural=fields.containsKey("msgid_plural");
   boolean indexed=fields.keySet().stream().anyMatch(k->k.startsWith("msgstr["));
   if(plural!=indexed||plural==fields.containsKey("msgstr"))throw bad("Dạng số nhiều không hợp lệ");
   boolean fuzzy=comments.stream().anyMatch(c->c.startsWith("#,")&&Arrays.asList(c.substring(2).trim().split("\\s*,\\s*")).contains("fuzzy"));
   return new Entry(id,ctx,text,comments,plural||fuzzy);
  }
  void append(String s)throws IOException{
   if(field==null)throw bad("Chuỗi nối không có trường");
   StringBuilder b=fields.get(field);
   String decoded=unquote(s);
   if(decoded.length()>MAX_VALUE-b.length())throw bad("Mục quá dài");
   b.append(decoded);
  }
 }
 private static IOException bad(String reason){return new IOException("PO/POT: "+reason);}
 private static String unquote(String value)throws IOException{
  value=value.trim();
  if(value.length()<2||value.charAt(0)!='"'||value.charAt(value.length()-1)!='"')throw bad("Chuỗi thiếu dấu ngoặc");
  StringBuilder out=new StringBuilder();
  for(int i=1;i<value.length()-1;i++){
   char c=value.charAt(i);
   if(c=='"')throw bad("Dấu ngoặc bất ngờ");
   if(c=='\\'){
    if(++i>=value.length()-1)throw bad("Escape thiếu ký tự");
    c=value.charAt(i);
    switch(c){case 'n':c='\n';break;case 'r':c='\r';break;case 't':c='\t';break;case '\\':case '"':break;
     default:throw bad("Escape không hỗ trợ");}
   }
   if(c<32&&c!='\n'&&c!='\r'&&c!='\t')throw bad("Ký tự điều khiển");
   if(out.length()>=MAX_VALUE)throw bad("Mục quá dài");
   out.append(c);
  }
  return out.toString();
 }
 private static void finish(Builder b,List<Entry> out)throws IOException{
  Entry e=b.build();
  if(e!=null){if(out.size()>=MAX_ENTRIES)throw bad("Quá nhiều mục");out.add(e);}
 }
 static Catalog read(InputStream raw)throws IOException{
  if(raw==null)throw bad("Không đọc được tệp");
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  try(InputStream in=raw){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   if(n>MAX_BYTES-bytes.size())throw bad("Tệp vượt 8 MiB");
   bytes.write(buf,0,n);
  }}
  String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString();
  if(text.startsWith("\ufeff"))text=text.substring(1);
  ArrayList<Entry> rows=new ArrayList<>();
  Builder b=new Builder();
  try(BufferedReader reader=new BufferedReader(new StringReader(text))){
   String line;
   while((line=reader.readLine())!=null){
    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    if(line.length()>MAX_VALUE*2)throw bad("Dòng quá dài");
    String t=line.trim();
    if(t.isEmpty()){finish(b,rows);b=new Builder();continue;}
    if(t.startsWith("#")){
     if(b.completed()){finish(b,rows);b=new Builder();}
     if(t.startsWith("#~")){b.obsolete=true;continue;}
     if(b.comments.size()>=100)throw bad("Quá nhiều chú thích");
     b.comments.add(line);continue;
    }
    if(b.obsolete)throw bad("Mục đã bỏ không tách riêng");
    Matcher m=FIELD.matcher(t);
    if(m.matches()){
     String name=m.group(1);
     if((name.equals("msgid")||name.equals("msgctxt"))&&b.completed()){finish(b,rows);b=new Builder();}
     if(b.fields.containsKey(name)||((name.equals("msgctxt")||name.equals("msgid"))&&b.hasId())||
      (name.startsWith("msgstr")&&!b.hasId())||(name.equals("msgid_plural")&&(!b.hasId()||b.completed())))throw bad("Thứ tự trường không hợp lệ");
     b.field=name;b.fields.put(name,new StringBuilder());b.append(m.group(2));
    }else if(t.startsWith("\""))b.append(t);
    else throw bad("Không nhận dạng được dòng");
   }
   finish(b,rows);
  }
  String header=null;ArrayList<Entry> entries=new ArrayList<>();
  for(Entry e:rows){if(e.id.isEmpty()){
   if(header!=null||!e.context.isEmpty()||e.comments.stream().anyMatch(c->c.startsWith("#~")))throw bad("Header không hợp lệ");
   header=e.translated;
  }else entries.add(e);}
  if(entries.isEmpty())throw bad("Không có mục dịch");
  Catalog c=new Catalog(entries,header==null?"":header);
  try{c.eligible(false);}catch(IllegalArgumentException invalid){throw bad(invalid.getMessage());}
  return c;
 }
 private static String quote(String s){
  return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\r","\\r").replace("\n","\\n").replace("\t","\\t")+"\"";
 }
 static boolean validLocale(String locale){return locale!=null&&LOCALE.matcher(locale).matches();}
 static String export(Catalog catalog,boolean localized,Map<String,String> dictionary,String locale)throws IOException{
  if(!validLocale(locale))throw bad("Mã ngôn ngữ không hợp lệ, ví dụ vi, en, zh_CN");
  Map<String,Entry> rows=catalog.eligible(localized);
  Map<String,String> translated=catalog.validated(localized,dictionary);
  if(translated.isEmpty())throw bad("Không có mục dịch hợp lệ để xuất");
  StringBuilder out=new StringBuilder("msgid \"\"\nmsgstr \"\"\n");
  // Retain technical/project metadata, not attribution for the source locale.
  for(String line:catalog.header.split("\\r?\\n")){
   if(line.startsWith("Project-Id-Version:")||line.startsWith("Report-Msgid-Bugs-To:")||line.startsWith("POT-Creation-Date:"))out.append(quote(line+"\n")).append('\n');
  }
  out.append(quote("Language: "+locale+"\n")).append('\n')
   .append(quote("MIME-Version: 1.0\n")).append('\n')
   .append(quote("Content-Type: text/plain; charset=UTF-8\n")).append('\n')
   .append(quote("Content-Transfer-Encoding: 8bit\n")).append("\n\n");
  for(Map.Entry<String,String> row:translated.entrySet()){
   Entry e=rows.get(row.getKey());
   for(String comment:e.comments)if(!comment.trim().startsWith("#|"))out.append(comment).append('\n');
   if(!e.context.isEmpty())out.append("msgctxt ").append(quote(e.context)).append('\n');
   out.append("msgid ").append(quote(e.id)).append('\n');
   out.append("msgstr ").append(quote(row.getValue())).append("\n\n");
   if(out.length()>MAX_BYTES*2)throw bad("Tệp xuất quá lớn");
  }
  return out.toString();
 }
 private GodotPo(){}
}
