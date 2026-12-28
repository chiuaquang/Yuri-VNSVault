package yuri.vnsvault.vn;

import android.app.ApplicationExitInfo;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;

public final class EasyRpgDiagnosticsTest {
 static int checks;
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
 static String uuid(){return UUID.randomUUID().toString();}
 static JSONObject session(File dir,String id,String slot)throws Exception{return new JSONObject(Files.readString(new File(dir,id+"."+slot+".json").toPath()));}
 static EasyRpgDiagnostics.Exit exit(int pid,int uid,String process,long time,int reason,int status,String token){return new EasyRpgDiagnostics.Exit(pid,uid,process,time,reason,status,123,token);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("easy-diagnostics").toFile(),dir=new File(root,"easy-diagnostics");
  String a=uuid(),b=uuid(),s1=uuid(),s2=uuid(),s3=uuid();String process="yuri.vnsvault.vn:easy";int uid=10001;
  EasyRpgDiagnostics.begin(dir,"../invalid",s1,1000,"0.2.57",37,"SM-A176B");
  check(!dir.exists(),"Reject invalid game identity");
  EasyRpgDiagnostics.begin(dir,a,s1,1000,"0.2.57",37,"SM-A176B");
  check(EasyRpgDiagnostics.record(dir,a,s1,"project-checked",0,0,1001)&&EasyRpgDiagnostics.record(dir,a,s1,"stage-ready",0,0,1002),"Main launch checkpoints persist before runtime starts");
  JSONObject initial=session(dir,a,"latest");
  check(initial.optInt("pid")==0&&EasyRpgDiagnostics.describe(initial,null).contains("Chưa xác nhận kết thúc"),"Missing runtime PID does not invent a crash");
  check(!EasyRpgDiagnostics.record(dir,a,uuid(),"launcher-created",0,321,1003)&&!EasyRpgDiagnostics.record(dir,a,s1,"native-enter",0,321,1003),"Reject stale token and premature native event");
  check(EasyRpgDiagnostics.record(dir,a,s1,"launcher-created",1,321,1004)&&EasyRpgDiagnostics.record(dir,a,s1,"libraries-ready",0,321,1005)&&EasyRpgDiagnostics.record(dir,a,s1,"native-enter",0,321,1006),"Authentic launcher binds PID and summary token; checkpoints recorded");
  check(!EasyRpgDiagnostics.record(dir,a,s1,"native-return",0,322,1007)&&!EasyRpgDiagnostics.record(dir,a,s1,"https://secret.example/key",0,321,1007),"Unrelated PID and arbitrary text prohibited");
  JSONObject before=session(dir,a,"latest");
  EasyRpgDiagnostics.Exit real=exit(321,uid,process,1020,ApplicationExitInfo.REASON_CRASH_NATIVE,11,s1);
  List<EasyRpgDiagnostics.Exit> records=Arrays.asList(
    exit(321,uid,process,1010,ApplicationExitInfo.REASON_CRASH_NATIVE,11,s2),
    exit(321,uid,process,1008,ApplicationExitInfo.REASON_CRASH_NATIVE,11,null),
    exit(321,uid+1,process,1012,ApplicationExitInfo.REASON_CRASH_NATIVE,11,s1),
    exit(321,uid,"yuri.vnsvault.vn:rgss",1013,ApplicationExitInfo.REASON_CRASH_NATIVE,11,s1),
    exit(320,uid,process,1014,ApplicationExitInfo.REASON_CRASH_NATIVE,11,s1),
    exit(321,uid,process,999,ApplicationExitInfo.REASON_CRASH_NATIVE,11,s1),real);
  check(EasyRpgDiagnostics.matchExit(before,records,uid,process)==real,"Android crash matches exact session token, UID, process, PID and time; unrelated records rejected");
  String crash=EasyRpgDiagnostics.describe(before,real);
  check(crash.contains("NATIVE_CRASH")&&crash.contains("status=11")&&crash.contains("session khớp")&&!crash.contains(s1)&&!crash.contains("secret.example"),"Crash report includes fixed technical details only");
  check(!EasyRpgDiagnostics.describe(before,null).contains("NATIVE_CRASH")&&EasyRpgDiagnostics.describe(before,null).contains("không đủ dữ liệu kết luận crash"),"Process lost without matching history stays unknown");
  check(EasyRpgDiagnostics.record(dir,a,s1,"user-quit",0,321,1021)&&EasyRpgDiagnostics.record(dir,a,s1,"native-return",0,321,1022)&&EasyRpgDiagnostics.record(dir,a,s1,"activity-destroyed",0,321,1023),"Explicit quit, actual engine return and Activity close recorded separately");
  JSONObject closed=session(dir,a,"latest");String normal=EasyRpgDiagnostics.describe(closed,null);
  check(normal.contains("Người dùng yêu cầu thoát")&&normal.contains("status=0")&&normal.contains("thoát theo yêu cầu"),"Normal quit distinguishable from crash");
  check(EasyRpgDiagnostics.matchExit(closed,List.of(exit(321,uid,process,5024,ApplicationExitInfo.REASON_CRASH,1,s1)),uid,process)==null,"Later resident process failure not attributed to already closed game");
  EasyRpgDiagnostics.begin(dir,b,s2,1100,"0.2.57",37,"SM-A176B");
  check(EasyRpgDiagnostics.record(dir,b,s2,"launcher-created",0,321,1101),"Next game may reuse resident PID safely");
  JSONObject delimited=session(dir,a,"latest"),other=session(dir,b,"latest");
  check(delimited.optLong("ceiling")==1101&&!EasyRpgDiagnostics.record(dir,a,s1,"activity-destroyed",0,321,1102),"Next game closes previous session interval and rejects late callbacks");
  check(EasyRpgDiagnostics.matchExit(delimited,List.of(exit(321,uid,process,1101,ApplicationExitInfo.REASON_CRASH,1,s1)),uid,process)==null,"Previous session cannot claim new game exit");
  EasyRpgDiagnostics.Exit fallback=exit(321,uid,process,1110,ApplicationExitInfo.REASON_EXIT_SELF,1,null);
  check(EasyRpgDiagnostics.matchExit(other,List.of(fallback),uid,process)==fallback,"Older/unavailable summary falls back to bounded PID/UID/process/time");
  check(EasyRpgDiagnostics.describe(other,fallback).contains("mã khác 0")&&EasyRpgDiagnostics.describe(other,fallback).contains("PID/thời gian khớp"),"Nonzero process self-exit not mislabeled as successful quit");
  EasyRpgDiagnostics.begin(dir,b,s3,1200,"token/path",37,"/private/path");
  check(session(dir,b,"previous").optString("token").equals(s2)&&session(dir,b,"latest").optString("token").equals(s3),"Same-game latest and previous rotate independently");
  check(EasyRpgDiagnostics.record(dir,b,s3,"prepare-error",0,0,1201),"Preparation failure saved even before native PID");
  String fail=EasyRpgDiagnostics.describe(session(dir,b,"latest"),null);
  check(fail.contains("Không chuẩn bị được runtime")&&!fail.contains("token/path")&&!fail.contains("private/path"),"Startup failure and metadata redaction");
  File outside=new File(root,"outside");outside.mkdirs();File symlink=new File(root,"link");Files.createSymbolicLink(symlink.toPath(),outside.toPath());
  EasyRpgDiagnostics.begin(symlink,uuid(),uuid(),1300,"0.2.57",37,"A17");
  check(outside.list().length==0,"Reject symlink diagnostics directory");
  System.out.println("EasyRpgDiagnosticsTest: "+checks+" checks passed");
 }
}
