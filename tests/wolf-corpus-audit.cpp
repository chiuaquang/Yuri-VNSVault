// Optional read-only audit against a user's lawfully provided local Data folder.
// No game resources or text are embedded, logged, or copied into source.
#include "map_scene.hpp"
#include <algorithm>
#include <iconv.h>
#include <iostream>
#include <map>
#include <set>
#include <stdexcept>
using namespace wolf;

static std::string convert(std::span<const uint8_t> bytes,const char* from,const char* to="UTF-8"){
    iconv_t cv=iconv_open(to,from);
    if(cv==(iconv_t)-1)return {};
    std::string out(bytes.size()*4+8,'\0');char* dst=out.data();size_t room=out.size();
    char* src=reinterpret_cast<char*>(const_cast<uint8_t*>(bytes.data()));size_t n=bytes.size();
    auto rc=iconv(cv,&src,&n,&dst,&room);iconv_close(cv);
    if(rc==size_t(-1))return {};
    out.resize(out.size()-room);return out;
}
static void host_codec(){
    // Headless Linux audit, not Android's exact filename or text decoder.
    set_text_decoder([](std::span<const uint8_t> bytes){
        for(const char* charset:{"UTF-8","CP932","GBK"}) {
            auto text=convert(bytes,charset);if(!text.empty()||bytes.empty())return text;
        }return std::string("\xef\xbf\xbd");
    });
    set_filename_transcoder([](std::string_view text){
        std::vector<std::string> result;
        for(auto [first,second]:{std::pair{"CP932","GBK"},std::pair{"GBK","CP932"}}) {
            auto bytes=convert({reinterpret_cast<const uint8_t*>(text.data()),text.size()},"UTF-8",first);
            if(!bytes.empty()){
                auto name=convert({reinterpret_cast<const uint8_t*>(bytes.data()),bytes.size()},second);
                if(!name.empty())result.push_back(std::move(name));
            }
        }return result;
    });
}
class AuditScene final:public MapScene {
    std::map<std::string,Point> sizes;
    Point dimensions(const std::string& file) override {
        if(auto it=sizes.find(file);it!=sizes.end())return it->second;
        auto [w,h]=image_dimensions(picture_asset(world.data,file));
        if(!valid_texture_size(w,h))throw std::runtime_error("Invalid texture dimensions");
        return sizes.emplace(file,Point{w,h}).first->second;
    }
    void blit(const std::string& file,int u,int v,int,int,int w,int h,uint8_t,float) override {
        const auto size=dimensions(file);
        if(u<0||v<0||w<0||h<0||int64_t(u)+w>size.x||int64_t(v)+h>size.y)
            throw std::runtime_error("Sprite bounds");
        ++blits;
    }
public:
    using MapScene::MapScene;
    size_t blits=0;
    void sample(uint64_t now){update(now);draw_map(world.config.width,world.config.height,now);}
};
int main(int argc,char** argv) try {
    if(argc!=2){std::cerr<<"Usage: wolf-corpus-audit <local Data folder>\n";return 2;}
    host_codec();const fs::path data=argv[1];GameData db(data);
    std::map<uint32_t,size_t> opcodes;
    std::map<int,size_t> ranges;
    std::set<uint32_t> dispatch={0,99,101,102,103,105,106,107,111,112,121,122,123,124,125,126,130,140,
        150,151,160,161,162,170,171,172,173,174,175,176,177,178,179,180,201,202,210,211,212,213,
        220,221,222,230,231,240,241,242,250,251,260,270,280,281,290,300,401,402,420,421,498,499};
    size_t instructions=0,call_bounds=0,unknown=0,events=0,pages=0,maps=0,loaded=0,total_blits=0;
    auto scan=[&](const std::vector<Command>& commands){
        for(const auto& c:commands){
            ++instructions;++opcodes[c.opcode];
            if(!dispatch.contains(c.opcode))++unknown;
            if(c.opcode==121&&c.args.size()==5)++ranges[c.args[3]];
            if((c.opcode==210||c.opcode==300)&&c.args.size()>=2){
                const int raw=c.args[0];
                // A literal common target/name can be checked structurally;
                // dynamic target addresses may instead resolve to a map page.
                if(c.opcode==300||(raw>=500000&&raw<1000000)){
                    const auto h=uint32_t(c.args[1]);
                    const size_t n=h&15,s=(h>>4)&15;
                    if(n>5||s>5||c.args.size()!=2+n+s+((h>>24)&1)||(((h>>12)&31)>>s))++call_bounds;
                }
            }
        }
    };
    for(const auto& c:db.common)scan(c.program);
    const auto table=map_paths(asset(data,"BasicData/SysDatabase.dat",".dat"));
    for(size_t i=0;i<table.size();++i){
        if(table[i].empty())continue;
        ++maps;
        try{
            auto destination=transfer(data,{-1,0,0,int(i)});
            for(auto& event:destination.map.events){++events;pages+=event.pages.size();for(auto& p:event.pages)scan(p.commands);}
            destination.x=destination.map.width/2;destination.y=destination.map.height/2;
            AuditScene scene(data,std::move(destination));
            for(int f=0;f<120;++f)scene.sample(uint64_t(f)*1000/60);
            ++loaded;total_blits+=scene.blits;
            std::cout<<"map "<<i<<": blits="<<scene.blits<<" missing_base_tiles="<<scene.missing_base_tiles().size()<<"\n";
        }catch(const std::exception&){std::cout<<"map "<<i<<": failed structural check\n";}
    }
    std::cout<<"common="<<db.common.size()<<" maps="<<loaded<<"/"<<maps<<" events="<<events<<" pages="<<pages
      <<" instructions="<<instructions<<" opcodes="<<opcodes.size()<<" unknown="<<unknown<<" call_bounds="<<call_bounds
      <<" numeric_range_forms="<<ranges.size()<<" blits="<<total_blits<<'\n';
    for(auto [id,count]:opcodes)std::cout<<"opcode "<<id<<": "<<count<<'\n';
    std::cout<<"Structural audit only; command branch execution, Android visuals, audio and complete gameplay require separate tests.\n";
    return loaded==maps&&!unknown&&!call_bounds?0:1;
} catch(const std::exception&) {std::cerr<<"WOLF corpus audit failed\n";return 2;}
