// g++ -std=c++20 -O2 wolf-runtime/tests/Utf16Utf8Test.cpp -o /tmp/wolf-utf && /tmp/wolf-utf
#include "../native/utf16_utf8.hpp"
#include <iostream>
#include <stdexcept>
using wolf::utf16_utf8;
std::string convert(std::u16string_view v){return utf16_utf8(std::span<const char16_t>(v.data(),v.size()));}
void check(bool ok,const char* what){if(!ok)throw std::runtime_error(what);std::cout<<"PASS "<<what<<'\n';}
int main(){try{
 check(convert(u"ASCII") == "ASCII","ASCII unchanged");
 check(convert(u"\u1ec7\u1ed1\u65e5") == "\xe1\xbb\x87\xe1\xbb\x91\xe6\x97\xa5","Vietnamese/Japanese BMP codepoints encoded");
 check(convert(u"A\U0001f600B") == "A\xf0\x9f\x98\x80" "B","supplementary emoji produces standard UTF8, not CESU8");
 check(convert(std::u16string_view(u"A\0B",3)) == std::string("A\0B",3),"NUL preserved for downstream path validation");
 const std::u16string malformed{char16_t(0xd800),u'X',char16_t(0xdc00)};
 check(convert(malformed)=="\xef\xbf\xbdX\xef\xbf\xbd","isolated surrogates safely replaced");
 return 0;}catch(const std::exception&e){std::cerr<<e.what()<<'\n';return 1;}}
