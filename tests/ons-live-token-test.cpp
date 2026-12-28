#include "ScriptHandler.h"
#include "YuriTextMetrics.h"
#include <cassert>
#include <cstring>
#include <cstdio>
static bool ready=false;
static int seen=0;
static std::string lookup(char kind,const char* source){
 ++seen;
 if(kind=='D'&&std::strcmp(source,"Hello there@")==0)return ready?u8"Câu mới@":"";
 if(kind=='C'&&std::strcmp(source,"Yes")==0)return ready?u8"Có":"";
 return "";
}
int main(int argc,char**argv){
 assert(argc==3);
 ScriptHandler live, saved;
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
 const char* word=u8"Tiếng@";
 int glyphs=0;
 int width=yuriUtf8WordAdvance(word,strlen(word),[&](unsigned short cp){glyphs++;assert(cp!=0xfffd);return 7;});
 assert(glyphs==5&&width==35);
 char truncated[]={(char)0xe1,(char)0xba};
 assert(yuriUtf8WordAdvance(truncated,2,[](unsigned short){return 999;})==0);
 std::puts("PASS UTF-8 word lookahead measures Vietnamese glyphs exactly once and excludes control suffixes");
 std::puts("PASS live callback only replaces complete ready token; original current/next pointers unchanged; saved wins over new result");
}
