package com.hatkid.mkxpz.touch;

import java.util.ArrayList;
import java.util.HashMap;

/** Multipointer controls may share the same key. Only last release emits key-up. */
final class HeldKeys {
    interface Sink { void send(int key,boolean down); }
    private final HashMap<Integer,Integer> counts=new HashMap<>();
    private final Sink sink;
    HeldKeys(Sink sink){this.sink=sink;}
    void down(int key){int n=counts.getOrDefault(key,0);counts.put(key,n+1);if(n==0)sink.send(key,true);}
    void up(int key){int n=counts.getOrDefault(key,0);if(n==0)return;if(n>1){counts.put(key,n-1);return;}counts.remove(key);sink.send(key,false);}
    void releaseAll(){for(int key:new ArrayList<>(counts.keySet())){counts.remove(key);sink.send(key,false);}}
}
