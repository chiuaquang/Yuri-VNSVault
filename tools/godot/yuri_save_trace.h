#ifndef YURI_GODOT_SAVE_TRACE_H
#define YURI_GODOT_SAVE_TRACE_H
#include <cstdio>
#include <cstdlib>
#include <map>
#include <mutex>
#include <string>
#include <algorithm>
#include <cctype>
// All emitted fields are fixed enums. No names, absolute paths, data, or URLs.
// Per-category sample cap prevents shader/log writes from hiding other classes.
namespace YuriSaveTrace {
inline std::string env(const char *key){const char *v=std::getenv(key);return v?std::string(v):std::string();}
inline bool starts(const std::string &s,const std::string &p){return s.size()>=p.size()&&s.compare(0,p.size(),p)==0;}
inline bool below(const std::string &path,std::string root){while(root.size()>1&&root.back()=='/')root.pop_back();return !root.empty()&&starts(path,root+"/")&&path.find("/../")==std::string::npos&&!starts(path,"../");}
inline const char *request(const std::string &p){if(starts(p,"user://"))return "USER_URI";if(starts(p,"res://"))return "RES_URI";if(p.find("://")!=std::string::npos)return "OTHER_URI";if(!p.empty()&&p[0]=='/')return "ABSOLUTE";if(p.size()>2&&std::isalpha(static_cast<unsigned char>(p[0]))&&p[1]==':')return "WINDOWS_PATH";return "RELATIVE";}
inline std::string root(const std::string &p,const std::string &user,const std::string &pack,const std::string &private_root=""){if(p.empty())return "UNRESOLVED";if(below(p,user))return "USERDATA";if(below(p,pack))return "PACK";if(below(p,private_root))return "PRIVATE_OTHER";if(starts(p,"/storage/")||starts(p,"/sdcard/"))return "SHARED_OTHER";return "OTHER";}
inline std::string group(std::string p){
 std::transform(p.begin(),p.end(),p.begin(),[](unsigned char c){return static_cast<char>(std::tolower(c));});bool save=false;size_t i=0;
 while(i<p.size()){size_t end=p.find('/',i);std::string n=p.substr(i,end==std::string::npos?p.size()-i:end-i);if(!n.empty()){
  if(n[0]=='.'){if(n==".saves"||n==".save"||n==".quicksaves"||n==".autosaves"||n==".savegames"||n==".savedata")save=true;else return "HIDDEN";}
  for(const char *word:{"credential","password","oauth","token","secret","cookie","session","account","login","private_key","api_key","access_key"})if(n.find(word)!=std::string::npos)return "SENSITIVE";
  for(const char *word:{"cache","shader_cache","logs","log","downloads","download","tmp","temp","config","settings","preferences"})if(n==word||starts(n,std::string(word)+".")||starts(n,std::string(word)+"_"))return "CACHE";
  for(const char *word:{"save","slot","quicksave","autosave","checkpoint","progress","persistent","gamestate","game_state"})if(starts(n,word))save=true;
  if((n.size()>=4&&n.substr(n.size()-4)==".sav")||(n.size()>=5&&n.substr(n.size()-5)==".save"))save=true;
 }if(end==std::string::npos)break;i=end+1;}
 return save?"SAVE":"OTHER";
}
inline std::string line(const char *event,const std::string &requested,const std::string &resolved,const std::string &user,const std::string &pack,bool ok,const std::string &private_root=""){
 std::string r=root(resolved,user,pack,private_root),relative=resolved;if(r=="USERDATA")relative=resolved.substr(user.size());else if(r=="PACK")relative=resolved.substr(pack.size());else if(r=="PRIVATE_OTHER")relative=resolved.substr(private_root.size());else if(resolved.empty())relative=requested;else relative=resolved.substr(resolved.find_last_of('/')+1);
 return std::string(event)+" "+request(requested)+" "+r+" "+group(relative)+" "+(ok?"1":"0");
}
inline void record(const char *event,const char *requested,const char *resolved,bool ok){
 const static std::string path=env("YURI_GODOT_SAVE_TRACE"),user=env("YURI_GODOT_USER_DIR"),pack=env("YURI_GODOT_PACK_DIR"),private_root=env("YURI_GODOT_PRIVATE_FILES");if(path.empty())return;
 std::string v=line(event,requested?requested:"",resolved?resolved:"",user,pack,ok,private_root);
 static std::mutex mutex;static std::map<std::string,unsigned> samples;std::lock_guard<std::mutex> lock(mutex);if(samples[v]>=8)return;++samples[v];
 FILE *f=std::fopen(path.c_str(),"a");if(!f)return;std::fputs(v.c_str(),f);std::fputc('\n',f);std::fclose(f);
}
}
#endif
