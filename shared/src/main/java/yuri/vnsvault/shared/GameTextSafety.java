package yuri.vnsvault.shared;

import java.util.*;
import java.util.regex.*;

/** Conservative, engine-independent guard for standalone game code and exact inline placeholders.
 * Context-aware engine readers must additionally exclude internal fields. */
public final class GameTextSafety {
    private GameTextSafety() {}
    private static final String EXT = "(?:png|jpe?g|webp|gif|bmp|ogg|m4a|wav|mp3|mid|avi|mp4|webm|ttf|otf|js|json|rb|rpyc?|rpa|rvdata2?|rxdata|rgss[23]?a|rpgm[vom]|exe|dll|ini|dat|zip|7z|rar)";
    private static final String MARKER = "(?:【[A-Z]{1,8}[-_]?\\d{1,8}[A-Z]*】|\\[[A-Z]{1,8}[-_]?\\d{1,8}[A-Z]*\\]|[①-⑳◆◇■□])";
    private static final String ID = "(?:[A-Za-z]{1,8}\\d{1,8}[A-Za-z]{0,5}|(?:B?\\d{1,4}F)|[A-Za-z]{1,8}[-_]\\d{1,8})";
    // A Windows-path match must not swallow the backslash of an engine
    // code followed by a bracket, e.g. 100\\c[0] or Word\\v[7].
    public static final Pattern PROTECTED = Pattern.compile(
            "\\\\(?:[nrt](?=[A-Z])|[A-Za-z]+(?:\\[[^\\]\\r\\n]*\\])?|#\\[[^\\]\\r\\n]*\\]|[^\\r\\n])"+
            "|/\\d+(?=\\\\[A-Za-z]+\\[)"+
            "|#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})\\b|%\\{[^{}\\r\\n]+\\}|\\{\\{[^{}\\r\\n]*\\}\\}|\\{[^{}\\r\\n]*\\}|\\[\\[|\\[(?:[^\\[\\]\\r\\n]|\\[[^\\[\\]\\r\\n]*\\])*\\]|\\[|\\]|<[/!?]?[A-Za-z_][^<>\\r\\n]*>"+
            "|%(?:\\([^)]+\\))?(?:\\d+\\$)?[#0 +\\-]*[0-9]*(?:\\.[0-9]+)?[sdifoxXegc%]|%\\d+|%[SOVU]"+
            "|\\$[A-Za-z_][A-Za-z_0-9]*(?:\\.[A-Za-z_][A-Za-z_0-9]*)*"+
            "|"+MARKER+
            "|(?<![\\p{L}\\p{N}_])(?:[\\p{L}\\p{N}]+(?:_[\\p{L}\\p{N}-]+)+|"+ID+")(?![\\p{L}\\p{N}_])"+
            "|(?i:(?:https?://|file://)[^\\s<>]+|(?:[A-Za-z]:)?(?:[\\p{L}\\p{N}_-]+\\\\)+[\\p{L}\\p{N}_.-]+(?![\\p{L}\\p{N}_.\\[\\-])|(?:img|audio|Graphics|Audio|Data|Scripts|game|www|assets|plugins|tl)/[\\p{L}\\p{N}_.\\/-]+|(?:[\\p{L}\\p{N}_-]+/){2,}[\\p{L}\\p{N}_.-]+|[\\p{L}\\p{N}_-]+\\."+EXT+")(?![\\p{L}\\p{N}_])");
    private static final Pattern STANDALONE_ID = Pattern.compile("(?i)(?:"+ID+"|battlebacks?\\s*[12]?|autotiles|tilesets|[a-z][a-z0-9]*_[a-z0-9_-]+)");
    private static final Pattern FILE_NAME = Pattern.compile("(?i)\\S+\\."+EXT+"(?:\\s*)$");
    private static final Pattern SCRIPT = Pattern.compile(
            "(?is)^(?:[@#]|//|/\\*|\\*/|<!--|\\$[A-Za-z_]|\\$\\s+[A-Za-z_][\\w.]*\\s*(?:=|[+*/%-]=|\\()|(?:function|def|class)\\s+[A-Za-z_][\\w.]*\\s*[(:]|(?:var|let|const)\\s+[A-Za-z_][\\w.]*\\s*[=;]|(?:if|while|for|switch|eval)\\s*\\(|[A-Za-z_][\\w.:]*\\s*\\([^)]*\\)\\s*;?|[A-Za-z_$][\\w.$\\[\\]']*\\s*(?:=|\\+=|-=|==|===|=>)\\s*.+|(?:return|yield|require|import|include)\\s+['\"]).*");
    // Ruby/RGSS command syntax that is not covered by JS-style if(...)
    // detection. Require syntactic markers; ordinary English "If you..."
    // and UI labels such as "End" or "Return" remain visible text.
    private static final Pattern RUBY_STATEMENT = Pattern.compile(
            "(?s)^(?:(?:if|unless|elsif|while|until|case|when|return|yield)\\s+(?:[$@][A-Za-z_].*|(?:true|false|nil)\\b.*|[A-Za-z_]\\w*(?:::[A-Za-z_]\\w*)+.*|[A-Za-z_][\\w.]*\\s*(?:==|!=|<=|>=|=>).*)|(?:module|class)\\s+[A-Z][\\w:]*(?:\\s*<.*)?|def\\s+[a-z_][\\w.!?=]*(?:\\([^)]*\\))?|[A-Z]\\w*(?:::[A-Za-z_]\\w*)+(?:\\.[A-Za-z_]\\w*[!?]?)?;?|(?:[A-Za-z_][\\w]*\\.)+[A-Za-z_]\\w*[!?]?\\s+(?:[$@].*|['\"].*|[0-9]+(?:\\s*,.*)?)|(?:end|else|begin|rescue|ensure)\\s*;)$");
    // Arithmetic/condition parameters such as 100 + textSize * 10 are
    // executable code, not dialogue. Whole-expression matching avoids
    // blocking ordinary sentences that mention operators or hyphenated words.
    private static final Pattern EXP_TOKEN=Pattern.compile("[ \\t]+|(?:[A-Za-z_$][A-Za-z0-9_$]*(?:\\.[A-Za-z_$][A-Za-z0-9_$]*|\\[[0-9]+\\])*|[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)|[+*/%<>=!&|?:-]{1,3}|[()]");
    private static final Pattern EXP_IDENTIFIER=Pattern.compile("[A-Za-z_$]"), EXP_OPERATOR=Pattern.compile("[+*/%<>=!&|?:-]"), EXP_NON_HYPHEN=Pattern.compile("[+*/%<>=!&|?:]"), EXP_HYPHEN_MARKER=Pattern.compile("[0-9.$_]|[a-z][A-Z]|[ \\t]-[ \\t]");
    private static boolean formulaLike(String text){
        if(text.length()>2048||!EXP_IDENTIFIER.matcher(text).find()||!EXP_OPERATOR.matcher(text).find())return false;
        if(!EXP_NON_HYPHEN.matcher(text).find()&&!EXP_HYPHEN_MARKER.matcher(text).find())return false;
        Matcher lexer=EXP_TOKEN.matcher(text);int pos=0,depth=0;boolean binary=false,operand=true;
        while(pos<text.length()){
            if(!lexer.region(pos,text.length()).lookingAt())return false;
            String token=lexer.group();pos=lexer.end();char ch=token.charAt(0);
            if(ch==' '||ch=='\t')continue;
            if(token.equals("(")){if(!operand)return false;depth++;continue;}
            if(token.equals(")")){if(operand||--depth<0)return false;continue;}
            if(" +*/%<>=!&|?:-".indexOf(ch)>=0){
                if(operand){if(!token.matches("[+!-]{1,2}"))return false;}
                else{binary=true;operand=true;}
                continue;
            }
            if(!operand)return false;operand=false;
        }
        return binary&&!operand&&depth==0;
    }
    private static boolean codeLine(String value){
        if(value==null)return false;
        for(String row:value.split("[\\r\\n]",-1)){
            String trimmed=row.trim();
            // An unchanged standalone interpolation may occupy its own dialogue line.
            if(PROTECTED.matcher(trimmed).matches())continue;
            if(!trimmed.isEmpty()&&(SCRIPT.matcher(trimmed).matches()||RUBY_STATEMENT.matcher(trimmed).matches()||formulaLike(trimmed)))return true;
        }
        return false;
    }
    private static final Pattern DECORATED = Pattern.compile("(?s)^(?:[-—]{2,}|[◆◇■□①-⑳]).*(?:[-—]{2,}|[◆◇■□①-⑳])$");
    private static final Pattern SINGLE_CODE = Pattern.compile("(?s)^(?:\\S*[_$]\\S*|[A-Za-z0-9]+[-:][A-Za-z0-9_-]*\\d[A-Za-z0-9_-]*|\\S*\\d[-_]\\S*|\\S*[_-](?:[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}][\\S]*)|[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}]+[-_]\\S*)$");
    public static boolean useful(String source){
        if(source==null||source.length()>8192)return false;
        String t=source.trim();
        if(t.isEmpty()||codeLine(t)||DECORATED.matcher(t).matches()||FILE_NAME.matcher(t).matches()||
                STANDALONE_ID.matcher(t).matches()||SINGLE_CODE.matcher(t).matches())return false;
        // Strip all inline engine tokens. If nothing linguistic remains, this is
        // code, floor/map ID, a file path, placeholders or a decorative marker.
        String residue=PROTECTED.matcher(t).replaceAll(" ").trim();
        if(residue.isEmpty()||STANDALONE_ID.matcher(residue).matches()||SINGLE_CODE.matcher(residue).matches())return false;
        return residue.codePoints().anyMatch(Character::isLetter);
    }
    public static List<String> tokens(String text){
        ArrayList<String> result=new ArrayList<>();
        Matcher m=PROTECTED.matcher(text);while(m.find())result.add(m.group());
        return result;
    }
    // Bare RPG Maker-style %1, %2, ... are identity-based arguments, not
    // anonymous printf slots. Only these may change order within a run; all
    // other tokens (including line breaks and formatting) stay boundaries.
    private static final Pattern POSITIONAL=Pattern.compile("%[1-9][0-9]*");
    private static final Pattern LAYOUT=Pattern.compile(PROTECTED.pattern()+"|\\r\\n|\\r|\\n");
    public static boolean positional(String token){return token!=null&&POSITIONAL.matcher(token).matches();}
    private static List<String> layout(String text){
        ArrayList<String> out=new ArrayList<>();Matcher m=LAYOUT.matcher(text);while(m.find())out.add(m.group());return out;
    }
    private static List<String> orderedGroups(List<String> original){
        ArrayList<String> normalized=new ArrayList<>(original.size()),group=new ArrayList<>();
        for(String token:original){
            if(positional(token)){group.add(token);continue;}
            Collections.sort(group);normalized.addAll(group);group.clear();normalized.add(token);
        }
        Collections.sort(group);normalized.addAll(group);return normalized;
    }
    static boolean sameTokenOrder(List<String> original,List<String> translated){return orderedGroups(original).equals(orderedGroups(translated));}
    public static boolean valid(String original,String translated){
        if(!useful(original)||translated==null||translated.trim().isEmpty()||translated.length()>16384||codeLine(translated)||!lineBreaks(original).equals(lineBreaks(translated)))return false;
        List<String> a=tokens(original),b=tokens(translated);
        if(a.stream().noneMatch(GameTextSafety::positional)&&b.stream().noneMatch(GameTextSafety::positional))return a.equals(b);
        return sameTokenOrder(layout(original),layout(translated));
    }
    private static List<String> lineBreaks(String s){
        ArrayList<String> out=new ArrayList<>();Matcher m=Pattern.compile("\\r\\n|\\r|\\n").matcher(s);while(m.find())out.add(m.group());return out;
    }
}
