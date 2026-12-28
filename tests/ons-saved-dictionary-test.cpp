#include "YuriSavedTranslation.h"
#include <cassert>
#include <cstdio>
#include <cstring>
int main(int argc,char **argv){
 assert(argc==2); YuriSavedTranslation rows;
 assert(rows.load(argv[1]));assert(rows.active());
 assert(!std::strcmp(rows.lookup('D',"Hello there@"),u8"Chào bạn@"));
 assert(!std::strcmp(rows.lookup('D',"Second line"),u8"Dòng thứ hai"));
 assert(!std::strcmp(rows.lookup('C',"Yes"),u8"Có"));
 assert(!std::strcmp(rows.lookup('C',"No"),u8"Không"));
 assert(!std::strcmp(rows.lookup('D',"Preferred chapter\\"),u8"Chương kế tiếp\\"));
 const char* source="Untranslated";assert(rows.lookup('D',source)==source);
 assert(!rows.load("missing-translation.bin"));assert(rows.lookup('D',"Hello there@")!=nullptr);
 YuriUTF8Decoder d;
 char words[]=u8"Tiếng Việt: ă â ê ô ơ ư đ Ắ Ễ Ữ Ỷ ộ";
 unsigned short expected[]={0x54,0x69,0x1ebf,0x6e,0x67,0x20,0x56,0x69,0x1ec7,0x74,0x3a,0x20,0x103,0x20,0xe2,0x20,0xea,0x20,0xf4,0x20,0x1a1,0x20,0x1b0,0x20,0x111,0x20,0x1eae,0x20,0x1ec4,0x20,0x1eee,0x20,0x1ef6,0x20,0x1ed9};
 char* p=words;for(unsigned short cp:expected){int n=0;assert(d.canConvertNextChar(p,&n));assert(d.convertNextChar(p)==cp);p+=n;}assert(*p==0);
 char invalid[]={char(0xe1),char(0x80),0};int n=0;assert(!d.canConvertNextChar(invalid,&n));assert(d.convertNextChar(invalid)==0xfffd);
 char four[]={char(0xf0),char(0x9f),char(0x98),char(0x80),0};assert(!d.canConvertNextChar(four,&n));
 assert(rows.validUtf8(words));assert(!rows.validUtf8(invalid));
 std::puts("PASS native dictionary exact first display and 35 Vietnamese glyph codepoints / malformed sequence guards");
}
