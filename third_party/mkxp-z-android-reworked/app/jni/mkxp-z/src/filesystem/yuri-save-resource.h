#pragma once
#include <algorithm>
#include <cctype>
#include <initializer_list>
#include <string>

// Save thumbnails and other explicit dynamically-created save resources
// can be added after createPathCache(). Prefer an exact current virtual file
// for this narrow namespace, keeping the static cache for graphics/audio/RTP.
// Never rescan all game assets or change the current mount order.
inline bool isDynamicSaveResource(const std::string &path) {
  if (path.empty() || path.size() > 511 || path[0] == '/' ||
      path.find(':') != std::string::npos)
    return false;
  std::string lower(path);
  std::transform(lower.begin(), lower.end(), lower.begin(),
                 [](unsigned char c) { return std::tolower(c); });
  size_t slash = lower.find('/');
  if (slash == std::string::npos) {
    size_t dot=lower.rfind('.');
    if(dot==std::string::npos)return false;
    std::string ext=lower.substr(dot+1);
    if(ext!="rxdata"&&ext!="rvdata"&&ext!="rvdata2"&&ext!="cdat"&&ext!="dat"&&ext!="sav")return false;
    std::string stem=lower.substr(0,dot);
    for(const char* prefix: {"save","autosave","quicksave"}) {
      size_t n=std::char_traits<char>::length(prefix);
      if(stem.compare(0,n,prefix)!=0)continue;
      if(n<stem.size()&&(stem[n]==' '||stem[n]=='_'||stem[n]=='-'))++n;
      if(stem.find_first_not_of("0123456789",n)==std::string::npos)return true;
    }
    return false;
  }
  const std::string folder = lower.substr(0, slash);
  if (folder != "save" && folder != "saves" &&
      folder != "savedata" && folder != "save_data")
    return false;
  // No extension probing here, no traversal, and no arbitrary resources.
  size_t offset = 0;
  do {
    size_t end = lower.find('/', offset);
    std::string segment = lower.substr(offset, end == std::string::npos ?
                                      std::string::npos : end - offset);
    if (segment.empty() || segment[0] == '.') return false;
    if (end == std::string::npos) break;
    offset = end + 1;
  } while (true);
  size_t dot = lower.rfind('.');
  if (dot == std::string::npos || dot < lower.rfind('/')) return false;
  const std::string ext = lower.substr(dot + 1);
  return ext == "cdat" || ext == "dat" || ext == "sav" ||
         ext == "rxdata" || ext == "rvdata" || ext == "rvdata2" ||
         ext == "png" || ext == "bmp" || ext == "jpg" ||
         ext == "jpeg" || ext == "gif" || ext == "webp";
}
