# Standalone synthetic fixtures only. No game source or assets.
require "tmpdir"
require "fileutils"
class MiniFFI
  def initialize(*args); @args = args; end
  def call(*args)
    return :native_mock unless @args[1].start_with?("yuri_wf_")
    data, nb, nk, iv, key, len = args
    data.setbyte(0, 42)
    iv.setbyte(0, 99)
    key.setbyte(0, 99)
    1
  end
end
Win32API = MiniFFI
module Graphics
  def self.width; 544; end
  def self.height; 416; end
  def self.update; :updated; end
end
module Input
  def self.pressex?(key); key == 13; end
  def self.mouse_x; 10; end
  def self.mouse_y; 20; end
end
def check(label, condition)
  raise "FAIL #{label}" unless condition
  puts "PASS #{label}"
end
root=File.expand_path("../mkxp-runtime/src/main/assets/patches", __dir__)
Dir.mktmpdir("yuri-rgss-fixture") do |dir|
  FileUtils.cp(File.join(root,"rgss_boot.rb"),dir)
  FileUtils.cp(File.join(root,"win32api.rb"),dir)
  native = File.join(dir,"libyuri_wfcrypt.so")
  File.binwrite(native,"mock library fixture")
  File.binwrite(File.join(dir,"rgss_wfcrypt.path"),native)
  Dir.chdir(dir) do
    File.binwrite("Game.ini","[Game]\nTitle=Test Game\nValue=42\n")
    original=File.binread("Game.ini")
    load File.join(dir,"rgss_boot.rb")
    load File.join(dir,"win32api.rb")
    check("Native MiniFFI remains untouched", MiniFFI.new("native.so","f").call==:native_mock)
    check("Win32API no longer native MiniFFI", Win32API != MiniFFI)
    buf="\0"*16
    check("Window rectangle writes usable dimensions", Win32API.new("USER32.DLL","GetWindowRect","lp","l").Call(1,buf)==1 && buf.unpack("l<4")==[0,0,544,416])
    check("Client rectangle supports short buffer safely",Win32API.new("User32","GetClientRect").call(1,"\0"*4)==0)
    check("SystemParametersInfo work area",Win32API.new("user32","SystemParametersInfoA").call(0x30,0,buf,0)==1 && buf.unpack("l<4")==[0,0,544,416])
    ini="\0"*32
    n=Win32API.new("KERNEL32.dll","GetPrivateProfileStringA").call("Game","Title","?",ini,32,"./Game.ini")
    check("INI string null terminator",n==9 && ini.start_with?("Test Game\0"))
    check("INI integer",Win32API.new("kernel32","GetPrivateProfileIntA").call("Game","Value",0,"Game.ini")==42)
    # A nonexistent or disallowed INI path falls back without reading outside.
    check("INI traversal does not expose other files",Win32API.new("kernel32","GetPrivateProfileInt").call("Game","Value",7,"../outside.ini")==7)
    check("INI settings unchanged", File.binread("Game.ini")==original)
    data="abcde".b
    Win32API.new("KERNEL32","RtlZeroMemory").call(data,3)
    check("Bounded zero memory",data=="\0\0\0de")
    check("Lowercase unimplemented API stable",Win32API.new("System/WFExit.dll","hookExit").call(1)==0)
    check("Pressed key emulates Win32 high bit",Win32API.new("user32","GetAsyncKeyState").call(13)==0x8000)
    check("Window size setter no desktop reset",Win32API.new("user32","SetWindowPos").call(1,0,0,0,544,416,0)==1)
    mode="\0"*16
    check("MCI video status terminal",Win32API.new("winmm","mciSendStringA").call("status intro mode",mode,16,0)==0 && mode.start_with?("stopped\0"))
    plain = "a".b*32
    iv = "i".b*32
    key = "k".b*32
    wf = Win32API.new("System/wfcrypt.DLL","decrypt","piippl","i")
    check("WF adapter returns real native status",wf.call(plain,8,8,iv,key,32)==1 && plain.getbyte(0)==42)
    check("WF native call cannot mutate caller key/IV",iv.getbyte(0)==105 && key.getbyte(0)==107)
    check("WF adapter rejects invalid length before native",wf.call(plain,8,8,iv,key,33)==0)

    # The real game can handle a Ruby failure and call Windows MessageBox
    # before exit. Confirm original exception survives and OK dialog is shown.
    module Kernel
      def self.msgbox(text);($test_dialogs ||= []) << text;nil;end
    end
    File.write(File.join(dir,"rgss_error_game"),"example-game")
    module MessageBox
      def self.fatalerror(error);$fatal_original_calls=($fatal_original_calls||0)+1;:handled;end
    end
    begin
      raise ArgumentError,"synthetic battle error"
    rescue ArgumentError=>error
      check("Original fatal handler called exactly once",MessageBox.fatalerror(error)==:handled&&$fatal_original_calls==1)
    end
    errorfile=File.join(dir,"rgss-errors","example-game.txt")
    check("Fatal exception recorded before handler",File.read(errorfile).include?("ArgumentError")&&File.read(errorfile).include?("synthetic battle error"))
    msg=Win32API.new("user32","MessageBoxA","pppi","i")
    body="テストエラー".encode("Windows-31J").b+"\0"
    check("Fatal Windows OK dialog displayed with decoded message",msg.call(0,body,"Test\0",0x042010)==1&&$test_dialogs.last.include?("テストエラー"))
    check("Fatal dialog text retained with stack report",File.read(errorfile).include?("Windows MessageBox")&&File.read(errorfile).include?("synthetic battle error"))
    before=$test_dialogs.length
    check("Multi-button dialog not misrepresented",msg.call(0,"Choose","Test",4)==7&&$test_dialogs.length==before)
    check("No repeat spam for fallback",File.read(File.join(dir,"rgss-boot.log")).scan(/WFExit/i).length==1)
    eval("1 + 1",binding,"001:Main")
    class << Graphics
      alias_method :game_update_original, :update
      def update
        game_update_original
      end
    end
    check("RGSS plugin alias does not recurse",Graphics.update==:updated)
    trace=File.read(File.join(dir,"rgss-boot.log"))
    check("Ruby trace reaches script without modifying Graphics",trace.include?("Ruby preload reached") && trace.include?("Compiling script 001"))
  end
end
