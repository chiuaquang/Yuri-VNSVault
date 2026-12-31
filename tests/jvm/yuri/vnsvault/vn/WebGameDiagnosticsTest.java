package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.Map;
import java.util.Collections;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static yuri.vnsvault.vn.WebGameDiagnostics.*;

public final class WebGameDiagnosticsTest {
    static int passed;
    static void ok(boolean value,String label){if(!value)throw new AssertionError(label);passed++;System.out.println("PASS "+label);}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("web-report").toFile(),dir=new File(root,"web-game-diagnostics");
        ok(!hasReport(root,"tyrano-fixture")&&report(root,"tyrano-fixture").equals(MISSING)&&!dir.exists(),"Web diagnostics missing report is explicit and read-only");
        String origin="http://127.0.0.1:24567",slot=origin+"/__tsumigeya__/save/common.rpgsave";
        ok(expectedMissingSave(false,404,"GET",slot,origin)&&expectedMissingSave(false,404,"HEAD",origin+"/__tsumigeya__/save/file1.rmmzsave.bak",origin),"Only normal same-origin missing MV/MZ slots are ignored");
        ok(!expectedMissingSave(false,404,"GET",origin+"/img/missing.png",origin)&&!expectedMissingSave(false,404,"PUT",slot,origin)&&!expectedMissingSave(true,404,"GET",slot,origin)&&!expectedMissingSave(false,500,"GET",slot,origin),"Real missing assets and save write/server/main-document errors remain visible");
        ok(!expectedMissingSave(false,404,"GET",slot.replace(":24567",":24568"),origin)&&!expectedMissingSave(false,404,"GET",slot.replace("127.0.0.1","example.com"),origin)&&!expectedMissingSave(false,404,"GET",origin+"/__tsumigeya__/save/../foo.rpgsave",origin),"Other ports, remote origins and traversing paths are never suppressed");
        String localized=origin+"/lang/en/Animations.json";Map<String,String> probe=Collections.singletonMap("Range","bytes=0-0");
        ok(expectedMissingLanguageProbe(true,false,404,"GET",localized,origin,probe),"Verified optional locale probe 404 is not a load failure");
        ok(!expectedMissingLanguageProbe(false,false,404,"GET",localized,origin,probe)&&!expectedMissingLanguageProbe(true,false,404,"GET",localized,origin,Collections.emptyMap())&&!expectedMissingLanguageProbe(true,false,404,"GET",origin+"/img/base.png",origin,probe)&&!expectedMissingLanguageProbe(true,false,404,"GET",origin+"/lang/en/../base.png",origin,probe)&&!expectedMissingLanguageProbe(true,false,500,"GET",localized,origin,probe),"Actual loads, unknown plugins, base assets, unsafe paths and 500 remain diagnosed");
        Session first=begin(root,"tyrano-fixture",RuntimeKind.TYRANO_ASAR,37,"0.2.57",111);
        first.stage(Stage.SERVER_READY);first.stage(Stage.LAUNCH_CHECKED);first.stage(Stage.WEBVIEW_CREATED);first.stage(Stage.COOKIE_READY);
        first.stage(Stage.PAGE_LOADING);first.stage(Stage.PAGE_FINISHED);first.stage(Stage.TYRANO_READY);
        String secret="api_key_abcd SECRET_DIALOGUE_中文";
        first.consoleError("Uncaught TypeError: "+secret,"http://127.0.0.1/private/game.js?token="+secret,24);
        first.consoleError("Uncaught TypeError: "+secret,"http://127.0.0.1/private/game.js?token="+secret,24);
        first.webError(true,false,404,"http://127.0.0.1/private/voice.ogg?token="+secret);
        first.webError(false,true,-6,"http://127.0.0.1/private/index.html?token="+secret);
        first.finish(State.RENDER_CRASH);first.finish(State.ACTIVITY_DESTROYED);awaitWrites();
        String report=report(root,"tyrano-fixture");
        ok(hasReport(root,"tyrano-fixture")&&report.contains("TyranoScript · ASAR")&&report.contains("Yuri 0.2.57")&&report.contains("Android API 37"),"Web report identifies real engine, container, app/API version");
        ok(report.contains("TyranoScript đã khởi tạo")&&report.contains("WebView đã tải trang")&&report.contains("Máy chủ game sẵn sàng"),"Web startup checkpoints retained before rendering");
        ok(report.contains("bị crash")&&!report.contains("Activity đã đóng"),"Renderer crash survives later lifecycle teardown");
        ok(report.contains("JS_TYPE · SCRIPT")&&report.contains("dòng 24")&&report.contains("2 lần")&&report.contains("HTTP_ERROR · AUDIO · mã 404")&&report.contains("WEB_ERROR · DOCUMENT · trang chính · mã -6"),"Safe console and WebView errors record numeric code, resource and repeat count");
        String disk=Files.readString(new File(dir,"tyrano-fixture.json").toPath());
        ok(!disk.contains(secret)&&!report.contains(secret)&&!disk.contains("127.0.0.1")&&!disk.contains("private/")&&!disk.contains("game.js")&&!disk.contains("voice.ogg"),"No raw dialogue, key, URL or source filename stored");
        Session second=begin(root,"tyrano-fixture",RuntimeKind.TYRANO_LOOSE,37,"0.2.57",222);
        second.stage(Stage.PAGE_LOADING);second.finish(State.USER_QUIT);second.finish(State.ACTIVITY_DESTROYED);
        // Late old callback must not overwrite a new session.
        first.consoleError("ReferenceError: old secret","old.js",30);
        awaitWrites();report=report(root,"tyrano-fixture");
        ok(report.contains("Người dùng chủ động thoát game")&&report.contains("Phiên trước đó")&&report.contains("bị crash")&&report.contains("TyranoScript · thư mục"),"Normal user exit and prior crash kept separately");
        Session interrupted=begin(root,"tyrano-fixture",RuntimeKind.TYRANO_LOOSE,37,"0.2.57",333);
        interrupted.stage(Stage.SERVER_READY);awaitWrites();
        Session failed=begin(root,"tyrano-fixture",RuntimeKind.TYRANO_LOOSE,37,"0.2.57",444);
        failed.startupFailed(new FileNotFoundException(secret));awaitWrites();report=report(root,"tyrano-fixture");
        ok(report.contains("Không khởi chạy được game")&&report.contains("START_IO")&&report.contains("Chưa ghi nhận kết thúc")&&!report.contains(secret)&&!report.contains("bị crash"),"Startup failure and process-interrupted prior session are distinguished; only two retained");
        Session easy=begin(root,"easy-fixture",RuntimeKind.EASY_WASM,37,"0.2.57",555);
        easy.finish(State.RENDER_KILLED);awaitWrites();
        ok(report(root,"easy-fixture").contains("EasyRPG · WebAssembly")&&report(root,"easy-fixture").contains("hệ thống dừng")&&!report(root,"tyrano-fixture").contains("EasyRPG"),"EasyRPG WASM has separate per-game report and renderer termination reason");
        ok(supports(new Game("MV fixture","RPG Maker MV",root,"www/index.html"))&&supports(new Game("MZ fixture","RPG Maker MZ",root,"index.html"))&&!supports(new Game("VX fixture","RPG Maker VX",root,"")),"MV and MZ diagnostics use the same web reporting entry point");
        Session mv=begin(root,"mv-fixture",RuntimeKind.RPG_MV,37,"0.2.62",701);
        mv.stage(Stage.PAGE_FINISHED);
        mv.consoleError("ReferenceError: Textsize is not defined\n    at plugin (http://127.0.0.1:24567/js/plugins/WindowText.js:125:17)\n    at SceneManager (http://127.0.0.1:24567/js/rpg_managers.js:88:2)", "http://127.0.0.1:24567/js/rpg_managers.js",88);
        mv.consoleError("[Yuri MV/MZ error screen] ReferenceError: Textsize is not defined","http://127.0.0.1:24567/index.html",87);
        mv.consoleError("TypeError: "+secret,"http://127.0.0.1:24567/js/plugins/BadPlugin.js?token="+secret,200);
        // Verify the same missing desktop runtime API as the reported MV screen.
        mv.consoleError("Uncaught ReferenceError: require is not defined\n    at SceneManager.run (http://127.0.0.1:24567/js/plugins/DesktopOnly.js:1076:14)", "http://127.0.0.1:24567/js/plugins/DesktopOnly.js",1076);
        // Error remains visible without the process crashing or activity closing.
        awaitWrites();String mvReport=report(root,"mv-fixture"),mvDisk=Files.readString(new File(dir,"mv-fixture.json").toPath());
        ok(mvReport.contains("RPG Maker MV")&&mvReport.contains("ReferenceError: Textsize is not defined")&&mvReport.contains("js/plugins/WindowText.js · dòng 125")&&mvReport.contains("Chưa ghi nhận kết thúc")&&!mvReport.contains("dòng 87"),"MV records visible error and precise first local stack frame before exiting");
        ok(mvReport.contains("js/plugins/BadPlugin.js · dòng 200")&&!mvReport.contains(secret)&&!mvDisk.contains(secret)&&!mvDisk.contains("127.0.0.1")&&!mvDisk.contains("token="),"MV report keeps safe relative plugin name, never raw stack, query, credentials or dialogue");
        ok(mvReport.contains("ReferenceError: require is not defined")&&mvReport.contains("Node.js/NW.js")&&mvReport.contains("js/plugins/DesktopOnly.js · dòng 1076"),"MV exposes missing desktop runtime API without suppressing the error");
        Session mz=begin(root,"mz-fixture",RuntimeKind.RPG_MZ,37,"0.2.62",702);
        mz.consoleError("TypeError: "+secret+"\n at bad (https://external.example/js/plugins/SECRET.js:45:1)","http://127.0.0.1:24567/js/../PrivateFile.js",12);
        mz.consoleError("Uncaught SyntaxError: unexpected token","http://127.0.0.1:24567/www/js/plugins/Story.js",48);
        mz.finish(State.USER_QUIT);awaitWrites();String mzReport=report(root,"mz-fixture");
        ok(mzReport.contains("RPG Maker MZ")&&mzReport.contains("www/js/plugins/Story.js · dòng 48")&&mzReport.contains("Người dùng chủ động thoát game")&&!mzReport.contains("PrivateFile.js")&&!mzReport.contains("external.example")&&!mzReport.contains("SECRET.js"),"MZ reports script failures without external or traversing paths");
        // Exercise the real guarded HTTP response that PlayerActivity loads.
        android.content.Context ctx=new android.content.Context(new File(root,"app"),new File("src/main/assets"));
        android.os.Environment.downloads=new File(root,"Download");
        for(String engine:new String[]{"MV","MZ"}){
            File gameDir=new File(root,engine);
            String scriptName=engine.equals("MV")?"js/rpg_core.js":"js/rmmz_core.js";
            String original="<html><head><script src=\""+scriptName+"\"></script></head><body></body></html>";
            String js="// engine script fixture";
            SavedTranslationLaunchTest.write(new File(gameDir,"index.html"),original);
            SavedTranslationLaunchTest.write(new File(gameDir,scriptName),js);
            Game game=Game.detect(gameDir);
            try(LocalServer server=SavedTranslationLaunchTest.openTestServer(ctx,game,true)){
                java.net.HttpURLConnection html=server.openLocal(server.host()+"/index.html","GET",java.util.Collections.emptyMap());
                String result;try{result=CoreTest.body(html);}finally{html.disconnect();}
                ok(result.contains("__YuriRpgErrorObserver")&&result.indexOf("__YuriRpgErrorObserver")<result.indexOf("src=\""+scriptName),engine+" observer loaded before original game scripts even with live translation disabled");
                java.net.HttpURLConnection originalScript=server.openLocal(server.host()+"/"+scriptName,"GET",java.util.Collections.emptyMap());
                try{ok(CoreTest.body(originalScript).equals(js)&&Files.readString(new File(gameDir,"index.html").toPath()).equals(original),engine+" launch diagnostics never rewrite original HTML or JS");}finally{originalScript.disconnect();}
            }
        }
        Session noisy=begin(root,"burst",RuntimeKind.TYRANO_ASAR,37,"invalid SECRET version",666);
        for(int i=0;i<200;i++)noisy.consoleError("SyntaxError: "+secret,"http://private/"+i+".js",i);
        noisy.finish(State.CONFIG_CHANGED);awaitWrites();
        JSONObject bounded=new JSONObject(Files.readString(new File(dir,"burst.json").toPath())).getJSONObject("current");
        ok(bounded.getJSONArray("errors").length()==24&&bounded.getInt("omitted")==176&&new File(dir,"burst.json").length()<32768,"Error burst bounded and persisted on terminal event");
        ok(report(root,"burst").contains("thay đổi cấu hình")&&!report(root,"burst").contains("SECRET"),"Configuration recreation distinct; invalid metadata never emitted");
        ok(begin(root,"../escape",RuntimeKind.TYRANO_LOOSE,37,"0.2.57",1)==null&&report(root,"../escape").equals(MISSING),"Invalid game IDs never escape private diagnostics directory");
        File external=new File(root,"external.json");Files.writeString(external.toPath(),secret,StandardCharsets.UTF_8);
        Files.createSymbolicLink(new File(dir,"symlink.json").toPath(),external.toPath());
        Session symlink=begin(root,"symlink",RuntimeKind.TYRANO_LOOSE,37,"0.2.57",1);symlink.finish(State.USER_QUIT);awaitWrites();
        ok(report(root,"symlink").equals(MISSING)&&Files.readString(external.toPath()).equals(secret),"Diagnostic path rejects symlinks without reading or replacing target");
        File corrupt=new File(dir,"corrupt.json");Files.writeString(corrupt.toPath(),"{bad json "+secret);
        ok(report(root,"corrupt").equals(MISSING),"Malformed report is never copied as raw content");
        System.out.println("TOTAL WEB DIAGNOSTICS PASS: "+passed);
    }
}
