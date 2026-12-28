package org.easyrpg.player.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import androidx.documentfile.provider.DocumentFile;
import org.easyrpg.player.settings.SettingsManager;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Trusted Yuri launcher; caller must hold the signature permission in the manifest. */
public final class YuriLaunchActivity extends Activity {
    static final Uri BROKER=Uri.parse("content://yuri.vnsvault.easyrpg.bridge");
    private static final int REQUEST_TREE=1201;
    private String id,doc,from,to,token,language,fontExt;
    private boolean live,wrap;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try{
            Intent i=getIntent();id=UUID.fromString(i.getStringExtra("GAME_ID")).toString();
            doc=i.getStringExtra("DOCUMENT_ID");from=i.getStringExtra("SOURCE_LANG");to=i.getStringExtra("TARGET_LANG");
            token=UUID.fromString(i.getStringExtra("SESSION_TOKEN")).toString();language=i.getStringExtra("LANGUAGE_ID");
            live=i.getBooleanExtra("LIVE",false);wrap=i.getBooleanExtra("WORD_WRAP",false);fontExt=i.getStringExtra("FONT_EXT");if(!"otf".equals(fontExt))fontExt="ttf";
            if(!validDoc(doc)||from==null||to==null||language==null||!language.matches("[A-Za-z0-9-]{0,64}"))throw new IllegalArgumentException("Cấu hình game không hợp lệ");
            String saved=getSharedPreferences("yuri_trees",MODE_PRIVATE).getString(id,null);
            Uri uri=saved==null?null:Uri.parse(saved);
            if(uri!=null&&validTree(uri))prepare(uri);
            else if(state==null)choose();
        }catch(Exception e){error("Không mở được EasyRPG: "+e.getMessage());}
    }
    static boolean validDoc(String s){
        if(s==null||!s.matches("(?:primary|[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}):[^\\\\]+"))return false;
        String path=s.substring(s.indexOf(':')+1);
        for(String part:path.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))return false;
        return true;
    }
    boolean validTree(Uri u){
        try {
            return "content".equals(u.getScheme())&&"com.android.externalstorage.documents".equals(u.getAuthority())&&DocumentsContract.isTreeUri(u)&&doc.equals(DocumentsContract.getTreeDocumentId(u))&&DocumentFile.fromTreeUri(this,u).canRead();
        }catch(Exception ex){return false;}
    }
    void choose(){
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if(android.os.Build.VERSION.SDK_INT>=26)picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",doc));
        startActivityForResult(picker,REQUEST_TREE);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=REQUEST_TREE)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){finish();return;}
        Uri uri=data.getData();
        if(!validTree(uri)){new AlertDialog.Builder(this).setTitle("Chọn đúng thư mục game").setMessage(doc).setPositiveButton("Chọn lại",(d,w)->choose()).setNegativeButton("Hủy",(d,w)->finish()).show();return;}
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getSharedPreferences("yuri_trees",MODE_PRIVATE).edit().putString(id,uri.toString()).apply();prepare(uri);
        }catch(Exception e){error("Không cấp được quyền đọc trò chơi: "+e.getMessage());}
    }
    void prepare(Uri tree){
        new Thread(()->{
            try{
                final Uri project=DocumentsContract.buildDocumentUriUsingTree(tree,doc);
                DocumentFile folder=DocumentFile.fromTreeUri(this,tree);
                boolean db=false,lmt=false;
                for(DocumentFile child:folder.listFiles()){
                    if(!child.isFile())continue;
                    String name=child.getName();
                    if("RPG_RT.ldb".equalsIgnoreCase(name))db=true;
                    if("RPG_RT.lmt".equalsIgnoreCase(name))lmt=true;
                }
                if(!db||!lmt)throw new IOException("Thiếu RPG_RT.ldb hoặc RPG_RT.lmt");
                File base=new File(getFilesDir(),"games/"+id);if(!base.mkdirs()&&!base.isDirectory())throw new IOException("Không tạo được thư mục runtime");
                File saves=new File(base,"Save");if(!saves.mkdirs()&&!saves.isDirectory())throw new IOException("Không tạo được thư mục lưu");
                // Initial save import is non-destructive. Save slots remain game-ID private.
                if(!new File(base,"saves-imported").isFile()){
                    extract("saves",saves,false);new File(base,"saves-imported").createNewFile();
                }
                ArrayList<String> args=new ArrayList<>(Arrays.asList("--project-path",project.toString(),"--save-path",saves.getAbsolutePath(),"--config-path",base.getAbsolutePath(),"--log-file",new File(base,"player.log").getAbsolutePath()));
                if(!language.isEmpty()){
                    File languages=new File(base,"translations/"+token+"/Language");
                    if(!languages.mkdirs()&&!languages.isDirectory())throw new IOException("Không tạo được thư mục bản dịch");
                    extract("po",languages.getParentFile(),true);
                    File font=new File(languages,language+"/Font");if(font.mkdirs()||font.isDirectory()){
                        try(InputStream in=getContentResolver().openInputStream(uri("font"))){
                            if(in!=null){File first=new File(font,"Font."+fontExt),second=new File(font,"Font2."+fontExt);copy(in,first,20*1024*1024);try(InputStream again=new FileInputStream(first)){copy(again,second,20*1024*1024);}}
                        }catch(FileNotFoundException ignored){}
                    }
                    args.add("--language-path");args.add(languages.getAbsolutePath());
                    args.add("--language");args.add(language);
                }
                if(!language.isEmpty()||live)YuriLiveBridge.start(this,id,from,to,token,live,wrap);else YuriLiveBridge.stop();
                runOnUiThread(()->{
                    if(isFinishing()){YuriLiveBridge.stop();return;}
                    SettingsManager.init(getApplicationContext());
                    Intent player=new Intent(this,EasyRpgPlayerActivity.class);
                    player.putExtra(EasyRpgPlayerActivity.TAG_COMMAND_LINE,args.toArray(new String[0]));
                    player.putExtra(EasyRpgPlayerActivity.TAG_SAVE_PATH,saves.getAbsolutePath());
                    player.putExtra(EasyRpgPlayerActivity.TAG_LOG_FILE,new File(base,"player.log").getAbsolutePath());
                    player.putExtra(EasyRpgPlayerActivity.TAG_STANDALONE,true);
                    player.putExtra("YURI_GAME_ID",id);player.putExtra("YURI_TOKEN",token);
                    boolean marked=false;try{YuriSaveProvider.begin(this,id,token);marked=true;startActivity(player);finish();}catch(Exception e){if(marked)YuriSaveProvider.end(id);YuriLiveBridge.stop();error("Không mở được EasyRPG: "+e.getMessage());}
                });
            }catch(Exception e){runOnUiThread(()->error("Không mở được EasyRPG: "+e.getMessage()));}
        },"yuri-native-prepare").start();
    }
    Uri uri(String kind){return BROKER.buildUpon().appendPath(kind).appendPath(id).appendPath(token).appendPath(from).appendPath(to).build();}
    void extract(String kind,File base,boolean po)throws IOException{
        try(InputStream in=getContentResolver().openInputStream(uri(kind))){
            if(in==null)return;
            try(ZipInputStream zip=new ZipInputStream(in)){
                long total=0;int count=0;ZipEntry entry;
                while((entry=zip.getNextEntry())!=null){
                    String name=entry.getName();
                    if(++count>5000)throw new IOException("Quá nhiều tệp");
                    boolean safe=po?name.matches("Language/"+java.util.regex.Pattern.quote(language)+"/(?:Meta\\.ini|RPG_RT\\.ldb(?:\\.common|\\.battle)?\\.po|RPG_RT\\.lmt\\.po|Map[0-9]+\\.po)") : name.matches("(?i)Save[0-9]{1,4}\\.lsd");
                    if(entry.isDirectory()||!safe)throw new IOException("Tệp chia sẻ không hợp lệ");
                    File dest=new File(base,name);
                    if(!dest.getCanonicalPath().startsWith(base.getCanonicalPath()+File.separator))throw new IOException("Đường dẫn không hợp lệ");
                    if(!dest.exists()){File parent=dest.getParentFile();if(!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Không tạo được thư mục");total+=copy(zip,dest,32*1024*1024);}
                    if(total>64L*1024*1024)throw new IOException("Gói dữ liệu quá lớn");
                    zip.closeEntry();
                }
            }
        }catch(FileNotFoundException e){if(po)throw e;}
    }
    static long copy(InputStream in,File dest,long max)throws IOException{
        File tmp=File.createTempFile(".yuri-", ".tmp",dest.getParentFile());long total=0;
        try{
            try(FileOutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){total+=n;if(total>max)throw new IOException("Tệp quá lớn");out.write(b,0,n);}}
            if(!tmp.renameTo(dest))throw new IOException("Không lưu được tệp");return total;
        }finally{tmp.delete();}
    }
    void error(String message){if(!isFinishing())new AlertDialog.Builder(this).setTitle("Yuri EasyRPG").setMessage(message).setPositiveButton("Đóng",(d,w)->finish()).setCancelable(false).show();}
}
