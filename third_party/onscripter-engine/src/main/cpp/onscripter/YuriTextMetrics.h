#ifndef YURI_TEXT_METRICS_H
#define YURI_TEXT_METRICS_H
#include "YuriSavedTranslation.h"
#include <climits>
// Word lookahead used only by Yuri's validated UTF-8 display mode.
// Legacy renderer paths retain existing width/encoding behavior. Limit reads
// to the known string buffer or history page, keep waits/control delimiters
// out of measured text, and use one glyph metric per codepoint (not per byte).
template<typename Metric>
inline int yuriUtf8WordAdvance(const char* text,size_t length,Metric measure){
    if(!text)return 0;
    YuriUTF8Decoder d;
    int total=0;
    for(size_t i=0;i<length&&i<4096;){
        char c=text[i];if(c=='\0'||c==' '||c=='\t'||c=='\r'||c=='\n'||c=='@'||c=='\\'||c=='/'||c=='#'||c=='!')break;
        int n=d.getNumBytes(c);
        if(n<1||i+(size_t)n>length)break;
        char glyph[4]={0,0,0,0};for(int j=0;j<n;j++)glyph[j]=text[i+j];
        int decoded=0;if(!d.canConvertNextChar(glyph,&decoded)||decoded!=n)break;
        int advance=measure(d.convertNextChar(glyph));
        if(advance>0){if(total>INT_MAX-advance)return INT_MAX;total+=advance;}
        i+=n;
    }
    return total;
}
#endif
