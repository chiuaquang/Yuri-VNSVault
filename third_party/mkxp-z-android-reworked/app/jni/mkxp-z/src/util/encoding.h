//
//  encoding.h
//  mkxp-z
//
//  Created by ゾロアーク on 6/22/21.
//

#ifndef encoding_h
#define encoding_h

#include <string>
#include <string.h>

#include "util/exception.h"
#include <iconv.h>
#include <uchardet.h>
#include <errno.h>

namespace Encoding {

// Valid UTF-8 (including ASCII) never needs statistical detection. Short
// names such as a game title can be misidentified by uchardet. Reject
// overlong encodings, surrogate code points and values beyond U+10FFFF.
static inline bool validUtf8(const std::string &str) {
    size_t i=0;
    while (i < str.size()) {
        unsigned char c=static_cast<unsigned char>(str[i++]);
        if (c<0x80) continue;
        unsigned int cp;
        size_t n;
        if (c>=0xc2 && c<=0xdf) { cp=c&0x1f; n=1; }
        else if (c>=0xe0 && c<=0xef) { cp=c&0x0f; n=2; }
        else if (c>=0xf0 && c<=0xf4) { cp=c&7; n=3; }
        else return false;
        if (str.size()-i<n) return false;
        const size_t len=n;
        while(n--) {
            unsigned char d=static_cast<unsigned char>(str[i++]);
            if((d&0xc0)!=0x80) return false;
            cp=(cp<<6)|(d&0x3f);
        }
        if ((len==1 && cp<0x80) || (len==2 && cp<0x800) ||
            (len==3 && cp<0x10000) || (cp>=0xd800 && cp<=0xdfff) ||
            cp>0x10ffff) return false;
    }
    return true;
}

static inline std::string getCharset(const std::string &str) {
    uchardet_t ud = uchardet_new();
    if (!ud) throw Exception(Exception::MKXPError, "Could not initialize encoding detector");
    if (uchardet_handle_data(ud, str.data(), str.size()) != 0) {
        uchardet_delete(ud);
        throw Exception(Exception::MKXPError, "Could not inspect string encoding");
    }
    uchardet_data_end(ud);
    const char *charset=uchardet_get_charset(ud);
    std::string ret=charset ? charset : "";
    uchardet_delete(ud);
    if (ret.empty())
        throw Exception(Exception::MKXPError, "Could not detect string encoding");
    return ret;
}

static inline std::string convertFromCharset(const std::string &str, const std::string &charset) {
    if(str.empty()) return str;
    if(str.size()>std::string().max_size()/4)
        throw Exception(Exception::MKXPError, "String too large to convert");
    std::string buf(str.size()*4, '\0');
    iconv_t cd=iconv_open("UTF-8",charset.c_str());
    // libiconv uses (iconv_t)-1 on unsupported encodings. Passing that
    // sentinel to iconv() dereferences an invalid pointer (SIGSEGV).
    if(cd==(iconv_t)-1)
        throw Exception(Exception::MKXPError, "Unsupported string encoding: %s",charset.c_str());
    size_t inLen=str.size(),outLen=buf.size();
    char *inPtr=const_cast<char*>(str.data());
    char *outPtr=&buf[0];
    errno=0;
    size_t result=iconv(cd,&inPtr,&inLen,&outPtr,&outLen);
    const int conversionError=errno;
    iconv_close(cd);
    if(result==(size_t)-1 || conversionError!=0 || inLen!=0)
        throw Exception(Exception::MKXPError,"Unable to convert string (Guessed encoding: %s)",charset.c_str());
    buf.resize(buf.size()-outLen);
    if(!validUtf8(buf))
        throw Exception(Exception::MKXPError,"Conversion returned invalid UTF-8");
    return buf;
}

static inline std::string convertString(const std::string &str) {
    if(validUtf8(str)) return str;
    return convertFromCharset(str,getCharset(str));
}

// Legacy RPG Maker Game.ini titles frequently use Windows ANSI. Limit the
// conservative Western fallback to the display title, never arbitrary JSON,
// paths or game scripts; other conversions keep their normal error semantics.
static inline std::string convertGameTitle(const std::string &str) {
    try { return convertString(str); }
    catch(const Exception &) { return convertFromCharset(str,"WINDOWS-1252"); }
}

}

#endif /* encoding_h */
