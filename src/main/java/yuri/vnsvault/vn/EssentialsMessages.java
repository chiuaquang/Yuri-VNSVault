package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Pokémon Essentials XP native localization tables. Read only values of the
 * known message arrays/hashes; never translate the lookup key or run scripts. */
final class EssentialsMessages {
 static boolean name(String file){return "messages_core.dat".equalsIgnoreCase(file)||"messages_game.dat".equalsIgnoreCase(file);}
 private static void validate(MarshalScanner.Node root)throws IOException{
  if(!"[".equals(root.type)||root.list.size()<2||root.list.size()>64||!"[".equals(root.list.get(0).type))throw new IOException("Bảng thoại Essentials không hợp lệ");
  for(MarshalScanner.Node group:root.list)if(!"0".equals(group.type)&&!"[".equals(group.type)&&!"{".equals(group.type)&&!"}".equals(group.type))throw new IOException("Bảng thoại Essentials không hợp lệ");
 }
 static List<MarshalScanner.Field> fields(byte[] bytes)throws IOException{
  MarshalScanner.Node root=new MarshalScanner(bytes).parse();validate(root);ArrayList<MarshalScanner.Field> out=new ArrayList<>();
  collect(root,"/essentials",Collections.newSetFromMap(new IdentityHashMap<>()),out);return out;
 }
 private static void collect(MarshalScanner.Node n,String path,Set<MarshalScanner.Node> seen,List<MarshalScanner.Field> out)throws IOException{
  TranslationCore.checkInterrupted();if(!seen.add(n))return;
  if(n.start>=0&&n.s!=null){if(TranslationCore.safeSource(n.s,path))out.add(new MarshalScanner.Field(n.s,path,n.start,n.end,n.utf8));return;}
  if(!"[".equals(n.type)&&!"{".equals(n.type)&&!"}".equals(n.type))return;
  for(int i=0;i<n.list.size();i++)collect(n.list.get(i),path+"/"+i,seen,out);
 }
 private static void keys(MarshalScanner.Node n,Set<MarshalScanner.Node> seen,Set<Integer> blocked,boolean key)throws IOException{
  TranslationCore.checkInterrupted();if(key&&n.start>=0){blocked.add(n.start);return;}if(!seen.add(n))return;
  for(MarshalScanner.Node k:n.keys)keys(k,Collections.newSetFromMap(new IdentityHashMap<>()),blocked,true);
  for(MarshalScanner.Node v:n.list)keys(v,seen,blocked,key);
  for(MarshalScanner.Node v:n.fields.values())keys(v,seen,blocked,key);
 }
 static byte[] patch(byte[] bytes,Map<String,String> dict,String context,boolean englishOnly)throws IOException{
  MarshalScanner.Node root=new MarshalScanner(bytes).parse();validate(root);List<MarshalScanner.Field> rows=new ArrayList<>();collect(root,"/essentials",Collections.newSetFromMap(new IdentityHashMap<>()),rows);
  Set<Integer> blocked=new HashSet<>();keys(root,Collections.newSetFromMap(new IdentityHashMap<>()),blocked,false);
  TreeMap<Integer,MarshalScanner.Field> changes=new TreeMap<>();for(MarshalScanner.Field f:rows){String value=dict.get(f.text);if(f.writableUtf8&&!blocked.contains(f.start)&&!Objects.equals(f.text,value)&&TranslationCore.safeSource(f.text,context+f.context)&&(!englishOnly||RenpySourceFilter.englishScript(f.text))&&TranslationCore.valid(f.text,value))changes.put(f.start,f);}
  ByteArrayOutputStream out=new ByteArrayOutputStream();int pos=0;for(MarshalScanner.Field f:changes.values()){if(f.start<pos)continue;out.write(bytes,pos,f.start-pos);byte[] encoded=dict.get(f.text).getBytes(StandardCharsets.UTF_8);out.write('"');MarshalScanner.length(out,encoded.length);out.write(encoded);pos=f.end;}out.write(bytes,pos,bytes.length-pos);return out.toByteArray();
 }
}
