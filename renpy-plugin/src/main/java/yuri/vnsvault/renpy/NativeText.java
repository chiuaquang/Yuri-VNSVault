package yuri.vnsvault.renpy;
import java.util.*;import java.util.regex.*;
/** Translate natural-language spans only, preserving Ren'Py tags and interpolation. */
public final class NativeText {
 private static final Pattern TOKEN=Pattern.compile("\\{[^{}\\r\\n]*\\}|\\[[^\\[\\]\\r\\n]*\\]|\\\\(?:[A-Za-z]+(?:\\[[^\\]\\r\\n]*\\])?|[^\\r\\n])|%(?:\\([^)]+\\))?[#0 +\\-]*[0-9]*(?:\\.[0-9]+)?[sdifoxXegc%]|\\r\\n|\\r|\\n");
 public interface Provider {String translate(String text)throws Exception;}
 public static String translate(String original,Provider provider)throws Exception{Matcher m=TOKEN.matcher(original);StringBuilder out=new StringBuilder();int p=0;while(m.find()){out.append(span(original.substring(p,m.start()),provider));out.append(m.group());p=m.end();}return out.append(span(original.substring(p),provider)).toString();}
 private static String span(String s,Provider p)throws Exception{if(!s.matches("(?s).*\\p{L}.*"))return s;int a=0,b=s.length();while(a<b&&Character.isWhitespace(s.charAt(a)))a++;while(b>a&&Character.isWhitespace(s.charAt(b-1)))b--;if(a==b)return s;String t=p.translate(s.substring(a,b));if(t==null||t.trim().isEmpty())return s;return s.substring(0,a)+t.trim()+s.substring(b);}
 public static boolean compatible(String a,String b){return tokens(a).equals(tokens(b));}
 static boolean compatibleLayout(String a,String b){return tokens(a.replace("\r", "").replace("\n", " ")).equals(tokens(b.replace("\r", "").replace("\n", " ")));}
 private static List<String> tokens(String a){ArrayList<String> out=new ArrayList<>();Matcher m=TOKEN.matcher(a);while(m.find())out.add(m.group());return out;}
 static boolean usefulSource(String text,String source){if(!useful(text))return false;if(!"en".equals(source))return true;String visible=TOKEN.matcher(text).replaceAll(" ");if(visible.matches("(?s).*[ăâđêôơưĂÂĐÊÔƠƯ\u1EA0-\u1EF9].*"))return false;boolean latin=false;for(int i=0;i<visible.length();){int cp=visible.codePointAt(i);i+=Character.charCount(cp);if(!Character.isLetter(cp))continue;Character.UnicodeScript sc=Character.UnicodeScript.of(cp);if(sc==Character.UnicodeScript.LATIN)latin=true;else if(sc!=Character.UnicodeScript.COMMON&&sc!=Character.UnicodeScript.INHERITED)return false;}return latin;}
 public static boolean useful(String s){if(s==null||s.isEmpty()||s.length()>8192||!s.matches("(?s).*\\p{L}.*"))return false;String lower=s.toLowerCase(Locale.ROOT);return !(lower.matches(".*\\.(png|jpg|jpeg|webp|ogg|mp3|wav|rpy|rpyc|ttf|otf)$")||lower.matches("^[a-z0-9_$]+[-_][a-z0-9_$-]+$")||lower.contains("://"));}
}
