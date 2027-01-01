// Synthetic WOLF map autorun regressions; no game assets required.
#include "wolf.hpp"
#include <unordered_map>
#include <deque>
#define private public
#include "world.hpp"
#undef private
#include <iostream>
#include <stdexcept>
using namespace wolf;
static void check(bool ok,const char* label) {if(!ok)throw std::runtime_error(label);std::cout<<"PASS "<<label<<'\n';}
static World map_with(std::vector<Command> commands) {
    World w;w.config.version=222;w.place.map.width=w.place.map.height=1;
    Event event{1,"auto",0,0,{Page{}}};auto& page=event.pages.front();page.trigger=1;
    page.commands=std::move(commands);w.place.map.events.push_back(std::move(event));
    w.check_automatic=true;return w;
}
int main()try{
    auto w=map_with({{121,0,{2000000,1,0,256}}});
    w.update(0);check(w.global_number(0)==1&&!w.unsupported&&!w.can_walk(),"Autorun executes once per logical frame and blocks movement while pending");
    w.update(1);check(w.global_number(0)==1&&!w.unsupported,"No same-frame restart even when host calls update twice");
    w.update(17);check(w.global_number(0)==2&&!w.unsupported,"Active autorun repeats on next frame");
    auto continuous=map_with({{121,0,{2000000,1,0,256}}});
    continuous.choice_frame=0;continuous.advance_title(1);continuous.advance_title(1);
    check(continuous.global_number(0)==1&&!continuous.unsupported&&!continuous.can_walk(),"Continuous VM starts autorun once even if same frame is rendered twice");
    continuous.advance_title(2);check(continuous.global_number(0)==2&&!continuous.unsupported,"Continuous VM restarts still-active page on next frame");
    auto conditional=map_with({{121,0,{2000000,1,0,256}},{121,0,{2000001,1,0,0}}});
    auto& condition=conditional.place.map.events.front().pages.front();condition.conditions[0]=0x21;condition.variables[0]=2000001;condition.thresholds[0]=0;
    conditional.update(0);conditional.update(17);check(conditional.global_number(0)==1&&conditional.can_walk(),"Condition made false by event prevents restart");
    auto multiple=map_with({{121,0,{2000000,1,0,256}}});auto second=multiple.place.map.events.front();second.id=2;second.pages.front().commands={{121,0,{2000001,1,0,256}}};multiple.place.map.events.push_back(second);
    multiple.update(0);multiple.update(17);check(multiple.global_number(0)==2&&multiple.global_number(1)==2&&!multiple.unsupported,"Two instant autoruns each progress once per frame without spinning or starving");
    auto erased=map_with({{121,0,{2000000,1,0,256}},{173,0,{-2,0}}});
    erased.update(0);erased.update(17);check(erased.global_number(0)==1&&erased.erased(1)&&erased.can_walk(),"Erased autorun does not restart");
    auto exit=map_with({{121,0,{2000000,1,0,256}},{172,0}});
    exit.update(0);exit.update(17);check(exit.global_number(0)==2&&!exit.unsupported,"Explicit event exit restarts still-active map autorun");
    auto wait=map_with({{121,0,{2000000,1,0,256}},{180,0,{3}}});
    wait.update(0);wait.update(17);wait.update(34);check(wait.global_number(0)==1&&wait.talking(),"Wait retains active interpreter without duplicate restart");
    wait.update(50);check(wait.global_number(0)==2&&!wait.unsupported,"Completed waiting autorun starts again");
    return 0;
}catch(const std::exception&e){std::cerr<<"FAIL "<<e.what()<<'\n';return 1;}
