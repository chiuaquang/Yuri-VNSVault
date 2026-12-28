package com.onscripter;
/** SDL calls fillBuffer from a dedicated mixer thread. A paused mixer must be
 * awakened by user-requested exit as well as resume, or SDL_CloseAudio joins
 * a Java callback that can never finish. */
final class OnsAudioGate {
 private boolean paused,stopping;
 synchronized void pause(){paused=true;}
 synchronized void resume(){paused=false;notifyAll();}
 synchronized void stop(){stopping=true;notifyAll();}
 synchronized boolean writable(){return !paused&&!stopping;}
 synchronized boolean stopped(){return stopping;}
 synchronized boolean awaitWritable(){
  while(paused&&!stopping)try{wait();}catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
  return !stopping;
 }
}
