package com.hatkid.mkxpz;

/** Recover on the next user-initiated launch, never automatically restart a
 * crashing game. A prior native startup crash is evidence, not a diagnosis. */
final class RgssStartupRecovery {
 private RgssStartupRecovery(){}
 static final int NORMAL=0,NO_CACHE=1,SAFE_RENDER=2;
 static int choose(int previousMode,boolean hadPathCache,boolean earlyNativeCrash,boolean userQuit,boolean previousCompatibility){
  int previous=Math.max(NORMAL,Math.min(SAFE_RENDER,previousMode));
  if(userQuit||!earlyNativeCrash)return previous;
  if(previousCompatibility||!hadPathCache||previous>=NO_CACHE)return SAFE_RENDER;
  return NO_CACHE;
 }
 static boolean earlyNative(long started,long ended,boolean rubyReached,boolean nativeCrash,boolean userQuit){
  return nativeCrash&&!userQuit&&!rubyReached&&started>0&&ended>=started&&ended-started<=15000L;
 }
}
