// Host-only unit test of geometry. This does not run an Android GL driver.
#include "../third_party/mkxp-z-android-reworked/app/jni/mkxp-z/src/display/scaling-policy.h"
#include <cassert>
#include <iostream>
int main(){
    using namespace ScalingPolicy;
    auto s=integerScale(544,416,2340,1080,true);
    assert(s.x==2&&s.y==2&&fits(s)&&canAllocate(544,416,s,4096));
    s=integerScale(544,416,400,360,true);
    assert(!fits(s)&&!canAllocate(544,416,s,4096));
    s=integerScale(544,416,0,1080,true);assert(!fits(s));
    s=integerScale(0,416,2340,1080,true);assert(!fits(s));
    s=integerScale(544,416,2340,1080,false);assert(s.x==4&&s.y==2);
    assert(!canAllocate(544,416,s,2048));
    s=integerScale(544,416,544,416,true);assert(s.x==1&&s.y==1);
    s=integerScale(816,624,2340,1080,true);assert(s.x==1&&s.y==1);
    std::cout<<"8 safe integer geometry cases passed; Android renderer not rebuilt\n";
}
