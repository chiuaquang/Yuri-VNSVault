#include <cassert>
#include <iostream>
#include "util/encoding.h"
const char* simulatedCharset="NO-SUCH-CHARSET-TEST";
bool simulatedAllocFailure=false;
int simulatedHandleFailure=0;
unsigned detectorCalls=0;

int main(){
  const std::string ascii="Game Title";
  const std::string utf8=u8"Träumerei – Tiếng Việt 日本語";
  const std::string ansi="Tr\xe4" "umerei Chapter 1";
  const std::string expected=u8"Träumerei Chapter 1";
  assert(Encoding::convertString(ascii)==ascii);
  assert(Encoding::convertString(utf8)==utf8);
  assert(Encoding::convertString("")=="");
  assert(detectorCalls==0);
  try { Encoding::convertString(ansi); assert(false); }
  catch(const Exception& error){assert(error.type==Exception::MKXPError); }
  assert(Encoding::convertGameTitle(ansi)==expected);
  simulatedCharset="WINDOWS-1252";
  assert(Encoding::convertString(ansi)==expected);
  simulatedCharset=nullptr;
  assert(Encoding::convertGameTitle(ansi)==expected);
  simulatedAllocFailure=true;
  assert(Encoding::convertGameTitle(ansi)==expected);
  simulatedAllocFailure=false;simulatedHandleFailure=1;
  assert(Encoding::convertGameTitle(ansi)==expected);
  assert(!Encoding::validUtf8("\xc0\x80"));
  assert(!Encoding::validUtf8("\xed\xa0\x80"));
  assert(!Encoding::validUtf8("\xf4\x90\x80\x80"));
  assert(!Encoding::validUtf8("\xe2\x82"));
  assert(Encoding::validUtf8(u8"😀"));
  std::cout<<"PASS valid UTF-8 bypass, unsupported iconv handle, Windows-1252 title fallback, detector failure, malformed UTF-8\n";
}
