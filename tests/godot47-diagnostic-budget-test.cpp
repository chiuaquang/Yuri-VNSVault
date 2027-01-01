#include "../tools/godot/yuri_diagnostic_budget.h"
#include <cassert>
#include <iostream>
using namespace YuriDiagnosticBudget;
int main(){
 Budget b;SampleGate gate;unsigned count=0;
 auto keep=[&](const std::string &line,bool force=false){auto d=b.take(line,force);if(d!=Decision::Drop)++count;return d;};
 assert(keep("DIRECT_FD_READY")==Decision::Keep);
 unsigned samples=0;
 for(uint64_t r=1;r<=3900000;r++){
  // Same fast-path and timing thresholds used by native direct diagnostics.
  if(r!=1&&(r&65535)!=0)continue;
  if(gate.take(r,r*16000/3900000,500000,5000,8)){
   assert(keep("DIRECT_IO 1 "+std::to_string(r)+" 100 82 4900000 17")==Decision::Keep);++samples;
  }
 }
 assert(samples>=2&&samples<=8);
 for(unsigned i=0;i<1000;i++){
  keep("RESOURCE_MISSING ctex "+std::to_string(i)+" 7");
  keep("RESOURCE_DECOMP_FALLBACK ctex "+std::to_string(i)+" 0");
  keep("RESOURCE_PC_PORTABLE_FALLBACK res "+std::to_string(i)+" 0");
  keep("TEXTURE_DECODE "+std::to_string(i)+" 100 900");
 }
 // Even saturated success/probe quotas cannot erase real error or final summaries.
 const std::string err="RESOURCE_FAILED scn 1234567890abcdef 16";
 assert(keep(err)==Decision::Keep);
 assert(keep(err)==Decision::Drop);
 assert(keep("PACK_SHORT_READ pack 64 5")==Decision::Keep);
 assert(keep("DIRECT_IO 2 3900000 4900000 82 4900000 17",true)==Decision::Keep);
 assert(keep("TEXTURE_DECODE 250 2000000 800",true)==Decision::Keep);
 assert(keep("DECOMP_FALLBACK_COUNT 250",true)==Decision::Keep);
 assert(keep("PORTABLE_FALLBACK_COUNT 250",true)==Decision::Keep);
 // Bound distinct errors explicitly, never pretend the log is complete on overflow.
 for(unsigned i=0;i<382;i++)assert(keep("RESOURCE_FAILED res "+std::to_string(i)+" 19")==Decision::Keep);
 assert(keep("RESOURCE_THREAD_REQUEST_FAILED gd 1234567890abcdef 19")==Decision::EssentialLimit);
 assert(b.dropped_errors()==1&&b.overflow_milestone());
 assert(keep("RESOURCE_FAILED other 9999999999999999 19")==Decision::Drop);
 assert(b.dropped_errors()==2&&b.overflow_milestone());
 assert(keep("DIRECT_IO 3 4000000 5100000 84 5100000 18",true)==Decision::Keep);
 assert(keep("TEXTURE_DECODE 300 2200000 950",true)==Decision::Keep);
 assert(keep("DECOMP_FALLBACK_COUNT 300",true)==Decision::Keep);
 assert(keep("PORTABLE_FALLBACK_COUNT 300",true)==Decision::Keep);
 assert(keep("RESOURCE_ERROR_OVERFLOW_COUNT 2",true)==Decision::Keep);
 assert(count<=512);
 std::cout<<"GODOT_DIAGNOSTIC_FLOOD_BUDGET_OK samples="<<samples<<" total="<<count<<" essential=384 summaries=9\n";
}
