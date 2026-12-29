package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** One-shot, local language suggestion. Returns a concrete suggestion, never an Auto result, and
 * this operation never writes a dictionary, preference, or game file. */
final class GameLanguageDetection {
 interface Detector { String identify(String sample)throws Exception; }
 private static final int ROWS=72, MAX_CALLS=10, MAX_WEIGHT=100;
 private static final String SIMPLIFIED="这过对说话们没个开关门见车书东为来与进时发后网让头会现从两难实当应体动给里将还样别边变觉听声着国长点书写词语认远气画战买卖学员乐无习万亿";
 private static final String TRADITIONAL="這過對說話們沒個開關門見車書東為來與進時發後網讓頭會現從兩難實當應體動給裡將還樣別邊變覺聽聲著國長點書寫詞語認遠氣畫戰買賣學員樂無習萬億";
 static final class Result {
  final String source;
  final List<String> candidates;
  final Map<String,Integer> evidence;
  final int sampleRows, coverage, errors;
  Result(String s,List<String> c,Map<String,Integer> e,int n,int v,int x){source=s;candidates=Collections.unmodifiableList(c);evidence=Collections.unmodifiableMap(e);sampleRows=n;coverage=v;errors=x;}
 }
 private static final class Row {
  final String text,family,direct;final int weight;
  Row(String t,String f,String d,int w){text=t;family=f;direct=d;weight=w;}
 }
 private static final class Group {
  final String family; final StringBuilder text=new StringBuilder(); int weight,rows;
  Group(String f){family=f;}
  String snippet(Row r){return r.text.substring(0,r.text.offsetByCodePoints(0,Math.min(100,r.text.codePointCount(0,r.text.length()))));}
  boolean room(Row r){return text.length()+snippet(r).length()+1<=1000&&rows<8;}
  void add(Row r){text.append(snippet(r)).append('\n');weight+=r.weight;rows++;}
 }
 private static Row row(String text,String context){
  if(!TranslationCore.safeSource(text,context))return null;
  String cleaned=LiveAutoLanguage.clean(text);if(cleaned.isEmpty())return null;
  final int end=cleaned.offsetByCodePoints(0,Math.min(300,cleaned.codePointCount(0,cleaned.length())));
  cleaned=cleaned.substring(0,end);int letters=0,kana=0,han=0,hangul=0,thai=0;
  EnumMap<Character.UnicodeScript,Integer> scripts=new EnumMap<>(Character.UnicodeScript.class);
  for(int i=0;i<cleaned.length();){int cp=cleaned.codePointAt(i);i+=Character.charCount(cp);if(!Character.isLetter(cp))continue;
   letters++;Character.UnicodeScript sc=Character.UnicodeScript.of(cp);scripts.put(sc,scripts.getOrDefault(sc,0)+1);
   if(sc==Character.UnicodeScript.HIRAGANA||sc==Character.UnicodeScript.KATAKANA)kana++;
   if(sc==Character.UnicodeScript.HAN)han++;
   if(sc==Character.UnicodeScript.HANGUL)hangul++;
   if(sc==Character.UnicodeScript.THAI)thai++;
  }
  if(letters<5)return null;
  String direct="";
  if(kana>=2&&(kana+han)*10>=letters*7)direct="ja";
  else if(hangul>=5&&hangul*10>=letters*7)direct="ko";
  else if(thai>=5&&thai*10>=letters*7)direct="th";
  Character.UnicodeScript top=Character.UnicodeScript.UNKNOWN;int most=0;
  for(Map.Entry<Character.UnicodeScript,Integer> e:scripts.entrySet())if(e.getValue()>most){top=e.getKey();most=e.getValue();}
  // Names/short UI labels are not reliable evidence for a Latin language.
  if(direct.isEmpty()&&letters<12&&top==Character.UnicodeScript.LATIN)return null;
  return new Row(cleaned,top.name(),direct,Math.min(MAX_WEIGHT,letters*((kana+han+hangul)*2>=letters?2:1)));
 }
 private static void vote(Map<String,Integer> votes,String code,int n){if(code!=null&&!code.isEmpty())votes.put(code,votes.getOrDefault(code,0)+n);}
 private static String normalize(String raw,String sample){
  if(raw==null)return "";String lower=raw.toLowerCase(Locale.ROOT);
  // The bundled identifier may give only zh, not its script. Do not silently
  // select Simplified when the sample has no discriminating Han characters.
  if(lower.equals("zh")){
   Set<Integer> seenS=new HashSet<>(),seenT=new HashSet<>();
   sample.codePoints().forEach(cp->{if(SIMPLIFIED.indexOf(cp)>=0&&TRADITIONAL.indexOf(cp)<0)seenS.add(cp);if(TRADITIONAL.indexOf(cp)>=0&&SIMPLIFIED.indexOf(cp)<0)seenT.add(cp);});
   if(seenS.size()>=2&&seenS.size()>2*seenT.size())return "zh-CN";
   if(seenT.size()>=2&&seenT.size()>2*seenS.size())return "zh-TW";
   return "zh";
  }
  if(lower.startsWith("zh")&&!(lower.contains("hans")||lower.contains("hant")||lower.endsWith("cn")||lower.endsWith("tw")))return "zh";
  String code=TranslationLanguage.detectedCode(raw);return code==null?"":code;
 }
 static Result analyze(TranslationCore.Catalog catalog,Detector detector){
  // Sample across the entire original catalog, not only the English title/menu
  // or the first script. Keep at most one useful row per stratified bucket.
  Row[] samples=new Row[ROWS];int index=0,size=Math.max(1,catalog.context.size());
  for(Map.Entry<String,String> e:catalog.context.entrySet()){
   TranslationCore.checkInterrupted();int bucket=(int)Math.min(ROWS-1,(long)index++*ROWS/size);
   if(catalog.rejected.contains(e.getKey()))continue;
   Row r=row(e.getKey(),e.getValue());if(r==null)continue;
   if(samples[bucket]==null||r.weight>samples[bucket].weight)samples[bucket]=r;
  }
  Map<String,Integer> votes=new LinkedHashMap<>();List<Group> groups=new ArrayList<>();Map<String,Group> last=new HashMap<>();int total=0,count=0;
  for(Row r:samples)if(r!=null){count++;total+=r.weight;if(!r.direct.isEmpty())vote(votes,r.direct,r.weight);else{
    Group g=last.get(r.family);if(g==null||!g.room(r)){g=new Group(r.family);groups.add(g);last.put(r.family,g);}g.add(r);
   }}
  // The language-ID model gets no source code, dictionary values, or game assets.
  // Bound its calls and sample bytes; keep unclassified evidence in denominator.
  groups.sort((a,b)->Integer.compare(b.weight,a.weight));int calls=0,failures=0;
  for(Group g:groups){
   TranslationCore.checkInterrupted();if(calls>=MAX_CALLS||failures>=2||detector==null)break;calls++;
   try{vote(votes,normalize(detector.identify(g.text.toString()),g.text.toString()),g.weight);}
   catch(InterruptedException e){Thread.currentThread().interrupt();throw new CancellationException("Đã hủy phát hiện ngôn ngữ");}
   catch(CancellationException e){throw e;}
   catch(Exception e){failures++;}
  }
  int classified=0;for(Integer value:votes.values())classified+=value;
  List<String> ranked=new ArrayList<>(votes.keySet());ranked.sort((a,b)->Integer.compare(votes.get(b),votes.get(a)));
  String strong="";Map<String,Integer> evidence=new LinkedHashMap<>();List<String> options=new ArrayList<>();
  for(String code:ranked){int weight=votes.get(code);int pct=total==0?0:(int)Math.round(weight*100.0/total);evidence.put(code,pct);
   if(weight>=12&&pct>=10&&options.size()<4){if("zh".equals(code)){if(!options.contains("zh-CN"))options.add("zh-CN");if(!options.contains("zh-TW"))options.add("zh-TW");}else if(!options.contains(code))options.add(code);}
  }
  if(count>=3&&classified>=30&&!ranked.isEmpty()){
   String top=ranked.get(0);int weight=votes.get(top),second=ranked.size()>1?votes.get(ranked.get(1)):0;
   if(!"zh".equals(top)&&weight*100L>=total*70L&&(weight-second)*100L>=total*30L)strong=top;
  }
  return new Result(strong,options,evidence,count,total==0?0:(int)Math.round(classified*100.0/total),catalog.errors.size());
 }
 static Result detect(Game game,Detector detector){
  if(!TranslationCore.supports(game))return new Result("",Collections.emptyList(),Collections.emptyMap(),0,0,0);
  return analyze(TranslationCore.extract(game),detector);
 }
 private static String localIdentify(String sample)throws Exception{
  try{return (String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("detectQuick",String.class).invoke(null,sample);}
  catch(InvocationTargetException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw e;}
 }
 private static String label(String code){return "zh".equals(code)?"Tiếng Trung (chưa rõ giản/phồn thể)":TranslationLanguage.label(code);}
 private static String summary(Result r){
  StringBuilder b=new StringBuilder("Mẫu văn bản gốc: ").append(r.sampleRows).append(" đoạn. ");
  for(Map.Entry<String,Integer> e:r.evidence.entrySet()){if(b.length()>300)break;b.append(label(e.getKey())).append(" ").append(e.getValue()).append("% • ");}
  b.append("Nhận diện bằng ngôn ngữ của văn bản, không phải tỷ lệ dịch.");
  if(r.errors>0)b.append("\nMột số tệp không đọc được (").append(r.errors).append("); kết quả chỉ dựa trên phần đọc được.");return b.toString();
 }
 private static boolean alive(Activity a){return !a.isFinishing()&&!a.isDestroyed();}
 /** Worker with cancellable progress. Callback is an explicit UI decision;
  * caller may stage the value rather than persist it until Save. */
 static void show(Activity a,Game game,String target,Consumer<String> onSelected){
  if(!alive(a))return;
  AtomicBoolean cancelled=new AtomicBoolean();Thread[] worker=new Thread[1];
  Runnable cancel=()->{cancelled.set(true);if(worker[0]!=null)worker[0].interrupt();};
  AlertDialog progress=new AlertDialog.Builder(a).setTitle("Tự động phát hiện ngôn ngữ")
   .setMessage("Đang đọc mẫu văn bản gốc…\nXử lý trên thiết bị, không gửi văn bản cho dịch vụ dịch.")
   .setNegativeButton("Hủy",(d,w)->cancel.run()).create();
  progress.setOnCancelListener(d->cancel.run());progress.show();
  worker[0]=new Thread(()->{
   Result result;
   try{result=detect(game,GameLanguageDetection::localIdentify);}
   catch(CancellationException e){return;}
   catch(Exception e){result=new Result("",Collections.emptyList(),Collections.emptyMap(),0,0,0);}
   final Result r=result;
   a.runOnUiThread(()->{
    if(!alive(a)||cancelled.get())return;if(progress.isShowing())progress.dismiss();
    if(!r.source.isEmpty()){
     if(r.source.equals(target)){
      new AlertDialog.Builder(a).setTitle("Phát hiện: "+label(r.source)).setMessage(summary(r)+"\n\nNgôn ngữ này đang là ngôn ngữ đích. Hãy đổi đích hoặc giữ nguồn hiện tại.").setPositiveButton("Đóng",null).show();return;
     }
     new AlertDialog.Builder(a).setTitle("Phát hiện: "+label(r.source)).setMessage(summary(r)+"\n\nDùng làm ngôn ngữ nguồn?")
      .setNegativeButton("Giữ nguyên",null).setPositiveButton("Dùng "+label(r.source),(d,w)->{if(alive(a))onSelected.accept(r.source);}).show();return;
    }
    if(r.candidates.isEmpty()){
     new AlertDialog.Builder(a).setTitle("Chưa phát hiện chắc chắn").setMessage(summary(r)+"\n\nHãy chọn thủ công ngôn ngữ nguồn. Nguồn hiện tại không đổi.").setPositiveButton("Đóng",null).show();return;
    }
    // Mixed/uncertain: don't overwrite the source and don't choose a dominant
    // language on behalf of the user. A concrete choice must be explicit.
    String[] labels=new String[r.candidates.size()];for(int i=0;i<labels.length;i++)labels[i]=label(r.candidates.get(i));int[] picked={-1};
    AlertDialog choices=new AlertDialog.Builder(a).setTitle("Chưa chắc chắn / nhiều ngôn ngữ")
     .setSingleChoiceItems(labels,-1,(d,w)->{picked[0]=w;((AlertDialog)d).getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);})
     .setNegativeButton("Giữ nguyên",null).setPositiveButton("Dùng nguồn đã chọn",(d,w)->{
      if(!alive(a)||picked[0]<0)return;String s=r.candidates.get(picked[0]);if(s.equals(target)){Toast.makeText(a,"Ngôn ngữ nguồn và đích phải khác nhau",Toast.LENGTH_LONG).show();return;}onSelected.accept(s);
     }).create();choices.show();choices.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
   });
  },"yuri-language-detect");worker[0].start();
 }
}
