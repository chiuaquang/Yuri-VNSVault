package com.hatkid.mkxpz.touch;

import java.util.List;

/** Floating panel geometry in pixels, choosing a right-side slot with minimal overlap. */
final class EditorPanelGeometry {
    static int clamp(int x,int extent,int panel){return Math.max(0,Math.min(Math.max(0,extent-panel),x));}
    static int[] initial(int w,int h,int pw,int ph,int inset,List<int[]> obstacles){
        int right=clamp(w-pw-inset,w,pw),left=clamp(inset,w,pw);
        int middle=clamp((h-ph)/2,h,ph),top=clamp(inset,h,ph),bottom=clamp(h-ph-inset,h,ph);
        int[][] spots={{right,middle},{right,top},{right,bottom},{left,middle},{left,top},{left,bottom},
            {clamp((w-pw)/2,w,pw),top},{clamp((w-pw)/2,w,pw),bottom}};
        long best=Long.MAX_VALUE;int[] chosen=spots[0];
        for(int[] p:spots){
            long score=0;
            for(int[] r:obstacles){
                int iw=Math.max(0,Math.min(p[0]+pw,r[2])-Math.max(p[0],r[0]));
                int ih=Math.max(0,Math.min(p[1]+ph,r[3])-Math.max(p[1],r[1]));
                score+=(long)iw*ih;
            }
            if(score<best){chosen=p;best=score;}
        }
        return chosen.clone();
    }
}
