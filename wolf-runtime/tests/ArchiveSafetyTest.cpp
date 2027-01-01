// Standalone, synthetic fixtures. No third-party game archives or runtime binaries.
// Build: g++ -std=c++20 -O2 wolf-runtime/tests/ArchiveSafetyTest.cpp -o /tmp/wolf-archive-safety && /tmp/wolf-archive-safety
#include "../wolf-core/native/archive.cpp"
#include <chrono>
#include <iostream>

namespace wolf {
// The archive module uses this path formatter, defined in the full core.
// Synthetic ASCII fixtures need no platform-specific transcoding.
std::string utf8(const fs::path& p){return p.string();}
void check(bool ok,const char* message){if(!ok)throw std::runtime_error(message);std::cout<<"PASS "<<message<<'\n';}
template<class F>void rejects(F&& f,const char* msg){try{f();}catch(const std::exception&){check(true,msg);return;}check(false,msg);}
void put32(Bytes& b,size_t at,uint32_t v){for(int i=0;i<4;++i)b.at(at+i)=uint8_t(v>>(8*i));}
const auto synthetic_key=create_key(std::array<uint8_t,12>{0x0f,0x53,0xe1,0x3e,0x04,0x37,0x12,0x17,0x60,0x0f,0x53,0xe1});
Bytes legacy_tables(std::string_view a,std::string_view b){
    Bytes table(128); // two 12-byte names, two 44-byte files, root directory
    for(size_t i=0;i<2;++i){const auto name=i?b:a;const size_t n=i*12;
        table[n]=1;for(size_t j=0;j<name.size();++j)table[n+8+j]=uint8_t(name[j]);
        const size_t r=24+i*44;put32(table,r,uint32_t(n));put32(table,r+32,uint32_t(i*3));put32(table,r+36,3);put32(table,r+40,invalid_u32);
    }
    put32(table,112+8,2);return table;
}
Bytes legacy_header(){Bytes h(28);h[0]='D';h[1]='X';h[2]=5;put32(h,4,128);put32(h,8,28);put32(h,12,34);put32(h,16,24);put32(h,20,112);put32(h,24,932);return h;}
void fixture(const fs::path& path,std::string_view a,std::string_view b){
    auto header=xor_bytes(legacy_header(),synthetic_key,0);auto table=xor_bytes(legacy_tables(a,b),synthetic_key,0);
    const auto one=xor_bytes(Bytes{'a','b','c'},synthetic_key,3);const auto two=xor_bytes(Bytes{'x','y','z'},synthetic_key,3);
    std::ofstream out(path,std::ios::binary);for(const auto* bytes:std::array<const Bytes*,4>{&header,&one,&two,&table})out.write(reinterpret_cast<const char*>(bytes->data()),std::streamsize(bytes->size()));if(!out)throw std::runtime_error("synthetic fixture write failed");
}
std::string file_text(const fs::path& p){std::ifstream in(p,std::ios::binary);return {std::istreambuf_iterator<char>(in),{}};}
int test(){
    auto root=fs::temp_directory_path()/("wolf-archive-safety-"+std::to_string(std::chrono::steady_clock::now().time_since_epoch().count()));
    fs::create_directory(root);struct Cleanup {fs::path p;~Cleanup(){std::error_code ec;fs::remove_all(p,ec);}} cleanup{root};
    const auto file=root/"test.wolf";
    fixture(file,"a","b");auto archive=WolfArchive::open(file);check(archive.entries().size()==2,"legacy synthetic two files parsed");
    check(archive.read("b")==Bytes{'x','y','z'},"named read unchanged");archive.extract_to(root/"out");
    check(file_text(root/"out/a")=="abc"&&file_text(root/"out/b")=="xyz","indexed extraction yields exact bytes");
    fixture(file,"a","A");auto duplicate=WolfArchive::open(file);rejects([&]{duplicate.extract_to(root/"dup");},"case-colliding archive paths rejected");check(!fs::exists(root/"dup"),"collision rejected before creating output");
    fixture(file,"..","b");rejects([&]{(void)WolfArchive::open(file);},"parent component rejected");
    fixture(file,"a/b","Z");rejects([&]{(void)WolfArchive::open(file);},"path separator in archive component rejected");
    fixture(file,"a\\b","Z");rejects([&]{(void)WolfArchive::open(file);},"backslash in archive component rejected");
    auto h=legacy_header();put32(h,12,0xfffffff0);auto forged=xor_bytes(h,synthetic_key,0);rejects([&]{(void)detect_header(forged,162);},"overflowing legacy table address rejected");
    Header header{5,128,28,34,24,112,932};auto tables=legacy_tables("a","b");std::unordered_set<uint32_t> seen;std::vector<WolfArchiveEntry> entries;std::vector<size_t> indices;std::vector<std::optional<WolfArchive::FilePayload>> payloads;uint64_t total=0;
    rejects([&]{walk_directory(tables,header,0,{},seen,entries,indices,payloads,65,total);},"recursive directory depth bounded");
    rejects([&]{walk_directory(tables,header,0xffffff90,{},seen,entries,indices,payloads,0,total);},"overflowing directory address rejected");
    fixture(file,"a","b");archive=WolfArchive::open(file);fs::create_directory(root/"symlink-out");fs::create_directory(root/"outside");std::ofstream(root/"outside/a")<<"original";
    fs::create_symlink(root/"outside/a",root/"symlink-out/a");rejects([&]{archive.extract_to(root/"symlink-out");},"existing output symlink rejected");check(file_text(root/"outside/a")=="original"&&!fs::exists(root/"symlink-out/b"),"outside target unchanged, preflight writes nothing");
    return 0;
}
}
int main(){try{return wolf::test();}catch(const std::exception&e){std::cerr<<e.what()<<'\n';return 1;}}
