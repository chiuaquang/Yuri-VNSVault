#include "../tools/godot/yuri_portable_pc.h"
#include <cassert>
#include <iostream>
int main() {
 constexpr auto path = "res://.godot/imported/black.png-fixture.pc.res";
 constexpr auto type = "PortableCompressedTexture2D";
 assert(yuri_portable_pc_eligible(false,false,true,type,path));
 assert(yuri_portable_pc_target(true,type));
 std::cout<<"PASS PC-only valid portable texture eligible\n";
 assert(!yuri_portable_pc_eligible(true,false,true,type,path));
 assert(!yuri_portable_pc_eligible(false,true,true,type,path));
 std::cout<<"PASS native/mobile/default and decompression preference\n";
 assert(!yuri_portable_pc_eligible(false,false,false,type,path));
 assert(!yuri_portable_pc_eligible(false,false,true,"Texture2D",path));
 assert(!yuri_portable_pc_target(false,type));
 assert(!yuri_portable_pc_target(true,"PackedScene"));
 std::cout<<"PASS invalid import, missing target, wrong declared/header type rejected\n";
 for(auto p:{"res://.godot/imported/../evil.pc.res","res://.godot/imported/sub/evil.pc.res","user://black.pc.res","/data/black.pc.res","res://.godot/imported/black.png","res://.godot/imported/.res","res://.godot/imported/black.pc.res\n"}) {
  assert(!yuri_portable_pc_eligible(false,false,true,type,p));
 }
 std::cout<<"PASS reject traversal, arbitrary path and non-binary resources\n";
}
