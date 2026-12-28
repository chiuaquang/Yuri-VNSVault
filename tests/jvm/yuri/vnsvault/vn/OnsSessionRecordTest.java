package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class OnsSessionRecordTest {
 static int pass;
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);System.out.println("PASS "+label);pass++;}
 static final String PROCESS="yuri.vnsvault.vn:ons";
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("ons-report").toFile();String a=UUID.randomUUID().toString(),b=UUID.randomUUID().toString();
  check(!OnsSessionRecord.load(root,a,false).valid(),"Missing report is not fabricated");
  String token=OnsSessionRecord.begin(root,a,"0.2.58",37,1234,10001,PROCESS,1000,null);
  OnsSessionRecord.checkpoint(root,a,token,"native-entry",1100);
  OnsSessionRecord.checkpoint(root,a,token,"private /storage/file text",1110);
  OnsSessionRecord.error(root,a,token,"native","Unable to open font /storage/emulated/secret/MyGame.ttf APIKEY dialogue",1200);
  OnsSessionRecord.Session s=OnsSessionRecord.load(root,a,false);
  String output=OnsSessionRecord.format(s,null,true);
  check(output.contains("font")&&output.contains("Bắt đầu native")&&!output.contains("private")&&!output.contains("APIKEY")&&!output.contains("/storage")&&!output.contains("MyGame"),"Known error category and fixed checkpoints only; secrets excluded");
  check(output.contains("không thể kết luận crash"),"Unknown process outcome explicitly unknown");
  OnsSessionRecord.Exit exact=new OnsSessionRecord.Exit(1234,10001,PROCESS,1300,5,11,120);
  OnsSessionRecord.Exit wrongPid=new OnsSessionRecord.Exit(1235,10001,PROCESS,1300,5,11,120);
  OnsSessionRecord.Exit wrongUid=new OnsSessionRecord.Exit(1234,10002,PROCESS,1300,5,11,120);
  OnsSessionRecord.Exit wrongEngine=new OnsSessionRecord.Exit(1234,10001,"yuri.vnsvault.vn:rgss",1300,5,11,120);
  OnsSessionRecord.Exit early=new OnsSessionRecord.Exit(1234,10001,PROCESS,999,5,11,120);
  check(OnsSessionRecord.format(s,exact,true).contains("NATIVE_CRASH")&&exact.matches(s,1500),"Exact PID, UID, process, session time native crash");
  for(OnsSessionRecord.Exit wrong:new OnsSessionRecord.Exit[]{wrongPid,wrongUid,wrongEngine,early})check(!OnsSessionRecord.format(s,wrong,true).contains("NATIVE_CRASH"),"Reject mismatched exit: "+wrong.pid+" "+wrong.uid+" "+wrong.process+" "+wrong.at);
  String next=OnsSessionRecord.begin(root,b,"0.2.58",37,1234,10001,PROCESS,2000,(old,upper)->exact);
  s=OnsSessionRecord.load(root,a,false);
  check(s.boundary()==2000&&!OnsSessionRecord.isActive(root,s)&&OnsSessionRecord.format(s,null,true).contains("NATIVE_CRASH"),"Prior crash frozen before next game in same engine process");
  check(!new OnsSessionRecord.Exit(1234,10001,PROCESS,2100,5,11,9).matches(s,0),"Later exit in recycled process does not attach to previous game");
  OnsSessionRecord.checkpoint(root,a,token,"ready",2200);
  check(!OnsSessionRecord.format(OnsSessionRecord.load(root,a,false),null,true).contains("Runtime báo sẵn sàng"),"Stale session event rejected after new launch");
  OnsSessionRecord.checkpoint(root,b,next,"ready",2050);OnsSessionRecord.mark(root,b,next,"requested",2200);OnsSessionRecord.mark(root,b,next,"finished",2300);OnsSessionRecord.mark(root,b,next,"closed",2400);
  String normal=OnsSessionRecord.format(OnsSessionRecord.load(root,b,false),new OnsSessionRecord.Exit(1234,10001,PROCESS,2500,5,11,0),true);
  check(normal.contains("Thoát theo yêu cầu")&&normal.contains("mã thoát không có")&&!normal.contains("NATIVE_CRASH"),"Requested normal engine notification never fabricates status=0 or later crash");
  String finalToken=OnsSessionRecord.begin(root,b,"0.2.58",29,1300,10001,PROCESS,3000,null);
  check(OnsSessionRecord.load(root,b,true).same(b,next)&&OnsSessionRecord.load(root,b,false).same(b,finalToken),"New game session preserves previous snapshot");
  OnsSessionRecord.mark(root,b,next,"requested",3050);
  check(!OnsSessionRecord.format(OnsSessionRecord.load(root,b,false),null,false).contains("Người dùng yêu cầu thoát"),"Stale same-game callback isolated by token");
  OnsSessionRecord.mark(root,b,finalToken,"cancelled",3100);OnsSessionRecord.mark(root,b,finalToken,"closed",3200);
  check(OnsSessionRecord.format(OnsSessionRecord.load(root,b,false),null,false).contains("hủy khởi chạy"),"Cancelled startup distinguished from crash");
  check(!OnsSessionRecord.validId("../hidden")&&!OnsSessionRecord.validId(""),"Reject paths and invalid game IDs");
  System.out.println("ONS diagnostics: "+pass+" checks passed");
 }
}
