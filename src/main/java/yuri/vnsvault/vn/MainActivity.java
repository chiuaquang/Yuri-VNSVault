package yuri.vnsvault.vn;
import android.app.*;import android.os.*;import android.content.*;import android.content.res.ColorStateList;import android.database.Cursor;import android.graphics.*;import android.graphics.drawable.*;import android.net.Uri;import android.provider.DocumentsContract;import android.view.*;import android.widget.*;import android.text.*;import java.io.*;import java.util.*;import org.json.*;
public class MainActivity extends Activity {
 int BG,CARD,SOFT,TXT,MUTED,ACC,ROSE; YuriUi ui; String category="Tất cả"; boolean onlyPlayable=false; String detailId=null;ArrayList<Game> games=new ArrayList<>();LinearLayout page,body,nav;ScrollView scroll;String tab="Thư viện",query="",filter="Tất cả",sort="Gần đây";boolean grid=true,privacy=false,busy=false,returningFromGame=false,introShowing=false,introFirst=false;String detailTab="Tổng quan",runtimeFilter="Tất cả";int currentGalleryColumns=2;Game chosen;String onsRunningId;long onsStarted;File volume; final int FOLDER=11,ZIP=12,COVER=13,BACKUP=14,RESTORE=15,DICTIONARY=16,RELOCATE=17,RTP=18,DIRECT_SETTINGS=19,FOLDER_COPY=20,PREVIEW=21,IMPORT_SETTINGS=22,IMPORT_LEGACY=23,FONT_IMPORT=24,RELOCATE_EXE=25,GODOT_SAVE_RESTORE=26; final String[] engines={"RPG Maker MV","RPG Maker MZ","RPG Maker XP","RPG Maker VX","RPG Maker VX Ace","RPG Maker 2000/2003","Ren'Py","Ren'Py Web","TyranoScript","NScripter",Game.WOLF,Game.GODOT3,Game.GODOT,Game.GODOT47,"HTML5"};
 @Override public void onCreate(Bundle b){MlKitBridge.initialize(this);YuriUi.apply(this);super.onCreate(b);receiveUpdateNotification(getIntent());receiveImportNotification(getIntent());theme();getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);load();ModelSettings.retireYuriFree(this,games);String vp=getPreferences(0).getString("volume",getFilesDir().getPath());volume=new File(vp);grid=getPreferences(0).getBoolean("grid",true);privacy=getPreferences(0).getBoolean("privacy",false);sort=getPreferences(0).getString("sort","Gần đây");if(!getPreferences(0).getBoolean("intro-seen",false)){showIntroduction(true);}else{render();initialStoragePermission(b==null);}}
 @Override public void onResume(){super.onResume();missingGamesForeground=true;prepareGameStorage();migrateRtpStorage();if(page!=null&&returningFromGame){returningFromGame=false;load();if(onsRunningId!=null){for(Game g:games)if(g.id.equals(onsRunningId)){g.minutes+=Math.max(1,(System.currentTimeMillis()-onsStarted)/60000);if(g.engine.equals("Ren'Py"))new Thread(()->{try{RenpyNative.mergeCached(this,g);if("vi".equals(AssistConfig.target(this,g)))RenpyLocalization.exportSaved(this,g);}catch(Exception ignored){}},"yuri-native-translation-merge").start();else if(g.engine.equals("RPG Maker 2000/2003")&&EasyRpgNative.installed(this))new Thread(()->{try{EasyRpgNative.mergeSaves(this,g);}catch(Exception ignored){}},"yuri-easy-save-merge").start();else if(Game.rgss(g.engine))new Thread(()->{try{AssistConfig.restoreVisible(this,g);AssistConfig.scheduleRgss(this,g,WorkshopCache.readDictionary(AssistConfig.dictionaryFile(this,g)));}catch(Exception ignored){}},"yuri-rgss-export-after-play").start();}onsRunningId=null;save();}if(detailId!=null){Game g=find(detailId);if(g!=null)detail(g);else render();}else render();}releaseNotice().onResume();startImportUi();consumeEasySettings();checkMissingLibraryGames();}
 @Override protected void onPause(){missingGamesForeground=false;pauseImportUi();if(releaseNotice!=null)releaseNotice.onPause();super.onPause();}
 private UpdateNotice releaseNotice;
 private boolean tappedUpdateNotification;
 private void receiveUpdateNotification(Intent intent){if(intent!=null&&UpdateNotificationJob.OPEN_ACTION.equals(intent.getAction())){tappedUpdateNotification=true;intent.setAction(null);}}
 boolean consumeUpdateNotification(){boolean tapped=tappedUpdateNotification;tappedUpdateNotification=false;return tapped;}
 @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveUpdateNotification(intent);receiveImportNotification(intent);if(importUiActive)refreshImportUi();if(hasWindowFocus()&&page!=null)releaseNotice().onFocus();consumeEasySettings();}
 void consumeEasySettings(){Intent i=getIntent();if(i==null||page==null||!i.hasExtra("YURI_EASY_SETTINGS"))return;String id=i.getStringExtra("YURI_EASY_SETTINGS");i.removeExtra("YURI_EASY_SETTINGS");Game g=find(id);if(g!=null&&g.engine.equals("RPG Maker 2000/2003")){detail(g);easyAssistMenu(g);}}
 UpdateNotice releaseNotice(){if(releaseNotice==null)releaseNotice=new UpdateNotice(this);return releaseNotice;}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&page!=null)releaseNotice().onFocus();}
 int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);} GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;} GradientDrawable gradient(int a,int b){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(22));return d;}
 TextView text(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);t.setIncludeFontPadding(false);return t;}
 TextView button(String s,Runnable r,boolean accent){return ui.button(s,null,r,accent);}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;} LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void add(LinearLayout p,View v,int top){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(top);p.addView(v,lp);} void weight(LinearLayout p,View v,int gap){LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.leftMargin=dp(gap);p.addView(v,l);} void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void load(){games.clear();try{JSONArray a=new JSONArray(getSharedPreferences("library",0).getString("games","[]"));for(int i=0;i<a.length();i++)games.add(new Game(a.getJSONObject(i)));}catch(Exception ignored){}}
 void save(){try{JSONArray a=new JSONArray();for(Game g:games)a.put(g.json());getSharedPreferences("library",0).edit().putString("games",a.toString()).apply();}catch(Exception e){toast("Không lưu được thư viện");}}
 void theme(){ ui=new YuriUi(this);BG=ui.bg;CARD=ui.card;SOFT=ui.fill;TXT=ui.text;MUTED=ui.muted;ACC=ui.accent;ROSE=ui.red;ui.bars(this); }
 Game find(String id){for(Game g:games)if(g.id.equals(id))return g;return null;}
 void saveView(){getPreferences(0).edit().putBoolean("grid",grid).putBoolean("privacy",privacy).putString("sort",sort).apply();}
 LinearLayout toolbar(String title,boolean back){LinearLayout header=row();header.setPadding(dp(16),dp(9),dp(16),dp(9));if(back){ImageButton b=ui.iconButton("back","Quay lại",()->{detailId=null;render();},false);header.addView(b);View gap=new View(this);header.addView(gap,new LinearLayout.LayoutParams(dp(10),1));}else{ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.yuri_brand);logo.setBackground(ui.shape(CARD,9,true));logo.setClipToOutline(true);header.addView(logo,new LinearLayout.LayoutParams(dp(31),dp(31)));View gap=new View(this);header.addView(gap,new LinearLayout.LayoutParams(dp(9),1));}TextView brand=ui.label(title,back?17:19,TXT,true);brand.setSingleLine(true);brand.setEllipsize(android.text.TextUtils.TruncateAt.END);header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));return header;}
 String versionName(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){return "không rõ";}}
 void space(LinearLayout r,int w){View v=new View(this);r.addView(v,new LinearLayout.LayoutParams(dp(w),1));}
 void initialStoragePermission(boolean prompt){
  if(importAccess()){prepareGameStorage();migrateRtpStorage();repairMissingCovers();}
  else if(prompt)new Handler(Looper.getMainLooper()).post(()->{if(!isFinishing()&&!introShowing&&!importAccess())requestImportAccess("permission",null,null);});
 }
 void showIntroduction(boolean first){
  introShowing=true;introFirst=first;theme();detailId=null;page=col();page.setTag("intro");page.setBackgroundColor(BG);
  LinearLayout header=row();header.setPadding(dp(20),dp(10),dp(20),dp(10));
  if(!first){header.addView(ui.iconButton("back","Quay lại",()->finishIntroduction(),false));space(header,8);}
  TextView mark=ui.label(first?"CHÀO MỪNG":"GIỚI THIỆU ỨNG DỤNG",12,MUTED,true);header.addView(mark,new LinearLayout.LayoutParams(0,-2,1));if(first){TextView skip=ui.label("Bỏ qua",13,MUTED,true);skip.setPadding(dp(12),dp(10),dp(4),dp(10));skip.setOnClickListener(v->finishIntroduction());header.addView(skip);}page.addView(header);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);LinearLayout content=col();content.setPadding(dp(20),dp(8),dp(20),dp(14));sc.addView(content);
  LinearLayout hero=col();hero.setPadding(dp(22),dp(25),dp(22),dp(25));hero.setGravity(Gravity.CENTER_HORIZONTAL);
  GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TL_BR,ui.dark?new int[]{0xff38244d,0xff221a31}:new int[]{0xfff4eaff,0xffffedf5});gradient.setCornerRadius(dp(22));hero.setBackground(gradient);
  ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.yuri_brand);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setBackground(ui.shape(0xffffffff,19,false));logo.setPadding(dp(12),dp(12),dp(12),dp(12));hero.addView(logo,new LinearLayout.LayoutParams(dp(86),dp(86)));
  int ink=ui.dark?0xfff4e8ff:0xff3e235a,sub=ui.dark?0xffcfbee1:0xff785c8f;TextView name=ui.label("Yuri VNSVault",29,ink,true);name.setGravity(Gravity.CENTER);ui.add(hero,name,15);
  TextView subtitle=ui.label("Một thư viện · Nhiều thế giới",17,ink,true);subtitle.setGravity(Gravity.CENTER);ui.add(hero,subtitle,6);TextView desc=ui.label("Chơi visual novel và RPG, quản lý game yêu thích, Việt hóa lời thoại ngay trên Android.",14,sub,false);desc.setGravity(Gravity.CENTER);desc.setLineSpacing(dp(4),1);ui.add(hero,desc,9);ui.add(hero,ui.badge("Android ARM64 · v"+versionName(),sub),15);ui.add(content,hero,0);
  ui.add(content,ui.label("Khám phá Yuri",20,TXT,true),22);
  introFeature(content,"game","Chơi đa engine","RPG Maker MV/MZ, XP/VX/VX Ace, 2000/2003, Ren’Py, TyranoScript, NScripter và WOLF RPG (Beta).");
  introFeature(content,"translate","Dịch khi chơi","ML Kit dịch ngoại tuyến sau khi tải model, bản dịch và dữ liệu game lưu cục bộ.");
  introFeature(content,"folder","Thư viện riêng của anh","Nhập thư mục hoặc ZIP/7z/RAR/APK/ASAR vào Download/Yuri VNSVault; nhận diện engine và ảnh bìa.");
  introFeature(content,"save","Giữ dữ liệu trò chơi","Liên kết nhanh không sao chép game; hỗ trợ quản lý save và từ điển.");
  ui.add(page,sc,0);LinearLayout.LayoutParams scp=(LinearLayout.LayoutParams)sc.getLayoutParams();scp.height=0;scp.weight=1;sc.setLayoutParams(scp);
  LinearLayout bottom=col();bottom.setPadding(dp(20),dp(9),dp(20),dp(13));bottom.setBackgroundColor(CARD);ui.add(bottom,ui.button(first?"Bắt đầu khám phá":"Quay lại thư viện",first?"chevron":"back",()->finishIntroduction(),true),0);
  TextView note=ui.label("Quyền bộ nhớ được dùng để nhập và đọc game anh chọn.",11,MUTED,false);note.setGravity(Gravity.CENTER);ui.add(bottom,note,8);page.addView(bottom);setContentView(page);
 }
 void introFeature(LinearLayout parent,String icon,String title,String text){
  LinearLayout card=ui.panel(),r=row();ImageView image=ui.icon(icon,ui.dark?0xffd9bbff:0xff7749a1,23);image.setPadding(dp(10),dp(10),dp(10),dp(10));image.setBackground(ui.shape(ui.dark?0xff3d2a50:0xfff2e6ff,11,false));r.addView(image,new LinearLayout.LayoutParams(dp(46),dp(46)));space(r,12);LinearLayout words=col();ui.add(words,ui.label(title,15,TXT,true),0);TextView d=ui.label(text,13,MUTED,false);d.setLineSpacing(dp(2),1);ui.add(words,d,5);r.addView(words,new LinearLayout.LayoutParams(0,-2,1));card.addView(r);ui.add(parent,card,9);
 }
 void finishIntroduction(){boolean first=introFirst;introShowing=false;introFirst=false;getPreferences(0).edit().putBoolean("intro-seen",true).apply();if(first)tab="Thư viện";render();if(first)initialStoragePermission(true);if(hasWindowFocus())releaseNotice().onFocus();}
 void render(){
  settingsSubpageOpen=false;importBanner=null;theme();detailId=null;page=col();if(tab.equals("Thư viện"))page.setTag("library");page.setBackgroundColor(BG);
  boolean wide=getResources().getConfiguration().screenWidthDp>=720;
  LinearLayout outer=wide?row():page;if(wide){outer.setGravity(Gravity.TOP);outer.setBackgroundColor(BG);ScrollView sideScroll=new ScrollView(this);sideScroll.setFillViewport(true);sideScroll.setVerticalScrollBarEnabled(false);sideScroll.addView(sidebar(null));outer.addView(sideScroll,new LinearLayout.LayoutParams(dp(220),-1));View divider=new View(this);divider.setBackgroundColor(ui.border);outer.addView(divider,new LinearLayout.LayoutParams(dp(1),-1));outer.addView(page,new LinearLayout.LayoutParams(0,-1,1));}
  String heading=wide?(tab.equals("Thư viện")?(category.equals("Tất cả")?"Tất cả tác phẩm":category):tab.equals("Engine")?"Quản lý engine":tab):"Yuri VNSVault";
  LinearLayout header=toolbar(heading,false);
  if(!wide){header.addView(ui.iconButton("menu","Mở thư viện và công cụ",()->showSidebar(),false),0);space(header,4);}
  if(tab.equals("Thư viện")){header.addView(ui.iconButton("sort","Sắp xếp và lọc",()->filterMenu(),false));space(header,6);header.addView(ui.iconButton("plus","Thêm game",()->addMenu(),true));}
  else if(tab.equals("Engine"))header.addView(ui.iconButton("refresh","Làm mới runtime",()->render(),false));
  page.addView(header);View line=new View(this);line.setBackgroundColor(ui.border);page.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
  scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
  body=col();body.setPadding(dp(wide?20:14),dp(12),dp(wide?20:14),dp(24));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  if(!wide){View divider=new View(this);divider.setBackgroundColor(ui.border);page.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));nav=row();nav.setBackgroundColor(CARD);nav.setPadding(dp(8),dp(5),dp(8),dp(5));String[] names={"Thư viện","Việt hóa","Engine","Cài đặt"};String[] icons={"grid","translate","chip","gear"};for(int i=0;i<names.length;i++){final String n=names[i];boolean active=n.equals(tab);LinearLayout item=col();item.setGravity(Gravity.CENTER);item.setPadding(0,dp(6),0,dp(5));item.setBackground(ui.actionBg(active?SOFT:CARD,9,false));item.addView(ui.icon(icons[i],active?TXT:MUTED,21));TextView title=ui.label(n,11,active?TXT:MUTED,active);title.setGravity(Gravity.CENTER);ui.add(item,title,3);item.setOnClickListener(v->{tab=n;render();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=dp(i==0?0:3);nav.addView(item,lp);}page.addView(nav);}
  setContentView(outer);if(tab.equals("Engine"))runtimePage();else if(tab.equals("Cài đặt"))settings();else if(tab.equals("Việt hóa"))translationPage();else library();
 }
 int contentWidthDp(){int w=getResources().getConfiguration().screenWidthDp;return w>=720?w-241:w-28;}
 int columns(){int w=contentWidthDp();return Math.max(2,Math.min(5,w/160));}
 Set<String> categories(){Set<String> set=new LinkedHashSet<>();set.addAll(getPreferences(0).getStringSet("categories",new HashSet<>()));for(Game g:games)if(!g.category.trim().isEmpty())set.add(g.category);return set;}
 boolean inCategory(Game g,String cat){return cat.equals("Tất cả")||cat.equals("Yêu thích")&&g.favorite||cat.equals("Thiếu thông tin")&&g.source.isEmpty()||cat.equals(g.category);}
 void showSidebar(){Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setVerticalScrollBarEnabled(false);sc.addView(sidebar(()->dialog.dismiss()));dialog.setContentView(sc);dialog.show();Window w=dialog.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(CARD));w.setGravity(Gravity.START|Gravity.TOP);w.setLayout(dp(Math.min(304,getResources().getConfiguration().screenWidthDp-36)),-1);}}
 LinearLayout sidebar(Runnable close){LinearLayout side=col();side.setBackgroundColor(CARD);side.setPadding(dp(10),dp(14),dp(10),dp(10));LinearLayout brand=row();ImageView sideLogo=new ImageView(this);sideLogo.setImageResource(R.drawable.yuri_brand);sideLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);brand.addView(sideLogo,new LinearLayout.LayoutParams(dp(24),dp(24)));space(brand,9);brand.addView(ui.label("Yuri VNSVault",16,TXT,true),new LinearLayout.LayoutParams(0,-2,1));ui.add(side,brand,1);ui.divider(side);
  ui.add(side,ui.label("THƯ VIỆN",11,MUTED,true),8);
  sideItem(side,"grid","Tất cả tác phẩm",String.valueOf(games.size()),tab.equals("Thư viện")&&category.equals("Tất cả"),()->{tab="Thư viện";category="Tất cả";if(close!=null)close.run();render();});
  sideItem(side,"sparkle","Thiếu thông tin",String.valueOf(games.stream().filter(g->g.source.isEmpty()).count()),tab.equals("Thư viện")&&category.equals("Thiếu thông tin"),()->{tab="Thư viện";category="Thiếu thông tin";if(close!=null)close.run();render();});
  sideItem(side,"heart","Yêu thích",String.valueOf(games.stream().filter(g->g.favorite).count()),tab.equals("Thư viện")&&category.equals("Yêu thích"),()->{tab="Thư viện";category="Yêu thích";if(close!=null)close.run();render();});
  LinearLayout cat=row();cat.addView(ui.label("DANH MỤC",11,MUTED,true),new LinearLayout.LayoutParams(0,-2,1));ImageButton plus=ui.iconButton("plus","Thêm danh mục",()->{if(close!=null)close.run();newCategory();},false);cat.addView(plus,new LinearLayout.LayoutParams(dp(34),dp(34)));ui.add(side,cat,12);
  for(String c:categories())sideItem(side,"tag",c,String.valueOf(games.stream().filter(g->c.equals(g.category)).count()),tab.equals("Thư viện")&&category.equals(c),()->{tab="Thư viện";category=c;if(close!=null)close.run();render();});
  ui.add(side,ui.label("CÔNG CỤ",11,MUTED,true),16);
  sideItem(side,"chip","Quản lý engine","",tab.equals("Engine"),()->{tab="Engine";if(close!=null)close.run();render();});
  sideItem(side,"folder","Nhập hàng loạt…","",false,()->{if(close!=null)close.run();addMenu();});
  sideItem(side,"sparkle","Bổ sung metadata…","",false,()->{if(close!=null)close.run();bulkMetadata();});
  sideItem(side,"translate","Việt hóa","",tab.equals("Việt hóa"),()->{tab="Việt hóa";if(close!=null)close.run();render();});
  ui.divider(side);sideItem(side,"gear","Cài đặt","",tab.equals("Cài đặt"),()->{tab="Cài đặt";if(close!=null)close.run();render();});return side;
 }
 void sideItem(LinearLayout side,String icon,String name,String count,boolean active,Runnable action){LinearLayout r=row();r.setPadding(dp(10),dp(10),dp(8),dp(10));r.setBackground(ui.actionBg(active?SOFT:CARD,7,false));r.addView(ui.icon(icon,active?TXT:MUTED,19));space(r,9);TextView t=ui.label(name,13,active?TXT:MUTED,active);t.setMaxLines(1);t.setEllipsize(android.text.TextUtils.TruncateAt.END);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));if(!count.isEmpty())r.addView(ui.label(count,12,MUTED,false));r.setOnClickListener(v->action.run());ui.add(side,r,3);}
 void addMenu(){new AlertDialog.Builder(this).setTitle("Thêm trò chơi").setItems(new String[]{"Liên kết thư mục game (nhanh)","Sao chép thư mục game","Nhập tệp ZIP / 7z / RAR / APK / ASAR / EXE Godot","Quét thư mục Games","Tạo danh mục","Bổ sung metadata hàng loạt","Khôi phục game đã xóa"},(d,w)->{if(w==0)pick(FOLDER);if(w==1)pick(FOLDER_COPY);if(w==2)pick(ZIP);if(w==3)scanManaged();if(w==4)newCategory();if(w==5)bulkMetadata();if(w==6)showRemovedGames();}).show();}
 void filterMenu(){new AlertDialog.Builder(this).setTitle("Sắp xếp và lọc").setItems(new String[]{"Sắp xếp: "+sort,"Engine: "+filter,onlyPlayable?"Hiện tất cả engine":"Chỉ game có đường chạy",grid?"Chuyển sang danh sách":"Chuyển sang gallery",privacy?"Tắt che ảnh bìa":"Che ảnh bìa riêng tư"},(d,w)->{if(w==0)new AlertDialog.Builder(this).setItems(new String[]{"Gần đây","Tên A–Z","Chơi nhiều","Mới thêm"},(di,i)->{sort=new String[]{"Gần đây","Tên A–Z","Chơi nhiều","Mới thêm"}[i];saveView();render();}).show();if(w==1)new AlertDialog.Builder(this).setTitle("Lọc engine").setItems(concat("Tất cả",engines),(di,i)->{filter=concat("Tất cả",engines)[i];render();}).show();if(w==2){onlyPlayable=!onlyPlayable;render();}if(w==3){grid=!grid;saveView();render();}if(w==4){privacy=!privacy;saveView();render();}}).show();}
 void newCategory(){EditText e=new EditText(this);e.setHint("Tên danh mục");new AlertDialog.Builder(this).setTitle("Tạo danh mục").setView(e).setNegativeButton("Hủy",null).setPositiveButton("Tạo",(d,w)->{String val=e.getText().toString().trim();if(val.isEmpty()||val.equals("Tất cả")||val.equals("Yêu thích"))return;Set<String> cats=new LinkedHashSet<>(getPreferences(0).getStringSet("categories",new HashSet<>()));cats.add(val);getPreferences(0).edit().putStringSet("categories",cats).apply();category=val;render();}).show();}
 boolean migratedTranslationNames=false;
 void migrateTranslationNames(){
  if(migratedTranslationNames||!importAccess())return;
  migratedTranslationNames=true;
  ArrayList<Game> snapshot=new ArrayList<>();for(Game g:games)try{snapshot.add(new Game(g.json()));}catch(Exception ignored){}
  File base=Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
  Thread migration=new Thread(()->{for(Game game:snapshot)try{
   String from=AssistConfig.source(this,game),to=AssistConfig.target(this,game);
   if(AssistConfig.adjacentGame(game))AssistConfig.restoreForLaunch(getFilesDir(),game,from,to,base);
   else yuri.vnsvault.shared.TranslationStorage.migrateLegacy(base,game.title,game.id);
  }catch(Exception ignored){}},"yuri-translation-storage-migration");migration.setPriority(Thread.MIN_PRIORITY);migration.start();
 }
 File importRoot(){return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"Yuri VNSVault");}
 boolean importAccess(){return Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager():checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
 File ensureImportRoot() throws IOException {File root=importRoot();if(!importAccess())throw new IOException("Chưa cấp quyền ghi thư mục "+root);GameFolders.prepare(root);return root;}
 void prepareGameStorage(){if(importAccess())try{ensureImportRoot();migrateTranslationNames();}catch(IOException|SecurityException e){android.util.Log.w("YuriStorage","Không tạo được thư mục hoặc tệp ẩn",e);}}
 void requestImportAccess(String op,Uri uri,Game target){
  if(busy){toast("Đang xử lý tác vụ khác");return;}
  new AlertDialog.Builder(this).setTitle("Quyền truy cập thư mục game").setMessage("Yuri VNSVault cần quyền lưu và đọc tại "+importRoot()+". Tệp game gốc không bị thay đổi.").setNegativeButton("Hủy",null).setPositiveButton("Cấp quyền",(d,w)->{
   try{if(uri!=null)try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
    getPreferences(0).edit().putString("pending-import-mode",op).putString("pending-import-uri",uri==null?"":uri.toString()).putString("pending-import-id",target==null?"":target.id).apply();
    if(Build.VERSION.SDK_INT>=30){try{startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())),IMPORT_SETTINGS);}catch(Exception ex){startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),IMPORT_SETTINGS);}}
    else requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.WRITE_EXTERNAL_STORAGE},IMPORT_LEGACY);
   }catch(Exception ex){clearPendingImport();toast("Không mở được cài đặt quyền tệp");}
  }).show();
 }
 void clearPendingImport(){getPreferences(0).edit().remove("pending-import-mode").remove("pending-import-uri").remove("pending-import-id").apply();}
 void resumeImportPermission(){
  String op=getPreferences(0).getString("pending-import-mode",""),uri=getPreferences(0).getString("pending-import-uri",""),id=getPreferences(0).getString("pending-import-id","");clearPendingImport();
  if(!importAccess()){toast("Chưa có quyền lưu vào "+importRoot());return;}
  Game target=id.isEmpty()?null:find(id);if(!id.isEmpty()&&target==null){toast("Không tìm thấy game cần liên kết lại");return;}
  prepareGameStorage();if(op.equals("scan"))scanPublicGames();else if(op.equals("scan-managed"))scanKnownFolders(false);else if(op.equals("export")&&target!=null)exportRenpy(target);else if(op.equals("permission")){render();repairMissingCovers();}else if(op.equals("direct")&&!uri.isEmpty())selectFolder(Uri.parse(uri),target,true);else if(!uri.isEmpty()&&(op.equals("folder")||op.equals("archive")))copyImport(Uri.parse(uri),target,op.equals("folder"));
 }
 @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants){super.onRequestPermissionsResult(code,names,grants);if(code==IMPORT_LEGACY)resumeImportPermission();else if(code==UpdateNotificationJob.PERMISSION_REQUEST)releaseNotice().onNotificationPermissionResult();}
 void repairMissingCovers(){
  ArrayList<Game> snapshot=new ArrayList<>();for(Game g:games)if(g.cover.isEmpty()||!new File(g.cover).isFile())try{snapshot.add(new Game(g.json()));}catch(JSONException ignored){}
  if(snapshot.isEmpty())return;
  new Thread(()->{for(Game copy:snapshot){if(isFinishing()||isDestroyed())return;String original=copy.cover;if(Game.refreshCover(copy,new File(getFilesDir(),"covers")))runOnUiThread(()->{
    if(isFinishing()||isDestroyed())return;Game current=find(copy.id);if(current==null||!current.path.equals(copy.path)||!current.cover.equals(original))return;current.cover=copy.cover;save();
    // Do not disrupt batch import, settings, or a game being played.
    if(!busy&&!returningFromGame&&detailId==null&&tab.equals("Thư viện")&&page!=null&&page.getTag()!=null&&page.getTag().equals("library"))render();
   });}},"yuri-cover-repair").start();
 }
 void scanManaged(){
  String previous=getPreferences(0).getString("scan-root","");
  ArrayList<String> labels=new ArrayList<>();ArrayList<Runnable> actions=new ArrayList<>();
  labels.add("Quét Download/Yuri VNSVault và thư mục Games");actions.add(()->scanPublicGames());
  labels.add("Chọn thư mục chứa game (quét trực tiếp)");actions.add(()->pick(FOLDER));
  if(!previous.isEmpty()){labels.add("Quét lại thư mục đã chọn");actions.add(()->scanKnownFolders(true));}

  labels.add("Quét thư mục Games của ứng dụng (Download/Yuri VNSVault)");actions.add(()->scanKnownFolders(false));
  new AlertDialog.Builder(this).setTitle("Quét thư mục game").setItems(labels.toArray(new String[0]),(d,w)->actions.get(w).run()).show();
 }
 void scanKnownFolders(boolean previousOnly){
  ArrayList<File> roots=new ArrayList<>();
  if(previousOnly){String saved=getPreferences(0).getString("scan-root","");if(!saved.isEmpty())roots.add(new File(saved));}
  else{if(!importAccess()){requestImportAccess("scan-managed",null,null);return;}try{ensureImportRoot();}catch(IOException ex){toast(ex.getMessage());return;}roots=GameFolders.appRoots(importRoot(),getFilesDir(),volume,getExternalFilesDirs(null));File legacy=com.hatkid.mkxpz.AppPaths.legacyTraditional();if(legacy.isDirectory())roots.add(legacy);}
  scanRoots(roots,true);
 }
 void scanPublicGames(){
  if(!importAccess()){requestImportAccess("scan",null,null);return;}
  try{ensureImportRoot();}catch(IOException ex){toast(ex.getMessage());return;}
  ArrayList<File> volumes=new ArrayList<>();volumes.add(Environment.getExternalStorageDirectory());
  if(Build.VERSION.SDK_INT>=30){android.os.storage.StorageManager sm=getSystemService(android.os.storage.StorageManager.class);if(sm!=null)for(android.os.storage.StorageVolume v:sm.getStorageVolumes()){File dir=v.getDirectory();if(dir!=null)volumes.add(dir);}}
  scanRoots(GameFolders.publicRoots(importRoot(),volumes),true);
 }
 Map<String,String[]> existingCoverInfo(){Map<String,String[]> result=new HashMap<>();for(Game g:games)result.put(g.storageKey(),new String[]{g.id,g.cover});return result;}
 void inferImportCover(Game g,Map<String,String[]> existing){String[] old=existing.get(g.storageKey());if(old!=null){g.id=old[0];g.cover=old[1];}Game.inferMetadata(g);Game.refreshCover(g,new File(getFilesDir(),"covers"));}
 void scanRoots(ArrayList<File> roots,boolean linked){
  Map<String,String[]> existing=existingCoverInfo();ArrayList<Game> found=new ArrayList<>();
  importTask("Đang quét thư mục game",p->{
   p.phase("Đang nhận diện MV/MZ, XP/VX/VX Ace, Ren’Py, EasyRPG, TyranoScript, NScripter và WOLF RPG");
   int visited=GameFolders.scan(roots,found,p,importRoot());
   for(Game g:found){ImportProgress.check();inferImportCover(g,existing);}
   if(linked&&visited==0)throw new IOException("Không đọc được thư mục Games. Hãy kiểm tra quyền, thẻ SD hoặc chọn thư mục chứa game.");
  },()->reviewImport(found));
 }
 static String canonicalKey(String path){try{return new File(path).getCanonicalPath();}catch(IOException|SecurityException e){return new File(path).getAbsolutePath();}}

 void reviewImport(ArrayList<Game> found){
  ArrayList<Game> fresh=new ArrayList<>();Set<String> paths=new HashSet<>();for(Game g:games)paths.add(g.storageKey());boolean updated=false;for(Game g:found)if(paths.add(g.storageKey()))fresh.add(g);else if(!g.cover.isEmpty()){for(Game current:games)if(current.storageKey().equals(g.storageKey())&&(current.cover.isEmpty()||!new File(current.cover).isFile())){current.cover=g.cover;updated=true;break;}}if(updated){save();render();}
  if(fresh.isEmpty()){new AlertDialog.Builder(this).setTitle(found.isEmpty()?"Không tìm thấy game":"Không có game mới").setMessage(found.isEmpty()?"Chọn thư mục chứa game hoặc app.asar. App nhận diện MV/MZ, XP/VX/VX Ace, RPG Maker 2000/2003, Ren’Py, TyranoScript, NScripter và WOLF RPG. Tệp ZIP/7z/RAR/APK cần nhập riêng.":found.size()+" game đã có trong thư viện.").setNegativeButton("Đóng",null).setPositiveButton("Chọn thư mục khác",(d,w)->pick(FOLDER)).show();return;}
  theme();detailId=null;page=col();page.setBackgroundColor(BG);LinearLayout bar=toolbar("Nhập game hàng loạt",true);bar.addView(ui.iconButton("folder","Chọn lại thư mục",()->pick(FOLDER),false));page.addView(bar);View divider=new View(this);divider.setBackgroundColor(ui.border);page.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
  LinearLayout actions=row();actions.setPadding(dp(14),dp(10),dp(14),dp(10));ArrayList<CheckBox> checks=new ArrayList<>();ArrayList<EditText> names=new ArrayList<>();TextView count=ui.label("0 / "+fresh.size()+" đã chọn",12,MUTED,true);
  Runnable update=()->{long n=checks.stream().filter(CheckBox::isChecked).count();count.setText(n+" / "+fresh.size()+" đã chọn");};
  ui.weight(actions,ui.button("Chọn tất cả",null,()->{for(CheckBox c:checks)c.setChecked(true);update.run();},false),0);
  ui.weight(actions,ui.button("Bỏ chọn",null,()->{for(CheckBox c:checks)c.setChecked(false);update.run();},false),6);page.addView(actions);count.setPadding(dp(15),0,0,dp(7));page.addView(count);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);LinearLayout content=col();content.setPadding(dp(14),dp(4),dp(14),dp(18));sc.addView(content);page.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
  for(Game g:fresh){LinearLayout card=ui.panel();LinearLayout first=row();CheckBox check=new CheckBox(this);check.setChecked(fresh.size()==1);checks.add(check);first.addView(check);LinearLayout fields=col();EditText edit=new EditText(this);edit.setText(g.title);edit.setTextColor(TXT);edit.setTextSize(14);edit.setSingleLine(true);edit.setPadding(dp(10),dp(9),dp(10),dp(9));edit.setBackground(ui.shape(CARD,7,true));fields.addView(edit,new LinearLayout.LayoutParams(-1,-2));names.add(edit);TextView path=ui.label(g.embeddedExe()?g.embeddedFile().getPath():g.path,11,MUTED,false);path.setMaxLines(2);path.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);ui.add(fields,path,6);first.addView(fields,new LinearLayout.LayoutParams(0,-2,1));card.addView(first);LinearLayout status=row();status.setPadding(dp(40),0,0,0);status.addView(ui.badge(Game.engineDisplay(g.engine),TXT));space(status,8);TextView t=ui.label((g.embeddedExe()?"EXE Godot • đọc trực tiếp":g.packedAsar()?"ASAR • đọc trực tiếp":g.linked?"Liên kết trực tiếp":"Đã nhập")+" · "+((godotGame(g)?GodotNative.installed(this,g):RuntimeManager.ready(this,g.engine))?"Sẵn sàng":"Cần runtime"),11,MUTED,false);status.addView(t,new LinearLayout.LayoutParams(0,-2,1));ui.add(card,status,9);ui.add(content,card,10);check.setOnCheckedChangeListener((v,on)->update.run());}
  update.run();LinearLayout footer=row();footer.setPadding(dp(14),dp(10),dp(14),dp(12));ui.weight(footer,ui.button("Hủy",null,()->render(),false),0);ui.weight(footer,ui.button("Thêm đã chọn","plus",()->{ArrayList<Game> selected=new ArrayList<>();for(int i=0;i<fresh.size();i++)if(checks.get(i).isChecked()){Game g=fresh.get(i);String val=names.get(i).getText().toString().trim();if(!val.isEmpty())g.title=val;selected.add(g);}addReviewedGames(selected);},true),8);page.addView(footer);setContentView(page);
 }
 void addReviewedGames(ArrayList<Game> selected){
  if(selected.isEmpty()){toast("Chọn ít nhất một trò chơi");return;}
  registerReviewedGames(selected);
 }
 void registerReviewedGames(List<Game> selected){
  int added=registerLibraryCandidates(selected,false);
  tab="Thư viện";category="Tất cả";filter="Tất cả";query="";render();
  if(added>0)toast("Đã thêm hoặc khôi phục "+added+" trò chơi");
 }
 private int registerLibraryCandidates(List<Game> rows,boolean background){
  try{
   ArrayList<Game> active=new ArrayList<>(games),removed=removedGames();int added=0;
   for(Game g:rows){
    if(background&&(!g.root().isDirectory()||new File(g.root(),BackgroundGameImport.MARKER).exists()))continue;
    LibraryRemoval.Change change;
    try{change=LibraryRemoval.register(active,removed,g);}catch(IOException conflict){toast(conflict.getMessage());continue;}
    if(change==null)continue;active=change.active;removed=change.removed;added++;
   }
   if(added>0)commitLibraryRemoval(new LibraryRemoval.Change(active,removed,null));return added;
  }catch(Exception e){toast("Không cập nhật được thư viện. Tệp game và dữ liệu vẫn được giữ.");return 0;}
 }
 void library(){importBanner=ui.button("Đang giải nén nền",null,()->{GameImportService.Snapshot running=GameImportService.snapshot();if(running!=null)showImportProgress(running.token);},false);ui.add(body,importBanner,0);updateImportBanner(GameImportService.snapshot());LinearLayout titleRow=row();TextView title=ui.label(category.equals("Tất cả")?"Tất cả tác phẩm":category,24,TXT,true);titleRow.addView(title,new LinearLayout.LayoutParams(0,-2,1));titleRow.addView(ui.badge(String.valueOf(games.stream().filter(g->inCategory(g,category)).count()),MUTED));ui.add(body,titleRow,0);LinearLayout searchBar=row();searchBar.setBackground(ui.shape(CARD,9,true));searchBar.setPadding(dp(12),dp(2),dp(9),dp(2));searchBar.addView(ui.icon("search",MUTED,19));space(searchBar,8);EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(TXT);search.setHintTextColor(MUTED);search.setTextSize(14);search.setHint("Tìm tên, tác giả, mã RJ hoặc đường dẫn");search.setText(query);search.setBackgroundColor(Color.TRANSPARENT);search.setPadding(0,dp(8),0,dp(8));searchBar.addView(search,new LinearLayout.LayoutParams(0,-2,1));ui.add(body,searchBar,10);LinearLayout controls=row();controls.addView(ui.iconButton("sort","Sắp xếp",()->filterMenu(),false));space(controls,6);LinearLayout layout=ui.segments(new String[]{"Lưới","Danh sách"},grid?"Lưới":"Danh sách",n->{grid=n.equals("Lưới");saveView();render();});controls.addView(layout,new LinearLayout.LayoutParams(0,-2,1));space(controls,6);controls.addView(ui.iconButton("eye",privacy?"Hiện ảnh bìa":"Ẩn ảnh bìa",()->{privacy=!privacy;saveView();render();},false));ui.add(body,controls,8);if(!games.isEmpty()&&query.trim().isEmpty()&&category.equals("Tất cả")&&filter.equals("Tất cả")){ArrayList<Game> recent=new ArrayList<>();for(Game g:games)if(g.last>0&&canLaunch(g))recent.add(g);recent.sort(Comparator.comparingLong((Game g)->g.last).reversed());if(!recent.isEmpty()){ui.add(body,ui.label("Tiếp tục chơi",18,TXT,true),20);HorizontalScrollView h=new HorizontalScrollView(this);h.setHorizontalScrollBarEnabled(false);LinearLayout rr=row();for(int i=0;i<Math.min(recent.size(),8);i++){Game g=recent.get(i);FrameLayout poster=art(g,dp(146));poster.setClipToOutline(true);FrameLayout.LayoutParams overlay=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);LinearLayout caption=row();caption.setPadding(dp(12),dp(18),dp(11),dp(10));caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xb9000000}));TextView t=ui.label(privacy?"Game riêng tư":g.title,14,Color.WHITE,true);t.setSingleLine(true);t.setEllipsize(android.text.TextUtils.TruncateAt.END);caption.addView(t,new LinearLayout.LayoutParams(0,-2,1));ImageButton play=ui.iconButton("play","Chơi",()->launch(g),true);caption.addView(play);poster.addView(caption,overlay);poster.setOnClickListener(v->detail(g));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(268),dp(146));lp.rightMargin=dp(12);rr.addView(poster,lp);}h.addView(rr);ui.add(body,h,8);}}if(!games.isEmpty())categoryBar();LinearLayout list=col();ui.add(body,list,12);populate(list);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();populate(list);}public void afterTextChanged(Editable e){}});}
 void categoryBar(){HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);LinearLayout chips=row();Set<String> categories=new LinkedHashSet<>();categories.add("Tất cả");categories.add("Thiếu thông tin");categories.add("Yêu thích");categories.addAll(getPreferences(0).getStringSet("categories",new HashSet<>()));for(Game g:games)if(!g.category.trim().isEmpty())categories.add(g.category);for(String cat:categories){long count=games.stream().filter(g->inCategory(g,cat)).count();TextView chip=ui.label(cat+"  "+count,13,category.equals(cat)?TXT:MUTED,true);chip.setPadding(dp(13),dp(7),dp(13),dp(7));chip.setBackground(ui.actionBg(category.equals(cat)?SOFT:CARD,8,!category.equals(cat)));chip.setOnClickListener(v->{category=cat;render();});if(!cat.equals("Tất cả")&&!cat.equals("Yêu thích")&&!cat.equals("Thiếu thông tin"))chip.setOnLongClickListener(v->{new AlertDialog.Builder(this).setTitle("Xóa danh mục "+cat+"?").setMessage("Không xóa game.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,w)->{for(Game g:games)if(cat.equals(g.category))g.category="";Set<String> s=new HashSet<>(getPreferences(0).getStringSet("categories",new HashSet<>()));s.remove(cat);getPreferences(0).edit().putStringSet("categories",s).apply();category="Tất cả";save();render();}).show();return true;});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.rightMargin=dp(7);chips.addView(chip,lp);}chips.addView(ui.iconButton("plus","Tạo danh mục",()->newCategory(),false));hs.addView(chips);ui.add(body,hs,16);}
 String[] concat(String first,String[] rest){String[] a=new String[rest.length+1];a[0]=first;System.arraycopy(rest,0,a,1,rest.length);return a;}
 boolean canLaunch(Game g){if(g.embeddedExe())return g.embeddedFile().isFile()&&GodotNative.installed(this,g);if(godotGame(g))return g.root().isDirectory()&&GodotNative.installed(this,g);return g.root().isDirectory()&&(!(g.engine.equals("RPG Maker VX Ace")||Game.WOLF.equals(g.engine)||Game.GODOT.equals(g.engine)||Game.GODOT3.equals(g.engine)||Game.GODOT47.equals(g.engine))||RuntimeManager.ready(this,g.engine));}
 String shortEngine(Game g){return Game.WOLF.equals(g.engine)?"WOLF RPG · Beta":Game.GODOT.equals(g.engine)?"Godot 4 · Beta":Game.GODOT3.equals(g.engine)?"Godot 3 · Beta":Game.GODOT47.equals(g.engine)?"Godot 4.7.2 · Beta":g.engine.replace("RPG Maker ","");}
 void populate(LinearLayout list){list.removeAllViews();ArrayList<Game> gs=new ArrayList<>();for(Game g:games)if(inCategory(g,category)&&(filter.equals("Tất cả")||g.engine.equals(filter))&&(!onlyPlayable||canLaunch(g))&&((g.title+" "+g.engine+" "+g.category+" "+g.creator+" "+g.workId+" "+g.path+" "+g.tags).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))))gs.add(g);if(sort.equals("Tên A–Z"))gs.sort(Comparator.comparing(g->g.title.toLowerCase(Locale.ROOT)));else if(sort.equals("Chơi nhiều"))gs.sort(Comparator.comparingLong((Game g)->g.minutes).reversed());else if(sort.equals("Mới thêm"))Collections.reverse(gs);else gs.sort(Comparator.comparingLong((Game g)->g.last).reversed());if(games.isEmpty()){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(22),dp(65),dp(22),dp(24));empty.addView(ui.icon("books",ACC,63));TextView t=ui.label("Thư viện còn trống",21,TXT,true);t.setGravity(Gravity.CENTER);ui.add(empty,t,16);TextView desc=ui.label("Liên kết game đã giải nén để chơi trực tiếp, hoặc nhập ZIP/7z/RAR/APK/ASAR. Không cần sao chép nếu đã cấp quyền tệp.",14,MUTED,false);desc.setGravity(Gravity.CENTER);desc.setLineSpacing(dp(3),1);ui.add(empty,desc,8);ui.add(empty,ui.button("Nhập game", "folder",()->new AlertDialog.Builder(this).setItems(new String[]{"Liên kết thư mục (nhanh)","Sao chép thư mục","Tệp ZIP / 7z / RAR / APK / ASAR"},(d,w)->pick(w==0?FOLDER:w==1?FOLDER_COPY:ZIP)).show(),true),22);ui.add(empty,ui.button("Quét thư mục Games","refresh",()->scanManaged(),false),8);ui.add(list,empty,5);return;}LinearLayout summary=row();summary.addView(ui.label(gs.size()+" trò chơi · "+gs.stream().filter(this::canLaunch).count()+" có đường chạy",12,MUTED,true),new LinearLayout.LayoutParams(0,-2,1));ui.add(list,summary,0);if(gs.isEmpty()){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(40),0,0);empty.addView(ui.icon("search",MUTED,46));TextView t=ui.label("Không có game phù hợp",16,TXT,true);t.setGravity(17);ui.add(empty,t,12);ui.add(empty,ui.button("Xóa bộ lọc",null,()->{filter="Tất cả";category="Tất cả";query="";onlyPlayable=false;render();},false),12);ui.add(list,empty,4);return;}if(grid){int columns=currentGalleryColumns=columns();for(int i=0;i<gs.size();i+=columns){LinearLayout r=row();r.setGravity(Gravity.TOP);for(int j=0;j<columns;j++)ui.weight(r,i+j<gs.size()?card(gs.get(i+j)):new View(this),j==0?0:10);ui.add(list,r,12);}}else for(Game g:gs)ui.add(list,listCard(g),9);}
 FrameLayout art(Game g,int height){FrameLayout poster=new FrameLayout(this);poster.setBackground(ui.shape(SOFT,12,false));poster.setClipToOutline(true);boolean loaded=false;if(!privacy&&!g.cover.isEmpty()&&new File(g.cover).isFile()){BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(g.cover,bounds);BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=Math.max(1,Integer.highestOneBit(Math.max(bounds.outWidth,bounds.outHeight)/1024));Bitmap bm=BitmapFactory.decodeFile(g.cover,o);if(bm!=null){ImageView im=new ImageView(this);im.setScaleType(ImageView.ScaleType.CENTER_CROP);im.setImageBitmap(bm);poster.addView(im,new FrameLayout.LayoutParams(-1,-1));loaded=true;}}if(!loaded){ImageView icon=ui.icon(privacy?"eye":"game",MUTED,40);poster.addView(icon,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.CENTER));}if(height>0)poster.setLayoutParams(new LinearLayout.LayoutParams(-1,height));return poster;}
 LinearLayout card(Game g){LinearLayout box=col();box.setBackground(ui.shape(CARD,11,true));box.setClipToOutline(true);box.setElevation(dp(ui.dark?0:1.5f));FrameLayout poster=art(g,0);poster.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(Math.max(80,(contentWidthDp()-10*(currentGalleryColumns-1))/(float)currentGalleryColumns*.75f))));box.addView(poster);LinearLayout d=col();d.setPadding(dp(10),dp(10),dp(10),dp(11));TextView title=ui.label(privacy?"Game riêng tư":g.title,14,TXT,true);title.setMaxLines(2);title.setMinHeight(dp(34));title.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.add(d,title,0);LinearLayout bottom=row();TextView e=ui.label(privacy||Game.WOLF.equals(g.engine)||godotGame(g)?shortEngine(g):(!g.creator.isEmpty()?"• "+g.creator:shortEngine(g)),11,MUTED,false);e.setSingleLine(true);e.setEllipsize(android.text.TextUtils.TruncateAt.END);bottom.addView(e,new LinearLayout.LayoutParams(0,-2,1));TextView played=ui.label(!privacy&&!g.workId.isEmpty()?g.workId:g.minutes>0?g.minutes+"m":g.favorite?"♥":"",10,MUTED,false);played.setSingleLine(true);played.setMaxWidth(dp(82));played.setEllipsize(android.text.TextUtils.TruncateAt.END);bottom.addView(played);ui.add(d,bottom,5);box.addView(d);box.setOnClickListener(v->detail(g));box.setOnLongClickListener(v->{gameMenu(g);return true;});return box;}
 LinearLayout listCard(Game g){LinearLayout box=row();box.setPadding(dp(10),dp(10),dp(10),dp(10));box.setBackground(ui.actionBg(CARD,14,true));FrameLayout poster=art(g,0);box.addView(poster,new LinearLayout.LayoutParams(dp(96),dp(72)));space(box,11);LinearLayout col=col();TextView t=ui.label(privacy?"Game riêng tư":g.title,15,TXT,true);t.setMaxLines(2);ui.add(col,t,0);if(!privacy&&!g.creator.isEmpty())ui.add(col,ui.label(g.creator,12,MUTED,false),2);ui.add(col,ui.label(shortEngine(g)+(g.minutes>0?" · "+g.minutes+" phút":""),12,MUTED,false),5);box.addView(col,new LinearLayout.LayoutParams(0,-2,1));box.addView(ui.icon("chevron",MUTED,17));box.setOnClickListener(v->detail(g));box.setOnLongClickListener(v->{gameMenu(g);return true;});return box;}
 private boolean godotGame(Game g){return Game.GODOT.equals(g.engine)||Game.GODOT3.equals(g.engine)||Game.GODOT47.equals(g.engine);}
 private static final String GODOT_SAVE_NOTE="Save Godot được giữ trong plugin riêng theo từng game. Plugin Offline và Internet có kho riêng, không tự chuyển qua lại. Xuất ZIP tự dùng plugin của phiên chơi gần nhất. Cài đè plugin code 9 trở lên trước khi mở lại game PCK để giữ dữ liệu game tạo cạnh PCK khi kiểm tra cache. Có thể xuất/khôi phục ZIP tệp save nhận dạng ở user://; save cạnh PCK/EXE đã xác minh có thể xuất ZIP nhưng chưa hỗ trợ khôi phục tự động. Bỏ qua cache không liên quan, log, tải xuống và tên tệp gợi ý thông tin đăng nhập; nội dung save do game tự ghi, chỉ chia sẻ ZIP với người tin cậy. Không gỡ plugin cũ vì có thể mất save. Xóa game trong thư viện chưa xóa cache riêng của plugin. Godot 4.6.3 code 10 tự giữ bản sao tệp trạng thái save nhận dạng trong Yuri Saves gần thư mục game nếu ghi được; chưa đồng bộ ảnh xem trước, không xóa hoặc di chuyển save riêng.";
 void detail(Game g){
  theme();if(!g.id.equals(detailId))detailTab="Tổng quan";chosen=g;detailId=g.id;page=col();page.setBackgroundColor(BG);
  LinearLayout bar=toolbar(privacy?"Game riêng tư":"Chi tiết tác phẩm",true);
  if(!godotGame(g)){bar.addView(ui.iconButton("translate","Dịch trò chơi",()->openTranslator(g),false));space(bar,4);}bar.addView(ui.iconButton("sliders",godotGame(g)?"Trợ giúp Godot":"Trainer và trợ giúp",()->assistMenu(g),false));space(bar,4);bar.addView(ui.iconButton("more","Tùy chọn",()->gameMenu(g),false));page.addView(bar);
  LinearLayout tabPanel=col();tabPanel.setPadding(dp(14),0,dp(14),dp(9));tabPanel.addView(ui.segments(new String[]{"Tổng quan","Lưu game","Cấu hình"},detailTab,n->{detailTab=n;detail(g);}));page.addView(tabPanel);
  View line=new View(this);line.setBackgroundColor(ui.border);page.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
  ScrollView sc=new ScrollView(this);sc.setVerticalScrollBarEnabled(false);LinearLayout content=col();content.setPadding(dp(15),dp(15),dp(15),dp(26));sc.addView(content);page.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
  if(detailTab.equals("Lưu game")&&godotGame(g)){ui.add(content,ui.label("Lưu game",24,TXT,true),0);ui.add(content,ui.label(GODOT_SAVE_NOTE,13,MUTED,false),5);ui.add(content,ui.button("Xuất file save game (ZIP)","file",()->startSaveExport(g),false),10);ui.add(content,ui.button("Khôi phục từ ZIP","folder",()->startGodotSaveRestore(g),false),7);if(Game.GODOT.equals(g.engine)){ui.add(content,ui.label("Lưu gần thư mục game: "+GodotNearbySave.status(this,g)+". Plugin code 10 tự tạo bản sao khi game ghi save. Xuất ZIP ưu tiên save riêng; nếu không tìm thấy, chỉ dùng bản sao gần game còn nguyên và xác minh được nguồn. Không ghi đè tệp đã sửa bên ngoài.",13,MUTED,false),8);ui.add(content,ui.button("Khôi phục bản save gần game","folder",()->restoreGodotNearby(g),false),7);}}
  else if(detailTab.equals("Lưu game")){ui.add(content,ui.label("Lưu game",24,TXT,true),0);ui.add(content,ui.label(Game.WOLF.equals(g.engine)?"Xuất save WOLF của Yuri (.wcs) và dữ liệu phiên do game tạo. Save .sav Windows gốc không bị sửa; chưa hỗ trợ nhập trực tiếp .sav.":"Xuất tệp save gốc và thông tin slot của game để lưu hoặc chia sẻ. Hãy lưu và thoát hẳn trò chơi trước.",13,MUTED,false),5);LinearLayout saves=ui.panel();ui.add(saves,ui.label("Dữ liệu lưu",16,TXT,true),0);infoLine(saves,"Engine",Game.engineDisplay(g.engine));infoLine(saves,"Thư mục game",privacy?"Đã ẩn":g.path);if(Game.rgss(g.engine))ui.add(saves,ui.label("RGSS lưu game trong thư mục game gốc; không chuyển save khỏi vị trí engine đang sử dụng. Có thể xuất ZIP vào Download/Yuri VNSVault.",12,MUTED,false),6);ui.add(saves,ui.button("Xuất file save game (ZIP)","save",()->startSaveExport(g),true),12);ui.add(saves,ui.button("Khôi phục bản sao ZIP","folder",()->{chosen=g;pick(RESTORE);},false),7);ui.add(saves,ui.button("Trình chỉnh sửa lưu game","sliders",()->offlineEditor(g),false),7);ui.add(content,saves,12);}
  else if(detailTab.equals("Cấu hình")){ui.add(content,ui.label("Cấu hình khởi chạy",24,TXT,true),0);LinearLayout conf=ui.panel();ui.add(conf,ui.label("Runtime và đường dẫn",16,TXT,true),0);infoLine(conf,"Engine",Game.engineDisplay(g.engine));infoLine(conf,"Runtime",(godotGame(g)?GodotNative.installed(this,g):RuntimeManager.ready(this,g.engine))?"Sẵn sàng":"Chưa cài");infoLine(conf,"Thư mục",privacy?"Đã ẩn":g.path);infoLine(conf,"Tệp khởi chạy",g.packedAsar()?g.asar+" / "+g.entry:g.entry.isEmpty()?"Runtime native":g.entry);infoLine(conf,"Cách nhập",g.embeddedExe()?"EXE gốc · đọc trực tiếp":g.packedAsar()?"Đọc ASAR trực tiếp":g.linked?(canonicalKey(g.root().getPath()).startsWith(canonicalKey(importRoot().getPath())+File.separator)?"Bộ nhớ chung":"Liên kết"):"Sao chép");ui.add(conf,ui.button("Kiểm tra điều kiện khởi chạy","check",()->launchCheck(g),false),10);ui.add(conf,ui.button(g.embeddedExe()?"Đổi tệp EXE gốc":"Đổi thư mục trò chơi","folder",()->{chosen=g;pick(g.embeddedExe()?RELOCATE_EXE:RELOCATE);},false),7);if(Game.GODOT47.equals(g.engine)&&!g.embeddedExe())ui.add(conf,ui.button("Liên kết lại EXE gốc (giữ save)","folder",()->{chosen=g;pick(RELOCATE_EXE);},false),7);if(godotGame(g))ui.add(conf,ui.button("Nhật ký lỗi lần trước","file",()->showGodotPreviousLog(g),false),7);ui.add(conf,ui.button(godotGame(g)?"Trợ giúp Godot":"Trợ giúp / Trainer","sliders",()->assistMenu(g),false),7);if(YuriFonts.supported(g))ui.add(conf,ui.button("Font · "+YuriFonts.label(this,g),"books",()->YuriFonts.choose(this,g,()->detail(g)),false),7);if(Game.rgss(g.engine)){ui.add(conf,ui.button("Hình ảnh / hiệu năng","sliders",()->com.hatkid.mkxpz.RgssRenderSettings.show(this,g.id),false),7);ui.add(conf,ui.button("Chạy tương thích RGSS","play",()->rgssCompatibility(g),false),7);ui.add(conf,ui.button("Nhật ký lỗi lần trước","file",()->com.hatkid.mkxpz.RgssDiagnostics.show(this,g.id),false),7);ui.add(conf,ui.label("Nếu game đen màn hình, thử mở không tạo cache đường dẫn, tạm tắt Trainer/dịch và sửa GPU.",12,MUTED,false),5);}if(WebGameDiagnostics.supports(g)||"Ren'Py".equals(g.engine)||"NScripter".equals(g.engine)||Game.WOLF.equals(g.engine))ui.add(conf,ui.button("Nhật ký lỗi lần trước","file",()->showGameErrorLog(g),false),7);ui.add(content,conf,12);if("Ren'Py".equals(g.engine))ui.add(content,renpyPluginCard(g),10);}
  else{
   LinearLayout hero=row();hero.setGravity(Gravity.TOP);int width=getResources().getConfiguration().screenWidthDp;int coverW=width>=650?220:Math.min(142,Math.max(108,width/3));FrameLayout cover=art(g,0);hero.addView(cover,new LinearLayout.LayoutParams(dp(coverW),dp(coverW*.75f)));cover.setOnClickListener(v->pick(COVER));space(hero,14);LinearLayout info=col();LinearLayout tags=row();tags.addView(ui.badge(shortEngine(g),MUTED));if(!privacy&&!g.workId.isEmpty()){space(tags,4);TextView id=ui.label(g.workId,11,MUTED,false);id.setSingleLine(true);id.setEllipsize(android.text.TextUtils.TruncateAt.END);tags.addView(id,new LinearLayout.LayoutParams(0,-2,1));}ui.add(info,tags,0);
   TextView name=ui.label(privacy?"Game riêng tư":g.title,22,TXT,true);name.setMaxLines(3);name.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.add(info,name,8);
   if(!privacy){String maker=(g.creator.isEmpty()?"Chưa có tác giả":g.creator)+(g.releaseDate.isEmpty()?"":" · "+g.releaseDate);ui.add(info,ui.label(maker,12,MUTED,false),5);}
   if(g.minutes>0)ui.add(info,ui.label(g.minutes+" phút đã chơi",11,MUTED,false),6);hero.addView(info,new LinearLayout.LayoutParams(0,-2,1));ui.add(content,hero,0);
   LinearLayout play=row();ui.weight(play,ui.button(RuntimeManager.ready(this,g.engine)?"Khởi chạy":"Cài đặt runtime","play",()->launch(g),true),0);ui.weight(play,ui.button("Thư mục","folder",()->showLocation(g),false),7);ui.add(content,play,14);
   if("Ren'Py".equals(g.engine))ui.add(content,renpyPluginCard(g),10);
   LinearLayout cat=row();cat.addView(ui.label("Danh mục",12,MUTED,true));space(cat,7);cat.addView(ui.badge(g.category.isEmpty()?"Chưa phân loại":g.category,TXT));space(cat,7);TextView change=ui.label("+ Phân loại",13,TXT,true);change.setPadding(dp(5),dp(9),dp(5),dp(9));change.setOnClickListener(v->editGame(g));cat.addView(change);ui.add(content,cat,13);
   LinearLayout title=row();title.addView(ui.label("Thông tin tác phẩm",18,TXT,true),new LinearLayout.LayoutParams(0,-2,1));TextView link=ui.label(g.source.isEmpty()?"Tìm…":"Đổi liên kết…",13,TXT,true);link.setPadding(dp(6),dp(9),dp(6),dp(9));link.setOnClickListener(v->lookup(g));title.addView(link);ui.add(content,title,18);
   if(!privacy&&!g.description.isEmpty()){ui.add(content,ui.label("Giới thiệu",15,TXT,true),9);TextView desc=ui.label(g.description,14,MUTED,false);desc.setMaxLines(8);desc.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.add(content,desc,8);TextView more=ui.label("Xem toàn bộ giới thiệu",13,TXT,true);more.setPadding(0,dp(8),0,dp(8));more.setOnClickListener(v->{if(desc.getMaxLines()==8){desc.setMaxLines(Integer.MAX_VALUE);more.setText("Thu gọn");}else{desc.setMaxLines(8);more.setText("Xem toàn bộ giới thiệu");}});ui.add(content,more,2);}else ui.add(content,ui.label(privacy?"Thông tin riêng tư đã ẩn":"Chưa có giới thiệu. Liên kết DLsite, Steam, VNDB hoặc itch.io để bổ sung.",13,MUTED,false),6);
   if(!privacy&&!g.tags.isEmpty())ui.add(content,ui.label(g.tags,12,MUTED,false),5);
   if(!privacy)previewGallery(content,g);
   LinearLayout details=ui.panel();ui.add(details,ui.label("Thông tin chi tiết",16,TXT,true),0);infoLine(details,"Engine",Game.engineDisplay(g.engine));if(!privacy){if(!g.creator.isEmpty())infoLine(details,"Nhà phát triển",g.creator);if(!g.releaseDate.isEmpty())infoLine(details,"Phát hành",g.releaseDate);if(!g.source.isEmpty())infoLine(details,"Nguồn",g.source);if(!g.workId.isEmpty())infoLine(details,"Mã tác phẩm",g.workId);}infoLine(details,"Trạng thái",RuntimeManager.ready(this,g.engine)?"Sẵn sàng":"Cần runtime");infoLine(details,"Thời gian chơi",g.minutes+" phút");ui.add(content,details,14);
   LinearLayout note=ui.panel();ui.add(note,ui.label("Ghi chú",16,TXT,true),0);ui.add(note,ui.label(privacy?"Đã ẩn":g.notes.isEmpty()?"Chưa có ghi chú":g.notes,13,MUTED,false),6);ui.add(note,ui.button("Chỉnh sửa",null,()->editGame(g),false),9);ui.add(content,note,14);
  }setContentView(page);
 }
 void showGameErrorLog(Game g){
  if("Ren'Py".equals(g.engine)){RenpyErrorLog.show(this,g.id);return;}
  new Thread(()->{
   String found;try{found="RPG Maker 2000/2003".equals(g.engine)?EasyRpgDiagnostics.report(this,g.id):"NScripter".equals(g.engine)?OnsSessionLog.report(this,g):Game.WOLF.equals(g.engine)?wolfReport(g):WebGameDiagnostics.report(this,g.id);}catch(Exception ignored){found="Không đọc được nhật ký.";}
   final String report=found==null||found.isEmpty()?"Chưa có nhật ký. Hãy chạy game ít nhất một lần bằng bản Yuri mới.":found;
   runOnUiThread(()->{if(isFinishing()||isDestroyed())return;new AlertDialog.Builder(this).setTitle("Nhật ký lỗi lần trước").setMessage(report).setNegativeButton("Đóng",null).setPositiveButton("Sao chép",(d,w)->{android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c!=null){c.setPrimaryClip(ClipData.newPlainText("Yuri "+g.engine,report));toast("Đã sao chép nhật ký");}}).show();});
  },"yuri-game-diagnostics").start();
 }
 String wolfReport(Game g)throws IOException{if(g.id==null||!g.id.matches("[A-Za-z0-9_-]{1,100}"))return "Chưa có nhật ký WOLF.";File dir=new File(getFilesDir().getCanonicalFile(),"wolf-diagnostics"),f=new File(dir,g.id+".txt");return dir.getCanonicalFile().equals(dir)&&f.getCanonicalFile().equals(f)&&!java.nio.file.Files.isSymbolicLink(dir.toPath())&&!java.nio.file.Files.isSymbolicLink(f.toPath())&&f.isFile()&&f.length()<=16384?new String(java.nio.file.Files.readAllBytes(f.toPath()),java.nio.charset.StandardCharsets.UTF_8):"Chưa có nhật ký WOLF.";}
 void showLocation(Game g){new AlertDialog.Builder(this).setTitle("Thư mục trò chơi").setMessage(g.path).setNegativeButton("Đóng",null).setNeutralButton("Đổi thư mục",(d,w)->{chosen=g;pick(RELOCATE);}).setPositiveButton("Sao chép đường dẫn",(d,w)->{android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);c.setPrimaryClip(ClipData.newPlainText("Game path",g.path));toast("Đã sao chép đường dẫn");}).show();}
 void launchCheck(Game g){if(g.embeddedExe()){new AlertDialog.Builder(this).setTitle("Kiểm tra EXE Godot").setMessage("Tệp EXE gốc: "+(g.embeddedFile().isFile()?"Có":"Không tìm thấy")+"\nEngine: "+g.engine+"\nPlugin đọc EXE trực tiếp: "+(GodotNative.installed(this,g)?"Sẵn sàng":"Cần plugin mới")+"\nKhông sao chép, không chạy mã Windows.").setPositiveButton("Đóng",null).show();return;}String msg="Thư mục: "+(g.root().isDirectory()?"Có":"Không tìm thấy")+"\nEngine: "+g.engine+"\nRuntime: "+((godotGame(g)?GodotNative.installed(this,g):RuntimeManager.ready(this,g.engine))?"Sẵn sàng":"Cần cài đặt")+"\nNhận diện: "+((g.packedAsar()?new File(g.root(),g.asar).isFile():Game.detect(g.root())!=null)?"Đã nhận diện":"Cần kiểm tra tệp khởi chạy")+"\nGiữ nguyên dữ liệu trò chơi. Khả năng chạy thực tế còn tùy plugin.";new AlertDialog.Builder(this).setTitle("Kiểm tra điều kiện khởi chạy").setMessage(msg).setPositiveButton("Đóng",null).show();}
 void downloadPreviews(Game g){task("Đang tải ảnh xem trước",()->{JSONArray a=new JSONArray(g.previewUrls);File folder=new File(getFilesDir(),"previews/"+g.id);folder.mkdirs();int ok=0;for(int i=0;i<Math.min(12,a.length());i++){String url=a.optString(i);if(!url.startsWith("https://"))continue;File dest=new File(folder,"remote-"+UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".img");if(dest.isFile()){ok++;continue;}try{byte[] b=Metadata.http(url,null,8*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(b,0,b.length,o);if(o.outWidth<1||o.outHeight<1||o.outWidth>10000||o.outHeight>10000)continue;try(FileOutputStream out=new FileOutputStream(dest)){out.write(b);}ok++;}catch(Exception ignored){dest.delete();}}if(ok==0)throw new IOException("Không tải được ảnh từ nguồn tác phẩm");},()->{detail(g);toast("Đã cập nhật ảnh xem trước");});}
 void previewGallery(LinearLayout parent,Game g){LinearLayout heading=row();heading.addView(ui.label("Ảnh xem trước",16,TXT,true),new LinearLayout.LayoutParams(0,-2,1));try{JSONArray remote=new JSONArray(g.previewUrls);if(remote.length()>0){TextView download=ui.button("Tải "+remote.length()+" ảnh","download",()->downloadPreviews(g),false);heading.addView(download);space(heading,5);}}catch(Exception ignored){}heading.addView(ui.iconButton("plus","Thêm ảnh xem trước",()->{chosen=g;pick(PREVIEW);},false));ui.add(parent,heading,14);File folder=new File(getFilesDir(),"previews/"+g.id);File[] pics=folder.listFiles(File::isFile);if(pics==null||pics.length==0){ui.add(parent,ui.label("Chưa có ảnh xem trước. Tải ảnh từ metadata nếu có hoặc thêm ảnh từ máy.",12,MUTED,false),5);return;}Arrays.sort(pics,Comparator.comparing(File::getName));HorizontalScrollView list=new HorizontalScrollView(this);list.setHorizontalScrollBarEnabled(false);LinearLayout rr=row();for(File f:pics){ImageView im=new ImageView(this);im.setScaleType(ImageView.ScaleType.CENTER_CROP);im.setBackground(ui.shape(SOFT,9,true));im.setClipToOutline(true);BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=2;im.setImageBitmap(BitmapFactory.decodeFile(f.getPath(),o));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(155),dp(100));lp.rightMargin=dp(8);rr.addView(im,lp);im.setOnClickListener(v->{ImageView full=new ImageView(this);full.setAdjustViewBounds(true);full.setImageBitmap(BitmapFactory.decodeFile(f.getPath(),o));new AlertDialog.Builder(this).setView(full).setPositiveButton("Đóng",null).setNeutralButton("Xóa ảnh",(d,w)->{if(f.delete()){detail(g);}}).show();});}list.addView(rr);ui.add(parent,list,6);}
 void infoLine(LinearLayout l,String key,String val){ui.divider(l);LinearLayout r=row();r.addView(ui.label(key,13,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));TextView t=ui.label(val,13,TXT,true);t.setMaxWidth(dp(220));t.setGravity(Gravity.RIGHT);r.addView(t);l.addView(r);}
 void openTranslator(Game g){if(godotGame(g)){toast("Godot chỉ hỗ trợ chơi game, chưa hỗ trợ Việt hóa");return;}if(!TranslationCore.supports(g)){toast("Engine này chưa có công cụ dịch tương ứng");return;}try{startActivity(new Intent(this,TranslatorActivity.class).putExtra("game",g.json().toString()).putExtra("privacy",privacy));}catch(Exception e){toast(e.getMessage());}}
 void saveMenu(Game g){if(godotGame(g)){new AlertDialog.Builder(this).setTitle("Lưu game Godot").setItems(new String[]{"Xuất file save game (ZIP)","Khôi phục từ ZIP"},(d,w)->{if(w==0)startSaveExport(g);else startGodotSaveRestore(g);}).setNegativeButton("Đóng",null).show();return;}chosen=g;new AlertDialog.Builder(this).setTitle("Lưu game").setItems(new String[]{"Xuất file save game (ZIP)","Khôi phục từ ZIP","Sửa save EasyRPG / NScripter"},(d,w)->{if(w==0)startSaveExport(g);else if(w==2)offlineEditor(g);else new AlertDialog.Builder(this).setMessage("Giữ bản save hiện tại trong bản dự phòng trước khi khôi phục.").setNegativeButton("Hủy",null).setPositiveButton("Chọn ZIP",(di,i)->pick(RESTORE)).show();}).show();}
 void offlineEditor(Game g){boolean ns=g.engine.equals("NScripter");if(!ns&&!g.engine.equals("RPG Maker 2000/2003")){toast("Trình sửa save offline dành cho EasyRPG và NScripter");return;}ArrayList<File> files=new ArrayList<>();OfflineSave.findFiles(g.root(),files,ns,0);OfflineSave.findFiles(new File(getFilesDir(),"saves/"+g.id),files,ns,0);if(files.isEmpty()){toast("Hãy lưu game ít nhất một lần");return;}String[] names=files.stream().map(File::getName).toArray(String[]::new);new AlertDialog.Builder(this).setTitle("Chọn save cần sửa").setItems(names,(d,w)->{try{OfflineSave.Editor e=ns?OfflineSave.ns(files.get(w),200):OfflineSave.easy(files.get(w));showSaveEditor(e);}catch(Exception ex){toast("Không đọc được save: "+ex.getMessage());}}).show();}
 void showSaveEditor(OfflineSave.Editor editor){LinearLayout l=col();l.setPadding(dp(14),0,dp(14),0);EditText q=new EditText(this);q.setHint("Tìm biến, vật phẩm, nhân vật");l.addView(q);ListView list=new ListView(this);l.addView(list,new LinearLayout.LayoutParams(-1,dp(330)));ArrayList<OfflineSave.Entry> filtered=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels);list.setAdapter(a);Runnable refresh=()->{filtered.clear();labels.clear();String text=q.getText().toString().toLowerCase(Locale.ROOT);for(OfflineSave.Entry x:editor.entries)if((x.label+" "+x.value).toLowerCase(Locale.ROOT).contains(text)){filtered.add(x);labels.add(x.label+"  =  "+x.value);if(labels.size()>=500)break;}a.notifyDataSetChanged();};q.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int x,int y,int z){}public void onTextChanged(CharSequence s,int x,int y,int z){refresh.run();}public void afterTextChanged(Editable s){}});refresh.run();list.setOnItemClickListener((parent,v,pos,id)->{OfflineSave.Entry x=filtered.get(pos);EditText val=new EditText(this);val.setText(x.value);new AlertDialog.Builder(this).setTitle(x.label).setView(val).setNegativeButton("Hủy",null).setPositiveButton("Lưu và sao lưu",(d,w)->{try{x.change.apply(val.getText().toString());editor.write();x.value=val.getText().toString();refresh.run();toast("Đã sửa, giữ .yuri-bak gốc");}catch(Exception ex){toast(ex.getMessage());}}).show();});new AlertDialog.Builder(this).setTitle("Trainer offline").setMessage("Đóng game trước khi sửa. Mọi thay đổi giữ bản sao lưu gốc.").setView(l).setPositiveButton("Đóng",null).show();}
 void gameMenu(Game g){chosen=g;new AlertDialog.Builder(this).setTitle(g.title).setItems(new String[]{g.favorite?"Bỏ yêu thích":"Thêm yêu thích","Sửa thông tin","Tìm metadata","Lưu game",godotGame(g)?"Trợ giúp Godot":"Việt hóa / trợ giúp",g.embeddedExe()?"Đổi tệp EXE gốc":"Đổi thư mục game","Xóa khỏi thư viện","Xóa game"},(d,w)->{if(w==0){g.favorite=!g.favorite;save();if(detailId!=null)detail(g);else render();}if(w==1)editGame(g);if(w==2)lookup(g);if(w==3)saveMenu(g);if(w==4)assistMenu(g);if(w==5)pick(g.embeddedExe()?RELOCATE_EXE:RELOCATE);if(w==6)confirmGameRemoval(g);if(w==7)confirmPhysicalGameDeletion(g);}).show();}
 void confirmGameRemoval(Game g){
  if(find(g.id)==null){toast("Game không còn trong thư viện.");return;}
  if(busy){toast("Đang xử lý tác vụ khác. Hãy thử lại sau.");return;}
  String name=privacy?"Game riêng tư":g.title;
  AlertDialog warning=new AlertDialog.Builder(this).setTitle("Cảnh báo: Xóa game khỏi thư viện?")
   .setMessage("Bạn sắp xóa mục «"+name+"» khỏi thư viện.\n\nThư mục gốc, bản sao game đã nhập, save, bản dịch và cài đặt được giữ nguyên. Tác vụ này không giải phóng dung lượng bộ nhớ.\n\nMuốn đưa game trở lại với đúng ID và dữ liệu cũ, hãy vào Thêm game → Khôi phục game đã xóa.")
   .setNegativeButton("Hủy",null).setPositiveButton("Xóa khỏi thư viện",(d,w)->removeLibraryGame(g.id)).show();
  warning.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ROSE);
  warning.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
 }
 /** Physical deletion is separate from reversible library removal. */
 private GameDeletion.Policy deletionPolicy()throws IOException{
  ArrayList<File> volumes=new ArrayList<>(),dedicated=new ArrayList<>(),containers=new ArrayList<>(),forbidden=new ArrayList<>();
  volumes.add(Environment.getExternalStorageDirectory());
  if(Build.VERSION.SDK_INT>=30){android.os.storage.StorageManager sm=getSystemService(android.os.storage.StorageManager.class);if(sm!=null)for(android.os.storage.StorageVolume v:sm.getStorageVolumes())if(v.getDirectory()!=null)volumes.add(v.getDirectory());}
  dedicated.addAll(GameFolders.namedDirectories(getFilesDir(),"games"));
  File[] ext=getExternalFilesDirs(null);if(ext!=null)for(File dir:ext)if(dir!=null)dedicated.addAll(GameFolders.namedDirectories(dir,"games"));
  containers.add(importRoot());containers.add(com.hatkid.mkxpz.AppPaths.legacyTraditional());
  containers.add(getFilesDir());if(volume!=null)containers.add(volume);
  for(File base:volumes){
   for(String name:new String[]{"Download","Downloads","Games","Documents","Android","Yuri VNSVault","mkxp-z"}){containers.add(new File(base,name));}
   for(String name:new String[]{"DCIM","Pictures","Movies","Music","Recordings","Ringtones","Alarms","Notifications","Podcasts","Audiobooks"})forbidden.add(new File(base,name));
  }
  return new GameDeletion.Policy(volumes,dedicated,containers,forbidden,importRoot());
 }
 private ArrayList<Game> deletionActiveSnapshot()throws JSONException{return LibraryRemoval.decode(LibraryRemoval.encode(games));}
 private boolean deletionBlocked(Game g){
  if(busy){toast("Đang xử lý tác vụ khác. Hãy thử lại sau.");return true;}
  if(GameImportService.snapshot()!=null){toast("Đang nhập/giải nén game. Hãy chờ hoàn tất trước khi xóa.");return true;}
  if(AutoTranslationService.runningGame(g)){toast("Hãy dừng dịch tự động của game trước khi xóa.");return true;}
  return false;
 }
 void confirmPhysicalGameDeletion(Game g){
  Game live=find(g.id);if(live==null){toast("Game không còn trong thư viện.");return;}
  if(deletionBlocked(live))return;
  if(privacy){new AlertDialog.Builder(this).setTitle("Cảnh báo: Xóa game vĩnh viễn")
   .setMessage("Đường dẫn game đang được ẩn. Hãy tắt chế độ che ảnh bìa riêng tư để kiểm tra chính xác thư mục trước khi xóa dữ liệu.")
   .setPositiveButton("Đóng",null).show();return;}
  try{
   Game selected=new Game(live.json());ArrayList<Game> active=deletionActiveSnapshot(),removed=removedGames();
   GameDeletion.Plan[] plan={null};
   task("Đang kiểm tra thư mục game",()->{plan[0]=GameDeletion.prepare(selected,active,removed,deletionPolicy());},()->{
    if(isFinishing()||isDestroyed())return;
    String scope=selected.embeddedExe()?"Chỉ xóa đúng tệp EXE Godot này; không xóa thư mục cha hoặc game khác.":plan[0].archive?"Chỉ xóa tệp ASAR đã chọn; thư mục cha và các tệp .unpacked khác được giữ nguyên.":"Xóa toàn bộ thư mục game và các tệp/thư mục bên trong, kể cả bản gốc nếu game được liên kết trực tiếp.";
    AlertDialog warning=new AlertDialog.Builder(this).setTitle("Cảnh báo: Xóa game vĩnh viễn?")
     .setMessage("Game: "+selected.title+"\nĐường dẫn: "+plan[0].target+"\n\n"+scope+"\n\nSave, bản dịch và các tệp khác nằm bên trong dữ liệu bị xóa sẽ mất. Save/bản dịch riêng của Yuri và ZIP xuất ra ngoài thư mục game được giữ nguyên. Hãy xuất save và bản dịch quan trọng trước.\n\nKhông thể hoàn tác hoặc khôi phục game bằng danh sách game đã xóa.")
     .setNegativeButton("Hủy",null).setNeutralButton("Xuất save trước",(d,w)->startSaveExport(selected))
     .setPositiveButton("Xóa vĩnh viễn",(d,w)->executePhysicalGameDeletion(plan[0])).show();
    warning.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ROSE);warning.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
   });
  }catch(Exception e){toast(e.getMessage()==null?"Không kiểm tra được game.":e.getMessage());}
 }
 void executePhysicalGameDeletion(GameDeletion.Plan expected){
  Game live=find(expected.id);if(live==null){toast("Game không còn trong thư viện.");return;}
  if(deletionBlocked(live))return;
  try{
   Game current=new Game(live.json());ArrayList<Game> active=deletionActiveSnapshot(),removed=removedGames();
   GameDeletion.Result[] result={null};
   task("Đang xóa game vĩnh viễn",()->{
    try(Closeable imports=GameImportService.reserveDeletion(this);Closeable translation=AutoTranslationService.reserveDeletion(current);
        com.hatkid.mkxpz.RgssGameLock lock=com.hatkid.mkxpz.RgssGameLock.acquire(this,current.id)){
     if(AutoTranslationService.runningGame(current))throw new IOException("Hãy dừng dịch tự động trước khi xóa.");
     SaveRuntimeStatus.requireIdle(this,current);
     result[0]=GameDeletion.execute(expected,current,active,removed,deletionPolicy());
    }catch(Exception e){
     if(result[0]==null)throw e;
     // A lock-close error after verified deletion cannot undo disk deletion.
     android.util.Log.w("YuriGameDeletion","Deletion finished; closing reservation failed.",e);
    }
   },()->{
    // Filesystem success is authoritative; never create a recoverable entry
    // for files that were physically deleted. If metadata commit fails,
    // explicitly report that the folder is gone rather than claim rollback.
    try{
     LibraryRemoval.Change change=LibraryRemoval.removePermanently(games,removedGames(),current.id);commitLibraryRemoval(change);
     if(chosen!=null&&chosen.id.equals(current.id))chosen=null;
     detailId=null;detailTab="Tổng quan";tab="Thư viện";render();
     new AlertDialog.Builder(this).setTitle("Đã xóa game").setMessage("Đã xóa "+result[0].deleted+" mục dữ liệu game khỏi bộ nhớ. Mục game cũng đã được xóa khỏi thư viện. Save/bản dịch nằm ngoài đường dẫn đã chọn vẫn được giữ.").setPositiveButton("OK",null).show();
    }catch(Exception metadata){new AlertDialog.Builder(this).setTitle("Đã xóa tệp game, chưa cập nhật thư viện")
     .setMessage("Dữ liệu game đã bị xóa khỏi bộ nhớ nhưng không lưu được thay đổi thư viện. Mục game cũ có thể vẫn còn; không thể khôi phục tệp đã xóa.").setPositiveButton("OK",null).show();}
   });
  }catch(Exception e){toast(e.getMessage()==null?"Không xóa được game.":e.getMessage());}
 }
 // Reconcile registered paths after returning from a file manager. Do not walk
 // storage, delete files, or mistake missing access for a missing game.
 boolean missingGamesChecking,missingGamesForeground;
 void checkMissingLibraryGames(){
  if(missingGamesChecking||!missingGamesForeground||busy||introShowing||games.isEmpty()||GameImportService.snapshot()!=null)return;
  ArrayList<LibraryPresence.Target> snapshot=new ArrayList<>();
  for(Game g:games)if(!AutoTranslationService.runningGame(g))snapshot.add(new LibraryPresence.Target(g));
  if(snapshot.isEmpty())return;
  missingGamesChecking=true;
  new Thread(()->{
   ArrayList<LibraryPresence.Target> missing=new ArrayList<>();
   try{
    List<LibraryPresence.Root> roots=LibraryPresence.availableRoots(this,importAccess());
    for(LibraryPresence.Target target:snapshot)if(LibraryPresence.confirmedAbsent(target,roots))missing.add(target);
   }catch(Exception ignored){}
   runOnUiThread(()->{
    missingGamesChecking=false;
    if(isFinishing()||isDestroyed()||!missingGamesForeground||busy||GameImportService.snapshot()!=null||missing.isEmpty())return;
    try{
     ArrayList<Game> active=new ArrayList<>(games),removed=removedGames();
     List<LibraryPresence.Root> roots=LibraryPresence.availableRoots(this,importAccess());
     HashSet<String> gone=new HashSet<>();
     for(LibraryPresence.Target target:missing){
      Game current=find(target.id);
      // Recheck current permissions/mount and identity in case a file was
      // restored, a path relinked or an SD card disconnected during the probe.
      if(!target.matches(current)||AutoTranslationService.runningGame(current)||!LibraryPresence.confirmedAbsent(target,roots))continue;
      LibraryRemoval.Change change=LibraryRemoval.remove(active,removed,current.id);
      active=change.active;removed=change.removed;gone.add(current.id);
     }
     if(gone.isEmpty())return;
     // Keep a reversible metadata entry and UUID so re-importing the same
     // game can recover its private saves and dictionary; no disk deletion.
     commitLibraryRemoval(new LibraryRemoval.Change(active,removed,null));
     if(chosen!=null&&gone.contains(chosen.id))chosen=null;
     if(detailId!=null&&gone.contains(detailId)){detailId=null;detailTab="Tổng quan";tab="Thư viện";render();}
     else if(detailId==null&&page!=null&&"library".equals(page.getTag()))render();
     toast("Đã bỏ "+gone.size()+" game không còn trên bộ nhớ khỏi thư viện. Save và bản dịch riêng được giữ.");
    }catch(Exception ignored){}
   });
  },"yuri-library-missing").start();
 }
 ArrayList<Game> removedGames()throws JSONException{return LibraryRemoval.decode(getSharedPreferences("library",0).getString("removed_games","[]"));}
 private void commitLibraryRemoval(LibraryRemoval.Change change)throws Exception{
  // The listing and recovery metadata must be committed together; a failed
  // preferences write leaves the current library unchanged in memory.
  android.content.SharedPreferences.Editor editor=getSharedPreferences("library",0).edit()
   .putString("games",LibraryRemoval.encode(change.active)).putString("removed_games",LibraryRemoval.encode(change.removed));
  if(!editor.commit())throw new IOException("Không lưu được thay đổi thư viện.");
  games.clear();games.addAll(change.active);
 }
 void removeLibraryGame(String id){
  if(busy){toast("Đang xử lý tác vụ khác. Hãy thử lại sau.");return;}
  try{
   LibraryRemoval.Change change=LibraryRemoval.remove(games,removedGames(),id);commitLibraryRemoval(change);
   if(chosen!=null&&chosen.id.equals(id))chosen=null;
   detailId=null;detailTab="Tổng quan";tab="Thư viện";render();toast("Đã xóa khỏi thư viện. Game, save và bản dịch vẫn được giữ.");
  }catch(Exception e){toast(e.getMessage()==null?"Không xóa được mục game.":e.getMessage());}
 }
 void showRemovedGames(){
  if(busy){toast("Đang xử lý tác vụ khác. Hãy thử lại sau.");return;}
  try{
   ArrayList<Game> rows=removedGames();if(rows.isEmpty()){toast("Chưa có game đã xóa khỏi thư viện.");return;}
   String[] names=new String[rows.size()];for(int i=0;i<names.length;i++){Game g=rows.get(i);names[i]=(privacy?"Game riêng tư":g.title)+" · "+shortEngine(g);}
   new AlertDialog.Builder(this).setTitle("Khôi phục game đã xóa").setItems(names,(d,w)->restoreRemovedGame(rows.get(w).id))
    .setNegativeButton("Đóng",null).show();
  }catch(Exception e){toast("Không đọc được danh sách game đã xóa.");}
 }
 void restoreRemovedGame(String id){
  if(busy){toast("Đang xử lý tác vụ khác. Hãy thử lại sau.");return;}
  try{
   LibraryRemoval.Change change=LibraryRemoval.restore(games,removedGames(),id);commitLibraryRemoval(change);
   tab="Thư viện";category="Tất cả";filter="Tất cả";query="";detail(change.game);
   toast(change.game.root().isDirectory()?"Đã khôi phục game và giữ nguyên ID dữ liệu.":"Đã khôi phục mục game; hãy đổi thư mục nếu tệp gốc đã được chuyển.");
  }catch(Exception e){toast(e.getMessage()==null?"Không khôi phục được mục game.":e.getMessage());}
 }
 void editGame(Game g){LinearLayout l=col();l.setPadding(dp(20),dp(6),dp(20),0);EditText title=new EditText(this);title.setHint("Tên game");title.setText(g.title);ui.add(l,title,3);EditText maker=new EditText(this);maker.setHint("Nhà phát triển / circle");maker.setText(g.creator);ui.add(l,maker,6);EditText cat=new EditText(this);cat.setHint("Danh mục");cat.setText(g.category);ui.add(l,cat,6);EditText notes=new EditText(this);notes.setHint("Ghi chú");notes.setText(g.notes);ui.add(l,notes,6);CheckBox fav=new CheckBox(this);fav.setText("Yêu thích");fav.setChecked(g.favorite);ui.add(l,fav,6);new AlertDialog.Builder(this).setTitle("Sửa tác phẩm").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->{if(!title.getText().toString().trim().isEmpty())g.title=title.getText().toString().trim();g.creator=maker.getText().toString();g.category=cat.getText().toString().trim();g.notes=notes.getText().toString();g.favorite=fav.isChecked();save();if(detailId!=null)detail(g);else render();}).show();}
 @Override public void onBackPressed(){if(settingsSubpageOpen){settingsSubpageOpen=false;render();return;}if(introShowing){finishIntroduction();return;}if(detailId!=null){detailId=null;render();}else if(!tab.equals("Thư viện")){tab="Thư viện";render();}else super.onBackPressed();}
 void lookup(Game g){chosen=g;String[] providers={Metadata.AUTO,Metadata.STEAM,Metadata.VNDB,Metadata.DLSITE,Metadata.ITCH};new AlertDialog.Builder(this).setTitle("Tìm metadata").setItems(providers,(d,w)->lookupQuery(g,providers[w],Metadata.seed(g,providers[w]))).show();}
 void lookupQuery(Game g,String provider,String initial){
  LinearLayout form=col();form.setPadding(dp(20),dp(8),dp(20),0);EditText e=new EditText(this);e.setSingleLine(true);e.setHint(Metadata.hint(provider));e.setText(initial);e.selectAll();ui.add(form,e,0);
  ui.add(form,ui.label(Metadata.ITCH.equals(provider)?"Dán URL HTTPS trang game itch.io.":Metadata.DLSITE.equals(provider)?"Tìm trong chỉ mục DLsite của VNDB; mã RJ/VJ chính xác cho kết quả tốt nhất.":"Nhập tên game hoặc mã/URL tác phẩm. Chọn đúng trò chơi sau khi tìm.",12,MUTED,false),5);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(provider).setView(form).setNegativeButton("Hủy",null).setPositiveButton("Tìm",null).create();dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String query=e.getText().toString().trim();if(query.isEmpty()){e.setError("Nhập tên hoặc mã tác phẩm");return;}dialog.dismiss();metadataResults(g,provider,query);}));dialog.show();
 }
 void metadataResults(Game g,String provider,String keyword){
  ArrayList<Metadata.Work> results=new ArrayList<>();String[] error={""};
  task("Đang tìm thông tin "+provider,()->{try{results.addAll(Metadata.search(provider,keyword));}catch(Exception ex){error[0]=String.valueOf(ex.getMessage());}},()->{
   if(results.isEmpty()){String msg=error[0].isEmpty()?"Không tìm thấy tác phẩm trong nguồn này. Thử tên tiếng Anh hoặc mã RJ/VJ, Steam AppID, VNDB ID. itch.io cần URL trang game.":error[0];new AlertDialog.Builder(this).setTitle("Không có kết quả metadata").setMessage(msg).setPositiveButton("Tìm lại",(d,i)->lookupQuery(g,provider,keyword)).setNeutralButton("Đổi nguồn",(d,i)->lookup(g)).setNegativeButton("Đóng",null).show();return;}
   String[] labels=results.stream().map(Metadata.Work::display).toArray(String[]::new);
   new AlertDialog.Builder(this).setTitle("Chọn đúng tác phẩm ("+results.size()+")").setItems(labels,(d,i)->{Metadata.Work selected=results.get(i);if(Metadata.STEAM.equals(selected.provider)||!selected.vnId.isEmpty()){Metadata.Work[] full={selected};String[] warning={""};task("Đang đọc thông tin chi tiết",()->{try{full[0]=Metadata.enrich(selected);}catch(Exception ex){warning[0]="Chỉ lấy được dữ liệu tìm kiếm; thông tin chi tiết chưa có.";}},()->{if(!warning[0].isEmpty())toast(warning[0]);metaPreview(g,full[0]);});}else metaPreview(g,selected);}).setNeutralButton("Tìm lại",(d,i)->lookupQuery(g,provider,keyword)).setNegativeButton("Hủy",null).show();
  });
 }
 void metaPreview(Game g,Metadata.Work w){
  LinearLayout l=col();l.setPadding(dp(18),dp(6),dp(18),dp(6));ui.add(l,ui.label(w.title,19,TXT,true),0);ui.add(l,ui.label(w.provider+" · "+w.creator+"  "+w.date+"\n"+w.id,13,MUTED,false),7);
  TextView desc=ui.label(w.description.isEmpty()?"Nguồn chưa cung cấp mô tả.":w.description,13,TXT,false);desc.setMaxLines(8);ui.add(l,desc,6);
  if(!w.previews.isEmpty())ui.add(l,ui.label(w.previews.size()+" ảnh xem trước có thể tải ở trang chi tiết.",12,MUTED,false),5);
  CheckBox title=new CheckBox(this);title.setText("Dùng tên chính thức của tác phẩm");title.setChecked(g.title.isEmpty());ui.add(l,title,8);
  CheckBox replace=new CheckBox(this);replace.setText("Ghi đè thông tin đã chỉnh (tác giả, mô tả, ngày)");replace.setChecked(false);ui.add(l,replace,4);
  CheckBox cover=new CheckBox(this);boolean hasCover=GameCover.valid(g.cover);cover.setText(hasCover?"Thay ảnh bìa hiện tại":"Tải ảnh bìa nếu có");cover.setEnabled(!w.cover.isEmpty());cover.setChecked(!hasCover&&!w.cover.isEmpty());ui.add(l,cover,4);
  if(w.cover.isEmpty())ui.add(l,ui.label("Nguồn không có ảnh được xác nhận phù hợp để tải. Giữ ảnh hiện tại.",12,MUTED,false),4);
  new AlertDialog.Builder(this).setTitle("Xem trước metadata").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Liên kết",(d,i)->{Metadata.apply(g,w,title.isChecked(),replace.isChecked());save();if(cover.isChecked()&&!w.cover.isEmpty()){String[] warning={""};task("Đang tải ảnh bìa",()->{try{downloadCover(g,w);}catch(Exception ex){warning[0]="Đã lưu metadata; chưa tải được ảnh bìa. Ảnh cũ được giữ.";}},()->{save();detail(g);toast(warning[0].isEmpty()?"Đã cập nhật metadata":warning[0]);});}else{detail(g);toast("Đã cập nhật metadata");}}).show();
 }
 void downloadCover(Game g,Metadata.Work w)throws Exception{
  byte[] data=Metadata.http(w.cover,null,8*1024*1024);BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>10000||bounds.outHeight>10000)throw new IOException("Ảnh không hợp lệ");
  File folder=new File(getFilesDir(),"covers");if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Không tạo được thư mục ảnh");File tmp=File.createTempFile("metadata-",".tmp",folder);File target=new File(folder,g.id+".img");try{try(OutputStream out=new FileOutputStream(tmp)){out.write(data);}if(!tmp.renameTo(target))throw new IOException("Không ghi được ảnh");g.cover=target.getPath();}finally{if(tmp.exists())tmp.delete();}
 }
 void bulkMetadata(){ArrayList<Game> candidates=new ArrayList<>();for(Game g:games)if(g.source.isEmpty()&&!g.workId.isEmpty()&&!Metadata.inferredProvider(g.workId).isEmpty())candidates.add(g);if(candidates.isEmpty()){toast("Không có game chưa liên kết với mã tác phẩm đã xác định");return;}new AlertDialog.Builder(this).setTitle("Bổ sung "+candidates.size()+" metadata").setMessage("Chỉ truy vấn mã tác phẩm đã xác định. Giữ thông tin đã chỉnh và ảnh bìa cũ.").setNegativeButton("Hủy",null).setPositiveButton("Bắt đầu",(d,w)->{int[] count={0};task("Đang bổ sung metadata",()->{for(Game g:candidates)try{List<Metadata.Work> r=Metadata.search(Metadata.inferredProvider(g.workId),g.workId);if(r.size()==1){Metadata.Work info=r.get(0);try{info=Metadata.enrich(info);}catch(Exception ignored){}Metadata.apply(g,info,false);if(!GameCover.valid(g.cover)&&!info.cover.isEmpty())try{downloadCover(g,info);}catch(Exception ignored){}count[0]++;}Thread.sleep(350);}catch(Exception ignored){}},()->{save();render();toast("Đã liên kết "+count[0]+" / "+candidates.size()+" game");});}).show();}
 void requestDirectAccess(Uri uri,Game target){if(Build.VERSION.SDK_INT<30){if(uri!=null)requestImportAccess("direct",uri,target);else requestImportAccess("permission",null,null);return;}getPreferences(0).edit().putString("pending-folder",uri==null?"":uri.toString()).putString("pending-relocate",target==null?"":target.id).apply();try{Intent intent=new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName()));startActivityForResult(intent,DIRECT_SETTINGS);}catch(Exception ex){try{startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),DIRECT_SETTINGS);}catch(Exception e){getPreferences(0).edit().remove("pending-folder").remove("pending-relocate").apply();toast("Không mở được quyền tệp");if(uri!=null)copyChoice(uri,target);}}}
 void selectFolder(Uri uri,Game target,boolean afterPermission){try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}File local=DirectFolder.resolve(this,uri);if(DirectFolder.readable(local)){if(target==null)getPreferences(0).edit().putString("scan-root",local.getAbsolutePath()).apply();Map<String,String[]> existing=existingCoverInfo();ArrayList<Game> found=new ArrayList<>();importTask("Nhận diện trực tiếp",p->{p.phase("Quét engine tại thư mục gốc • ASAR chỉ giải nén khi chọn thêm game");GameFolders.scan(Collections.singletonList(local),found,p,importRoot());if(found.isEmpty()&&target!=null)throw new IOException("Không tìm được engine trong thư mục. Hãy kiểm tra tệp khởi chạy hoặc cấu trúc ASAR.");for(Game g:found){ImportProgress.check();inferImportCover(g,existing);}},()->{if(target==null)reviewImport(found);else finishRelocate(target,found);});return;}if(local!=null&&!importAccess()&&!afterPermission){new AlertDialog.Builder(this).setTitle("Chơi trực tiếp, không sao chép").setMessage("Để engine đọc tệp game tại bộ nhớ trong hoặc thẻ nhớ, Android cần quyền Quản lý tất cả tệp. Yuri chỉ quét các thư mục anh chọn. Chế độ sao chép cũng cần quyền ghi vào Download/Yuri VNSVault.").setPositiveButton("Bật quyền đọc trực tiếp",(d,w)->requestDirectAccess(uri,target)).setNeutralButton("Sao chép",(d,w)->copyImport(uri,target,true)).setNegativeButton("Hủy",null).show();return;}copyChoice(uri,target);}
 void copyChoice(Uri uri,Game target){new AlertDialog.Builder(this).setTitle("Không đọc trực tiếp được thư mục").setMessage("Thư mục do Android hoặc nhà cung cấp tệp quản lý. Có thể nhập bằng cách sao chép vào Download/Yuri VNSVault; app sẽ hiện tiến độ và nút Hủy, không thay đổi tệp gốc.").setNegativeButton("Hủy",null).setPositiveButton("Sao chép",(d,w)->copyImport(uri,target,true)).show();}
 void finishRelocate(Game target,List<Game> found){if(found.size()!=1||!target.engine.equals(found.get(0).engine)){toast("Chọn đúng một game có engine trùng mục cũ");return;}Game g=found.get(0);if(g.embeddedExe()&&!Game.canRelinkEmbedded(target,g,games)){toast("EXE này đã liên kết với game khác. Hãy xóa mục trùng khỏi thư viện, không xóa tệp gốc.");return;}target.path=g.path;target.entry=g.entry;target.asar=g.asar;target.linked=g.linked;if(target.cover.isEmpty()||!new File(target.cover).isFile())target.cover=g.cover;save();detail(target);toast("Đã đổi thư mục, giữ ID game và save");}
 interface ImportWork{void run(ImportProgress progress)throws Exception;}
 void importTask(String title,ImportWork work,Runnable done){importTask(title,work,done,()->{});}
 void importTask(String title,ImportWork work,Runnable done,Runnable abort){importTask(title,work,done,abort,null);}
 void importTask(String title,ImportWork work,Runnable done,Runnable abort,java.util.function.Consumer<Exception> onFailure){if(busy){toast("Đang xử lý tác vụ khác");return;}busy=true;ProgressDialog d=new ProgressDialog(this);d.setTitle(title);d.setMessage("Đang chuẩn bị…");d.setCancelable(false);d.setButton(DialogInterface.BUTTON_NEGATIVE,"Hủy",(x,i)->{});d.show();ImportProgress progress=new ImportProgress(message->runOnUiThread(()->{if(d.isShowing())d.setMessage(message);}));boolean[] committed={false};d.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{synchronized(progress){if(committed[0])return;progress.cancelled=true;}d.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);d.setMessage("Đang hủy và dọn tệp tạm…");});new Thread(()->{ImportProgress.CURRENT.set(progress);try{work.run(progress);synchronized(progress){ImportProgress.check();committed[0]=true;}runOnUiThread(()->{busy=false;d.dismiss();done.run();});}catch(Exception e){try{abort.run();}catch(Exception ignored){}boolean cancelled=progress.cancelled||e instanceof InterruptedIOException;runOnUiThread(()->{busy=false;d.dismiss();if(cancelled)toast("Đã hủy. Game gốc không bị thay đổi.");else if(onFailure!=null&&e instanceof ArchivePasswordRequired)onFailure.accept(e);else new AlertDialog.Builder(this).setTitle("Không thể nhập game").setMessage(e.getMessage()==null?e.toString():e.getMessage()).setPositiveButton("OK",null).show();});}finally{ImportProgress.CURRENT.remove();}},"yuri-import").start();}
 // A foreground service owns extraction independently of this Activity.
 // Result delivery/auto-add is performed on the current library instance.
 private Handler importUiHandler;
 private boolean importUiActive,importOpenRequested;
 private ProgressDialog importProgressDialog;
 private String importDialogToken;
 private TextView importBanner;
 private final Runnable importRefresh=()->refreshImportUi();
 private void receiveImportNotification(Intent intent){if(intent!=null&&GameImportService.OPEN.equals(intent.getAction())){importOpenRequested=true;intent.setAction(null);}}
 private Handler importHandler(){if(importUiHandler==null)importUiHandler=new Handler(Looper.getMainLooper());return importUiHandler;}
 private void startImportUi(){importUiActive=true;refreshImportUi();}
 private void pauseImportUi(){
  importUiActive=false;if(importUiHandler!=null)importUiHandler.removeCallbacks(importRefresh);
  if(importDialogToken!=null)GameImportService.background(this,importDialogToken);
  dismissImportProgress();
 }
 @Override protected void onDestroy(){pauseImportUi();super.onDestroy();}
 private void dismissImportProgress(){ProgressDialog old=importProgressDialog;importProgressDialog=null;importDialogToken=null;if(old!=null)try{old.dismiss();}catch(Exception ignored){}}
 private void showImportProgress(String token){
  if(!importUiActive||isFinishing()||isDestroyed())return;
  GameImportService.Snapshot running=GameImportService.snapshot();if(running==null||!running.token.equals(token))return;
  dismissImportProgress();
  ProgressDialog d=new ProgressDialog(this);d.setTitle(running.title);d.setMessage(running.message);
  d.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);d.setMax(100);
  // ImportProgress reports the verified byte percentage in the message.
  // Suppress Android's generic "0/100" and "0%" labels while total is unknown.
  d.setProgressNumberFormat(null);d.setProgressPercentFormat(null);
  d.setIndeterminate(running.percent<0);if(running.percent>=0)d.setProgress(running.percent);d.setCancelable(false);
  d.setButton(DialogInterface.BUTTON_NEGATIVE,"Hủy",(x,i)->{});d.setButton(DialogInterface.BUTTON_NEUTRAL,"Nền",(x,i)->{});d.show();
  importProgressDialog=d;importDialogToken=token;
  d.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{GameImportService.cancel(token);d.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);d.setMessage("Đang hủy và dọn tệp tạm…");});
  d.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{GameImportService.background(this,token);dismissImportProgress();updateImportBanner(GameImportService.snapshot());toast("Đang giải nén nền. Có thể nhập thêm game.");});
  refreshImportUi();
 }
 private void updateImportBanner(GameImportService.Snapshot s){
  if(importBanner==null)return;
  importBanner.setVisibility(s==null?View.GONE:View.VISIBLE);
  if(s!=null)importBanner.setText("⏳ "+s.title+" nền"+(s.percent>=0?" • "+s.percent+"%":"")+(s.waiting>0?" • "+s.waiting+" game chờ":"")+"\n"+s.message.split("\n")[0]);
 }
 private void refreshImportUi(){
  if(!importUiActive||isFinishing()||isDestroyed())return;
  Handler h=importHandler();h.removeCallbacks(importRefresh);
  GameImportService.Snapshot s=GameImportService.snapshot();updateImportBanner(s);
  if(importProgressDialog!=null){
   if(s==null||!s.token.equals(importDialogToken))dismissImportProgress();
   else{importProgressDialog.setMessage(s.message+(s.waiting>0?"\n"+s.waiting+" game đang chờ":""));importProgressDialog.setIndeterminate(s.percent<0);if(s.percent>=0)importProgressDialog.setProgress(s.percent);else importProgressDialog.setProgress(0);importProgressDialog.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(!s.cancelling&&!s.committing);}
  }
  if(importOpenRequested){importOpenRequested=false;if(s!=null&&importProgressDialog==null){showImportProgress(s.token);return;}}
  if(!busy&&!introShowing)consumeImportResults();
  if(GameImportService.snapshot()!=null||!GameImportService.results(this).isEmpty())h.postDelayed(importRefresh,400);
 }
 private int addBackgroundGames(List<Game> found){return registerLibraryCandidates(found,true);}
 private void consumeImportResults(){
  ArrayList<GameImportService.Result> results=GameImportService.results(this);int inserted=0;
  // Process all background successes without opening any review modal.
  for(GameImportService.Result r:results)if("complete".equals(r.kind)&&r.background){
   Game target=r.targetId.isEmpty()?null:find(r.targetId);
   if(!r.targetId.isEmpty()&&target!=null&&r.games.size()==1&&target.engine.equals(r.games.get(0).engine)){
    Game g=r.games.get(0);if(g.embeddedExe()&&!Game.canRelinkEmbedded(target,g,games)){GameImportService.acknowledge(this,r.token);toast("EXE này đã liên kết với game khác. Hãy xóa mục trùng khỏi thư viện, không xóa tệp gốc.");continue;}target.path=g.path;target.entry=g.entry;target.asar=g.asar;target.linked=g.linked;
    if(target.cover.isEmpty()||!new File(target.cover).isFile())target.cover=g.cover;
    save();toast("Đã đổi thư mục game sau khi giải nén.");
   }else if(r.targetId.isEmpty())inserted+=addBackgroundGames(r.games);
   else continue; // an old entry was deleted while the job ran; review below.
   GameImportService.acknowledge(this,r.token);
  }
  if(inserted>0){if("Thư viện".equals(tab)&&detailId==null&&page!=null&&"library".equals(page.getTag()))render();toast("Đã thêm "+inserted+" game vào thư viện.");}
  if(importProgressDialog!=null)return;
  for(GameImportService.Result r:GameImportService.results(this)){
   Game target=r.targetId.isEmpty()?null:find(r.targetId);
   GameImportService.acknowledge(this,r.token);
   if("complete".equals(r.kind)){if(target==null)reviewImport(r.games);else finishRelocate(target,r.games);return;}
   if("cancelled".equals(r.kind)){toast("Đã hủy giải nén. Game gốc được giữ nguyên.");continue;}
   if("password".equals(r.kind)&&r.uri!=null){askArchivePassword(r.uri,target,new ArchivePasswordRequired(r.retry));return;}
   new AlertDialog.Builder(this).setTitle("Không thể nhập game").setMessage(r.message).setPositiveButton("OK",null).show();return;
  }
 }
 void copyImport(Uri uri,Game target,boolean folder){copyImport(uri,target,folder,null);}
 void copyImport(Uri uri,Game target,boolean folder,char[] password){
  if(busy){if(password!=null)Arrays.fill(password,'\0');toast("Đang xử lý tác vụ khác");return;}
  if(!importAccess()){if(password!=null)Arrays.fill(password,'\0');requestImportAccess(folder?"folder":"archive",uri,target);return;}
  if(!folder&&password==null&&FilesUtil.name(this,uri).toLowerCase(Locale.ROOT).endsWith(".asar")){
   File source=DirectFolder.resolve(this,uri);
   if(source!=null&&source.isFile()&&source.canRead()){
    ArrayList<Game> found=new ArrayList<>();Map<String,String[]> existing=existingCoverInfo();
    importTask("Đang đọc ASAR",p->{Game g=Asar.discoverFile(source.getCanonicalFile().getParentFile(),source.getCanonicalFile());if(!source.getName().equalsIgnoreCase("app.asar"))g.title=ImportNames.base(source.getName(),true);inferImportCover(g,existing);found.add(g);},()->{if(target==null)reviewImport(found);else finishRelocate(target,found);});return;
   }
  }
  try{
   GameImportService.Submission job=GameImportService.enqueue(this,uri,target,folder,password);
   if(job.queued){toast("Đã xếp game vào hàng đợi giải nén nền.");refreshImportUi();}
   else {importOpenRequested=true;if(importUiActive)refreshImportUi();}
   if(GameImportService.snapshot()!=null&&"Thư viện".equals(tab)&&detailId==null&&importBanner==null&&page!=null&&"library".equals(page.getTag()))render();
  }catch(Exception e){if(password!=null)Arrays.fill(password,'\0');new AlertDialog.Builder(this).setTitle("Không thể nhập game").setMessage(GameImportService.message(e)).setPositiveButton("OK",null).show();}
 }
 void askArchivePassword(Uri uri,Game target,ArchivePasswordRequired error){
  EditText entry=new EditText(this);entry.setSingleLine(true);
  entry.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
  entry.setHint("Mật khẩu tệp nén");entry.setSaveEnabled(false);entry.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  LinearLayout box=col();box.setPadding(dp(20),dp(8),dp(20),0);box.addView(entry);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(error.retry?"Mật khẩu chưa đúng":"Tệp nén có mật khẩu")
   .setMessage(error.retry?"Mật khẩu không đúng hoặc tệp bị hỏng. Hãy nhập lại.":"Nhập mật khẩu để giải nén. Yuri không lưu mật khẩu.")
   .setView(box).setNegativeButton("Hủy",(d,w)->entry.setText("")).setPositiveButton("Giải nén",null).create();
  dialog.setOnCancelListener(d->entry.setText(""));dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   android.text.Editable value=entry.getText();if(value.length()==0){entry.setError("Nhập mật khẩu");return;}
   char[] chars=new char[value.length()];value.getChars(0,value.length(),chars,0);entry.setText("");dialog.dismiss();copyImport(uri,target,false,chars);
  });
 }

 void translationPage(){ui.add(body,ui.label("Việt hóa",31,TXT,true),0);ui.add(body,ui.label("Chọn tác phẩm để chuẩn bị văn bản, dịch và áp dụng.",14,MUTED,false),7);int n=0;for(Game g:games)if(TranslationCore.supports(g)&&!godotGame(g)){n++;LinearLayout c=listCard(g);c.setOnClickListener(v->openTranslator(g));ui.add(body,c,10);}if(n==0){LinearLayout empty=col();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(20),dp(65),dp(20),0);empty.addView(ui.icon("translate",ACC,52));TextView t=ui.label("Chưa có tác phẩm để dịch",19,TXT,true);t.setGravity(17);ui.add(empty,t,16);TextView d=ui.label("Nhập game RPG Maker, Ren’Py hoặc TyranoScript vào thư viện trước.",14,MUTED,false);d.setGravity(17);ui.add(empty,d,8);ui.add(empty,ui.button("Nhập game","folder",()->addMenu(),true),18);ui.add(body,empty,12);}}
 // Shared by every supported engine in the game-detail help sheet. This is
 // a draft, not a live setting: Hủy/back discards it, Lưu saves it with the
 // other controls. Both runtime and workshop use AssistConfig's pair keys.
 AssistConfig.LanguagePair assistLanguagePair(Game g,LinearLayout panel){
  AssistConfig.LanguagePair pair=new AssistConfig.LanguagePair(this,g);
  final TextView[] sourceChoice={null};
  for(boolean source:new boolean[]{true,false}){
   String title=source?"Ngôn ngữ nguồn":"Ngôn ngữ đích";
   TextView button=ui.button(TranslationLanguage.label(source?pair.from:pair.to)+" ▾",null,()->{},false);
   button.setContentDescription(title);if(source)sourceChoice[0]=button;
   button.setOnClickListener(v->{
    if(AutoTranslationService.runningGame(g)){toast("Hãy dừng tác vụ đang chạy trước khi đổi ngôn ngữ");return;}
    new AlertDialog.Builder(this).setTitle(title)
     .setSingleChoiceItems(TranslationLanguage.choices(source),TranslationLanguage.index(source?pair.from:pair.to,source),(d,w)->{
      if(AutoTranslationService.runningGame(g)){d.dismiss();toast("Hãy dừng tác vụ đang chạy trước khi đổi ngôn ngữ");return;}
      String code=TranslationLanguage.selected(w,source);
      if(source)pair.from=code;else pair.to=code;
      button.setText(TranslationLanguage.label(code)+" ▾");d.dismiss();
     }).setNegativeButton("Hủy",null).show();
   });
   LinearLayout r=row();r.addView(ui.label(title,12,MUTED,true),new LinearLayout.LayoutParams(0,-2,.42f));r.addView(button,new LinearLayout.LayoutParams(0,-2,.58f));ui.add(panel,r,6);
  }
  ui.add(panel,ui.button("Tự động phát hiện ngôn ngữ","translate",()->{
   if(AutoTranslationService.runningGame(g)){toast("Hãy dừng tác vụ đang chạy trước khi đổi ngôn ngữ");return;}
   GameLanguageDetection.show(this,g,pair.to,code->{
    if(AutoTranslationService.runningGame(g)||!TranslationLanguage.explicitPair(code,pair.to)||sourceChoice[0]==null||!sourceChoice[0].isAttachedToWindow())return;
    pair.from=code;sourceChoice[0].setText(TranslationLanguage.label(code)+" ▾");
   });
  },false),6);
  ui.add(panel,ui.label("Từ điển lưu riêng từng cặp ngôn ngữ. Bấm Lưu để áp dụng; Xưởng Việt hóa dùng cùng cặp đã lưu.",12,MUTED,false),4);
  return pair;
 }
 boolean validateAssistPair(Game g,AssistConfig.LanguagePair pair,boolean live,String model){
  String error=pair.validationError(pair.changed(this,g),AutoTranslationService.runningGame(g));
  if(!error.isEmpty()){toast(error);return false;}
  if(live&&yuri.vnsvault.shared.LiveChoices.localModel(model)&&!OfflineModels.supported(OfflineModels.get(model),pair.from,pair.to)){toast("Model GGUF cần cặp ngôn ngữ được hỗ trợ (ví dụ Anh → Việt), không dùng Tự nhận diện.");return false;}
  if(live&&"mlkit".equals(model)&&!TranslationLanguage.mlKitCompatible(pair.from,pair.to)){toast("Cặp ngôn ngữ chưa hỗ trợ ML Kit. Hãy chọn lại.");return false;}
  return true;
 }
 void bindAssistWorkshop(AlertDialog dialog,Game g,AssistConfig.LanguagePair pair){
  dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
   if(pair.changed(this,g)){toast("Bấm Lưu cặp ngôn ngữ trước khi mở Xưởng Việt hóa.");return;}
   dialog.dismiss();openTranslator(g);
  });
 }
 void rpgAssistMenu(Game g){
  final boolean rgss=Game.rgss(g.engine);
  chosen=g;android.content.SharedPreferences p=getSharedPreferences("translation",0);LinearLayout box=col();box.setPadding(dp(16),dp(8),dp(16),dp(12));ScrollView viewport=new ScrollView(this);viewport.addView(box);
  LinearLayout status=ui.panel();status.addView(ui.label(g.engine,16,TXT,true));ui.add(status,ui.label("Việt hóa & Cheat mod · "+(rgss?"mkxp-z":"WebView"),12,MUTED,false),4);ui.add(box,status,0);
  LinearLayout modes=ui.panel();modes.addView(ui.label("Chức năng trong game",16,TXT,true));CheckBox tr=new CheckBox(this);tr.setText("Bật Việt hóa khi chơi");tr.setChecked(AssistConfig.translationEnabled(this,g));ui.add(modes,tr,5);
  CheckBox trainer=new CheckBox(this);trainer.setText("Bật Trainer / Cheat mod");trainer.setChecked(p.getBoolean(g.id+"-trainer",false));ui.add(modes,trainer,4);ui.add(modes,ui.label((rgss?"Bấm icon Yuri":"Bấm menu ☰ hoặc bảng Trainer") +" trong game để chỉnh tiền, vật phẩm, chỉ số và biến được hỗ trợ. Nên sao lưu save trước.",12,MUTED,false),4);ui.add(box,modes,10);
  LinearLayout translate=ui.panel();translate.addView(ui.label("Dịch trực tiếp",16,TXT,true));String[] selected={ModelSettings.gameChoice(this,g)};
  CheckBox live=new CheckBox(this);live.setText("Tự dịch văn bản chưa có bản dịch");live.setChecked(yuri.vnsvault.shared.RpgAssistSettings.live(p,g.id,rgss));ui.add(translate,live,4);
  if(!rgss){if(live.isChecked())tr.setChecked(true);tr.setOnCheckedChangeListener((button,on)->{if(!on)live.setChecked(false);});live.setOnCheckedChangeListener((button,on)->{if(on)tr.setChecked(true);});}
  TextView svc=ui.button(yuri.vnsvault.shared.LiveChoices.label(selected[0])+" ▾","translate",null,false);svc.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Model trực tiếp").setSingleChoiceItems(yuri.vnsvault.shared.LiveChoices.LABELS,yuri.vnsvault.shared.LiveChoices.index(selected[0]),(d,w)->{selected[0]=yuri.vnsvault.shared.LiveChoices.IDS[w];svc.setText(yuri.vnsvault.shared.LiveChoices.label(selected[0])+" ▾");d.dismiss();}).setNegativeButton("Hủy",null).show());ui.add(translate,svc,4);
  AssistConfig.LanguagePair pair=assistLanguagePair(g,translate);
  ui.add(translate,ui.label("Model online có thể gửi văn bản hội thoại tới dịch vụ đã chọn, có thể tính phí. Model offline được kiểm tra khi khởi chạy; nếu thiếu sẽ hỏi tải hay vẫn vào game.",12,MUTED,false),4);ui.add(box,translate,10);
  LinearLayout visual=ui.panel();visual.addView(ui.label("Hiển thị bản dịch",16,TXT,true));Spinner display=new Spinner(this);ArrayAdapter<String> options=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Chỉ bản dịch","Song ngữ","Chỉ bản gốc"});display.setAdapter(options);String mode=p.getString(g.id+"-display","translated");display.setSelection("bilingual".equals(mode)?1:"original".equals(mode)?2:0);ui.add(visual,display,6);
  CheckBox wrap=new CheckBox(this);wrap.setText("Tự xuống dòng");wrap.setChecked(p.getBoolean(g.id+"-wrap",true));ui.add(visual,wrap,4);int wrapValue=Math.max(50,Math.min(100,p.getInt(g.id+"-wrap-width",100)));TextView wrapLabel=ui.label("Độ rộng xuống dòng • "+wrapValue+"%",13,TXT,true);ui.add(visual,wrapLabel,5);SeekBar wrapWidth=new SeekBar(this);wrapWidth.setMax(50);wrapWidth.setProgress(wrapValue-50);wrapWidth.setEnabled(wrap.isChecked());wrap.setOnCheckedChangeListener((v,on)->wrapWidth.setEnabled(on));wrapWidth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int progress,boolean user){wrapLabel.setText("Độ rộng xuống dòng • "+(50+progress)+"%");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});ui.add(visual,wrapWidth,3);TextView scale=ui.label("Cỡ chữ "+Math.round(p.getFloat(g.id+"-font",.92f)*100)+"%",13,TXT,true);ui.add(visual,scale,5);SeekBar size=new SeekBar(this);size.setMax(50);size.setProgress(Math.max(0,Math.min(50,Math.round(p.getFloat(g.id+"-font",.92f)*100)-50)));size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int value,boolean user){scale.setText("Cỡ chữ "+(50+value)+"%");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});ui.add(visual,size,4);ui.add(box,visual,10);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Trợ giúp RPG Maker").setView(viewport).setNegativeButton("Hủy",null).setNeutralButton("Xưởng Việt hóa",(d,w)->openTranslator(g)).setPositiveButton("Lưu",null).create();dlg.show();
  bindAssistWorkshop(dlg,g,pair);
  dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(!validateAssistPair(g,pair,live.isChecked(),selected[0]))return;
   Runnable apply=()->{if(!dlg.isShowing()||isFinishing())return;
    synchronized(AutoTranslationService.class){
     if(!validateAssistPair(g,pair,live.isChecked(),selected[0]))return;
     android.content.SharedPreferences.Editor editor=pair.stage(p.edit(),g);
     yuri.vnsvault.shared.RpgAssistSettings.stage(editor,g.id,rgss,tr.isChecked(),trainer.isChecked(),live.isChecked(),selected[0],new String[]{"translated","bilingual","original"}[display.getSelectedItemPosition()],wrap.isChecked(),(50+size.getProgress())/100f);
     editor.putInt(g.id+"-wrap-width",50+wrapWidth.getProgress()).apply();
    }
    dlg.dismiss();toast("Áp dụng khi mở game");};Runnable verified=apply;if(live.isChecked()&&yuri.vnsvault.shared.LiveChoices.online(selected[0]))new AlertDialog.Builder(this).setTitle("Bật dịch online?").setMessage("Chỉ văn bản cần dịch được gửi đến model đã chọn. Không gửi save, file game hoặc API key cho dịch vụ khác. Dịch có thể phát sinh phí.").setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->verified.run()).show();else verified.run();});
 }
 void renpyAssistMenu(Game g){
  chosen=g;android.content.SharedPreferences p=getSharedPreferences("translation",0);
  LinearLayout box=col();box.setPadding(dp(16),dp(8),dp(16),dp(12));ScrollView viewport=new ScrollView(this);viewport.addView(box);
  LinearLayout status=ui.panel();status.addView(ui.label("Ren’Py",16,TXT,true));ui.add(status,ui.label("Việt hóa & Cheat mod · Plugin Ren’Py",12,MUTED,false),4);ui.add(box,status,0);
  LinearLayout modes=ui.panel();modes.addView(ui.label("Chức năng trong game",16,TXT,true));
  CheckBox tr=new CheckBox(this);tr.setText("Bật Việt hóa khi chơi");tr.setChecked(AssistConfig.translationEnabled(this,g));ui.add(modes,tr,5);
  CheckBox trainer=new CheckBox(this);trainer.setText("Bật Trainer / Cheat mod");trainer.setChecked(p.getBoolean(g.id+"-trainer",false));ui.add(modes,trainer,4);
  ui.add(modes,ui.label("Bấm icon Yuri trong game để chỉnh tiền, vật phẩm, thiện cảm và chỉ số được hỗ trợ. Nên sao lưu save trước.",12,MUTED,false),4);ui.add(box,modes,10);
  LinearLayout translate=ui.panel();translate.addView(ui.label("Dịch trực tiếp",16,TXT,true));
  CheckBox live=new CheckBox(this);live.setText("Tự dịch văn bản chưa có bản dịch");
  live.setChecked(yuri.vnsvault.shared.RenpyAssistSettings.live(p,g.id,tr.isChecked()));ui.add(translate,live,4);
  tr.setOnCheckedChangeListener((button,on)->{if(!on)live.setChecked(false);});
  live.setOnCheckedChangeListener((button,on)->{if(on)tr.setChecked(true);});
  String[] selected={ModelSettings.gameChoice(this,g)};
  TextView svc=ui.button(yuri.vnsvault.shared.LiveChoices.label(selected[0])+" ▾","translate",null,false);
  svc.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Model trực tiếp").setSingleChoiceItems(yuri.vnsvault.shared.LiveChoices.LABELS,yuri.vnsvault.shared.LiveChoices.index(selected[0]),(d,w)->{selected[0]=yuri.vnsvault.shared.LiveChoices.IDS[w];svc.setText(yuri.vnsvault.shared.LiveChoices.label(selected[0])+" ▾");d.dismiss();}).setNegativeButton("Hủy",null).show());ui.add(translate,svc,4);
  AssistConfig.LanguagePair pair=assistLanguagePair(g,translate);
  ui.add(translate,ui.label("Model online có thể gửi văn bản hội thoại tới dịch vụ đã chọn, có thể tính phí. Model offline được kiểm tra khi khởi chạy. Có thể vào game bằng bản dịch đã lưu hoặc văn bản gốc nếu chưa tải. Plugin Ren’Py sử dụng kho ML Kit riêng.",12,MUTED,false),4);ui.add(box,translate,10);
  LinearLayout visual=ui.panel();visual.addView(ui.label("Hiển thị bản dịch",16,TXT,true));ui.add(visual,ui.label("Bản dịch trong khung thoại gốc",14,TXT,true),6);ui.add(visual,ui.label("Ren’Py giữ giao diện, kích thước chữ và bố cục của game. Tắt dịch trực tiếp để chỉ sử dụng bản dịch đã lưu.",12,MUTED,false),4);ui.add(box,visual,10);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Trợ giúp Ren’Py").setView(viewport).setNegativeButton("Hủy",null).setNeutralButton("Xưởng Việt hóa",(d,w)->openTranslator(g)).setPositiveButton("Lưu",null).create();dlg.show();
  bindAssistWorkshop(dlg,g,pair);
  dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(!validateAssistPair(g,pair,live.isChecked(),selected[0]))return;
   Runnable save=()->{if(!dlg.isShowing()||isFinishing())return;
    synchronized(AutoTranslationService.class){
     if(!validateAssistPair(g,pair,live.isChecked(),selected[0]))return;
     yuri.vnsvault.shared.RenpyAssistSettings.stage(pair.stage(p.edit(),g),g.id,tr.isChecked(),trainer.isChecked(),live.isChecked(),selected[0]).apply();
    }
    dlg.dismiss();toast("Áp dụng khi mở game");};
   if(live.isChecked()&&yuri.vnsvault.shared.LiveChoices.online(selected[0])){new AlertDialog.Builder(this).setTitle("Bật dịch online?").setMessage("Chỉ văn bản cần dịch được gửi tới dịch vụ đã chọn. Không gửi save hay file game. Dịch có thể phát sinh phí.").setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->save.run()).show();return;}
   save.run();
  });
 }
 void onsAssistMenu(Game g){engineAssistMenu(g);}
 void easyAssistMenu(Game g){engineAssistMenu(g);}
 void tyranoAssistMenu(Game g){engineAssistMenu(g);}
 /** Keep the game-detail assistance panels visually consistent with RPG Maker.
  * Only show controls actually supported by the selected engine. */
 void engineAssistMenu(Game g){
  final boolean easy=g.engine.equals("RPG Maker 2000/2003"),ons=g.engine.equals("NScripter"),tyrano=g.engine.equals("TyranoScript");
  if(!easy&&!ons&&!tyrano)return;
  final String engine=easy?"EasyRPG":ons?"ONScripter":"TyranoScript";
  final boolean nativeReady=!easy||EasyRpgNative.installed(this);
  chosen=g;android.content.SharedPreferences p=getSharedPreferences("translation",0);
  LinearLayout box=col();box.setPadding(dp(16),dp(8),dp(16),dp(12));ScrollView viewport=new ScrollView(this);viewport.addView(box);
  LinearLayout status=ui.panel();status.addView(ui.label(easy?"RPG Maker 2000/2003":engine,16,TXT,true));
  ui.add(status,ui.label(easy?(nativeReady?"Native ARM64 tích hợp · Không cần APK riêng":"WebAssembly · Chỉ dùng bản dịch đã lưu"):ons?"Native ARM64 · NScripter":"WebView · HTML5 / TyranoScript",12,MUTED,false),4);ui.add(box,status,0);
  LinearLayout modes=ui.panel();modes.addView(ui.label("Chức năng trong game",16,TXT,true));
  CheckBox tr=new CheckBox(this);tr.setText("Bật Việt hóa khi chơi");tr.setChecked(AssistConfig.translationEnabled(this,g));ui.add(modes,tr,5);
  CheckBox trainer=new CheckBox(this);trainer.setText("Bật Trainer / Cheat mod");trainer.setChecked(p.getBoolean(g.id+"-trainer",false));
  if(tyrano){ui.add(modes,trainer,4);ui.add(modes,ui.label("Chỉnh biến được hỗ trợ trong game. Nên sao lưu save trước.",12,MUTED,false),4);}
  else ui.add(modes,ui.label(easy?"Lưu game • Sửa save LCF trong mục Lưu game. Không sửa save khi đang chơi.":"Lưu game • Dùng menu gốc hoặc trình sửa save NScripter.",12,MUTED,false),4);
  ui.add(box,modes,10);
  LinearLayout translate=ui.panel();translate.addView(ui.label("Dịch trực tiếp",16,TXT,true));
  String[] selected={ModelSettings.gameChoice(this,g)};
  CheckBox live=new CheckBox(this);live.setText("Tự dịch văn bản chưa có bản dịch");
  boolean wasLive=easy?EasyNativeBridge.requested(p,g.id):ons?OnsLiveTranslation.requested(p,g.id):p.getBoolean(g.id+"-live",false)&&!p.getBoolean(g.id+"-dictionary-only",false);
  live.setChecked(tr.isChecked()&&nativeReady&&wasLive);live.setEnabled(nativeReady);ui.add(translate,live,4);
  tr.setOnCheckedChangeListener((button,on)->{if(!on)live.setChecked(false);});live.setOnCheckedChangeListener((button,on)->{if(on)tr.setChecked(true);});
  TextView svc=ui.button(yuri.vnsvault.shared.LiveChoices.label(selected[0])+" ▾","translate",null,false);
  svc.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Model trực tiếp").setSingleChoiceItems(yuri.vnsvault.shared.LiveChoices.LABELS,yuri.vnsvault.shared.LiveChoices.index(selected[0]),(d,w)->{selected[0]=yuri.vnsvault.shared.LiveChoices.IDS[w];svc.setText(yuri.vnsvault.shared.LiveChoices.label(selected[0])+" ▾");d.dismiss();}).setNegativeButton("Hủy",null).show());ui.add(translate,svc,4);
  AssistConfig.LanguagePair pair=assistLanguagePair(g,translate);
  ui.add(translate,ui.label(easy?"Ưu tiên bản dịch đã lưu; câu mới chờ tối đa 1,8 giây.":ons?"Ưu tiên từ điển; dịch nền thoại/lựa chọn tương thích UTF-8 Latin.":"Ưu tiên từ điển; dịch trực tiếp thoại/lựa chọn tương thích.",12,MUTED,false),4);
  if(!nativeReady)ui.add(translate,ui.label("Chưa có runtime native; WebAssembly chỉ hỗ trợ bản dịch PO đã lưu.",12,MUTED,false),4);
  ui.add(translate,ui.label("Model online có thể tính phí; offline thiếu model vẫn có thể vào game.",12,MUTED,false),4);ui.add(box,translate,10);
  LinearLayout visual=ui.panel();visual.addView(ui.label("Hiển thị bản dịch",16,TXT,true));
  YuriFonts.Entry current=YuriFonts.selected(this,g);String[] fontId={current==null?"":current.id};boolean[] visualChanged={false};
  String baseFont=easy?"Font mặc định (Noto Sans)":ons?"Font mặc định / Noto Sans khi Việt hóa":"Font gốc của game";
  TextView fontButton=ui.button("Font: "+(current==null?baseFont:current.family),"books",null,false);fontButton.setContentDescription("Chọn font game");
  fontButton.setOnClickListener(v->{
    java.util.List<YuriFonts.Entry> entries=YuriFonts.entries(this);String[] labels=new String[entries.size()+1];labels[0]=baseFont;int checked=0;
    for(int i=0;i<entries.size();i++){labels[i+1]=entries.get(i).label();if(entries.get(i).id.equals(fontId[0]))checked=i+1;}
    new AlertDialog.Builder(this).setTitle("Chọn font").setSingleChoiceItems(labels,checked,(d,w)->{fontId[0]=w==0?"":entries.get(w-1).id;visualChanged[0]=true;fontButton.setText("Font: "+(w==0?baseFont:entries.get(w-1).family));d.dismiss();}).setNegativeButton("Hủy",null).show();
  });
  CheckBox wrap=new CheckBox(this);wrap.setText("Tự xuống dòng hội thoại");wrap.setChecked(p.getBoolean(g.id+"-wrap",true));
  if(easy||tyrano)ui.add(visual,wrap,4);
  int wrapValue=Math.max(50,Math.min(100,p.getInt(g.id+"-wrap-width",100))),fontValue=Math.max(50,Math.min(100,Math.round(p.getFloat(g.id+"-font",.92f)*100)));
  SeekBar wrapWidth=new SeekBar(this),size=new SeekBar(this);wrapWidth.setMax(50);wrapWidth.setProgress(wrapValue-50);wrapWidth.setEnabled(wrap.isChecked());wrapWidth.setContentDescription("Độ rộng xuống dòng");size.setMax(50);size.setProgress(fontValue-50);size.setContentDescription("Cỡ chữ game");
  TextView wrapLabel=ui.label("Độ rộng xuống dòng • "+wrapValue+"%",13,TXT,true),scaleLabel=ui.label("Cỡ chữ • "+fontValue+"%",13,TXT,true);
  wrap.setOnCheckedChangeListener((v,on)->{visualChanged[0]=true;wrapWidth.setEnabled(on);});
  if(tyrano){
    ui.add(visual,wrapLabel,5);ui.add(visual,wrapWidth,3);ui.add(visual,scaleLabel,5);ui.add(visual,size,4);
    wrapWidth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int x,boolean user){wrapLabel.setText("Độ rộng xuống dòng • "+(50+x)+"%");if(user)visualChanged[0]=true;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
    size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int x,boolean user){scaleLabel.setText("Cỡ chữ • "+(50+x)+"%");if(user)visualChanged[0]=true;}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  }
  ui.add(visual,fontButton,6);
  ui.add(visual,ui.label(easy?"Font và xuống dòng áp dụng khi mở lại game.":ons?"Font áp dụng khi mở lại game; có thể chỉnh cỡ chữ trong menu ONScripter lúc chơi.":"Font, cỡ chữ và xuống dòng lưu riêng từng game; chữ dạng ảnh giữ nguyên.",12,MUTED,false),4);ui.add(box,visual,10);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Trợ giúp "+engine).setView(viewport).setNegativeButton("Hủy",null).setNeutralButton("Xưởng Việt hóa",(d,w)->openTranslator(g)).setPositiveButton("Lưu",null).create();dialog.show();
  bindAssistWorkshop(dialog,g,pair);
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(!validateAssistPair(g,pair,live.isChecked(),selected[0]))return;
   Runnable apply=()->{
    if(!dialog.isShowing()||isFinishing())return;
    synchronized(AutoTranslationService.class){
    if(!validateAssistPair(g,pair,live.isChecked(),selected[0]))return;
    if(!fontId[0].isEmpty()&&YuriFonts.byId(this,fontId[0])==null){toast("Font không còn trong thư viện");return;}
    boolean enabled=nativeReady&&live.isChecked(),online=enabled&&yuri.vnsvault.shared.LiveChoices.online(selected[0]);
    android.content.SharedPreferences.Editor edit=ModelSettings.stageGameChoice(pair.stage(p.edit(),g),g,selected[0]).putBoolean(g.id,tr.isChecked()||enabled);
    if(easy||ons){String prefix=g.id+(easy?"-easy":"-ons");edit.putBoolean(prefix+"-live",enabled);if(online)edit.putString(prefix+"-approved",selected[0]);else edit.remove(prefix+"-approved");}
    if(easy)edit.putBoolean(g.id+"-wrap",wrap.isChecked());
    if(tyrano){edit.putBoolean(g.id+"-trainer",trainer.isChecked()).putBoolean(g.id+"-live",enabled).putBoolean(g.id+"-dictionary-only",!enabled);if(enabled)edit.putString(g.id+"-display",yuri.vnsvault.shared.RpgAssistSettings.displayOnEnable(p.getString(g.id+"-display","translated")));if(visualChanged[0])edit.putBoolean(g.id+"-tyrano-appearance",true).putFloat(g.id+"-font",(50+size.getProgress())/100f).putBoolean(g.id+"-wrap",wrap.isChecked()).putInt(g.id+"-wrap-width",50+wrapWidth.getProgress());}
    if(fontId[0].isEmpty())edit.remove(g.id+YuriFonts.KEY).remove(g.id+"-family");else edit.putString(g.id+YuriFonts.KEY,fontId[0]);
    edit.apply();
    }
    dialog.dismiss();toast("Áp dụng khi mở game");
   };
   if(live.isChecked()&&yuri.vnsvault.shared.LiveChoices.online(selected[0]))new AlertDialog.Builder(this).setTitle("Bật dịch online?").setMessage("Chỉ lời thoại an toàn cần dịch được gửi đến model đã chọn. Dịch có thể phát sinh phí.").setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->apply.run()).show();else apply.run();
  });
 }
 void installEasyNative(){new AlertDialog.Builder(this).setTitle("Yuri EasyRPG").setMessage("EasyRPG ARM64 nằm trong Yuri VNSVault; không cần APK bổ sung. Nếu runtime thiếu, cài lại bản Yuri VNSVault đầy đủ từ GitHub Releases.").setNegativeButton("Đóng",null).setPositiveButton("Mở Releases",(d,w)->openSupportLink("https://github.com/chiuaquang/Yuri-VNSVault/releases/latest")).show();}
 void assistMenu(Game g){
  if(godotGame(g)){new AlertDialog.Builder(this).setTitle(Game.engineDisplay(g.engine)).setMessage("Chạy game Godot bằng plugin ARM64 riêng, cần đúng phiên bản và chữ ký Yuri. Godot chỉ hỗ trợ chơi game; chưa hỗ trợ Việt hóa hay Trainer.\n\n"+GODOT_SAVE_NOTE).setNeutralButton("Nhật ký lỗi lần trước",(d,w)->showGodotPreviousLog(g)).setPositiveButton("Đóng",null).show();return;}
  if(Game.WOLF.equals(g.engine)){wolfAssist(g);return;}
  if(Game.rgss(g.engine)||g.engine.startsWith("RPG Maker M")){rpgAssistMenu(g);return;}
  if(g.engine.equals("Ren'Py")){renpyAssistMenu(g);return;}
  if(g.engine.equals("NScripter")){onsAssistMenu(g);return;}
  if(g.engine.equals("RPG Maker 2000/2003")){easyAssistMenu(g);return;}
  if(g.engine.equals("TyranoScript")){tyranoAssistMenu(g);return;}
  chosen=g;android.content.SharedPreferences p=getSharedPreferences("translation",0);LinearLayout l=ui.panel();
  CheckBox tr=new CheckBox(this);tr.setText("Bật bản dịch đã chọn khi chơi");tr.setChecked(AssistConfig.translationEnabled(this,g));ui.add(l,tr,0);
  CheckBox cheat=new CheckBox(this);cheat.setText("Bật Trainer trong game");cheat.setChecked(p.getBoolean(g.id+"-trainer",false));ui.add(l,cheat,0);
  ui.add(l,ui.label("Bật dịch chỉ áp dụng từ điển đã có. Nếu vẫn hiện ngôn ngữ gốc, mở Xưởng Việt hóa để chọn ngôn ngữ và dịch. Trainer dùng cho game một người chơi; hãy sao lưu save trước khi thay đổi giá trị.",12,MUTED,false),7);
  ui.add(l,ui.button("Mở xưởng Việt hóa","translate",()->openTranslator(g),false),10);
  new AlertDialog.Builder(this).setTitle("Trợ giúp trò chơi").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->{p.edit().putBoolean(g.id,tr.isChecked()).putBoolean(g.id+"-trainer",cheat.isChecked()).apply();toast("Áp dụng lần khởi chạy tiếp theo");}).show();
 }

 void runtimePage(){
  LinearLayout title=row();title.addView(ui.label("Quản lý engine",24,TXT,true),new LinearLayout.LayoutParams(0,-2,1));String[][] rows={{"RPG Maker MV / MZ","WebView Android · engine tích hợp","RPG Maker MV","Dịch trực tiếp / từ điển","Trainer MV/MZ"},{"mkxp-z","RPG Maker XP / VX / VX Ace","RPG Maker VX Ace","Dịch RGSS","Trainer RGSS"},{"EasyRPG",EasyRpgNative.installed(this)?"RPG Maker 2000 / 2003 · Native ARM64 tích hợp":"RPG Maker 2000 / 2003 · WebAssembly (dự phòng)","RPG Maker 2000/2003",EasyRpgNative.installed(this)?"Dịch trực tiếp / từ điển":"Bản dịch PO khi mở game","Sửa save LCF"},{"Ren’Py","Native ARM64 · plugin Ren’Py 7.4/7.5/7.7/7.8, 8.0–8.5","Ren'Py","Dịch trực tiếp + từ điển","Trainer biến Ren’Py"},{"TyranoScript","HTML5 / Electron ASAR tương thích","TyranoScript","Dịch trực tiếp / từ điển","Trainer biến số"},{"ONScripter","NScripter · native ARM64","NScripter","Dịch trực tiếp / từ điển UTF-8","Sửa save NS"},{Game.engineDisplay(Game.WOLF),"Native ARM64 · Android 11+ · Đang thử nghiệm",Game.WOLF,"Việt hóa chưa hỗ trợ","Điều khiển ảo · Save WCS"},{Game.engineDisplay(Game.GODOT),"Godot 4.6.3 · Plugin ARM64 · thử nghiệm",Game.GODOT,"Việt hóa chưa hỗ trợ","Chơi cảm ứng · lưu riêng"},{Game.engineDisplay(Game.GODOT47),"Godot 4.7.2 · Plugin ARM64 · thử nghiệm",Game.GODOT47,"Việt hóa chưa hỗ trợ","Chơi cảm ứng · lưu riêng"},{Game.engineDisplay(Game.GODOT3),"Godot 3.6.3 · Plugin ARM64 · thử nghiệm",Game.GODOT3,"Việt hóa chưa hỗ trợ","Chơi cảm ứng · lưu riêng"}};
  int ready=0;for(String[] r:rows)if(RuntimeManager.ready(this,r[2]))ready++;title.addView(ui.badge("Sẵn sàng "+ready+"/"+rows.length,MUTED));ui.add(body,title,0);ui.add(body,ui.label("Cài runtime phù hợp với trò chơi của anh.",13,MUTED,false),5);
  ui.add(body,ui.segments(new String[]{"Tất cả","Đang dùng","Sẵn sàng","Chưa cài"},runtimeFilter,n->{runtimeFilter=n;render();}),13);
  int shown=0;
  for(String[] r:rows){boolean ok=RuntimeManager.ready(this,r[2]);long used=games.stream().filter(g->runtimeMatches(r[2],g.engine)).count();if(runtimeFilter.equals("Đang dùng")&&used==0||runtimeFilter.equals("Sẵn sàng")&&!ok||runtimeFilter.equals("Chưa cài")&&ok)continue;shown++;LinearLayout card=ui.panel();LinearLayout header=row();ImageView ic=ui.icon(ok?"check":"download",ok?ui.green:ui.orange,25);ic.setPadding(dp(8),dp(8),dp(8),dp(8));ic.setBackground(ui.shape(SOFT,10,true));header.addView(ic,new LinearLayout.LayoutParams(dp(42),dp(42)));space(header,12);LinearLayout desc=col();LinearLayout name=row();TextView n=ui.label(r[0],16,TXT,true);n.setMaxLines(2);name.addView(n,new LinearLayout.LayoutParams(0,-2,1));if(used>0){space(name,4);name.addView(ui.badge(used+" game",MUTED));}desc.addView(name);ui.add(desc,ui.label(r[1],12,MUTED,false),4);header.addView(desc,new LinearLayout.LayoutParams(0,-2,1));space(header,6);if(!ok||r[2].equals("RPG Maker 2000/2003")&&!EasyRpgNative.installed(this))header.addView(ui.button("Cài đặt","download",()->{if(r[2].equals("Ren'Py"))installRenpyPlugin();else if(r[2].equals("RPG Maker 2000/2003"))installEasyNative();else if(Game.WOLF.equals(r[2]))wolfUnavailable();else if(Game.GODOT.equals(r[2]))godotUnavailable();else if(Game.GODOT3.equals(r[2]))godot3Unavailable();else if(Game.GODOT47.equals(r[2]))godot47Unavailable();else task("Đang tải "+r[0],()->RuntimeManager.install(this,r[2]),()->{toast("Đã cài runtime");render();});},true));else header.addView(ui.badge("Sẵn sàng",ui.green));card.addView(header);LinearLayout labels=row();labels.setGravity(Gravity.TOP);ui.weight(labels,capability("translate",r[3]),0);ui.weight(labels,capability("sliders",r[4]),6);ui.add(card,labels,12);ui.add(body,card,11);}
  if(shown==0)ui.add(body,ui.label("Không có engine trong bộ lọc này.",13,MUTED,false),18);
  LinearLayout note=ui.panel();ui.add(note,ui.label("Tài nguyên RTP",16,TXT,true),0);ui.add(note,ui.label("XP/VX/VX Ace có thể cần RTP hợp pháp do người dùng cung cấp. Nhập mới vào Download/Yuri VNSVault/RTP nếu có quyền lưu trữ; RTP cũ vẫn dùng được.",13,MUTED,false),6);for(int i=0;i<RtpImporter.LABELS.length;i++){String state=rtpStatus(i);infoLine(note,RtpImporter.LABELS[i],state);}ui.add(note,ui.button("Tải RTP chính thức","download",this::chooseRtpDownload,false),9);ui.add(note,ui.button("Nhập RTP (thư mục / ZIP / EXE)","folder",this::chooseRtpInput,false),9);ui.add(note,ui.label("RPG Maker 2000/2003 (EasyRPG): RTP riêng, không dùng bộ XP/VX/Ace. Giải nén bộ tài nguyên hợp pháp để các thư mục CharSet, ChipSet, System… nằm trực tiếp trong Download/Yuri VNSVault/RTP/EasyRPG hoặc thư mục RTP trong game. Yuri chỉ đọc tài nguyên còn thiếu; không ghi đè game.",12,MUTED,false),10);ui.add(note,ui.button("EasyRPG RTP • nguồn chính thức","download",()->openSupportLink("https://github.com/EasyRPG/RTP"),false),8);ui.add(body,note,16);
 }
 boolean runtimeMatches(String runtime,String engine){if(runtime.startsWith("RPG Maker M"))return engine.startsWith("RPG Maker M");if(Game.rgss(runtime))return Game.rgss(engine);if(runtime.startsWith("Ren'Py"))return engine.startsWith("Ren'Py");return runtime.equals(engine);}
 LinearLayout capability(String icon,String label){LinearLayout r=row();r.setPadding(dp(7),dp(6),dp(7),dp(6));r.setBackground(ui.shape(CARD,6,true));r.addView(ui.icon(icon,MUTED,15));space(r,4);r.addView(ui.label(label,10,MUTED,false),new LinearLayout.LayoutParams(0,-2,1));return r;}
 boolean settingsSubpageOpen=false;
 void settings(){settingsSubpageOpen=false;
  ui.add(body,ui.label("Cài đặt",31,TXT,true),0);
  ui.add(body,ui.label("Cá nhân hóa trải nghiệm chơi và Việt hóa",13,MUTED,false),4);
  LinearLayout brand=ui.panel();LinearLayout badge=row();ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.yuri_brand);logo.setClipToOutline(true);logo.setBackground(ui.shape(SOFT,13,false));badge.addView(logo,new LinearLayout.LayoutParams(dp(58),dp(58)));space(badge,12);LinearLayout names=col();names.addView(ui.label("Yuri VNSVault",20,TXT,true));ui.add(names,ui.label("Phiên bản "+versionName()+" · ARM64",12,MUTED,false),6);badge.addView(names,new LinearLayout.LayoutParams(0,-2,1));badge.addView(ui.badge("GPL-3.0",ui.green));brand.addView(badge);ui.add(body,brand,17);
  settingTitle("CÁ NHÂN HÓA");LinearLayout appearance=ui.panel();String mode=getSharedPreferences("appearance",0).getString("mode","Sáng");settingRow(appearance,"photo","Chủ đề",mode+" · Sáng, tối hoặc hệ thống",()->new AlertDialog.Builder(this).setTitle("Chủ đề").setItems(new String[]{"Sáng","Tối","Hệ thống"},(d,w)->{getSharedPreferences("appearance",0).edit().putString("mode",new String[]{"Sáng","Tối","Hệ thống"}[w]).apply();recreate();}).show());ui.divider(appearance);LinearLayout privacyRow=row();privacyRow.addView(ui.icon("eye",MUTED,23));space(privacyRow,12);LinearLayout privateText=col();privateText.addView(ui.label("Ẩn ảnh bìa riêng tư",15,TXT,true));ui.add(privateText,ui.label("Ẩn hình trò chơi trong thư viện",12,MUTED,false),4);privacyRow.addView(privateText,new LinearLayout.LayoutParams(0,-2,1));Switch sw=new Switch(this);sw.setChecked(privacy);sw.setOnCheckedChangeListener((x,v)->{privacy=v;saveView();});privacyRow.addView(sw);appearance.addView(privacyRow);ui.add(body,appearance,8);
  settingTitle("VIỆT HÓA & AI");LinearLayout models=ui.panel();settingRow(models,"sparkle","Models","Đổi model dịch, quản lý API key và dịch ngoại tuyến",this::showModels);ui.divider(models);settingRow(models,"books","Fonts","Font tiếng Việt · Nhập TTF/OTF và chọn cho từng game",this::showFonts);ui.add(body,models,8);
  settingTitle("PLUGIN");LinearLayout plugin=ui.panel();settingRow(plugin,"sliders","Plugin Renpy","Quản lý runtime và lựa chọn riêng cho mỗi trò chơi",this::showPluginRenpy);ui.add(body,plugin,8);
  settingTitle("DỮ LIỆU & BỘ NHỚ");LinearLayout storage=ui.panel();settingRow(storage,"folder","Thư mục nhập game",importRoot().getAbsolutePath(),()->new AlertDialog.Builder(this).setTitle("Vị trí game").setMessage(importRoot().getAbsolutePath()+"\n\nGame nhập ZIP/7z/RAR/APK/ASAR hoặc sao chép được lưu ở đây. EXE Godot được liên kết trực tiếp, giữ nguyên tệp gốc. Liên kết nhanh giữ nguyên vị trí gốc; ASAR được giải nén thành bản riêng ở đây.").setPositiveButton("OK",null).show());ui.divider(storage);settingRow(storage,"save","Thư mục riêng cũ",volume.getAbsolutePath(),()->{File[] dirs=getExternalFilesDirs(null);ArrayList<File> options=new ArrayList<>();options.add(getFilesDir());for(File f:dirs)if(f!=null)options.add(f);String[] labels=new String[options.size()];for(int i=0;i<labels.length;i++)labels[i]=(i==0?"Bộ nhớ riêng":i==1?"Bộ nhớ trong":"Thẻ SD / bộ nhớ ngoài")+"\n"+options.get(i).getPath();new AlertDialog.Builder(this).setTitle("Chọn thư mục riêng cũ").setItems(labels,(d,w)->{volume=options.get(w);getPreferences(0).edit().putString("volume",volume.getPath()).apply();render();}).show();});ui.divider(storage);settingRow(storage,"check","Quyền truy cập bộ nhớ",importAccess()?"Đã cấp quyền":"Chưa cấp quyền",()->{if(!importAccess())requestImportAccess("permission",null,null);else toast("Đã cấp quyền");});ui.add(body,storage,8);
  settingTitle("TRỢ GIÚP & HỖ TRỢ");LinearLayout help=ui.panel();settingRow(help,"books","Hướng dẫn sử dụng","Từ cài đặt, nhập game đến dịch và Models",this::showUsageGuide);ui.divider(help);settingRow(help,"mail","Liên hệ tôi","Gmail · YouTube · GitHub",this::showContact);ui.divider(help);settingRow(help,"bug","Báo lỗi","Cách tạo issue và mẫu báo lỗi",this::showBugReport);ui.add(body,help,8);
  settingTitle("THÔNG TIN");LinearLayout about=ui.panel();settingRow(about,"sparkle","Giới thiệu ứng dụng","Yuri VNSVault · yuri.vnsvault.vn",()->showIntroduction(false));ui.divider(about);settingRow(about,"download","Thông tin cập nhật","Lịch sử tất cả phiên bản · GitHub Releases",this::showUpdateInfo);ui.divider(about);settingRow(about,"link","Mã nguồn & giấy phép","GPL-3.0 · Tsumigeya, TrRPG và Tyranor-Next (tham khảo thiết kế)",()->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/chiuaquang/Yuri-VNSVault"))));ui.add(body,about,8);
 }
 void showFonts(){
  supportPage("Fonts","Chọn riêng cho RPG Maker MV/MZ/XP/VX/VX Ace và Ren’Py. Không ghi đè tệp gốc của game.");
  LinearLayout list=ui.panel();ui.add(list,ui.label("Thư viện font",18,TXT,true),0);
  ui.add(list,ui.button("Nhập font TTF / OTF","folder",()->pick(FONT_IMPORT),false),8);
  for(YuriFonts.Entry e:YuriFonts.entries(this)){
   ui.divider(list);TextView name=ui.label(e.label(),13,TXT,true);ui.add(list,name,7);
   TextView sample=ui.label(YuriFonts.SAMPLE,17,TXT,false);sample.setTypeface(YuriFonts.preview(this,e));ui.add(list,sample,4);
   if(e.asset==null)ui.add(list,ui.button("Xóa font","trash",()->new AlertDialog.Builder(this).setTitle("Xóa "+e.family+"?").setMessage("Các game dùng font này sẽ trở về font gốc khi mở lại. Không xóa font trong thư mục game.").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(d,w)->{YuriFonts.remove(this,e);showFonts();}).show(),false),4);
  }
  ui.add(list,ui.label("Noto Sans / Noto Serif • SIL Open Font License 1.1. Font nhập giới hạn 12 MB; font thiếu ký tự Việt có thể hiện ô vuông.",12,MUTED,false),10);
  ui.add(body,list,12);LinearLayout choices=ui.panel();ui.add(choices,ui.label("Font từng trò chơi",18,TXT,true),0);int n=0;
  for(Game g:games){if(!YuriFonts.supported(g))continue;if(n++>0)ui.divider(choices);settingRow(choices,"books",privacy?"Game riêng tư":g.title,YuriFonts.label(this,g),()->YuriFonts.choose(this,g,this::showFonts));}
  if(n==0)ui.add(choices,ui.label("Hãy nhập game để lựa chọn font.",13,MUTED,false),7);ui.add(body,choices,10);
 }
 void settingTitle(String label){ui.add(body,ui.label(label,12,MUTED,true),21);}
 void settingRow(LinearLayout parent,String icon,String title,String desc,Runnable action){LinearLayout r=row();r.setPadding(0,dp(5),0,dp(5));r.setMinimumHeight(dp(53));LinearLayout box=col();box.setGravity(Gravity.CENTER);box.setBackground(ui.shape(SOFT,10,false));box.addView(ui.icon(icon,TXT,22));r.addView(box,new LinearLayout.LayoutParams(dp(40),dp(40)));space(r,12);LinearLayout copy=col();copy.addView(ui.label(title,15,TXT,true));ui.add(copy,ui.label(desc,12,MUTED,false),5);r.addView(copy,new LinearLayout.LayoutParams(0,-2,1));space(r,8);r.addView(ui.icon("chevron",MUTED,18));r.setBackground(ui.actionBg(CARD,10,false));r.setOnClickListener(v->action.run());parent.addView(r);}
 void supportPage(String title,String subtitle){settingsSubpageOpen=true;body.removeAllViews();scroll.scrollTo(0,0);LinearLayout heading=row();heading.addView(ui.iconButton("back","Quay về Cài đặt",this::render,false));space(heading,10);TextView name=ui.label(title,25,TXT,true);heading.addView(name,new LinearLayout.LayoutParams(0,-2,1));body.addView(heading);ui.add(body,ui.label(subtitle,13,MUTED,false),8);}
 void showUpdateInfo(){
  final String installed=versionName();
  supportPage("Thông tin cập nhật","Yuri VNSVault · Nhật ký phát triển");
  List<yuri.vnsvault.shared.ReleaseHistory.Entry> entries;
  try(Reader notes=new InputStreamReader(getAssets().open("Ver.md"),java.nio.charset.StandardCharsets.UTF_8)){entries=yuri.vnsvault.shared.ReleaseHistory.read(notes);}
  catch(IOException e){entries=Collections.emptyList();}
  LinearLayout hero=ui.panel();hero.setPadding(dp(18),dp(18),dp(18),dp(18));
  LinearLayout branding=row();ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.yuri_brand);logo.setBackground(ui.shape(SOFT,13,false));logo.setClipToOutline(true);branding.addView(logo,new LinearLayout.LayoutParams(dp(58),dp(58)));space(branding,14);
  LinearLayout version=col();version.addView(ui.badge("PHIÊN BẢN ĐANG DÙNG",ui.green),new LinearLayout.LayoutParams(-2,-2));ui.add(version,ui.label("v"+installed,30,TXT,true),7);branding.addView(version,new LinearLayout.LayoutParams(0,-2,1));hero.addView(branding);
  ui.divider(hero);ui.add(hero,ui.label("Lịch sử cập nhật được lưu trong ứng dụng, có thể đọc khi ngoại tuyến.",13,MUTED,false),0);
  ui.add(hero,ui.button("Kiểm tra bản cập nhật","download",()->releaseNotice().check(true),true),14);
  ui.add(hero,ui.button("Tất cả bản phát hành trên GitHub","link",()->openSupportLink(SupportInfo.GITHUB+"/releases"),false),8);
  LinearLayout checkRow=row();checkRow.addView(ui.label("Tự kiểm tra khi mở Yuri",14,TXT,true),new LinearLayout.LayoutParams(0,-2,1));
  Switch autoUpdate=new Switch(this);autoUpdate.setChecked(releaseNotice().automatic());autoUpdate.setOnCheckedChangeListener((v,enabled)->releaseNotice().setAutomatic(enabled));checkRow.addView(autoUpdate);ui.add(hero,checkRow,12);
  LinearLayout bgCheckRow=row();bgCheckRow.addView(ui.label("Thông báo nổi khi thoát Yuri",14,TXT,true),new LinearLayout.LayoutParams(0,-2,1));
  Switch bgUpdate=new Switch(this);bgUpdate.setChecked(releaseNotice().background()&&UpdateNotificationJob.notificationsAllowed(this));bgUpdate.setOnCheckedChangeListener((v,enabled)->releaseNotice().setBackground(enabled));bgCheckRow.addView(bgUpdate);ui.add(hero,bgCheckRow,9);
  ui.add(hero,ui.label("Mở Yuri: kiểm tra ngay và lặp khoảng 10 phút khi đang dùng. Khi thoát: kiểm tra khoảng 15 phút (Android có thể trì hoãn). Không tự cài APK.",12,MUTED,false),5);ui.add(body,hero,16);
  if(entries.isEmpty()){ui.add(body,ui.label("Chưa đọc được lịch sử đi kèm APK. Xem các phiên bản chính thức trên GitHub.",14,MUTED,false),14);return;}
  LinearLayout listHeader=row();listHeader.addView(ui.label("Lịch sử phiên bản",19,TXT,true),new LinearLayout.LayoutParams(0,-2,1));listHeader.addView(ui.badge(entries.size()+" phiên bản",MUTED));ui.add(body,listHeader,22);
  ui.add(body,ui.label("Từ mới nhất đến cũ nhất · Chạm để xem chi tiết",12,MUTED,false),6);
  final ArrayList<TextView> details=new ArrayList<>(), indicators=new ArrayList<>();final ArrayList<View> headings=new ArrayList<>();final ArrayList<String> titles=new ArrayList<>();
  TextView toggle=ui.button("Mở tất cả phiên bản","list",null,false);ui.add(body,toggle,10);
  LinearLayout history=ui.panel();history.setPadding(dp(12),dp(5),dp(12),dp(5));
  boolean hasCurrent=false;for(yuri.vnsvault.shared.ReleaseHistory.Entry entry:entries)if(entry.version.equals(installed))hasCurrent=true;
  for(int i=0;i<entries.size();i++){
   yuri.vnsvault.shared.ReleaseHistory.Entry entry=entries.get(i);boolean current=entry.version.equals(installed),expanded=current||!hasCurrent&&i==0;
   if(i>0)ui.divider(history);
   LinearLayout heading=row();heading.setMinimumHeight(dp(66));heading.setPadding(dp(4),dp(6),dp(4),dp(6));heading.setBackground(ui.actionBg(CARD,9,false));heading.setFocusable(true);
   LinearLayout marker=col();marker.setGravity(Gravity.CENTER);marker.setBackground(ui.shape(current?ui.accentSoft:SOFT,11,false));marker.addView(ui.icon(current?"check":"clock",current?ui.accent:MUTED,22));heading.addView(marker,new LinearLayout.LayoutParams(dp(42),dp(42)));space(heading,12);
   LinearLayout words=col();LinearLayout versionRow=row();versionRow.addView(ui.label("v"+entry.version,16,TXT,true));if(current){space(versionRow,7);versionRow.addView(ui.badge("Đang dùng",ui.green));}words.addView(versionRow);
   if(!entry.subtitle.isEmpty())ui.add(words,ui.label(entry.subtitle,13,MUTED,false),5);
   heading.addView(words,new LinearLayout.LayoutParams(0,-2,1));space(heading,8);
   TextView indicator=ui.label(expanded?"▴":"▾",20,MUTED,true);heading.addView(indicator);history.addView(heading);
   TextView notes=ui.label(entry.details,14,TXT,false);notes.setLineSpacing(dp(5),1);notes.setPadding(dp(12),dp(12),dp(12),dp(12));notes.setBackground(ui.shape(SOFT,10,false));notes.setVisibility(expanded?View.VISIBLE:View.GONE);ui.add(history,notes,5);details.add(notes);indicators.add(indicator);headings.add(heading);titles.add(entry.title);
   heading.setOnClickListener(v->{boolean show=notes.getVisibility()!=View.VISIBLE;notes.setVisibility(show?View.VISIBLE:View.GONE);indicator.setText(show?"▴":"▾");heading.setContentDescription(entry.title+(show?" · Thu gọn":" · Xem chi tiết"));boolean all=true;for(TextView t:details)if(t.getVisibility()!=View.VISIBLE){all=false;break;}toggle.setText(all?"Thu gọn tất cả":"Mở tất cả phiên bản");});
   heading.setContentDescription(entry.title+(expanded?" · Thu gọn":" · Xem chi tiết"));
  }
  ui.add(body,history,10);
  toggle.setOnClickListener(v->{boolean all=true;for(TextView t:details)if(t.getVisibility()!=View.VISIBLE){all=false;break;}boolean show=!all;for(int i=0;i<details.size();i++){details.get(i).setVisibility(show?View.VISIBLE:View.GONE);indicators.get(i).setText(show?"▴":"▾");headings.get(i).setContentDescription(titles.get(i)+(show?" · Thu gọn":" · Xem chi tiết"));}toggle.setText(show?"Thu gọn tất cả":"Mở tất cả phiên bản");});
 }
 void showUsageGuide(){
  supportPage("Hướng dẫn sử dụng","Bắt đầu từ cơ bản · Hướng dẫn đầy đủ từng bước");
  LinearLayout intro=ui.panel();intro.addView(ui.label("Mới sử dụng Yuri VNSVault?",18,TXT,true));ui.add(intro,ui.label("Đọc theo thứ tự hoặc chạm vào chủ đề cần tìm. Hướng dẫn có thể đọc ngoại tuyến.",13,MUTED,false),7);ui.add(body,intro,14);
  for(int i=0;i<SupportInfo.GUIDE.length;i++){String[] section=SupportInfo.GUIDE[i];LinearLayout card=ui.panel();LinearLayout heading=row();heading.addView(ui.icon(section[0],TXT,23));space(heading,11);LinearLayout words=col();words.addView(ui.label(section[1],16,TXT,true));ui.add(words,ui.label(section[2],12,MUTED,false),4);heading.addView(words,new LinearLayout.LayoutParams(0,-2,1));space(heading,6);TextView indicator=ui.label(i==0?"−":"+",22,MUTED,true);heading.addView(indicator);heading.setMinimumHeight(dp(48));heading.setBackground(ui.actionBg(CARD,8,false));card.addView(heading);TextView details=ui.label(section[3],14,TXT,false);details.setLineSpacing(dp(5),1);details.setVisibility(i==0?View.VISIBLE:View.GONE);ui.add(card,details,12);heading.setFocusable(true);heading.setOnClickListener(v->{boolean open=details.getVisibility()!=View.VISIBLE;details.setVisibility(open?View.VISIBLE:View.GONE);indicator.setText(open?"−":"+");});ui.add(body,card,9);}
  ui.add(body,ui.button("Báo lỗi nếu vẫn cần trợ giúp","bug",this::showBugReport,false),15);
 }
 void openSupportLink(String url){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException ex){copySupportText("Liên kết",url);toast("Không có ứng dụng mở liên kết. Đã sao chép địa chỉ.");}}
 void copySupportText(String label,String value){android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);if(cm!=null){cm.setPrimaryClip(ClipData.newPlainText(label,value));toast("Đã sao chép "+label);}}
 void showContact(){supportPage("Liên hệ tôi","KIRITO Bin · Nhà phát triển Yuri VNSVault");
  LinearLayout card=ui.panel();settingRow(card,"mail","Gmail",SupportInfo.EMAIL,()->{try{startActivity(new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:"+SupportInfo.EMAIL)));}catch(ActivityNotFoundException e){copySupportText("Gmail",SupportInfo.EMAIL);}});ui.divider(card);settingRow(card,"video","Kênh YouTube","@kiyu-uq8xt",()->openSupportLink(SupportInfo.YOUTUBE));ui.divider(card);settingRow(card,"link","GitHub","chiuaquang/Yuri-VNSVault",()->openSupportLink(SupportInfo.GITHUB));ui.add(body,card,16);ui.add(body,ui.button("Sao chép địa chỉ Gmail","mail",()->copySupportText("Gmail",SupportInfo.EMAIL),false),10);ui.add(body,ui.button("Hướng dẫn báo lỗi","bug",this::showBugReport,false),8);
 }
 void showBugReport(){supportPage("Báo lỗi","GitHub Issues · Giúp nhà phát triển tái hiện lỗi");
  LinearLayout instructions=ui.panel();instructions.addView(ui.label("Cách gửi báo lỗi",18,TXT,true));TextView steps=ui.label("1. Bấm Mở GitHub Issues bên dưới; đăng nhập GitHub nếu cần.\n2. Tìm xem vấn đề đã được báo chưa. Nếu chưa, chọn New issue.\n3. Đặt tiêu đề ngắn, ví dụ: [MV] Không vào được game khi liên kết nhanh.\n4. Bấm Sao chép mẫu báo lỗi, dán vào nội dung và điền các mục. Mô tả từng bước để tái hiện, kết quả mong đợi và lỗi thực tế.\n5. Đính kèm ảnh hoặc log lỗi đã che thông tin riêng tư rồi bấm Submit new issue.",14,TXT,false);steps.setLineSpacing(dp(5),1);ui.add(instructions,steps,12);
  ui.add(instructions,ui.label("Không đăng API key, mật khẩu, dữ liệu cá nhân, file game thương mại hoặc save lên issue công khai.",13,ui.orange,true),12);ui.add(body,instructions,16);
  String template=SupportInfo.issueTemplate(versionName(),Build.VERSION.RELEASE);LinearLayout report=ui.panel();report.addView(ui.label("Mẫu báo lỗi",16,TXT,true));TextView preview=ui.label(template,12,MUTED,false);preview.setLineSpacing(dp(2),1);ui.add(report,preview,9);ui.add(report,ui.button("Sao chép mẫu báo lỗi","save",()->copySupportText("mẫu báo lỗi",template),false),10);ui.add(body,report,10);ui.add(body,ui.button("Mở GitHub Issues","link",()->openSupportLink(SupportInfo.ISSUES),true),12);ui.add(body,ui.button("Tạo issue mới","bug",()->openSupportLink(SupportInfo.ISSUES+"/new"),false),8);
 }
 void showModels(){settingsSubpageOpen=true;body.removeAllViews();scroll.scrollTo(0,0);LinearLayout heading=row();heading.addView(ui.iconButton("back","Cài đặt",()->render(),false));space(heading,10);heading.addView(ui.label("Models",27,TXT,true));body.addView(heading);ui.add(body,ui.label("Công cụ dịch mặc định và cấu hình dùng chung",13,MUTED,false),8);
  settingTitle("KIỂM TRA DỊCH");LinearLayout probe=ui.panel();settingRow(probe,"check","Dịch thử / Kiểm tra model","Kiểm tra dịch thật · xem kết quả và thời gian · không sửa game",()->ModelProbeUi.show(this,ModelSettings.defaultChoice(this,false)));ui.add(body,probe,8);
  settingTitle("DỊCH TRỰC TIẾP MẶC ĐỊNH");LinearLayout defaults=ui.panel();settingRow(defaults,"game","RPG Maker MV/MZ · XP/VX/VX Ace",yuri.vnsvault.shared.LiveChoices.label(ModelSettings.defaultChoice(this,false)),()->defaultModel(false));ui.divider(defaults);settingRow(defaults,"books","Ren’Py",yuri.vnsvault.shared.LiveChoices.label(ModelSettings.defaultChoice(this,true)),()->defaultModel(true));ui.add(body,defaults,8);
  settingTitle("MIỄN PHÍ & NGOẠI TUYẾN");LinearLayout free=ui.panel();settingRow(free,"chip","Google ML Kit","Tải model ngôn ngữ · dịch tại máy · Dịch thử",this::mlKitMenu);ui.divider(free);settingRow(free,"chip","Zhiyi Translator 0.5B Q4",OfflineModelUi.label(OfflineModels.ZHIYI),()->OfflineModelUi.show(this,OfflineModels.ZHIYI,this::showModels));ui.divider(free);settingRow(free,"chip","Lingva Buslik 0.8B Q4",OfflineModelUi.label(OfflineModels.LINGVA),()->OfflineModelUi.show(this,OfflineModels.LINGVA,this::showModels));ui.divider(free);settingRow(free,"sparkle","Index-Translate","2B · 9B · 35B-A3B, API của Bilibili · Dịch thử",this::indexModelMenu);ui.divider(free);settingRow(free,"translate","Google Free","API không chính thức · có thể bị giới hạn · Dịch thử",this::googleFreeMenu);ui.divider(free);settingRow(free,"translate","Bing Free (thử nghiệm)","Bing Web · không cần key · Dịch thử",()->ModelProbeUi.show(this,"bing"));ui.add(body,free,8);
  settingTitle("API & MODELS TÙY CHỈNH");LinearLayout paid=ui.panel();String[] ids={"ai","cloud","deepl","deeplx"},labels={"AI / LLM","Google Cloud Translation","DeepL API","DeepLX"},descs={"OpenAI, DeepSeek, Gemini hoặc endpoint riêng","API chính thức · có thể tính phí","API chính thức · kiểm tra hỗ trợ ngôn ngữ","Máy chủ tương thích DeepLX"};for(int i=0;i<ids.length;i++){if(i>0)ui.divider(paid);final String id=ids[i],name=labels[i];String desc=descs[i];try{ModelSettings.Profile profile=ModelSettings.get(this,id);desc+=" · "+profile.keys.size()+" key";if(id.equals("ai"))desc+=" · "+profile.model;}catch(Exception ex){desc+=" · Cần nhập lại key";}settingRow(paid,"gear",name,desc+" · Dịch thử",()->editModel(id,name));}ui.add(body,paid,8);
  settingTitle("QUY TẮC DỊCH AI");LinearLayout rules=ui.panel();settingRow(rules,"translate","Prompt dịch · AGENT.md","Quy tắc chung cho AI / LLM và Index-Translate",()->editTranslationRules(null));ui.add(body,rules,8);
  LinearLayout note=ui.panel();note.addView(ui.label("Riêng tư & hạn mức",15,TXT,true));ui.add(note,ui.label("API key lưu mã hóa trên điện thoại. Mỗi key một dòng; tự chuyển key khi dịch vụ báo hết hạn mức. Không chuyển key để vượt giới hạn tốc độ tạm thời. Dịch vụ trả phí có thể phát sinh phí.",12,MUTED,false),7);ui.add(body,note,16);
 }
 /** Open each provider's real translation test directly without changing the default model. */
 void mlKitMenu(){
  new AlertDialog.Builder(this).setTitle("Google ML Kit").setMessage("Dịch trên thiết bị. Tải đủ model ngôn ngữ trước để dùng ngoại tuyến. Kiểm tra thực tế không gửi văn bản lên mạng.")
   .setPositiveButton("Dịch thử",(d,w)->ModelProbeUi.show(this,"mlkit"))
   .setNeutralButton("Quản lý model",(d,w)->offlineModels()).setNegativeButton("Đóng",null).show();
 }
 void indexModelMenu(){
  final String[] choices={"index2","index9","index35"};
  new AlertDialog.Builder(this).setTitle("Index-Translate").setItems(new String[]{"2B","9B","35B-A3B"},(d,w)->{
   String choice=choices[w];
   new AlertDialog.Builder(this).setTitle(yuri.vnsvault.shared.LiveChoices.label(choice)).setMessage("Kiểm tra dịch thật bằng API đã chọn hoặc đặt model mặc định khi chơi. Chỉ văn bản thử được gửi khi bắt đầu dịch.")
    .setPositiveButton("Dịch thử",(x,k)->ModelProbeUi.show(this,choice))
    .setNeutralButton("Đặt mặc định",(x,k)->new AlertDialog.Builder(this).setTitle("Đặt mặc định cho").setItems(new String[]{"RPG Maker MV/MZ","Ren’Py"},(di,i)->{ModelSettings.setDefault(this,i==1,choice);showModels();}).setNegativeButton("Hủy",null).show())
    .setNegativeButton("Quay lại",(x,k)->indexModelMenu()).show();
  }).setNegativeButton("Đóng",null).show();
 }
 void googleFreeMenu(){
  new AlertDialog.Builder(this).setTitle("Google Free").setMessage("Không cần API key. Nếu dịch vụ giới hạn truy cập, hãy sử dụng ML Kit, Index-Translate hoặc API chính thức. Dịch thử gửi riêng văn bản mẫu tới Google Free.")
   .setPositiveButton("Dịch thử",(d,w)->ModelProbeUi.show(this,"google")).setNegativeButton("Đóng",null).show();
 }
 /** No implicit save and no use of draft credentials. The existing model form stays open. */
 void testSavedModel(String id,ModelSettings.Profile saved,EditText endpoint,EditText model,EditText keys){
  boolean dirty=!endpoint.getText().toString().trim().equals(saved.endpoint)||!model.getText().toString().trim().equals(saved.model)||!keys.getText().toString().trim().isEmpty();
  if(!dirty){ModelProbeUi.show(this,id);return;}
  new AlertDialog.Builder(this).setTitle("Cấu hình chưa lưu").setMessage("Dịch thử chỉ sử dụng endpoint, model và API key đã lưu. Thay đổi đang nhập sẽ không được dùng hay tự động lưu. Nếu muốn thử cấu hình mới, hãy quay lại và bấm Lưu trước.")
   .setNegativeButton("Quay lại",null).setPositiveButton("Thử bản đã lưu",(d,w)->ModelProbeUi.show(this,id)).show();
 }
 void defaultModel(boolean renpy){new AlertDialog.Builder(this).setTitle(renpy?"Model Ren’Py":"Model RPG Maker").setSingleChoiceItems(renpy?Arrays.copyOf(yuri.vnsvault.shared.LiveChoices.LABELS,yuri.vnsvault.shared.LiveChoices.LABELS.length-1):yuri.vnsvault.shared.LiveChoices.LABELS,yuri.vnsvault.shared.LiveChoices.index(ModelSettings.defaultChoice(this,renpy)),(d,w)->{ModelSettings.setDefault(this,renpy,yuri.vnsvault.shared.LiveChoices.IDS[w]);d.dismiss();showModels();}).setNegativeButton("Hủy",null).show();}
 void editModel(String id,String name){ModelSettings.Profile p;try{p=ModelSettings.get(this,id);}catch(Exception ex){p=new ModelSettings.Profile(ModelSettings.defaultEndpoint(id),"ai".equals(id)?"gpt-4o-mini":"",Collections.emptyList());}final ModelSettings.Profile old=p;LinearLayout form=col();form.setPadding(dp(18),dp(8),dp(18),dp(10));EditText endpoint=new EditText(this);endpoint.setSingleLine(false);endpoint.setText(p.endpoint);endpoint.setHint("HTTPS endpoint");if(id.equals("cloud"))endpoint.setEnabled(false);EditText model=new EditText(this);model.setSingleLine(true);model.setText(p.model);model.setHint("Tên model");if(id.equals("ai"))ui.add(form,ui.button("Chọn nhà cung cấp","sliders",()->new AlertDialog.Builder(this).setItems(new String[]{"OpenAI","DeepSeek","Gemini","Local / tùy chỉnh"},(d,w)->{endpoint.setText(new String[]{"https://api.openai.com/v1","https://api.deepseek.com/v1","https://generativelanguage.googleapis.com/v1beta/openai","http://127.0.0.1:11434/v1"}[w]);model.setText(new String[]{"gpt-4o-mini","deepseek-chat","gemini-2.5-flash","local-model"}[w]);}).show(),false),0);ui.add(form,ui.label("Endpoint",12,MUTED,true),10);ui.add(form,endpoint,4);if(id.equals("ai")){ui.add(form,ui.label("Model",12,MUTED,true),10);ui.add(form,model,4);}EditText keys=new EditText(this);keys.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);keys.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());keys.setMinLines(3);keys.setHint("Mỗi API key một dòng");ui.add(form,ui.label(p.keys.size()+" API key đã lưu · để trống để giữ nguyên",12,MUTED,true),12);ui.add(form,keys,4);CheckBox append=new CheckBox(this);append.setText("Thêm vào các key đã lưu");append.setChecked(true);form.addView(append);LinearLayout testActions=ui.panel();
  ui.add(testActions,ui.button("Dịch thử","check",()->testSavedModel(id,old,endpoint,model,keys),true),0);
  ui.add(testActions,ui.label("Dùng cấu hình đã lưu. Lưu thay đổi trước nếu muốn thử endpoint, model hoặc key mới. API có thể phát sinh phí.",12,MUTED,false),6);
  form.addView(testActions,0,new LinearLayout.LayoutParams(-1,-2));
  if(id.equals("ai")){ui.add(form,ui.button("Tải danh sách model","chip",()->fetchAiModels(endpoint,model,keys,old),false),10);ui.add(form,ui.label("Lấy danh sách từ API, không tải trọng số AI về máy. Có thể nhập tên thủ công nếu endpoint không hỗ trợ.",12,MUTED,false),5);}ScrollView sc=new ScrollView(this);sc.addView(form);AlertDialog dlg=new AlertDialog.Builder(this).setTitle(name).setView(sc).setNegativeButton("Hủy",null).setNeutralButton("Xóa key",(d,w)->new AlertDialog.Builder(this).setTitle("Xóa toàn bộ key của "+name+"?").setNegativeButton("Hủy",null).setPositiveButton("Xóa",(x,k)->{try{ModelSettings.save(this,id,old.endpoint,old.model,"",true);showModels();}catch(Exception e){toast("Không xóa được key");}}).show()).setPositiveButton("Lưu",null).create();dlg.show();dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{String incoming=keys.getText().toString();if(append.isChecked()&&!incoming.trim().isEmpty()&&!old.keys.isEmpty()&&ModelSettings.sameOrigin(old.endpoint,endpoint.getText().toString().trim()))incoming=String.join("\n",old.keys)+"\n"+incoming;ModelSettings.save(this,id,endpoint.getText().toString().trim(),model.getText().toString().trim(),incoming,false);dlg.dismiss();showModels();toast("Đã lưu cấu hình Models");}catch(Exception e){toast("Không lưu được. Kiểm tra endpoint và API key.");}});}
 void fetchAiModels(EditText endpoint,EditText model,EditText keys,ModelSettings.Profile saved){
  String url=endpoint.getText().toString().trim();List<String> auth=AiModelCatalog.keysFor(url,keys.getText().toString(),saved);
  if(auth.isEmpty()&&!saved.keys.isEmpty()&&!AiModelCatalog.sameOrigin(url,saved.endpoint)){toast("Đã đổi máy chủ. Nhập API key của máy chủ mới.");return;}
  ProgressDialog wait=new ProgressDialog(this);wait.setMessage("Đang tải danh sách model từ API…");wait.setCancelable(false);wait.show();
  new Thread(()->{try{List<String> ids=AiModelCatalog.fetch(url,auth);runOnUiThread(()->{wait.dismiss();if(isFinishing())return;new AlertDialog.Builder(this).setTitle("Chọn model • "+ids.size()).setItems(ids.toArray(new String[0]),(d,i)->model.setText(ids.get(i))).setNegativeButton("Hủy",null).show();});}catch(Exception e){runOnUiThread(()->{wait.dismiss();if(!isFinishing())toast("Không tải được model: "+ProviderFailure.reason(e));});}},"yuri-ai-catalog").start();
 }
 static final int IMPORT_AI_RULES=91;
 void editTranslationRules(String draft){
  LinearLayout form=col();form.setPadding(dp(18),dp(8),dp(18),dp(10));
  ui.add(form,ui.label("Quy tắc dùng chung cho mọi AI có hỗ trợ prompt: AI / LLM và Index-Translate, khi dịch hàng loạt hoặc chơi game. ML Kit, Google Free, Google Cloud, DeepL không nhận prompt tự do.",14,MUTED,false),0);
  EditText edit=new EditText(this);edit.setGravity(Gravity.TOP);edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);edit.setMinLines(9);edit.setMaxLines(16);edit.setHint("Nhập quy tắc dịch AGENT.md");edit.setText(draft==null?TranslationPrompt.get(this):draft);ui.add(form,edit,8);
  ui.add(form,ui.label("Chỉ nhập quy tắc dịch, không chứa API key hay mật khẩu. File UTF-8 tối đa 64 KB, prompt tối đa 32.768 ký tự. Quy tắc áp dụng cho câu dịch mới; khởi động lại phiên chơi RPG để nạp quy tắc. Bản dịch đã lưu không bị xóa.",12,MUTED,false),6);
  ScrollView sc=new ScrollView(this);sc.addView(form);
  AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Prompt dịch • AGENT.md").setView(sc).setNegativeButton("Hủy",null).setNeutralButton("Nhập file",null).setPositiveButton("Lưu",null).create();dlg.show();
  dlg.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,IMPORT_AI_RULES);dlg.dismiss();});
  dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{TranslationPrompt.save(this,edit.getText().toString());dlg.dismiss();toast("Đã lưu quy tắc dịch AI");showModels();}catch(Exception e){toast("Không lưu được prompt: "+e.getMessage());}});
  ui.add(form,ui.button("Khôi phục quy tắc mặc định",null,()->edit.setText(TranslationPrompt.DEFAULT),false),8);
 }
 void importTranslationRules(Uri uri){
  new Thread(()->{try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Không đọc được file");byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>65536)throw new IOException("File quy tắc vượt quá 64 KB");out.write(b,0,n);}String txt=java.nio.charset.StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();if(txt.indexOf(0)>=0)throw new IOException("Chỉ hỗ trợ file văn bản UTF-8");runOnUiThread(()->editTranslationRules(txt.replaceFirst("^\\uFEFF","")));}catch(Exception e){runOnUiThread(()->{toast("Không nhập được file quy tắc");editTranslationRules(null);});}},"yuri-prompt-import").start();
 }
 interface ModelWork {void run(java.util.function.Consumer<MlKitModelWorkflow.Progress> progress)throws Exception;}
 void offlineModels(){
  MlKitBridge.initialize(this);final String[][] result={null};
  mlKitOperation("Kiểm tra model ML Kit",0,false,progress->result[0]=MlKitBridge.models(),()->showOfflineModelList(result[0]),true);
 }
 String mlKitLabel(String code){
  for(int i=0;i<TranslationLanguage.choices(false).length;i++)if(TranslationLanguage.mlKitCode(TranslationLanguage.selected(i,false)).equals(code))return TranslationLanguage.label(TranslationLanguage.selected(i,false));
  String name=Locale.forLanguageTag(code).getDisplayLanguage(Locale.forLanguageTag("vi-VN"));return name==null||name.isEmpty()?code:name+" ("+code+")";
 }
 void showOfflineModelList(String[] downloaded){
  if(isFinishing()||isDestroyed())return;
  LinkedHashMap<String,String> appLanguages=new LinkedHashMap<>();Set<String> sdk=new LinkedHashSet<>(Arrays.asList(MlKitBridge.supportedModels()));
  for(int i=0;i<TranslationLanguage.choices(false).length;i++){
   String code=TranslationLanguage.mlKitCode(TranslationLanguage.selected(i,false));
   if(sdk.contains(code))appLanguages.putIfAbsent(code,mlKitLabel(code));
  }
  LinkedHashMap<String,String> supported=new LinkedHashMap<>(appLanguages);
  ArrayList<String> others=new ArrayList<>(sdk);others.removeAll(appLanguages.keySet());Collections.sort(others,(x,y)->mlKitLabel(x).compareToIgnoreCase(mlKitLabel(y)));
  for(String code:others)supported.put(code,mlKitLabel(code));
  Set<String> ready=new HashSet<>(Arrays.asList(downloaded==null?new String[0]:downloaded));
  int installed=0;for(String code:supported.keySet())if(ready.contains(code))installed++;
  ArrayList<String> codes=new ArrayList<>(supported.keySet());ArrayList<String> labels=new ArrayList<>();
  int pair=(ready.contains("en")?1:0)+(ready.contains("vi")?1:0);
  labels.add("Anh → Việt • "+pair+"/2 model sẵn sàng");
  labels.add("Tải tất cả ngôn ngữ trong app • "+appLanguages.size()+" model");
  labels.add("Tải tất cả ngôn ngữ ML Kit • "+codes.size()+" model");
  labels.add("Chọn nhiều model để tải…");
  for(String code:codes)labels.add(supported.get(code)+(ready.contains(code)?"  · Sẵn sàng":"  · Chưa xác nhận")+(appLanguages.containsKey(code)?"":"  · Chỉ SDK"));
  new AlertDialog.Builder(this).setTitle("ML Kit (ứng dụng chính) • "+installed+"/"+codes.size()+" model sẵn sàng")
   .setItems(labels.toArray(new String[0]),(dialog,w)->{
    if(w==0){chooseModelNetwork("Anh → Việt",new String[]{"en","vi"});return;}
    if(w==1){confirmBulkModels("Tất cả ngôn ngữ trong app",new ArrayList<>(appLanguages.keySet()),ready,false);return;}
    if(w==2){confirmBulkModels("Tất cả ngôn ngữ ML Kit",codes,ready,true);return;}
    if(w==3){chooseMultipleModels(codes,supported,ready,appLanguages.keySet());return;}
    String code=codes.get(w-4),name=supported.get(code);
    if(ready.contains(code)){
     AlertDialog.Builder confirm=new AlertDialog.Builder(this).setTitle(name).setMessage("SDK đã xác nhận model sẵn sàng trong ứng dụng chính."+(code.equals("en")?" Tiếng Anh có thể được tích hợp sẵn; không cần xóa.":" Xóa model đã tải để giải phóng bộ nhớ. Bản dịch và game vẫn giữ nguyên. Hãy dừng các tác vụ dùng model trước.")).setNegativeButton("Quay lại",(d,k)->offlineModels()).setNeutralButton("Kiểm tra lại",(d,k)->chooseModelNetwork(name,new String[]{code}));
     if(!code.equals("en"))confirm.setPositiveButton("Xóa model đã tải",(d,k)->mlKitOperation("Xóa "+name,1,true,p->MlKitBridge.deleteModel(code,p),this::offlineModels,false));
     confirm.show();
    }else chooseModelNetwork(name,new String[]{code});
   }).setPositiveButton("Dịch thử",(d,k)->ModelProbeUi.show(this,"mlkit")).setNeutralButton("Kiểm tra lại",(d,k)->offlineModels()).setNegativeButton("Đóng",null).show();
 }
 void chooseMultipleModels(List<String> codes,Map<String,String> labels,Set<String> ready,Set<String> appLanguages){
  boolean[] selected=new boolean[codes.size()];String[] items=new String[codes.size()];
  for(int i=0;i<codes.size();i++){String code=codes.get(i);items[i]=labels.get(code)+(ready.contains(code)?" · Sẵn sàng":" · Chưa xác nhận")+(appLanguages.contains(code)?"":" · Chỉ SDK");}
  AlertDialog choose=new AlertDialog.Builder(this).setTitle("Chọn model ML Kit").setMultiChoiceItems(items,selected,(d,w,on)->selected[w]=on)
   .setNegativeButton("Quay lại",(d,k)->offlineModels()).setPositiveButton("Tiếp tục",null).create();choose.show();
  choose.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{ArrayList<String> chosen=new ArrayList<>();boolean includesSdkOnly=false;for(int i=0;i<selected.length;i++)if(selected[i]){String code=codes.get(i);chosen.add(code);if(!appLanguages.contains(code))includesSdkOnly=true;}if(chosen.isEmpty()){toast("Chọn ít nhất một model");return;}choose.dismiss();confirmBulkModels("Các model đã chọn",chosen,ready,includesSdkOnly);});
 }
 void confirmBulkModels(String title,List<String> requested,Set<String> ready,boolean sdkOnly){
  int missing=MlKitModelWorkflow.remaining(requested,ready);long estimate=MlKitModelWorkflow.estimatedMegabytes(requested,ready);
  long free=-1;try{free=new android.os.StatFs(getFilesDir().getAbsolutePath()).getAvailableBytes()/1000000L;}catch(Exception ignored){}
  String approx=estimate+" MB"+(estimate>=1000?" (~"+String.format(Locale.ROOT,"%.2f",estimate/1000.0)+" GB)":"");
  String message=requested.size()+" model đã chọn · "+missing+" model chưa xác nhận.\nDung lượng tải ước tính: "+approx+" (khoảng 30 MB/model theo Google; dung lượng thực tế có thể khác)."+(free>=0?"\nBộ nhớ trong còn khoảng "+free+" MB.":"")+(free>=0&&free<estimate?"\n⚠ Bộ nhớ trống thấp hơn dự kiến; có thể không tải đủ.":"")+"\nTải lần lượt; bỏ qua model SDK đã xác nhận. Có thể ngừng chờ và tiếp tục sau, không mất model đã tải."+(sdkOnly?"\nMột số ngôn ngữ SDK chưa có lựa chọn gốc/đích trong ứng dụng.":"")+"\nML Kit quản lý model riêng trong ứng dụng chính, không bao gồm kho model plugin Ren’Py.";
  new AlertDialog.Builder(this).setTitle("Xác nhận tải • "+title).setMessage(message)
   .setNegativeButton("Hủy",(d,k)->offlineModels()).setPositiveButton("Chọn kết nối",(d,k)->chooseModelNetwork(title,requested.toArray(new String[0]))).show();
 }
 void chooseModelNetwork(String title,String[] codes){
  String[] options={"Chỉ Wi-Fi (khuyên dùng)","Wi-Fi hoặc 4G/5G (có thể tốn dữ liệu)"};
  new AlertDialog.Builder(this).setTitle("Tải model • "+title+"\nKết nối: "+MlKitBridge.networkHint())
   .setSingleChoiceItems(options,0,null).setNegativeButton("Hủy",(d,k)->offlineModels())
   .setPositiveButton("Bắt đầu",(d,k)->{
    int selected=((AlertDialog)d).getListView().getCheckedItemPosition();boolean wifiOnly=selected!=1;
    mlKitOperation("Tải model • "+title,codes.length,false,p->MlKitBridge.downloadModels(codes,wifiOnly,p),this::offlineModels,false);
   }).show();
 }
 void mlKitOperation(String title,int total,boolean deleting,ModelWork work,Runnable success,boolean closeOnSuccess){
  if(isFinishing()||isDestroyed())return;
  LinearLayout box=col();box.setPadding(dp(16),dp(8),dp(16),dp(4));TextView status=ui.label("Đang kiểm tra SDK…",15,TXT,true),count=ui.label(total>0?"0 / "+total+" model đã xác nhận":"Đang đọc danh sách model",13,MUTED,false),elapsed=ui.label("0 giây · "+MlKitBridge.networkHint(),12,MUTED,false),note=ui.label("Kho model thuộc ứng dụng chính; Ren’Py plugin dùng kho riêng. Không có phần trăm tải theo byte. Ngừng chờ không đồng nghĩa hủy được tác vụ do Google quản lý; SDK có thể tiếp tục nền. Có thể kiểm tra lại hoặc thử lại.",12,MUTED,false);
  ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(Math.max(1,total));progress.setIndeterminate(total==0);
  ui.add(box,status,4);ui.add(box,count,8);ui.add(box,progress,5);ui.add(box,elapsed,6);ui.add(box,note,10);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Ngừng chờ",null).setPositiveButton("Thử lại",null).create();dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setVisibility(View.GONE);
  android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());java.util.concurrent.atomic.AtomicBoolean finished=new java.util.concurrent.atomic.AtomicBoolean(false),dismissed=new java.util.concurrent.atomic.AtomicBoolean(false);
  final long started=android.os.SystemClock.elapsedRealtime();
  Runnable timer=new Runnable(){public void run(){if(dismissed.get()||finished.get()||!dialog.isShowing())return;elapsed.setText(((android.os.SystemClock.elapsedRealtime()-started)/1000)+" giây · "+MlKitBridge.networkHint());handler.postDelayed(this,1000);}};handler.post(timer);
  Thread worker=new Thread(()->{try{
   work.run(p->runOnUiThread(()->{if(dismissed.get()||!dialog.isShowing())return;String language=mlKitLabel(p.code);status.setText(MlKitBridge.phaseName(p.phase)+(p.code.isEmpty()?"":" · "+language));count.setText(p.verified+" / "+p.total+(deleting?" model đã xác nhận xóa":" model sẵn sàng"));progress.setIndeterminate(false);progress.setProgress(p.verified);if(!p.detail.isEmpty())note.setText(p.detail);}));
   runOnUiThread(()->{if(dismissed.get()||isFinishing()||isDestroyed()||!dialog.isShowing())return;finished.set(true);handler.removeCallbacksAndMessages(null);if(closeOnSuccess){dialog.dismiss();success.run();return;}
    status.setText(deleting?"SDK đã xác nhận xóa model":"SDK đã xác nhận tất cả model đã chọn sẵn sàng");count.setText(total+" / "+total+(deleting?" model đã xác nhận xóa":" model sẵn sàng"));progress.setIndeterminate(false);progress.setProgress(total);note.setText(deleting?"Có thể tải lại khi cần.":"Có thể dịch ngoại tuyến bằng các model đã xác nhận.");dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Đóng");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Danh sách model");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setVisibility(View.VISIBLE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{dialog.dismiss();success.run();});});
  }catch(Exception e){runOnUiThread(()->{if(dismissed.get()||isFinishing()||isDestroyed()||!dialog.isShowing())return;finished.set(true);handler.removeCallbacksAndMessages(null);boolean timeout=e instanceof java.util.concurrent.TimeoutException;status.setText(timeout?"Quá thời gian chờ SDK":"Chưa hoàn thành");note.setText(ProviderFailure.reason(e)+". Kiểm tra Wi-Fi/4G, VPN, dung lượng trống hoặc thử lại. Tác vụ SDK có thể vẫn đang chạy.");dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Đóng");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Thử lại");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setVisibility(View.VISIBLE);dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{dialog.dismiss();mlKitOperation(title,total,deleting,work,success,closeOnSuccess);});});}},"yuri-mlkit-model");
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->dialog.dismiss());dialog.setOnDismissListener(d->{dismissed.set(true);handler.removeCallbacksAndMessages(null);if(!finished.get())worker.interrupt();});worker.start();
 }


 private static final int RTP_PICK_BASE=120;
 String rtpStatus(int edition){
  File[] roots=com.hatkid.mkxpz.AppPaths.rtpRoots(this);
  String[] labels={"Đã nhập · Download","Đã nhập · bộ nhớ riêng","Đã nhập · mkxp-z cũ"};
  for(int i=0;i<roots.length;i++)if(new File(roots[i],RtpImporter.DIRS[edition]+"/Graphics").isDirectory())return labels[i];for(int i=0;i<roots.length;i++)if(new File(roots[i],"Graphics").isDirectory())return labels[i];
  return "Chưa nhập";
 }
 private static final java.util.concurrent.atomic.AtomicBoolean rtpMigrationStarted=new java.util.concurrent.atomic.AtomicBoolean();
 private void migrateRtpStorage(){
  if(!importAccess()||!rtpMigrationStarted.compareAndSet(false,true))return;
  Context app=getApplicationContext();
  Thread worker=new Thread(()->{
   try{
    File[] roots=com.hatkid.mkxpz.AppPaths.rtpRoots(app);
    File dest=com.hatkid.mkxpz.AppPaths.rtpImportRoot(app);
    if(!dest.equals(roots[0]))return;
    for(int edition=0;edition<RtpImporter.DIRS.length;edition++){
     if(new File(dest,RtpImporter.DIRS[edition]).exists())continue;
     for(int n=1;n<roots.length;n++){
      File source=new File(roots[n],RtpImporter.DIRS[edition]);
      if(!new File(source,"Graphics").isDirectory())continue;
      try{if(RtpImporter.migrate(source,dest,edition))break;}catch(Exception ignored){}
     }
    }
   }catch(Exception ignored){}
  },"yuri-rtp-storage-upgrade");
  worker.setPriority(Thread.MIN_PRIORITY);worker.start();
 }
 private RtpImporter.Session activeRtpImport;
 void chooseRtpDownload(){
  new AlertDialog.Builder(this).setTitle("Tải RTP chính thức").setItems(RtpImporter.LABELS,(d,edition)->
   new AlertDialog.Builder(this).setTitle(RtpImporter.LABELS[edition]+" • RTP").setMessage("Nguồn: RPG Maker Web\nTệp: "+RtpImporter.DOWNLOAD_NAMES[edition]+"\n\nTải về, đọc điều khoản nhà phát hành rồi chọn Nhập RTP. Yuri thử đọc tài nguyên qua Inno Setup, không chạy bộ cài Windows. Nếu định dạng khác, hãy chọn thư mục Graphics/Audio đã giải nén.\n\nRTP không đi kèm Yuri.")
    .setPositiveButton("Tải từ nhà phát hành",(di,w)->openSupportLink(RtpImporter.DOWNLOAD_URLS[edition]))
    .setNeutralButton("Trang hướng dẫn / EULA",(di,w)->openSupportLink(RtpImporter.OFFICIAL_PAGE)).setNegativeButton("Hủy",null).show()
  ).setNegativeButton("Hủy",null).show();
 }
 void chooseRtpInput(){
  if(busy){toast("Đang xử lý tác vụ khác");return;}
  new AlertDialog.Builder(this).setTitle("Chọn loại RTP cần nhập").setItems(RtpImporter.LABELS,(d,edition)->
   new AlertDialog.Builder(this).setTitle("Nguồn RTP • "+RtpImporter.LABELS[edition]).setMessage("Chọn thư mục chứa Graphics và Audio, ZIP hoặc bộ cài Inno Setup (.exe). Chỉ nhập RTP hợp pháp theo điều khoản nhà phát hành. Yuri không chạy Setup.exe; bộ RTP cũ chỉ được thay thế sau khi nhập thành công.")
    .setPositiveButton("Chọn thư mục",(di,w)->pickRtp(edition,false)).setNeutralButton("Chọn ZIP / EXE",(di,w)->pickRtp(edition,true)).setNegativeButton("Hủy",null).show()
  ).setNegativeButton("Hủy",null).show();
 }
 void pickRtp(int edition,boolean archive){
  try{Intent i;if(archive){i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");}else i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
   i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,RTP_PICK_BASE+edition*2+(archive?1:0));
  }catch(Exception e){toast("Không mở được trình chọn tệp RTP.");}
 }
 void startRtpImport(Uri uri,int edition,boolean archive){
  if(busy){toast("Đang xử lý tác vụ khác");return;}
  busy=true;String label=RtpImporter.LABELS[edition];ProgressDialog dialog=new ProgressDialog(this);dialog.setTitle("Nhập RTP • "+label);dialog.setMessage("Đang kiểm tra tài nguyên…");dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);dialog.setMax(100);dialog.setIndeterminate(true);dialog.setCancelable(false);dialog.setButton(DialogInterface.BUTTON_NEGATIVE,"Hủy",(d,w)->{});dialog.show();
  RtpImporter.Session[] ref={null};RtpImporter.Session session=new RtpImporter.Session((message,percent)->runOnUiThread(()->{if(activeRtpImport!=ref[0]||!dialog.isShowing())return;dialog.setMessage(message);dialog.setIndeterminate(percent<0);if(percent>=0)dialog.setProgress(percent);}));ref[0]=session;activeRtpImport=session;
  Handler heartbeat=new Handler(Looper.getMainLooper());Runnable[] check={null};
  java.util.function.Consumer<Boolean> stop=timedOut->{if(activeRtpImport!=session||!session.cancel())return;heartbeat.removeCallbacks(check[0]);activeRtpImport=null;busy=false;dialog.dismiss();if(timedOut)new AlertDialog.Builder(this).setTitle("Nguồn RTP không phản hồi").setMessage("Không nhận thêm dữ liệu sau 90 giây. Đã dừng nhập; RTP cũ được giữ nguyên. Hãy tải/giải nén RTP về bộ nhớ máy, kiểm tra thẻ SD và thử lại.").setPositiveButton("OK",null).show();else toast("Đã hủy nhập RTP; dữ liệu cũ được giữ nguyên.");};
  check[0]=()->{if(activeRtpImport!=session)return;if(session.stalled(90000))stop.accept(true);else heartbeat.postDelayed(check[0],2000);};heartbeat.postDelayed(check[0],2000);
  dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->stop.accept(false));
  new Thread(()->{
   File spool=null;
   try{
    File base=com.hatkid.mkxpz.AppPaths.rtpImportRoot(this);RtpImporter.recover(base,edition);RtpImporter.Result result;
    if(archive){RtpSaf saf=new RtpSaf(this,uri,session);String archiveName=saf.archiveName();spool=File.createTempFile("rtp-import-",archiveName.toLowerCase(Locale.ROOT).endsWith(".exe")?".exe":".zip",getCacheDir());long archiveSize=saf.archiveSize();RtpImporter.spool(saf.openArchive(),spool,archiveSize,session);session.report("Đang kiểm tra cấu trúc ZIP RTP…",-1,true);
     result=RtpImporter.installArchive(spool,archiveName,base,edition,session,new RtpInnoExtractor(this));
    }else{File local=DirectFolder.resolve(this,uri);RtpImporter.Node source=DirectFolder.readable(local)?RtpImporter.local(local):new RtpSaf(this,uri,session).root();result=RtpImporter.install(source,base,edition,session,new RtpInnoExtractor(this));}
    RtpImporter.Result done=result;runOnUiThread(()->{if(activeRtpImport!=session)return;heartbeat.removeCallbacks(check[0]);activeRtpImport=null;busy=false;dialog.dismiss();if(isFinishing()||isDestroyed())return;render();new AlertDialog.Builder(this).setTitle("Đã nhập RTP • "+label).setMessage(done.files+" tài nguyên • "+String.format(Locale.US,"%.1f MB",done.bytes/1048576d)+"\nĐã lưu vào "+done.path.getAbsolutePath()+" để mkxp-z tự nhận khi mở game."+(done.hasAudio?"":"\nLưu ý: gói không chứa tài nguyên Audio; một số game có thể thiếu âm thanh.")).setPositiveButton("OK",null).show();});
   }catch(Exception e){runOnUiThread(()->{if(activeRtpImport!=session)return;heartbeat.removeCallbacks(check[0]);activeRtpImport=null;busy=false;dialog.dismiss();if(isFinishing()||isDestroyed())return;if(session.cancelled||e instanceof InterruptedIOException)toast("Đã dừng nhập RTP; dữ liệu cũ được giữ.");else new AlertDialog.Builder(this).setTitle("Không thể nhập RTP").setMessage((e.getMessage()==null?"Lỗi đọc tài nguyên RTP.":e.getMessage())+"\nBộ RTP cũ không bị ghi đè khi nhập lỗi.").setPositiveButton("OK",null).show();});}
   finally{if(spool!=null)spool.delete();}
  },"rtp-import").start();
 }
 void pick(int request){if(request==BACKUP){if(chosen!=null)startSaveExport(chosen);return;}Intent i;if(request==FOLDER||request==FOLDER_COPY||request==RELOCATE||request==RTP){i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);}else{i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(request==COVER||request==PREVIEW?"image/*": "*/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);}startActivityForResult(i,request);}
 interface Work{void work()throws Exception;}
 void task(String title,Work work,Runnable done){if(busy){toast("Đang xử lý tác vụ khác");return;}busy=true;ProgressDialog p=new ProgressDialog(this);p.setMessage(title+"…\nVui lòng giữ ứng dụng mở.");p.setCancelable(false);p.show();new Thread(()->{try{work.work();runOnUiThread(()->{busy=false;p.dismiss();done.run();});}catch(Exception e){runOnUiThread(()->{busy=false;p.dismiss();new AlertDialog.Builder(this).setTitle("Không thể hoàn thành").setMessage(e.getMessage()).setPositiveButton("OK",null).show();});}},"lx-io").start();}
 @Override protected void onActivityResult(int r,int code,Intent data){super.onActivityResult(r,code,data);if(r==IMPORT_SETTINGS){resumeImportPermission();return;}if(r==DIRECT_SETTINGS){String pending=getPreferences(0).getString("pending-folder","");String id=getPreferences(0).getString("pending-relocate","");getPreferences(0).edit().remove("pending-folder").remove("pending-relocate").apply();if(!pending.isEmpty())selectFolder(Uri.parse(pending),id.isEmpty()?null:find(id),true);else{render();repairMissingCovers();}return;}if(r==BACKUP){finishSaveExport(code,data);return;}if(r==GODOT_SAVE_RESTORE){finishGodotSaveRestore(code,data);return;}if(code!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();if(r==FONT_IMPORT){task("Đang kiểm tra font",()->YuriFonts.importFont(this,u),this::showFonts);return;}if(r==IMPORT_AI_RULES){importTranslationRules(u);return;}Game target=chosen;if(r>=RTP_PICK_BASE&&r<RTP_PICK_BASE+RtpImporter.LABELS.length*2){startRtpImport(u,(r-RTP_PICK_BASE)/2,(r-RTP_PICK_BASE)%2!=0);return;}if(r==RTP){new AlertDialog.Builder(this).setTitle("Chọn loại RTP").setItems(RtpImporter.LABELS,(d,w)->startRtpImport(u,w,false)).show();return;}if(r==RELOCATE_EXE&&target!=null){if(!FilesUtil.name(this,u).toLowerCase(Locale.ROOT).endsWith(".exe")){toast("Hãy chọn tệp EXE Godot gốc");return;}copyImport(u,target,false);return;}if(r==RELOCATE&&target!=null){selectFolder(u,target,false);return;}if(r==FOLDER){selectFolder(u,null,false);return;}if(r==FOLDER_COPY){copyImport(u,null,true);return;}if(r==ZIP){copyImport(u,null,false);return;}if(r==PREVIEW&&target!=null){task("Đang thêm ảnh xem trước",()->{File dir=new File(getFilesDir(),"previews/"+target.id);dir.mkdirs();File dst=new File(dir,"preview-"+System.currentTimeMillis()+".img");try(InputStream in=getContentResolver().openInputStream(u);FileOutputStream out=new FileOutputStream(dst)){if(in==null)throw new IOException("Không mở được ảnh");byte[] b=new byte[32768];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>12*1024*1024)throw new IOException("Ảnh quá 12 MB");out.write(b,0,n);}}catch(Exception e){dst.delete();throw e;}BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(dst.getPath(),o);if(o.outWidth<=0||o.outHeight<=0){dst.delete();throw new IOException("Ảnh không hợp lệ");}},()->{detail(target);});return;}if(r==COVER&&target!=null){task("Đang lưu ảnh bìa",()->{File f=new File(getFilesDir(),"covers/"+target.id+".img");f.getParentFile().mkdirs();try(InputStream in=getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(f)){FilesUtil.copy(in,out);}target.cover=f.getPath();},()->{save();if(detailId!=null)detail(target);else render();});}else if(r==DICTIONARY&&target!=null){task("Đang kiểm tra từ điển",()->{try(InputStream in=getContentResolver().openInputStream(u);ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){if(b.size()+n>8*1024*1024)throw new IOException("Từ điển quá 8 MB");b.write(buf,0,n);}JSONObject j=new JSONObject(b.toString("UTF-8"));Iterator<String> it=j.keys();while(it.hasNext()){String key=it.next();if(!(j.get(key) instanceof String))throw new IOException("JSON phải là đối tượng nguồn : bản dịch");}File f=AssistConfig.dictionaryFile(this,target);f.getParentFile().mkdirs();try(OutputStream out=new FileOutputStream(f)){out.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}}},()->toast("Đã nhập từ điển; bật khi chơi game"));}else if(r==RESTORE&&target!=null){task("Đang khôi phục save",()->{File root=saveDir(target);File stage=new File(root.getParentFile(),"restore-"+UUID.randomUUID());if(Game.WOLF.equals(target.engine)){try(com.hatkid.mkxpz.RgssGameLock lock=com.hatkid.mkxpz.RgssGameLock.acquire(this,target.id);InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Không mở được ZIP");WolfSave.restore(in,root,stage);}finally{FilesUtil.remove(stage);}return;}if(Game.rgss(target.engine)){try(com.hatkid.mkxpz.RgssGameLock lock=com.hatkid.mkxpz.RgssGameLock.acquire(this,target.id);InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("Không mở được ZIP");RgssSaveBackup.stage(in,stage);File backup=new File(getFilesDir(),"saves/"+target.id+".rgss-bak-"+System.currentTimeMillis());RgssSaveBackup.restore(stage,target.root(),backup);}finally{FilesUtil.remove(stage);}return;}try(InputStream in=getContentResolver().openInputStream(u)){FilesUtil.unzip(in,stage);}if(target.engine.equals("NScripter")){File nativeBackup=new File(root.getPath()+".native.bak-"+System.currentTimeMillis());nativeBackup.mkdirs();FilesUtil.restoreNativeSaves(stage,target.root(),nativeBackup);FilesUtil.remove(stage);return;}File backup=new File(root.getPath()+".bak-"+System.currentTimeMillis());if(root.exists()&&!root.renameTo(backup))throw new IOException("Không tạo được bản dự phòng");if(!stage.renameTo(root)){backup.renameTo(root);throw new IOException("Không khôi phục được save");}},()->toast("Đã khôi phục, giữ bản dự phòng"));}}
 // Snapshot before opening Android's destination picker, so no empty export
 // is created for a game with no saves, and the selected game cannot change
 // while the picker is open. Cache contains only the temporary ZIP and counts.
 void startSaveExport(Game g){
  if(godotGame(g)){
   // Export from the same private store used by the last game session.
   // Never switch to a different sandbox merely because that plugin is ready.
   String pkg=GodotNative.lastPackage(this,g);
   GodotSaveBridge.Readiness status=GodotSaveBridge.diagnose(this,g,pkg);
   if(!status.ready()){showGodotSaveReadiness(pkg,status);return;}
   startSaveExport(g,pkg);return;
  }
  startSaveExport(g,null);
 }
 void startSaveExport(Game g,String godotPkg){
  if(godotPkg==null&&!GameSaveExport.supports(g.engine)){toast("Engine này chưa có cầu nối save chuẩn để xuất tệp.");return;}
  final File[] staged={null};final GameSaveExport.Result[] result={null};
  task("Đang kiểm tra và xuất save",()->{
   File t=File.createTempFile("yuri-export-save-", ".zip",getCacheDir());File easyStage=null;boolean ok=false;
   try(com.hatkid.mkxpz.RgssGameLock lock=com.hatkid.mkxpz.RgssGameLock.acquire(this,g.id)){
    if(godotPkg!=null){
     try{result[0]=GodotSaveBridge.export(this,g,godotPkg,t);}catch(GodotSaveBridge.SaveFailure failure){
      if(!"NO_SAVES".equals(failure.code)||!Game.GODOT.equals(g.engine))throw failure;
      try{result[0]=GodotNearbySave.verifiedFallback(this,g,t);}catch(IOException fallback){throw new IOException(failure.getMessage()+"\n\n"+fallback.getMessage());}
      if(result[0]==null)throw failure;
     }staged[0]=t;ok=true;return;
    }
    SaveRuntimeStatus.requireIdle(this,g);
    File source=new File(getFilesDir(),"saves/"+g.id);
    if(g.engine.equals("RPG Maker 2000/2003")&&EasyRpgNative.installed(this)){
     easyStage=java.nio.file.Files.createTempDirectory(getCacheDir().toPath(),"yuri-easy-export-").toFile();
     EasyRpgNative.snapshotSavesForExport(this,g,easyStage);source=easyStage;
    }
    result[0]=GameSaveExport.write(g,source,t);
    SaveRuntimeStatus.requireIdle(this,g);staged[0]=t;ok=true;
   }finally{if(easyStage!=null)FilesUtil.remove(easyStage);if(!ok)t.delete();}
  },()->{
   if(isFinishing()||isDestroyed()){staged[0].delete();return;}
   Runnable openPicker=()->{
   if(isFinishing()||isDestroyed()){staged[0].delete();return;}
   File old=pendingSaveExport();if(old!=null)old.delete();
   if(!getPreferences(0).edit().putString("pending-save-zip",staged[0].getName()).putInt("pending-save-count",result[0].files).putLong("pending-save-bytes",result[0].bytes).putString("pending-save-scope",result[0].scope).commit()){staged[0].delete();toast("Không lưu được trạng thái xuất save.");return;}
   String name=GameSaveExport.filename(g.title);
   Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE,name).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
   try{startActivityForResult(i,BACKUP);}catch(Exception e){clearPendingSaveExport();staged[0].delete();toast("Không mở được nơi lưu ZIP.");}
   };
   if(result[0].scope.startsWith("NEARBY_")){
    AlertDialog choice=new AlertDialog.Builder(this).setTitle("Xuất bản sao save gần game?").setMessage("Không tìm thấy save nhận dạng ở kho riêng hiện tại. Yuri tìm thấy "+result[0].files+" tệp trong một kho Yuri Saves gần game đã xác minh. Đây có thể là bản đồng bộ trước đó. "+("NEARBY_PACK_ADJACENT".equals(result[0].scope)?"Save cạnh PCK chỉ xuất được, chưa khôi phục tự động.":"Có thể khôi phục vào user://.")).setNegativeButton("Hủy",(d,w)->staged[0].delete()).setPositiveButton("Chọn nơi lưu ZIP",(d,w)->openPicker.run()).show();
    choice.setOnCancelListener(d->staged[0].delete());
   }else openPicker.run();
  });
 }

 interface GodotSaveChoice{void selected(String pkg);}
 void chooseGodotSaveRuntime(Game g,GodotSaveChoice action){
  List<String> choices=GodotSaveBridge.choices(this,g);if(choices.isEmpty()){toast("Không tìm thấy plugin Godot.");return;}
  GodotSaveChoice checked=pkg->{GodotSaveBridge.Readiness status=GodotSaveBridge.diagnose(this,g,pkg);if(!status.ready()){showGodotSaveReadiness(pkg,status);return;}action.selected(pkg);};
  if(choices.size()==1){checked.selected(choices.get(0));return;}
  String[] labels=new String[choices.size()];String last=GodotNative.lastPackage(this,g);for(int k=0;k<labels.length;k++){String pkg=choices.get(k);GodotSaveBridge.Readiness status=GodotSaveBridge.diagnose(this,g,pkg);labels[k]=GodotSaveBridge.label(pkg)+(pkg.equals(last)?" · phiên gần nhất":"")+(status.ready()?"":status.versionCode>=0?" · code "+status.versionCode+" · chưa sẵn sàng":" · chưa sẵn sàng");}
  new AlertDialog.Builder(this).setTitle("Chọn kho save riêng").setItems(labels,(d,w)->checked.selected(choices.get(w))).setNegativeButton("Hủy",null).show();
 }
 void showGodotSaveReadiness(String pkg,GodotSaveBridge.Readiness status){
  new AlertDialog.Builder(this).setTitle(GodotSaveBridge.label(pkg)).setMessage(status.help(pkg)).setNeutralButton("Sao chép mã lỗi",(d,w)->{
   android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(clipboard!=null){clipboard.setPrimaryClip(ClipData.newPlainText("Godot save",status.diagnostic(pkg)));toast("Đã sao chép mã lỗi save");}
  }).setPositiveButton("OK",null).show();
 }
 void restoreGodotNearby(Game g){
  new AlertDialog.Builder(this).setTitle("Khôi phục bản save gần game?").setMessage("Chỉ lấy save user:// nhận dạng trong Yuri Saves của tác phẩm này. Tệp save trùng tên trong plugin sẽ được thay thế; hãy xuất save hiện tại trước và thoát hẳn game. Save cạnh PCK chưa hỗ trợ khôi phục tự động.").setNegativeButton("Hủy",null).setPositiveButton("Khôi phục",(d,w)->{
   final GameSaveExport.Result[] result={null};task("Đang khôi phục save gần game",()->result[0]=GodotNearbySave.restore(this,g),()->toast("Đã khôi phục "+result[0].files+" tệp save"));
  }).show();
 }
 void startGodotSaveRestore(Game g){
  chooseGodotSaveRuntime(g,pkg->{
   if(busy){toast("Đang xử lý tác vụ khác");return;}
   if(!getPreferences(0).edit().putString("godot-restore-game",g.id).putString("godot-restore-package",pkg).commit()){toast("Không lưu được trạng thái khôi phục.");return;}
   Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   try{startActivityForResult(i,GODOT_SAVE_RESTORE);}catch(RuntimeException e){clearGodotSaveRestore();toast("Không mở được bộ chọn ZIP.");}
  });
 }
 void clearGodotSaveRestore(){getPreferences(0).edit().remove("godot-restore-game").remove("godot-restore-package").apply();}
 void finishGodotSaveRestore(int code,Intent data){
  String id=getPreferences(0).getString("godot-restore-game",""),pkg=getPreferences(0).getString("godot-restore-package","");clearGodotSaveRestore();
  if(code!=RESULT_OK||data==null||data.getData()==null)return;
  Game g=find(id);if(g==null||!godotGame(g)){toast("Game đã thay đổi; hãy chọn lại ZIP.");return;}GodotSaveBridge.Readiness status=GodotSaveBridge.diagnose(this,g,pkg);if(!status.ready()){showGodotSaveReadiness(pkg,status);return;}
  Uri uri=data.getData();
  new AlertDialog.Builder(this).setTitle("Khôi phục save Godot?").setMessage("Game: "+g.title+"\nKho riêng: "+GodotSaveBridge.label(pkg)+"\n\nTệp save cùng tên sẽ bị thay thế, các tệp khác được giữ nguyên. Hãy xuất save hiện tại trước. Không tự chuyển dữ liệu giữa plugin Offline và Internet. Hãy thoát hẳn game trước khi khôi phục.").setNegativeButton("Hủy",null).setPositiveButton("Khôi phục",(d,w)->{
   final GameSaveExport.Result[] restored={null};task("Đang kiểm tra và khôi phục save",()->restored[0]=GodotSaveBridge.restore(this,g,pkg,uri),()->toast("Đã khôi phục "+restored[0].files+" tệp save · "+GodotSaveBridge.label(pkg)));
  }).show();
 }
 File pendingSaveExport(){String n=getPreferences(0).getString("pending-save-zip","");return n.matches("yuri-export-save-[A-Za-z0-9_-]{1,80}\\.zip")?new File(getCacheDir(),n):null;}
 void clearPendingSaveExport(){getPreferences(0).edit().remove("pending-save-zip").remove("pending-save-count").remove("pending-save-bytes").remove("pending-save-scope").apply();}
 void finishSaveExport(int code,Intent data){
  File staged=pendingSaveExport();int count=getPreferences(0).getInt("pending-save-count",0);long bytes=getPreferences(0).getLong("pending-save-bytes",0);String scope=GodotSaveBridge.normalizedScope(getPreferences(0).getString("pending-save-scope",""));clearPendingSaveExport();
  if(code!=RESULT_OK||data==null||data.getData()==null){if(staged!=null)staged.delete();return;}
  if(staged==null||!staged.isFile()||count<1){toast("Bản sao save đã hết hạn. Hãy xuất lại.");return;}
  Uri dest=data.getData();if(busy){staged.delete();toast("Đang xử lý tác vụ khác. Hãy xuất lại save.");return;}
  // ACTION_CREATE_DOCUMENT normally creates a new document or a provider-
  // supplied suffixed name. Guard an existing nonempty destination as well.
  final boolean[] existing={false};
  task("Đang kiểm tra tệp đích",()->{existing[0]=saveDestinationHasBytes(dest);},()->{
   if(isFinishing()||isDestroyed()){staged.delete();return;}
   if(!existing[0]){writeSaveExport(staged,dest,count,bytes,scope);return;}
   AlertDialog warning=new AlertDialog.Builder(this).setTitle("Tệp ZIP đã tồn tại")
    .setMessage("Tệp đích đang có dữ liệu. Anh có muốn ghi đè tệp ZIP đã chọn không? Save gốc của game vẫn được giữ nguyên.")
    .setNegativeButton("Hủy",(d,w)->staged.delete()).setPositiveButton("Ghi đè ZIP",(d,w)->writeSaveExport(staged,dest,count,bytes,scope)).show();
   warning.setOnCancelListener(d->staged.delete());
  });
 }
 private boolean saveDestinationHasBytes(Uri uri){
  if("file".equals(uri.getScheme()))return uri.getPath()!=null&&new File(uri.getPath()).length()>0;
  try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){
   return c!=null&&c.moveToFirst()&&!c.isNull(0)&&c.getLong(0)>0;
  }catch(RuntimeException ignored){return false;} // SAF's create-document contract still applies.
 }
 private void writeSaveExport(File staged,Uri dest,int count,long bytes,String scope){
  if(busy){staged.delete();toast("Đang xử lý tác vụ khác. Hãy xuất lại save.");return;}
  task("Đang lưu ZIP",()->{
   try(InputStream in=new FileInputStream(staged);OutputStream out=getContentResolver().openOutputStream(dest,"wt")){
    if(out==null)throw new IOException("Không mở được tệp đích");FilesUtil.copy(in,out);
   }finally{staged.delete();}
  },()->new AlertDialog.Builder(this).setTitle("Đã xuất file save game").setMessage(saveExportMessage(count,bytes,scope)).setPositiveButton("OK",null).show());
 }
 static String saveExportMessage(int count,long bytes,String scope){
  String msg=count+" tệp save • "+String.format(Locale.US,"%.1f MB",bytes/1048576d)+"\nSave gốc không bị ghi đè.";
  if("PACK_ADJACENT".equals(scope)||"DIRECT_ADJACENT".equals(scope)||"NEARBY_PACK_ADJACENT".equals(scope))return msg+"\nĐã xuất kho save cạnh PCK/EXE"+("NEARBY_PACK_ADJACENT".equals(scope)?" từ bản sao gần game":"")+". ZIP có đánh dấu nguồn; chưa hỗ trợ khôi phục tự động vào kho này.";
  if("NEARBY_USERDATA".equals(scope))return msg+"\nĐã xuất bản sao Yuri Saves gần game đã kiểm tra dấu vân tay tệp; có thể là bản đồng bộ trước đó. Có thể khôi phục vào user://.";
  return msg+" Có thể chia sẻ tệp ZIP hoặc khôi phục trên Yuri.";
 }
 File saveDir(Game g){if(g.engine.equals("Ren'Py")&&RenpyNative.shared(g.root())){File legacy=new File(g.root(),"game/saves");return legacy.isDirectory()?legacy:new File(g.root(),"saves");}return new File(getFilesDir(),"saves/"+g.id);}
 LinearLayout renpyPluginCard(Game g){
  LinearLayout card=ui.panel();LinearLayout header=row();header.addView(ui.label("Plugin Renpy",16,TXT,true),new LinearLayout.LayoutParams(0,-2,1));header.addView(ui.iconButton("sliders","Chọn runtime Ren’Py",()->chooseRenpyRuntime(g),false));card.addView(header);
  TextView status=ui.label(RenpyNative.runtimeOverride(this,g).isEmpty()?"Tự nhận diện · Đang kiểm tra phiên bản…":"Đã chọn thủ công · "+RenpyNative.runtimeOverride(this,g),13,MUTED,false);ui.add(card,status,4);
  card.setOnClickListener(v->chooseRenpyRuntime(g));card.setContentDescription("Plugin Renpy · Chọn runtime cho trò chơi");
  ui.add(card,ui.button("Live2D Core · Nhập SDK chính thức","download",this::showRenpyLive2d,false),8);
  new Thread(()->{RenpyNative.RuntimeInfo info=new RenpyNative.RuntimeInfo(this,g);runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&status.isAttachedToWindow())status.setText(info.summary()+(info.engine.isEmpty()?"":" · Engine "+info.engine));});},"renpy-version-preview").start();
  return card;
 }
 void showRenpyLive2d(){if(!RenpyNative.installed(this)){installRenpyPlugin();return;}try{RenpyNative.live2dSettings(this);}catch(Exception e){toast("Hãy cập nhật Plugin Renpy cùng phiên bản Yuri.");}}
 void showPluginRenpy(){
  supportPage("Plugin Renpy","Runtime native ARM64 · Dùng chung một plugin, tùy chỉnh riêng từng trò chơi");
  LinearLayout installed=ui.panel();ui.add(installed,ui.label("Yuri Ren’Py Plugin",16,TXT,true),0);String version=RenpyNative.installedVersion(this);infoLine(installed,"Phiên bản",version.isEmpty()?"Chưa cài":version);infoLine(installed,"Runtime",yuri.vnsvault.shared.RenpyRuntimeVersion.VERSIONS.length+" phiên bản trong plugin cùng phiên bản Yuri");ui.add(installed,ui.label(String.join(" · ",yuri.vnsvault.shared.RenpyRuntimeVersion.VERSIONS),12,MUTED,false),8);ui.add(installed,ui.button(version.isEmpty()?"Cài đặt plugin":"Tải bản cập nhật plugin","download",this::installRenpyPlugin,false),10);if(!version.isEmpty()&&!version.equals(versionName()))ui.add(installed,ui.label("Hãy cập nhật plugin cùng phiên bản Yuri để lựa chọn runtime thủ công được áp dụng.",12,MUTED,false),9);ui.add(installed,ui.button("Live2D Core · Nhập SDK chính thức","download",this::showRenpyLive2d,false),8);ui.add(body,installed,14);
  LinearLayout choices=ui.panel();ui.add(choices,ui.label("Runtime từng trò chơi",16,TXT,true),0);int n=0;for(Game g:games){if(!"Ren'Py".equals(g.engine))continue;if(n++>0)ui.divider(choices);String override=RenpyNative.runtimeOverride(this,g);settingRow(choices,"sliders",privacy?"Game riêng tư":g.title,override.isEmpty()?"Tự nhận diện":override,()->chooseRenpyRuntime(g));}if(n==0)ui.add(choices,ui.label("Chưa có game Ren’Py trong thư viện.",13,MUTED,false),8);ui.add(body,choices,14);
 }
 void chooseRenpyRuntime(Game g){
  if(!RenpyNative.installed(this)){installRenpyPlugin();return;}
  if(!RenpyNative.installedVersion(this).equals(versionName())){new AlertDialog.Builder(this).setTitle("Cập nhật Plugin Renpy").setMessage("Cần plugin cùng phiên bản Yuri để áp dụng tùy chọn runtime chính xác.").setPositiveButton("Mở Releases",(d,w)->RenpyNative.download(this)).setNegativeButton("Đóng",null).show();return;}
  RenpyNative.RuntimeInfo[] result={null};task("Đang nhận diện engine",()->{result[0]=new RenpyNative.RuntimeInfo(this,g);},()->{
   if(isFinishing()||isDestroyed()||result[0]==null)return;
   RenpyNative.RuntimeInfo info=result[0];String[] versions=yuri.vnsvault.shared.RenpyRuntimeVersion.VERSIONS.clone();String[] labels=new String[versions.length+1];labels[0]=info.autoLabel();
   int checked=0;for(int i=0;i<versions.length;i++){labels[i+1]="Ren’Py "+versions[i]+("7.3.5".equals(versions[i])?" · thử nghiệm":"");if(versions[i].equals(info.override))checked=i+1;}
   final int[] selection={checked};
   LinearLayout panel=col();panel.setPadding(dp(18),dp(8),dp(18),0);TextView status=ui.label(info.detail(),13,MUTED,false);panel.addView(status);
   ListView list=new ListView(this);list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_single_choice,labels));list.setItemChecked(checked,true);list.setOnItemClickListener((parent,view,index,id)->selection[0]=index);panel.addView(list,new LinearLayout.LayoutParams(-1,dp(280)));
   new AlertDialog.Builder(this).setTitle("Plugin Renpy").setView(panel).setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->{
    String selected=selection[0]==0?"":versions[selection[0]-1];RenpyNative.setRuntimeOverride(this,g,selected);toast(selected.isEmpty()?"Đã bật tự nhận diện engine":"Đã chọn Ren’Py "+selected);
    if(g.id.equals(detailId))detail(g);else if(settingsSubpageOpen)showPluginRenpy();
   }).show();
  });
 }
 void installRenpyPlugin(){new AlertDialog.Builder(this).setTitle("Cài Yuri Ren’Py Plugin").setMessage("Plugin native ARM64 được cài một lần như plugin JoiPlay. Engine 7.3.5–7.8.7 và 8.0–8.5 đã nằm bên trong APK; không tải WebAssembly khi mở game. Cài từ mục Releases cùng phiên bản Yuri VNSVault.").setNegativeButton("Đóng",null).setPositiveButton("Mở Releases",(d,w)->RenpyNative.download(this)).show();}
 void launchRenpy(Game g,boolean skipLive){
  if(!RenpyNative.installed(this)){installRenpyPlugin();return;}
  if(!RenpyNative.installedVersion(this).equals(versionName())){new AlertDialog.Builder(this).setTitle("Cập nhật Plugin Renpy").setMessage("Phiên bản plugin chưa đồng bộ với Yuri; cần cập nhật để nhận đúng engine và áp dụng các bản sửa.").setNegativeButton("Đóng",null).setPositiveButton("Mở Releases",(d,w)->RenpyNative.download(this)).show();return;}
  if(!g.root().isDirectory()){toast("Không tìm thấy thư mục game");return;}
  if(!RenpyNative.shared(g.root())){new AlertDialog.Builder(this).setTitle("Game đang ở bộ nhớ riêng").setMessage("Plugin native là ứng dụng riêng để tránh xung đột thư viện SDL. Hãy liên kết thư mục game đã giải nén trên bộ nhớ chung, hoặc sao chép một lần sang Download/Yuri VNSVault. Giữ nguyên ID và từ điển của game.").setNegativeButton("Hủy",null).setNeutralButton("Liên kết lại",(d,w)->{chosen=g;pick(RELOCATE);}).setPositiveButton("Sao chép sang Yuri VNSVault",(d,w)->exportRenpy(g)).show();return;}
  if(!DirectFolder.readable(g.root())){toast("Không đọc được thư mục game. Kiểm tra quyền hoặc thẻ SD.");return;}
  Intent[] ready={null};task("Đang chuẩn bị Ren’Py",()->{ready[0]=RenpyNative.prepareLaunch(this,g);if(skipLive)ready[0].putExtra("DICTIONARY_ONLY",true);},()->{if(isFinishing()||isDestroyed())return;try{
   // Mark only the final action originating from Khởi chạy, after confirming
   // that the library entry still points to the same local game.
   Game registered=find(g.id);
   if(registered==null||!"Ren'Py".equals(registered.engine)||
     !yuri.vnsvault.shared.RenpyGameLoader.matchesRegisteredLaunch(registered.id,registered.root(),ready[0].getStringExtra("GAME_ID"),ready[0].getStringExtra("GAME_PATH"))||
     !RenpyNative.shared(registered.root())||!DirectFolder.readable(registered.root()))throw new IOException("Thư mục game đã thay đổi. Hãy mở lại từ thư viện.");
   ready[0].putExtra(yuri.vnsvault.shared.RenpyGameLoader.EXPLICIT_LAUNCH_EXTRA,true);
   g.last=System.currentTimeMillis();save();returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();startActivity(ready[0]);
  }catch(Exception e){returningFromGame=false;onsRunningId=null;toast("Không mở được plugin: "+e.getMessage());}});
 }
 void exportRenpy(Game g){
  if(!importAccess()){requestImportAccess("export",null,g);return;}
  File[] owned={null};File original=g.root();
  importTask("Sao chép game sang Yuri VNSVault",p->{File base=ensureImportRoot();String source=original.getCanonicalPath(),to=base.getCanonicalPath();if(to.equals(source)||to.startsWith(source+File.separator))throw new IOException("Thư mục game chứa thư mục đích");File dest=ImportNames.reserve(base,g.title);owned[0]=dest;File marker=new File(dest,".yuri-import-incomplete");if(!marker.createNewFile())throw new IOException("Không tạo được tệp tạm");p.phase("Sao chép một lần, giữ nguyên game gốc");RenpyNative.copyTree(original.getCanonicalFile(),original,dest,0);ImportProgress.check();if(!marker.delete())throw new IOException("Không hoàn tất sao chép");
  },()->{g.path=owned[0].getAbsolutePath();g.linked=true;save();detail(g);toast("Đã sao chép sang "+importRoot()+". Giữ nguyên ID và bản dịch.");},()->{if(owned[0]!=null)FilesUtil.remove(owned[0]);});
 }
 void rgssCompatibility(Game g){new AlertDialog.Builder(this).setTitle("Chạy tương thích RGSS").setMessage("Mở game một lần, tạm tắt sửa GPU và trợ giúp Việt hóa/Trainer. Bỏ quét toàn bộ tài nguyên; khi ảnh bị thiếu do khác chữ hoa/thường, Yuri thử tìm ảnh theo yêu cầu. Không sửa game, save, RTP hay tùy chọn dịch đã lưu.").setNegativeButton("Hủy",null).setPositiveButton("Thử mở",(d,w)->launch(g,true)).show();}
 void launch(Game g){
  if(Game.WOLF.equals(g.engine)||Game.GODOT.equals(g.engine)||Game.GODOT3.equals(g.engine)||Game.GODOT47.equals(g.engine)){launch(g,false,false);return;}
  String choice=ModelSettings.gameChoice(this,g);
  android.content.SharedPreferences translation=getSharedPreferences("translation",0);
  boolean rpg=Game.rgss(g.engine)||g.engine.startsWith("RPG Maker M");
  // Ren'Py ML Kit uses a separate SDK store and checks its own language
  // packs in the companion's launcher. GGUF models are shared by the broker.
  boolean enabled=AssistConfig.translationEnabled(this,g);
  boolean renpyLocal=g.engine.equals("Ren'Py")&&yuri.vnsvault.shared.LiveChoices.localModel(choice)&&yuri.vnsvault.shared.RenpyAssistSettings.live(translation,g.id,enabled);
  boolean rpgLive=rpg&&!translation.getBoolean(g.id+"-dictionary-only",false)&&yuri.vnsvault.shared.RpgAssistSettings.live(translation,g.id,Game.rgss(g.engine));
  if(yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(enabled,rpgLive||renpyLocal,choice))
   OfflineReadinessUi.ensureForLaunch(this,g.id,choice,AssistConfig.source(this,g),AssistConfig.target(this,g),()->launch(g,false,false),()->launch(g,false,true));
  else launch(g,false);
 }
 void launch(Game g,boolean rgssCompatibility){launch(g,rgssCompatibility,false);}
 void showGodotPreviousLog(Game g){
  final String[] snapshot={null};
  task("Đang đọc nhật ký Godot",()->{snapshot[0]=GodotPreviousLog.read(this,g);},()->{
   if(isFinishing()||isDestroyed())return;String log=snapshot[0]==null?"Chưa có nhật ký lần chơi trước.":snapshot[0];
   TextView text=new TextView(this);text.setText(log);text.setTextIsSelectable(true);text.setPadding(dp(16),dp(8),dp(16),dp(8));text.setTextSize(13);
   ScrollView view=new ScrollView(this);view.addView(text);
   new AlertDialog.Builder(this).setTitle("Nhật ký lỗi lần trước · "+Game.engineDisplay(g.engine)).setView(view).setNeutralButton("Sao chép",(d,w)->{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);if(cb!=null){cb.setPrimaryClip(ClipData.newPlainText("Nhật ký Godot",log));toast("Đã sao chép nhật ký");}}).setPositiveButton("Đóng",null).show();
  });
 }
 void godot3Unavailable(){new AlertDialog.Builder(this).setTitle("Yuri Godot 3 Plugin · Beta").setMessage("Cần plugin Godot 3.6.3 ARM64 cùng chữ ký Yuri. Không chạy bằng plugin 4.6.3. Chỉ hỗ trợ chơi game, chưa hỗ trợ Việt hóa hay Trainer; đây là bản thử nghiệm chưa công khai.").setPositiveButton("OK",null).show();}
 void godot47Unavailable(){new AlertDialog.Builder(this).setTitle("Yuri Godot 4.7.2 Plugin · Beta").setMessage("Đã nhận diện Godot 4.7.2 PCK v4. Cần plugin ARM64 4.7.2 cùng chữ ký Yuri. Yuri tự dùng plugin Internet nếu đã cài; nếu không, dùng plugin offline. Với EXE trực tiếp cần bản plugin mới (không giải nén). Không dùng plugin 4.6.3. Game yêu cầu module riêng như Spine có thể chưa tương thích.").setPositiveButton("OK",null).show();}
 void godotUnavailable(){new AlertDialog.Builder(this).setTitle("Yuri Godot Plugin · Beta").setMessage("Cần plugin Godot 4.6.3 ARM64 cùng chữ ký Yuri. Đây là bản thử nghiệm, chưa phát hành công khai; Việt hóa và Trainer chưa hỗ trợ. Không tải plugin không rõ nguồn.").setPositiveButton("OK",null).show();}
 void launchGodot(Game g){
  if(!GodotNative.installed(this,g)){if(g.embeddedExe()&&!Game.GODOT47.equals(g.engine)){new AlertDialog.Builder(this).setTitle("EXE Godot đã nhận diện").setMessage("Plugin "+g.engine+" hiện chỉ hỗ trợ PCK rời. Chưa có bản chạy EXE trực tiếp cho phiên bản này; giữ nguyên tệp gốc.").setPositiveButton("OK",null).show();}else if(Game.GODOT3.equals(g.engine))godot3Unavailable();else if(Game.GODOT47.equals(g.engine))godot47Unavailable();else godotUnavailable();return;}
  final Intent[] prepared={null};
  task("Đang kiểm tra PCK Godot",()->{prepared[0]=GodotNative.prepare(this,g);},()->{
   long[] sizes=prepared[0].getLongArrayExtra("sizes");long bytes=0;if(sizes!=null)for(long n:sizes)bytes+=n;
   String note=g.embeddedExe()?"Godot Beta đọc PCK nhúng trong EXE gốc qua plugin tách riêng, không chạy mã Windows, không giải nén, không sao chép tệp. Giữ tệp EXE ở vị trí hiện tại; lưu game riêng trong plugin.":String.format(Locale.US,"Godot Beta chạy PCK trong plugin tách riêng, không chạy EXE. Lần đầu sao chép riêng %.2f GiB PCK; lần sau dùng lại nếu không thay đổi. Chỉ mở trò chơi từ nguồn anh tin cậy.\n\nKhông ghi đè dữ liệu gốc; lưu game trong plugin. PO/POT chỉ xuất riêng; chưa tự áp dụng Việt hóa hoặc Trainer khi chơi.",bytes/(double)(1L<<30));
   final String launchPackage=prepared[0].getComponent().getPackageName();
   if(GodotNative.PKG47NET.equals(launchPackage)&&GodotNative.networkNoticeRequired(this,g))
    note+="\n\nPlugin Internet có thể kết nối máy chủ qua Wi-Fi hoặc dữ liệu di động. Save và nội dung tải nằm riêng; save offline cũ không bị xóa hoặc chuyển tự động.";
   else if(GodotNative.supportsNetwork(g)&&!GodotNative.PKG47NET.equals(launchPackage))
    note+="\n\nChưa có plugin Internet tương thích; đang dùng plugin offline.";
   new AlertDialog.Builder(this).setTitle(Game.GODOT3.equals(g.engine)?"Chạy Godot 3.6.3 · Beta":Game.GODOT47.equals(g.engine)?"Chạy Godot 4.7.2 · Beta":"Chạy Godot 4.6.3 · Beta").setMessage(note).setNegativeButton("Hủy",null).setPositiveButton("Chơi",(d,w)->{
    try{if(!launchPackage.equals(GodotNative.packageFor(this,g))){toast("Plugin Godot vừa thay đổi; hãy mở game lại.");return;}startActivity(prepared[0]);GodotNative.markLaunched(this,g,launchPackage);g.last=System.currentTimeMillis();save();returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();}catch(Exception ex){toast("Chưa mở được Godot: "+ex.getMessage());}
   }).show();
  });
 }
 void wolfAssist(Game g){
  android.content.SharedPreferences p=getSharedPreferences("wolf-config",0);int fps=p.getInt(g.id+"-fps",0);
  new AlertDialog.Builder(this).setTitle("WOLF RPG Beta • Hình ảnh / hiệu năng")
  .setSingleChoiceItems(new String[]{"Tự động · Giảm tải khi giật","60 FPS · Ưu tiên mượt","30 FPS · Giảm tải dựng hình"},fps==30?2:fps==60?1:0,(d,w)->{p.edit().putInt(g.id+"-fps",w==2?30:w==1?60:0).apply();d.dismiss();toast("Áp dụng khi khởi chạy lại game. Nhịp logic engine giữ nguyên.");})
  .setNeutralButton("Nhật ký lỗi",(d,w)->showGameErrorLog(g))
  .setNegativeButton("Đóng",null).show();
 }
 void wolfUnavailable(){new AlertDialog.Builder(this).setTitle("Yuri WOLF RPG").setMessage(android.os.Build.VERSION.SDK_INT<30?"WOLF cần Android 11 trở lên. Các engine khác vẫn dùng được.":"Runtime WOLF tích hợp chưa có trong bản Yuri này. Cài lại APK đầy đủ cùng phiên bản từ GitHub Releases. Không cần plugin riêng.").setPositiveButton("Đóng",null).show();}
 void launchWolf(Game g){
  if(!RuntimeManager.ready(this,Game.WOLF)){wolfUnavailable();return;}
  if(!Game.wolfProject(g.root())){toast("Không tìm thấy Data/BasicData/Game.dat + MapData hoặc Data.wolf");return;}
  File packed=new File(g.root(),"Data.wolf"),loose=new File(g.root(),"Data/BasicData/Game.dat");if(!loose.isFile()&&packed.isFile()&&packed.length()>Game.WOLF_ARCHIVE_MAX){toast("Data.wolf quá lớn (512 MiB). Hãy giải nén Data trước.");return;}
  g.last=System.currentTimeMillis();save();returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();
  try{startActivity(new Intent().setClassName(getPackageName(),"com.tyranor.runtime.wolf.LaunchActivity").putExtra("YURI_WOLF_GAME_ID",g.id).putExtra("YURI_WOLF_GAME_PATH",g.root().getCanonicalPath()).putExtra("YURI_WOLF_FPS",getSharedPreferences("wolf-config",0).getInt(g.id+"-fps",0)));}
  catch(Exception e){returningFromGame=false;onsRunningId=null;toast("Không mở được runtime WOLF");}
 }
 void launch(Game g,boolean rgssCompatibility,boolean skipLive){if(Game.GODOT3.equals(g.engine)||Game.GODOT.equals(g.engine)||Game.GODOT47.equals(g.engine)){launchGodot(g);return;}if(g.engine.equals("Ren'Py")){launchRenpy(g,skipLive);return;}if(g.linked&&!DirectFolder.readable(g.root())){new AlertDialog.Builder(this).setTitle("Không đọc được game đã liên kết").setMessage("Kiểm tra thẻ SD hoặc quyền quản lý tệp Android.").setNegativeButton("Hủy",null).setPositiveButton("Kiểm tra quyền",(d,w)->requestDirectAccess(null,null)).show();return;}if(Game.WOLF.equals(g.engine)){launchWolf(g);return;}if(g.engine.equals("RPG Maker 2000/2003")&&EasyRpgNative.installed(this)){final Intent[] nativeIntent={null};task("Đang chuẩn bị EasyRPG",()->{EasyRpgNative.mergeSaves(this,g);nativeIntent[0]=EasyRpgNative.prepare(this,g,skipLive);},()->{g.last=System.currentTimeMillis();save();returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();try{startActivity(nativeIntent[0]);}catch(Exception e){EasyRpgDiagnostics.launchFailed(this,g.id,nativeIntent[0].getStringExtra("SESSION_TOKEN"),e);returningFromGame=false;onsRunningId=null;toast("Không mở được Yuri EasyRPG: "+e.getMessage());}});return;}if(Game.rgss(g.engine)){if(!RuntimeManager.ready(this,g.engine)){toast("Runtime mkxp-z chưa sẵn sàng");return;}if(!g.root().isDirectory()){toast("Không tìm thấy thư mục game");return;}g.last=System.currentTimeMillis();save();returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();Intent i=new Intent().setClassName(getPackageName(),"com.hatkid.mkxpz.MainActivity");i.putExtra("mkxpz.game_path",g.path).putExtra("mkxpz.game_title",g.title).putExtra("mkxpz.game_id",g.id).putExtra("mkxpz.rgss",g.engine.equals("RPG Maker XP")?1:g.engine.equals("RPG Maker VX")?2:3);i.putExtra("yuri.rgss_compatibility",rgssCompatibility);returningFromGame=false;onsRunningId=null;task("Đang chuẩn bị VX Ace / RGSS",()->{com.hatkid.mkxpz.RgssGameLock.awaitPreviousProcessExit(this);try(com.hatkid.mkxpz.RgssGameLock ignored=com.hatkid.mkxpz.RgssGameLock.acquire(this,g.id)){if(!rgssCompatibility){yuri.vnsvault.shared.SessionLiveOverride.set(g.id,skipLive);YuriFonts.Entry selectedFont=YuriFonts.selected(this,g);java.util.ArrayList<String> mountedFontIds=new java.util.ArrayList<>(),fontMounts=new java.util.ArrayList<>();for(YuriFonts.Entry font:YuriFonts.rgssLaunchEntries(this,g)){try{YuriFonts.prepare(this,font);fontMounts.add(YuriFonts.mount(this,font).getAbsolutePath());mountedFontIds.add(font.id);}catch(Exception fontError){if(selectedFont!=null&&font.id.equals(selectedFont.id))throw fontError;/* Optional built-in must not block the game. */}}i.putStringArrayListExtra("yuri.font_mounts",fontMounts);File assist=AssistConfig.prepareRgss(this,g,mountedFontIds);if(assist!=null)i.putExtra("yuri.assist_path",assist.getAbsolutePath());}}},()->{returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();try{startActivity(i);}catch(Exception ex){returningFromGame=false;onsRunningId=null;toast("Lỗi mở mkxp-z: "+ex.getMessage());}});return;}if(!g.root().isDirectory()){toast("Không tìm thấy game. Kiểm tra thẻ SD.");return;}if(g.engine.equals("NScripter")){g.last=System.currentTimeMillis();save();returningFromGame=true;onsRunningId=g.id;onsStarted=System.currentTimeMillis();try{startActivity(new Intent(this,ONSActivity.class).putExtra("game",g.json().toString()));}catch(Exception e){toast(e.getMessage());}return;}if(!RuntimeManager.ready(this,g.engine)){new AlertDialog.Builder(this).setTitle("Cần runtime").setMessage("Tải engine chính thức để chơi offline sau khi cài. Game có thể không tương thích với WebAssembly.").setNegativeButton("Hủy",null).setPositiveButton("Tải và chơi",(d,w)->task("Đang cài runtime",()->RuntimeManager.install(this,g.engine),()->launch(g,rgssCompatibility,skipLive))).show();return;}g.last=System.currentTimeMillis();save();returningFromGame=true;try{startActivity(new Intent(this,PlayerActivity.class).putExtra("game",g.json().toString()).putExtra("yuri.skip_live_once",skipLive));}catch(Exception e){toast(e.getMessage());}}
}
