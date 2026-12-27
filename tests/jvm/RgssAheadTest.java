package yuri.vnsvault.vn;
import java.util.*;
public class RgssAheadTest{
 public static void main(String[] args){
  LinkedHashMap<String,String> rows=new LinkedHashMap<>();
  rows.put("Hello student","TES English • story_en/0");
  rows.put("First reply","TES English • story_en/1");
  rows.put("Second reply","TES English • story_en/2");
  rows.put("Other scenario","TES English • elsewhere_en/0");
  rows.put("Unrelated text","Map003/1");
  RgssAhead a=new RgssAhead(rows);
  if(!a.after(Arrays.asList("Hello student")).equals(Arrays.asList("First reply","Second reply")))throw new AssertionError("scenario order");
  if(!a.after(Arrays.asList("Hello student","First reply")).equals(Arrays.asList("Second reply")))throw new AssertionError("last matched line");
  if(!a.after(Arrays.asList("Unrelated text")).isEmpty())throw new AssertionError("not dynamic TES");
  System.out.println("PASS TES prefetch follows scenario order, excludes unrelated scenario and code");
 }
}
