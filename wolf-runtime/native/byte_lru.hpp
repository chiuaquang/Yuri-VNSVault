#pragma once
#include <cstddef>
#include <list>
#include <map>
#include <stdexcept>
#include <utility>

namespace wolf {
template<class K, class V>
class ByteLru {
    struct Entry { V value; std::size_t bytes; typename std::list<K>::iterator position; };
    std::map<K,Entry> values;
    std::list<K> recent;
    std::size_t bytes = 0, limit, max_entries;
public:
    ByteLru(std::size_t limit_bytes, std::size_t count) : limit(limit_bytes), max_entries(count) {}
    template<class Factory, class Measure>
    const V& get(const K& key, Factory create, Measure measure) {
        if (auto it=values.find(key); it!=values.end()) {
            recent.splice(recent.begin(),recent,it->second.position);
            return it->second.value;
        }
        auto value=create();
        const auto cost=measure(value);
        if (cost>limit || !max_entries) throw std::runtime_error("Ảnh vượt giới hạn bộ nhớ WOLF");
        while (!recent.empty() && (bytes>limit-cost || values.size()>=max_entries)) {
            const auto it=values.find(recent.back());
            bytes-=it->second.bytes;
            values.erase(it);
            recent.pop_back();
        }
        recent.push_front(key);
        try {
            const auto it=values.emplace(key,Entry{std::move(value),cost,recent.begin()}).first;
            bytes+=cost;
            return it->second.value;
        } catch (...) { recent.pop_front(); throw; }
    }
    std::size_t size() const { return values.size(); }
    std::size_t used() const { return bytes; }
};
}
