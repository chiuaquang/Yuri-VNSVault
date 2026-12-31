package yuri.vnsvault.vn;
import java.util.*;import java.util.regex.*;
final class ProtectedTranslation {
 interface Translator{String translate(String text)throws Exception;}
 interface Request{List<String> translate(List<String> inputs)throws Exception;}
 static final class InvalidResponse extends java.io.IOException{InvalidResponse(String message){super(message);}}
 static boolean invalid(Throwable e){e=ProviderFailure.unwrap(e);return e instanceof InvalidResponse||e instanceof org.json.JSONException||e instanceof yuri.vnsvault.shared.LiveRowFailure;}
 static boolean protectedText(String s){return s!=null&&(TranslationCore.PROTECTED.matcher(s).find()||s.indexOf('\r')>=0||s.indexOf('\n')>=0);}
 static final int MAX_SEGMENTS=64, SEGMENT_BATCH=12, MAX_REPAIR_REQUESTS=12;
 /**
  * One normal masked request. Only an isolated rejected sentence may fall
  * back to separately translated natural-language spans, without sending
  * control codes/newlines to the model. Valid siblings are never requested again.
  */
 static List<String> batch(List<String> source,Request request)throws Exception{
  return batch(source,request,(a,b)->TranslationCore.valid(a,b),null);
 }
 static List<String> batch(List<String> source,Request request,String from,String to)throws Exception{
  // Resolve a wholly local batch first. Even HTTP 401/429, missing keys,
  // or an offline device must not block a verified standard game message.
  if(Thread.currentThread().isInterrupted())throw new InterruptedException();
  ArrayList<String> local=new ArrayList<>();boolean allLocal=!source.isEmpty();
  for(String line:source){String value=stockTranslation(line,from,to);local.add(value);if(value.isEmpty())allLocal=false;}
  if(allLocal)return local;
  return batch(source,request,(a,b)->TranslationCore.valid(a,b)&&!UntranslatedText.suspect(from,to,a,b),line->stockTranslation(line,from,to));
 }
 private static List<String> batch(List<String> source,Request request,java.util.function.BiPredicate<String,String> valid,java.util.function.Function<String,String> stockFallback)throws Exception{
  Batch masked=mask(source);List<String> restored;
  try{restored=masked.restore(request.translate(masked.inputs));}
  catch(Exception e){if(!invalid(e))throw e;restored=new ArrayList<>(Collections.nCopies(source.size(),""));}
  for(int i=0;i<source.size();i++)if(!valid.test(source.get(i),restored.get(i))){
   String local=stockFallback==null?"":stockFallback.apply(source.get(i));
   restored.set(i,valid.test(source.get(i),local)?local:"");
  }
  if(source.size()!=1||!restored.get(0).isEmpty()||!protectedText(source.get(0)))return restored;
  return Collections.singletonList(segmented(source.get(0),request,valid));
 }
 // Standard RPG Maker drain battle message (quantity, target, resource).
 // Recover only the exact grammar template, independently of game title,
 // without depending on an online provider. Never invent missing
 // IDs in arbitrary game text. The ordinary validator still must accept it.
 private static final Pattern STOCK_DRAIN=Pattern.compile("Stole (%[1-9][0-9]*) of (%[1-9][0-9]*)'s (%[1-9][0-9]*)!");
 static String stockTranslation(String text,String from,String to){
  if(text==null||!"vi".equals(to)||!("en".equals(from)||"auto".equals(from)))return "";
  String value=stockVietnamese(text);return !value.isEmpty()&&TranslationCore.valid(text,value)&&!UntranslatedText.suspect(from,to,text,value)?value:"";
 }
 static Map<String,String> missingStock(Collection<String> catalog,Map<String,String> already,String from,String to){
  LinkedHashMap<String,String> found=new LinkedHashMap<>();
  if(!"vi".equals(to)||!("en".equals(from)||"auto".equals(from)))return found;
  for(String text:catalog){
   if(already.containsKey(text))continue;
   String value=stockTranslation(text,from,to);if(!value.isEmpty())found.put(text,value);
  }
  return found;
 }
 private static String stockVietnamese(String text){
  Matcher m=STOCK_DRAIN.matcher(text);
  if(!m.matches())return "";
  return "Đã lấy "+m.group(1)+" "+m.group(3)+" của "+m.group(2)+"!";
 }
 static String segmented(String original,Request request)throws Exception{
  return segmented(original,request,TranslationCore::valid);
 }
 private static String segmented(String original,Request request,java.util.function.BiPredicate<String,String> valid)throws Exception{
  Matcher m=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n").matcher(original);
  ArrayList<String> chunks=new ArrayList<>(),plain=new ArrayList<>();
  int cursor=0;
  while(m.find()){chunks.add(original.substring(cursor,m.start()));chunks.add(m.group());cursor=m.end();}
  chunks.add(original.substring(cursor));
  for(int i=0;i<chunks.size();i+=2){String span=chunks.get(i).trim();if(TranslationCore.useful(span)){if(plain.size()>=MAX_SEGMENTS)return "";plain.add(span);}}
  if(plain.isEmpty())return "";
  // Bounded groups prevent long formatted messages from failing as a whole.
  // Keep valid fragments; individually repair only the rejected fragments.
  ArrayList<String> answers=new ArrayList<>(Collections.nCopies(plain.size(),""));
  int requests=0;
  for(int start=0;start<plain.size();start+=SEGMENT_BATCH){
   if(Thread.currentThread().isInterrupted())throw new InterruptedException();
   int end=Math.min(plain.size(),start+SEGMENT_BATCH);
   List<String> group=plain.subList(start,end),out=Collections.emptyList();
   requests++;
   try{out=request.translate(group);}catch(Exception e){if(!invalid(e))throw e;}
   if(out!=null&&out.size()==group.size())for(int i=0;i<group.size();i++)if(safeSpan(group.get(i),out.get(i),valid))answers.set(start+i,out.get(i));
  }
  for(int i=0;i<plain.size();i++)if(answers.get(i).isEmpty()){
   if(requests>=MAX_REPAIR_REQUESTS)return "";
   if(Thread.currentThread().isInterrupted())throw new InterruptedException();
   requests++;
   try{List<String> out=request.translate(Collections.singletonList(plain.get(i)));if(out==null||out.size()!=1||!safeSpan(plain.get(i),out.get(0),valid))return "";answers.set(i,out.get(0));}
   catch(Exception e){if(invalid(e))return "";throw e;}
  }
  int next=0;StringBuilder out=new StringBuilder();
  for(int i=0;i<chunks.size();i++){String chunk=chunks.get(i);if(i%2!=0||!TranslationCore.useful(chunk.trim())){out.append(chunk);continue;}
   String tr=answers.get(next++);
   int start=0,end=chunk.length();while(start<end&&chunk.charAt(start)<=32)start++;while(end>start&&chunk.charAt(end-1)<=32)end--;
   out.append(chunk.substring(0,start)).append(tr.trim()).append(chunk.substring(end));
  }
  String result=out.toString();return valid.test(original,result)?result:"";
 }
 private static boolean safeSpan(String original,String result,java.util.function.BiPredicate<String,String> valid){
  return result!=null&&!result.contains("⟦YURI_PH")&&valid.test(original,result);
 }
 static final class Batch{
  final List<String> originals,inputs;final List<List<String>> tokens=new ArrayList<>();
  Batch(List<String> source)throws ProviderFailure{
   originals=new ArrayList<>(source);inputs=new ArrayList<>(source.size());
   for(int i=0;i<source.size();i++){
    String text=source.get(i);if(!TranslationCore.useful(text)||text.contains("⟦YURI_PH"))throw new ProviderFailure("Bỏ qua mã hoặc văn bản game không hợp lệ",false);
    Matcher m=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n").matcher(text);
    ArrayList<String> slots=new ArrayList<>();StringBuffer masked=new StringBuffer();
    while(m.find()){String marker=marker(i,slots.size(),m.group());slots.add(m.group());m.appendReplacement(masked,Matcher.quoteReplacement(marker));}m.appendTail(masked);
    tokens.add(slots);inputs.add(masked.toString());
   }
  }
  private static boolean positional(String value){return yuri.vnsvault.shared.GameTextSafety.positional(value);}
  // Mark positional slots so a model can rearrange argument identities to
  // fit the target grammar without being given raw game control codes.
  private static String marker(int row,int index,String token){return "⟦YURI_PH"+row+"_"+index+(positional(token)?"_P"+token.substring(1):"")+"⟧";}
  List<String> restore(List<String> answers)throws java.io.IOException{
   if(answers==null||answers.size()!=originals.size())throw new InvalidResponse("Model trả sai số mục");
   ArrayList<String> restored=new ArrayList<>(answers.size());Pattern mask=Pattern.compile("⟦YURI_PH([0-9]+)_([0-9]+)(?:_P[0-9]+)?⟧");
   for(int i=0;i<answers.size();i++){
    String answer=answers.get(i);if(answer==null){restored.add("");continue;}
    List<String> slots=tokens.get(i);Matcher m=mask.matcher(answer);StringBuffer text=new StringBuffer();int index=0;boolean safe=true;boolean[] seen=new boolean[slots.size()];
    while(m.find()){
     int slot;
     try{slot=Integer.parseInt(m.group(2));}catch(NumberFormatException malformed){safe=false;break;}
     if(index>=slots.size()||slot<0||slot>=slots.size()||seen[slot]||!m.group().equals(marker(i,slot,slots.get(slot)))){safe=false;break;}
     // A movable group ends at the next anonymous placeholder, escape,
     // markup or newline. Never allow a marker to cross that boundary.
     int end=index+1;if(positional(slots.get(index)))while(end<slots.size()&&positional(slots.get(end)))end++;
     if(slot<index||slot>=end){safe=false;break;}
     seen[slot]=true;m.appendReplacement(text,Matcher.quoteReplacement(slots.get(slot)));
     while(index<slots.size()&&seen[index])index++;
    }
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
