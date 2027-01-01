#include "ScriptHandler.h"
#include <cassert>
#include <cstring>
#include <cstdio>
int main(int argc,char**argv){
 assert(argc==2);
 ScriptHandler parser;
 assert(parser.openScript(argv[1])==0);
 parser.setCurrent(parser.getAddressByLine(4));
 assert(!std::strcmp(parser.readToken(),u8"Hãy mở cánh cửa.@"));
 assert(parser.isText());
 parser.setCurrent(parser.getAddressByLine(5));
 assert(!std::strcmp(parser.readToken(),"mov"));
 assert(!parser.isText());
 std::puts("PASS native ONS parser reads actual exported CJK->Vietnamese text and retains next command");
}
