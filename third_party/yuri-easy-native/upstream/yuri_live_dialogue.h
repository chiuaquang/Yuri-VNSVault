/* Yuri VNSVault EasyRPG native extension, GPL-3.0-or-later, based on EasyRPG Player. */
#ifndef YURI_LIVE_DIALOGUE_H
#define YURI_LIVE_DIALOGUE_H
#include <string>
#include <vector>
#ifdef __ANDROID__
#include <jni.h>
#include "platform/android/android.h"
namespace YuriLive {
inline bool WordWrap() {
    JNIEnv* env=EpAndroid::env;
    if (!env) return false;
    jclass cls=env->FindClass("org/easyrpg/player/player/YuriLiveBridge");
    if(!cls||env->ExceptionCheck()){env->ExceptionClear();return false;}
    jmethodID method=env->GetStaticMethodID(cls,"wordWrap","()Z");
    bool wrap=false;
    if(method&&!env->ExceptionCheck()) wrap=env->CallStaticBooleanMethod(cls,method);
    if(env->ExceptionCheck()){env->ExceptionClear();wrap=false;}
    env->DeleteLocalRef(cls);return wrap;
}
inline bool Lookup(std::string& text) {
    if(text.empty() || text.size()>16384 || !EpAndroid::env) return true;
    JNIEnv* env=EpAndroid::env;
    // Resolve the bridge class in the SDL Java caller context.
    // The SDL thread shares the app class loader on supported SDL3 versions;
    // an unavailable class/method fails open and never blocks native gameplay.
    jclass cls=env->FindClass("org/easyrpg/player/player/YuriLiveBridge");
    if(!cls||env->ExceptionCheck()){env->ExceptionClear();return true;}
    jmethodID method=env->GetStaticMethodID(cls,"lookup","([B)[B");
    if(!method||env->ExceptionCheck()){env->ExceptionClear();env->DeleteLocalRef(cls);return true;}
    jbyteArray in=env->NewByteArray(static_cast<jsize>(text.size()));
    if(!in||env->ExceptionCheck()){env->ExceptionClear();env->DeleteLocalRef(cls);return true;}
    env->SetByteArrayRegion(in,0,static_cast<jsize>(text.size()),reinterpret_cast<const jbyte*>(text.data()));
    jbyteArray out=static_cast<jbyteArray>(env->CallStaticObjectMethod(cls,method,in));
    bool done=true;
    if(env->ExceptionCheck())env->ExceptionClear();
    else if(!out)done=false;
    else {
        jsize size=env->GetArrayLength(out);
        if(size>0&&size<=65536){
            std::string translated(static_cast<size_t>(size),'\0');
            env->GetByteArrayRegion(out,0,size,reinterpret_cast<jbyte*>(&translated[0]));
            if(!env->ExceptionCheck()&&translated.find('\0')==std::string::npos)text=std::move(translated);
            else env->ExceptionClear();
        }
    }
    if(out)env->DeleteLocalRef(out);
    env->DeleteLocalRef(in);env->DeleteLocalRef(cls);return done;
}
}
#else
namespace YuriLive { inline bool Lookup(std::string&) {return true;} inline bool WordWrap(){return false;} }
#endif
namespace YuriLive {
inline bool Resolve(std::vector<std::string>& rows) {
    bool complete=true;
    for(auto& row:rows) if(!Lookup(row)) complete=false;
    return complete;
}
}
#endif
