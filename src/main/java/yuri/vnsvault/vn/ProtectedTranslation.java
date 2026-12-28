package yuri.vnsvault.vn;
import java.util.*;import java.util.regex.*;
final class ProtectedTranslation {
 interface Translator{String translate(String text)throws Exception;}
 interface Request{List<String> translate(List<String> inputs)throws Exception;}
 static final class InvalidResponse extends java.io.IOException{InvalidResponse(String message){super(message);}}
 static boolean invalid(Throwable e){e=ProviderFailure.unwrap(e);return e instanceof InvalidResponse||e instanceof org.json.JSONException||e instanceof yuri.vnsvault.shared.LiveRowFailure;}
 static boolean protectedText(String s){return s!=null&&(TranslationCore.PROTECTED.matcher(s).find()||s.indexOf('\r')>=0||s.indexOf('\n')>=0);}
 static final int MAX_SEGMENTS=12;
 /**
  * One normal masked request. Only an isolated rejected sentence may fall
  * back to separately translated natural-language spans, without sending
  * control codes/newlines to the model. Valid siblings are never requested again.
  */
 static List<String> batch(List<String> source,Request request)throws Exception{
  Batch masked=mask(source);List<String> restored;
  try{restored=masked.restore(request.translate(masked.inputs));}
  catch(Exception e){if(!invalid(e))throw e;restored=new ArrayList<>(Collections.nCopies(source.size(),""));}
  if(source.size()!=1||TranslationCore.valid(source.get(0),restored.get(0))||!protectedText(source.get(0)))return restored;
  return Collections.singletonList(segmented(source.get(0),request));
 }
 static String segmented(String original,Request request)throws Exception{
  Matcher m=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n").matcher(original);
  ArrayList<String> chunks=new ArrayList<>(),plain=new ArrayList<>();
  int cursor=0;
  while(m.find()){chunks.add(original.substring(cursor,m.start()));chunks.add(m.group());cursor=m.end();}
  chunks.add(original.substring(cursor));
  for(int i=0;i<chunks.size();i+=2){String span=chunks.get(i).trim();if(TranslationCore.useful(span)){if(plain.size()>=MAX_SEGMENTS)return "";plain.add(span);}}
  if(plain.isEmpty())return "";
  try{
   List<String> answers=request.translate(plain);if(answers==null||answers.size()!=plain.size())return "";
   int next=0;StringBuilder out=new StringBuilder();
   for(int i=0;i<chunks.size();i++){String chunk=chunks.get(i);if(i%2!=0||!TranslationCore.useful(chunk.trim())){out.append(chunk);continue;}
    String originalSpan=plain.get(next),tr=answers.get(next++);if(tr==null||tr.contains("⟦YURI_PH")||!TranslationCore.valid(originalSpan,tr))return "";
    int start=0,end=chunk.length();while(start<end&&chunk.charAt(start)<=32)start++;while(end>start&&chunk.charAt(end-1)<=32)end--;
    out.append(chunk.substring(0,start)).append(tr.trim()).append(chunk.substring(end));
   }
   String result=out.toString();return TranslationCore.valid(original,result)?result:"";
  }catch(Exception e){if(invalid(e))return "";throw e;}
 }
 static final class Batch{
  final List<String> originals,inputs;final List<List<String>> tokens=new ArrayList<>();
  Batch(List<String> source)throws ProviderFailure{
   originals=new ArrayList<>(source);inputs=new ArrayList<>(source.size());
   for(int i=0;i<source.size();i++){
    String text=source.get(i);if(!TranslationCore.useful(text)||text.contains("⟦YURI_PH"))throw new ProviderFailure("Bỏ qua mã hoặc văn bản game không hợp lệ",false);
    Matcher m=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n").matcher(text);
    ArrayList<String> slots=new ArrayList<>();StringBuffer masked=new StringBuffer();
    while(m.find()){String marker=marker(i,slots.size());slots.add(m.group());m.appendReplacement(masked,Matcher.quoteReplacement(marker));}m.appendTail(masked);
    tokens.add(slots);inputs.add(masked.toString());
   }
  }
  private static String marker(int row,int index){return "⟦YURI_PH"+row+"_"+index+"⟧";}
  List<String> restore(List<String> answers)throws java.io.IOException{
   if(answers==null||answers.size()!=originals.size())throw new InvalidResponse("Model trả sai số mục");
   ArrayList<String> restored=new ArrayList<>(answers.size());Pattern mask=Pattern.compile("⟦YURI_PH\\d+_\\d+⟧");
   for(int i=0;i<answers.size();i++){
    String answer=answers.get(i);if(answer==null){restored.add("");continue;}
    List<String> slots=tokens.get(i);Matcher m=mask.matcher(answer);StringBuffer text=new StringBuffer();int index=0;boolean safe=true;
    while(m.find()){if(index>=slots.size()||!m.group().equals(marker(i,index))){safe=false;break;}m.appendReplacement(text,Matcher.quoteReplacement(slots.get(index++)));}
    if(safe&&index==slots.size()){m.appendTail(text);String value=text.toString();restored.add(!value.contains("⟦YURI_PH")&&TranslationCore.valid(originals.get(i),value)?value:"");}
    else restored.add("");
   }
   return restored;
  }
 }
 static Batch mask(List<String> source)throws ProviderFailure{return new Batch(source);}
 static String translate(String original,Translator provider)throws Exception{
  if(!TranslationCore.useful(original))return original;
  // Match control codes and line breaks verbatim, leaving only natural-language chunks.
  Matcher m=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n").matcher(original);
  StringBuilder out=new StringBuilder();int cursor=0;
  while(m.find()){out.append(span(original.substring(cursor,m.start()),provider));out.append(m.group());cursor=m.end();}
  out.append(span(original.substring(cursor),provider));return out.toString();
 }
 static String span(String s,Translator provider)throws Exception{
  if(!TranslationCore.useful(s))return s;
  int begin=0,end=s.length();while(begin<end&&Character.isWhitespace(s.charAt(begin)))begin++;while(end>begin&&Character.isWhitespace(s.charAt(end-1)))end--;
  String tr=provider.translate(s.substring(begin,end));
  if(tr==null||tr.trim().isEmpty()||!TranslationCore.valid(s.substring(begin,end),tr)||tr.contains("⟦YURI_PH"))throw new InvalidResponse("Dịch vụ trả bản dịch rỗng hoặc không giữ văn bản.");
  return s.substring(0,begin)+tr.trim()+s.substring(end);
 }
}
