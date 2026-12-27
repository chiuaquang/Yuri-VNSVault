package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.*;
import java.util.*;
import java.util.function.BiConsumer;

/** Stream external dictionaries instead of loading an entire large external translation
 * or constructing all irrelevant rows in memory. Never treats game Data as a patch. */
final class TranslationImport {
 static final int MAX_INPUT=128*1024*1024, MAX_ROWS=500000, MAX_STRING=16384;
 private final Reader in;
 private int next=-2, rows;
 private TranslationImport(Reader in){this.in=in;}
 private int peek()throws IOException{if(next==-2)next=in.read();return next;}
 private int take()throws IOException{int c=peek();next=-2;return c;}
 private int ws()throws IOException{int c;while((c=peek())==' '||c=='\r'||c=='\n'||c=='\t')take();return c;}
 private void expect(int c)throws IOException{if(take()!=c)throw new IOException("Cấu trúc tệp bản dịch không hợp lệ.");}
 private void row()throws IOException{if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Đã hủy đọc bản dịch.");if(++rows>MAX_ROWS)throw new IOException("Tệp có quá 500.000 mục; hãy chia nhỏ bản dịch.");}
 private String string()throws IOException{
  expect('"');StringBuilder b=new StringBuilder();boolean tooLong=false;
  for(;;){int c=take();if(c<0||c<32)throw new IOException("Chuỗi JSON không hợp lệ.");if(c=='"')return tooLong?null:b.toString();
   if(c=='\\'){c=take();switch(c){case '"':case '\\':case '/':break;case 'b':c='\b';break;case 'f':c='\f';break;case 'r':c='\r';break;case 'n':c='\n';break;case 't':c='\t';break;case 'u':c=0;for(int i=0;i<4;i++){int digit=Character.digit(take(),16);if(digit<0)throw new IOException("Mã Unicode JSON không hợp lệ.");c=(c<<4)|digit;}break;default:throw new IOException("Escape JSON không hợp lệ.");}}
   if(b.length()<MAX_STRING)b.append((char)c);else tooLong=true;
  }
 }
 private String value(int depth)throws IOException{
  if(depth>32)throw new IOException("Tệp JSON quá nhiều lớp.");
  int c=ws();if(c=='"')return string();
  if(c=='{'||c=='['){int close=c=='{'?'}':']';take();if(ws()==close){take();return null;}
   for(;;){if(c=='{'){if(ws()!='"')throw new IOException("JSON không hợp lệ.");string();ws();expect(':');}value(depth+1);if(ws()==close){take();return null;}expect(',');ws();}
  }
  StringBuilder token=new StringBuilder();while((c=peek())>=0&&c!=' '&&c!='\r'&&c!='\n'&&c!='\t'&&c!=','&&c!=']'&&c!='}') {if(token.length()>=128)throw new IOException("Giá trị JSON không hợp lệ.");token.append((char)take());}
  if(!token.toString().matches("true|false|null|-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?"))throw new IOException("Giá trị JSON không hợp lệ.");return null;
 }
 private static void emit(BiConsumer<String,String> out,String k,String v){if(k!=null&&v!=null)out.accept(k,v);}
 private void dictionary(BiConsumer<String,String> out)throws IOException{
  expect('{');if(ws()=='}'){take();return;}for(;;){row();String k=string();ws();expect(':');String v=value(0);emit(out,k,v);if(ws()=='}'){take();return;}expect(',');ws();}
 }
 private void table(BiConsumer<String,String> out)throws IOException{
  expect('[');if(ws()==']'){take();return;}for(;;){row();if(ws()=='{'){
   take();String orig=null,src=null,trans=null,target=null;
   if(ws()!='}')for(;;){String k=string();ws();expect(':');String v=value(0);if("original".equals(k))orig=v;else if("source".equals(k))src=v;else if("translation".equals(k))trans=v;else if("target".equals(k))target=v;if(ws()=='}')break;expect(',');ws();}
   expect('}');emit(out,orig!=null?orig:src,trans!=null?trans:target);
  }else value(0);if(ws()==']'){take();return;}expect(',');}
 }
 private int separator()throws IOException{
  int saved=peek();in.mark(65538);boolean quote=false;int sep=',';
  try{for(int n=0,c=saved;n<65536&&c>=0;n++,c=in.read()){
   if(c=='"')quote=!quote;else if(!quote&&c=='\t'){sep='\t';break;}else if(!quote&&(c=='\r'||c=='\n'))break;
  }}finally{in.reset();next=saved;}return sep;
 }
 private void csv(BiConsumer<String,String> out)throws IOException{
  // Detect separator in an unquoted first record, then retain at most 2 fields per row.
  StringBuilder field=new StringBuilder();ArrayList<String> fields=new ArrayList<>(2);boolean quote=false,longField=false;int sep=separator(), count=0;
  for(;;){int c=take();if(c=='"'){if(quote&&peek()=='"'){take();if(count<2&&field.length()<MAX_STRING)field.append('"');else longField=true;}else quote=!quote;continue;}
   if(c<0&&quote)throw new IOException("CSV chưa đóng dấu ngoặc kép.");
   if(!quote&&(c==','||c=='\t')&&sep==c){if(count<2)fields.add(longField?null:field.toString());field.setLength(0);longField=false;count++;continue;}
   if(!quote&&(c=='\n'||c=='\r'||c<0)){if(c=='\r'&&peek()=='\n')take();if(count<2)fields.add(longField?null:field.toString());if(fields.size()>=2){row();emit(out,fields.get(0),fields.get(1));}fields.clear();field.setLength(0);longField=false;count=0;if(c<0)return;continue;}
   if(c>=0&&c<32&&c!='\t'&&c!='\r'&&c!='\n')throw new IOException("Tệp nhị phân không phải CSV hoặc JSON bản dịch.");
   if(count<2){if(field.length()<MAX_STRING)field.append((char)c);else longField=true;}
  }
 }
 static void read(InputStream raw,BiConsumer<String,String> out)throws IOException{
  if(raw==null)throw new IOException("Không mở được tệp bản dịch.");
  InputStream bounded=new FilterInputStream(raw){long count;private void add(int n)throws IOException{if(n>0&&(count+=n)>MAX_INPUT)throw new IOException("Tệp bản dịch vượt 128 MB; hãy chia nhỏ.");}
   public int read()throws IOException{int n=super.read();if(n>=0)add(1);return n;}
   public int read(byte[] b,int off,int len)throws IOException{int n=super.read(b,off,len);add(n);return n;}
  };
  try(Reader reader=new BufferedReader(new InputStreamReader(bounded,StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)),32768)){
   TranslationImport parser=new TranslationImport(reader);if(parser.peek()==0xfeff)parser.take();int c=parser.peek();
   if(c=='{'||c=='['||Character.isWhitespace(c)){c=parser.ws();if(c=='{')parser.dictionary(out);else if(c=='[')parser.table(out);else {parser.csv(out);return;}if(parser.ws()!=-1)throw new IOException("Dữ liệu thừa sau JSON.");}
   else parser.csv(out);
  }
 }
}
