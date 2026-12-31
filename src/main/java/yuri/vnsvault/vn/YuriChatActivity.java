package yuri.vnsvault.vn;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import org.json.*;

/** Runtime-independent entry point; only the signed companion may call across apps.
 * Resolve the requested game by the locally stored ID, never trust a passed file path.
 */
public final class YuriChatActivity extends Activity {
 private static final int FILE=311;
 private YuriChatDialog chat,pending;
 @Override public void onCreate(Bundle state){
  super.onCreate(state);
  String id=getIntent().getStringExtra("YURI_CHAT_GAME_ID");Game game=null;
  if(id!=null&&id.matches("[A-Za-z0-9_-]{1,100}"))try{JSONArray records=new JSONArray(getSharedPreferences("library",0).getString("games","[]"));for(int i=0;i<records.length();i++){Game g=new Game(records.getJSONObject(i));if(id.equals(g.id)){game=g;break;}}}catch(Exception ignored){}
  if(game==null){Toast.makeText(this,"Không tìm thấy game trong thư viện Yuri.",Toast.LENGTH_SHORT).show();finish();return;}
  chat=YuriChatDialog.show(this,game,null,d->{pending=d;Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);pick.addCategory(Intent.CATEGORY_OPENABLE);pick.setType("*/*");pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(pick,FILE);});chat.closeWith(this::finish);
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==FILE){YuriChatDialog d=pending;pending=null;if(d!=null&&result==RESULT_OK&&data!=null&&data.getData()!=null)d.load(data.getData());}}
}
