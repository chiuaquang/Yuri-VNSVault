// Standalone synthetic regression checks for Yuri WOLF compatibility additions.
// No WOLF Editor program, original game assets, or save data is required.
#include "world.hpp"
#include <stdexcept>
#include <iostream>
using namespace wolf;
static void check(bool b, const char* label) { if(!b) throw std::runtime_error(label); std::cout<<"PASS "<<label<<'\n'; }
static World branch(std::vector<Command> commands) {
    Event menu{1,"test",0,0,{Page{}}}; auto& page=menu.pages.front();page.trigger=1;
    page.commands={{102,0,{1},{"start"}},{401,0,{2}},{180,1,{1}}};
    for(auto& c:commands){c.indent=1;page.commands.push_back(std::move(c));}
    page.commands.push_back({180,1,{100}});page.commands.push_back({499,0});
    return World::choose_title(World::title_event(menu,{}),0);
}
static void db_table(World& world,int version){
    world.config.version=version;Table table; table.fields={1000,2000};table.defaults={42,0};
    table.numbers={{7}};table.strings={{"unchanged"}};world.db.state.push_back(std::move(table));
}
int main(){try{
    auto legacy=branch({{250,0,{0,100,-2,0,0}}});db_table(legacy,222);legacy.advance_title(1);
    const auto& t=legacy.db.state[0];check(!legacy.unsupported&&t.numbers.size()==101&&t.numbers[100][0]==42&&t.strings[100][0].empty(),"Legacy CDB valid unallocated row reset materializes defaults");
    check(t.numbers[0][0]==7&&t.strings[0][0]=="unchanged","Legacy row reset does not alter other rows");
    auto modern=branch({{250,0,{0,100,-2,0,0}}});db_table(modern,319);modern.advance_title(1);check(modern.unsupported==250&&modern.db.state[0].numbers.size()==1,"Modern out-of-range CDB reset remains strict");
    auto bad=branch({{250,0,{0,10000,-2,0,0}}});db_table(bad,222);bad.advance_title(1);check(bad.unsupported==250&&bad.db.state[0].numbers.size()==1,"Legacy CDB row limit prevents unbounded allocation");
    auto commonCall=[&](int version,int second,unsigned descriptor){
        auto v=branch({{122,0,{3000000,0},{"sample"}},{210,0,{500001,int(descriptor),3000000,second}}});
        v.config.version=version;v.db.common.push_back({1,"callee",0,1,-1,{{121,0,{2000000,42,0,0}}}});v.advance_title(1);return v;
    };
    auto duplicate=commonCall(222,3000000,0x20);
    check(!duplicate.unsupported&&duplicate.global_number(0)==42,"Legacy duplicated nonliteral common argument handled without overwriting other locals");
    auto different=commonCall(222,3000001,0x20);check(different.unsupported==210,"Different excess common argument still rejected");
    auto literal=commonCall(222,3000000,0x2020);check(literal.unsupported==210,"Excess literal common argument still rejected");
    auto newer=commonCall(323,3000000,0x20);check(newer.unsupported==210,"Modern common parameter arity remains strict");
    Event boot{1,"boot",0,0,{Page{}}};boot.pages.front().trigger=1;
    boot.pages.front().commands={{99,0},{210,0,{500001,0}},{102,0,{1},{"start"}},{401,0,{2}},{180,1,{1}},{499,0}};
    auto bootTitle=World::title_event(boot,{},{{1,"exit",0,0,-1,{{172,0},{121,0,{2000000,99,0,0}}}}});
    check(bootTitle.continuation&&bootTitle.continuation->global_number(0)==0&&bootTitle.deferred.empty(),"Title common-event return executes normally and editor checkpoints are not deferred");
    auto frameShape=[&](int version,std::string marker){
        auto v=branch({{150,0,{0x1030,50,0,164,54,1,100,1150,160,100,0,0,0x2000000,0,0,150,20,20},{std::move(marker)}}});
        v.config.version=version;v.advance_title(1);return v;
    };
    auto frame=frameShape(222,"<SQUARE>FRAME）");
    check(!frame.unsupported&&frame.layers().size()==1&&frame.layers()[0].file=="<SQUARE>FRAME"&&frame.layers()[0].window_width==164&&frame.layers()[0].window_height==54,"Legacy fullwidth parenthesis on known frame shape normalized without changing dimensions");
    check(frameShape(323,"<SQUARE>FRAME）").unsupported==150,"Modern invalid frame markers remain rejected");
    check(frameShape(222,"<SQUARE>FRAMEother").unsupported==150,"Arbitrary suffix is never truncated");
    auto keyboard=branch({{123,0,{2000000,0xb1}}});keyboard.advance_title(1);
    check(keyboard.awaiting_key()&&!keyboard.key_wait_accepts(100)&&!keyboard.key_wait_accepts(-1),"Physical raw keyboard code cannot index the logical key-control table");
    keyboard.set_keyboard_key(100,true);check(keyboard.awaiting_key(),"Unrelated physical key cannot consume a basic input wait");
    keyboard.press(10);check(!keyboard.awaiting_key()&&!keyboard.unsupported,"Valid confirm still satisfies basic key wait");
    std::vector<Command> polls;
    for(int frame=0;frame<4;++frame){if(frame)polls.push_back({180,0,{1}});for(int i=0;i<6;++i)polls.push_back({124,0,{2000000+i,0x3000,7+i}});}
    auto mouse=branch(std::move(polls));mouse.config.width=320;mouse.config.height=240;
    auto expect=[&](int frame,int x,int y,int buttons,int wheel,int left,int right,int middle,int dx,int dy){
        mouse.set_pointer(x,y,buttons);mouse.scroll_pointer(wheel);mouse.advance_title(frame);
        check(!mouse.unsupported&&mouse.global_number(0)==left&&mouse.global_number(1)==right&&mouse.global_number(2)==middle&&mouse.global_number(3)==wheel&&mouse.global_number(4)==dx&&mouse.global_number(5)==dy,"Mouse edge/hold, wheel and coordinate delta follow the logical frame");
    };
    expect(1,30,30,2,3,0,2,0,0,0);expect(2,32,27,2,0,0,1,0,2,-3);expect(3,32,27,4,-2,0,0,2,0,0);expect(4,-1,-1,0,0,0,0,0,0,0);
    // A real tap may be delivered by Android before the next WOLF frame.
    auto queued=branch({{124,0,{2000000,0x3000,7}},{124,0,{2000001,0x3000,20}},
                        {180,0,{1}},{124,0,{2000002,0x3000,7}}});
    queued.config.width=320;queued.config.height=240;
    queued.set_pointer(50,60,1);queued.set_pointer(65,70,0);
    check(queued.pending_pointer_input(),"DOWN and UP survive host render before logical tick");
    queued.advance_title(1);
    check(queued.global_number(0)==2&&queued.global_number(1)==50,"Queued press observes its original game coordinates");
    queued.advance_title(2);
    check(queued.global_number(2)==0&&!queued.pending_pointer_input(),"Release follows press on next game tick");
    queued.set_pointer(50,50,1);queued.clear_pointer();
    check(!queued.pending_pointer_input(),"Lifecycle clear discards unobserved press");
    auto shape=[](int id,int rgb){return Command{150,0,{0x1030,id,0,20,20,1,255,40,40,100,0,0,rgb},{"<SQUARE>"}};};
    auto color=branch({shape(50,0x646464),shape(51,0x003264),
        {290,0,{16,0,50,50,0,0,0}},
        {290,0,{16,0,51,51,-50,20,150}},
        {180,0,{1}},{290,0,{16,0,51,51,0,0,0}},
        {180,0,{1}},{290,0,{16,4,50,50,-40,20,0}},
        {180,0,{8}}});
    color.advance_title(1);
    check(!color.unsupported&&color.layers()[0].effective_tone(color.title_frame())==std::array<int,3>{100,100,100},"Opcode 290 zero RGB offset leaves neutral button visible");
    check(color.layers()[1].effective_tone(color.title_frame())==std::array<int,3>{50,70,150},"Signed color addition preserves absolute picture tint");
    color.advance_title(2);
    check(color.layers()[1].effective_tone(color.title_frame())==std::array<int,3>{100,50,0},"Zero offset restores original non-neutral RGB");
    color.advance_title(5);
    check(color.layers()[0].effective_tone(color.title_frame())==std::array<int,3>{80,110,100},"Signed tint animation interpolates independent additive channels");
    color.advance_title(7);
    check(color.layers()[0].effective_tone(color.title_frame())==std::array<int,3>{60,120,100},"Signed tint animation reaches target");
    TitlePicture black;black.tone={0,0,0};check(black.effective_tone(0)==std::array<int,3>{0,0,0},"Explicit base black remains intentionally black");
    TitlePicture flash;flash.tone={80,120,100};flash.color_add={20,-20,0};flash.flash_color=TitlePicture::Blink{0,4,{50,-20,0}};
    check(flash.effective_tone(2)==std::array<int,3>{125,90,100}&&flash.effective_tone(4)==std::array<int,3>{100,100,100},"Flash returns to base plus independent addition");
    // Exact legacy flag shape 0x10102: real-intermediate += (left + right)
    // across an inclusive block of eight existing numeric slots.
    auto digitRange=branch({{121,0,{2000041,-3,0,0}},{121,0,{2000048,7,0,0}},
                           {121,0,{2000049,123,0,0}},{121,0,{2000041,9,0,0x10102,7}}});
    digitRange.advance_title(1);
    check(!digitRange.unsupported&&digitRange.global_number(41)==6&&digitRange.global_number(42)==9&&
          digitRange.global_number(48)==16&&digitRange.global_number(49)==123,"Real-intermediate range addition supports the legacy 8-slot block");
    auto overflowRange=branch({{121,0,{2000000,1,0,0}},{121,0,{2000001,2147483647,0,4}},
                               {121,0,{2000000,1,0,0x10102,1}}});
    overflowRange.advance_title(1);
    check(overflowRange.unsupported==121&&overflowRange.global_number(0)==1&&
          overflowRange.global_number(1)==2147483647,"Real range overflow cannot partially mutate earlier targets");
    auto sameWindow=branch({{150,0,{48,80,0,120,60,-1000000,255,160,120,100,0},{"<SQUARE>"}}});
    sameWindow.advance_title(1);
    check(!sameWindow.unsupported&&sameWindow.layers().size()==1&&sameWindow.layers()[0].pattern==1&&
          sameWindow.layers()[0].window_width==120,"Simple-window Show accepts documented same-pattern sentinel");
    auto invalidWindow=branch({{150,0,{48,80,0,120,60,2,255,160,120,100,0},{"<SQUARE>"}}});
    invalidWindow.advance_title(1);
    check(invalidWindow.unsupported==150,"Simple window rejects invalid multi-pattern setting");
    int measurements=0;
    set_caption_measurer([&](const TitlePicture&){++measurements;return std::array<int,2>{176,32};});
    auto measured=branch({{150,0,{32,80,0,1,1,1,255,100,100,100,0},{"Sample"}},
        {124,0,{2000000,0x4000,80,2}},{124,0,{2000001,0x4000,80,3}}});
    measured.advance_title(1);
    check(!measured.unsupported&&measured.global_number(0)==176&&measured.global_number(1)==32&&measured.layers()[0].measured_size()==std::array<int,2>{176,32}&&
          measured.layers()[0].measured_size()[0]==176&&measurements==1,"Picture text dimensions use cached host font metrics");
    set_caption_measurer({});
    NativeSaveEnvelope oversized{};oversized.header[8]=3;oversized.header[6]=85;oversized.version=158;oversized.identity="synthetic";oversized.snapshot.resize(16*1024*1024);
    bool blocked=false;try{(void)encode_native_save(oversized);}catch(const std::runtime_error& e){blocked=std::string(e.what()).find("size bound")!=std::string::npos;}
    check(blocked,"Oversized native save conversion rejected before output allocation");
    return 0;
}catch(const std::exception& e){std::cerr<<e.what()<<'\n';return 1;}}
