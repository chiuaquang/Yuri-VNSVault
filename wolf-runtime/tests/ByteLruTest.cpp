#include "../native/byte_lru.hpp"
#include <iostream>
#include <stdexcept>
int main(){
 wolf::ByteLru<int,int> cache{10,3};int made=0;
 auto read=[&](int k,int size){return cache.get(k,[&]{++made;return size;},[](int n){return size_t(n);});};
 read(1,4);read(2,4);read(1,4);read(3,4);
 if(made!=3||cache.used()!=8||read(1,4)!=4||made!=3)throw std::runtime_error("hot cache item lost");
 read(2,4);if(made!=4||cache.used()>10||cache.size()>3)throw std::runtime_error("cold item not evicted");
 bool blocked=false;try{read(4,11);}catch(std::runtime_error&){blocked=true;}
 if(!blocked||cache.used()>10)throw std::runtime_error("oversize not rejected");
 std::cout<<"PASS LRU preserves hot images, evicts only as needed, rejects oversized entries\n";
}
