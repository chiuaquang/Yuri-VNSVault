// Test actual public core parser entry points with sparse/valid synthetic data.
// Link against a host build of wolf_core + wolf_lz4 (no external game needed).
#include "../wolf-core/native/wolf.hpp"
#include <chrono>
#include <fstream>
#include <iostream>
namespace {
void check(bool ok,const char* what){if(!ok)throw std::runtime_error(what);std::cout<<"PASS "<<what<<'\n';}
template<class F>void rejects(F&& f,std::string_view reason,const char* what){try{f();}catch(const std::exception&e){check(std::string(e.what()).find(reason)!=std::string::npos,what);return;}check(false,what);}
void word(std::vector<uint8_t>& out,uint32_t v){for(int i=0;i<4;++i)out.push_back(uint8_t(v>>(8*i)));}
void be16(std::vector<uint8_t>& b,size_t pos,uint16_t n){b.at(pos)=uint8_t(n>>8);b.at(pos+1)=uint8_t(n);}
void be32(std::vector<uint8_t>& b,size_t pos,uint32_t n){for(int i=0;i<4;++i)b.at(pos+i)=uint8_t(n>>(24-8*i));}
std::vector<uint8_t> tiny_font_name(){std::vector<uint8_t> b(54);be32(b,0,0x00010000);be16(b,4,1);b[12]='n';b[13]='a';b[14]='m';b[15]='e';be32(b,20,28);be32(b,24,26);be16(b,30,1);be16(b,32,18);be16(b,34,3);be16(b,36,1);be16(b,38,0x409);be16(b,40,1);be16(b,42,8);for(size_t i=0;i<4;++i)b[47+i*2]=uint8_t("Test"[i]);return b;}
void write(const wolf::fs::path& p,const std::vector<uint8_t>& b){std::ofstream out(p,std::ios::binary);out.write(reinterpret_cast<const char*>(b.data()),std::streamsize(b.size()));if(!out)throw std::runtime_error("Fixture write failed");}
}
int main(){using namespace wolf;try{
 auto root=fs::temp_directory_path()/("wolf-loose-safety-"+std::to_string(std::chrono::steady_clock::now().time_since_epoch().count()));fs::create_directory(root);struct Cleanup{fs::path p;~Cleanup(){std::error_code ec;fs::remove_all(p,ec);}}cleanup{root};
 const auto map=root/"map.mps",db=root/"huge.dat";
 std::vector<uint8_t> valid{0,0,0,0,0,0,0,0,0,0,'W','O','L','F','M',0,0x55,0,0,0,0x64,0,0,0,0x69};
 word(valid,1);valid.push_back(0);word(valid,0);word(valid,1);word(valid,1);word(valid,0);word(valid,0);word(valid,0);word(valid,0);valid.push_back(0x66);write(map,valid);
 auto parsed=read_map(map);check(parsed.width==1&&parsed.height==1&&parsed.layers==3&&parsed.tiles.size()==3,"valid legacy loose map still parses");
 fs::resize_file(map,64ull*1024*1024+1024);rejects([&]{(void)read_map(map);},"Map file exceeds","oversized map rejected before allocation");
 write(db,{1});fs::resize_file(db,64ull*1024*1024+1);rejects([&]{(void)system_tables(db);},"Invalid database size","oversized loose database rejected before allocation");
 const auto fontRoot=root/"fonts",outside=root/"outside";fs::create_directory(fontRoot);fs::create_directory(outside);const auto regular=fontRoot/"font.ttf";write(regular,tiny_font_name());std::array<std::string,4> names{"Test","","",""};check(resolve_font_faces({fontRoot},names)[0]==regular,"synthetic font name parsed");
 fs::resize_file(regular,64ull*1024*1024+1);check(resolve_font_faces({fontRoot},names)[0].empty(),"oversized font rejected before parser");fs::remove(regular);const auto external=outside/"font.ttf";write(external,tiny_font_name());fs::create_symlink(external,fontRoot/"linked.ttf");check(resolve_font_faces({fontRoot},names)[0].empty(),"font symlink outside game root never resolved");
 return 0;}catch(const std::exception&e){std::cerr<<e.what()<<'\n';return 1;}}
