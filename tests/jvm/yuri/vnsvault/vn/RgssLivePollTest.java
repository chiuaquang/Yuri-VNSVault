package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;

/** Polling benchmarks use a real 16k-row dictionary-shaped capture and
 * simulated rapid dialogue churn. No Android/provider/network required. */
public final class RgssLivePollTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PASS "+name);}
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("rgss-live-poll").toFile(),f=new File(dir,"current.json");
  try{
   RgssLivePoll.Captures captures=new RgssLivePoll.Captures();
   AtomicInteger reads=new AtomicInteger();
   RgssLivePoll.Reader reader=(file,max)->{reads.incrementAndGet();JSONArray json=new JSONArray(Files.readString(file.toPath()));ArrayList<String> out=new ArrayList<>();for(int i=0;i<Math.min(max,json.length());i++)out.add(json.getString(i));return out;};
   JSONArray large=new JSONArray();for(int i=0;i<16430;i++)large.put("Visible dialogue candidate "+i);
   Files.writeString(f.toPath(),large.toString());
   long start=System.nanoTime();for(int i=0;i<20;i++)captures.read(f,5000,100+i*30,reader);
   double elapsed=(System.nanoTime()-start)/1e6;
   check(reads.get()==1,"20 rapid polls parse large capture only once ("+Math.round(elapsed)+" ms)");
   check(captures.read(f,5000,1000,reader).size()==5000&&reads.get()==2,"Bounded periodic reread detects same-size rewrite");
   Files.writeString(f.toPath(),"[\"Next actual on-screen sentence\"]");
   check(captures.read(f,5000,1001,reader).equals(List.of("Next actual on-screen sentence"))&&reads.get()==3,"New dialogue is read on file change immediately");
   check(captures.read(f,32,1002,reader).size()==1&&reads.get()==4,"Capture limits have separate cache entries");
   captures.forget(dir);captures.read(f,32,1003,reader);check(reads.get()==5,"Session detach clears capture hints");
   Files.delete(f.toPath());check(captures.read(f,32,1004,reader).isEmpty(),"Removed capture never returns stale lines");
   JSONArray active=new JSONArray();Set<String> current=new HashSet<>(List.of("now1","now2","now3","now4","now5"));
   for(int i=1;i<=4;i++)check(RgssLivePoll.addCandidate(active,"now"+i,current,"mlkit"),"ML Kit visible row "+i+" prioritized");
   check(!RgssLivePoll.addCandidate(active,"now5",current,"mlkit")&&!RgssLivePoll.addCandidate(active,"guess",current,"mlkit"),"Bounded visible batch never mixes speculation");
   JSONArray guess=new JSONArray();check(RgssLivePoll.addCandidate(guess,"guess1",current,"mlkit")&&!RgssLivePoll.addCandidate(guess,"guess2",current,"mlkit"),"Only one speculative ML Kit row before next live poll");
   JSONArray online=new JSONArray();check(RgssLivePoll.addCandidate(online,"guess",current,"ai")&&!RgssLivePoll.addCandidate(online,"guess2",current,"ai"),"Online speculative call also bounded");
   check(RgssLivePoll.idleDelay(false,false)==250&&RgssLivePoll.idleDelay(true,false)==100&&RgssLivePoll.idleDelay(true,true)==0,"Idle polling slowed; work gets immediate next tick");
   check(RgssLivePoll.checkpointInterval(true)==3000&&RgssLivePoll.checkpointInterval(false)==1000,"RGSS background checkpoint rate reduced only for RGSS");
  }finally{Files.deleteIfExists(f.toPath());Files.deleteIfExists(dir.toPath());}
 }
}
