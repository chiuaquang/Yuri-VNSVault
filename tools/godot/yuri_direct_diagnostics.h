#ifndef YURI_DIRECT_DIAGNOSTICS_H
#define YURI_DIRECT_DIAGNOSTICS_H
#include "platform/android/yuri_direct_pread.h"
#include "platform/android/yuri_pack_diagnostics.h"
namespace YuriDirectDiagnostics {
inline void direct_summary(bool force=false){
 auto &s=YuriDirectPread::stats;
 const uint64_t reads=s.reads.load(std::memory_order_relaxed);
 if(!reads)return;
 // Fast rejection for almost all tiny logical reads; no wall-clock query or
 // mutex while parsing millions of bytes one at a time.
 if(!force&&reads!=1&&(reads&65535)!=0)return;
 static YuriDiagnosticBudget::SampleGate gate;
 if(!force&&!gate.take(reads,YuriPackDiagnostics::now_ms(),500000,5000,8))return;
 YuriPackDiagnostics::line(std::string("DIRECT_IO ")+std::to_string(s.opens.load(std::memory_order_relaxed))+" "+
  std::to_string(reads)+" "+std::to_string(s.bytes.load(std::memory_order_relaxed))+" "+
  std::to_string(s.syscalls.load(std::memory_order_relaxed))+" "+std::to_string(s.actual.load(std::memory_order_relaxed))+" "+
  std::to_string(s.nanos.load(std::memory_order_relaxed)/1000000),force);
}
inline void lifecycle_summary(){
 direct_summary(true);
 YuriPackDiagnostics::texture_lifecycle_summary();
 YuriPackDiagnostics::overflow_summary();
}
}
#endif
