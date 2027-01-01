package yuri.vnsvault.renpy;
import java.util.*;import java.util.regex.*;
import yuri.vnsvault.shared.GameTextSafety;
/** Translate natural-language spans only, preserving Ren'Py tags and interpolation. */
public final class NativeText {
 private static final Pattern TOKEN=Pattern.compile("\\{[^{}\\r\\n]*\\}|\\[\\[|\\[(?:[^\\[\\]\\r\\n]|\\[[^\\[\\]\\r\\n]*\\])*\\]|\\[|\\]|\\\\(?:[nrt](?=[A-Z])|[A-Za-z]+(?:\\[[^\\]\\r\\n]*\\])?|[^\\r\\n])|%(?:\\([^)]+\\))?[#0 +\\-]*[0-9]*(?:\\.[0-9]+)?[sdifoxXegc%]|\\r\\n|\\r|\\n");
 private static final Pattern SAFE_TOKEN=Pattern.compile(GameTextSafety.PROTECTED.pattern()+"|\\r\\n|\\r|\\n");
 private static final Pattern SCRIPT_LINE=Pattern.compile("(?i)^(?:\\$\\s*[A-Za-z_][A-Za-z0-9_.]*\\s*(?:=|[+*/%-]=|\\()(?s:.*)|label\\s+[A-Za-z_][A-Za-z0-9_]*\\s*:|(?:jump|call|show|hide|scene)\\s+[A-Za-z0-9]*_[A-Za-z0-9_]+(?:\\s+[^\\r\\n]*)?)$");
 // Rendered status counters such as "Mood (6/10)" look like a
 // function call to the static code guard. Translate only the visible
 // label, never the changing numbers, and share one cached label.
 private static final Pattern STATUS=Pattern.compile("^([\\p{L}][\\p{L}\\p{M} .’'-]{0,70}?)([ \\t]+\\([0-9]{1,9}/[0-9]{1,9}\\))$");
 static String requestSource(String shown){if(shown==null)return null;Matcher m=STATUS.matcher(shown);return m.matches()?m.group(1):shown;}
 static String displayValue(String shown,java.util.function.Function<String,String> lookup){
  String direct=lookup.apply(shown);
  if(direct!=null&&!direct.equals(shown))return direct;
  Matcher m=STATUS.matcher(shown);if(!m.matches())return direct;
  String value=lookup.apply(m.group(1));return value==null?direct:value+m.group(2);
 }
 public interface Provider {String translate(String text)throws Exception;}
 public static String translate(String original,Provider provider)throws Exception{Matcher m=SAFE_TOKEN.matcher(original);StringBuilder out=new StringBuilder();int p=0;while(m.find()){out.append(span(original.substring(p,m.start()),provider));out.append(m.group());p=m.end();}return out.append(span(original.substring(p),provider)).toString();}
 private static String span(String s,Provider p)throws Exception{if(!GameTextSafety.useful(s))return s;int a=0,b=s.length();while(a<b&&Character.isWhitespace(s.charAt(a)))a++;while(b>a&&Character.isWhitespace(s.charAt(b-1)))b--;if(a==b)return s;String t=p.translate(s.substring(a,b));if(t==null||t.trim().isEmpty()||!GameTextSafety.valid(s.substring(a,b),t.trim()))throw yuri.vnsvault.shared.LiveRowFailure.invalid();return s.substring(0,a)+t.trim()+s.substring(b);}
 public static boolean compatible(String a,String b){
  if(a==null||b==null)return false;
  Matcher status=STATUS.matcher(a);
  if(status.matches()&&!b.endsWith(status.group(2)))return false;
  return tokens(a).equals(tokens(b));
 }
 static boolean compatibleLayout(String a,String b){return tokens(a.replace("\r", "").replace("\n", " ")).equals(tokens(b.replace("\r", "").replace("\n", " ")));}
 private static List<String> tokens(String a){ArrayList<String> out=new ArrayList<>();Matcher m=TOKEN.matcher(a);while(m.find())out.add(m.group());return out;}
 static boolean usefulSource(String text,String source){if(!useful(text))return false;if(!"en".equals(source))return true;String visible=SAFE_TOKEN.matcher(requestSource(text)).replaceAll(" ");if(visible.matches("(?s).*[ăâđêôơưĂÂĐÊÔƠƯ\u1EA0-\u1EF9].*"))return false;boolean latin=false;for(int i=0;i<visible.length();){int cp=visible.codePointAt(i);i+=Character.charCount(cp);if(!Character.isLetter(cp))continue;Character.UnicodeScript sc=Character.UnicodeScript.of(cp);if(sc==Character.UnicodeScript.LATIN)latin=true;else if(sc!=Character.UnicodeScript.COMMON&&sc!=Character.UnicodeScript.INHERITED)return false;}return latin;}
 public static boolean useful(String s){if(s==null||s.isEmpty()||s.length()>8192||!s.matches("(?s).*\\p{L}.*"))return false;String lower=s.toLowerCase(Locale.ROOT);return !SCRIPT_LINE.matcher(s.trim()).matches()&&GameTextSafety.useful(requestSource(s))&&!(lower.matches(".*\\.(png|jpg|jpeg|webp|ogg|mp3|wav|rpy|rpyc|ttf|otf)$")||lower.matches("^[a-z0-9_$]+[-_][a-z0-9_$-]+$")||lower.contains("://"));}
}
