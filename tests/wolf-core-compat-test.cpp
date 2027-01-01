// Standalone synthetic regression checks for Yuri WOLF compatibility additions.
// No WOLF Editor program, original game assets, or save data is required.
#include "world.hpp"
#include "quad.hpp"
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
    // Regressions for 213 at a nested branch jumping into a sibling
    // counted loop (e.g. decision/timeout into the result loop). It must
    // leave the original loop, not temporarily run a helper then return.
    auto jump_case=[](std::vector<Command> cmds){
        for(size_t i=0;i<cmds.size();++i)cmds[i].source_index=i;
        auto w=branch({{210,0,{500001,0}}});
        w.db.common.push_back({1,"flow",0,0,-1,std::move(cmds)});
        w.advance_title(1);return w;
    };
    auto exit_sibling=jump_case({
        {170,0},{111,1,{1,0,0,2}},{401,1,{1}},
        {213,2,{},{"result"}},{0,2},{499,1},{180,1,{1}},{0,1},{498,0},
        {179,0,{1}},{212,1,{},{"result"}},{121,1,{2000000,1,0,256}},
        {0,1},{498,0},{121,0,{2000001,42,0,0}}
    });
    check(!exit_sibling.unsupported&&exit_sibling.global_number(0)==1&&
          exit_sibling.global_number(1)==42,"Label jump leaves the old infinite loop and exits the sibling result loop");
    auto counted=jump_case({
        {179,0,{3}},{111,1,{1,0,0,2}},{401,1,{1}},
        {213,2,{},{"inside"}},{0,2},{499,1},
        {212,1,{},{"inside"}},{121,1,{2000000,1,0,256}},
        {0,1},{498,0},{121,0,{2000001,7,0,0}}
    });
    check(!counted.unsupported&&counted.global_number(0)==3&&
          counted.global_number(1)==7,"Label within active counted loop retains remaining iterations");
    auto entered=jump_case({
        {213,0,{},{"inside"}},{179,0,{9}},{212,1,{},{"inside"}},
        {121,1,{2000000,1,0,256}},{0,1},{498,0},
        {121,0,{2000001,8,0,0}}
    });
    check(!entered.unsupported&&entered.global_number(0)==1&&
          entered.global_number(1)==8,"Entering a counted loop via label executes only its remaining pass");
    auto nested=jump_case({
        {170,0},{213,1,{},{"child"}},{0,1},{498,0},
        {179,0,{1}},{111,1,{1,0,0,2}},{401,1,{1}},
        {212,2,{},{"child"}},{121,2,{2000000,13,0,0}},{0,2},
        {499,1},{0,1},{498,0},{121,0,{2000001,17,0,0}}
    });
    check(!nested.unsupported&&nested.global_number(0)==13&&
          nested.global_number(1)==17,"Label jump enters nested result branch without returning to abandoned loop");
    auto missing_label=jump_case({{213,0,{},{"absent"}},{121,0,{2000000,3,0,0}}});
    check(!missing_label.unsupported&&missing_label.global_number(0)==3,"Missing label follows WOLF no-op behavior");
    auto legacy=branch({{250,0,{0,100,-2,0,0}}});db_table(legacy,222);legacy.advance_title(1);
    const auto& t=legacy.db.state[0];check(!legacy.unsupported&&t.numbers.size()==101&&t.numbers[100][0]==42&&t.strings[100][0].empty(),"Legacy CDB valid unallocated row reset materializes defaults");
    check(t.numbers[0][0]==7&&t.strings[0][0]=="unchanged","Legacy row reset does not alter other rows");
    auto modern=branch({{250,0,{0,100,-2,0,0}}});db_table(modern,319);modern.advance_title(1);check(modern.unsupported==250&&modern.db.state[0].numbers.size()==1,"Modern out-of-range CDB reset remains strict");
    auto bad=branch({{250,0,{0,10000,-2,0,0}}});db_table(bad,222);bad.advance_title(1);check(bad.unsupported==250&&bad.db.state[0].numbers.size()==1,"Legacy CDB row limit prevents unbounded allocation");
    auto commonCall=[&](int version,int second,unsigned descriptor,std::vector<std::string> literals={}) {
        auto v=branch({{122,0,{3000000,0},{"sample"}},{122,0,{3000001,0},{"other"}},
            {210,0,{500001,int(descriptor),3000000,second},std::move(literals)}});
        v.config.version=version;
        v.db.common.push_back({1,"callee",0,1,-1,{{122,0,{3000002,1,1600005}},
            {122,0,{3000003,1,1600006}},{121,0,{2000000,42,0,0}}}});
        v.advance_title(1);return v;
    };
    auto duplicate=commonCall(222,3000000,0x20);
    check(!duplicate.unsupported&&duplicate.global_number(0)==42,"Duplicate encoded string arguments both passed");
    auto different=commonCall(222,3000001,0x20);
    check(!different.unsupported&&different.global_number(0)==42,"Encoded second string survives smaller editor declaration");
    auto literal=commonCall(222,0,0x2020,{"","","raw"});
    check(!literal.unsupported&&literal.global_number(0)==42,"Literal surplus argument remains a valid encoded slot");
    auto newer=commonCall(323,3000000,0x20);
    check(!newer.unsupported&&newer.global_number(0)==42,"Runtime slot count not limited by editor declaration");
    auto reported=branch({{210,0,{500233,12323,-1,0,0,0,0},{"","",""}}});
    reported.db.common.push_back({233,"callee",3,1,-1,{{121,0,{2000000,1600000,0,0}},
        {121,0,{2000001,1600002,0,0}},{122,0,{3000000,1,1600006}}}});
    reported.config.version=222;reported.advance_title(1);
    check(!reported.unsupported&&reported.global_number(0)==-1&&reported.global_number(1)==0,
          "Exact 210 header 12323 with two literal strings enters callee having one declared string");
    auto moreNumbers=branch({{210,0,{500001,3,7,8,9}}});
    moreNumbers.db.common.push_back({1,"callee",1,0,-1,{{121,0,{2000000,1600002,0,0}}}});
    moreNumbers.advance_title(1);
    check(!moreNumbers.unsupported&&moreNumbers.global_number(0)==9,"All encoded numeric arguments passed despite smaller declaration");
    auto over=branch({{210,0,{500001,6,1,2,3,4,5,6}}});
    over.db.common.push_back({1,"callee",5,0,-1,{}});
    over.advance_title(1);check(over.unsupported==210,"Encoded sixth numeric argument remains rejected");
    auto missing=branch({{210,0,{500999,0}},{121,0,{2000000,42,0,0}}});
    missing.advance_title(1);check(!missing.unsupported&&missing.global_number(0)==42,"Absent common follows Windows no-op semantics");
    auto missingMap=branch({{210,0,{9999,-1}},{121,0,{2000000,42,0,0}}});
    missingMap.advance_title(1);check(!missingMap.unsupported&&missingMap.global_number(0)==42,"Absent map page does not abort caller");
    auto named=branch({{122,0,{3000000,0},{"callee"}},{300,0,{0,0},{"\\s[0]"}}});
    named.db.common.push_back({1,"callee",0,0,-1,{{121,0,{2000000,42,0,0}}}});
    named.advance_title(1);check(!named.unsupported&&named.global_number(0)==42,"Named call resolves variable placeholder");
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
    auto rangeMath=branch({{121,0,{2000010,40,0,0}},{121,0,{2000011,60,0,0}},
        {121,0,{2000010,3,2,0x13302,1}}});
    rangeMath.advance_title(1);
    check(!rangeMath.unsupported&&rangeMath.global_number(10)==60&&rangeMath.global_number(11)==90,
          "Range real scale keeps fractional right-hand operation");
    auto rangeLiteral=branch({{121,0,{2000000,1234567,0,0x10004,3}}});
    rangeLiteral.advance_title(1);
    check(!rangeLiteral.unsupported&&rangeLiteral.global_number(0)==1234567&&rangeLiteral.global_number(3)==1234567,
          "Range literal flag does not interpret literal as address");
    auto rangeAlias=branch({{121,0,{2000000,2,0,0}},{121,0,{2000001,4,0,0}},
        {121,0,{2000000,2000000,0,0x10100,1}}});
    rangeAlias.advance_title(1);
    check(!rangeAlias.unsupported&&rangeAlias.global_number(0)==4&&rangeAlias.global_number(1)==8,
          "Range re-reads source after earlier alias update");
    auto offline=branch({{122,0,{3000000,0},{"prior"}},{260,0,{0,3000000},{"https://example.invalid",""}},
        {121,0,{2000000,9000048,0,0}}});
    offline.advance_title(1);
    check(!offline.unsupported&&offline.global_number(0)==-1,"Offline network command reports documented failure status");
    auto frozen=branch({{177,0},{180,0,{3}},{178,0}});
    frozen.advance_title(1);check(!frozen.unsupported&&frozen.freeze_nonpictures(),"Freeze visual backdrop does not halt VM");
    frozen.advance_title(4);check(!frozen.unsupported&&!frozen.freeze_nonpictures(),"Resume clears backdrop freeze");
    auto vars=branch({{121,0,{2900000,1,0,0}},{121,0,{2900001,75,0,0}},
        {150,0,{32,80,0,1,1,1,255,100,100,100,0},{"ver\\v9[0].\\v9[1]"}}});
    vars.advance_title(1);
    check(!vars.unsupported&&vars.layers().size()==1&&vars.layers()[0].text=="ver1.75","Reserve variable markup v1..v9 resolves rather than displaying raw codes");
    TitlePicture animated;animated.x=100;animated.y=50;animated.scale=100;animated.scale_y=80;
    animated.pivot_zoom=TitlePicture::PivotZoom{0,4,100,200,20,10};
    auto midway=animated.pose(2);check(midway.x==140&&midway.y==70&&midway.sx==150&&midway.sy==120,"Picture zoom uses its pivot and scales both axes");
    animated.pivot_zoom.reset();animated.shake=TitlePicture::Shake{0,2,1,8,4};
    check(animated.pose(1).x==108&&animated.pose(3).x==100,"Picture shake returns to baseline");
    animated.shake.reset();animated.pulse=TitlePicture::Pulse{0,2,2,20,-20};
    check(animated.pose(2).sx==120&&animated.pose(2).sy==60&&animated.pose(5).sx==100,"Picture pulse changes axes independently and rests");
    animated.auto_pattern=TitlePicture::AutoPattern{0,2,10,1,3};
    check(animated.pose(0).pattern==1&&animated.pose(4).pattern==3&&animated.pose(6).pattern==2&&animated.pose(8).pattern==1,"Auto pattern ping-pong traverses actual cells");
    animated.auto_pattern=TitlePicture::AutoPattern{0,2,8,1,3};
    check(animated.pose(12).pattern==3,"One-shot pattern remains at last cell, as measured in legacy runtime");
    std::vector<Command> audioBurst;
    for(int j=0;j<64;++j)audioBurst.push_back({140,0,{0x2000020,0,0,0,100,100},{"SE/test.ogg"}});
    audioBurst.push_back({121,0,{2000000,42,0,0}});
    auto queuedAudio=branch(std::move(audioBurst));queuedAudio.advance_title(1);
    check(!queuedAudio.unsupported&&queuedAudio.global_number(0)==42&&queuedAudio.sounds.size()<=32,
          "Large audio burst remains bounded without halting gameplay");
    auto zeroDiv=branch({{121,0,{2000000,5,0,0}},
                         {121,0,{2000000,9,0,12554}},
                         {121,0,{2000001,11,0,0x4002}}});
    zeroDiv.advance_title(1);
    check(!zeroDiv.unsupported&&zeroDiv.global_number(0)==14&&zeroDiv.global_number(1)==0,
          "Legacy real 121 divide/mod zero uses documented divisor one");
    auto staleReset=branch({{250,0,{0,-2,0,16,0}}});db_table(staleReset,222);staleReset.advance_title(1);
    check(!staleReset.unsupported&&staleReset.db.state[0].numbers[0][0]==42&&staleReset.db.state[0].strings[0][0].empty(),
          "Whole-table reset selector overrides stale += operator (actual legacy 250 shape)");
    auto warp=branch({{122,0,{3000000,0},{"test.png"}},
        {150,0,{0x4301010,5,0,1,1,1,255,10,20,100,0,3000000,0x2000000,0,0,100,100,100,100,110,20,10,100,110,100}}});
    warp.advance_title(1);
    check(!warp.unsupported&&warp.layers().size()==1&&warp.layers()[0].free_transform&&
          warp.layers()[0].corners[1]==std::array<int,2>{110,20}&&warp.layers()[0].corners[3]==std::array<int,2>{110,100},
          "Legacy 25-argument free-transform Show accepts independent Y zoom and correct corners");
    QuadSampler quad(warp.layers()[0].transformed_corners(warp.title_frame()));
    auto center=quad.sample(60,60);
    check(center&&std::abs(center->u-.5)<1e-7&&std::abs(center->v-.5)<1e-7&&!quad.sample(0,0),"Quad texture coordinates and outside hit test work");
    NativeSaveEnvelope oversized{};oversized.header[8]=3;oversized.header[6]=85;oversized.version=158;oversized.identity="synthetic";oversized.snapshot.resize(16*1024*1024);
    bool blocked=false;try{(void)encode_native_save(oversized);}catch(const std::runtime_error& e){blocked=std::string(e.what()).find("size bound")!=std::string::npos;}
    check(blocked,"Oversized native save conversion rejected before output allocation");
    return 0;
}catch(const std::exception& e){std::cerr<<e.what()<<'\n';return 1;}}
