package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Native language option in the game's original menu. Never force preference
 * language, register an overlay, or shadow a compiled-only screens.rpyc. */
final class RenpyLanguageMenu {
 private static final String BUTTON="textbutton \"Tiếng Việt\" action Language(\"vietnamese\")";
 private static final Pattern SCREEN=Pattern.compile("^screen\\s+(preferences|settings|language_select|language_selection|language_menu|language)(?:\\s*\\([^)]*\\))?\\s*:\\s*(?:#.*)?$");
 private static final Pattern LANGUAGE=Pattern.compile("^textbutton\\s+.+?\\baction\\s+Language\\s*\\([^\\r\\n]+\\)\\s*(?:#.*)?$");
 private static final Pattern TARGET=Pattern.compile("Language\\s*\\(\\s*['\"]vietnamese['\"]\\s*\\)");
 static String patchSource(String text){
  // Only modify a positively identified, ordinary screen-language group.
  // Ambiguous/custom/compiled screens use the guarded native AST insertion.
  if(text.contains("\t")||text.contains("\"\"\"")||text.contains("'''"))return null;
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
 static Map<String,String> export(Game g)throws IOException{
  File root=new Game.Probe(g.root()).find("game");if(root==null||!root.isDirectory())return Collections.emptyMap();
  File source=new File(root,"screens.rpy");
  if(source.isFile()&&source.getCanonicalFile().equals(source.getAbsoluteFile())&&source.length()<4*1024*1024){
   String original=TranslationCore.read(source),patch=patchSource(original);
   if(patch!=null)return patch.equals(original)?Collections.emptyMap():Collections.singletonMap("screens.rpy",patch);
  }
  // For original screens.rpyc only, an additional native screens.rpy in a
  // unique subdirectory inserts the actual button into the existing layout.
  // Never replace compiled game code or ship an invented settings screen.
  for(int i=0;i<100;i++){
   String path="yuri_language"+(i==0?"":"_"+i)+"/screens.rpy";File f=RenpyLocalization.safe(root,new File(root,path));
   if((!f.exists()&&!new File(f.getPath()+"c").exists())||RenpyLocalization.ownedFile(f))return Collections.singletonMap(path,compiledScript());
  }
  return Collections.emptyMap();
 }
 static String compiledScript(){
  return RenpyLocalization.MARK+"\n# Native Vietnamese choice in the existing settings layout (compiled-only safe).\n"+
   "screen yuri_native_language_choice():\n    "+BUTTON+"\n\n"+
   "init 999 python:\n"+
   "    def _yuri_install_language_choice():\n"+
   "        import re\n"+
   "        from renpy.display import screen as rs\n"+
   "        from renpy.sl2 import slast\n"+
   "        template = rs.screens.get(('yuri_native_language_choice', None))\n"+
   "        if template is None or getattr(template, 'ast', None) is None:\n"+
   "            return\n"+
   "        button = template.ast.children[0]\n"+
   "        def action(node):\n"+
   "            if not isinstance(node, slast.SLDisplayable) or getattr(node, 'name', '') != 'textbutton':\n"+
   "                return ''\n"+
   "            for k, v in getattr(node, 'keyword', []):\n"+
   "                if k == 'action' and re.match(r'^Language\\s*\\(', str(v)):\n"+
   "                    return str(v)\n"+
   "            return ''\n"+
   "        def walk(node, seen):\n"+
   "            if node is None or id(node) in seen or len(seen) >= 10000:\n"+
   "                return []\n"+
   "            seen.add(id(node))\n"+
   "            children = getattr(node, 'children', []) or []\n"+
   "            result = [(node, children)]\n"+
   "            for child in children:\n"+
   "                result.extend(walk(child, seen))\n"+
   "            if isinstance(node, slast.SLUse):\n"+
   "                result.extend(walk(getattr(node, 'block', None), seen))\n"+
   "            for entry in (getattr(node, 'entries', []) or []):\n"+
   "                if isinstance(entry, (tuple, list)) and len(entry) == 2:\n"+
   "                    result.extend(walk(entry[1], seen))\n"+
   "            return result\n"+
   "        def inject(ast):\n"+
   "            if getattr(ast, 'prepared', False) or getattr(ast, 'const_ast', None) is not None:\n"+
   "                return\n"+
   "            tree = walk(ast, set())\n"+
   "            if any(re.search(r'Language\\s*\\(\\s*[\\\"\\\']vietnamese[\\\"\\\']\\s*\\)', action(n)) for n, _ in tree):\n"+
   "                return\n"+
   "            for node, children in tree:\n"+
   "                if not isinstance(node, slast.SLDisplayable) or getattr(node, 'name', '') not in ('vbox', 'hbox'):\n"+
   "                    continue\n"+
   "                matches = [i for i, child in enumerate(children) if action(child) or (isinstance(child, slast.SLFor) and any(action(n) for n, _ in walk(child, set())))]\n"+
   "                if matches:\n"+
   "                    children.insert(matches[-1]+1, button.copy(None))\n"+
   "                    return\n"+
   "        seen = set()\n"+
   "        for (name, variant), screen_obj in list(rs.screens.items()):\n"+
   "            ast = getattr(screen_obj, 'ast', None)\n"+
   "            if name in ('preferences', 'settings', 'language_select', 'language_selection', 'language_menu', 'language') and ast is not None and id(ast) not in seen:\n"+
   "                seen.add(id(ast))\n"+
   "                inject(ast)\n"+
   "    try:\n"+
   "        _yuri_install_language_choice()\n"+
   "    except Exception:\n"+
   "        pass # Never break startup for an unsupported custom screen.\n";
 }
 static void retireLegacy(Game g)throws IOException{
  File root=new Game.Probe(g.root()).find("game");if(root==null||!root.isDirectory())return;
  File[] files=root.listFiles();if(files==null)return;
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
