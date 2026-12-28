package yuri.vnsvault.shared;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
public final class RenpySessionReportTest {
 static int n; static void ok(boolean yes,String name){if(!yes)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
 static void write(File f,String text,long at)throws Exception{Files.write(f.toPath(),text.getBytes(StandardCharsets.UTF_8));f.setLastModified(at);}
 public static void main(String[] args)throws Exception{
  File files=Files.createTempDirectory("renpy-report").toFile(),root=new File(files,"external-game");root.mkdirs();new File(root,"game").mkdirs();
  String id=UUID.randomUUID().toString(),other=UUID.randomUUID().toString(),proc="yuri.vnsvault.renpy:game_engine";long now=System.currentTimeMillis()-10000L;
  ok(RenpySessionReport.snapshot(files,id).empty(),"No session yields missing log");
  File trace=new File(root,"traceback.txt");write(trace,"old error should not be copied",now-5000);
  String token=RenpySessionReport.begin(files,id,root,"7.7.1","0.2.57",37,123,proc,now);
  RenpySessionReport.checkpoint(files,id,token,"SDL activity starting",now+100);
  RenpySessionReport.checkpoint(files,id,token,"Entering SDL native main",now+200);
  RenpySessionReport.Snapshot snap=RenpySessionReport.snapshot(files,id);
  String missing=RenpySessionReport.format(snap,null,true);
  ok(missing.contains("7.7.1")&&missing.contains("PID 123")&&missing.contains("Entering SDL native main")&&missing.contains("không thể kết luận crash")&&!missing.contains("old error"),"Durable startup record, missing exit is unknown, stale traceback excluded");
  ok(RenpySessionReport.snapshot(files,other).empty(),"Game IDs remain isolated");
  RenpySessionReport.Exit wrong=new RenpySessionReport.Exit(123,proc,now+4000,"NATIVE_CRASH",11,0,"yuri-renpy:"+other);
  ok(!RenpySessionReport.format(snap,wrong,true).contains("NATIVE_CRASH"),"Reused PID with different process session summary rejected");
  RenpySessionReport.Exit wrongProc=new RenpySessionReport.Exit(123,proc+"_legacy",now+4000,"NATIVE_CRASH",11,0,null);
  ok(!RenpySessionReport.format(snap,wrongProc,true).contains("NATIVE_CRASH"),"Wrong process name rejected");
  RenpySessionReport.Exit old=new RenpySessionReport.Exit(123,proc,now-1000,"NATIVE_CRASH",11,0,null);
  ok(!RenpySessionReport.format(snap,old,true).contains("NATIVE_CRASH"),"Earlier process exit rejected");
  write(trace,"Traceback: custom failure",now+2000);
  RenpySessionReport.Exit crash=new RenpySessionReport.Exit(123,proc,now+4000,"NATIVE_CRASH",11,1024,snap.processSummary());
  String report=RenpySessionReport.format(snap,crash,true);
  ok(report.contains("NATIVE_CRASH")&&report.contains("status=11")&&report.contains("Traceback: custom failure")&&!report.contains(root.getAbsolutePath()),"Exact matching crash and newly written script traceback shown, no injected private path");
  write(trace,"subsequent game error",now+8000);
  ok(!RenpySessionReport.format(snap,crash,true).contains("subsequent game error"),"Trace from later session outside time bounds excluded");
  String next=RenpySessionReport.begin(files,id,root,"7.7.1","0.2.57",37,124,proc,now+9000);
  RenpySessionReport.checkpoint(files,id,token,"stale session marker",now+9100);
  RenpySessionReport.mark(files,id,next,"requested",now+9200,null);
  RenpySessionReport.mark(files,id,next,"returned",now+9300,0);
  RenpySessionReport.mark(files,id,next,"closed",now+9400,null);
  RenpySessionReport.Snapshot current=RenpySessionReport.snapshot(files,id);
  String clean=RenpySessionReport.format(current,new RenpySessionReport.Exit(124,proc,now+9500,"EXIT_SELF",0,200,current.processSummary()),true);
  ok(clean.contains("Người dùng yêu cầu thoát")&&clean.contains("engine trả về bình thường")&&!clean.contains("stale session marker")&&!clean.contains("subsequent game error"),"New session discards stale checkpoint and normal requested exit not called crash");
  File outside=new File(files,"outside.log");write(outside,"private outside game",now+9500);
  File errors=new File(root,"errors.txt");Files.createSymbolicLink(errors.toPath(),outside.toPath());
  ok(!RenpySessionReport.format(current,null,false).contains("private outside game"),"Refuses symlink to outside game");
  ok(!RenpySessionReport.validId("../other")&&!RenpySessionReport.validId("bad")&&RenpySessionReport.validId(id),"Only valid UUID accepted");
  System.out.println("TOTAL RENPY DIAGNOSTICS PASS: "+n);
 }
}
