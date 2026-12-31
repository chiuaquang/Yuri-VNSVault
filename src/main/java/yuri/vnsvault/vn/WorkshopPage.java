package yuri.vnsvault.vn;
import java.util.*;
import java.io.File;
import org.json.JSONArray;
import java.util.function.BiPredicate;

/** Create a lightweight source/key index in the background. Navigation only
 * slices 20 references; it never revalidates or rescans the whole catalog. */
final class WorkshopPage {
 static final int LIMIT=20;
 static final class Result {
  final int page,matches,done,total,excluded,unchanged;
  final List<String> rows;
  Result(int p,int m,int d,int t,int e,int u,List<String> r){page=p;matches=m;done=d;total=t;excluded=e;unchanged=u;rows=r;}
 }
 static final class SourceIndex {
  private final List<String> keys;
  private SourceIndex(List<String> keys){this.keys=Collections.unmodifiableList(keys);}
 }
 static final class Index {
  private final List<String> all,missing,keys;
  final int matches,done,total,excluded,unchanged;
  private Index(List<String> all,List<String> missing,int d,int t,int e,int u){
   this.all=Collections.unmodifiableList(all);this.missing=Collections.unmodifiableList(missing);keys=this.all;
   matches=keys.size();done=d;total=t;excluded=e;unchanged=u;
  }
  private Index(Index base,List<String> keys){
   all=base.all;missing=base.missing;this.keys=keys;
   matches=keys.size();done=base.done;total=base.total;excluded=base.excluded;unchanged=base.unchanged;
  }
  Index select(boolean missingOnly){
   List<String> selected=missingOnly?missing:all;
   return selected==keys?this:new Index(this,selected);
  }
  Result page(int requested){
   int p=Math.min(Math.max(0,requested),matches==0?0:(matches-1)/LIMIT);
   int start=p*LIMIT,end=start+Math.min(LIMIT,matches-start);
   return new Result(p,matches,done,total,excluded,unchanged,keys.subList(start,end));
  }
 }
 static SourceIndex source(Map<String,String> catalog,BiPredicate<String,String> safe){
  ArrayList<String> accepted=new ArrayList<>(catalog.size());
  for(Map.Entry<String,String> entry:catalog.entrySet()){
   TranslationCore.checkInterrupted();
   if(safe.test(entry.getKey(),entry.getValue()))accepted.add(entry.getKey());
  }
  return new SourceIndex(accepted);
 }
 static Index index(SourceIndex approved,Map<String,String> catalog,Map<String,String> dict,String query,boolean includeExtra,BiPredicate<String,String> safe,Set<String> sourceSkips,boolean missingOnly){
  int done=0,total=0,excluded=0,unchanged=0;
  ArrayList<String> keys=new ArrayList<>(query.isEmpty()?approved.keys.size():Math.min(approved.keys.size(),256)),missingKeys=new ArrayList<>();
  String q=query.toLowerCase(Locale.ROOT);
  for(String key:approved.keys){
   TranslationCore.checkInterrupted();String translated=dict.get(key);
   if(translated!=null){done++;total++;if(key.equals(translated))unchanged++;}
   else if(sourceSkips.contains(key))excluded++;
   else total++;
   if(matches(key,translated,q)){keys.add(key);if(translated==null&&!sourceSkips.contains(key))missingKeys.add(key);}
  }
  if(includeExtra)for(Map.Entry<String,String> entry:dict.entrySet()){
   TranslationCore.checkInterrupted();String key=entry.getKey();
   if(catalog.containsKey(key)||!safe.test(key,"")||!matches(key,entry.getValue(),q))continue;
   keys.add(key);
  }
  return new Index(keys,missingKeys,done,total,excluded,unchanged).select(missingOnly);
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe){
  return build(catalog,dict,query,requested,includeExtra,safe,Collections.emptySet());
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe,Set<String> sourceSkips){
  return build(catalog,dict,query,requested,includeExtra,safe,sourceSkips,false);
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe,Set<String> sourceSkips,boolean missingOnly){
  return index(source(catalog,safe),catalog,dict,query,includeExtra,safe,sourceSkips,missingOnly).page(requested);
 }
 // Exact language-skip keys are private metadata, never written into the
 // game or translation dictionary. An explicit rerun rechecks these keys.
 static File skippedFile(File dictionary){return new File(new File(dictionary.getParentFile().getParentFile(),"source-skips-v1"),dictionary.getName());}
 static Set<String> readSourceSkips(File dictionary){
  File file=skippedFile(dictionary);if(!file.isFile())return Collections.emptySet();
  try{JSONArray rows=new JSONArray(TranslationCore.read(file));if(rows.length()>100000)return Collections.emptySet();Set<String> result=new HashSet<>();for(int i=0;i<rows.length();i++){String row=rows.optString(i,"");if(!row.isEmpty())result.add(row);}return Collections.unmodifiableSet(result);}
  catch(Exception e){return Collections.emptySet();}
 }
 static void saveSourceSkips(File dictionary,Set<String> skipped)throws Exception{
  if(skipped.size()>100000)throw new java.io.IOException("Danh sách bỏ qua quá lớn");
  yuri.vnsvault.shared.TranslationStorage.write(skippedFile(dictionary),new JSONArray(skipped).toString());
 }
 // The UI and notification show one decimal. Never round a pending job
 // up to 100.0% (or to a visually full progress bar).
 static double percent(int done,int total,int excluded){return total<=0?(excluded>0?100:0):done>=total?100:Math.min(99.9,100.0*Math.max(0,done)/total);}
 private static boolean matches(String key,String value,String q){return q.isEmpty()||key.toLowerCase(Locale.ROOT).contains(q)||(value!=null&&value.toLowerCase(Locale.ROOT).contains(q));}
}
