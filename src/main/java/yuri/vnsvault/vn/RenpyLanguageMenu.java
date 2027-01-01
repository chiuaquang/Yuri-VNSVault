package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;

/** Portable language selection for a Vietnamese Ren'Py translation.
 * Do not rewrite screens.rpy, override the player's saved preference,
 * register an overlay or execute game code during export. */
final class RenpyLanguageMenu {
 static final String FILE="zz_vietnamese_lang.rpy";
 private static final String COMMENT="# Thêm tiếng Việt vào bộ chọn ngôn ngữ và đặt làm mặc định.";
 static String script(){
  return RenpyLocalization.MARK+"\n"+COMMENT+"\n"+
   "init 999 python:\n"+
   "    # config.default_language only applies when no language was previously selected.\n"+
   "    if hasattr(config, 'default_language'):\n"+
   "        config.default_language = \"vietnamese\"\n"+
   "    # Only games with the matching dynamic language registry use this adapter.\n"+
   "    if (isinstance(globals().get('LANGUAGES'), list)\n"+
   "            and all(isinstance(row, (list, tuple)) and len(row) == 2 for row in LANGUAGES)\n"+
   "            and isinstance(globals().get('LOCALE_LANGUAGE'), dict)\n"+
   "            and 'LANGUAGE_FALLBACK' in globals()\n"+
   "            and callable(globals().get('available_languages'))\n"+
   "            and callable(globals().get('detect_language'))):\n"+
   "        if not any(code == \"vietnamese\" for code, name in LANGUAGES):\n"+
   "            LANGUAGES.append((\"vietnamese\", \"Tiếng Việt\"))\n"+
   "        LOCALE_LANGUAGE[\"vi\"] = \"vietnamese\"\n"+
   "        LANGUAGE_FALLBACK = \"vietnamese\"\n"+
   "        def detect_language():\n"+
   "            return \"vietnamese\"\n";
 }
 static final class Export {
  final Map<String,String> files;
  final String detail;
  Export(Map<String,String> f,String d){files=f;detail=d;}
 }
 static Export export(Game g)throws IOException{
  File root=new Game.Probe(g.root()).find("game");
  if(root==null||!root.isDirectory())return new Export(Collections.emptyMap(),"Không tìm thấy thư mục game.");
  File source=RenpyLocalization.safe(root,new File(root,FILE));
  File compiled=RenpyLocalization.safe(root,new File(root,FILE+"c"));
  if((source.exists()&&!RenpyLocalization.ownedFile(source))||(!source.exists()&&compiled.exists()))
   return new Export(Collections.emptyMap(),"Game đã có "+FILE+" riêng; giữ nguyên, không ghi đè.");
  return new Export(Collections.singletonMap(FILE,script()),"Đã thêm "+FILE+"; giữ nguyên màn hình và dữ liệu gốc.");
 }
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
