package yuri.vnsvault.vn;
import java.io.File;
import java.util.*;
/** Canonical language codes independent of individual translation providers. */
final class TranslationLanguage {
 static final String AUTO="auto", DEFAULT_TARGET="vi";
 static final String[] CODES={"vi","en","ja","zh-CN","zh-TW","ko","th","id","fr","de","es","pt","ru","it","ar","hi","ms","nl","pl","tr","uk"};
 static final String[] LABELS={"Tiếng Việt","Tiếng Anh","Tiếng Nhật","Tiếng Trung giản thể","Tiếng Trung phồn thể","Tiếng Hàn","Tiếng Thái","Tiếng Indonesia","Tiếng Pháp","Tiếng Đức","Tiếng Tây Ban Nha","Tiếng Bồ Đào Nha","Tiếng Nga","Tiếng Ý","Tiếng Ả Rập","Tiếng Hindi","Tiếng Mã Lai","Tiếng Hà Lan","Tiếng Ba Lan","Tiếng Thổ Nhĩ Kỳ","Tiếng Ukraina"};
 static final String[] ENGLISH={"Vietnamese","English","Japanese","Simplified Chinese","Traditional Chinese","Korean","Thai","Indonesian","French","German","Spanish","Portuguese","Russian","Italian","Arabic","Hindi","Malay","Dutch","Polish","Turkish","Ukrainian"};
 static String normalize(String code,boolean source){if(source&&AUTO.equals(code))return AUTO;for(String c:CODES)if(c.equals(code))return c;return source?AUTO:DEFAULT_TARGET;}
 static boolean explicitPair(String source,String target){return Arrays.asList(CODES).contains(source)&&Arrays.asList(CODES).contains(target)&&!source.equals(target);}
 static String label(String code){if(AUTO.equals(code))return "Tự nhận diện";int i=Arrays.asList(CODES).indexOf(code);return i<0?LABELS[0]:LABELS[i];}
 static String english(String code){if(AUTO.equals(code))return "automatically detected source language";int i=Arrays.asList(CODES).indexOf(code);return i<0?ENGLISH[0]:ENGLISH[i];}
 static String[] choices(boolean source){if(!source)return LABELS.clone();String[] out=new String[LABELS.length+1];out[0]=label(AUTO);System.arraycopy(LABELS,0,out,1,LABELS.length);return out;}
 static int index(String code,boolean source){return AUTO.equals(code)&&source?0:Math.max(0,Arrays.asList(CODES).indexOf(code))+(source?1:0);}
 static String selected(int i,boolean source){return source&&i==0?AUTO:CODES[i-(source?1:0)];}
 static File dictionary(File files,String id,String source,String target){String s=normalize(source,true),t=normalize(target,false);return new File(files,"dict/"+id+(AUTO.equals(s)&&DEFAULT_TARGET.equals(t)?"":"--"+s+"--"+t)+".json");}
 static String deeplCode(String code,boolean source){if(AUTO.equals(code))return "auto";if(code.startsWith("zh-"))return source?"ZH":code.equals("zh-TW")?"ZH-HANT":"ZH-HANS";if(!source&&code.equals("en"))return "EN-US";if(!source&&code.equals("pt"))return "PT-BR";return code.toUpperCase(Locale.ROOT);}
 static String mlKitCode(String code){return code.startsWith("zh-")?"zh":code;}
 static boolean mlKitCompatible(String source,String target){return !source.equals(target)&&!"zh-TW".equals(target)&&!mlKitCode(source).equals(mlKitCode(target));}
 static String detectedCode(String raw){if(raw==null||raw.equals("und")||raw.isEmpty())return null;String l=raw.toLowerCase(Locale.ROOT);if(l.startsWith("zh"))return l.contains("hant")||l.endsWith("tw")?"zh-TW":"zh-CN";String b=l.split("-")[0];for(String c:CODES)if(c.equals(b))return c;return null;}
 static String aiDirection(String source,String target){return "Translate from "+english(source)+" to "+english(target)+" only. The chosen target language takes priority over any user-provided style instruction. Preserve exact game control codes, placeholders, escapes, line breaks, and item order. Return only a JSON array of strings, exactly one output per input.";}
}
