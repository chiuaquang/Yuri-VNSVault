#pragma once
#include <algorithm>
#include <array>
#include <cmath>
#include <optional>

namespace wolf {
using QuadCorners = std::array<std::array<int,2>,4>; // TL, TR, BL, BR
struct QuadSample {double u,v;};
// Two shared-edge triangles, with texture coordinates continuous on TR–BL.
// Determinants are precomputed so the inner pixel loop never divides.
class QuadSampler {
    struct Triangle {
        double x,y, a,b,c,d, u0,v0,us,ut,vs,vt;
        bool valid;
        Triangle(const std::array<int,2>& p,const std::array<int,2>& q,const std::array<int,2>& r,
                 double u,double v,double du,double dv,double eu,double ev):
            x(p[0]),y(p[1]),a(0),b(0),c(0),d(0),u0(u),v0(v),us(du),ut(eu),vs(dv),vt(ev),valid(false) {
            const double qx=double(q[0])-x,qy=double(q[1])-y,rx=double(r[0])-x,ry=double(r[1])-y;
            const double det=qx*ry-qy*rx;
            if(std::abs(det)>1e-9){a=ry/det;b=-rx/det;c=-qy/det;d=qx/det;valid=true;}
        }
        std::optional<QuadSample> sample(double px,double py) const {
            if(!valid)return {};
            const double dx=px-x,dy=py-y,s=a*dx+b*dy,t=c*dx+d*dy;
            if(s < -1e-9 || t < -1e-9 || s+t>1.000000001)return {};
            return QuadSample{std::clamp(u0+s*us+t*ut,0.,1.),std::clamp(v0+s*vs+t*vt,0.,1.)};
        }
    };
    Triangle first,second;
public:
    explicit QuadSampler(const QuadCorners& p):
      first(p[0],p[1],p[2],0,0,1,0,0,1),
      second(p[3],p[2],p[1],1,1,-1,0,0,-1){}
    std::optional<QuadSample> sample(double x,double y) const {
        if(auto a=first.sample(x,y))return a;
        return second.sample(x,y);
    }
};
}
