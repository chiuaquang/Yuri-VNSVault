package yuri.vnsvault.godot;
import android.content.Context;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import yuri.vnsvault.shared.GodotSaveArchive;
/** One worker per game. Close-write/move events are coalesced; occasional
 * bounded scan catches a directory created before its observer was attached.
 * Private source stays authoritative, no destructive synchronization. */
final class GodotNearbyWatcher {
 private static final long MAX_FILE=128L*1024*1024;
 private final Context c;private final String id,token;private final File user,packs;
 private final ScheduledThreadPoolExecutor worker=new ScheduledThreadPoolExecutor(1,r->new Thread(()->{try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);}catch(RuntimeException ignored){}r.run();},"godot-save-mirror"));
 private final Map<String,FileObserver> observers=new ConcurrentHashMap<>();private final Map<String,String> sent=new HashMap<>(),seen=new HashMap<>();
 private final Set<String> dirty=Collections.synchronizedSet(new HashSet<>());private final Object gate=new Object();
 private volatile boolean active=true,closed=false;private ScheduledFuture<?> queued;
 GodotNearbyWatcher(Context c,String id,String token,File user,File packs){this.c=c.getApplicationContext();this.id=id;this.token=token;this.user=user;this.packs=packs;worker.setRemoveOnCancelPolicy(true);}
 void start(){request(300);worker.scheduleWithFixedDelay(()->{if(active&&!closed)scan();},5,5,TimeUnit.SECONDS);}
 void active(boolean on){active=on;request(100);}
 private void request(long delay){synchronized(gate){if(closed)return;if(queued!=null&&!queued.isDone())return;queued=worker.schedule(()->{synchronized(gate){queued=null;}scan();},delay,TimeUnit.MILLISECONDS);}}
 private void watch(File root,File dir,String scope,String rel,int depth)throws IOException{
  if(depth>4||observers.size()>=64||!dir.isDirectory()||Files.isSymbolicLink(dir.toPath())||(!rel.isEmpty()&&!GodotSaveArchive.mirrorDirectory(rel)))return;
  if(!dir.getCanonicalPath().equals(dir.getAbsolutePath()))return;
  String key=scope+":"+rel;if(!observers.containsKey(key)){
   FileObserver f=new FileObserver(dir.getAbsolutePath(),FileObserver.CLOSE_WRITE|FileObserver.MOVED_TO|FileObserver.CREATE|FileObserver.MOVE_SELF|FileObserver.DELETE_SELF){@Override public void onEvent(int event,String path){
    if(path!=null&&(event&(FileObserver.CLOSE_WRITE|FileObserver.MOVED_TO))!=0){String p=rel.isEmpty()?path:rel+"/"+path;if(GodotSaveArchive.savePath(p)&&dirty.size()<256)dirty.add(scope+":"+p);}
    if((event&(FileObserver.MOVE_SELF|FileObserver.DELETE_SELF))!=0){FileObserver old=observers.remove(key);if(old!=null)old.stopWatching();}
    request(300);
   }};observers.put(key,f);f.startWatching();
  }
  File[] children=dir.listFiles();if(children==null||children.length>20000)return;for(File f:children)if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath())){String next=rel.isEmpty()?f.getName():rel+"/"+f.getName();if("USERDATA".equals(scope)||GodotSaveArchive.mirrorDirectory(next))watch(root,f,scope,next,depth+1);}
 }
 private void scan(){if(closed)return;try{watch(user,user,"USERDATA","",0);watch(packs,packs,"PACK_ADJACENT","",0);sendRows(user,"USERDATA",false);sendRows(packs,"PACK_ADJACENT",true);}catch(IOException|RuntimeException ignored){}}
 private void sendRows(File root,String scope,boolean adjacent)throws IOException{
  if(!root.isDirectory())return;for(String rel:GodotSaveArchive.mirrorRows(root,adjacent)){
   if(closed||Thread.currentThread().isInterrupted())return;File f=GodotSaveArchive.mirrorFile(root,rel);long size=f.length(),modified=f.lastModified();String key=scope+":"+rel,stamp=size+":"+modified;
   boolean force=dirty.remove(key);String prior=seen.put(key,stamp);if(!force&&stamp.equals(sent.get(key)))continue;if(!force&&active&&!stamp.equals(prior))continue;if(size>MAX_FILE){sent.put(key,stamp);continue;}
   File tmp=File.createTempFile("godot-mirror-", ".save",c.getCacheDir());try{
    long total=0;try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS);FileOutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted()||n>size-total)throw new IOException("SAVE_CHANGED");out.write(b,0,n);total+=n;}out.getFD().sync();}
    if(total!=size||f.length()!=size||f.lastModified()!=modified)continue;
    try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(tmp,ParcelFileDescriptor.MODE_READ_ONLY)){
     Bundle args=new Bundle();args.putString("id",id);args.putString("scope",scope);args.putString("relative",rel);args.putLong("length",size);args.putParcelable("file",fd);
     Bundle result=c.getContentResolver().call(Uri.parse("content://yuri.vnsvault.godot.nearby"),"write",token,args);
     if(result!=null&&(result.getBoolean("ok")||"MIRROR_CONFLICT".equals(result.getString("error"))||"MIRROR_LIMIT".equals(result.getString("error"))))sent.put(key,stamp);
    }
   }catch(IOException|RuntimeException ignored){}finally{tmp.delete();}
  }
 }
 /** Orderly exit gives closed saves a brief chance to finish mirroring. A
  * killed process's private data is reconciled on next launch, not discarded. */
 void finish(){active=false;Future<?> finalScan;try{finalScan=worker.submit(this::scan);finalScan.get(1800,TimeUnit.MILLISECONDS);}catch(Exception ignored){}finally{closed=true;worker.shutdownNow();for(FileObserver o:observers.values())try{o.stopWatching();}catch(RuntimeException ignored){}observers.clear();}}
}
