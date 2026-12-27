package yuri.vnsvault.vn;
import java.io.InterruptedIOException;
import java.util.Locale;

/** Cooperative cancel + throttled copy progress, scoped to one import worker. */
final class ImportProgress {
    interface Listener { void changed(String message); }
    static final ThreadLocal<ImportProgress> CURRENT = new ThreadLocal<>();
    volatile boolean cancelled;
    long bytes, files, lastNotify, expected=-1, started=System.nanoTime();
    String stage="Đang nhận diện game", current="";
    final Listener listener;
    ImportProgress(Listener listener){this.listener=listener;}
    static void check() throws InterruptedIOException { ImportProgress p=CURRENT.get(); if(p!=null&&p.cancelled)throw new InterruptedIOException("Đã hủy nhập game"); }
    static void file(String name)throws InterruptedIOException{check();ImportProgress p=CURRENT.get();if(p!=null){p.files++;p.current=name;p.publish(false);}}
    static void bytes(long n)throws InterruptedIOException{check();ImportProgress p=CURRENT.get();if(p!=null){p.bytes+=n;p.publish(false);}}
    static void expect(long total){ImportProgress p=CURRENT.get();if(p!=null){p.expected=total;p.publish(true);}}
    void phase(String s){stage=s;current="";bytes=0;files=0;expected=-1;started=System.nanoTime();publish(true);}
    void publish(boolean force){long now=System.currentTimeMillis();if(!force&&now-lastNotify<350)return;lastNotify=now;double mb=bytes/1048576.0;String unit=mb>=1024?String.format(Locale.US,"%.2f GB",mb/1024):String.format(Locale.US,"%.1f MB",mb);double seconds=Math.max(.1,(System.nanoTime()-started)/1e9);String rate=bytes>0?" · "+String.format(Locale.US,"%.1f MB/s",mb/seconds):"";String percent=expected>0?" · "+Math.min(100,Math.round(100.0*bytes/expected))+"%":"";listener.changed(stage+"\n"+(files>0?files+" tệp · "+unit:bytes>0?unit:" ")+percent+rate+(current.isEmpty()?"":"\n"+current));}
}
