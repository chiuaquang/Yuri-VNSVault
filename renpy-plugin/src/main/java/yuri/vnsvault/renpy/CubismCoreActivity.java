package yuri.vnsvault.renpy;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import yuri.vnsvault.shared.CubismCoreFile;

/** No included proprietary binary. User obtains the SDK directly and selects it. */
public final class CubismCoreActivity extends Activity {
 private static final int PICK=8127;
 private static final String DOWNLOAD="https://www.live2d.com/en/sdk/download/native/";
 private TextView status;private Button importButton,scanButton;private boolean busy,autoChecked,returningFromDownload;
 @Override public void onCreate(Bundle b){
  super.onCreate(b);ScrollView scroll=new ScrollView(this);LinearLayout box=new LinearLayout(this);box.setOrientation(1);int p=(int)(20*getResources().getDisplayMetrics().density);box.setPadding(p,p,p,p);scroll.addView(box);setContentView(scroll);
  TextView title=new TextView(this);title.setTextSize(24);title.setText("Live2D Cubism Core");box.addView(title);
  TextView instructions=new TextView(this);instructions.setTextSize(15);instructions.setText("Một lần nhập dùng chung các runtime Ren’Py tương thích.\n\nBản cũ (Ren’Py 7.4–8.5.0 có Live2D): Cubism 4 SDK for Native R6_2 hoặc bản có API cũ.\nBản mới (Ren’Py 8.5.3): Cubism 5.3 trở lên.\n\nYuri không cung cấp thư viện bản quyền. Tự tải SDK Native từ Live2D, đọc và chấp nhận điều khoản trực tiếp trên trang chính thức rồi lưu ZIP nguyên gốc ở thư mục Download. Yuri tự tìm và hỏi xác nhận một lần; nếu không tìm thấy, chọn ZIP thủ công. Chỉ dùng Core Android ARM64, không dùng thư viện Windows/Linux hay file trong game. Game không dùng Live2D không cần Core.\n\nPhát hành ứng dụng có khả năng mở rộng có thể cần thỏa thuận riêng với Live2D.");box.addView(instructions);
  status=new TextView(this);status.setTextSize(16);box.addView(status);refresh();
  Button download=new Button(this);download.setText("Mở trang SDK Live2D chính thức");box.addView(download);download.setOnClickListener(v->{returningFromDownload=true;open(DOWNLOAD);});
  Button license=new Button(this);license.setText("Điều khoản / giấy phép phát hành");box.addView(license);license.setOnClickListener(v->open("https://www.live2d.com/en/sdk/license/expandable/"));
  scanButton=new Button(this);scanButton.setText("Tìm SDK đã tải trong Download");box.addView(scanButton);scanButton.setOnClickListener(v->scan(false));
  importButton=new Button(this);importButton.setText("Nhập ZIP SDK Native đã tải");box.addView(importButton);
  importButton.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Chỉ chọn SDK chính thức").setMessage("Thư viện native có thể chạy mã trong tiến trình plugin. Chỉ nhập ZIP SDK Native do anh tự tải từ trang Live2D sau khi đọc điều khoản. Không nhập SDK từ nguồn lạ. Yuri chỉ kiểm tra định dạng và API; không thể chứng nhận nguồn gốc của ZIP.").setNegativeButton("Hủy",null).setPositiveButton("Chọn ZIP",(d,w)->pick()).show());
  Button back=new Button(this);back.setText("Quay lại");box.addView(back);back.setOnClickListener(v->finish());
 }
 @Override protected void onResume(){super.onResume();if(returningFromDownload){returningFromDownload=false;autoChecked=true;scan(true);}else if(!autoChecked){autoChecked=true;if(CubismCoreStore.installed(this,CubismCoreFile.LEGACY)==null&&CubismCoreStore.installed(this,CubismCoreFile.MODERN)==null)scan(true);}}
 private void scan(boolean automatic){if(busy)return;busy=true;scanButton.setEnabled(false);importButton.setEnabled(false);CubismDiscoveryDialog.scan(this,automatic,this::refresh,()->{busy=false;scanButton.setEnabled(true);importButton.setEnabled(true);});}
 private void open(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){Toast.makeText(this,url,Toast.LENGTH_LONG).show();}}
 private void pick(){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
  try{startActivityForResult(i,PICK);}catch(Exception e){Toast.makeText(this,"Không mở được trình chọn tệp",Toast.LENGTH_LONG).show();}
 }
 private String description(String slot){CubismCoreFile.Info i=CubismCoreStore.installed(this,slot);return i==null?"Chưa nhập":"Đã nhập · "+(i.length/1024)+" KB · SHA-256 "+i.sha256.substring(0,12)+(i.page16?" · 16 KB":" · 4 KB");}
 private void refresh(){status.setText("\nCore API cũ: "+description(CubismCoreFile.LEGACY)+"\nCore API mới: "+description(CubismCoreFile.MODERN)+"\n");}
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(request!=PICK||result!=RESULT_OK||data==null||data.getData()==null||busy)return;
  busy=true;importButton.setEnabled(false);scanButton.setEnabled(false);status.setText("Đang kiểm tra SDK… Chỉ lấy Core ARM64; không chạy mã trong SDK.");
  Uri chosen=data.getData();new Thread(()->{
   String message;boolean ok;
   try{CubismCoreFile.Info i=CubismCoreStore.importSdk(getApplicationContext(),chosen);message="Đã nhập "+(i.legacy&&i.modern?"Core hỗ trợ cả hai nhóm":i.legacy?"Core API cũ":"Core API mới")+". Thoát rồi mở lại game để áp dụng.";ok=true;}
   catch(Exception e){message=e.getMessage()==null?"Không nhập được Core":e.getMessage();ok=false;}
   final String text=message;final boolean success=ok;
   runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;importButton.setEnabled(true);scanButton.setEnabled(true);refresh();new AlertDialog.Builder(this).setTitle(success?"Đã nhập Live2D":"Không thể nhập Live2D").setMessage(text).setPositiveButton("Đóng",null).show();});
  },"live2d-sdk-import").start();
 }
}
