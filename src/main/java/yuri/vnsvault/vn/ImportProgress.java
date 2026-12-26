package yuri.vnsvault.vn;
import java.io.InterruptedIOException;
import java.util.Locale;

/** Cooperative cancel + throttled copy progress, scoped to one import worker. */
final class ImportProgress {
    interface Listener { void changed(String message); }
    static final ThreadLocal<ImportProgress> CURRENT = new ThreadLocal<>();
    volatile boolean cancelled;
    long bytes, files, lastNotify;
    String stage="Đang nhận diện game", current="";
    final Listener listener;
    ImportProgress(Listener listener){this.listener=listener;}
    static void check() throws InterruptedIOException { ImportProgress p=CURRENT.get(); if(p!=null&&p.cancelled)throw new InterruptedIOException("Đã hủy nhập game"); }
    static void file(String name)throws InterruptedIOException{check();ImportProgress p=CURRENT.get();if(p!=null){p.files++;p.current=name;p.publish(false);}}
    static void bytes(long n)throws InterruptedIOException{check();ImportProgress p=CURRENT.get();if(p!=null){p.bytes+=n;p.publish(false);}}
    void phase(String s){stage=s;current="";bytes=0;files=0;publish(true);}
    void publish(boolean force){long now=System.currentTimeMillis();if(!force&&now-lastNotify<350)return;lastNotify=now;double mb=bytes/1048576.0;String unit=mb>=1024?String.format(Locale.US,"%.2f GB",mb/1024):String.format(Locale.US,"%.1f MB",mb);listener.changed(stage+"\n"+(files>0?files+" tệp · "+unit:" ")+(current.isEmpty()?"":"\n"+current));}
}
