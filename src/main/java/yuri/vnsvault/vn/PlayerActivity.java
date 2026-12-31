package yuri.vnsvault.vn;
import android.app.*;import android.os.*;import android.content.*;import android.graphics.Color;import android.graphics.drawable.GradientDrawable;import android.view.*;import android.webkit.*;import android.widget.*;import java.io.*;import java.net.HttpURLConnection;import java.util.*;import org.json.*;
import com.hatkid.mkxpz.ui.QuickGameMenu;import com.hatkid.mkxpz.touch.TouchOverlay;import com.hatkid.mkxpz.touch.TouchLayout;import com.hatkid.mkxpz.touch.WebKeySpec;
public class PlayerActivity extends Activity {
 com.hatkid.mkxpz.RgssGameLock saveLock; Game g;volatile WebGameDiagnostics.Session webDiagnostic;volatile LocalServer server;WebView web;FrameLayout frame,controls;TouchOverlay touch;ImageButton controlMenu;QuickGameMenu quickMenu;WebPointerView pointerView;boolean webMouse=false,webDiagonal=true;long started;volatile boolean closing=false,easyNativeGet=false;boolean show=true,returnFromTranslator=false,loadErrorShown=false;String launchSource,launchTarget;TextView status;int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);} @Override public void onCreate(Bundle b){super.onCreate(b);setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().getDecorView().setSystemUiVisibility(5894);frame=new FrameLayout(this);frame.setBackgroundColor(Color.BLACK);setContentView(frame);status=new TextView(this);status.setText("Đang chuẩn bị trò chơi…");status.setTextColor(Color.WHITE);status.setGravity(17);frame.addView(status,new FrameLayout.LayoutParams(-1,-1));try{g=new Game(new JSONObject(getIntent().getStringExtra("game")));saveLock=com.hatkid.mkxpz.RgssGameLock.acquire(this,g.id);show=getSharedPreferences("gamepad",0).getBoolean(g.id+"-visible",false);}catch(Exception e){new AlertDialog.Builder(this).setTitle("Không thể mở game").setMessage(e.getMessage()).setPositiveButton("Quay lại",(d,w)->finish()).show();return;}webDiagnostic=WebGameDiagnostics.begin(this,g);new Thread(()->{try{LocalServer s=new LocalServer(this,g,getIntent().getBooleanExtra("yuri.skip_live_once",false));diagnosticStage(WebGameDiagnostics.Stage.SERVER_READY);try{s.checkLaunch();diagnosticStage(WebGameDiagnostics.Stage.LAUNCH_CHECKED);}catch(Exception ex){s.close();throw ex;}runOnUiThread(()->{if(closing){s.close();return;}server=s;try{initWeb();}catch(RuntimeException e){if(webDiagnostic==null)throw e;webDiagnostic.startupFailed(e);new AlertDialog.Builder(this).setTitle("Không thể tạo bộ hiển thị WebView").setMessage("Mở nhật ký lỗi lần trước trong cấu hình game để kiểm tra.").setCancelable(false).setPositiveButton("Về thư viện",(d,w)->finish()).show();}});}catch(Exception e){if(webDiagnostic!=null)webDiagnostic.startupFailed(e);runOnUiThread(()->{if(!closing&&!isFinishing())new AlertDialog.Builder(this).setTitle("Không thể chạy game").setMessage(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()).setCancelable(false).setPositiveButton("Quay lại",(d,w)->finish()).show();});}},"player-prepare").start();}
 void diagnosticStage(WebGameDiagnostics.Stage stage){WebGameDiagnostics.Session d=webDiagnostic;if(d!=null)d.stage(stage);}
 void reloadGame(){loadErrorShown=false;diagnosticStage(WebGameDiagnostics.Stage.RETRY);if(!closing&&web!=null&&server!=null){releaseWebInput();web.loadUrl(server.url());}}
 void initWeb(){launchSource=server.launchSource;launchTarget=server.launchTarget;frame.removeAllViews();web=new WebView(this);diagnosticStage(WebGameDiagnostics.Stage.WEBVIEW_CREATED);web.setBackgroundColor(Color.BLACK);WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setDatabaseEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setMediaPlaybackRequiresUserGesture(false);s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);s.setSupportZoom(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);String host=server.host();web.setWebViewClient(new WebViewClient(){
  boolean local(String url){return url.startsWith(host+"/")||url.equals(host);}
  boolean passive(String url){return url.startsWith("blob:")||url.startsWith("data:");}
  @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){String u=r.getUrl().toString();return !local(u)&&!passive(u);}
  @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
   String u=r.getUrl().toString();
   if(passive(u))return null;
   if(!local(u))return errorResponse(403,"Blocked","Yêu cầu ngoài game đã bị chặn.");
   if(EasyRpgWebPolicy.nativeGet(easyNativeGet,host,u,r.getMethod()))return null;
   // GET/HEAD are streamed straight from the app's loopback server. Never copy the game,
   // expose Android filesystem paths to WebView, or send local game content through a proxy.
   if("GET".equals(r.getMethod())||"HEAD".equals(r.getMethod()))return localResponse(u,r.getMethod(),r.getRequestHeaders());
   return null; // POST/PUT/DELETE retain native WebView handling, with session cookie.
  }
  @Override public void onPageStarted(WebView w,String url,android.graphics.Bitmap favicon){diagnosticStage(WebGameDiagnostics.Stage.PAGE_LOADING);}
  @Override public void onReceivedError(WebView w,WebResourceRequest req,WebResourceError error){if(webDiagnostic!=null)webDiagnostic.webError(false,req.isForMainFrame(),error.getErrorCode(),req.getUrl().toString());if(req.isForMainFrame()||easyCriticalResource(req.getUrl().toString()))showLoadError(error.getDescription().toString());}
  @Override public void onReceivedHttpError(WebView w,WebResourceRequest req,WebResourceResponse response){if(webDiagnostic!=null&&!(WebGameDiagnostics.isMvMz(g)&&server!=null&&(WebGameDiagnostics.expectedMissingSave(req.isForMainFrame(),response.getStatusCode(),req.getMethod(),req.getUrl().toString(),server.host())||WebGameDiagnostics.expectedMissingLanguageProbe(server.mvOptionalLocaleProbes,req.isForMainFrame(),response.getStatusCode(),req.getMethod(),req.getUrl().toString(),server.host(),req.getRequestHeaders()))))webDiagnostic.webError(true,req.isForMainFrame(),response.getStatusCode(),req.getUrl().toString());boolean critical=req.isForMainFrame()||easyCriticalResource(req.getUrl().toString());if(EasyRpgWebPolicy.fallback(easyNativeGet,critical,response.getStatusCode()))easyNativeGet=false;if(critical)showLoadError("HTTP "+response.getStatusCode()+" — "+response.getReasonPhrase());}
  @Override public void onPageFinished(WebView view,String url){if(!loadErrorShown){diagnosticStage(WebGameDiagnostics.Stage.PAGE_FINISHED);if(webDiagnostic!=null&&g!=null&&g.engine.equals("TyranoScript"))view.evaluateJavascript("!!(window.TYRANO&&window.TYRANO.kag&&window.TYRANO.kag.ftag&&window.TYRANO.kag.ftag.master_tag&&window.TYRANO.kag.ftag.master_tag.text)",r->{if(!closing&&view==web&&"true".equals(r))diagnosticStage(WebGameDiagnostics.Stage.TYRANO_READY);});resumeAudio();}}
  @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
   // A dead renderer cannot be reused. Leave saved data intact and let
   // the user choose when to reopen rather than automatically reset game.
   if(webDiagnostic!=null)webDiagnostic.finish(detail.didCrash()?WebGameDiagnostics.State.RENDER_CRASH:WebGameDiagnostics.State.RENDER_KILLED);
   boolean report=!closing&&!isFinishing();closing=true;webKeys.discard();
   if(web==view)web=null;
   try{if(quickMenu!=null)quickMenu.close();}catch(Exception ignored){}
   try{if(touch!=null)touch.releasePressed();}catch(Exception ignored){}
   try{if(pointerView!=null)pointerView.release();}catch(Exception ignored){}
   quickMenu=null;touch=null;pointerView=null;
   if(controls!=null){frame.removeView(controls);controls=null;}
   if(view!=null){android.view.ViewParent parent=view.getParent();if(parent instanceof android.view.ViewGroup)((android.view.ViewGroup)parent).removeView(view);view.destroy();}
   if(report)new AlertDialog.Builder(PlayerActivity.this).setTitle("Bộ hiển thị game đã dừng")
    .setMessage("Dữ liệu bản dịch và lần lưu game gần nhất vẫn được giữ. Hãy mở lại trò chơi từ thư viện để tiếp tục.")
    .setCancelable(false).setPositiveButton("Về thư viện",(d,w)->finish()).show();
   return true;
  }
 });web.setWebChromeClient(new WebChromeClient(){@Override public boolean onConsoleMessage(ConsoleMessage m){if(WebGameDiagnostics.supports(g)){WebGameDiagnostics.Session d=webDiagnostic;if(d!=null&&m.messageLevel()==ConsoleMessage.MessageLevel.ERROR)d.consoleError(m.message(),m.sourceId(),m.lineNumber());}else android.util.Log.d("LXGameEngine",m.message());return true;}});frame.addView(web,new FrameLayout.LayoutParams(-1,-1));controls=new FrameLayout(this);frame.addView(controls,new FrameLayout.LayoutParams(-1,-1));controls.setClickable(false);createControls();CookieManager cookies=CookieManager.getInstance();cookies.setAcceptCookie(true);cookies.setCookie(host,server.cookie()+"; Path=/; HttpOnly; SameSite=Strict",ok->{easyNativeGet=g!=null&&EasyRpgWebPolicy.enabled(g.engine,ok);if(!closing&&web!=null){if(Boolean.TRUE.equals(ok))diagnosticStage(WebGameDiagnostics.Stage.COOKIE_READY);web.loadUrl(server.url());}});started=System.currentTimeMillis();}
 WebResourceResponse errorResponse(int code,String reason,String message){
  return new WebResourceResponse("text/plain","UTF-8",code,reason,Collections.singletonMap("Cache-Control","no-store"),new ByteArrayInputStream(message.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
 }
 WebResourceResponse localResponse(String url,String method,Map<String,String> requestHeaders){
  HttpURLConnection conn=null;
  try{
   LocalServer current=server;if(current==null)return errorResponse(503,"Unavailable","Máy chủ game chưa sẵn sàng");
   conn=current.openLocal(url,method,requestHeaders);
   int code=conn.getResponseCode();String reason=conn.getResponseMessage();if(reason==null||reason.isEmpty())reason="HTTP "+code;
   if(code<200||code>=600||code>=300&&code<400){conn.disconnect();return errorResponse(502,"Bad Gateway","Phản hồi game không hợp lệ");}
   String type=conn.getContentType();if(type==null)type="application/octet-stream";String[] parts=type.split(";",2);String mime=parts[0].trim(),encoding=null;
   if(parts.length>1){String param=parts[1].trim();if(param.toLowerCase(Locale.ROOT).startsWith("charset="))encoding=param.substring(8).trim();}
   Map<String,String> headers=new LinkedHashMap<>();
   for(Map.Entry<String,List<String>> h:conn.getHeaderFields().entrySet()){String k=h.getKey();if(k!=null&&!Arrays.asList("connection","transfer-encoding","set-cookie").contains(k.toLowerCase(Locale.ROOT))&&h.getValue()!=null&&!h.getValue().isEmpty())headers.put(k,String.join(", ",h.getValue()));}
   InputStream data=code>=400?conn.getErrorStream():conn.getInputStream();if(data==null)data=new ByteArrayInputStream(new byte[0]);
   final HttpURLConnection closeConn=conn;InputStream streamed=new FilterInputStream(data){@Override public void close()throws IOException{try{super.close();}finally{closeConn.disconnect();}}};
   return new WebResourceResponse(mime,encoding,code,reason,headers,streamed);
  }catch(Exception e){if(conn!=null)conn.disconnect();if(!WebGameDiagnostics.supports(g))android.util.Log.w("LXGameEngine","local resource failed",e);return errorResponse(503,"Unavailable","Không đọc được dữ liệu game. Kiểm tra quyền đọc hoặc thẻ SD.");}
 }
 boolean easyCriticalResource(String url){if(g==null||!g.engine.equals("RPG Maker 2000/2003")||server==null)return false;String base=server.host()+"/__tsumigeya__/easyrpg/";if(!url.startsWith(base))return false;String rel=url.substring(base.length()).split("\\?",2)[0].toLowerCase(Locale.ROOT);return Arrays.asList("index.js","index.wasm","index.json","games/default/index.json","games/default/rpg_rt.ldb","games/default/rpg_rt.lmt").contains(rel);}
 void showLoadError(String error){
  runOnUiThread(()->{if(closing||loadErrorShown||isFinishing())return;loadErrorShown=true;new AlertDialog.Builder(this).setTitle("Không tải được game").setMessage(error+"\n\nKiểm tra thư mục game, quyền quản lý tệp hoặc thẻ SD. Có thể thử lại mà không cần sao chép game."+(g!=null&&g.engine.equals("RPG Maker 2000/2003")?"\nEasyRPG cần RPG_RT.ldb/.lmt và tài nguyên 2000/2003; RTP có thể đặt trong thư mục RTP cạnh game hoặc Download/Yuri VNSVault/RTP/EasyRPG.":"")).setNegativeButton("Về thư viện",(d,w)->finish()).setPositiveButton("Thử lại",(d,w)->reloadGame()).setCancelable(false).show();});
 }
 boolean rpgWeb(){return g!=null&&g.engine.startsWith("RPG Maker M");}
 void createControls(){
  pointerView=new WebPointerView(this,web);controls.addView(pointerView,new FrameLayout.LayoutParams(-1,-1));
  touch=new TouchOverlay(this,g.id,false,(code,down)->{WebKeySpec k=WebKeySpec.forAndroid(code);if(k!=null)sendVirtual(code,k,down);});
  android.content.SharedPreferences keys=getSharedPreferences("gamepad",0);webMouse=keys.getBoolean(g.id+"-mouse",false);webDiagonal=keys.getBoolean(g.id+"-diagonal",true);
  touch.setGlobal(68,100,webDiagonal);touch.setPointerView(pointerView);pointerView.enable(webMouse);controls.addView(touch,new FrameLayout.LayoutParams(-1,-1));touch.setVisibility(show?View.VISIBLE:View.GONE);
  touch.setListener(new TouchOverlay.Listener(){public void onLayoutSaved(TouchLayout layout){gameToast("Đã lưu phím ảo cho trò chơi này");}public void onEditorClosed(){touch.setVisibility(show?View.VISIBLE:View.GONE);controlMenu.setVisibility(View.VISIBLE);pointerView.enable(webMouse);}});
  controlMenu=QuickGameMenu.iconButton(this,QuickGameMenu.PAD,"Mở điều khiển game",false);
  FrameLayout.LayoutParams m=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.TOP|Gravity.RIGHT);m.setMargins(0,dp(14),dp(14),0);controls.addView(controlMenu,m);
  quickMenu=new QuickGameMenu(this);controls.addView(quickMenu,new FrameLayout.LayoutParams(-1,-1));quickMenu.setOnRefresh(this::refreshQuickMenu);quickMenu.setOnVisibility(open->controlMenu.setVisibility(open||touch.isEditing()?View.GONE:View.VISIBLE));quickMenu.setOnToolsVisibility(open->{if(open){touch.closeKeyboard();touch.setVisibility(View.GONE);pointerView.release();pointerView.enable(false);}else{touch.setVisibility(show?View.VISIBLE:View.GONE);pointerView.enable(webMouse&&!touch.isEditing());}});
  controlMenu.setOnClickListener(v->{touch.releasePressed();pointerView.release();if(!quickMenu.isOpen()&&!show){show=true;touch.setVisibility(View.VISIBLE);getSharedPreferences("gamepad",0).edit().putBoolean(g.id+"-visible",true).apply();}refreshQuickMenu();quickMenu.setAnchor(controlMenu);quickMenu.toggle();});
  {YuriChatBubble bubble=YuriChatBubble.add(controls,()->{if(quickMenu.isOpen()||touch.isEditing())return;touch.releasePressed();pointerView.release();openYuriChat();},56,true);quickMenu.setOnVisibility(open->{controlMenu.setVisibility(open||touch.isEditing()?View.GONE:View.VISIBLE);bubble.setVisibility(open||touch.isEditing()?View.GONE:View.VISIBLE);});}
  refreshQuickMenu();
 }
 void refreshQuickMenu(){if(quickMenu==null)return;boolean tyrano=g.engine.equals("TyranoScript");ArrayList<QuickGameMenu.Action> primary=new ArrayList<>(), tools=new ArrayList<>();
  primary.add(new QuickGameMenu.Action(QuickGameMenu.CURSOR,webMouse?"Tắt con trỏ":"Bật con trỏ",()->{webMouse=!webMouse;pointerView.enable(webMouse);getSharedPreferences("gamepad",0).edit().putBoolean(g.id+"-mouse",webMouse).apply();},webMouse));
  primary.add(new QuickGameMenu.Action(tyrano?QuickGameMenu.MENU:QuickGameMenu.STAR,"Công cụ trò chơi",null));
  primary.add(new QuickGameMenu.Action(show?QuickGameMenu.PAD_HIDDEN:QuickGameMenu.PAD,show?"Ẩn phím ảo":"Hiện phím ảo",()->{touch.closeKeyboard();show=!show;touch.setVisibility(show?View.VISIBLE:View.GONE);getSharedPreferences("gamepad",0).edit().putBoolean(g.id+"-visible",show).apply();}));
  primary.add(new QuickGameMenu.Action(webDiagonal?QuickGameMenu.DIAGONAL:QuickGameMenu.FOUR,webDiagonal?"Chuyển 4 hướng":"Chuyển 8 hướng",()->{webDiagonal=!webDiagonal;touch.setDiagonal(webDiagonal);getSharedPreferences("gamepad",0).edit().putBoolean(g.id+"-diagonal",webDiagonal).apply();},webDiagonal));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.EDIT,"Tạo / chỉnh phím ảo",()->{pointerView.release();controlMenu.setVisibility(View.GONE);touch.startEditor();}));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.KEYBOARD,touch.isKeyboardOpen()?"Đóng bàn phím":"Bàn phím",touch::toggleKeyboard,touch.isKeyboardOpen()));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.RESET,"Tải lại game",this::reloadGame));
  if(tyrano){
   LocalServer current=server;LiveTranslationSession currentLive=current==null?null:current.live;boolean live=currentLive!=null&&currentLive.enabled;String pair=TranslationLanguage.label(launchSource==null?"auto":launchSource)+" → "+TranslationLanguage.label(launchTarget==null?"vi":launchTarget);
   quickMenu.setToolDrawer("Yuri · TyranoScript",pair+" • "+(live?"Dịch trực tiếp đang bật":"Dịch trực tiếp đã tắt"),"Lưu tiến độ bằng menu gốc của game trước khi tải lại hoặc thoát.");
   tools.add(new QuickGameMenu.Action(QuickGameMenu.TRANSLATE,"Bản dịch & chế độ hiển thị",this::translation).section("VIỆT HÓA"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.LIVE,live?"Dịch trực tiếp · Đang bật":"Dịch trực tiếp · Đã tắt",this::liveMenu,live).section("VIỆT HÓA"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.EDIT,"Chỉnh bản dịch",this::editDialogue).section("VIỆT HÓA"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.SETTINGS,"Font / cỡ chữ / xuống dòng",this::showTyranoAppearance).section("VIỆT HÓA"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.TRAINER,"Trainer",this::openNativeTrainer).section("TRỢ GIÚP"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.AUDIO,"Âm thanh",()->{resumeAudio();gameToast("Chạm vào màn hình game và kiểm tra âm lượng đa phương tiện.");}).section("TRÒ CHƠI"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.ROTATE,"Xoay màn hình",()->setRequestedOrientation(getRequestedOrientation()==android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)).section("TRÒ CHƠI"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.RESET,"Tải lại game",this::reloadGame).section("TRÒ CHƠI"));
   tools.add(new QuickGameMenu.Action(QuickGameMenu.EXIT,"Thoát game",this::confirmExit).section("TRÒ CHƠI"));
  }else{
  tools.add(new QuickGameMenu.Action(QuickGameMenu.TRANSLATE,"Việt hóa",this::translation));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.LIVE,"Dịch trực tiếp",this::liveMenu));
  if(g.engine.equals("TyranoScript")||rpgWeb())tools.add(new QuickGameMenu.Action(QuickGameMenu.SETTINGS,"Font / cỡ chữ / xuống dòng",this::showTyranoAppearance));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.TRAINER,"Trainer",this::openNativeTrainer));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.ROTATE,"Xoay màn hình",()->setRequestedOrientation(getRequestedOrientation()==android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.RESET,"Tải lại game",this::reloadGame));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.AUDIO,"Âm thanh",()->{resumeAudio();gameToast("Chạm vào màn hình game và kiểm tra âm lượng đa phương tiện.");}));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.EDIT,"Chỉnh bản dịch",this::editDialogue));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.EXIT,"Thoát game",this::confirmExit));
  }
  tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Yuri AI",this::openYuriChat).section("TRỢ GIÚP"));
  quickMenu.setControls(primary,tools);
 }
 void openYuriChat(){
  YuriChatDialog.Cheat action=rpgWeb()?new YuriChatDialog.Cheat(){
   boolean ready(){return !closing&&web!=null&&getSharedPreferences("translation",0).getBoolean(g.id+"-trainer",false);}
   public void snapshot(java.util.function.Consumer<String> result){if(!ready()){result.accept("");return;}
    String js="(function(){try{if(typeof $gameParty==='undefined'||!$gameParty||typeof Scene_Map==='undefined'||!(SceneManager._scene instanceof Scene_Map))return null;function list(a,kind){return (a||[]).filter(function(x){return x&&x.id>0&&x.name;}).slice(0,90).map(function(x){return {type:kind,id:x.id,name:String(x.name).slice(0,65),stats:(x.params||[]).slice(0,8),owned:$gameParty.numItems(x)};});}return JSON.stringify({gold:$gameParty.gold(),items:list($dataItems,'item'),weapons:list($dataWeapons,'weapon'),armor:list($dataArmors,'armor')});}catch(e){return null;}})()";
    web.evaluateJavascript(js,r->{try{String data=new JSONArray("["+r+"]").getString(0);if(data.length()>YuriChatProtocol.MAX_INPUT){JSONObject obj=new JSONObject(data);for(String key:new String[]{"items","weapons","armor"}){JSONArray rows=obj.optJSONArray(key);if(rows!=null)while(rows.length()>30)rows.remove(rows.length()-1);}data=obj.toString();}result.accept(data.length()<=YuriChatProtocol.MAX_INPUT?data:"");}catch(Exception e){result.accept("");}});
   }
   public void apply(YuriChatProtocol.Reply r,java.util.function.Consumer<String> receipt){if(!ready()){receipt.accept("Chưa áp dụng: bật Trainer và vào game trước.");return;}try{web.evaluateJavascript(YuriChatProtocol.mvScript(r),answer->{try{JSONObject j=new JSONObject(new JSONArray("["+answer+"]").getString(0));receipt.accept("✓ "+j.getString("name")+": "+j.getInt("before")+" → "+j.getInt("after")+" · Đã áp dụng trong phiên chơi");}catch(Exception e){receipt.accept("Chưa áp dụng: chưa vào bản đồ, giá trị đã tối đa hoặc game không hỗ trợ.");}});}catch(Exception e){receipt.accept("Không áp dụng Cheat.");}}
  }:null;YuriChatDialog.show(this,g,action,null);
 }
 void openNativeTrainer(){if(rpgWeb()){web.evaluateJavascript("(function(){var a=window.TsumigeyaAssist;if(a&&typeof a.openYuriPanel==='function'){a.openYuriPanel();return true;}return false;})()",r->{if(!"true".equals(r))trainer();});}else trainer();}
 void trainer(){if(g.engine.startsWith("Ren'Py")){com.hatkid.mkxpz.YuriTrainer.show(this,AssistConfig.directory(this,g));return;}if(g.engine.equals("TyranoScript")||g.engine.equals("HTML5")){web.evaluateJavascript("document.getElementById('tsumigeya-assist-panel')?.shadowRoot?.getElementById('toggle')?.click()",null);return;}if(!g.engine.startsWith("RPG Maker M")){Toast.makeText(this,"Trainer hiện hỗ trợ MV/MZ",Toast.LENGTH_SHORT).show();return;}web.evaluateJavascript("typeof $gameParty !== 'undefined' && !!$gameParty",r->{if(!"true".equals(r)){Toast.makeText(this,"Hãy vào game và tải save trước",Toast.LENGTH_SHORT).show();return;}new AlertDialog.Builder(this).setTitle("Trainer • MV/MZ").setItems(new String[]{"Thêm vàng","Hồi HP/MP cả nhóm","Sửa biến số","Bật/tắt switch","Thêm vật phẩm (ID)","Thêm vũ khí (ID)","Thêm giáp (ID)","Tăng cấp cả nhóm","Bật/tắt tránh giao tranh","Bật/tắt xuyên tường","Kết thúc trận chiến"},(d,w)->{if(w==1){web.evaluateJavascript("$gameParty.members().forEach(function(a){a.recoverAll()})",null);return;}if(w==7){web.evaluateJavascript("$gameParty.members().forEach(function(a){a.changeLevel(a.level+1,false)})",null);return;}if(w==8){web.evaluateJavascript("if($gameSystem.isEncounterEnabled())$gameSystem.disableEncounter();else $gameSystem.enableEncounter()",null);return;}if(w==9){web.evaluateJavascript("$gamePlayer.setThrough(!$gamePlayer.isThrough())",null);return;}if(w==10){web.evaluateJavascript("if($gameParty.inBattle())BattleManager.processVictory()",null);return;}LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(20),0,dp(20),0);EditText id=new EditText(this);id.setInputType(2);id.setHint(w==0?"Số vàng":w>=4?"ID vật phẩm / trang bị":"ID biến / switch (> 0)");l.addView(id);EditText val=new EditText(this);val.setInputType(4098);val.setHint(w==3?"1 = bật, 0 = tắt":w>=4?"Số lượng":"Giá trị");if(w>1)l.addView(val);new AlertDialog.Builder(this).setTitle("Điều chỉnh trong phiên chơi hiện tại").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Áp dụng",(di,k)->{try{int i=Integer.parseInt(id.getText().toString()),v=w>1?Integer.parseInt(val.getText().toString()):0;if(i<0||(w>1&&i==0))throw new Exception();String js=w==0?"$gameParty.gainGold("+i+")":w==2?"if("+i+" < $dataSystem.variables.length)$gameVariables.setValue("+i+","+v+")":w==3?"if("+i+" < $dataSystem.switches.length)$gameSwitches.setValue("+i+","+(v!=0)+")":"(function(){var a="+(w==4?"$dataItems":w==5?"$dataWeapons":"$dataArmors")+"["+i+"];if(a)$gameParty.gainItem(a,"+v+");})()";web.evaluateJavascript(js,null);Toast.makeText(this,"Đã gửi lệnh. Lưu bằng menu của game.",Toast.LENGTH_SHORT).show();}catch(Exception ex){Toast.makeText(this,"Nhập số hợp lệ",Toast.LENGTH_SHORT).show();}}).show();}).show();});}
 void liveMenu(){if(!webTranslation()){gameToast("Dịch trực tiếp web hiện hỗ trợ RPG Maker MV/MZ và TyranoScript");return;}String[] services=Arrays.copyOf(yuri.vnsvault.shared.LiveChoices.LABELS,yuri.vnsvault.shared.LiveChoices.LABELS.length+1);services[services.length-1]="Dừng dịch trực tiếp";new AlertDialog.Builder(this).setTitle("Dịch trực tiếp • "+TranslationLanguage.label(AssistConfig.source(this,g))+" → "+TranslationLanguage.label(AssistConfig.target(this,g))).setSingleChoiceItems(services,yuri.vnsvault.shared.LiveChoices.index(ModelSettings.gameChoice(this,g)),(d,w)->{d.dismiss();if(w==services.length-1){getSharedPreferences("translation",0).edit().putBoolean(g.id+"-live",false).putBoolean(g.id+"-dictionary-only",true).apply();server.stopLive();web.evaluateJavascript("window.__YuriLive && window.__YuriLive.setEnabled(false)",null);gameToast("Đã dừng dịch trực tiếp");return;}final String choice=yuri.vnsvault.shared.LiveChoices.IDS[w],provider=yuri.vnsvault.shared.LiveChoices.provider(choice),model=yuri.vnsvault.shared.LiveChoices.model(choice);if(yuri.vnsvault.shared.LiveChoices.localModel(choice)&&!OfflineModels.supported(OfflineModels.get(choice),AssistConfig.source(this,g),AssistConfig.target(this,g))){new AlertDialog.Builder(this).setTitle("Chọn ngôn ngữ gốc/đích").setMessage("Model GGUF cần cặp ngôn ngữ cụ thể (ví dụ Tiếng Anh → Tiếng Việt), không dùng Tự nhận diện.").setPositiveButton("Mở xưởng Việt hóa",(di,k)->openInGameTranslator()).setNegativeButton("Hủy",null).show();return;}if(w==3&&!TranslationLanguage.mlKitCompatible(AssistConfig.source(this,g),AssistConfig.target(this,g))){gameToast("Cặp ngôn ngữ chưa hỗ trợ ML Kit. Hãy chọn lại trong Việt hóa.");return;}new AlertDialog.Builder(this).setTitle(services[w]).setMessage(yuri.vnsvault.shared.LiveChoices.localModel(provider)?"Dịch trên máy bằng model GGUF đã tải từ Cài đặt → Models. Không gửi văn bản lên mạng.":provider.equals("mlkit")?"Dịch hội thoại trên máy. Lần đầu cần Wi-Fi tải model. Câu dịch được lưu vào từ điển.":(g.engine.equals("TyranoScript")?"Chỉ văn bản cần dịch đang xuất hiện và vài câu tiếp theo gửi đến ":"Chỉ văn bản cần dịch đang xuất hiện trong game gửi đến ")+(provider.equals("index")?"API Index-Translate của Bilibili":provider.equals("google")?"Google Free không chính thức (có thể bị giới hạn)":"dịch vụ trong Models (có thể tính phí)")+". Không gửi save hay tệp game. Câu dịch được lưu vào từ điển.").setNegativeButton("Hủy",null).setPositiveButton("Bật dịch trực tiếp",(di,k)->OfflineReadinessUi.ensure(this,choice,AssistConfig.source(this,g),AssistConfig.target(this,g),()->{if(server==null||closing||isFinishing())return;getSharedPreferences("translation",0).edit().putBoolean(g.id+"-live",true).putString(g.id+"-live-provider",provider).putString(g.id+"-live-model",model).putBoolean(g.id+"-dictionary-only",false).putBoolean(g.id,true).putString(g.id+"-display","translated").apply();new Thread(()->{try{LocalServer active=server;if(active==null||!active.startLive(provider,model))return;runOnUiThread(()->{if(web!=null&&!closing&&server==active&&active.live!=null){web.evaluateJavascript("(function(){var a=window.TsumigeyaAssist;if(!a||!a.enableTranslation||!a.enableTranslation('translated'))return false;var l=window.__YuriLive;if(!l||!l.setEnabled)return false;l.setEnabled(true);return !!(l.isEnabled&&l.isEnabled());})()",result->{if(!closing&&server==active)gameToast("true".equals(result)?"Đã bật dịch trực tiếp. Câu mới sẽ dịch ngay khi xuất hiện.":"Chưa bật được bộ hiển thị dịch; hãy tải lại game và kiểm tra trạng thái.");});}});}catch(Exception e){getSharedPreferences("translation",0).edit().putBoolean(g.id+"-live",false).putBoolean(g.id+"-dictionary-only",true).apply();runOnUiThread(()->gameToast("Không bật được dịch trực tiếp: "+ProviderFailure.reason(e)));}},"start-live").start();})).show();}).show();}
 boolean webTranslation(){return g.engine.startsWith("RPG Maker M")||g.engine.equals("TyranoScript");}
 void gameToast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void openInGameTranslator(){try{if(!TranslationCore.supports(g)){gameToast("Engine này chưa hỗ trợ công cụ dịch");return;}if(webTranslation())web.evaluateJavascript("window.TsumigeyaAssist && window.TsumigeyaAssist.flushMissing && window.TsumigeyaAssist.flushMissing()",null);if(server!=null)server.stopLive();if(web!=null)web.evaluateJavascript("window.__YuriLive && window.__YuriLive.setEnabled(false)",null);getSharedPreferences("translation",0).edit().putBoolean(g.id+"-live",false).apply();returnFromTranslator=true;startActivity(new Intent(this,TranslatorActivity.class).putExtra("game",g.json().toString()));}catch(Exception e){returnFromTranslator=false;gameToast("Không mở được công cụ dịch");}}
 void applyGameTranslation(String mode,boolean report){if(!webTranslation()){if(report)gameToast("Hãy lưu game, mở lại để áp dụng bản dịch cho engine này.");return;}if(!launchSource.equals(AssistConfig.source(this,g))||!launchTarget.equals(AssistConfig.target(this,g))){if(report)gameToast("Đã đổi cặp ngôn ngữ. Hãy lưu và mở lại game để tránh trộn bản dịch.");return;}web.evaluateJavascript("(function(){var a=window.TsumigeyaAssist;if(!a||!a.enableTranslation)return false;return a.enableTranslation("+JSONObject.quote(mode)+");})()",result->{if(report)gameToast("true".equals(result)?"Đã áp dụng bản dịch cho các câu tiếp theo":"Không thể bật hỗ trợ dịch. Hãy lưu và mở lại game.");});}
 void editDialogue(){
  if(!webTranslation()||web==null){gameToast("Chỉnh trực tiếp web hiện hỗ trợ RPG Maker MV/MZ và TyranoScript.");return;}
  final String source=launchSource,target=launchTarget;
  if(!source.equals(AssistConfig.source(this,g))||!target.equals(AssistConfig.target(this,g))){gameToast("Cặp ngôn ngữ đã thay đổi. Hãy mở lại game.");return;}
  web.evaluateJavascript("window.__YuriLive&&window.__YuriLive.editingEntries?window.__YuriLive.editingEntries():[]",value->{
   if(closing)return;
   try{
    JSONArray rows=new JSONArray(value);ArrayList<yuri.vnsvault.shared.InGameEditor.Entry> entries=new ArrayList<>();
    for(int i=0;i<Math.min(40,rows.length());i++){JSONObject row=rows.getJSONObject(i);String raw=row.optString("source","");if(TranslationCore.useful(raw))entries.add(new yuri.vnsvault.shared.InGameEditor.Entry(raw,row.optString("translation","")));}
    yuri.vnsvault.shared.InGameEditor.open(this,entries,(original,translated,callback)->new Thread(()->{
     try{if(server==null||closing)throw new IOException("Game đã đóng.");server.editTranslation(original,translated,source,target);
      runOnUiThread(()->{if(web==null||closing){callback.finish(null);return;}web.evaluateJavascript("window.__YuriLive&&window.__YuriLive.applyManual("+JSONObject.quote(original)+","+JSONObject.quote(translated)+")",result->{if(!"true".equals(result))gameToast("Đã lưu; mở lại game để áp dụng.");callback.finish(null);});});
     }catch(Exception e){callback.finish(e.getMessage()==null?"Không lưu được bản dịch":e.getMessage());}
    },"edit-game-translation").start());
   }catch(Exception e){gameToast("Chưa có hội thoại gần đây. Hãy chơi tới đoạn hội thoại rồi thử lại.");}
  });
 }
 private boolean tyranoAppearanceBusy;
 void showTyranoAppearance(){
  final LocalServer active=server;
  if(active==null||web==null||closing||(!g.engine.equals("TyranoScript")&&!rpgWeb()))return;
  final boolean mv=rpgWeb();
  if(tyranoAppearanceBusy){gameToast("Đang áp dụng cấu hình hiển thị");return;}
  final SharedPreferences saved=getSharedPreferences("translation",0);
  List<YuriFonts.Entry> fonts=YuriFonts.entries(this);List<String> labels=new ArrayList<>();labels.add("Font gốc của game");
  String selected=saved.getString(g.id+YuriFonts.KEY,"");int choice=0;
  for(int i=0;i<fonts.size();i++){labels.add(fonts.get(i).label());if(fonts.get(i).id.equals(selected))choice=i+1;}
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(10),dp(18),dp(8));
  TextView hint=new TextView(this);hint.setText(mv?"Áp dụng font và cỡ chữ cho chữ game vẽ bằng engine; Word Wrap cho thoại. Chữ đã vẽ cần chuyển trang hoặc mở lại menu. Không đổi ảnh hoặc chữ vẽ riêng của plugin.":"Áp dụng trực tiếp cho thoại và lựa chọn chữ chuẩn; không đổi ảnh, chữ trang trí đặc biệt hoặc mã game.");box.addView(hint);
  Spinner picker=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);picker.setAdapter(adapter);picker.setSelection(choice);box.addView(picker);
  TextView preview=new TextView(this);preview.setText(YuriFonts.SAMPLE);preview.setTextSize(20);preview.setPadding(0,dp(8),0,dp(8));box.addView(preview);
  picker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
   public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View view,int pos,long id){preview.setTypeface(pos==0?android.graphics.Typeface.DEFAULT:YuriFonts.preview(PlayerActivity.this,fonts.get(pos-1)));}
   public void onNothingSelected(android.widget.AdapterView<?> parent){}
  });
  int initialSize=Math.max(50,Math.min(100,Math.round(saved.getFloat(g.id+"-font",.92f)*100)));
  TextView sizeLabel=new TextView(this);sizeLabel.setText("Cỡ chữ • "+initialSize+"%");box.addView(sizeLabel);
  SeekBar size=new SeekBar(this);size.setMax(50);size.setProgress(initialSize-50);box.addView(size);
  size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int value,boolean user){sizeLabel.setText("Cỡ chữ • "+(50+value)+"%");preview.setTextSize(20f*(50+value)/100f);}public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}});
  preview.setTextSize(20f*initialSize/100f);
  CheckBox wrap=new CheckBox(this);wrap.setText("Tự xuống dòng (Word Wrap)");wrap.setChecked(saved.getBoolean(g.id+"-wrap",true));box.addView(wrap);
  int initialWidth=Math.max(50,Math.min(100,saved.getInt(g.id+"-wrap-width",100)));
  TextView widthLabel=new TextView(this);widthLabel.setText("Độ rộng trong khung thoại • "+initialWidth+"%");box.addView(widthLabel);
  SeekBar width=new SeekBar(this);width.setMax(50);width.setProgress(initialWidth-50);width.setEnabled(wrap.isChecked());box.addView(width);
  wrap.setOnCheckedChangeListener((v,on)->width.setEnabled(on));
  width.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar bar,int value,boolean user){widthLabel.setText("Độ rộng trong khung thoại • "+(50+value)+"%");}public void onStartTrackingTouch(SeekBar bar){}public void onStopTrackingTouch(SeekBar bar){}});
  TextView language=new TextView(this);language.setText("Ngôn ngữ: "+TranslationLanguage.label(launchSource)+" → "+TranslationLanguage.label(launchTarget)+". Đổi cặp ngôn ngữ trong Xưởng rồi mở lại game.");box.addView(language);
  ScrollView scroll=new ScrollView(this);scroll.addView(box);
  new AlertDialog.Builder(this).setTitle(mv?"RPG Maker MV/MZ • Hiển thị":"TyranoScript • Hiển thị").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Áp dụng",(d,w)->{
   if(tyranoAppearanceBusy||closing||server!=active)return;
   int pos=picker.getSelectedItemPosition();String id=pos<=0?"":fonts.get(pos-1).id;
   int fontScale=50+size.getProgress(),wrapWidth=50+width.getProgress();boolean autoWrap=wrap.isChecked();tyranoAppearanceBusy=true;
   new Thread(()->{try{
    JSONObject config=mv?active.setMvAppearance(id,fontScale,autoWrap,wrapWidth):active.setTyranoAppearance(id,fontScale,autoWrap,wrapWidth);
    runOnUiThread(()->{if(closing||web==null||server!=active){tyranoAppearanceBusy=false;return;}
     web.evaluateJavascript(mv?"(function(){var a=window.TsumigeyaAssist;return !!(a&&a.applyMvAppearance&&a.applyMvAppearance("+config.toString()+"));})()":"(function(){var a=window.__YuriTyranoAppearance;return !!(a&&a.apply("+config.toString()+"));})()",result->{tyranoAppearanceBusy=false;gameToast("true".equals(result)?(mv?"Đã áp dụng font, cỡ chữ và xuống dòng cho lần vẽ tiếp theo":"Đã áp dụng font và xuống dòng"):"Đã lưu cấu hình; mở lại game để áp dụng");});
    });
   }catch(Exception e){runOnUiThread(()->{tyranoAppearanceBusy=false;if(!closing)gameToast("Không áp dụng được cấu hình: "+ProviderFailure.reason(e));});}},"tyrano-appearance").start();
  }).show();
 }
 private boolean translationTitlePending=false;
 void translation(){LocalServer active=server;if(active==null)return;final int[] entries={active.cachedDictionaryCount()};String subtitle=translationTitle(entries[0]);AlertDialog dialog=new AlertDialog.Builder(this).setTitle(subtitle).setItems(new String[]{"Mở xưởng dịch ngay","Bật bản dịch","Song ngữ","Hiện văn bản gốc","Kiểm tra trạng thái","Chỉnh sửa bản dịch trực tiếp"},(d,w)->{if(w==5){editDialogue();return;}if(w==0){openInGameTranslator();return;}if(w==4){if(webTranslation())web.evaluateJavascript("(function(){var a=window.TsumigeyaAssist,l=window.__YuriLive;return a?{ready:!!a.translationReady,count:a.dictionaryCount?a.dictionaryCount():0,errors:a.errors,live:l&&l.status?l.status():null}:null})()",r->translationStatus(entries[0],r));else gameToast(entries[0]+" bản dịch; mở lại game để nạp từ điển.");return;}if(entries[0]==0&&w!=3&&active.cachedDictionaryCount()==0){new AlertDialog.Builder(this).setTitle("Chưa có bản dịch").setMessage("Bật dịch không tự tạo bản dịch. Anh cần dịch văn bản hoặc nhập từ điển trước.").setPositiveButton("Mở xưởng dịch",(di,k)->openInGameTranslator()).setNegativeButton("Đóng",null).show();return;}if(!launchSource.equals(AssistConfig.source(this,g))||!launchTarget.equals(AssistConfig.target(this,g))){gameToast("Hãy mở lại game để dùng cặp ngôn ngữ đã chọn.");return;}String mode=w==1?"translated":w==2?"bilingual":"original";if(w==2&&g.engine.equals("TyranoScript")){gameToast("TyranoScript chỉ hỗ trợ bản dịch hoặc văn bản gốc.");return;}getSharedPreferences("translation",0).edit().putBoolean(g.id,w!=3).putString(g.id+"-display",mode).apply();applyGameTranslation(mode,true);}).show();
  if(!translationTitlePending){translationTitlePending=true;new Thread(()->{try{active.dictionarySnapshot();}catch(Exception ignored){}finally{runOnUiThread(()->{translationTitlePending=false;if(!closing&&server==active&&dialog.isShowing()){entries[0]=active.cachedDictionaryCount();dialog.setTitle(translationTitle(entries[0]));}});}},"game-dictionary-title").start();}
 }
 String translationTitle(int entries){return TranslationLanguage.label(launchSource)+" → "+TranslationLanguage.label(launchTarget)+" • "+(entries<0?"Đang kiểm tra bản dịch":entries+" bản dịch");}

 void translationStatus(int entries,String raw){
  String message;try{JSONObject state=new JSONObject(raw);StringBuilder b=new StringBuilder("Đã lưu: ").append(entries).append(" câu\nĐã nạp vào game: ").append(state.optInt("count")).append(" câu\nBộ hiển thị: ").append(state.optBoolean("ready")?"Sẵn sàng":"Chưa sẵn sàng");JSONObject live=state.optJSONObject("live");if(live!=null){String mode=live.optString("mode");b.append("\nChế độ: ").append("original".equals(mode)?"Văn bản gốc":"bilingual".equals(mode)?"Song ngữ":"Bản dịch").append("\nDịch trực tiếp: ").append(live.optBoolean("live")?"Đang bật":"Đã tắt").append("\nCâu hiện tại có bản dịch: ").append(live.optInt("saved")).append("/").append(live.optInt("lines")).append("\nĐã đưa vào hộp thoại: ").append(live.optInt("applied")).append("/").append(live.optInt("lines")).append("\nĐang chờ: ").append(live.optInt("pending"));if(!live.optString("error").isEmpty())b.append("\nLỗi dịch trực tiếp: ").append(live.optString("error"));}JSONArray errors=state.optJSONArray("errors");if(errors!=null&&errors.length()>0)b.append("\nLỗi: ").append(errors.optString(0));message=b.toString();}catch(Exception e){message="Chưa nhận được trạng thái bộ hiển thị. Hãy mở lại game nếu lỗi tiếp diễn.";}new AlertDialog.Builder(this).setTitle("Kiểm tra trạng thái Việt hóa").setMessage(message).setPositiveButton("Đóng",null).show();
 }
 void resumeAudio(){if(web!=null)web.evaluateJavascript("window.__YuriAudio && window.__YuriAudio.resume()",null);}
 private final WebHeldKeys webKeys=new WebHeldKeys(this::emitWebKey);
 private boolean webInputPaused;
 private void sendVirtual(int androidCode,WebKeySpec k,boolean down){
  if(web==null||closing||(down&&(webInputPaused||!hasWindowFocus())))return;
  webKeys.virtual(androidCode,k.key,k.code,k.number,down);
 }
 private void emitWebKey(String key,String code,int n,boolean down,boolean shift,boolean ctrl,boolean alt){
  if(web==null||closing)return;
  String js="(function(){var e=new KeyboardEvent('"+(down?"keydown":"keyup")+"',{key:"+JSONObject.quote(key)+",code:"+JSONObject.quote(code)+",shiftKey:"+shift+",ctrlKey:"+ctrl+",altKey:"+alt+",bubbles:true,cancelable:true});Object.defineProperty(e,'keyCode',{get:function(){return "+n+"}});Object.defineProperty(e,'which',{get:function(){return "+n+"}});(document.activeElement||document.body||document).dispatchEvent(e);})();";
  try{web.evaluateJavascript(js,null);}catch(RuntimeException unavailable){android.util.Log.d("LXGameEngine","Web key ignored: renderer unavailable");}
 }
 private void releaseWebInput(){
  // TouchOverlay owns touch counters. Clear them first, then balance any
  // outstanding physical and virtual DOM key states before WebView pause.
  try{if(touch!=null)touch.releasePressed();}finally{webKeys.releaseAll();}
 }
 @Override public boolean dispatchKeyEvent(KeyEvent e){
  int k=e.getKeyCode();String key=null,code=null;int n=0;
  switch(k){case KeyEvent.KEYCODE_DPAD_UP:key=code="ArrowUp";n=38;break;case KeyEvent.KEYCODE_DPAD_DOWN:key=code="ArrowDown";n=40;break;case KeyEvent.KEYCODE_DPAD_LEFT:key=code="ArrowLeft";n=37;break;case KeyEvent.KEYCODE_DPAD_RIGHT:key=code="ArrowRight";n=39;break;case KeyEvent.KEYCODE_BUTTON_A:key=code="Enter";n=13;break;case KeyEvent.KEYCODE_BUTTON_B:key=code="Escape";n=27;break;}
  if(key==null)return super.dispatchKeyEvent(e); // Native WebView keyboard/IME unchanged.
  int action=e.getAction();
  if(web!=null&&!closing&&(action==KeyEvent.ACTION_UP||action==KeyEvent.ACTION_DOWN&&!webInputPaused&&hasWindowFocus()))
   webKeys.physical(e.getDeviceId(),k,key,code,n,action==KeyEvent.ACTION_DOWN);
  return true;
 }
 void confirmExit(){new AlertDialog.Builder(this).setTitle("Thoát game?").setMessage("Hãy lưu tiến trình trong game trước khi thoát.").setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(d,w)->{if(webDiagnostic!=null)webDiagnostic.finish(WebGameDiagnostics.State.USER_QUIT);finish();}).show();} @Override public void onBackPressed(){if(quickMenu!=null&&quickMenu.back())return;if(touch!=null&&touch.isEditing()){touch.stopEditor(false);return;}if(touch!=null&&touch.isKeyboardOpen()){touch.closeKeyboard();return;}confirmExit();}
 private final Handler modelNoticeHandler=new Handler(Looper.getMainLooper());private LiveTranslationSession noticedModelFailure;private String noticedStartupFailure="";
 private final Runnable modelNotice=new Runnable(){public void run(){
  if(closing||isFinishing()||isDestroyed())return;
  LocalServer active=server;LiveTranslationSession session=active==null?null:active.live;
  if(hasWindowFocus()&&session!=null&&session!=noticedModelFailure&&!session.enabled&&!session.error.isEmpty()){
   noticedModelFailure=session;
   if(session.error.startsWith("ML Kit chưa tải:"))gameToast("ML Kit chưa có ngôn ngữ; vẫn chơi bằng bản dịch đã lưu.");
   else if(g.engine.equals("TyranoScript"))gameToast("Dịch trực tiếp đã dừng: "+session.error+". Bản dịch đã lưu vẫn dùng được.");

  }
  if(hasWindowFocus()&&active!=null&&g.engine.equals("TyranoScript")&&!active.liveStartupError.isEmpty()&&!active.liveStartupError.equals(noticedStartupFailure)){noticedStartupFailure=active.liveStartupError;gameToast("Không bật được dịch trực tiếp: "+noticedStartupFailure);}
  modelNoticeHandler.postDelayed(this,1000);
 }};
 @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&!closing)getWindow().getDecorView().setSystemUiVisibility(5894);else if(!focus){releaseWebInput();if(pointerView!=null)pointerView.release();}}
 @Override protected void onPause(){webInputPaused=true;releaseWebInput();super.onPause();if(pointerView!=null)pointerView.release();if(quickMenu!=null)quickMenu.close();if(pointerView!=null)pointerView.enable(false);modelNoticeHandler.removeCallbacks(modelNotice);if(web!=null)web.onPause();}@Override protected void onResume(){super.onResume();webInputPaused=false;if(pointerView!=null)pointerView.enable(webMouse&&touch!=null&&!touch.isEditing());modelNoticeHandler.removeCallbacks(modelNotice);modelNoticeHandler.post(modelNotice);if(web!=null){web.onResume();resumeAudio();if(returnFromTranslator){returnFromTranslator=false;if(AssistConfig.translationEnabled(this,g))applyGameTranslation(getSharedPreferences("translation",0).getString(g.id+"-display","translated"),true);}}}
 @Override protected void onDestroy(){if(webDiagnostic!=null)webDiagnostic.finish(isChangingConfigurations()?WebGameDiagnostics.State.CONFIG_CHANGED:WebGameDiagnostics.State.ACTIVITY_DESTROYED);webInputPaused=true;releaseWebInput();if(pointerView!=null)pointerView.release();closing=true;modelNoticeHandler.removeCallbacksAndMessages(null);if(started>0&&g!=null){try{android.content.SharedPreferences p=getSharedPreferences("library",0);JSONArray a=new JSONArray(p.getString("games","[]"));for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);if(j.optString("id").equals(g.id)){j.put("minutes",j.optLong("minutes")+Math.max(1,(System.currentTimeMillis()-started)/60000));j.put("last",System.currentTimeMillis());break;}}p.edit().putString("games",a.toString()).apply();}catch(Exception ignored){}}if(web!=null){web.stopLoading();web.destroy();}if(server!=null)server.close();if(saveLock!=null)try{saveLock.close();}catch(IOException ignored){}super.onDestroy();}
}
