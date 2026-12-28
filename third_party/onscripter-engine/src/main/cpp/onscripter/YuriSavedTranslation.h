#ifndef YURI_SAVED_TRANSLATION_H
#define YURI_SAVED_TRANSLATION_H
#include <stdio.h>
#include <cstdint>
#include <cstring>
#include <string>
#include <unordered_map>
#include <utility>
#include "ScriptDecoder.h"

// Separate explicit decoder: leave legacy detection and Japanese/Chinese
// decoders unchanged. The Java reader permits only checked BMP UTF-8 scripts.
class YuriUTF8Decoder : public UTF8Decoder {
public:
    int getNumBytes(char c) override {
        unsigned char a = static_cast<unsigned char>(c);
        if (a < 0x80) return 1;
        if (a >= 0xc2 && a <= 0xdf) return 2;
        if (a >= 0xe0 && a <= 0xef) return 3;
        return 1; // malformed/unsupported data makes progress
    }
    bool canConvertNextChar(char* b, int* n) override {
        if (!b || !*b) return false;
        unsigned char a = static_cast<unsigned char>(b[0]);
        int len = getNumBytes(b[0]);
        if (a >= 0x80 && len == 1) return false;
        unsigned short cp = a < 0x80 ? a : a & (len == 2 ? 0x1f : 0x0f);
        for (int i = 1; i < len; i++) {
            if (!b[i] || (static_cast<unsigned char>(b[i]) & 0xc0) != 0x80) return false;
            cp = (cp << 6) | (static_cast<unsigned char>(b[i]) & 0x3f);
        }
        if ((len == 2 && cp < 0x80) || (len == 3 && cp < 0x800) || (cp >= 0xd800 && cp <= 0xdfff)) return false;
        *n = len;
        return true;
    }
    unsigned short convertNextChar(char* b) override {
        int n=0;
        if (!canConvertNextChar(b,&n)) return 0xfffd;
        unsigned short cp=static_cast<unsigned char>(b[0]) & (n==1?0x7f:n==2?0x1f:0x0f);
        for(int i=1;i<n;i++) cp=(cp<<6)|(static_cast<unsigned char>(b[i])&0x3f);
        return cp;
    }
    const char* getName() override { return "Yuri BMP UTF-8"; }
};

class YuriSavedTranslation {
public:
    typedef std::string (*LiveLookup)(char,const char*);
private:
    std::unordered_map<std::string,std::string> rows;
    LiveLookup liveLookup=nullptr;
    std::string readyLive;
    static bool get32(FILE* f, uint32_t& out){
        unsigned char b[4]; if (::fread(b,1,4,f)!=4) return false;
        out=(uint32_t(b[0])<<24)|(uint32_t(b[1])<<16)|(uint32_t(b[2])<<8)|b[3];
        return true;
    }
    static bool readString(FILE* f,std::string& s){
        uint32_t n=0;if(!get32(f,n)||!n||n>4008)return false;
        s.resize(n); if(::fread(&s[0],1,n,f)!=n) return false;
        if(s.find('\0')!=std::string::npos||s.find('\n')!=std::string::npos||s.find('\r')!=std::string::npos)return false;
        YuriUTF8Decoder d;
        for(size_t i=0;i<s.size();){int len=0;if(!d.canConvertNextChar(&s[i],&len)||i+size_t(len)>s.size())return false;i+=len;}
        return true;
    }
public:
    bool load(const char* path){
        FILE* f=::fopen(path,"rb");if(!f)return false;
        uint32_t magic=0,count=0;bool good=get32(f,magic)&&magic==0x59555231&&get32(f,count)&&count<=100000;
        std::unordered_map<std::string,std::string> pending;
        size_t total=0;
        for(uint32_t i=0;good&&i<count;i++){
            std::string k,v;good=readString(f,k)&&readString(f,v)&&k.size()>1&&(k[0]=='D'||k[0]=='C');
            if(good){total+=k.size()+v.size();good=total<=64u*1024u*1024u;if(good)pending.emplace(std::move(k),std::move(v));}
        }
        good=good&&::getc(f)==EOF&&!::ferror(f);
        ::fclose(f);
        if(!good||pending.empty())return false;
        rows.swap(pending);return true;
    }
    bool live()const{return liveLookup!=nullptr;}
    bool active()const{return !rows.empty()||live();}
    void enableLive(LiveLookup lookup){liveLookup=lookup;}
    bool validUtf8(const char* text)const{ YuriUTF8Decoder d; for(char* p=const_cast<char*>(text);*p;){int n=0;if(!d.canConvertNextChar(p,&n))return false;p+=n;}return true;}
    const char* lookup(char kind,const char* source){
        if(!active()||!source||!*source)return source;
        std::string key(1,kind);key+=source;auto found=rows.find(key);
        if(found!=rows.end()){
            // Saved exact translation wins. Observe its position for nonblocking
            // prefetch only; never replace a saved row with a speculative result.
            if(liveLookup)liveLookup(kind,source);
            return found->second.c_str();
        }
        if(!liveLookup||key.size()>4008||!validUtf8(source))return source;
        readyLive=liveLookup(kind,source);
        if(readyLive.empty()||readyLive.size()>4008||readyLive.find('\0')!=std::string::npos||
            readyLive.find('\r')!=std::string::npos||readyLive.find('\n')!=std::string::npos||!validUtf8(readyLive.c_str()))return source;
        return readyLive.c_str();
    }
};
#endif
