#pragma once
#include <cstdint>
#include <span>
#include <string>

namespace wolf {
/** JNI's modified UTF-8 is not JSON UTF-8. Encode actual UTF-16 code units,
 * preserving supplementary characters and replacing isolated surrogates. */
template<class CodeUnit>
std::string utf16_utf8(std::span<const CodeUnit> units) {
    static_assert(sizeof(CodeUnit)==2);
    std::string out;
    out.reserve(units.size()*2);
    for(std::size_t i=0;i<units.size();++i){
        std::uint32_t cp=static_cast<std::uint16_t>(units[i]);
        if(cp>=0xd800&&cp<=0xdbff){
            if(i+1<units.size()){
                const auto low=static_cast<std::uint16_t>(units[i+1]);
                if(low>=0xdc00&&low<=0xdfff){cp=0x10000+((cp-0xd800)<<10)+(low-0xdc00);++i;}
                else cp=0xfffd;
            }else cp=0xfffd;
        }else if(cp>=0xdc00&&cp<=0xdfff)cp=0xfffd;
        if(cp<=0x7f)out.push_back(char(cp));
        else if(cp<=0x7ff){out.push_back(char(0xc0|(cp>>6)));out.push_back(char(0x80|(cp&63)));}
        else if(cp<=0xffff){out.push_back(char(0xe0|(cp>>12)));out.push_back(char(0x80|((cp>>6)&63)));out.push_back(char(0x80|(cp&63)));}
        else{out.push_back(char(0xf0|(cp>>18)));out.push_back(char(0x80|((cp>>12)&63)));out.push_back(char(0x80|((cp>>6)&63)));out.push_back(char(0x80|(cp&63)));}
    }
    return out;
}
}
