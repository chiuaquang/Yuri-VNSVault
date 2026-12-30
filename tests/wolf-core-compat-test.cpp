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
    NativeSaveEnvelope oversized{};oversized.header[8]=3;oversized.header[6]=85;oversized.version=158;oversized.identity="synthetic";oversized.snapshot.resize(16*1024*1024);
    bool blocked=false;try{(void)encode_native_save(oversized);}catch(const std::runtime_error& e){blocked=std::string(e.what()).find("size bound")!=std::string::npos;}
    check(blocked,"Oversized native save conversion rejected before output allocation");
    return 0;
}catch(const std::exception& e){std::cerr<<e.what()<<'\n';return 1;}}
