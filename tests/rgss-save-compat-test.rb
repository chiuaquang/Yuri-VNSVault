# encoding: utf-8
require 'tmpdir'
require 'fileutils'
# Model mkxp-z's native load_data path: native lookup sees only its own
# virtual snapshot, with exact casing; writes use the actual filesystem.
# This tests the real bundled Ruby preload and both Kernel entry points.
module Kernel
  def load_data(name,raw=false)
    raise TypeError,'Expected bool' unless [true,false,nil].include?(raw)
    $native_reads << name
    payload=$virtual_snapshot[name]
    raise Errno::ENOENT,name if payload.nil?
    raw ? payload : Marshal.load(payload)
  end
  def save_data(obj,name)
    $native_writes << name
    File.open(name,'wb'){|io| Marshal.dump(obj,io)}
    nil
  end
  module_function :load_data,:save_data
end
# Native cached resource decoder sees only names at startup or reload.
# Use a synthetic 1x1 image header; no external game data.
class PHYSFSError < Exception; end
class Bitmap
  attr_reader :path
  def initialize(*args)
    return @path=args if args.length==2
    name=args.first
    actual=if name.start_with?('Save/') && File.file?(File.expand_path(name))
      name
    else
      $bitmap_cache[name.downcase]
    end
    raise Errno::ENOENT,name unless actual
    raise PHYSFSError,'PhysFS: stale cached file' unless File.file?(File.expand_path(actual))
    raise RuntimeError,'broken decoder' if File.binread(actual,3)!='PNG' && !File.binread(actual,8).start_with?("\x89PNG".b)
    @path=actual
  end
end
module System
  def self.reload_cache
    $bitmap_reloads+=1
    $bitmap_cache=Dir.glob('Save/**/*').select{|f|File.file?(f)}.each_with_object({}){|name,map|map[name.downcase]=name}
  end
end
class MissingInsideMarshal
  def _dump(depth); ''; end
  def self._load(value)
    $custom_loads += 1
    raise Errno::ENOENT,'Save/inside.cdat'
  end
end

def check(label,value)
  raise "FAIL #{label}" unless value
  puts "PASS #{label}"
end

def raises(klass)
  yield
  false
rescue klass
  true
end

patch=File.expand_path('../mkxp-runtime/src/main/assets/patches/rgss_save_compat.rb',__dir__)
Dir.mktmpdir do |base|
  root=File.join(base,'game');Dir.mkdir(root)
  outside=File.join(base,'outside');Dir.mkdir(outside)
  Dir.chdir(root) do
    $native_reads=[];$native_writes=[];$custom_loads=0;$bitmap_reloads=0;$bitmap_cache={}
    $virtual_snapshot={'Data/System.rvdata'=>Marshal.dump(:native_data), 'Save/inside.cdat'=>Marshal.dump(MissingInsideMarshal.new)}
    Dir.mkdir('Save');Dir.mkdir('Data')
    # Install before a game calls save_data; normal writes create real files.
    load patch
    check('Native Kernel API visibility preserved',Kernel.respond_to?(:load_data) && Kernel.respond_to?(:save_data) && Object.new.private_methods.include?(:load_data) && !Object.new.respond_to?(:load_data))
    check('Ordinary native resource wins',load_data('Data/System.rvdata')==:native_data)
    check('Private save_data return and native writer unchanged',save_data({'switch'=>true},'Save/1.cdat').nil? && $native_writes.last=='Save/1.cdat')
    check('New runtime save missing from virtual cache reads exact physical path',load_data('Save/1.cdat')=={'switch'=>true})
    check('Kernel module function load_data works on custom saves',Kernel.load_data('Save/1.cdat')=={'switch'=>true})
    check('Raw binary save reads identical bytes',Kernel.load_data('Save/1.cdat',true)==File.binread('Save/1.cdat'))
    check('Case-insensitive fallback reads unique physical filename',load_data('save/1.CDAT')=={'switch'=>true})
    check('Windows backslash path resolves inside game',load_data('Save\\1.cdat')=={'switch'=>true})
    check('Case-corrected writer preserves existing slot',Kernel.save_data(:updated,'save\\1.CDAT').nil? && $native_writes.last=='Save/1.cdat' && load_data('Save/1.cdat')==:updated && !File.exist?(File.join(root,'save/1.CDAT')))
    check('New requested slot under existing folder writes real file',save_data(:new_slot,'save\\2.cdat').nil? && File.file?('Save/2.cdat') && load_data('Save/2.cdat')==:new_slot)
    File.binwrite(File.join(root,'Save\\old.cdat'),Marshal.dump(:old_literal))
    check('Old literal backslash save remains readable without migration',load_data('Save/old.cdat')==:old_literal && !File.exist?(File.join(root,'Save/old.cdat')) && File.exist?('Save\\old.cdat'))
    # Test Windows-style direct Ruby file operations used by custom RGSS saves.
    File.open('save\\direct.cdat','wb'){|io|io.write('native save bytes')}
    check('Direct Ruby File.open creates requested slot under existing canonical save folder',File.binread('Save/direct.cdat')=='native save bytes' && !File.exist?(File.join(root,'save\\direct.cdat')))
    check('File and FileTest checks agree with normalized direct read',File.exist?('SAVE\\DIRECT.CDAT') && FileTest.exist?('save/direct.cdat') && File.exists?('SAVE/direct.cdat') && FileTest.file?('SAVE/direct.cdat'))
    direct_io=File.new('SAVE\\DIRECT.CDAT','rb');direct_bytes=direct_io.read;direct_io.close
    check('File.read and File.new use canonical current save',File.read('SAVE/DIRECT.CDAT')=='native save bytes' && direct_bytes=='native save bytes')
    File.rename('SAVE\\DIRECT.CDAT','save\\renamed.cdat')
    check('Direct save rename moves exact current slot without duplicate',File.binread('Save/renamed.cdat')=='native save bytes' && !File.exist?(File.join(root,'Save/direct.cdat')))
    File.delete('SAVE\\RENAMED.CDAT')
    check('Direct save deletion does not leave phantom existing slot',!FileTest.exist?('save/renamed.cdat') && raises(Errno::ENOENT){File.binread('Save/renamed.cdat')})
    File.binwrite('SAVE\\bytes.cdat','raw')
    check('Direct File.binwrite creates canonical save only',File.binread('Save/bytes.cdat')=='raw' && !File.exist?(File.join(root,'SAVE\\bytes.cdat')))
    check('Old literal backslash save writes back to the same physical slot',save_data(:old_updated,'Save/old.cdat').nil? && load_data('Save/old.cdat')==:old_updated && !File.exist?(File.join(root,'Save/old.cdat')))
    # The Witch-style error can also come from a save thumbnail rather than
    # Kernel.load_data. Native Bitmap reads use stale PhysFS path enumeration.
    png="\x89PNG\r\n\x1a\nsynthetic thumbnail".b
    File.binwrite('Save/preview.cdat',png)
    check('New thumbnail exists physically but not in native bitmap cache',File.file?('Save/preview.cdat') && !$bitmap_cache.key?('save/preview.cdat'))
    check('Native Bitmap save thumbnail direct lookup loads newly written image',Bitmap.new('Save/preview.cdat').path=='Save/preview.cdat' && $bitmap_reloads==0)
    check('Native Bitmap case correction never reloads cache',Bitmap.new('save/PREVIEW.CDAT').path=='Save/preview.cdat' && $bitmap_reloads==0)
    File.binwrite('Save/3.cdat',png)
    check('Next runtime-created thumbnail loads without a full cache refresh',Bitmap.new('Save/3.cdat').path=='Save/3.cdat' && $bitmap_reloads==0)
    check('Missing bitmap save remains missing without unnecessary full cache scan',raises(Errno::ENOENT){Bitmap.new('Save/absent.cdat')} && $bitmap_reloads==0)
    File.binwrite('Save/notimage.cdat','not an image')
    check('Non-image save cannot be misinterpreted or regenerated as a thumbnail',raises(RuntimeError){Bitmap.new('Save/notimage.cdat')} && $bitmap_reloads==0)
    check('Non-save bitmap and numeric constructor remain native',raises(Errno::ENOENT){Bitmap.new('Graphics/absent.png')} && Bitmap.new(32,32).path==[32,32])
    # Existing save attribute emulation is advisory only: the game sees a
    # successful hidden/archive flag without altering Linux file permissions.
    load File.join(File.dirname(patch),'win32api.rb')
    attrs=Win32API.new('kernel32','SetFileAttributes','pi','i')
    get_attrs=Win32API.new('kernel32','GetFileAttributes','p','i')
    before_mode=File.stat('Save/preview.cdat').mode
    check('Windows SetFileAttributes accepts existing save hidden/archive without touching mode',attrs.call('save\\PREVIEW.CDAT',0x22)==1 && get_attrs.call('Save/preview.cdat')==0x22 && File.stat('Save/preview.cdat').mode==before_mode)
    check('Windows save directory hidden flag and normal reset are advisory',attrs.call('SAVE',2)==1 && get_attrs.call('Save')==0x12 && attrs.call('save',0x80)==1 && get_attrs.call('Save')==0x10)
    check('Windows attributes never grant fake missing file or chmod permissions',attrs.call('Save/absent.cdat',2)==0 && get_attrs.call('Save/absent.cdat')==0xffffffff && attrs.call('Save/preview.cdat',1)==0 && File.stat('Save/preview.cdat').mode==before_mode)
    # Recreate thumbnail with different actual case. PhysFS cached path now
    # points to deleted slot and emits PHYSFSError, not ENOENT.
    $bitmap_cache['save/3.cdat']='Save/3.cdat'
    File.unlink(File.join(root,'Save/3.cdat'))
    File.binwrite(File.join(root,'Save/3.CDAT'),png)
    check('Stale PhysFS cached filename is corrected after deletion/recreation',Bitmap.new('Save/3.cdat').path=='Save/3.CDAT' && $bitmap_reloads==0)
    File.unlink(File.join(root,'Save/3.CDAT'))
    check('Deleted bitmap remains absent and no fake cached save is recreated',raises(PHYSFSError){Bitmap.new('Save/3.cdat')} && $bitmap_reloads==0 && !File.exist?('Save/3.cdat'))
    check('Missing custom slot stays missing, no fabricated file',raises(Errno::ENOENT){load_data('Save/999.cdat')} && !File.exist?('Save/999.cdat'))
    check('save_data cannot manufacture missing parent',raises(Errno::ENOENT){save_data(:x,'Saves/1.cdat')} && !Dir.exist?('Saves'))
    File.binwrite('Save/bad.cdat','bad')
    check('Corrupt existing Marshal raises its real error',raises(TypeError){load_data('Save/bad.cdat')})
    File.binwrite('Save/empty.cdat','')
    check('Raw empty file follows native nil semantics',load_data('Save/empty.cdat',true).nil?)
    # A native Marshal exception is not a lookup failure and cannot replay
    # game callbacks even if there is a same-named loose file.
    File.binwrite('Save/inside.cdat',Marshal.dump(:do_not_read))
    check('Native nested _load ENOENT is not replayed or swallowed',raises(Errno::ENOENT){load_data('Save/inside.cdat')} && $custom_loads==1)
    File.binwrite('Data/Loose.rvdata',Marshal.dump(:not_save))
    check('Non-save resource missing natively is never opened by fallback',raises(Errno::ENOENT){load_data('Data/Loose.rvdata')})
    File.binwrite(File.join(outside,'foreign.cdat'),Marshal.dump(:private))
    check('Absolute or traversal path not resolved through fallback',raises(Errno::ENOENT){load_data(File.join(outside,'foreign.cdat'))} && raises(Errno::ENOENT){load_data('Save/../../outside/foreign.cdat')})
    File.symlink(File.join(outside,'foreign.cdat'),'Save/link.cdat')
    check('Symlinked file not read by fallback',raises(Errno::ENOENT){load_data('Save/link.cdat')})
    Dir.mkdir('Save/Slot');Dir.mkdir('Save/sLOT')
    File.binwrite('Save/Slot/1.cdat',Marshal.dump(:wrong_case1));File.binwrite('Save/sLOT/1.cdat',Marshal.dump(:wrong_case2))
    check('Ambiguous path names not guessed',raises(Errno::ENOENT){load_data('Save/slot/1.cdat')})
    Dir.chdir(outside) do
      Dir.mkdir('Save');File.binwrite('Save/1.cdat',Marshal.dump(:other_game))
      check('Changed working directory does not read or write wrong game',raises(Errno::ENOENT){load_data('Save/1.cdat')} && YuriRgssSaveCompat.write_name('save/1.cdat')=='save/1.cdat')
    end
    load patch
    check('Repeated preload idempotent',Kernel.ancestors.count(YuriRgssSaveCompat::PrivateHooks)==1 && Kernel.singleton_class.ancestors.index(YuriRgssSaveCompat::Hooks)==0 && Kernel.singleton_class.instance_variable_get(:@yuri_save_compat_installed)==true)
  end
end
