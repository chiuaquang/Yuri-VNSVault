#include "../upstream/yuri_live_dialogue.h"
#include <cassert>
int main(){std::vector<std::string> x={"Hello", "Choice"};assert(YuriLive::Resolve(x));assert(x[0]=="Hello"&&x[1]=="Choice");}
