#include "../third_party/mkxp-z-android-reworked/app/jni/mkxp-z/src/filesystem/yuri-save-resource.h"
#include <cassert>
#include <iostream>
int main(){
  for(auto p: {"Save/2.cdat","save/Slot/1.CDAT","SAVEDATA/preview.bmp","save_data/slot/2.png","Save01.rvdata","AutoSave.rxdata","QuickSave_7.dat"})
    assert(isDynamicSaveResource(p));
  for(auto p: {"Graphics/Pictures/2.png","Audio/BGM/foo.ogg","Data/Map001.rvdata","Save/../Data/secret.cdat","Save/.hidden/x.png","Save//x.png","Save/x.exe","/Save/2.cdat","C:/Save/2.cdat","Save/2","Saved_not_a_slot.cdat","saveplus/1.cdat"})
    assert(!isDynamicSaveResource(p));
  std::cout<<"PASS explicit dynamic save resources only; static game resources stay cached\n";
}
