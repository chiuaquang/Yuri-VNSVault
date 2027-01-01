package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Native language option in the game's original menu. Never force preference
 * language, register an overlay, or replace the original file on disk. */
final class RenpyLanguageMenu {
 private static final String BUTTON="textbutton \"Tiếng Việt\" action Language(\"vietnamese\")";
 private static final Pattern SCREEN=Pattern.compile("^screen\\s+(preferences|settings|language_select|language_selection|language_menu|language)(?:\\s*\\([^)]*\\))?\\s*:\\s*(?:#.*)?$");
 private static final Pattern LANGUAGE=Pattern.compile("^textbutton\\s+.+?\\baction\\s+Language\\s*\\([^\\r\\n]+\\)\\s*(?:#.*)?$");
 private static final Pattern TARGET=Pattern.compile("Language\\s*\\(\\s*['\"]vietnamese['\"]\\s*\\)");
 static String patchSource(String text){
  // Only modify a positively identified, ordinary screen-language group.
  // Ambiguous/custom screens are left intact.
  if(text.contains("\t"))return null;
  // Inline docstrings elsewhere do not affect the settings block. Reject
  // unbalanced triple quotes across physical lines so a string can't masquerade as a screen.
  for(String line:text.split("\r?\n",-1))for(String delimiter:Arrays.asList("\"\"\"","'''")){
   int count=0,at=0;while((at=line.indexOf(delimiter,at))>=0){count++;at+=3;}
   if((count&1)!=0)return null;
  }
  String sep=text.contains("\r\n")?"\r\n":"\n";
  String[] lines=text.split("\\r?\\n",-1);List<String> out=new ArrayList<>(Arrays.asList(lines));boolean changed=false,already=false;
  for(int i=lines.length-1;i>=0;i--){
   if(!SCREEN.matcher(lines[i].replaceFirst("^\\uFEFF","")).matches())continue;
   int end=i+1;while(end<lines.length&&(lines[end].trim().isEmpty()||RenpyLocalization.indent(lines[end])>0||lines[end].trim().startsWith("#")))end++;
   int insert=-1,indent=-1;boolean exists=false;
   for(int j=i+1;j<end;j++){
    String line=lines[j].trim();if(TARGET.matcher(line).find()){exists=true;break;}
    if(!LANGUAGE.matcher(line).matches())continue;
    int n=RenpyLocalization.indent(lines[j]),parent=j-1;
    while(parent>i&&(lines[parent].trim().isEmpty()||lines[parent].trim().startsWith("#")||RenpyLocalization.indent(lines[parent])>=n))parent--;
    String holder=lines[parent].trim();
    if(holder.startsWith("for ")&&holder.endsWith(":")){
     int loopIndent=RenpyLocalization.indent(lines[parent]);int k=parent+1;
     while(k<end&&(lines[k].trim().isEmpty()||RenpyLocalization.indent(lines[k])>loopIndent))k++;
     int up=parent-1;while(up>i&&(lines[up].trim().isEmpty()||lines[up].trim().startsWith("#")||RenpyLocalization.indent(lines[up])>=loopIndent))up--;
     if(lines[up].trim().matches("(?:hbox|vbox)(?:\\s+[^:]*)?:")){insert=k;indent=loopIndent;}
    }else if(holder.matches("(?:hbox|vbox)(?:\\s+[^:]*)?:")){insert=j+1;indent=n;}
   }
   if(exists){already=true;continue;}
   if(insert>=0){out.add(insert,String.join("",Collections.nCopies(indent," "))+BUTTON);changed=true;}
  }
  return changed?String.join(sep,out):already?text:null;
 }
 interface Decoder {String recover(byte[] pickle)throws Exception;}
 static final class MenuExport {
  final Map<String,String> files;final String info;
  MenuExport(Map<String,String> files,String info){this.files=files;this.info=info;}
 }
 static MenuExport export(Game g,Decoder decoder)throws IOException{
  File root=new Game.Probe(g.root()).find("game");
  if(root==null||!root.isDirectory())return missing("Không tìm thấy thư mục game.");
  File source=new File(root,"screens.rpy"),compiled=new File(root,"screens.rpyc");
  String original=null;boolean recovered=false;
  if(source.exists()){
   if(!source.isFile()||!source.getCanonicalFile().equals(source.getAbsoluteFile())||source.length()>=4*1024*1024)return missing("Không đọc được screens.rpy gốc.");
   original=TranslationCore.read(source);
  }else{
   byte[] raw=null;
   if(compiled.exists()){
    if(!compiled.isFile()||!compiled.getCanonicalFile().equals(compiled.getAbsoluteFile())||compiled.length()>8*1024*1024)return missing("Không đọc được screens.rpyc gốc.");
    raw=TranslationCore.bytes(compiled);
   }else{
    // Inspect only original archive entries. Do not extract or execute them.
    Map<String,RenpyPackedScripts.Source> files=new LinkedHashMap<>();File[] archives=root.listFiles((d,n)->n.toLowerCase(Locale.ROOT).endsWith(".rpa"));
    if(archives!=null){Arrays.sort(archives,Comparator.comparing(File::getName));
     for(File f:archives){TranslationCore.checkInterrupted();if(!f.getCanonicalFile().equals(f.getAbsoluteFile()))continue;
      try{RenpyPackedScripts.archive(f,false,Collections.emptySet(),files);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}
     }
    }
    RenpyPackedScripts.Source archived=files.get("screens.rpy");
    if(archived!=null)original=new String(archived.read(),java.nio.charset.StandardCharsets.UTF_8);
    else if(files.containsKey("screens.rpyc"))raw=files.get("screens.rpyc").read();
   }
   if(original==null&&raw!=null&&decoder!=null){
    try{
     byte[] pickle=RenpyPackedScripts.pickleData(raw);
     if(pickle.length>8*1024*1024)return missing("screens.rpyc quá lớn để khôi phục an toàn.");
     // Validate as inert data first; the Python decoder uses no game runtime.
     new RenpyPackedScripts.Reader(pickle).read();
     original=decoder.recover(pickle);recovered=true;
    }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception|LinkageError e){return missing("Chưa khôi phục được screens.rpy gốc; không thay thế menu của game.");}
   }
  }
  if(original==null||original.isEmpty()||original.length()>4*1024*1024)return missing("Chưa có screens.rpy gốc có thể đọc; bản dịch vẫn được xuất.");
  String patched=patchSource(original);
  if(patched==null)return missing("Không nhận diện được nhóm Ngôn ngữ trong screens.rpy gốc; giữ nguyên menu.");
  return new MenuExport(Collections.singletonMap("screens.rpy",patched),
   recovered?"Đã khôi phục screens.rpy từ screens.rpyc gốc và thêm lựa chọn Tiếng Việt.":"Đã xuất screens.rpy gốc với lựa chọn Tiếng Việt.");
 }
 static MenuExport missing(String reason){return new MenuExport(Collections.emptyMap(),reason);}
 static void retireLegacy(Game g)throws IOException{
  File root=new Game.Probe(g.root()).find("game");if(root==null||!root.isDirectory())return;
  File[] files=root.listFiles();if(files==null)return;
  for(File d:files){
   if(!d.isDirectory()||!d.getName().matches("yuri_language(?:_[0-9]+)?")||!d.getCanonicalFile().equals(d.getAbsoluteFile()))continue;
   File f=new File(d,"screens.rpy");
   if(!f.isFile()||!f.getCanonicalFile().equals(f.getAbsoluteFile())||!RenpyLocalization.ownedFile(f)||!TranslationCore.read(f).contains("# Native Vietnamese choice in the existing settings layout (compiled-only safe)."))continue;
   File c=RenpyLocalization.safe(root,new File(f.getPath()+"c"));
   if(c.exists()&&!c.delete())throw new IOException("Không dọn được cache nút ngôn ngữ cũ");
   if(!f.delete())throw new IOException("Không dọn được file chọn ngôn ngữ cũ");
  }
  for(File f:files){
   if(!f.getName().matches("zz_yuri_vietnamese_(?:lang|screens)(?:_[0-9]+)?\\.rpy")||!f.getCanonicalFile().equals(f.getAbsoluteFile())||!RenpyLocalization.ownedFile(f))continue;
   String body=TranslationCore.read(f);
   if(!body.contains("# Portable translation: select the exported language at startup.")&&!body.contains("# Vietnamese option for Settings / Language; original screens.rpy remains intact."))continue;
   File compiled=RenpyLocalization.safe(root,new File(f.getPath()+"c"));
   if(compiled.exists()&&!compiled.delete())throw new IOException("Không dọn được cache nút ngôn ngữ cũ");
   if(!f.delete())throw new IOException("Không dọn được file chọn ngôn ngữ cũ");
  }
 }
}
