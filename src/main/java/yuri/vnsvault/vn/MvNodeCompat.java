package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Minimal, original WebView compatibility for the known Live2D plugin's
 * actual file operations. No Node runtime, no OS paths, no protection edits. */
final class MvNodeCompat {
    static final String VIRTUAL_ROOT="/__yuri_mv_game__";
    static final int MAX_READ=1024*1024, MAX_WRITE=64*1024, MAX_REQUEST=384*1024;
    private static final String CREDIT="data/auth.txt";
    private final File content,overlay;

    MvNodeCompat(File content,File privateRoot,String gameId)throws IOException {
        this.content=content.getCanonicalFile();
        if(!this.content.isDirectory()||gameId==null||!gameId.matches("[a-zA-Z0-9_-]{1,100}"))throw new IOException("Phạm vi game không hợp lệ");
        overlay=inside(privateRoot,"mv-node-compat/"+gameId).getAbsoluteFile();
    }

    static boolean supported(File content) {
        try {
            File plugin=inside(content,"js/plugins/enc_lv2d.js"),manifest=inside(content,"js/plugins.js");
            if(!plugin.isFile()||!manifest.isFile())return false;
            String source=readUtf8(manifest,2*1024*1024);
            int first=source.indexOf('['),last=source.lastIndexOf(']');
            if(first<0||last<first)return false;
            JSONArray entries=new JSONArray(source.substring(first,last+1));
            for(int i=0;i<entries.length();i++){
                JSONObject entry=entries.optJSONObject(i);
                if(entry!=null&&"enc_lv2d".equalsIgnoreCase(entry.optString("name"))&&entry.optBoolean("status"))
                    return compatibleSource(readUtf8(plugin,2*1024*1024));
            }
            return false;
        }catch(Exception e){return false;}
    }

    /** Initial support is for this actual call shape, not every plugin with
     * the same filename. No protected values or plugin source are bundled. */
    static boolean compatibleSource(String source){
        return Pattern.compile("\\brequire\\s*\\(\\s*['\"]fs['\"]\\s*\\)").matcher(source).find()
            &&Pattern.compile("\\brequire\\s*\\(\\s*['\"]path['\"]\\s*\\)").matcher(source).find()
            &&source.contains("process.mainModule.filename")&&source.contains("path.dirname")
            &&source.contains("fs.existsSync")&&source.contains("fs.readFileSync")&&source.contains("fs.writeFileSync")
            &&source.contains("game_end_icon3.png")&&source.contains("game_end_icon3.rpgmvp")
            &&source.contains("auth.txt")&&source.contains("live2dModel")&&source.contains("voice.csv");
    }

    static String relative(String raw)throws IOException {
        if(raw==null||raw.length()>1024)throw new SecurityException("Đường dẫn không được hỗ trợ");
        String name=raw.replace('\\','/');
        if(name.startsWith(VIRTUAL_ROOT+"/"))name=name.substring(VIRTUAL_ROOT.length()+1);
        try{return ArchivePath.checked(name,false);}catch(IOException bad){throw new SecurityException("Đường dẫn không được hỗ trợ");}
    }
    private static boolean image(String p){return p.equals("img/system/game_end_icon3.png")||p.equals("img/system/game_end_icon3.rpgmvp");}
    private static boolean voice(String p){return p.matches("live2dModel/[^/]{1,180}/voice\\.csv");}
    private static boolean readable(String p){return voice(p)||p.equals(CREDIT);}

    /** Reject links at every component, including the final target, even when
     * a link points back into the game. Do not case-fold or substitute assets. */
    static File inside(File root,String relative)throws IOException {
        File base=root.getCanonicalFile(),file=base;
        if(Files.isSymbolicLink(root.toPath()))throw new SecurityException("Liên kết không được hỗ trợ");
        for(String part:ArchivePath.checked(relative,false).split("/")){
            file=new File(file,part);
            if(Files.isSymbolicLink(file.toPath()))throw new SecurityException("Liên kết không được hỗ trợ");
        }
        if(!file.getCanonicalFile().equals(file.getAbsoluteFile())||!file.getPath().startsWith(base.getPath()+File.separator))
            throw new SecurityException("Đường dẫn không được hỗ trợ");
        return file;
    }

    private File original(String name)throws IOException{return inside(content,name);}
    private File creditForRead()throws IOException{
        File genuine=original(CREDIT),privateCopy=inside(overlay,CREDIT);
        if(!genuine.isFile()||!privateCopy.isFile())return genuine;
        return Arrays.equals(readBytes(genuine,MAX_READ),readBytes(privateCopy,MAX_READ))?privateCopy:genuine;
    }

    synchronized JSONObject request(JSONObject request)throws Exception{
        String op=request.getString("op"),name=relative(request.getString("path"));
        if(op.equals("exists")){
            if(!image(name)&&!readable(name))throw new SecurityException("Thao tác không được hỗ trợ");
            File target=original(name);
            return new JSONObject().put("exists",target.isFile());
        }
        if(op.equals("read")){
            if(!readable(name))throw new SecurityException("Thao tác không được hỗ trợ");
            File target=name.equals(CREDIT)?creditForRead():original(name);
            if(!target.isFile())throw new FileNotFoundException("Không tìm thấy tệp game");
            return new JSONObject().put("text",readUtf8(target,MAX_READ));
        }
        if(op.equals("write")){
            // Preserve the supplied plugin's actual credit output, but store
            // it privately. Do not write the original game, images or code.
            if(!name.equals(CREDIT))throw new SecurityException("Không được ghi tệp game");
            byte[] data=request.getString("text").getBytes(StandardCharsets.UTF_8);
            if(data.length>MAX_WRITE)throw new IOException("Tệp văn bản quá lớn");
            File genuine=original(CREDIT);
            // This verified variant rewrites the original, genuine attribution
            // byte-for-byte. Never manufacture missing or altered credit text.
            if(!genuine.isFile())throw new FileNotFoundException("Không tìm thấy ghi công gốc");
            if(!Arrays.equals(data,readBytes(genuine,MAX_WRITE)))throw new SecurityException("Không được đổi ghi công gốc");
            File target=inside(overlay,CREDIT);
            if(!target.getParentFile().isDirectory()&&!target.getParentFile().mkdirs())throw new IOException("Không tạo được thư mục lưu riêng");
            target=inside(overlay,CREDIT);
            File temp=File.createTempFile("credit-",".tmp",target.getParentFile());
            try{
                try(OutputStream out=new FileOutputStream(temp)){out.write(data);}
                // Same private directory; use atomic replacement when offered.
                try{Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
                catch(AtomicMoveNotSupportedException unsupported){Files.move(temp.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);}
            }finally{temp.delete();}
            return new JSONObject().put("written",data.length);
        }
        throw new SecurityException("Thao tác không được hỗ trợ");
    }

    private static String readUtf8(File file,int max)throws IOException{
        return new String(readBytes(file,max),StandardCharsets.UTF_8);
    }
    private static byte[] readBytes(File file,int max)throws IOException{
        if(file.length()>max)throw new IOException("Tệp văn bản quá lớn");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=Files.newInputStream(file.toPath(),LinkOption.NOFOLLOW_LINKS)){
            byte[] buffer=new byte[8192];int count;
            while((count=in.read(buffer))!=-1){if(count>max-bytes.size())throw new IOException("Tệp văn bản quá lớn");bytes.write(buffer,0,count);}
        }
        return bytes.toByteArray();
    }
}
