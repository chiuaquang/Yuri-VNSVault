#ifndef YURI_DIRECT_PREAD_H
#define YURI_DIRECT_PREAD_H
// Android direct original EXE read-only capability. Pure POSIX helper also tested on host.
#include <algorithm>
#include <atomic>
#include <cerrno>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <fcntl.h>
#include <limits>
#include <memory>
#include <new>
#include <sys/stat.h>
#include <unistd.h>

namespace YuriDirectPread {
enum class Status { OK, EOF_REACHED, IO_ERROR };
struct Counters {
 std::atomic<uint64_t> opens{0}, reads{0}, bytes{0}, syscalls{0}, actual{0}, nanos{0};
};
inline Counters stats;
inline std::atomic<unsigned> cache_slots{0};
constexpr size_t CACHE_SIZE=65536;
constexpr unsigned MAX_CACHES=64;
constexpr size_t SMALL_READ=4096;

inline bool valid(int fd, uint64_t size) {
 struct stat st{};
 const int flags=fcntl(fd,F_GETFL);
 if (flags<0 || (flags&O_ACCMODE)!=O_RDONLY || size<128 ||
     size>uint64_t(std::numeric_limits<off_t>::max()) ||
     fstat(fd,&st)!=0 || !S_ISREG(st.st_mode) || st.st_size<0 || uint64_t(st.st_size)!=size) return false;
 uint8_t b=0;
 ssize_t n;
 do { n=pread(fd,&b,1,off_t(size-1)); } while (n<0 && errno==EINTR);
 return n==1;
}
class Source {
 int fd=-1;
 uint64_t length=0;
public:
 Source()=default;
 Source(const Source&)=delete;
 Source& operator=(const Source&)=delete;
 ~Source(){close();}
 bool open(int borrowed,uint64_t size) {
  close();
  if (!valid(borrowed,size)) return false;
  int owned=fcntl(borrowed,F_DUPFD_CLOEXEC,0);
  if (owned<0) return false;
  if (!valid(owned,size)) { ::close(owned); return false; }
  fd=owned;length=size;return true;
 }
 void close(){if(fd>=0)::close(fd);fd=-1;length=0;}
 bool available() const {return fd>=0 && valid(fd,length);}
 bool configured() const {return fd>=0;}
 uint64_t size() const {return length;}
 int clone() const {return available()?fcntl(fd,F_DUPFD_CLOEXEC,0):-1;}
};
class Reader {
 int fd=-1;
 uint64_t length=0,pos=0,cache_start=0;
 struct stat original{};
 size_t cache_length=0;
 std::unique_ptr<uint8_t[]> cache;
 Status error=Status::OK;
 bool alloc_cache() {
  if(cache)return true;
  unsigned count=cache_slots.load(std::memory_order_relaxed);
  while(count<MAX_CACHES) {
   if(cache_slots.compare_exchange_weak(count,count+1,std::memory_order_relaxed)) {
    cache.reset(new(std::nothrow) uint8_t[CACHE_SIZE]);
    if(!cache)cache_slots.fetch_sub(1,std::memory_order_relaxed);
    return bool(cache);
   }
  }
  return false;
 }
 uint64_t read_sys(uint8_t *dst,uint64_t amount,uint64_t offset) {
  uint64_t got=0;
  while(got<amount) {
   const size_t chunk=size_t(std::min<uint64_t>(amount-got,8u*1024u*1024u));
   auto t=std::chrono::steady_clock::now();
   ssize_t n;
   do{n=pread(fd,dst+got,chunk,off_t(offset+got));}while(n<0&&errno==EINTR);
   stats.syscalls.fetch_add(1,std::memory_order_relaxed);
   stats.nanos.fetch_add(uint64_t(std::chrono::duration_cast<std::chrono::nanoseconds>(std::chrono::steady_clock::now()-t).count()),std::memory_order_relaxed);
   if(n<=0){error=Status::IO_ERROR;break;}
   got+=uint64_t(n);
   stats.actual.fetch_add(uint64_t(n),std::memory_order_relaxed);
  }
  return got;
 }
public:
 Reader()=default;
 Reader(const Reader&)=delete;
 Reader& operator=(const Reader&)=delete;
 ~Reader(){close();}
 bool open(const Source& source) {
  close();fd=source.clone();if(fd<0)return false;
  length=source.size();
  if(fstat(fd,&original)!=0 || original.st_size<0 || uint64_t(original.st_size)!=length){close();return false;}
  stats.opens.fetch_add(1,std::memory_order_relaxed);return true;
 }
 void close(){
  if(fd>=0) ::close(fd);
  fd=-1;
  if(cache){cache.reset();cache_slots.fetch_sub(1,std::memory_order_relaxed);}
  length=pos=cache_start=cache_length=0;error=Status::OK;
 }
 bool is_open()const{return fd>=0;}
 uint64_t position()const{return pos;}
 uint64_t size()const{return length;}
 Status status()const{return error;}
 bool eof()const{return error==Status::EOF_REACHED;}
 void set_eof(bool e){if(error!=Status::IO_ERROR)error=e?Status::EOF_REACHED:Status::OK;}
 void seek(uint64_t at) {
  if(fd<0||at>uint64_t(std::numeric_limits<off_t>::max())){error=Status::IO_ERROR;return;}
  pos=at;error=Status::OK;
 }
 void seek_end(int64_t displacement) {
  if(displacement<0) {
   // Avoid signed overflow on INT64_MIN.
   const uint64_t magnitude=uint64_t(-(displacement+1))+1;
   if(magnitude>length){error=Status::IO_ERROR;return;}
   seek(length-magnitude);
  }else{
   if(uint64_t(displacement)>uint64_t(std::numeric_limits<off_t>::max())-length){error=Status::IO_ERROR;return;}
   seek(length+uint64_t(displacement));
  }
 }
 uint64_t read(uint8_t *dst,uint64_t amount) {
  stats.reads.fetch_add(1,std::memory_order_relaxed);
  if(fd<0||(!dst&&amount)){error=Status::IO_ERROR;return 0;}
  if(!amount)return 0;
  if(pos>=length){error=Status::EOF_REACHED;return 0;}
  const uint64_t wanted=std::min(amount,length-pos);
  error=Status::OK;
  uint64_t got=0;
  if(wanted<SMALL_READ&&alloc_cache()) {
   if(pos>=cache_start&&pos-cache_start<=cache_length&&wanted<=cache_length-(pos-cache_start)) {
    // Cached bytes must not hide a source truncation/change during play.
    struct stat current{};
    if(fstat(fd,&current)!=0 || current.st_size!=original.st_size ||
       current.st_mtim.tv_sec!=original.st_mtim.tv_sec || current.st_mtim.tv_nsec!=original.st_mtim.tv_nsec ||
       current.st_ctim.tv_sec!=original.st_ctim.tv_sec || current.st_ctim.tv_nsec!=original.st_ctim.tv_nsec){
     cache_length=0;error=Status::IO_ERROR;return 0;
    }
    std::memcpy(dst,cache.get()+size_t(pos-cache_start),size_t(wanted));got=wanted;
   } else {
    cache_start=pos;
    cache_length=size_t(read_sys(cache.get(),std::min<uint64_t>(CACHE_SIZE,length-pos),pos));
    got=std::min<uint64_t>(wanted,cache_length);
    if(got)std::memcpy(dst,cache.get(),size_t(got));
    // If a later byte in speculative read-ahead failed, successful requested bytes
    // still count; an actual requested short read is always an IO error.
    if(got==wanted)error=Status::OK;
   }
  } else got=read_sys(dst,wanted,pos);
  pos+=got;
  stats.bytes.fetch_add(got,std::memory_order_relaxed);
  if(got<wanted)error=Status::IO_ERROR;
  else if(amount>wanted)error=Status::EOF_REACHED;
  return got;
 }
};
}
#endif
