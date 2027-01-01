#include "yuri_save_trace.h"
#include <cassert>
#include <iostream>
int main(){using namespace YuriSaveTrace;
 assert(line("WRITE","user://Saves/Saves1","/private/user/Saves/Saves1","/private/user","/private/packs",true)=="WRITE USER_URI USERDATA SAVE 1");
 assert(line("OPEN","user://hidden","/private/user/.secret/a","/private/user","/private/packs",true)=="OPEN USER_URI USERDATA HIDDEN 1");
 assert(line("WRITE","res://QuickSaves/slot","/private/packs/QuickSaves/slot","/private/user","/private/packs",true)=="WRITE RES_URI PACK SAVE 1");
 assert(line("WRITE","/else/credential.txt","/else/credential.txt","/private/user","/private/packs",true)=="WRITE ABSOLUTE OTHER SENSITIVE 1");
 assert(line("OPEN","user://anything","","/private/user","/private/packs",false)=="OPEN USER_URI UNRESOLVED OTHER 0");
 assert(root("/private/user-other/save","/private/user","/private/packs")=="OTHER");
 assert(root("/private/user/../pack/save","/private/user","/private/packs")=="OTHER");
 assert(line("WRITE","user://config/save.dat","/private/user/config/save.dat","/private/user","/private/packs",true)=="WRITE USER_URI USERDATA CACHE 1");
 assert(line("WRITE","user://Saves1","/private/user/Saves1","/private/user","/private/packs",true).find("private")==std::string::npos);
 assert(line("WRITE","user://.saves/Saves1","/private/user/.saves/Saves1","/private/user","/private/packs",true)=="WRITE USER_URI USERDATA SAVE 1");
 assert(line("WRITE","/private/app_userdata/test/Saves1","/private/app_userdata/test/Saves1","/private/user","/private/packs",true,"/private")=="WRITE ABSOLUTE PRIVATE_OTHER SAVE 1");
 assert(line("OPEN","C:/Game/save.dat","/storage/emulated/0/save.dat","/private/user","/private/packs",false,"/private")=="OPEN WINDOWS_PATH SHARED_OTHER SAVE 0");
 std::cout<<"Godot native save path trace: 12 checks passed\n";
}
