package com.hatkid.mkxpz;

import java.util.LinkedHashSet;
import java.util.List;

/** Pure geometry for the floating menu, independent of a particular screen orientation. */
public final class FloatingMenuPosition {
 private FloatingMenuPosition(){}
 public static int clamp(int value,int min,int max){return Math.max(min,Math.min(Math.max(min,max),value));}
 public static int position(float fraction,int min,int max){
  if(!Float.isFinite(fraction))fraction=0;
  return clamp(min+Math.round(Math.max(0,Math.min(1,fraction))*Math.max(0,max-min)),min,max);
 }
 public static float fraction(int value,int min,int max){return max<=min?0:(clamp(value,min,max)-min)/(float)(max-min);}
 /** Avoid gamepad/FPS rectangles; prefer the point closest to the desired
  * position. Candidates at obstacle edges provide a bounded exact search. */
 public static int[] nearest(int desiredX,int desiredY,int minX,int minY,int maxX,int maxY,int size,int gap,List<int[]> obstacles){return nearest(desiredX,desiredY,minX,minY,maxX,maxY,size,gap,obstacles,false);}
 public static int[] nearest(int desiredX,int desiredY,int minX,int minY,int maxX,int maxY,int size,int gap,List<int[]> obstacles,boolean preferTop){
  int x=clamp(desiredX,minX,maxX),y=clamp(desiredY,minY,maxY);
  LinkedHashSet<Integer> xs=new LinkedHashSet<>(),ys=new LinkedHashSet<>();
  xs.add(x);xs.add(minX);xs.add(maxX);ys.add(y);ys.add(minY);ys.add(maxY);
  for(int[] r:obstacles){xs.add(clamp(r[0]-size-gap,minX,maxX));xs.add(clamp(r[2]+gap,minX,maxX));ys.add(clamp(r[1]-size-gap,minY,maxY));ys.add(clamp(r[3]+gap,minY,maxY));}
  long best=Long.MAX_VALUE;int[] found={x,y};
  for(int px:xs)for(int py:ys){
   long dx=(long)px-x,dy=(long)py-y,d=dx*dx+(preferTop?4:1)*dy*dy;if(d>=best)continue;
   boolean overlap=false;
   for(int[] r:obstacles)if(px<r[2]+gap&&px+size+gap>r[0]&&py<r[3]+gap&&py+size+gap>r[1]){overlap=true;break;}
   if(!overlap){best=d;found[0]=px;found[1]=py;}
  }
  return found; // crowded custom layouts can still keep the entire icon on-screen
 }
}
