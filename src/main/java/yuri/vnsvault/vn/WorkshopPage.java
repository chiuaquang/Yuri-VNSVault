package yuri.vnsvault.vn;
import java.util.*;
import java.util.function.BiPredicate;

/** Work on a background thread: scan once, keep only 20 rows plus the last
 * page for out-of-range navigation. No full filtered list or view allocation. */
final class WorkshopPage {
 static final int LIMIT=20;
 static final class Result {
  final int page,matches,done,total;
  final List<String> rows;
  Result(int p,int m,int d,int t,List<String> r){page=p;matches=m;done=d;total=t;rows=r;}
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe){
  int page=Math.max(0,requested),count=0,done=0;
  long start=(long)page*LIMIT;
  ArrayList<String> rows=new ArrayList<>(LIMIT);ArrayDeque<String> tail=new ArrayDeque<>(LIMIT);
  String q=query.toLowerCase(Locale.ROOT);
  for(Map.Entry<String,String> entry:catalog.entrySet()){
   TranslationCore.checkInterrupted();String key=entry.getKey(),translated=dict.get(key);
   if(translated!=null)done++;
   if(!matches(key,translated,q))continue;
   if(count>=start&&count<start+LIMIT)rows.add(key);
   if(tail.size()==LIMIT)tail.removeFirst();tail.addLast(key);count++;
  }
  if(includeExtra)for(Map.Entry<String,String> entry:dict.entrySet()){
   TranslationCore.checkInterrupted();String key=entry.getKey();
   if(catalog.containsKey(key)||!safe.test(key,"")||!matches(key,entry.getValue(),q))continue;
   if(count>=start&&count<start+LIMIT)rows.add(key);
   if(tail.size()==LIMIT)tail.removeFirst();tail.addLast(key);count++;
  }
  int last=count==0?0:(count-1)/LIMIT;
  if(page>last){page=last;rows.clear();int skip=tail.size()-(count-page*LIMIT);for(String key:tail)if(skip--<=0)rows.add(key);}
  return new Result(page,count,done,catalog.size(),rows);
 }
 private static boolean matches(String key,String value,String q){return q.isEmpty()||key.toLowerCase(Locale.ROOT).contains(q)||(value!=null&&value.toLowerCase(Locale.ROOT).contains(q));}
}
