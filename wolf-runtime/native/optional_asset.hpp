#pragma once
#include <filesystem>
#include <cstdint>
#include <map>
#include <string>
#include <system_error>

namespace wolf {
// Only genuine absence is recoverable for optional pictures; a permission,
// traversal, corrupt image or decoder error still receives a fatal diagnostic.
inline bool optional_asset_missing(const std::filesystem::filesystem_error& error) {
    return error.code()==std::errc::no_such_file_or_directory ||
           error.code()==std::errc::not_a_directory;
}
class OptionalAssetRetry {
    std::map<std::string,int> failed;
    static constexpr size_t capacity=128;
public:
    bool waiting(const std::string& name,int frame) const {
        auto it=failed.find(name);
        return it!=failed.end() && frame>=it->second && int64_t(frame)-it->second<120;
    }
    void miss(const std::string& name,int frame) {
        if(failed.size()>=capacity && !failed.contains(name)) failed.erase(failed.begin());
        failed[name]=frame;
    }
    void found(const std::string& name) { failed.erase(name); }
    void clear() { failed.clear(); }
    size_t size() const { return failed.size(); }
};
}
