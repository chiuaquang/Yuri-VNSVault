"""Run the exact native SyncPoint implementation against host mutex/cond primitives."""
import pathlib, subprocess, tempfile
root=pathlib.Path(__file__).resolve().parents[1]
native=(root/'third_party/mkxp-z-android-reworked/app/jni/mkxp-z/src/eventthread.cpp').read_text()
header=(root/'third_party/mkxp-z-android-reworked/app/jni/mkxp-z/src/eventthread.h').read_text()
body=native[native.index('void SyncPoint::haltThreads()'):]
decl=header[header.index('struct SyncPoint\n'):header.index('struct RGSSThreadData\n')]
source=r'''
#include <mutex>
#include <condition_variable>
#include <atomic>
#include <thread>
#include <cassert>
#include <iostream>
using SDL_mutex=std::mutex;
using SDL_cond=std::condition_variable;
struct AtomicFlag {
    std::atomic<bool> value{false};
    void set(){value.store(true);}
    void clear(){value.store(false);}
    operator bool(){return value.load();}
};
SDL_mutex* SDL_CreateMutex(){return new SDL_mutex;}
SDL_cond* SDL_CreateCond(){return new SDL_cond;}
void SDL_DestroyMutex(SDL_mutex* m){delete m;}
void SDL_DestroyCond(SDL_cond* c){delete c;}
void SDL_LockMutex(SDL_mutex* m){m->lock();}
void SDL_UnlockMutex(SDL_mutex* m){m->unlock();}
void SDL_CondBroadcast(SDL_cond* c){c->notify_all();}
void SDL_CondSignal(SDL_cond* c){c->notify_one();}
void SDL_CondWait(SDL_cond* c,SDL_mutex* m){
    std::unique_lock<std::mutex> lock(*m,std::adopt_lock);
    c->wait(lock); lock.release();
}
''' + decl + body + r'''
int main(){
    for(int i=0;i<1000;i++){
        SyncPoint sync;
        std::atomic<bool> returned{false};
        std::thread rgss([&]{
            while(!sync.mainSyncLocked()) std::this_thread::yield();
            sync.waitMainSync(); returned=true;
        });
        sync.haltThreads();
        std::thread audio1([&]{sync.passSecondarySync();});
        std::thread audio2([&]{sync.passSecondarySync();});
        sync.resumeThreads();
        rgss.join(); audio1.join(); audio2.join();
        assert(returned && !sync.mainSyncLocked());
    }
    std::cout<<"PASS 1000 native pause/resume handshakes (host condition variables)\n";
}
'''
with tempfile.TemporaryDirectory() as tmp:
    p=pathlib.Path(tmp)
    (p/'sync.cpp').write_text(source)
    subprocess.run(['g++','-std=c++14','-Wall','-Wextra','-Werror','-pthread',str(p/'sync.cpp'),'-o',str(p/'sync')],check=True)
    subprocess.run([str(p/'sync')],check=True,timeout=30)
