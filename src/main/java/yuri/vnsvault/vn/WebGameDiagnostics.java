package yuri.vnsvault.vn;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** A bounded, app-private previous/current session report. No game text,
 * raw console message, URL, absolute source path, save contents or provider credentials
 * are persisted. MV/MZ retain only bounded relative script names and missing identifiers. All writes run on one background worker, never render/UI. */
final class WebGameDiagnostics {
    static final String MISSING="Chưa có nhật ký lỗi của trò chơi này. Hãy mở game một lần để ghi nhận phiên chơi.";
    private static final int LIMIT=32*1024,MAX_ERRORS=24,MAX_STAGES=16;
    private static final ExecutorService DISK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"web-game-diagnostics");t.setDaemon(true);return t;});
    enum RuntimeKind {TYRANO_ASAR,TYRANO_LOOSE,EASY_WASM,RPG_MV,RPG_MZ}
    enum Stage {PREPARE,SERVER_READY,LAUNCH_CHECKED,WEBVIEW_CREATED,COOKIE_READY,PAGE_LOADING,PAGE_FINISHED,TYRANO_READY,RETRY}
    enum State {ACTIVE,USER_QUIT,START_FAILED,RENDER_CRASH,RENDER_KILLED,ACTIVITY_DESTROYED,CONFIG_CHANGED}
    enum ErrorKind {START_IO,START_SECURITY,START_CONFIG,START_OTHER,WEB_ERROR,HTTP_ERROR,JS_TYPE,JS_REFERENCE,JS_SYNTAX,JS_RANGE,JS_URI,JS_EVAL,JS_NETWORK,JS_REJECTION,JS_RESOURCE,JS_OTHER}
    enum Resource {DOCUMENT,SCRIPT,SCENARIO,IMAGE,AUDIO,FONT,DATA,WASM,OTHER}

    static boolean isMvMz(Game g){return g!=null&&("RPG Maker MV".equals(g.engine)||"RPG Maker MZ".equals(g.engine));}
    static boolean supports(Game g){return g!=null&&(isMvMz(g)||"TyranoScript".equals(g.engine)||"RPG Maker 2000/2003".equals(g.engine));}
    // A missing MV/MZ slot is the save bridge's normal "not present"
    // response. Only exclude a 404 for its own same-origin GET/HEAD; never
    // hide missing assets, remote requests, save write failures or main pages.
    static boolean expectedMissingSave(boolean main,int status,String method,String url,String origin){
        if(main||status!=404||!("GET".equals(method)||"HEAD".equals(method))||url==null||origin==null)return false;
        try{
            java.net.URI request=java.net.URI.create(url),local=java.net.URI.create(origin);
            if(!"http".equals(local.getScheme())||!"127.0.0.1".equals(local.getHost())||local.getPort()<1||!Objects.equals(request.getScheme(),local.getScheme())||!Objects.equals(request.getHost(),local.getHost())||request.getPort()!=local.getPort()||request.getUserInfo()!=null||request.getQuery()!=null||request.getFragment()!=null)return false;
            String path=request.getPath(),prefix="/__tsumigeya__/save/";if(path==null||!path.startsWith(prefix))return false;
            String name=path.substring(prefix.length());return !name.contains("/")&&!name.contains("\\")&&name.matches("(?i)[^.][^/]{0,220}\\.(?:rpgsave|rmmzsave)(?:\\.bak)?");
        }catch(IllegalArgumentException e){return false;}
    }
    // Verified non-strict L10nMV asks whether a localized file exists via
    // one-byte GET. Its 404 is a normal fallback to original data/asset;
    // the subsequent real read, base asset, remote or main-frame errors
    // must still be logged. If headers are unavailable, err on reporting.
    static boolean expectedMissingLanguageProbe(boolean verified,boolean main,int status,String method,String url,String origin,Map<String,String> headers){
        if(!verified||main||status!=404||!"GET".equals(method)||url==null||origin==null||headers==null)return false;
        boolean oneByte=false;for(Map.Entry<String,String> h:headers.entrySet())if("range".equalsIgnoreCase(h.getKey())&&"bytes=0-0".equals(h.getValue())){oneByte=true;break;}
        if(!oneByte)return false;
        try{
            java.net.URI request=java.net.URI.create(url),local=java.net.URI.create(origin);
            if(!"http".equals(local.getScheme())||!"127.0.0.1".equals(local.getHost())||local.getPort()<1||!Objects.equals(request.getScheme(),local.getScheme())||!Objects.equals(request.getHost(),local.getHost())||request.getPort()!=local.getPort()||request.getUserInfo()!=null||request.getQuery()!=null||request.getFragment()!=null)return false;
            String path=request.getPath();if(path==null||!path.startsWith("/lang/")||path.contains("\\")||path.contains("/../")||path.contains("/./"))return false;
            String rest=path.substring(6);int slash=rest.indexOf('/');if(slash<2||slash==rest.length()-1||!rest.substring(0,slash).matches("[a-zA-Z0-9_-]{2,40}"))return false;
            return path.matches("(?i).+\\.(?:json|png|jpg|jpeg|webp|rpgmvp|ogg|m4a|rpgmvo|rpgmvm)");
        }catch(IllegalArgumentException e){return false;}
    }
    private static boolean rpg(RuntimeKind k){return k==RuntimeKind.RPG_MV||k==RuntimeKind.RPG_MZ;}
    static Session begin(Context c,Game g){
        if(!supports(g))return null;
        String version="";
        try{version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ignored){}
        RuntimeKind kind="RPG Maker MV".equals(g.engine)?RuntimeKind.RPG_MV:"RPG Maker MZ".equals(g.engine)?RuntimeKind.RPG_MZ:"TyranoScript".equals(g.engine)?(g.packedAsar()?RuntimeKind.TYRANO_ASAR:RuntimeKind.TYRANO_LOOSE):RuntimeKind.EASY_WASM;
        return begin(c.getFilesDir(),g.id,kind,android.os.Build.VERSION.SDK_INT,version,android.os.Process.myPid());
    }
    static Session begin(File root,String id,RuntimeKind kind,int sdk,String version,int pid){
        if(kind==null||!validId(id))return null;
        try{return new Session(root,id,kind,sdk,version,pid);}catch(Exception ignored){return null;}
    }
    private static boolean validId(String id){return id!=null&&id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,127}");}
    private static String version(String raw){return raw!=null&&raw.matches("[0-9A-Za-z][0-9A-Za-z.+_-]{0,31}")?raw:"";}
    // Resolve the app-private root first (Android may alias /data/user/0).
    // No symlinks on controlled descendants, including the report itself.
    private static File file(File root,String id,boolean create)throws IOException{
        if(root==null||!validId(id))return null;
        File base=root.getCanonicalFile(),dir=new File(base,"web-game-diagnostics");
        if(Files.isSymbolicLink(dir.toPath())||!dir.getCanonicalFile().equals(dir))return null;
        if(create&&!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())return null;
        File result=new File(dir,id+".json");
        if(Files.isSymbolicLink(result.toPath())||!result.getCanonicalFile().equals(result))return null;
        return result;
    }
    private static JSONObject read(File f){
        if(f==null||!f.isFile()||f.length()>LIMIT)return null;
        try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[2048];int n;
            while((n=in.read(buffer))!=-1){if(out.size()+n>LIMIT)return null;out.write(buffer,0,n);}
            return new JSONObject(out.toString("UTF-8"));
        }catch(Exception ignored){return null;}
    }
    private static void write(File f,JSONObject object)throws Exception{
        if(f==null)return;
        byte[] data=object.toString().getBytes(StandardCharsets.UTF_8);
        if(data.length>LIMIT)return;
        Path temp=Files.createTempFile(f.getParentFile().toPath(),".report-",".tmp");
        try{
            try(FileOutputStream out=new FileOutputStream(temp.toFile())){out.write(data);out.getFD().sync();}
            if(Files.isSymbolicLink(f.toPath()))return;
            try{Files.move(temp,f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,f.toPath(),StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    static final class Session {
        private final File root;private final RuntimeKind runtimeKind;private final String id,token=UUID.randomUUID().toString();
        private final JSONObject current=new JSONObject();
        private final JSONArray checkpoints=new JSONArray(),errors=new JSONArray();
        private final Map<String,JSONObject> unique=new LinkedHashMap<>();
        private State state=State.ACTIVE;private String pending;private boolean queued;
        Session(File root,String id,RuntimeKind kind,int sdk,String appVersion,int pid)throws Exception{
            this.root=root;this.id=id;this.runtimeKind=kind;
            current.put("session",token).put("runtime",kind.name()).put("sdk",Math.max(0,sdk)).put("version",version(appVersion)).put("pid",Math.max(0,pid))
                .put("started",System.currentTimeMillis()).put("state",state.name()).put("checkpoints",checkpoints).put("errors",errors).put("omitted",0);
            checkpoints.put(new JSONObject().put("stage",Stage.PREPARE.name()).put("time",System.currentTimeMillis()));
            submit(true);
        }
        // Writes are serialized. A stale event from an older Activity cannot
        // overwrite a newer session. Only two sessions are kept per game.
        private void submit(boolean first){
            final String snapshot=current.toString();
            if(first){DISK.execute(()->persist(snapshot,true));return;}
            // Coalesce bursts of distinct or repeated WebView errors before
            // they reach the disk; at most one pending writer per session.
            pending=snapshot;if(queued)return;queued=true;
            DISK.execute(()->{
                String next;synchronized(this){next=pending;pending=null;queued=false;}
                if(next!=null)persist(next,false);
            });
        }
        private void persist(String snapshot,boolean first){try{
            File f=file(root,id,true);if(f==null)return;
            JSONObject old=read(f),previous=old==null?null:old.optJSONObject(first?"current":"previous");
            if(!first&&(old==null||old.optJSONObject("current")==null||!token.equals(old.optJSONObject("current").optString("session"))))return;
            JSONObject data=new JSONObject().put("current",new JSONObject(snapshot));if(previous!=null)data.put("previous",previous);
            write(f,data);
        }catch(Exception ignored){}}
        synchronized void stage(Stage value){
            if(state!=State.ACTIVE||value==null||checkpoints.length()>=MAX_STAGES)return;
            try{
                // WebView can emit repeated page-finished callbacks.
                for(int i=0;i<checkpoints.length();i++)if(value.name().equals(checkpoints.getJSONObject(i).optString("stage")))return;
                checkpoints.put(new JSONObject().put("stage",value.name()).put("time",System.currentTimeMillis()));submit(false);
            }catch(Exception ignored){}
        }
        synchronized void error(ErrorKind kind,Resource resource,boolean main,int code,int line){
            error(kind,resource,main,code,line,"","");
        }
        private synchronized void error(ErrorKind kind,Resource resource,boolean main,int code,int line,String script,String missing){
            if(state!=State.ACTIVE||kind==null||resource==null)return;
            code=Math.max(-999,Math.min(999,code));line=Math.max(0,Math.min(1000000,line));
            String key=kind.name()+":"+resource.name()+":"+main+":"+code+":"+line+":"+script+":"+missing;
            try{
                JSONObject record=unique.get(key);
                if(record!=null){
                    int n=Math.min(9999,record.optInt("count",1)+1);record.put("count",n);
                    // Repeated WebView errors cannot flood the worker.
                    if(n<=64&&(n&(n-1))==0)submit(false);return;
                }
                if(errors.length()>=MAX_ERRORS){int n=Math.min(9999,current.optInt("omitted",0)+1);current.put("omitted",n);if(n<=64&&(n&(n-1))==0)submit(false);return;}
                record=new JSONObject().put("kind",kind.name()).put("resource",resource.name()).put("main",main).put("code",code).put("line",line).put("count",1).put("time",System.currentTimeMillis());
                if(!script.isEmpty())record.put("script",script);if(!missing.isEmpty())record.put("missing",missing);
                unique.put(key,record);errors.put(record);submit(false);
            }catch(Exception ignored){}
        }
        synchronized void finish(State reason){
            if(reason==null||reason==State.ACTIVE||state!=State.ACTIVE)return;
            state=reason;
            try{current.put("state",state.name()).put("ended",System.currentTimeMillis());submit(false);}catch(Exception ignored){}
        }
        void startupFailed(Throwable error){
            ErrorKind kind=error instanceof SecurityException?ErrorKind.START_SECURITY:error instanceof IOException?ErrorKind.START_IO:error instanceof JSONException?ErrorKind.START_CONFIG:ErrorKind.START_OTHER;
            error(kind,Resource.OTHER,true,0,0);finish(State.START_FAILED);
        }
        void webError(boolean http,boolean main,int code,String url){error(http?ErrorKind.HTTP_ERROR:ErrorKind.WEB_ERROR,resource(url,main),main,code,0);}
        void consoleError(String message,String source,int line){
            ErrorKind kind=consoleKind(message);
            if(!rpg(runtimeKind)){error(kind,resource(source,false),false,0,line);return;}
            String bounded=message==null?"":message.substring(0,Math.min(8192,message.length()));
            Matcher location=LOCAL_FRAME.matcher(bounded);
            boolean printer=bounded.startsWith("[Yuri MV/MZ error screen] ");
            String script="";int actualLine=printer?0:line;
            // Stack traces from SceneManager.catchException give the offending
            // plugin, not the console.error call site in rpg_managers.js.
            while(location.find()){
                String candidate=safeScript(location.group(1));
                if(!candidate.isEmpty()){script=candidate;actualLine=Integer.parseInt(location.group(2));break;}
            }
            if(script.isEmpty()&&!printer){
                Matcher origin=LOCAL_SOURCE.matcher(source==null?"":source.substring(0,Math.min(2048,source.length())));
                if(origin.matches())script=safeScript(origin.group(1));
            }
            String missing="";
            if(kind==ErrorKind.JS_REFERENCE){Matcher ref=MISSING_IDENTIFIER.matcher(bounded);if(ref.find())missing=ref.group(1);}
            error(kind,script.isEmpty()?resource(source,false):Resource.SCRIPT,false,0,actualLine,script,missing);
        }
    }
    // Only local WebView script paths, never host URLs, query strings, external
    // links, game-root paths, or untrusted free-form console messages.
    private static final String SCRIPT_PATH="((?:www/)?js/(?:[A-Za-z0-9_ .()-]{1,80}/){0,5}[A-Za-z0-9_ .()-]{1,100}\\.m?js|__yuri_assist__/[a-z-]{1,64}\\.js)";
    private static final Pattern LOCAL_SOURCE=Pattern.compile("^http://127\\.0\\.0\\.1(?::[0-9]{1,5})?/"+SCRIPT_PATH+"(?:[?#].*)?$");
    private static final Pattern LOCAL_FRAME=Pattern.compile("http://127\\.0\\.0\\.1(?::[0-9]{1,5})?/"+SCRIPT_PATH+":([0-9]{1,7})(?::[0-9]{1,7})?(?=\\s|\\)|$)");
    private static final Pattern RELATIVE_SCRIPT=Pattern.compile("^"+SCRIPT_PATH+"$");
    private static final Pattern MISSING_IDENTIFIER=Pattern.compile("ReferenceError:[ \\t\\r\\n]*([A-Za-z_$][A-Za-z0-9_$]{0,63}) is not defined(?:[\\s.]|$)");
    private static String safeScript(String raw){
        if(raw==null||raw.length()>160||!RELATIVE_SCRIPT.matcher(raw).matches())return "";
        for(String part:raw.split("/"))if(part.equals(".")||part.equals(".."))return "";
        return raw;
    }
    private static String safeIdentifier(String raw){return raw!=null&&raw.matches("[A-Za-z_$][A-Za-z0-9_$]{0,63}")?raw:"";}
    // Only fixed classification labels leave these functions, never the input.
    static ErrorKind consoleKind(String text){
        String x=text==null?"":text.substring(0,Math.min(240,text.length()));
        if(x.contains("TypeError"))return ErrorKind.JS_TYPE;
        if(x.contains("ReferenceError"))return ErrorKind.JS_REFERENCE;
        if(x.contains("SyntaxError"))return ErrorKind.JS_SYNTAX;
        if(x.contains("RangeError"))return ErrorKind.JS_RANGE;
        if(x.contains("URIError"))return ErrorKind.JS_URI;
        if(x.contains("EvalError"))return ErrorKind.JS_EVAL;
        if(x.contains("NetworkError"))return ErrorKind.JS_NETWORK;
        if(x.contains("Unhandled")||x.contains("Uncaught (in promise)"))return ErrorKind.JS_REJECTION;
        if(x.contains("Failed to load resource")||x.contains("[Yuri MV/MZ error screen] Loading Error"))return ErrorKind.JS_RESOURCE;
        return ErrorKind.JS_OTHER;
    }
    static Resource resource(String url,boolean main){
        if(main)return Resource.DOCUMENT;
        String x=url==null?"":url.substring(0,Math.min(2048,url.length())).split("[?#]",2)[0].toLowerCase(Locale.ROOT);
        if(x.endsWith(".js")||x.endsWith(".mjs"))return Resource.SCRIPT;
        if(x.endsWith(".ks")||x.endsWith(".tjs"))return Resource.SCENARIO;
        if(x.matches(".*\\.(?:png|jpg|jpeg|webp|gif|bmp|svg)$"))return Resource.IMAGE;
        if(x.matches(".*\\.(?:ogg|wav|mp3|m4a|aac|flac|mid)$"))return Resource.AUDIO;
        if(x.matches(".*\\.(?:ttf|otf|woff|woff2)$"))return Resource.FONT;
        if(x.matches(".*\\.(?:json|ldb|lmt|lmu|dat)$"))return Resource.DATA;
        if(x.endsWith(".wasm"))return Resource.WASM;
        if(x.endsWith(".html")||x.endsWith(".htm"))return Resource.DOCUMENT;
        return Resource.OTHER;
    }
    static boolean hasReport(Context c,String id){return hasReport(c.getFilesDir(),id);}
    static boolean hasReport(File root,String id){try{JSONObject data=read(file(root,id,false));return data!=null&&data.optJSONObject("current")!=null;}catch(Exception ignored){return false;}}
    static String report(Context c,String id){return report(c.getFilesDir(),id);}
    static String report(File root,String id){
        try{
            JSONObject data=read(file(root,id,false));if(data==null||data.optJSONObject("current")==null)return MISSING;
            StringBuilder out=new StringBuilder();format(out,data.optJSONObject("current"),"Phiên chơi gần nhất");
            if(data.optJSONObject("previous")!=null){out.append("\n\n");format(out,data.optJSONObject("previous"),"Phiên trước đó");}
            return out.toString();
        }catch(Exception ignored){return MISSING;}
    }
    private static String time(long ms){return ms<=0?"không rõ":new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date(ms));}
    private static <T extends Enum<T>> T parse(Class<T> cls,String raw){try{return Enum.valueOf(cls,raw);}catch(Exception ignored){return null;}}
    private static String runtime(RuntimeKind k){return k==RuntimeKind.RPG_MV?"RPG Maker MV":k==RuntimeKind.RPG_MZ?"RPG Maker MZ":k==RuntimeKind.TYRANO_ASAR?"TyranoScript · ASAR":k==RuntimeKind.TYRANO_LOOSE?"TyranoScript · thư mục":"EasyRPG · WebAssembly";}
    private static String stageName(Stage s){switch(s){case PREPARE:return "Chuẩn bị runtime";case SERVER_READY:return "Máy chủ game sẵn sàng";case LAUNCH_CHECKED:return "Kiểm tra điều kiện khởi chạy xong";case WEBVIEW_CREATED:return "WebView đã tạo";case COOKIE_READY:return "Phiên truy cập nội bộ sẵn sàng";case PAGE_LOADING:return "Đang tải trang game";case PAGE_FINISHED:return "WebView đã tải trang";case TYRANO_READY:return "TyranoScript đã khởi tạo trình chạy";case RETRY:return "Người dùng yêu cầu tải lại";default:return "";}}
    private static String stateName(State s){
        if(s==null||s==State.ACTIVE)return "Chưa ghi nhận kết thúc (có thể vẫn đang chơi hoặc tiến trình bị dừng; không đủ căn cứ xác định crash).";
        switch(s){case USER_QUIT:return "Người dùng chủ động thoát game.";case START_FAILED:return "Không khởi chạy được game.";case RENDER_CRASH:return "Tiến trình dựng hình WebView bị crash.";case RENDER_KILLED:return "Tiến trình dựng hình WebView bị hệ thống dừng.";case CONFIG_CHANGED:return "Activity được tạo lại do thay đổi cấu hình.";case ACTIVITY_DESTROYED:return "Activity đã đóng, không ghi nhận người dùng chủ động thoát.";default:return "";}
    }
    private static void format(StringBuilder out,JSONObject s,String heading){
        RuntimeKind kind=parse(RuntimeKind.class,s.optString("runtime"));State state=parse(State.class,s.optString("state"));
        out.append(heading).append(": ").append(time(s.optLong("started",0))).append(" (PID ").append(Math.max(0,s.optInt("pid",0))).append(")\n");
        if(kind!=null)out.append(runtime(kind)).append(" · ");
        out.append("Yuri ").append(version(s.optString("version"))).append(" · Android API ").append(Math.max(0,s.optInt("sdk",0))).append('\n').append(stateName(state));
        if(s.optLong("ended",0)>0)out.append(" ").append(time(s.optLong("ended")));
        out.append("\n\nCheckpoint khởi động/chạy:\n");
        JSONArray stages=s.optJSONArray("checkpoints");
        if(stages!=null)for(int i=0;i<Math.min(MAX_STAGES,stages.length());i++){JSONObject row=stages.optJSONObject(i);if(row==null)continue;Stage stage=parse(Stage.class,row.optString("stage"));if(stage!=null)out.append(time(row.optLong("time",0))).append(" ").append(stageName(stage)).append('\n');}
        JSONArray errors=s.optJSONArray("errors");
        out.append(rpg(kind)?"\nLỗi đã ghi nhận (loại lỗi, tệp script và dòng nếu có):\n":"\nLỗi đã ghi nhận (chỉ loại lỗi và mã kỹ thuật):\n");
        if(errors==null||errors.length()==0)out.append("Không có lỗi được ghi.\n");
        else for(int i=0;i<Math.min(MAX_ERRORS,errors.length());i++){
            JSONObject row=errors.optJSONObject(i);if(row==null)continue;ErrorKind e=parse(ErrorKind.class,row.optString("kind"));Resource r=parse(Resource.class,row.optString("resource"));if(e==null||r==null)continue;
            out.append(time(row.optLong("time",0))).append(" ").append(e.name()).append(" · ").append(r.name());
            if(row.optBoolean("main",false))out.append(" · trang chính");
            if(row.optInt("code",0)!=0)out.append(" · mã ").append(Math.max(-999,Math.min(999,row.optInt("code"))));
            if(rpg(kind)){
                String script=safeScript(row.optString("script")),missing=safeIdentifier(row.optString("missing"));
                if(!missing.isEmpty()&&e==ErrorKind.JS_REFERENCE){
                    out.append(" · ReferenceError: ").append(missing).append(" is not defined");
                    if("require".equals(missing)||"process".equals(missing)||"nw".equals(missing))
                        out.append(" · Plugin có thể cần Node.js/NW.js của máy tính; WebView Android không cung cấp API này.");
                }
                if(!script.isEmpty())out.append(" · ").append(script);
            }
            if(row.optInt("line",0)>0)out.append(" · dòng ").append(Math.min(1000000,row.optInt("line")));
            out.append(" · ").append(Math.max(1,Math.min(9999,row.optInt("count",1)))).append(" lần\n");
        }
        int omitted=Math.max(0,Math.min(9999,s.optInt("omitted",0)));if(omitted>0)out.append("Đã giới hạn thêm ").append(omitted).append(" lỗi.\n");
        out.append(rpg(kind)?"Không lưu hội thoại, đường dẫn tuyệt đối, URL, nội dung console đầy đủ, API key hoặc save game. Hãy kiểm tra nhật ký trước khi chia sẻ.":"Không thu thập hội thoại, đường dẫn, URL, nội dung console, API key hoặc save game.");
    }
    // Host regression tests wait for queued writes; never used by game UI.
    static void awaitWrites()throws Exception{DISK.submit(()->{}).get(10,TimeUnit.SECONDS);}
}
