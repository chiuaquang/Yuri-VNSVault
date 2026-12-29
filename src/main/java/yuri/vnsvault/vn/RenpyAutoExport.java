package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;

/** Resolve already-saved Auto text against actual native localized scripts.
 * Never add language catalogs to the translation queue, guess a dialogue ID,
 * execute game code, or duplicate an old string key / dialogue ID. */
final class RenpyAutoExport {
 static final class Candidate {
  final String path,body,comparison;final boolean base;
  final Set<String> matches=new LinkedHashSet<>();
  Candidate(String p,String body,String text,boolean base){path=p;this.body=body;this.comparison=body.replaceAll("(?m)^    # [^\\n]*\\n","");this.base=base;matches.add(RenpyLocalization.normalized(text));}
 }
 static void offer(Map<String,Candidate> rows,Set<String> ambiguous,String key,Candidate next){
  if(ambiguous.contains(key))return;Candidate old=rows.get(key);
  if(old==null){rows.put(key,next);return;}
  if(old.comparison.equals(next.comparison)){old.matches.addAll(next.matches);return;}
  // A matched original-script mapping wins; conflicting localized aliases
  // otherwise remain in the live dictionary/fallback rather than guessing.
  if(old.base&&!next.base)return;
  if(next.base&&!old.base){rows.put(key,next);return;}
  rows.remove(key);ambiguous.add(key);
 }
 static String packedPath(String path){
  if(path.startsWith("tl/")){int slash=path.indexOf('/',3);if(slash<0)return "";path=path.substring(slash+1);}
  if(path.toLowerCase(Locale.ROOT).endsWith(".rpyc"))path=path.substring(0,path.length()-1);
  return path.toLowerCase(Locale.ROOT).endsWith(".rpy")?"yuri_generated/packed/"+path:"";
 }
 static String oldNew(String old,String value,String targetId,String source){return "translate "+targetId+" strings:\n    # Yuri source: \""+RenpyLocalization.encode(source,'"')+"\"\n    old \""+RenpyLocalization.encode(old,'"')+"\"\n    new \""+RenpyLocalization.encode(value,'"')+"\"\n\n";}
 static void packed(TranslationCore.Catalog catalog,Map<String,String> lookup,Map<String,Candidate> ids,Set<String> ambiguousIds,Map<String,Candidate> strings,Set<String> ambiguousStrings,String targetId,boolean base){
  for(Map.Entry<String,String> row:lookup.entrySet()){
   TranslationCore.checkInterrupted();String source=row.getKey(),value=row.getValue();List<RenpyPackedScripts.DialogueRef> refs=catalog.packedDialogue.get(source);if(refs==null)continue;
   if(!TranslationCore.valid(source,value)||source.equals(value))continue;
   for(RenpyPackedScripts.DialogueRef ref:refs){
    String path=packedPath(ref.path);if(path.isEmpty())continue;
    offer(ids,ambiguousIds,ref.id,new Candidate(path,"translate "+targetId+" "+ref.id+":\n    # \""+RenpyLocalization.encode(source,'"')+"\"\n"+ref.statement(value)+"\n",source,base));
   }
  }
  for(Map.Entry<String,String> row:lookup.entrySet()){
   TranslationCore.checkInterrupted();String source=row.getKey(),value=row.getValue();List<RenpyPackedScripts.StringRef> refs=catalog.packedStrings.get(source);if(refs==null)continue;
   if(!TranslationCore.valid(source,value)||source.equals(value))continue;
   for(RenpyPackedScripts.StringRef ref:refs){
    String path=packedPath(ref.path);if(path.isEmpty()||!TranslationCore.valid(ref.old,value)||ref.old.equals(value))continue;
    offer(strings,ambiguousStrings,ref.old,new Candidate(path,oldNew(ref.old,value,targetId,source),source,base));
   }
  }
 }
 static boolean singleSay(RenpyLocalization.Script s,RenpyLocalization.Block b,RenpyLocalization.Entry e){
  for(int i=b.start+1;i<b.end;i++){
   String line=s.lines[i].trim();if(i<e.line||i>e.lastLine)if(!line.isEmpty()&&!line.startsWith("#"))return false;
  }
  return true;
 }
 static void loose(Game g,String source,String targetId,Map<String,String> lookup,Map<String,Candidate> ids,Set<String> ambiguousIds,Map<String,Candidate> strings,Set<String> ambiguousStrings,Set<File> seen)throws IOException{
  for(RenpyLocalization.Script s:RenpyLocalization.sourceScripts(g.root(),source)){
   TranslationCore.checkInterrupted();if(!seen.add(s.file.getCanonicalFile())||s.generated)continue;String path="yuri_generated/"+s.relative;
   for(RenpyLocalization.Block b:s.blocks){
    if("strings".equals(b.id)){
     for(RenpyLocalization.Entry e:b.entries){String value=e.translated(lookup);if(value==null||e.oldKey==null||!TranslationCore.valid(e.oldKey,value)||e.oldKey.equals(value))continue;
      offer(strings,ambiguousStrings,e.oldKey,new Candidate(path,oldNew(e.oldKey,value,targetId,e.effective()),e.effective(),false));}
    }else if(b.entries.size()==1){
     RenpyLocalization.Entry e=b.entries.get(0);String value=e.translated(lookup);
     if(value!=null&&singleSay(s,b,e))offer(ids,ambiguousIds,b.id,new Candidate(path,"translate "+targetId+" "+b.id+":\n    # \""+RenpyLocalization.encode(e.effective(),'"')+"\"\n"+e.replace(s.lines,value)+"\n\n",e.effective(),false));
    }
   }
  }
 }
 static void emit(Map<String,Candidate> candidates,Set<String> occupied,Map<String,StringBuilder> files,File dir,Set<String> owned,boolean preserve,Set<String> matched,String mark)throws IOException{
  for(Map.Entry<String,Candidate> entry:candidates.entrySet()){
   TranslationCore.checkInterrupted();Candidate c=entry.getValue();if(occupied.contains(entry.getKey()))continue;
   File dest=RenpyLocalization.safe(dir,new File(dir,c.path));
   if(preserve&&((dest.exists()&&!owned.contains(c.path)&&!RenpyLocalization.ownedFile(dest))||(!dest.exists()&&new File(dest.getPath()+"c").exists())))continue;
   files.computeIfAbsent(c.path,k->new StringBuilder(RenpyLocalization.MARK).append("\n").append(mark).append("\n# Verified source mapping for already saved Auto text.\n")).append(c.body);
   occupied.add(entry.getKey());matched.addAll(c.matches);
  }
 }
 static void append(Game g,RenpyLocalization.Result result,TranslationCore.Catalog base,File dir,Map<String,String> lookup,Set<String> occupiedIds,Set<String> occupiedKeys,Set<String> matched,Set<String> owned,boolean preserve,String mark,String targetId)throws IOException{
  Map<String,Candidate> ids=new LinkedHashMap<>(),strings=new LinkedHashMap<>();Set<String> ambiguousIds=new HashSet<>(),ambiguousStrings=new HashSet<>();
  packed(base,lookup,ids,ambiguousIds,strings,ambiguousStrings,targetId,true);
  // Auto extraction still uses the root scripts. Reconcile only the dictionary
  // already saved during gameplay with native translations shipped in the game.
  Set<String> aliases=new LinkedHashSet<>(),seenLanguages=new LinkedHashSet<>();List<String> languages=new ArrayList<>(RenpyLocalization.LANGUAGE_DIRS.keySet());Collections.sort(languages);
  for(String code:languages){List<String> names=Arrays.asList(RenpyLocalization.LANGUAGE_DIRS.get(code));if(names.contains(targetId))continue;aliases.addAll(names);seenLanguages.add(code);}
  if(!aliases.isEmpty()){
   TranslationCore.Catalog localized=new TranslationCore.Catalog();RenpyPackedScripts.appendMatched(g,localized,true,aliases,lookup.keySet());
   packed(localized,lookup,ids,ambiguousIds,strings,ambiguousStrings,targetId,false);
   Set<File> seen=new HashSet<>();for(String code:seenLanguages)loose(g,code,targetId,lookup,ids,ambiguousIds,strings,ambiguousStrings,seen);
  }
  Map<String,StringBuilder> files=new LinkedHashMap<>();
  emit(ids,occupiedIds,files,dir,owned,preserve,matched,mark);
  emit(strings,occupiedKeys,files,dir,owned,preserve,matched,mark);
  for(Map.Entry<String,StringBuilder> e:files.entrySet())result.files.merge(e.getKey(),e.getValue().toString(),(a,b)->a+"\n"+b);
 }
}
