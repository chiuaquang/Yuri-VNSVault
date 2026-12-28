package org.easyrpg.player.player;
import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.os.*;import android.database.Cursor;
import java.io.*;import java.util.*;import java.security.MessageDigest;

/** Read-only, signature-scoped snapshots of standard native EasyRPG saves. */
public final class YuriSaveProvider extends ContentProvider {
    private static final String PERMISSION="yuri.vnsvault.permission.EASYRPG_BRIDGE", MAIN="yuri.vnsvault.vn";
    private static String activeGame="";
    static synchronized void begin(Context c,String id,String token){
        if(!activeGame.isEmpty())throw new IllegalStateException("Game đang chạy");
        if(!c.getSharedPreferences("yuri_save_sessions",0).edit().putString(id,token).commit())throw new IllegalStateException("Lỗi lưu phiên game");
        activeGame=id;
    }
    static synchronized void end(String id){if(id.equals(activeGame))activeGame="";}
    private File checked(String id,String token)throws IOException {
        Context c=getContext();c.enforceCallingPermission(PERMISSION,"Yuri only");
        if(!MAIN.equals(getCallingPackage())||c.getPackageManager().checkSignatures(c.getPackageName(),MAIN)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("Yuri signature required");
        UUID.fromString(id);UUID.fromString(token);
        if(!token.equals(c.getSharedPreferences("yuri_save_sessions",0).getString(id,"")))throw new SecurityException("Session expired");
        if(id.equals(activeGame))throw new IOException("Game still active");
        return new File(c.getFilesDir(),"games/"+id+"/Save");
    }
    static boolean slot(String n){return n!=null&&n.matches("(?i)Save[0-9]{1,4}\\.lsd");}
    static boolean lcf(File f)throws IOException{
        if(f.length()<13||f.length()>32*1024*1024||java.nio.file.Files.isSymbolicLink(f.toPath()))return false;
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[12];int off=0,r;while(off<b.length&&(r=in.read(b,off,b.length-off))>0)off+=r;
            return off==12&&b[0]==11&&"LcfSaveData".equals(new String(b,1,11,java.nio.charset.StandardCharsets.US_ASCII));}
    }
    @Override public boolean onCreate(){return true;}
    @Override public Bundle call(String method,String id,Bundle args){
        if("status".equals(method)){
            Context c=getContext();c.enforceCallingPermission(PERMISSION,"Yuri only");
            if(!MAIN.equals(getCallingPackage())||c.getPackageManager().checkSignatures(c.getPackageName(),MAIN)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("Yuri signature required");
            Bundle state=new Bundle();synchronized(YuriSaveProvider.class){state.putBoolean("active",!activeGame.isEmpty());}return state;
        }
        if(!"list".equals(method))return super.call(method,id,args);Bundle out=new Bundle();
        synchronized(YuriSaveProvider.class){
            try{
                if(args==null)throw new IOException("Missing session");String token=args.getString("token","");
                File dir=checked(id,token);ArrayList<String> names=new ArrayList<>();ArrayList<Long> times=new ArrayList<>();
                File[] files=dir.listFiles();long total=0;
                if(files!=null)for(File f:files){if(names.size()>=100)break;if(slot(f.getName())&&f.isFile()&&lcf(f)){total+=f.length();if(total>64L*1024*1024)throw new IOException("Saves too large");names.add(f.getName());times.add(f.lastModified());}}
                long[] stamps=new long[times.size()];for(int i=0;i<stamps.length;i++)stamps[i]=times.get(i);
                out.putStringArrayList("names",names);out.putLongArray("stamps",stamps);out.putBoolean("ok",true);
            }catch(SecurityException denied){throw denied;}catch(Exception e){out.putString("error",e.getMessage());}
        }return out;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException {
        List<String> p=uri.getPathSegments();if(!"r".equals(mode)||p.size()!=3||!slot(p.get(2)))throw new FileNotFoundException();
        synchronized(YuriSaveProvider.class){
            try{
                File dir=checked(p.get(0),p.get(1)),src=new File(dir,p.get(2));if(!src.isFile()||!lcf(src)||!src.getCanonicalPath().startsWith(dir.getCanonicalPath()+File.separator))throw new FileNotFoundException();
                long len=src.length(),stamp=src.lastModified();
                File tmp=File.createTempFile("easy-save-", ".lsd",getContext().getCacheDir());
                try{
                    long count=0;try(InputStream in=new FileInputStream(src);OutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){count+=n;if(count>32*1024*1024)throw new IOException("Save too big");out.write(b,0,n);}}
                    if(count!=len||len!=src.length()||stamp!=src.lastModified()||!lcf(tmp))throw new IOException("Save changed");
                    // The open descriptor remains valid after unlink. No persistent duplicate cache.
                    return ParcelFileDescriptor.open(tmp,ParcelFileDescriptor.MODE_READ_ONLY);
                }finally{tmp.delete();}
            }catch(SecurityException denied){throw denied;}catch(Exception e){throw new FileNotFoundException("Save unavailable");}
        }
    }
    @Override public String getType(Uri u){return "application/octet-stream";}
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
