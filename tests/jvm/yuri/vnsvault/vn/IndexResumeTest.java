package yuri.vnsvault.vn;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class IndexResumeTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  // Scale of reported MZ workshop: 36,589 candidates, already 18,779 saved.
  List<String> catalog=new ArrayList<>();
  Map<String,String> saved=new LinkedHashMap<>();
  for(int i=0;i<36589;i++){
   String key="Dialogue number "+i+" in a synthetic game.";
   catalog.add(key);
   if(i<18779)saved.put(key,"Bản dịch trước "+i);
  }
  Set<String> previously=new HashSet<>(saved.keySet());AtomicInteger requests=new AtomicInteger();
  AutoTranslationQueue.Result result=AutoTranslationQueue.run(catalog,20,batch->IndexTranslate.translate(batch,inputs->{
   requests.incrementAndGet();ArrayList<String> answers=new ArrayList<>();
   for(String input:inputs){if(previously.contains(input))throw new AssertionError("retranslated saved row");answers.add(input.replace("Dialogue number","Câu thoại số"));}
   return answers;
  }),new AutoTranslationQueue.Store(){public boolean has(String s){return saved.containsKey(s);}public void accept(Map<String,String> values){values.forEach(saved::putIfAbsent);}},
  new AutoTranslationQueue.Control(){public void await(){}public void backoff(long ms,String reason){}public void report(int r,int i,String e){}});
  check(result.remaining==0&&saved.size()==36589&&saved.get(catalog.get(0)).equals("Bản dịch trước 0")&&requests.get()==891,"resume 17,810 missing rows; no retranslation of 18,779 cached rows");
  List<String> longRows=new ArrayList<>();for(int i=0;i<20;i++)longRows.add("A long dialogue "+i+" "+ "word ".repeat(190));
  List<String> translated=IndexTranslate.translate(longRows,inputs->{
   int chars=inputs.stream().mapToInt(IndexTranslate::cost).sum();check(chars<=IndexTranslate.MAX_BATCH_CHARS,"request volume bounded");return inputs;
  });
  check(translated.equals(longRows),"bounded partitions preserve all positions");
  List<String> rows=Arrays.asList("Hello \\V[1]","Continue","Open the door","Good morning");
  AtomicInteger split=new AtomicInteger();
  translated=IndexTranslate.translate(rows,inputs->{split.incrementAndGet();if(inputs.size()>2)throw new ProtectedTranslation.InvalidResponse("truncated");return inputs.stream().map(t->t.replace("Hello","Xin chào").replace("Continue","Tiếp tục")).toList();});
  check(split.get()==3&&translated.get(0).equals("Xin chào \\V[1]")&&translated.get(1).equals("Tiếp tục")&&translated.size()==4,"recover oversized malformed batch and preserve control code");
  AtomicInteger partial=new AtomicInteger();translated=IndexTranslate.translate(rows,inputs->{partial.incrementAndGet();return Arrays.asList(inputs.get(0),"",inputs.get(2),inputs.get(3));});
  check(partial.get()==1&&translated.get(1).isEmpty()&&translated.get(0).equals(rows.get(0)),"valid siblings never retransmitted");
  IndexTranslate.RateGate gate=new IndexTranslate.RateGate();gate.delay(System.currentTimeMillis());
  try{gate.request(rows,inputs->{throw new AssertionError("sent during cooldown");},()->true,s->{});throw new AssertionError("stop ignored");}catch(InterruptedException expected){check(true,"stop cancels cooldown without another request");}
  gate.resumeAt=0;check(gate.request(rows,inputs->inputs,()->false,s->{}).equals(rows),"resume after cooldown");
 }
}
