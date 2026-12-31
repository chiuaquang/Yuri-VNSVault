// Optional replay of the user-provided WOLF bug-report fixture. No game assets,
// dialogue, paths, images or save files are included. This is a host-only
// input regression; it does not establish physical Android frame timing.
// Internal inspection is limited to numeric state and VM call IDs.
// Optional read-only audit against a user's lawfully provided local Data folder.
// No game resources or text are embedded, logged, or copied into source.
#include "wolf.hpp"
#include <unordered_map>
#include <deque>
#define private public
#include "world.hpp"
#undef private
#include "map_scene.hpp"
#include <algorithm>
#include <iconv.h>
#include <iostream>
#include <map>
#include <set>
#include <stdexcept>
#include <random>
using namespace wolf;

static std::string convert(std::span<const uint8_t> bytes,const char* from,const char* to="UTF-8"){
    iconv_t cv=iconv_open(to,from);
    if(cv==(iconv_t)-1)return {};
    std::string out(bytes.size()*4+8,'\0');char* dst=out.data();size_t room=out.size();
    char* src=reinterpret_cast<char*>(const_cast<uint8_t*>(bytes.data()));size_t n=bytes.size();
    auto rc=iconv(cv,&src,&n,&dst,&room);iconv_close(cv);
    if(rc==size_t(-1))return {};
    out.resize(out.size()-room);return out;
}
static void host_codec(){
    // Headless Linux audit, not Android's exact filename or text decoder.
    set_text_decoder([](std::span<const uint8_t> bytes){
        for(const char* charset:{"UTF-8","CP932","GBK"}) {
            auto text=convert(bytes,charset);if(!text.empty()||bytes.empty())return text;
        }return std::string("\xef\xbf\xbd");
    });
    set_filename_transcoder([](std::string_view text){
        std::vector<std::string> result;
        for(auto [first,second]:{std::pair{"CP932","GBK"},std::pair{"GBK","CP932"}}) {
            auto bytes=convert({reinterpret_cast<const uint8_t*>(text.data()),text.size()},"UTF-8",first);
            if(!bytes.empty()){
                auto name=convert({reinterpret_cast<const uint8_t*>(bytes.data()),bytes.size()},second);
                if(!name.empty())result.push_back(std::move(name));
            }
        }return result;
    });
}


static int cell(World&w,int row,int field){if(w.db.state.size()<=21)return -999;auto*p=w.db.state[21].numeric_cell(row,field);return p?*p:-999;}
int main(int argc,char**argv)try{
 if(argc!=2){std::cerr<<"Usage: wolf-gatekeeper-regression <local Data folder>\n";return 2;}
 host_codec();auto data=fs::path(argv[1]);
 set_caption_measurer([](const TitlePicture& pic){int width=std::max(1,pic.caption_width);for(auto& row:pic.rows_text){int w=row.x;for(auto& run:row.runs){if(run.icon>=0){w+=row.size;continue;}for(unsigned char c:run.text)if((c&0xc0)!=0x80)w+=(c<128?row.size*6/10:row.size);}width=std::max(width,w);}return std::array<int,2>{std::min(8192,width),std::max(1,pic.caption_height)};});
 auto title=read_title(data);if(!title.continuation){std::cerr<<"Incorrect fixture\n";return 2;}auto w=*title.continuation;
 for(int f=0;f<1900;++f){int x=-1,y=-1,b=0;if(f>=700&&f<1000){x=640;y=450;b=f<705;}if(f>=1000&&f<1400){x=500;y=550;b=f<1005;}if(f>=1400){x=640;y=360;b=f<1405;}w.set_pointer(x,y,b);w.advance_title(f);w.sounds.clear();}

 // Replay numeric fixture button rows. Inputs are
 // numeric only, no game text is written. Each row tap follows the actual
 // button geometry and awaits both down and release through WOLF VM ticks.

 int f=1900;
 auto advance=[&](World& v,int &t,int x,int y,int hold,int duration,bool repeat){
   for(int i=0;i<duration;++i,++t){int phase=repeat?i%40:i;int b=phase>=4&&phase<4+hold;
     v.set_pointer(x,y,b);v.advance_title(t);v.sounds.clear();if(v.unsupported)break;}
 };
 auto click=[&](int row){
   int id=cell(w,row,0);auto it=std::find_if(w.layers().begin(),w.layers().end(),[&](auto&p){return p.id==id-1;});if(it==w.layers().end())it=std::find_if(w.layers().begin(),w.layers().end(),[&](auto&p){return p.id==id;});if(it==w.layers().end())return false;
   auto p=it->pose(w.title_frame());auto wh=it->measured_size();int dw=wh[0]*p.sx/100,dh=wh[1]*p.sy/100;
   int left=p.x-(it->anchor==1?dw/2:it->anchor==3||it->anchor==4?dw:0),top=p.y-(it->anchor==1?dh/2:it->anchor==2||it->anchor==4?dh:0);
   advance(w,f,left+dw/2,top+dh/2,10,240,false);return true;
 };
 for(int i=0;i<4;++i)click(11);
 click(20);
 for(int i=0;i<18;++i)advance(w,f,640,360,10,240,true);
 click(20);
 for(int i=0;i<4;++i)advance(w,f,640,360,10,240,true);
 click(27);
 for(int i=0;i<4;++i)advance(w,f,640,360,10,240,true);
 click(27);
 for(int i=0;i<4;++i)advance(w,f,640,360,10,240,true);

 if(!w.on_map()||w.place.map_id!=11||cell(w,8,6)!=1||cell(w,9,6)!=1){std::cerr<<"Decision checkpoint not reached\n";return 2;}
 int passed=0;
 for(int row:{8,9})for(int hold:{1,2,3,4,6,10,60})for(int hover:{0,4}){
   auto v=w;int t=f;auto x=row==8?1050:1180;auto y=650;
   // Simulate Android touch: first touch can teleport from elsewhere with
   // DOWN on the very same logical frame. Test both prior hover and none.
   for(int i=0;i<hover;++i,++t){v.set_pointer(x,y,0);v.advance_title(t);v.sounds.clear();}
   int seen=-1;bool progressed=false;
   for(int i=0;i<120;++i,++t){v.set_pointer(x,y,i<hold);v.advance_title(t);v.sounds.clear();
      if(v.common_values[205][17]==row && seen<0)seen=i;
      bool still=false;for(auto& fr:v.frames)if(fr.call&&fr.call->id==212)still=true;
      if(!still)progressed=true;
      if(v.unsupported)break;
   }
   if(seen>=0&&v.common_values[212][99]==(row==9?1:0)&&progressed&&!v.unsupported)++passed;
   else std::cerr<<"Decision failed row="<<row<<" hold="<<hold<<" hover="<<hover<<'\n';
 }
 // Direct structural replay of the actual script's 213 at CE212:2035
 // (timeout) into label CE212:2045. The reached state is in the prior
 // input loop. Inspect only the numeric source indices and frame stack.
 // On the old runtime a new helper was pushed above that original loop.
 auto shape=w;size_t root=shape.frames.size();
 for(size_t i=0;i<shape.frames.size();++i)
     if(shape.frames[i].call&&shape.frames[i].call->id==212)root=i;
 const auto event=std::find_if(shape.db.common.begin(),shape.db.common.end(),[](const auto& c){return c.id==212;});
 bool jump_shape=false;
 if(root+1<shape.frames.size()&&event!=shape.db.common.end()&&event->program.size()>2045&&
    event->program[2035].opcode==213&&event->program[2045].opcode==212){
     const auto cmd=event->program[2035];
     if(shape.jump(cmd)&&shape.frames.size()==root+2&&!shape.frames.back().program.empty()){
         const auto& frame=shape.frames.back();
         jump_shape=frame.program.front().source_index==2045&&frame.pc==1&&
                    shape.frames[root].pc>2045;
     }
 }
 // Save the natural reached decision checkpoint before forcing the timeout.
 auto permit_route=w;int permit_time=f;
 // Force the actual timeout condition at the reached decision checkpoint
 // (controlled host-test operands only, never patch the game or its saves).
 // In the report's original sequence, asking three document questions
 // exhausted the gauge. This removes date/random/tap timing dependence.
 auto* gauge=w.variable(2400001);auto* timer=w.variable(2400006);
 if(!gauge||!timer){std::cerr<<"Timer fixture variables missing\n";return 2;}
 *gauge=100;*timer=0;
 bool timeout_result=false;
 for(int i=0;i<300;++i,++f){
    w.set_pointer(640,360,0);w.advance_title(f);w.sounds.clear();
    bool old=false,result=false;for(auto& fr:w.frames)if(fr.call){old|=fr.call->id==212;result|=fr.call->id==213;}
    if(w.common_values[212][99]==10&&!old&&result&&!w.unsupported){timeout_result=true;break;}
    if(w.unsupported)break;
 }

 // Continue by granting entry, dismissing the result, ending the inspection,
 // and confirming the ordinary return. Coordinates use the 1280x720 game
 // space (no game text or saved state is copied).
 auto& p=permit_route;auto& t=permit_time;
 auto healthy=[](const World& v){return !v.unsupported&&v.parallel_issues.empty()&&!v.stopped();};
 auto called=[](const World& v,uint32_t id){return std::any_of(v.frames.begin(),v.frames.end(),[id](const auto& fr){return fr.call&&fr.call->id==id;});};
 auto visible_layers=[](const World&v){return int(std::count_if(v.layers().begin(),v.layers().end(),[&](const auto& pic){return pic.alpha(v.title_frame())>0;}));};
 advance(p,t,1050,650,10,240,false);
 for(int i=0;i<2;++i)advance(p,t,640,360,10,240,true);
 advance(p,t,1220,690,10,240,true);
 advance(p,t,640,460,10,240,true);
 for(int i=0;i<3;++i)advance(p,t,640,360,10,240,true);
 bool inspection_return=healthy(p)&&p.place.map_id==1&&called(p,208)&&visible_layers(p)>5;
 auto menu=p;int mt=t;
 // The original save/load UI is an independent natural branch from the
 // reached map-one return. Write only to a disposable private host directory;
 // keep original source data and all existing user saves untouched.
 auto save=p;int st=t;bool save_ui=false,load_ui=false,cold_load=false,second_shift=false;int visitors=0;
 struct TempSlots {fs::path path;~TempSlots(){std::error_code ec;if(!path.empty())fs::remove_all(path,ec);}} private_slots;
 auto candidate=fs::temp_directory_path()/("wolf-gatekeeper-test-"+std::to_string(std::random_device{}()));
 if(!fs::create_directory(candidate)){std::cerr<<"Private test save directory unavailable\n";return 2;}
 private_slots.path=candidate;fs::permissions(candidate,fs::perms::owner_all,fs::perm_options::replace);save.save_dir=candidate;
 // Persist the existing startup slot exactly, then the ordinary manual save
 // UI creates a second slot. Drop the cache before load to exercise disk IO.
 auto boot_slots=save.slots;for(auto&[key,slot]:boot_slots)if(!save.store_slot(key,std::move(slot)))return 2;
 auto stat_cell=[](World& v,int field){if(v.db.state.size()<=20)return -999;if(auto* value=v.db.state[20].numeric_cell(0,field))return *value;return -999;};
 const int prior_day=stat_cell(save,3),prior_day2=stat_cell(save,4),prior_balance=stat_cell(save,0);
 const unsigned saved_count=save.games_saved,loaded_count=save.games_loaded;
 advance(save,st,1100,670,10,240,false);advance(save,st,425,160,10,240,false);
 advance(save,st,640,620,10,240,false);
 for(int i=0;i<3;++i)advance(save,st,640,360,10,240,true);
 size_t files=0;for(auto& entry:fs::directory_iterator(candidate))if(entry.is_regular_file()&&entry.path().extension()==".wcs")++files;
 save_ui=healthy(save)&&save.games_saved==saved_count+1&&files>=2&&save.place.map_id==1&&called(save,208)&&visible_layers(save)>5;
 if(save_ui){
    // Change only volatile memory after saving so restoration is observable.
    if(auto* value=save.db.state[20].numeric_cell(0,0))*value=prior_balance+1;
    save.slots.clear();
    advance(save,st,1200,670,10,240,false);advance(save,st,425,160,10,240,false);
    advance(save,st,640,620,10,240,false);
    for(int i=0;i<3;++i)advance(save,st,640,360,10,240,true);
    load_ui=healthy(save)&&save.games_loaded==loaded_count+1&&save.place.map_id==1&&called(save,208)&&visible_layers(save)>5&&stat_cell(save,0)==prior_balance&&stat_cell(save,3)==prior_day&&stat_cell(save,4)==prior_day2;
 }
 // New interpreter (no copied runtime state) starts from the original title
 // and loads the saved slot from private disk through Continue.
 if(save_ui){
    auto fresh=read_title(data,candidate);
    if(fresh.continuation){auto cold=*fresh.continuation;int ct=0;
       advance(cold,ct,640,360,0,700,false);
       advance(cold,ct,640,520,10,240,false);
       advance(cold,ct,425,160,10,240,false);
       advance(cold,ct,640,620,10,240,false);
       for(int i=0;i<3;++i)advance(cold,ct,640,360,10,240,true);
       cold_load=healthy(cold)&&cold.games_loaded==1&&cold.on_map()&&cold.place.map_id==1&&called(cold,208)&&visible_layers(cold)>5&&stat_cell(cold,0)==prior_balance&&stat_cell(cold,3)==prior_day&&stat_cell(cold,4)==prior_day2;
    }
 }
 // Work stage selection and the next inspection shift, all actual input.
 // This tests day progression, not arbitrary game completion.
 auto shift=p;int ft=t;
 // Stabilize generated visitor order only in this disposable host fixture.
 shift.rng_state=12345;
 advance(shift,ft,1150,230,10,240,true);advance(shift,ft,550,620,10,240,true);
 for(int i=0;i<2;++i)advance(shift,ft,640,360,10,240,true);
 bool stage_menu=healthy(shift)&&shift.place.map_id==11&&called(shift,209);
 advance(shift,ft,1120,600,10,240,false);
 for(int i=0;i<2;++i)advance(shift,ft,640,360,10,240,true);
 for(int i=0;stage_menu&&i<16&&healthy(shift)&&shift.value(2400000)!=3;++i){
    advance(shift,ft,1150,600,10,240,false);
    for(int j=0;j<2;++j)advance(shift,ft,640,360,10,240,true);
    if(!healthy(shift)||!called(shift,212))break;
    ++visitors;advance(shift,ft,i%2?1180:1050,650,10,240,false);
    for(int j=0;j<2;++j)advance(shift,ft,640,360,10,240,true);
 }
 second_shift=healthy(shift)&&stage_menu&&visitors>=1&&shift.value(2400000)==3&&stat_cell(shift,3)==prior_day+1&&stat_cell(shift,4)==prior_day2+1;
 // Complete the original post-shift sequence and return to the base map.
 // This demonstrates the next working day can finish and re-open the hub.
 for(int i=0;i<8&&healthy(shift)&&shift.place.map_id==11;++i)advance(shift,ft,640,360,10,240,true);
 for(int i=0;i<2&&healthy(shift);++i)advance(shift,ft,640,360,10,240,true);
 second_shift&=healthy(shift)&&shift.place.map_id==1&&shift.value(2400000)==0&&called(shift,208)&&visible_layers(shift)>5&&stat_cell(shift,3)==prior_day+1&&stat_cell(shift,4)==prior_day2+1;


 // The natural next action opens basic-training information, starts lesson
 // two, and advances to its interactive document checkpoint. This branch
 // has not completed the tutorial, and this is not a full game playthrough.
 advance(p,t,1150,160,10,240,true);
 advance(p,t,550,620,10,240,true);
 for(int i=0;i<2;++i)advance(p,t,640,360,10,240,true);
 advance(p,t,1150,600,10,240,true);
 for(int i=0;i<5;++i)advance(p,t,640,360,10,240,true);
 bool natural_lesson=healthy(p)&&p.place.map_id==10&&called(p,241)&&visible_layers(p)>10;
 // The lesson requires choosing the highlighted document inquiry before
 // permitting entry. Both actions are real inputs, not injected VM state.
 advance(p,t,1175,355,10,240,true);
 for(int i=0;i<2;++i)advance(p,t,640,360,10,240,true);
 bool lesson_result=false;
 for(int i=0;i<240;++i,++t){p.set_pointer(1050,650,i%40>=4&&i%40<14);p.advance_title(t);p.sounds.clear();lesson_result|=called(p,213);if(!healthy(p))break;}
 for(int i=0;i<3;++i)advance(p,t,640,360,10,240,true);
 advance(p,t,1150,600,10,240,true);
 for(int i=0;i<3;++i)advance(p,t,640,360,10,240,true);
 natural_lesson&=healthy(p)&&lesson_result&&p.place.map_id==10&&called(p,241)&&visible_layers(p)>10;

 // Controlled prerequisite: run the game's real map-10 autorun page after
 // completing the five lessons in a disposable in-memory snapshot. No
 // original game files or user saves are modified. This makes all five menu
 // rows available without representing their earlier lessons as completed
 // by the natural route. The runtime's ordinary transfer and VM are used.
 menu.frames.clear();menu.wake=0;menu.key_wait.reset();menu.message.clear();menu.options.clear();menu.startup_pictures.clear();
 if(menu.db.state.size()<=26){std::cerr<<"Training prerequisite missing\n";return 2;}
 for(size_t i=1;i<=5;++i){auto* value=menu.db.state[26].numeric_cell(i,0);if(!value)return 2;*value=10;}
 if(!menu.transfer_player({3,13,10,0}))return 2;
 for(int i=0;i<3;++i)advance(menu,mt,640,360,10,240,true);
 bool menu_reached=healthy(menu)&&menu.place.map_id==10&&called(menu,211);
 for(int i=0;i<7;++i){int x=i==6?1170:1120,y=i==6?660:i==5?560:250+60*i;
    int picture=i==6?110290:i==5?110270:110110+10*i;
    auto it=std::find_if(menu.layers().begin(),menu.layers().end(),[&](const auto& pic){return pic.id==picture;});
    if(it==menu.layers().end()||it->alpha(menu.title_frame())<=0){menu_reached=false;continue;}
    auto pose=it->pose(menu.title_frame());menu_reached&=pose.x==x&&pose.y==y;
 }
 int training_pass=0, exit_sparse=0,exit_longest=0;bool free_result=false,free_return=false;
 for(int row=0;menu_reached&&row<7;++row){auto v=menu;int time=mt;int x=row==6?1170:1120,y=row==6?660:row==5?560:250+60*row;
    int sparse=0,streak=0,longest=0;bool entered=false;
    for(int i=0;i<900;++i,++time){v.set_pointer(x,y,i>=4&&i<14);v.advance_title(time);v.sounds.clear();
       if(visible_layers(v)<=1){++sparse;longest=std::max(longest,++streak);}else streak=0;
       if(row<5)entered|=called(v,row<3?241:242);
       else if(row==5)entered|=called(v,212);
       else entered|=v.place.map_id==1;
       if(!healthy(v))break;
    }
    bool accepted=healthy(v)&&entered;
    if(row==5&&accepted){
       // The reported sequence includes a free-training decision result
       // followed by the same training menu, then a normal room exit.
       for(int i=0;i<240;++i,++time){v.set_pointer(1050,650,i%40>=4&&i%40<14);v.advance_title(time);v.sounds.clear();free_result|=called(v,213);if(!healthy(v))break;}
       for(int i=0;i<3;++i)advance(v,time,640,360,10,240,true);
       bool returned_menu=healthy(v)&&v.place.map_id==10&&std::any_of(v.layers().begin(),v.layers().end(),[&](const auto& pic){return pic.id==110290&&pic.alpha(v.title_frame())>0;});
       advance(v,time,1170,660,10,900,false);
       free_return=returned_menu&&healthy(v)&&v.place.map_id==1&&called(v,208)&&visible_layers(v)>5;
       accepted&=free_result&&free_return;
    }
    if(row==6){exit_sparse=sparse;exit_longest=longest;accepted&=v.place.map_id==1&&called(v,208)&&visible_layers(v)>5&&streak==0&&longest<=60;}
    if(accepted)++training_pass;else std::cerr<<"Training choice failed row="<<row<<'\n';
 }
 std::cout<<"Gatekeeper button routes "<<passed<<"/28; actual timeout jump unwinds old loop: "<<(jump_shape?"PASS":"FAIL")<<"; timeout leaves decision event: "<<(timeout_result?"PASS":"FAIL")<<'\n';
 std::cout<<"Natural inspection return "<<(inspection_return?"PASS":"FAIL")<<"; natural lesson inquiry/result/next person "<<(natural_lesson?"PASS":"FAIL")<<"; controlled unlocked training menu "<<training_pass<<"/7 choices entered; free result+return "<<(free_result&&free_return?"PASS":"FAIL")<<"; exit <=1 visible picture layers "<<exit_sparse<<" frames total, "<<exit_longest<<" consecutive (not pixel rendering)\n";
 std::cout<<"Manual save UI "<<(save_ui?"PASS":"FAIL")<<"; disk load restores state "<<(load_ui?"PASS":"FAIL")<<"; fresh title Continue "<<(cold_load?"PASS":"FAIL")<<"; next inspection shift "<<visitors<<" visitors, day counters advance and hub returns "<<(second_shift?"PASS":"FAIL")<<'\n';
 return save_ui&&load_ui&&cold_load&&second_shift&&passed==28&&jump_shape&&timeout_result&&inspection_return&&natural_lesson&&menu_reached&&training_pass==7?0:1;
 }catch(const std::exception&e){std::cout<<"Fixture execution failed\n";return 2;}
