/* GPL-2.0-or-later, mkxp-z safe integer framebuffer geometry. */
#ifndef MKXPZ_SCALING_POLICY_H
#define MKXPZ_SCALING_POLICY_H
#include <algorithm>
namespace ScalingPolicy {
struct Scale { int x,y; };
inline int fitting(int base,int target) { return base>0&&target>0?target/base:0; }
inline Scale integerScale(int baseW,int baseH,int targetW,int targetH,bool fixedAspect) {
    Scale result{fitting(baseW,targetW),fitting(baseH,targetH)};
    if(fixedAspect) result.x=result.y=std::min(result.x,result.y);
    return result;
}
inline bool fits(Scale scale) { return scale.x>0&&scale.y>0; }
inline bool canAllocate(int baseW,int baseH,Scale scale,int maxTexture) {
    return baseW>0&&baseH>0&&fits(scale)&&maxTexture>0
      && scale.x<=maxTexture/baseW&&scale.y<=maxTexture/baseH;
}
}
#endif
