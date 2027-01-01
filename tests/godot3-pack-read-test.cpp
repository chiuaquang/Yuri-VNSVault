#include "yuri_pack_read.h"
#include <cassert>
#include <cstdio>
#include <cstring>
#include <limits>
#include <vector>

int main() {
    uint8_t dst[16] = {};
    uint64_t pos = 0; bool eof = false; int calls = 0;
    const uint8_t src[] = {1,2,3,4,5,6};
    uint64_t cursor = 0;
    auto partial = [&](uint8_t *d, uint64_t n) -> uint64_t {
        ++calls;
        uint64_t got = std::min<uint64_t>(2,std::min(n,uint64_t(sizeof(src))-cursor));
        if(got) std::memcpy(d,src+cursor,got);
        cursor+=got;
        return got;
    };
    assert(yuri_pack_read3(dst,5,6,pos,eof,partial)==5 && pos==5 && !eof && calls==3);
    assert(std::memcmp(dst,src,5)==0 && dst[5]==0);
    assert(yuri_pack_read3(dst+5,1,6,pos,eof,partial)==1 && pos==6 && !eof && dst[5]==6);
    assert(yuri_pack_read3(dst,1,6,pos,eof,partial)==0 && pos==6 && eof);
    assert(yuri_pack_read3(dst,5,6,pos,eof,partial)==0 && pos==6);
    std::puts("PASS partial positive counts, exact end and EOF cursor");

    pos=4;eof=false;calls=0;cursor=4;
    assert(yuri_pack_read3(dst,UINT64_MAX,6,pos,eof,partial)==2 && pos==6 && eof && calls==1);
    pos=UINT64_MAX;eof=false;calls=0;
    assert(yuri_pack_read3(dst,1,6,pos,eof,partial)==0 && eof && calls==0 && pos==UINT64_MAX);
    pos=0;eof=false;calls=0;
    assert(yuri_pack_read3(dst,0,6,pos,eof,partial)==0 && !eof && calls==0);
    std::puts("PASS huge request bounded to entry, invalid cursor and empty read");

    pos=0;eof=false;calls=0;
    auto zero=[&](uint8_t*,uint64_t)->uint64_t{++calls;return 0;};
    assert(yuri_pack_read3(dst,6,6,pos,eof,zero)==0 && pos==0 && eof && calls==1);
    pos=0;eof=false;
    auto invalid=[](uint8_t*,uint64_t)->uint64_t{return UINT64_MAX;};
    assert(yuri_pack_read3(dst,6,6,pos,eof,invalid)==0 && pos==0 && eof);
    std::puts("PASS zero progress and invalid underlying count stop");

    // Actual truncated underlying file: declared entry length 9, payload only 3.
    FILE *file=std::tmpfile();
    assert(file && std::fwrite(src,1,3,file)==3);
    std::rewind(file);pos=0;eof=false;std::memset(dst,0xCC,sizeof(dst));
    auto read=[&](uint8_t *d,uint64_t n)->uint64_t{return std::fread(d,1,n,file);};
    assert(yuri_pack_read3(dst,9,9,pos,eof,read)==3 && pos==3 && eof);
    assert(std::memcmp(dst,src,3)==0 && dst[3]==0xCC);
    assert(yuri_pack_read3(dst,1,9,pos,eof,read)==0 && pos==3);
    std::fclose(file);
    std::puts("PASS truncated actual file returns only actual bytes and leaves tail untouched");

    // JNI requests are bounded even for a large logical entry/read.
    const uint64_t total=17ULL*1024*1024;
    std::vector<uint8_t> big(total);pos=0;eof=false;calls=0;
    auto bounded=[&](uint8_t *d,uint64_t n)->uint64_t{
        ++calls;assert(n<=8ULL*1024*1024);std::memset(d,7,n);return n;
    };
    assert(yuri_pack_read3(big.data(),total,total,pos,eof,bounded)==total && calls==3 && pos==total && !eof);
    assert(big.front()==7 && big.back()==7);
    std::puts("PASS JNI-bound chunk size and complete large entry");
}
