package com.onscripter;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import androidx.annotation.Keep;

class AudioThread {
    private AudioTrack mAudio;
    private byte[] mAudioBuffer;
    private final OnsAudioGate gate=new OnsAudioGate();
    public AudioThread(){nativeAudioInitJavaCallbacks();}

    /* Called from SDL_androidaudio.c. Non-blocking writes plus bounded waits
       allow pause/exit to interrupt each partial buffer without holding locks
       around a blocking AudioTrack operation. */
    @Keep int fillBuffer(){
        if(!gate.awaitWritable())return 0;
        int offset=0,length;
        synchronized(this){if(mAudio==null||mAudioBuffer==null)return 0;length=mAudioBuffer.length;}
        while(offset<length){
            if(!gate.awaitWritable())return 0;
            int written;
            synchronized(this){
                if(mAudio==null||mAudioBuffer==null)return 0;
                if(!gate.writable())continue;
                try{written=mAudio.write(mAudioBuffer,offset,length-offset,AudioTrack.WRITE_NON_BLOCKING);}
                catch(IllegalStateException e){return 0;}
            }
            if(written<0)return 0;
            if(written==0){
                try{Thread.sleep(4);}catch(InterruptedException e){Thread.currentThread().interrupt();return 0;}
            }else offset+=written;
        }
        return 1;
    }

    @Keep synchronized int initAudio(int rate,int channels,int encoding,int bufSize){
        if(mAudio!=null)return mAudioBuffer.length;
        // SDL expects a zero return on unsupported format/initialization failure.
        int format=encoding==1?AudioFormat.ENCODING_PCM_16BIT:AudioFormat.ENCODING_PCM_8BIT;
        int channelConfig=channels==1?AudioFormat.CHANNEL_OUT_MONO:AudioFormat.CHANNEL_OUT_STEREO;
        int min=AudioTrack.getMinBufferSize(rate,channelConfig,format);
        if(min<=0||bufSize<=0)return 0;
        int frameBytes=(encoding==1?2:1)*(channels==1?1:2);
        long capacity=Math.max(min,bufSize);
        capacity=((capacity+frameBytes-1)/frameBytes)*frameBytes;
        if(capacity>8L*1024*1024||gate.stopped())return 0;
        AudioTrack track=null;
        try{
            track=new AudioTrack(AudioManager.STREAM_MUSIC,rate,channelConfig,format,(int)capacity,AudioTrack.MODE_STREAM);
            if(track.getState()!=AudioTrack.STATE_INITIALIZED){track.release();return 0;}
            if(gate.writable())track.play();
            mAudioBuffer=new byte[(int)capacity];mAudio=track;
            return mAudioBuffer.length;
        }catch(IllegalArgumentException|IllegalStateException e){if(track!=null)track.release();return 0;}
    }

    @Keep public synchronized byte[] getBuffer(){return mAudioBuffer;}

    @Keep public synchronized int deinitAudio(){
        // This callback runs after SDL joined its mixer thread. Do not leave a
        // stop signal set across legitimate native reopens (different sounds).
        if(mAudio!=null){
            try{mAudio.stop();}catch(IllegalStateException ignored){}
            mAudio.release();mAudio=null;
        }
        mAudioBuffer=null;
        return 1;
    }

    @Keep public int initAudioThread(){
        // Android's scheduler provides an appropriate audio thread priority.
        // Avoid raising the Java thread to MAX_PRIORITY and starving rendering.
        try{android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);}
        catch(SecurityException ignored){}
        return 1;
    }

    public synchronized void onPause(){
        gate.pause();
        if(mAudio!=null)try{mAudio.pause();}catch(IllegalStateException ignored){}
    }
    public synchronized void onResume(){
        if(gate.stopped())return;
        if(mAudio!=null)try{mAudio.play();}catch(IllegalStateException ignored){}
        gate.resume();
    }
    public void requestStop(){gate.stop();}
    private native int nativeAudioInitJavaCallbacks();
}
