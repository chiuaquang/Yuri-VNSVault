#include "../tools/godot/yuri_read_full.h"
#include <cassert>
#include <cstring>
#include <iostream>
#include <vector>

int main() {
 std::vector<uint8_t> source(20 * 1024 * 1024 + 17);
 for (size_t i=0;i<source.size();i++) source[i]=uint8_t((i*31+7)%251);
 std::vector<uint8_t> out(source.size(),0);
 uint64_t offset=0;int calls=0;
 auto got=yuri_read_full(out.data(),out.size(),[&](uint8_t *dst,uint64_t want){
  assert(want<=8*1024*1024);++calls;
  uint64_t n=std::min(want,uint64_t(77777));
  std::memcpy(dst,source.data()+offset,n);offset+=n;return n;
 });
 assert(got==source.size()&&out==source&&calls>2);
 std::cout<<"PASS large pack payload repeated partial reads\n";
 out.assign(16,0xCC);calls=0;
 got=yuri_read_full(out.data(),16,[&](uint8_t *dst,uint64_t want)->uint64_t{
  if(calls++)return 0;
  assert(want>=3);std::memset(dst,42,3);return 3;
 });
 assert(got==3&&out[0]==42&&out[3]==0xCC&&calls==2);
 std::cout<<"PASS short/truncated read reports only actual bytes\n";
 got=yuri_read_full(out.data(),16,[](uint8_t*,uint64_t want){return want+1;});
 assert(got==0);
 std::cout<<"PASS invalid returned read length rejected\n";
 calls=0;got=yuri_read_full(nullptr,0,[&](uint8_t*,uint64_t){++calls;return uint64_t(0);});
 assert(got==0&&calls==0);
 std::cout<<"PASS zero-size read makes no request\n";
}
