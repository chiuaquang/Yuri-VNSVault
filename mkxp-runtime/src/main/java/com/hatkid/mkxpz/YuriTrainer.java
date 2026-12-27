package com.hatkid.mkxpz;

import android.app.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** Android UI for the Tsumigeya-inspired RGSS state/command bridge. No eval/code editor. */
public final class YuriTrainer {
    private static final int BG=Color.rgb(23,23,28), CARD=Color.rgb(34,34,41), FG=Color.rgb(244,244,246),
        MUTED=Color.rgb(165,165,177), GREEN=Color.rgb(120,222,174), BORDER=Color.rgb(57,57,67);
    private static final Set<String> PENDING=Collections.synchronizedSet(new HashSet<>());
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final Map<String,TrainerValueScan> SCAN_BASELINES=new LinkedHashMap<String,TrainerValueScan>(8,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,TrainerValueScan> e){return size()>8;}
    };
    private static synchronized TrainerValueScan scanBaseline(File dir,JSONObject state){
        String key=dir.getAbsolutePath()+"|"+state.optString("session");
        TrainerValueScan baseline=SCAN_BASELINES.get(key);
        if(baseline==null){baseline=new TrainerValueScan();SCAN_BASELINES.put(key,baseline);}return baseline;
    }
    private static final String[] TABS={"Thường dùng","Nhân vật","Vật phẩm","Vũ khí","Giáp","Biến","Công tắc","Trang bị","Tìm giá trị","Đã khóa"};
    private static final String[] CATEGORIES={"quick","actors","items","weapons","armors","variables","switches","equipment","scan","locks"};

    static JSONObject read(File f)throws Exception{
        try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[16384];int n;while((n=in.read(b))>0){if(out.size()+n>32*1024*1024)throw new IOException("Dữ liệu Trainer quá lớn");out.write(b,0,n);}return new JSONObject(out.toString("UTF-8"));
        }
    }
    private static JSONObject state(File dir)throws Exception{
        if(isRgss(dir)){
            File marker=new File(dir,"trainer-active");
            try(FileOutputStream out=new FileOutputStream(marker)){out.write(1);}
            // Snapshot generation is demand-driven. Wait off the UI thread
            // for a native frame to publish fresh state, never pause the game.
            long deadline=android.os.SystemClock.elapsedRealtime()+1800;
            File state=new File(dir,"state.json");
            while((!state.isFile()||System.currentTimeMillis()-state.lastModified()>1800)&&android.os.SystemClock.elapsedRealtime()<deadline)Thread.sleep(50);
        }
        JSONObject health=RgssHealth.read(dir);String issue=RgssHealth.error(health);if(!issue.isEmpty())throw new IOException(issue);
        File stateFile=new File(dir,"state.json");if(!stateFile.isFile())throw new IOException("ready".equals(health.optString("state"))?"Cầu nối đã nạp. Hãy vào game hoặc tải save rồi mở Trainer.":RgssHealth.waiting(health));
        JSONObject s=read(stateFile);long now=System.currentTimeMillis()/1000;
        if(!s.optBoolean("ready")||Math.abs(now-s.optLong("updated"))>10)
            throw new IOException("Vào game hoặc tải save trước khi dùng Trainer. Nếu đã vào game, kiểm tra bật Trainer và mở lại game.");
        return s;
    }
    static void send(Activity a,File dir,String action,String key,Object value){send(a,dir,action,key,value,null);}
    static void send(Activity a,File dir,String action,String key,Object value,Runnable done){
        send(a,dir,action,key,value,null,null,done);
    }
    private static void send(Activity a,File dir,String action,String key,Object value,String expectedSession,String expectedIdentity,Runnable done){
        String pending=dir.getAbsolutePath();
        if(!PENDING.add(pending)){toast(a,"Đang đợi lệnh trước hoàn tất.",false);return;}
        new Thread(()->{
            String result=null;
            try{
                JSONObject s=state(dir);
                if(expectedSession!=null&&(!expectedSession.equals(s.optString("session"))||!expectedIdentity.equals(s.optString("identity"))))throw new IOException("Phiên chơi đã đổi. Mở lại Trainer trước khi sửa.");
                long now=System.currentTimeMillis()/1000;String id=UUID.randomUUID().toString();
                JSONObject cmd=new JSONObject().put("id",id).put("identity",s.getString("identity")).put("session",s.getString("session")).put("expires",now+8).put("action",action).put("key",key).put("value",value==null?JSONObject.NULL:value);
                File temp=new File(dir,"command-"+id+".tmp");
                try{
                    try(OutputStream o=new FileOutputStream(temp)){o.write(cmd.toString().getBytes("UTF-8"));}
                    if(!temp.renameTo(new File(dir,"command.json")))throw new IOException("Không lưu được lệnh vào game");
                }finally{temp.delete();}
                boolean ack=false;
                for(int i=0;i<20;i++){
                    Thread.sleep(450);
                    JSONObject next;
                    try{next=read(new File(dir,"state.json"));}catch(Exception ignored){continue;}
                    if(!s.optString("session").equals(next.optString("session")))throw new IOException("Phiên chơi đã đổi. Mở Trainer và thử lại.");
                    if(id.equals(next.optString("ack"))){
                        ack=true;
                        if(!next.isNull("error")&&!next.optString("error").isEmpty())throw new IOException(next.optString("error"));
                        break;
                    }
                }
                if(!ack)throw new IOException("Game chưa xác nhận lệnh. Hãy quay lại game và kiểm tra lại giá trị.");
                result="Đã áp dụng vào game";
            }catch(Exception e){result=e.getMessage()==null?"Không thể áp dụng lệnh.":e.getMessage();}
            finally{PENDING.remove(pending);}
            String message=result; MAIN.post(()->{if(a.isFinishing()||a.isDestroyed())return;toast(a,message,!message.equals("Đã áp dụng vào game"));if(done!=null)done.run();});
        },"yuri-rgss-command").start();
    }
    private static void toast(Activity a,String s,boolean longer){Toast.makeText(a,s,longer?Toast.LENGTH_LONG:Toast.LENGTH_SHORT).show();}
    private static int dp(Activity a,float n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static GradientDrawable rounded(int fill,int stroke,int r,Activity a){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(a,r));if(stroke!=0)d.setStroke(dp(a,1),stroke);return d;}
    private static TextView label(Activity a,String text,int size,int color,boolean bold){
        TextView v=new TextView(a);v.setText(text);v.setTextSize(size);v.setTextColor(color);if(bold)v.setTypeface(null,Typeface.BOLD);return v;
    }
    private static LinearLayout vertical(Activity a){LinearLayout p=new LinearLayout(a);p.setOrientation(LinearLayout.VERTICAL);return p;}
    private static LinearLayout horizontal(Activity a){LinearLayout p=new LinearLayout(a);p.setOrientation(LinearLayout.HORIZONTAL);p.setGravity(Gravity.CENTER_VERTICAL);return p;}
    private static TextView button(Activity a,String text,boolean active,Runnable fn){
        TextView v=label(a,text,13,active?BG:FG,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(a,12),dp(a,9),dp(a,12),dp(a,9));
        v.setBackground(rounded(active?FG:CARD,active?0:BORDER,8,a));v.setOnClickListener(x->fn.run());return v;
    }
    private static void addCompact(Activity a,LinearLayout p,View v){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.setMargins(0,0,dp(a,6),dp(a,6));p.addView(v,lp);}
    private static AlertDialog.Builder dialog(Activity a){return new AlertDialog.Builder(a,AlertDialog.THEME_DEVICE_DEFAULT_DARK);}
    private static void confirm(Activity a,String title,Runnable fn){dialog(a).setTitle(title).setMessage("Thao tác thay đổi trạng thái game. Nên lưu game ở một ô dự phòng trước.").setPositiveButton("Áp dụng",(d,w)->fn.run()).setNegativeButton("Hủy",null).show();}

    private static boolean isRgss(File dir){
        try{String engine=read(new File(dir,"config.json")).optString("engine");return engine.equals("RPG Maker XP")||engine.equals("RPG Maker VX")||engine.equals("RPG Maker VX Ace");}catch(Exception ignored){return false;}
    }
    private static void enableTrainer(Activity a,File dir,boolean enabled,Runnable finished){
        new Thread(()->{
            String error="";
            try{
                android.os.Bundle request=new android.os.Bundle();request.putBoolean("enabled",enabled);
                android.os.Bundle reply=a.getContentResolver().call(android.net.Uri.parse("content://"+a.getPackageName()+".rgssTranslation"),"trainer",dir.getName(),request);
                if(reply==null||!reply.getBoolean("ok"))error=reply==null?"Không kết nối được cầu nối":reply.getString("error","Không bật được Trainer");
            }catch(Exception ex){error="Không kết nối được dịch vụ Yuri";}
            String problem=error;a.runOnUiThread(()->{if(a.isDestroyed()||a.isFinishing())return;if(!problem.isEmpty()){dialog(a).setTitle("Trainer").setMessage(problem).setPositiveButton("OK",null).show();return;}toast(a,enabled?"Đã bật Trainer":"Đã tắt Trainer",true);if(finished!=null)new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(finished,1200);});
        },"yuri-trainer-toggle").start();
    }

    public static void show(Activity a,File dir){
        try{
            File config=new File(dir,"config.json");JSONObject cfg=config.isFile()?read(config):new JSONObject();
            if(cfg.has("cheats")&&!cfg.optBoolean("cheats")){
                if(isRgss(dir)){dialog(a).setTitle("Bật Trainer / Cheat mod?").setMessage("Bật ngay trong phiên chơi. Chỉ chỉnh các giá trị được engine hỗ trợ, không chạy mã tùy ý.").setNegativeButton("Hủy",null).setPositiveButton("Bật",(d,w)->enableTrainer(a,dir,true,()->show(a,dir))).show();return;}
                throw new IOException("Trainer đang tắt. Vào cấu hình game ở Yuri VNSVault, bật Trainer rồi mở lại game.");
            }
            if(isRgss(dir)){
                new Thread(()->{
                    try{JSONObject s=state(dir);MAIN.post(()->{if(!a.isDestroyed()&&!a.isFinishing())new Screen(a,dir,s).show();});}
                    catch(Exception e){MAIN.post(()->{if(!a.isDestroyed()&&!a.isFinishing())dialog(a).setTitle("Trainer chưa sẵn sàng").setMessage(e.getMessage()==null?"Vào game rồi thử lại.":e.getMessage()).setPositiveButton("OK",null).show();});}
                },"yuri-trainer-open").start();
                return;
            }
            JSONObject s=state(dir);
            new Screen(a,dir,s).show();
        }catch(Exception e){dialog(a).setTitle("Trainer chưa sẵn sàng").setMessage(e.getMessage()==null?"Mở game và bật Trainer trong Yuri VNSVault.":e.getMessage()).setPositiveButton("OK",null).show();}
    }

    private static final class Screen {
        final Activity a; final File dir; JSONObject snapshot; final Dialog window;
        final LinearLayout shell,tabs,content; final TextView status;
        int tab=0; String search=""; boolean nonzero=false;
        final TrainerValueScan scanBaseline;Runnable listRefresh;boolean refreshing=false;
        final String openedSession,openedIdentity;
        Screen(Activity a,File dir,JSONObject s){
            this.a=a;this.dir=dir;this.snapshot=s;this.scanBaseline=scanBaseline(dir,s);this.openedSession=s.optString("session");this.openedIdentity=s.optString("identity");if(!s.has("quickState"))tab=5;
            window=new Dialog(a);window.requestWindowFeature(Window.FEATURE_NO_TITLE);window.setOnDismissListener(d->{MAIN.removeCallbacks(autoRefresh);if(isRgss(dir))new File(dir,"trainer-active").delete();});
            shell=vertical(a);shell.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,10));shell.setBackground(rounded(BG,BORDER,16,a));
            LinearLayout header=horizontal(a);TextView title=label(a,"Yuri Trainer",20,FG,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            addCompact(a,header,button(a,"Làm mới",false,this::refresh));if(isRgss(dir))addCompact(a,header,button(a,"Tắt",false,()->{window.dismiss();enableTrainer(a,dir,false,null);}));addCompact(a,header,button(a,"Đóng",true,window::dismiss));shell.addView(header);
            status=label(a,"",12,GREEN,false);shell.addView(status);
            HorizontalScrollView hs=new HorizontalScrollView(a);hs.setHorizontalScrollBarEnabled(false);tabs=horizontal(a);hs.addView(tabs);shell.addView(hs);
            content=vertical(a);shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));window.setContentView(shell);
        }
        void show(){
            draw();window.show();Window w=window.getWindow();if(w!=null){
                int width=a.getResources().getDisplayMetrics().widthPixels,height=a.getResources().getDisplayMetrics().heightPixels;
                w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(Math.min(width-dp(a,16),dp(a,820)),Math.min(height-dp(a,16),dp(a,500)));
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
            MAIN.postDelayed(autoRefresh,1500);
        }
        final Runnable autoRefresh=new Runnable(){public void run(){
            if(!window.isShowing()||a.isDestroyed()||a.isFinishing())return;
            readFresh(false);MAIN.postDelayed(this,1500);
        }};
        void readFresh(boolean redraw){
            if(!window.isShowing()||refreshing)return;refreshing=true;
            new Thread(()->{
                JSONObject next=null;String error="";
                try{next=state(dir);}catch(Exception e){error=e.getMessage()==null?"Chưa nhận dữ liệu mới từ game":e.getMessage();}
                final JSONObject update=next;final String message=error;
                MAIN.post(()->{
                    refreshing=false;if(!window.isShowing()||a.isDestroyed())return;
                    if(update==null){status.setTextColor(MUTED);status.setText(message);return;}
                    if(!openedSession.equals(update.optString("session"))||!openedIdentity.equals(update.optString("identity"))){window.dismiss();toast(a,"Phiên game đã thay đổi. Mở lại Trainer.",true);return;}
                    snapshot=update;if(redraw)draw();else{updateStatus();if(listRefresh!=null)listRefresh.run();}
                });
            },"yuri-trainer-refresh").start();
        }
        void refresh(){readFresh(true);}
        void command(String act,String key,Object value){send(a,dir,act,key,value,openedSession,openedIdentity,this::refresh);}
        void updateStatus(){
            JSONObject qs=snapshot.optJSONObject("quickState");status.setTextColor(GREEN);
            status.setText("● Đã kết nối · "+(qs!=null&&qs.optBoolean("inBattle")?"Trong trận chiến":"Đang chơi")+(qs!=null?" · Vàng "+qs.optString("gold","0"):"")+(lockedCount()>0?" · "+lockedCount()+" khóa":""));
        }
        void draw(){
            JSONObject qs=snapshot.optJSONObject("quickState");listRefresh=null;updateStatus();
            tabs.removeAllViews();for(int i=0;i<TABS.length;i++){final int n=i;addCompact(a,tabs,button(a,TABS[i],tab==i,()->{tab=n;search="";nonzero=false;draw();}));}
            content.removeAllViews();
            if(tab==0){quick(qs);return;}if(tab==7){equipment();return;}
            EditText query=new EditText(a);query.setSingleLine(true);query.setTextColor(FG);query.setHintTextColor(MUTED);query.setTextSize(14);query.setHint("Tìm ID, tên hoặc giá trị");query.setText(search);
            LinearLayout filter=horizontal(a);filter.addView(query,new LinearLayout.LayoutParams(0,-2,1));
            if(tab>=2&&tab<=6){addCompact(a,filter,button(a,nonzero?"Có giá trị":"Tất cả",nonzero,()->{nonzero=!nonzero;draw();}));}
            if(tab>=2&&tab<=4)addCompact(a,filter,button(a,"Đặt cả nhóm",false,()->number("Số lượng mỗi mục",99L,0,999,value->confirm(a,"Đổi số lượng cả nhóm?",()->{try{command("exec","itemAll",new JSONObject().put("kind",tab-2).put("count",value));}catch(Exception ignored){}}))));
            content.addView(filter);
            if(tab==8){
                LinearLayout scan=horizontal(a);
                addCompact(a,scan,button(a,scanBaseline.step()==0?"Quét lần đầu":"Quét tiếp",true,this::scanChooser));
                addCompact(a,scan,button(a,"Quét mới",false,()->{scanBaseline.clear();draw();}));
                content.addView(scan);
                content.addView(label(a,scanBaseline.step()==0?"Nhập số đã biết hoặc quét giá trị chưa biết. Chơi tiếp, thay đổi số rồi mở lại để quét tiếp.":"Lần quét "+scanBaseline.step()+" • "+scanBaseline.count()+" kết quả. Chơi tiếp rồi quét để thu hẹp.",12,MUTED,false));
            }
            ListView list=new ListView(a);list.setDivider(new android.graphics.drawable.ColorDrawable(BORDER));list.setDividerHeight(dp(a,1));content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
            TextView count=label(a,"",12,MUTED,false);content.addView(count);
            ArrayList<JSONObject> filtered=new ArrayList<>();
            ArrayList<String> names=new ArrayList<>();
            ArrayAdapter<String> adapter=textAdapter(names);list.setAdapter(adapter);
            Runnable apply=()->{
                filtered.clear();names.clear();JSONArray rows=snapshot.optJSONArray("variables");
                if(rows!=null)for(int i=0;i<rows.length();i++){
                    JSONObject r=rows.optJSONObject(i);if(r==null||!matchesTab(r))continue;
                    String key=r.optString("key");String name=(key.startsWith("item:")?"#"+key.substring(key.lastIndexOf(':')+1)+" ":"")+r.optString("name")+"   ·   "+r.optString("value")+(r.optBoolean("locked")?"  [Khóa]":"");
                    if(tab==8&&scanBaseline.old(key)!=null)name+=" · trước: "+scanBaseline.old(key);
                    if(nonzero&&(r.opt("value") instanceof Number&&((Number)r.opt("value")).doubleValue()==0||Boolean.FALSE.equals(r.opt("value"))))continue;
                    if((name+" "+r.optString("key")).toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))){filtered.add(r);names.add(name);}
                }
                adapter.notifyDataSetChanged();count.setText(filtered.size()+" mục · Chạm để đổi hoặc khóa giá trị");
            };
            query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int x,int y,int z){}public void onTextChanged(CharSequence s,int x,int y,int z){search=s.toString();apply.run();}public void afterTextChanged(Editable e){}});
            list.setOnItemClickListener((p,v,i,id)->{if(i<filtered.size())edit(filtered.get(i));});listRefresh=apply;apply.run();
        }
        ArrayAdapter<String> textAdapter(ArrayList<String> rows){return new ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,rows){
            @Override public View getView(int position,View convert,android.view.ViewGroup parent){View v=super.getView(position,convert,parent);if(v instanceof TextView){((TextView)v).setTextColor(FG);((TextView)v).setTextSize(14);}return v;}
        };}
        boolean matchesTab(JSONObject row){
            if(tab==9)return row.optBoolean("locked");
            if(tab==8)return TrainerValueScan.number(row.opt("value"))!=null&&scanBaseline.contains(row.optString("key"));
            if(!snapshot.has("quickState"))return tab==5;
            String cat=row.optString("category"),key=row.optString("key");
            if(cat.isEmpty()){
                if(key.startsWith("actor:"))cat="actors";else if(key.startsWith("item:0:"))cat="items";else if(key.startsWith("item:1:"))cat="weapons";else if(key.startsWith("item:2:"))cat="armors";else if(key.startsWith("variables:"))cat="variables";else if(key.startsWith("switches:"))cat="switches";
            }
            return CATEGORIES[tab].equals(cat);
        }
        void scanChooser(){
            TrainerValueScan.Mode[] modes=TrainerValueScan.modes(scanBaseline.step()>0);
            String[] labels=new String[modes.length];for(int i=0;i<modes.length;i++)labels[i]=modes[i].label;
            dialog(a).setTitle(scanBaseline.step()==0?"Quét giá trị lần đầu":"Quét tiếp trong kết quả trước").setItems(labels,(d,w)->scanInput(modes[w])).setNegativeButton("Hủy",null).show();
        }
        void scanInput(TrainerValueScan.Mode mode){
            if(mode.inputs==0){performScan(mode,null,null);return;}
            LinearLayout form=vertical(a);form.setPadding(dp(a,18),0,dp(a,18),0);
            EditText first=new EditText(a),second=new EditText(a);
            for(EditText field:new EditText[]{first,second}){field.setSingleLine(true);field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);}
            first.setHint(mode.inputs==2?"Giới hạn thứ nhất":"Giá trị");form.addView(first);
            if(mode.inputs==2){second.setHint("Giới hạn thứ hai");form.addView(second);}
            dialog(a).setTitle(mode.label).setView(form).setPositiveButton("Quét",(d,w)->{
                try{performScan(mode,Double.valueOf(first.getText().toString().trim().replace(',','.')),mode.inputs==2?Double.valueOf(second.getText().toString().trim().replace(',','.')):null);}
                catch(NumberFormatException e){toast(a,"Nhập số hợp lệ",true);}
            }).setNegativeButton("Hủy",null).show();
        }
        void performScan(TrainerValueScan.Mode mode,Double first,Double second){
            try{
                JSONObject next=state(dir);
                if(!openedSession.equals(next.optString("session"))||!openedIdentity.equals(next.optString("identity")))throw new IOException("Phiên game đã thay đổi. Mở lại Trainer.");
                snapshot=next;Map<String,Object> values=new LinkedHashMap<>();JSONArray rows=next.optJSONArray("variables");
                if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r!=null)values.put(r.optString("key"),r.opt("value"));}
                scanBaseline.scan(values,mode,first,second);draw();
            }catch(Exception e){toast(a,e.getMessage()==null?"Không quét được giá trị":e.getMessage(),true);}
        }
        int lockedCount(){int n=0;JSONArray rows=snapshot.optJSONArray("variables");if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r!=null&&r.optBoolean("locked"))n++;}return n;}
        void quick(JSONObject qs){
            ScrollView scroll=new ScrollView(a);LinearLayout body=vertical(a);scroll.addView(body);content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
            if(qs==null){body.addView(label(a,"Phiên bản này chỉ hỗ trợ tìm và sửa giá trị.",14,MUTED,false));return;}
            LinearLayout gold=card(body,"Vàng và đội hình");gold.addView(label(a,qs.optString("gold","0"),23,FG,true));
            LinearLayout row=horizontal(a);
            addCompact(a,row,button(a,"Đặt vàng",true,()->number("Vàng mục tiêu",qs.optLong("gold"),0,Long.MAX_VALUE,v->command("set","gold",v))));
            addCompact(a,row,button(a,"+10.000",false,()->command("exec","goldAdd",10000L)));
            addCompact(a,row,button(a,"+100.000",false,()->command("exec","goldAdd",100000L)));
            gold.addView(row);
            JSONObject goldRow=null;JSONArray all=snapshot.optJSONArray("variables");if(all!=null)for(int i=0;i<all.length();i++){JSONObject r=all.optJSONObject(i);if(r!=null&&"gold".equals(r.optString("key"))){goldRow=r;break;}}
            if(goldRow!=null){final JSONObject entry=goldRow;addCompact(a,gold,button(a,entry.optBoolean("locked")?"Mở khóa vàng":"Khóa vàng",false,()->command(entry.optBoolean("locked")?"unlock":"lock","gold",entry.opt("value"))));}
            row=horizontal(a);addCompact(a,row,button(a,"Hồi cả đội",true,()->command("exec","recover",true)));
            if(qs.optBoolean("inBattle")){addCompact(a,row,button(a,"Thắng trận",false,()->confirm(a,"Thắng trận hiện tại?",()->command("exec","battleWin",true))));addCompact(a,row,button(a,"Rút lui",false,()->confirm(a,"Rút lui khỏi trận?",()->command("exec","battleEscape",true))));}
            gold.addView(row);
            LinearLayout move=card(body,"Khám phá và tốc độ");
            toggle(move,"Đi xuyên tường",qs.optBoolean("clip"),v->command("exec","clip",v));
            toggle(move,"Bỏ giao tranh ngẫu nhiên",qs.optBoolean("encounter"),v->command("exec","encounter",v));
            toggle(move,"Bỏ hoạt ảnh chiến đấu",qs.optBoolean("skipAnimation"),v->command("exec","skipAnimation",v));
            selectNumber(move,"Tốc độ game",1,5,qs.optInt("speed",1),v->command("exec","speed",v));
            selectNumber(move,"Tốc độ di chuyển",1,6,qs.optInt("moveSpeed",4),v->command("exec","moveSpeed",v));
            LinearLayout reset=card(body,"Khóa và trạng thái");
            reset.addView(label(a,"Khóa áp dụng trong phiên chơi. Không sửa dữ liệu game gốc; lưu game để giữ các giá trị đã đổi.",12,MUTED,false));
            addCompact(a,reset,button(a,"Tắt cheat và mở mọi khóa",false,()->confirm(a,"Đặt lại Trainer?",()->command("reset","",null))));
        }
        LinearLayout card(LinearLayout parent,String title){LinearLayout c=vertical(a);c.setPadding(dp(a,10),dp(a,8),dp(a,10),dp(a,8));c.setBackground(rounded(CARD,BORDER,10,a));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(a,6),0,dp(a,7));parent.addView(c,lp);c.addView(label(a,title,15,FG,true));return c;}
        void toggle(LinearLayout p,String title,boolean v,java.util.function.Consumer<Boolean> fn){
            Switch sw=new Switch(a);sw.setText(title);sw.setTextColor(FG);sw.setTextSize(14);sw.setChecked(v);sw.setOnCheckedChangeListener((b,x)->fn.accept(x));p.addView(sw,new LinearLayout.LayoutParams(-1,-2));
        }
        void selectNumber(LinearLayout p,String title,int min,int max,int current,java.util.function.IntConsumer callback){
            p.addView(label(a,title+" · "+current,13,MUTED,false));
            LinearLayout row=horizontal(a);for(int i=min;i<=max;i++){final int num=i;addCompact(a,row,button(a,String.valueOf(i),current==i,()->callback.accept(num)));}p.addView(row);
        }
        void edit(JSONObject row){
            final String key=row.optString("key");Object old=row.opt("value");final String title=row.optString("name");
            if(old instanceof Boolean){
                boolean value=(Boolean)old;dialog(a).setTitle(title).setMessage(value?"Hiện tại: Bật":"Hiện tại: Tắt")
                    .setPositiveButton(value?"Tắt":"Bật",(d,w)->command("set",key,!value))
                    .setNeutralButton(row.optBoolean("locked")?"Mở khóa":"Khóa",(d,w)->command(row.optBoolean("locked")?"unlock":"lock",key,value)).setNegativeButton("Hủy",null).show();return;
            }
            if(old instanceof String&&!snapshot.has("quickState")){
                EditText txt=new EditText(a);txt.setSingleLine(true);txt.setText((String)old);dialog(a).setTitle(title).setView(txt)
                    .setPositiveButton("Đổi",(d,w)->command("set",key,txt.getText().toString())).setNeutralButton("Khóa",(d,w)->command("lock",key,txt.getText().toString())).setNegativeButton("Hủy",null).show();return;
            }
            if(!(old instanceof Number)){toast(a,"Game không hỗ trợ sửa kiểu giá trị này.",true);return;}
            EditText e=new EditText(a);e.setText(String.valueOf(old));e.setSelectAllOnFocus(true);e.setSingleLine(true);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            dialog(a).setTitle(title).setView(e).setNegativeButton(row.optBoolean("locked")?"Mở khóa":"Hủy",(d,w)->{if(row.optBoolean("locked"))command("unlock",key,null);})
                .setNeutralButton("Khóa",(d,w)->parse(e,old,key,"lock")).setPositiveButton("Đổi",(d,w)->parse(e,old,key,"set")).show();
        }
        void parse(EditText e,Object old,String key,String action){
            try{String input=e.getText().toString().trim();Object value;if(key.startsWith("variables:")&&(input.contains(".")||input.contains("e")||input.contains("E"))){double n=Double.parseDouble(input);if(!Double.isFinite(n)||Math.abs(n)>1e12)throw new NumberFormatException();value=n;}else{long n=Long.parseLong(input);if(n>1000000000000L||n< -1000000000000L)throw new NumberFormatException();value=n;}
                command(action,key,value);
            }catch(Exception ex){toast(a,"Giá trị không hợp lệ",true);}
        }
        void number(String title,long old,long min,long max,java.util.function.LongConsumer fn){
            EditText e=new EditText(a);e.setSingleLine(true);e.setText(Long.toString(old));e.setSelectAllOnFocus(true);e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
            dialog(a).setTitle(title).setView(e).setPositiveButton("Áp dụng",(d,w)->{try{long n=Long.parseLong(e.getText().toString().trim());if(n<min||n>max)throw new NumberFormatException();fn.accept(n);}catch(Exception ex){toast(a,"Giá trị ngoài phạm vi",true);}}).setNegativeButton("Hủy",null).show();
        }
        void equipment(){
            JSONArray slots=snapshot.optJSONArray("equipment");ArrayList<JSONObject> rows=new ArrayList<>();ArrayList<String> names=new ArrayList<>();
            if(slots!=null)for(int i=0;i<slots.length();i++){JSONObject r=slots.optJSONObject(i);if(r==null)continue;rows.add(r);names.add(r.optString("actor")+" · Ô "+(r.optInt("slot")+1)+" · "+r.optString("name"));}
            if(rows.isEmpty()){content.addView(label(a,"Game này chưa cung cấp ô trang bị hỗ trợ chỉnh sửa.",14,MUTED,false));return;}
            content.addView(label(a,"Chỉ chọn trang bị cùng loại và phù hợp nghề nhân vật.",12,MUTED,false));
            ListView list=new ListView(a);list.setAdapter(textAdapter(names));content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
            list.setOnItemClickListener((p,v,i,id)->chooseEquip(rows.get(i)));
        }
        void chooseEquip(JSONObject slot){
            JSONArray options=slot.optJSONArray("options");ArrayList<String> names=new ArrayList<>();ArrayList<Integer> ids=new ArrayList<>();names.add("Tháo trang bị");ids.add(0);
            if(options!=null)for(int i=0;i<options.length();i++){JSONObject r=options.optJSONObject(i);if(r==null)continue;ids.add(r.optInt("id"));names.add("#"+r.optInt("id")+" "+r.optString("name"));}
            dialog(a).setTitle(slot.optString("actor")+" · Trang bị").setItems(names.toArray(new String[0]),(d,w)->{try{JSONObject value=new JSONObject().put("actor",slot.optInt("actorId")).put("slot",slot.optInt("slot")).put("item",ids.get(w));command("exec","equip",value);}catch(Exception ignored){}}).setNegativeButton("Hủy",null).show();
        }
    }
}
