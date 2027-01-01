#ifndef YURI_DIAGNOSTIC_BUDGET_H
#define YURI_DIAGNOSTIC_BUDGET_H
#include <array>
#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_set>
namespace YuriDiagnosticBudget {
enum class Kind : unsigned { Error, Probe, Direct, Texture, Decomp, Portable, Other, Summary, END };
enum class Decision { Drop, Keep, EssentialLimit };
inline bool begins(const std::string &s,const char *prefix){return s.rfind(prefix,0)==0;}
inline Kind kind(const std::string &s,bool forced=false){
 if(forced&&(begins(s,"DIRECT_IO ")||begins(s,"TEXTURE_DECODE ")||begins(s,"DECOMP_FALLBACK_COUNT ")||begins(s,"PORTABLE_FALLBACK_COUNT ")||begins(s,"RESOURCE_ERROR_OVERFLOW_COUNT ")))return Kind::Summary;
 if(begins(s,"RESOURCE_FAILED ")||begins(s,"RESOURCE_THREAD_REQUEST_FAILED ")||begins(s,"RESOURCE_PC_PORTABLE_REJECTED ")||begins(s,"PACK_SHORT_READ ")||begins(s,"PACK_MOUNT "))return Kind::Error;
 if(begins(s,"RESOURCE_MISSING ")||begins(s,"PACK_EXISTS "))return Kind::Probe;
 if(begins(s,"DIRECT_IO "))return Kind::Direct;
 if(begins(s,"TEXTURE_DECODE "))return Kind::Texture;
 if(begins(s,"RESOURCE_DECOMP_FALLBACK ")||begins(s,"DECOMP_FALLBACK_COUNT "))return Kind::Decomp;
 if(begins(s,"RESOURCE_PC_PORTABLE_FALLBACK ")||begins(s,"PORTABLE_FALLBACK_COUNT "))return Kind::Portable;
 return Kind::Other;
}
// Caller holds its mutex. Separate budgets prevent successful probes/samples
// from exhausting real load error or lifecycle summary capacity. Duplicate
// actual error lines are intentionally represented by one exact line.
class Budget {
 static constexpr std::array<unsigned,size_t(Kind::END)> limits{{384,24,8,12,16,16,16,10}};
 std::array<unsigned,size_t(Kind::END)> used{};
 std::unordered_set<std::string> errors;
 bool limit_reported=false;
 uint64_t overflow=0;
 unsigned overflow_samples=0;
public:
 Decision take(const std::string &line,bool force=false){
  const Kind k=kind(line,force);const auto i=size_t(k);
  if(k==Kind::Error&&errors.count(line))return Decision::Drop;
  if(used[i]>=limits[i]){
   if(k==Kind::Error){
    if(overflow!=UINT64_MAX)++overflow;
    if(!limit_reported){limit_reported=true;return Decision::EssentialLimit;}
   }
   return Decision::Drop;
  }
  ++used[i];
  if(k==Kind::Error)errors.insert(line);
  return Decision::Keep;
 }
 uint64_t dropped_errors()const{return overflow;}
 bool overflow_milestone(){
  if(overflow_samples>=8||!overflow||(overflow&(overflow-1))!=0)return false;
  ++overflow_samples;return true;
 }
};
static_assert(384+24+8+12+16+16+16+10+1+8<=512,"bounded native diagnostics");
class SampleGate {
 std::mutex lock;
 uint64_t last_count=0,last_ms=0;
 unsigned count=0;
public:
 bool take(uint64_t current,uint64_t ms,uint64_t min_count,uint64_t min_ms,unsigned cap){
  std::lock_guard<std::mutex> guard(lock);
  if(count>=cap||!current)return false;
  if(count && (current<=last_count || current-last_count<min_count || ms<last_ms || ms-last_ms<min_ms))return false;
  ++count;last_count=current;last_ms=ms;return true;
 }
};
}
#endif
