/* Yuri VNSVault EasyRPG native extension, GPL-3.0-or-later, based on EasyRPG Player. */
#ifndef YURI_LIVE_DIALOGUE_H
#define YURI_LIVE_DIALOGUE_H
#include <string>
#include <vector>
#ifdef __ANDROID__
#include <jni.h>
#include <cstdlib>
#include "font.h"
#include "filefinder.h"
#include "utils.h"
#include "platform/android/android.h"
namespace YuriLive {
// Font defaults are mutable only on SDL's interpreter/renderer thread.
// Pending request is prepared and validated by the Java main-app broker.
inline void RefreshFont() {
    JNIEnv* env=EpAndroid::env;
    if(!env)return;
    jclass cls=env->FindClass("org/easyrpg/player/player/YuriLiveBridge");
    if(!cls||env->ExceptionCheck()){env->ExceptionClear();return;}
    jmethodID method=env->GetStaticMethodID(cls,"fontRequest","()Ljava/lang/String;");
    if(!method||env->ExceptionCheck()){env->ExceptionClear();env->DeleteLocalRef(cls);return;}
    jstring raw=static_cast<jstring>(env->CallStaticObjectMethod(cls,method));
    if(env->ExceptionCheck()){env->ExceptionClear();env->DeleteLocalRef(cls);return;}
    if(!raw){env->DeleteLocalRef(cls);return;}
    const char* utf=env->GetStringUTFChars(raw,nullptr);
    std::string request=utf?utf:"";
    if(utf)env->ReleaseStringUTFChars(raw,utf);
    env->DeleteLocalRef(raw);
    if(env->ExceptionCheck()){env->ExceptionClear();env->DeleteLocalRef(cls);return;}
    size_t a=request.find('\n'),b=a==std::string::npos?std::string::npos:request.find('\n',a+1);
    if(a==std::string::npos||b==std::string::npos||request.size()>4096){env->DeleteLocalRef(cls);return;}
    char* end=nullptr;
    jlong revision=static_cast<jlong>(std::strtoll(request.c_str(),&end,10));
    if(revision<=0||end!=request.c_str()+a){env->DeleteLocalRef(cls);return;}
    long size=std::strtol(request.c_str()+a+1,&end,10);
    std::string path=request.substr(b+1);
    bool ok=false;
    if(end==request.c_str()+b&&size>=10&&size<=14){
        if(path=="__game__"){
            // Revert to the original project's bundled Font/Font2, not
            // the mounted translated PO font. No game data changes.
            auto game=FileFinder::Game();
            auto exts=Utils::MakeSvArray(".ttf",".otf",".ttc");
            auto load=[&](std::string_view name,FontRef& font){
                auto filename=game.FindFile("Font",name,exts);
                if(filename.empty())return true; // engine's normal builtin fallback
                font=Font::CreateFtFont(game.OpenInputStream(filename),static_cast<int>(size),false,false);
                return static_cast<bool>(font);
            };
            FontRef gothic,mincho;
            if(load("Font",gothic)&&load("Font2",mincho)){
                Font::SetDefault(gothic,false);
                Font::SetDefault(mincho,true);
                ok=true;
            }
        } else if(path.rfind("/data/",0)==0&&path.find("/yuri-fonts/")!=std::string::npos&&
                  path.find("..") == std::string::npos&&path.size()>4&&
                  (path.substr(path.size()-4)==".ttf"||path.substr(path.size()-4)==".otf")){
            auto font=Font::CreateFtFont(FileFinder::Root().OpenInputStream(path),static_cast<int>(size),false,false);
            if(font){
                // Only replace working defaults after FreeType has loaded
                // the new face. SetDefault retains engine fallback glyphs.
                Font::SetDefault(font,false);
                Font::SetDefault(font,true);
                ok=true;
            }
        }
    }
    jmethodID ack=env->GetStaticMethodID(cls,"fontApplied","(JZ)V");
    if(ack&&!env->ExceptionCheck())env->CallStaticVoidMethod(cls,ack,revision,static_cast<jboolean>(ok));
    if(env->ExceptionCheck())env->ExceptionClear();
    env->DeleteLocalRef(cls);
}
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
namespace YuriLive { inline bool Lookup(std::string&) {return true;} inline bool WordWrap(){return false;} inline void RefreshFont(){} }
#endif
namespace YuriLive {
inline bool Resolve(std::vector<std::string>& rows) {
    RefreshFont();
    bool complete=true;
    for(auto& row:rows) if(!Lookup(row)) complete=false;
    return complete;
}
}
#endif
