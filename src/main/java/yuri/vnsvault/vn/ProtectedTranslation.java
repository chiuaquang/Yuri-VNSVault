package yuri.vnsvault.vn;
import java.util.*;import java.util.regex.*;
final class ProtectedTranslation {
 interface Translator{String translate(String text)throws Exception;}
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
   if(answers==null||answers.size()!=originals.size())throw new java.io.IOException("Model trả sai số mục");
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
  if(tr==null||tr.trim().isEmpty())throw new ProviderFailure("Dịch vụ trả bản dịch rỗng",false);
  return s.substring(0,begin)+tr.trim()+s.substring(end);
 }
}
