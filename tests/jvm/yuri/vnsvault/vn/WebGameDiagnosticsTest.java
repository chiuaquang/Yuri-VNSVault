package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static yuri.vnsvault.vn.WebGameDiagnostics.*;

public final class WebGameDiagnosticsTest {
    static int passed;
    static void ok(boolean value,String label){if(!value)throw new AssertionError(label);passed++;System.out.println("PASS "+label);}
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("web-report").toFile(),dir=new File(root,"web-game-diagnostics");
        ok(!hasReport(root,"tyrano-fixture")&&report(root,"tyrano-fixture").equals(MISSING)&&!dir.exists(),"Web diagnostics missing report is explicit and read-only");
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
