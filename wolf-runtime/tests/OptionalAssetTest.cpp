#include "../native/optional_asset.hpp"
#include "wolf.hpp"
#include <cassert>
#include <iostream>
#include <chrono>
#include <fstream>

int main() {
    namespace fs=std::filesystem;
    using namespace wolf;
    const auto directory=fs::temp_directory_path()/("wolf-optional-test-"+std::to_string(std::chrono::steady_clock::now().time_since_epoch().count()));
    fs::create_directories(directory/"Picture");
    struct Cleanup{fs::path p;~Cleanup(){std::error_code ec;fs::remove_all(p,ec);}}cleanup{directory};
    bool missing=false;
    try{(void)picture_asset(directory,"Picture/missing.png");}
    catch(const fs::filesystem_error& e){missing=optional_asset_missing(e);}
    assert(missing);
    std::cout<<"PASS missing optional image uses safe missing-file classification\n";
    assert(!optional_asset_missing(fs::filesystem_error("denied",directory,std::make_error_code(std::errc::permission_denied))));
    bool rejected=false;
    try{(void)picture_asset(directory,"../secret.png");}
    catch(const std::runtime_error&){rejected=true;}
    assert(rejected);
    std::cout<<"PASS permissions and traversal not treated as optional missing file\n";
    OptionalAssetRetry retry;retry.miss("missing",10);
    assert(retry.waiting("missing",10)&&retry.waiting("missing",129)&&!retry.waiting("missing",130)&&!retry.waiting("missing",9));
    std::ofstream(directory/"Picture"/"missing.png")<<"fixture";
    assert(fs::exists(picture_asset(directory,"Picture/missing.png")));
    retry.found("missing");assert(!retry.waiting("missing",20));
    for(int i=0;i<300;++i)retry.miss(std::to_string(i),100);
    assert(retry.size()==128);retry.clear();assert(retry.size()==0);
    std::cout<<"PASS negative image cache retries, restores and stays bounded\n";
}
