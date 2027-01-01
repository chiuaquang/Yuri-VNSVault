#include "../tools/godot/yuri_direct_pread.h"
#include <cassert>
#include <chrono>
#include <cstdlib>
#include <iostream>
#include <thread>
#include <vector>
#include <array>
using namespace YuriDirectPread;
int main(){
 char path[]="/tmp/yuri-direct-pread-XXXXXX";
 int write_fd=mkstemp(path);assert(write_fd>=0);
 const uint64_t base=(1ull<<31)+131072, region=4*1024*1024, size=base+region;
 assert(ftruncate(write_fd,off_t(size))==0);
 std::vector<uint8_t> data(region);
 for(size_t i=0;i<data.size();++i)data[i]=uint8_t((i*37u+11u)&255u);
 assert(pwrite(write_fd,data.data(),data.size(),off_t(base))==ssize_t(data.size()));
 // A writable fd, wrong size, pipe or closed descriptor are refused.
 Source source;
 assert(!source.open(write_fd,size));
 int fd=open(path,O_RDONLY|O_CLOEXEC);assert(fd>=0);
 assert(!source.open(fd,size-1));
 int pipes[2];assert(pipe(pipes)==0);assert(!source.open(pipes[0],size));::close(pipes[0]);::close(pipes[1]);
 assert(source.open(fd,size));::close(fd);
 Reader a,b;
 assert(a.open(source)&&b.open(source));
 a.seek(base+5);b.seek(base+400);
 std::array<uint8_t,128> buf{};
 assert(a.read(buf.data(),128)==128);assert(!memcmp(buf.data(),data.data()+5,128));assert(a.position()==base+133&&b.position()==base+400);
 assert(b.read(buf.data(),64)==64);assert(!memcmp(buf.data(),data.data()+400,64));
 a.seek_end(-3);assert(a.read(buf.data(),128)==3&&a.eof());assert(a.read(buf.data(),1)==0);
 a.seek_end(0);assert(a.position()==size);a.seek_end(INT64_MIN);assert(a.status()==Status::IO_ERROR);
 a.seek(base);assert(a.status()==Status::OK);
 a.close();b.close();
 // Cache limit is aggregate across independent readers.
 std::vector<std::unique_ptr<Reader>> many;
 for(unsigned i=0;i<MAX_CACHES+8;i++){
  auto r=std::make_unique<Reader>();assert(r->open(source));r->seek(base+i);assert(r->read(buf.data(),1)==1);
  many.push_back(std::move(r));
 }
 assert(cache_slots.load()==MAX_CACHES);many.clear();assert(cache_slots.load()==0);
 // Same bytes under parallel random reads; no lseek or shared cursor.
 auto run=[&](unsigned seed){
  Reader r;assert(r.open(source));std::array<uint8_t,65536> out{};
  uint64_t off=base+seed*65536;
  for(unsigned i=0;i<1893;i++){
   for(uint64_t n:{4,64,8,8,16,4}){
    r.seek(off);assert(r.read(out.data(),n)==n);assert(!memcmp(out.data(),data.data()+(off-base),n));off+=n;
   }
  }
  for(unsigned i=0;i<300;i++){
   const uint64_t n=1+(i*347u+seed)%65536u,p=(i*11239u+seed*8213u)%(region-n);
   r.seek(base+p);assert(r.read(out.data(),n)==n);assert(!memcmp(out.data(),data.data()+p,n));
  }
 };
 auto start=std::chrono::steady_clock::now();
 std::thread t1(run,0),t2(run,1),t3(run,2),t4(run,3);
 t1.join();t2.join();t3.join();t4.join();
 auto ms=std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-start).count();
 std::cout<<"DIRECT_PREAD_CONCURRENT_BYTES_OK opens="<<stats.opens<<" logical_reads="<<stats.reads<<" pread_calls="<<stats.syscalls<<" elapsed_ms="<<ms<<"\n";
 assert(stats.syscalls.load()<stats.reads.load()/4);
 // A source truncated during a cached read must report an error, not stale bytes.
 Reader truncated;assert(truncated.open(source));truncated.seek(size-65536);assert(truncated.read(buf.data(),16)==16);
 assert(ftruncate(write_fd,off_t(size-65535))==0);
 truncated.seek(size-65536+4);assert(truncated.read(buf.data(),4)==0&&truncated.status()==Status::IO_ERROR);
 truncated.seek(size-32);assert(truncated.read(buf.data(),128)==0&&truncated.status()==Status::IO_ERROR);
 assert(!source.available());Reader after;assert(!after.open(source));
 truncated.close();source.close();
 assert(cache_slots.load()==0);
 ::close(write_fd);unlink(path);
 std::cout<<"DIRECT_PREAD_64BIT_EOF_TRUNCATION_CACHE_AND_CAPABILITY_OK\n";
}
