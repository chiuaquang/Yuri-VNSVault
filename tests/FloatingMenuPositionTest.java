package com.hatkid.mkxpz;
import java.util.*;
public final class FloatingMenuPositionTest {
 static void ok(boolean value,String label){if(!value)throw new AssertionError(label);System.out.println("PASS "+label);}
 static boolean clean(int[] p,int size,int gap,List<int[]> r){for(int[] box:r)if(p[0]<box[2]+gap&&p[0]+size+gap>box[0]&&p[1]<box[3]+gap&&p[1]+size+gap>box[1])return false;return true;}
 static List<int[]> overlay(int w,int h,int fpsWidth){
  ArrayList<int[]> r=new ArrayList<>();
  float[][] buttons={{.13f,.68f,150},{.93f,.62f,54},{.85f,.76f,54},{.77f,.88f,54},{.85f,.48f,54},{.93f,.36f,54},{.77f,.62f,54},{.06f,.12f,54},{.94f,.12f,54},{.06f,.3f,54},{.06f,.44f,54},{.14f,.3f,54}};
  for(float[] b:buttons){int size=(int)Math.ceil(b[2]*1.15/2),x=(int)(b[0]*w),y=(int)(b[1]*h);r.add(new int[]{x-size,y-size,x+size,y+size});}
  if(fpsWidth>0)r.add(new int[]{w-fpsWidth-4,4,w-4,22});return r;
 }
 public static void main(String[] args){
  for(int[] dims:new int[][]{{820,380},{380,820},{932,430},{430,932}})for(int fps:new int[]{0,54,170}){
   int w=dims[0],h=dims[1],size=48,gap=4,maxX=w-size-gap,maxY=h-size-gap;
   List<int[]> boxes=overlay(w,h,fps);int[] p=FloatingMenuPosition.nearest(maxX,4,4,4,maxX,maxY,size,gap,boxes,true);
   ok(p[0]>=4&&p[0]<=maxX&&p[1]>=4&&p[1]<=maxY&&clean(p,size,gap,boxes)&&p[0]>=w/2&&p[1]<=h/4,"Default top-right safe: "+w+"x"+h+", FPS width "+fps);
  }
  int[] cutout=FloatingMenuPosition.nearest(800,0,35,4,720,328,48,4,Collections.emptyList());
  ok(Arrays.equals(cutout,new int[]{720,4}),"Drag clamps to cutout-safe frame");
  float x=FloatingMenuPosition.fraction(250,10,770),y=FloatingMenuPosition.fraction(122,4,330);
  int ax=FloatingMenuPosition.position(x,30,300),ay=FloatingMenuPosition.position(y,20,760);
  ok(Math.abs(x-FloatingMenuPosition.fraction(ax,30,300))<=1f/270&&Math.abs(y-FloatingMenuPosition.fraction(ay,20,760))<=1f/740,"Saved normalized coordinates survive orientation/resolution change");
  List<int[]> obstacle=Collections.singletonList(new int[]{100,100,180,180});
  int[] snapped=FloatingMenuPosition.nearest(125,123,4,4,380,780,48,4,obstacle);
  ok(clean(snapped,48,4,obstacle),"Drag release snaps away from a gamepad hitbox");
  int[] crowded=FloatingMenuPosition.nearest(1000,1000,4,4,180,300,48,4,Collections.singletonList(new int[]{0,0,1000,1000}));
  ok(crowded[0]==180&&crowded[1]==300,"Crowded layout cannot move icon offscreen");
 }
}
