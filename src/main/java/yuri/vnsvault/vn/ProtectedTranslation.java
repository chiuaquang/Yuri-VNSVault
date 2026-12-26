package yuri.vnsvault.vn;
import java.util.regex.*;
final class ProtectedTranslation {
 interface Translator{String translate(String text)throws Exception;}
 static String translate(String original,Translator provider)throws Exception{
  // Match control codes and line breaks verbatim, leaving only natural-language chunks.
  Matcher m=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n").matcher(original);
  StringBuilder out=new StringBuilder();int cursor=0;
  while(m.find()){out.append(span(original.substring(cursor,m.start()),provider));out.append(m.group());cursor=m.end();}
  out.append(span(original.substring(cursor),provider));return out.toString();
 }
 static String span(String s,Translator provider)throws Exception{
  if(!s.matches("(?s).*\\p{L}.*"))return s;
  int begin=0,end=s.length();while(begin<end&&Character.isWhitespace(s.charAt(begin)))begin++;while(end>begin&&Character.isWhitespace(s.charAt(end-1)))end--;
  String tr=provider.translate(s.substring(begin,end));
  if(tr==null||tr.trim().isEmpty())throw new ProviderFailure("Dịch vụ trả bản dịch rỗng",false);
  return s.substring(0,begin)+tr.trim()+s.substring(end);
 }
}
