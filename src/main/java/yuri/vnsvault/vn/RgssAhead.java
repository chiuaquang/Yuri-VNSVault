package yuri.vnsvault.vn;
import java.util.*;
/** Ordered, pre-extracted scenario neighbors. No script evaluation or new game scan. */
final class RgssAhead {
 private final List<String> text;
 private final List<String> groups;
 private final Map<String,Integer> positions;
 RgssAhead(Map<String,String> catalog){
  text=new ArrayList<>();groups=new ArrayList<>();positions=new HashMap<>();
  for(Map.Entry<String,String> row:catalog.entrySet()){
   if(text.size()>=100000)break;
   String context=row.getValue();
   if(context==null||!context.startsWith("TES English • "))continue;
   // scenario identifier ends where the field path begins
   int split=context.indexOf('/',"TES English • ".length());
   String group=split<0?context:context.substring(0,split);
   positions.put(row.getKey(),text.size());text.add(row.getKey());groups.add(group);
  }
 }
 List<String> after(Collection<String> current){
  LinkedHashSet<String> ahead=new LinkedHashSet<>();
  // Last matching current line is the closest to the next scenario line.
  Integer pos=null;for(String key:current){Integer found=positions.get(key);if(found!=null)pos=found;}
  if(pos==null)return Collections.emptyList();
  String group=groups.get(pos);
  for(int i=pos+1;i<text.size()&&i<=pos+24&&ahead.size()<12;i++){
   if(!group.equals(groups.get(i)))break;
   String key=text.get(i);if(!current.contains(key)&&TranslationCore.useful(key))ahead.add(key);
  }
  return new ArrayList<>(ahead);
 }
}
