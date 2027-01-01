package yuri.vnsvault.vn;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;
import yuri.vnsvault.shared.GameTextSafety;

/** Conservative ONScripter script reader. Never translate arbitrary quoted command arguments. */
final class OnsScript {
    static final int MAX_FILE = 32 * 1024 * 1024, MAX_ROWS=100000, MAX_TOKEN=4000;
    static final Pattern CHOICES=Pattern.compile("(?i)^(\\s*(?:select|selgosub)\\s+)((?:\"[^\"\\r\\n]*\"[ \\t]*,[ \\t]*\\*[a-zA-Z_][a-zA-Z0-9_]*[ \\t]*)(?:,[ \\t]*\"[^\"\\r\\n]*\"[ \\t]*,[ \\t]*\\*[a-zA-Z_][a-zA-Z0-9_]*[ \\t]*)*)$");
    static final Pattern CHOICE=Pattern.compile("\"([^\"\\r\\n]*)\"");
    static final Pattern UNSAFE=Pattern.compile("[\\[\\]{}<>%$#_=!|:;\\\\/@`]|\\?\\d|[\\p{Cntrl}]");
    static final Pattern LOGIC_TEXT=Pattern.compile("(?i)(?:^|[:\\s])(?:textgosub|pretextgosub|clickstr|luacall|luasub|ruby(?:on|off)?|zenkakko|tateyoko|gettext|getlogtext|getlog|getcselstr|csel)(?=\\s|$)");
    interface Mapper{String map(String source,String context);}
    static final class Result {
        final byte[] bytes; final boolean utf8Safe; final int changed;
        Result(byte[] bytes,boolean utf8Safe,int changed){this.bytes=bytes;this.utf8Safe=utf8Safe;this.changed=changed;}
    }
    private OnsScript(){}
    // Same lookup order as ScriptHandler::readScript. Do not mistake a different
    // encrypted script or miscellaneous .txt resource as a native scenario.
    static List<File> files(Game game){
        Game.Probe probe=new Game.Probe(game.root());List<File> out=new ArrayList<>();
        File first=probe.find("0.txt");if(first==null||!first.isFile())first=probe.find("00.txt");
        if(first!=null&&first.isFile()){
            out.add(first);
            for(int i=1;i<100;i++){File f=probe.find(i+".txt");if(f==null||!f.isFile())f=probe.find(String.format(Locale.ROOT,"%02d.txt",i));if(f!=null&&f.isFile())out.add(f);}
            return out;
        }
        for(String n:new String[]{"nscr_sec.dat","nscript.___","nscript.dat"}){
            File f=probe.find(n);if(f!=null&&f.isFile()){if(!n.equals("nscript.___"))out.add(f);break;}
        }
        return out;
    }
    static void cipher(byte[] bytes,String name){
        if(name.equalsIgnoreCase("nscript.dat"))for(int i=0;i<bytes.length;i++)bytes[i]^=(byte)0x84;
        else if(name.equalsIgnoreCase("nscr_sec.dat")){
            int[] keys={0x79,0x57,0x0d,0x80,0x04};for(int i=0;i<bytes.length;i++)bytes[i]^=(byte)keys[i%keys.length];
        }
    }
    static byte[] read(File f)throws IOException{
        if(!f.isFile()||f.length()>MAX_FILE)throw new IOException("Script NScripter quá lớn hoặc không đọc được");
        byte[] b=Files.readAllBytes(f.toPath());if(b.length>MAX_FILE)throw new IOException("Script NScripter quá lớn");
        cipher(b,f.getName());return b;
    }
    static String decode(byte[] b,Charset cs)throws CharacterCodingException{return cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();}
    static boolean valid(String text){
        return text.length()<=MAX_TOKEN&&GameTextSafety.useful(text)&&!UNSAFE.matcher(text).find()&&text.indexOf('"')<0&&text.codePoints().allMatch(c->c<=0xffff&&c!=0xfffd);
    }
    static String checked(String row,String changed){
        if(changed==null)return row;changed=Normalizer.normalize(changed,Normalizer.Form.NFC);
        return valid(changed)&&GameTextSafety.valid(row,changed)&&changed.getBytes(StandardCharsets.UTF_8).length<=MAX_TOKEN?changed:row;
    }
    static final class Part{
        final String lead,body,tail; final boolean english;
        Part(String lead,String body,String tail,boolean english){this.lead=lead;this.body=body;this.tail=tail;this.english=english;}
    }
    static Part dialogue(String line){
        int left=0;while(left<line.length()&&(line.charAt(left)==' '||line.charAt(left)=='\t'))left++;
        if(left==line.length())return null;
        char head=line.charAt(left);
        boolean english=head=='`'||head=='>', quote=head=='"';
        // Ambiguous commands beginning with an ASCII identifier are not dialogue.
        // Raw CJK text is a documented NScripter text-token form.
        if(!english&&!quote&&head<128)return null;
        int begin=left+(english||quote?1:0),end=line.length();
        while(end>begin&&(line.charAt(end-1)==' '||line.charAt(end-1)=='\t'))end--;
        int textEnd=end;
        while(textEnd>begin&&"@\\/".indexOf(line.charAt(textEnd-1))>=0)textEnd--;
        if((head=='`'||quote)&&textEnd>begin&&line.charAt(textEnd-1)==head)textEnd--;
        // A closed backtick dialogue must be a whole token; no trailing control
        // command may be accidentally moved into it.
        if(head=='`'&&line.substring(textEnd).indexOf('`')>=0&&line.substring(textEnd).matches("(?s).*[@\\\\/].*"))return null;
        String b=line.substring(begin,textEnd);
        if(!valid(b))return null;
        return new Part(line.substring(0,begin),b,line.substring(textEnd),english);
    }
    static String runtimeToken(String line,Part p,String value){
        String token=(p.lead+p.body+p.tail).trim(),tail=p.tail;
        if(token.startsWith("`")){
            // readToken strips the opening/closing marker only.
            int closing=tail.indexOf('`');
            return value+(closing>=0?tail.substring(0,closing):tail);
        }
        if(token.startsWith(">"))return value+tail;
        return (token.startsWith("\"")?"\"":"")+value+tail;
    }
    /** Approved source tokens and exact display-only replacement boundaries.
        Native never asks the provider to translate arbitrary script strings. */
    static final class Token {
        final String key,body,before,after,context;
        int index;
        Token(char kind,String body,String before,String after,String context){
            key=kind+(before+body+after);this.body=body;this.before=before;this.after=after;this.context=context;
        }
        String render(String value){
            String text=checked(body,value);
            if(text.equals(body))return null;
            String result=before+text+after;
            return result.getBytes(StandardCharsets.UTF_8).length<=MAX_TOKEN+8?result:null;
        }
    }
    static final class Catalog {
        final List<Token> ordered=new ArrayList<>();
        final Map<String,Token> byKey=new LinkedHashMap<>();
        final Map<String,List<Token>> byBody=new LinkedHashMap<>();
        long units;
        void add(Token t)throws IOException{
            if(byKey.containsKey(t.key)||t.key.getBytes(StandardCharsets.UTF_8).length>MAX_TOKEN+8)return;
            units+=t.key.length()+t.body.length()+t.before.length()+t.after.length()+t.context.length();
            if(byKey.size()>=MAX_ROWS||units>16L*1024*1024)throw new IOException("Danh mục dịch trực tiếp NScripter quá lớn");
            t.index=ordered.size();ordered.add(t);byKey.put(t.key,t);
            byBody.computeIfAbsent(t.body,k->new ArrayList<>()).add(t);
        }
        LinkedHashMap<String,String> saved(Map<String,String> rows){
            LinkedHashMap<String,String> out=new LinkedHashMap<>();
            for(Token t:ordered){
                String value=t.render(rows.get(t.body));if(value!=null)out.put(t.key,value);
            }
            return out;
        }
    }
    static Result transform(File f,Mapper mapper,Map<String,String> runtime)throws IOException{
        return transform(f,mapper,runtime,null);
    }
    static Result transform(File f,Mapper mapper,Map<String,String> runtime,Catalog catalog)throws IOException{
        byte[] original=read(f);String raw;Charset cs=StandardCharsets.UTF_8;boolean utf8=true;
        try{raw=decode(original,cs);}catch(CharacterCodingException e){utf8=false;cs=Charset.forName("windows-31j");raw=decode(original,cs);}
        boolean safe=utf8&&!raw.startsWith("\ufeff")&&raw.codePoints().allMatch(c->c!=0&&(c<128||Character.UnicodeScript.of(c)==Character.UnicodeScript.LATIN||(c>=0x2000&&c<=0x206f)));
        boolean englishMode=false;
        int changed=0,lineNo=0;
        StringBuilder out=new StringBuilder(raw.length());
        Matcher lines=Pattern.compile("([^\\r\\n]*)(\\r\\n|\\r|\\n|$)").matcher(raw);
        while(lines.find()){
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException("Đã hủy đọc dữ liệu");
            String line=lines.group(1),ending=lines.group(2);if(line.isEmpty()&&ending.isEmpty())break;
            lineNo++;String context=f.getName()+":"+lineNo;
            String trimmed=line.trim();
            if(trimmed.equalsIgnoreCase("english"))englishMode=true;
            Matcher choice=CHOICES.matcher(line);Part part=dialogue(line);
            if(choice.matches()){
                Matcher m=CHOICE.matcher(line);StringBuffer b=new StringBuffer();
                while(m.find()){
                    String src=m.group(1);String dst=valid(src)?checked(src,mapper.map(src,context)):src;
                    if(catalog!=null&&valid(src))catalog.add(new Token('C',src,"","",context));
                    if(!src.equals(dst)){changed++;if(runtime!=null)runtime.put("C"+src,dst);}
                    m.appendReplacement(b,Matcher.quoteReplacement("\""+dst+"\""));
                }m.appendTail(b);out.append(b);
            }else if(part!=null){
                String dst=checked(part.body,mapper.map(part.body,context));
                if(catalog!=null&&(!line.trim().startsWith(">")||englishMode)){
                    String shape=runtimeToken(line,part,"\u0001");int at=shape.indexOf('\u0001');
                    if(at>=0)catalog.add(new Token('D',part.body,shape.substring(0,at),shape.substring(at+1),context));
                }
                if(!dst.equals(part.body)){
                    changed++;
                    if(runtime!=null&&(!line.trim().startsWith(">")||englishMode))
                        runtime.put("D"+runtimeToken(line,part,part.body),runtimeToken(line,part,dst));
                }
                // Only explicit safe text tokens may be converted; preserve every
                // command, indentation, line ending, label and control delimiter.
                out.append(part.lead);
                 // Raw non-ASCII text is recognized as dialogue by its first
                 // byte. A Latin translation beginning with ASCII must keep
                 // an explicit dialogue marker, never become a command.
                 if(runtime==null&&catalog==null&&!dst.equals(part.body)&&part.lead.trim().isEmpty()&&
                    (dst.charAt(0)<128||Character.UnicodeScript.of(dst.codePointAt(0))==Character.UnicodeScript.LATIN))out.append('`');
                 out.append(dst).append(part.tail);
            }else{
                if(line.codePoints().anyMatch(c->c>127))safe=false;
                out.append(line);
            }
            // A textgosub/clickstr/ruby/text callback can make display text part
            // of game logic. Refuse automatic runtime substitution in unknown scripts.
            // Text/history exposed to script variables can affect branching,
            // and custom choices may query the raw choice label. Conservatively
            // decline runtime substitution when any such command is present,
            // including conditional inline commands.
            if(!trimmed.startsWith(";")&&part==null&&!choice.matches()&&LOGIC_TEXT.matcher(trimmed).find())safe=false;
            out.append(ending);
        }
        byte[] result;
        if(runtime!=null||catalog!=null)result=original.clone(); // runtime never exports or rewrites a script
        else try{
            ByteBuffer b=cs.newEncoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(out));result=new byte[b.remaining()];b.get(result);
        }catch(CharacterCodingException e){throw new IOException("Bản dịch không biểu diễn được bằng encoding gốc NScripter",e);}
        cipher(result,f.getName());
        return new Result(result,safe,changed);
    }
    static LinkedHashMap<String,String> runtime(Game game,Map<String,String> saved)throws IOException{
        LinkedHashMap<String,String> map=new LinkedHashMap<>();
        List<File> fs=files(game);if(fs.isEmpty())throw new IOException("Dạng script NScripter chưa hỗ trợ Việt hóa trong game");
        long size=0;for(File f:fs){
            if((size+=f.length())>4L*MAX_FILE)throw new IOException("Script NScripter quá lớn");
            Result r=transform(f,(src,context)->saved.getOrDefault(src,src),map);
            if(!r.utf8Safe)throw new IOException("Game dùng encoding hoặc script tùy chỉnh chưa tương thích Việt hóa trực tiếp. Chỉ bật với script ASCII/UTF-8 an toàn.");
            if(map.size()>MAX_ROWS)throw new IOException("Từ điển NScripter quá lớn");
        }
        return map;
    }
    static Catalog catalog(Game game)throws IOException{
        Catalog catalog=new Catalog();
        List<File> fs=files(game);if(fs.isEmpty())throw new IOException("Dạng script NScripter chưa hỗ trợ dịch trực tiếp");
        long size=0;for(File f:fs){
            if((size+=f.length())>4L*MAX_FILE)throw new IOException("Script NScripter quá lớn");
            Result r=transform(f,(text,context)->text,null,catalog);
            if(!r.utf8Safe)throw new IOException("Game dùng encoding hoặc script tùy chỉnh chưa tương thích dịch trực tiếp NScripter.");
        }
        return catalog;
    }
    /** Binary lengths, not executable code. Native reader rejects invalid records. */
    static void write(File f,Map<String,String> map)throws IOException{
        if(map.size()>MAX_ROWS)throw new IOException("Từ điển quá lớn");
        try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(f)))){
            out.writeInt(0x59555231);out.writeInt(map.size());
            for(Map.Entry<String,String> row:map.entrySet()){
                byte[] k=row.getKey().getBytes(StandardCharsets.UTF_8),v=row.getValue().getBytes(StandardCharsets.UTF_8);
                if(k.length<2||k.length>MAX_TOKEN+8||v.length<1||v.length>MAX_TOKEN+8)throw new IOException("Dòng thoại quá dài");
                out.writeInt(k.length);out.write(k);out.writeInt(v.length);out.write(v);
            }
        }
    }
}
