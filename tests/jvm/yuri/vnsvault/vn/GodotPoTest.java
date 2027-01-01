package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** No copyrighted game content: test the same codec used by the Godot PO editor. */
public final class GodotPoTest{
 static int count;
 static void ok(boolean value,String reason){if(!value)throw new AssertionError(reason);count++;}
 static GodotPo.Catalog read(String s)throws Exception{return GodotPo.read(new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)));}
 static void reject(String s,String reason)throws Exception{try{read(s);throw new AssertionError(reason);}catch(IOException expected){count++;}}
 public static void main(String[] ignored)throws Exception{
  String src="#, fuzzy\nmsgid \"\"\nmsgstr \"\"\n\"Project-Id-Version: Test\\n\"\n\"Language: en\\n\"\n\n"+
   "#: ui/main.tscn:14\n#, c-format\nmsgid \"Hello %s!\\n\"\n\"Welcome.\"\nmsgstr \"\"\n\n"+
   "msgctxt \"button\"\nmsgid \"Continue\"\nmsgstr \"\"\n\n"+
   "msgid \"MAIN_MENU_LABEL\"\nmsgstr \"Main menu\"\n\n"+
   "msgid \"Hello there\"\nmsgstr \"Good day\"\n\n"+
   "msgid \"One apple\"\nmsgid_plural \"Many apples\"\nmsgstr[0] \"\"\nmsgstr[1] \"\"\n\n"+
   "#, fuzzy\nmsgid \"Old greeting\"\nmsgstr \"Hello\"\n\n"+
   "#~ msgid \"Removed\"\n#~ msgstr \"Removed\"\n\n"+
   "msgctxt \"door\"\nmsgid \"Open\"\nmsgstr \"\"\n\n"+
   "msgctxt \"file\"\nmsgid \"Open\"\nmsgstr \"\"\n\n"+
   "msgid \"Read res://data.gd\"\nmsgstr \"\"\n";
  GodotPo.Catalog c=read(src);
  Map<String,GodotPo.Entry> rows=c.eligible(false);
  ok(rows.containsKey("Hello %s!\nWelcome."),"multiline gettext key");
  ok(rows.containsKey("Continue")&&rows.get("Continue").context.equals("button"),"context preserved");
  ok(!rows.containsKey("MAIN_MENU_LABEL")&&!rows.containsKey("Open")&&!rows.containsKey("One apple")&&!rows.containsKey("Old greeting"),"skip symbol, ambiguous contexts, plural, fuzzy");
  ok(c.eligible(true).containsKey("Main menu")&&c.eligible(true).get("Main menu").id.equals("MAIN_MENU_LABEL"),"existing localized visible source with stable symbol key");
  ok(!GodotPo.valid("Hello %s!\nWelcome.","Xin chào!\nChào mừng."),"missing placeholder");
  ok(!GodotPo.valid("Hello %s!\nWelcome.","Xin chào %s! Chào mừng."),"newline protected");
  ok(!GodotPo.valid("Values %1 %2","Giá trị %2 %1"),"Godot does not inherit RPGM reorder rule");
  ok(!GodotPo.valid("Vector %v","Véc-tơ %s"),"Godot %v type unchanged");
  ok(GodotPo.valid("Vector %v","Véc-tơ %v"),"Godot %v remains translatable");
  ok(!rows.containsKey("Read res://data.gd"),"asset reference excluded");
  ok(GodotPo.valid("Hello %s!\nWelcome.","Xin chào %s!\nChào mừng."),"valid localized text");
  Map<String,String> dict=new HashMap<>();dict.put("Hello %s!\nWelcome.","Xin chào %s!\nChào mừng.");dict.put("Continue","Tiếp tục");dict.put("MAIN_MENU_LABEL","Không đổi mã");dict.put("Old greeting","Bỏ qua");
  String exported=GodotPo.export(c,false,dict,"vi");
  GodotPo.Catalog dest=read(exported);
  ok(dest.header.contains("Language: vi\n")&&!dest.header.contains("Language: en\n"),"target header");
  ok(exported.contains("#: ui/main.tscn:14")&&exported.contains("#, c-format"),"source comments and flags preserved");
  ok(dest.entries.size()==2&&dest.entries.get(0).id.equals("Hello %s!\nWelcome.")&&dest.entries.get(0).translated.equals("Xin chào %s!\nChào mừng."),"native entry roundtrip and order");
  ok(dest.entries.get(1).context.equals("button")&&dest.entries.get(1).id.equals("Continue")&&dest.entries.get(1).translated.equals("Tiếp tục"),"context and key roundtrip");
  String localized=GodotPo.export(c,true,Map.of("Main menu","Menu chính"),"vi");
  GodotPo.Entry nativeKey=read(localized).entries.get(0);
  ok(nativeKey.id.equals("MAIN_MENU_LABEL")&&nativeKey.translated.equals("Menu chính"),"symbol key never changed");
  reject("msgid \"Hello\"\n","incomplete entry");
  reject("msgid \"Hello\"\nmsgstr \"\"\n\nmsgid \"Hello\"\nmsgstr \"\"\n","duplicate keys");
  reject("msgid \"Hello\\x41\"\nmsgstr \"\"\n","unsupported escape");
  try{GodotPo.export(c,false,dict,"../vi");throw new AssertionError("locale traversal");}catch(IOException expected){count++;}
  try{GodotPo.export(c,false,Map.of("Continue","Continue"),"vi");throw new AssertionError("no changes");}catch(IOException expected){count++;}
  try{GodotPo.read(new ByteArrayInputStream(new byte[]{(byte)0xc3,0x28}));throw new AssertionError("bad UTF-8");}catch(IOException expected){count++;}
  System.out.println("TOTAL GODOT PO PASS "+count);
 }
}
