#include "ScriptHandler.h"
#include "YuriTextMetrics.h"
#include <cassert>
#include <cstring>
#include <cstdio>
#include <new>
static bool ready=false;
static int seen=0;
static std::string lookup(char kind,const char* source){
 ++seen;
 if(kind=='D'&&std::strcmp(source,"Hello there@")==0)return ready?u8"Câu mới@":"";
 if(kind=='D'&&std::strcmp(source,u8"Été chaud@")==0)return ready?u8"Mùa hè nóng@":"";
 if(kind=='C'&&std::strcmp(source,"Yes")==0)return ready?u8"Có":"";
 return "";
}
int main(int argc,char**argv){
 assert(argc==3);
 // Poison storage to catch uninitialized parser flags on different host compilers.
 alignas(ScriptHandler) unsigned char storage[sizeof(ScriptHandler)];
 std::memset(storage,1,sizeof storage);
 ScriptHandler& live=*new(storage) ScriptHandler();
 alignas(ScriptHandler) unsigned char savedStorage[sizeof(ScriptHandler)];
 std::memset(savedStorage,1,sizeof savedStorage);
 ScriptHandler& saved=*new(savedStorage) ScriptHandler();
 live.setYuriLiveTranslations(lookup);
 assert(live.openScript(argv[1])==0);
 live.setCurrent(live.getAddressByLine(4));
 assert(!std::strcmp(live.readToken(),"Hello there@"));
 int offset=live.getOffset(live.getNext()),current=live.getOffset(live.getCurrent());
 ready=true;live.refreshYuriDisplayedText();
 assert(!std::strcmp(live.getStringBuffer(),u8"Câu mới@"));
 assert(live.getOffset(live.getNext())==offset&&live.getOffset(live.getCurrent())==current);
 assert(!std::strcmp(live.yuriTranslations.lookup('C',"Yes"),u8"Có"));
 assert(saved.setYuriTranslations(argv[2]));saved.setYuriLiveTranslations(lookup);
 assert(saved.openScript(argv[1])==0);
 saved.setCurrent(saved.getAddressByLine(4));
 assert(!std::strcmp(saved.readToken(),u8"Chào bạn@"));assert(seen>0);
 live.setCurrent(live.getAddressByLine(10)); // raw non-backtick Latin dialogue
 ready=false;assert(!std::strcmp(live.readToken(),u8"Été chaud@"));
 assert(!(live.getEndStatus()&ScriptHandler::END_1BYTE_CHAR));
 int rawOffset=live.getOffset(live.getNext());
 ready=true;live.refreshYuriDisplayedText();
 assert(!std::strcmp(live.getStringBuffer(),u8"Mùa hè nóng@"));
 assert(live.getEndStatus()&ScriptHandler::END_1BYTE_CHAR);
 assert(live.getOffset(live.getNext())==rawOffset);
 std::puts("PASS translated raw text enables proportional wrapping without changing source offset");
 const char* word=u8"Tiếng@";
 int glyphs=0;
 int width=yuriUtf8WordAdvance(word,strlen(word),[&](unsigned short cp){glyphs++;assert(cp!=0xfffd);return 7;});
 assert(glyphs==5&&width==35);
 char truncated[]={(char)0xe1,(char)0xba};
 assert(yuriUtf8WordAdvance(truncated,2,[](unsigned short){return 999;})==0);
 std::puts("PASS UTF-8 word lookahead measures Vietnamese glyphs exactly once and excludes control suffixes");
 saved.~ScriptHandler();
 live.~ScriptHandler();
 std::puts("PASS live callback only replaces complete ready token; original current/next pointers unchanged; saved wins over new result");
}
