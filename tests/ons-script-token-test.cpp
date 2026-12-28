#include "ScriptHandler.h"
#include <cassert>
#include <cstring>
#include <cstdio>
int main(int argc,char**argv){
 assert(argc==3);
 ScriptHandler plain,saved;
 assert(plain.openScript(argv[1])==0);
 assert(saved.setYuriTranslations(argv[2]));
 assert(saved.openScript(argv[1])==0);
 int translated=0;
 for(int line=4;line<7;line++){
   char* a=plain.getAddressByLine(line);char* b=saved.getAddressByLine(line);
   plain.setCurrent(a);saved.setCurrent(b);
   const char* original=plain.readToken();const char* output=saved.readToken();
   std::printf("line %d: [%s] -> [%s]\n",line,original,output);
   assert(plain.getOffset(plain.getNext())==saved.getOffset(saved.getNext()));
   assert(plain.getOffset(plain.getCurrent())==saved.getOffset(saved.getCurrent()));
   if(std::strcmp(original,output)!=0)translated++;
 }
 assert(translated==3);
 std::puts("PASS native readToken replacements preserve original source pointers");
}
