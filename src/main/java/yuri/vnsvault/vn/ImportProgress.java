package yuri.vnsvault.vn;
import java.io.InterruptedIOException;
import java.util.Locale;

/** Cooperative cancel + throttled copy progress, scoped to one import worker. */
final class ImportProgress {
    interface Listener { void changed(String message); }
    static final ThreadLocal<ImportProgress> CURRENT = new ThreadLocal<>();
    volatile boolean cancelled;
    long bytes, files, lastNotify, expected=-1, started=System.nanoTime();
    boolean finished;
    String stage="Đang nhận diện game", current="";
    final Listener listener;
    ImportProgress(Listener listener){this.listener=listener;}
    static void check() throws InterruptedIOException { ImportProgress p=CURRENT.get(); if(p!=null&&p.cancelled)throw new InterruptedIOException("Đã hủy nhập game"); }
    static void file(String name)throws InterruptedIOException{check();ImportProgress p=CURRENT.get();if(p!=null){p.files++;p.current=name;p.publish(false);}}
    static void bytes(long n)throws InterruptedIOException{check();ImportProgress p=CURRENT.get();if(p!=null){p.bytes+=n;p.publish(false);}}
    static void expect(long total){ImportProgress p=CURRENT.get();if(p!=null){p.expected=total>0?total:-1;p.finished=false;p.publish(true);}}
    /** Complete only a verified, successfully decoded byte-counted phase. Unknown stays unknown. */
    static void finish(){ImportProgress p=CURRENT.get();if(p!=null){p.finished=p.expected>0&&p.bytes==p.expected;p.publish(true);}}
    int percent(){if(expected<=0)return -1;if(finished)return 100;return (int)Math.min(99,Math.max(0,Math.floor(100d*bytes/expected)));}
    void phase(String s){stage=s;current="";bytes=0;files=0;expected=-1;finished=false;started=System.nanoTime();publish(true);}
    private static String unit(long bytes){double mb=bytes/1048576.0;return mb>=1024?String.format(Locale.US,"%.2f GB",mb/1024):String.format(Locale.US,"%.1f MB",mb);}
    void publish(boolean force){
        long now=System.currentTimeMillis();if(!force&&now-lastNotify<350)return;lastNotify=now;
        int percent=percent();double seconds=Math.max(.1,(System.nanoTime()-started)/1e9);
        StringBuilder progress=new StringBuilder();
        if(files>0)progress.append(files).append(" tệp · ");
        if(bytes>0||files>0||expected>0){
            progress.append(unit(bytes));
            if(expected>0)progress.append(" / ").append(unit(expected)).append(" · ").append(percent).append('%');
            else progress.append(" · Chưa rõ tổng dung lượng");
        }
        if(bytes>0)progress.append(" · ").append(String.format(Locale.US,"%.1f MB/s",(bytes/1048576.0)/seconds));
        listener.changed(stage+"\n"+progress+(current.isEmpty()?"":"\n"+current));
    }
}
