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
    $native_reads=[];$native_writes=[];$custom_loads=0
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
    check('Case-corrected writer preserves existing slot',Kernel.save_data(:updated,'save\\1.CDAT').nil? && $native_writes.last=='Save/1.cdat' && load_data('Save/1.cdat')==:updated && !File.exist?('save/1.CDAT'))
    check('New requested slot under existing folder writes real file',save_data(:new_slot,'save\\2.cdat').nil? && File.file?('Save/2.cdat') && load_data('Save/2.cdat')==:new_slot)
    File.binwrite('Save\\old.cdat',Marshal.dump(:old_literal))
    check('Old literal backslash save remains readable without migration',load_data('Save/old.cdat')==:old_literal && !File.exist?('Save/old.cdat') && File.exist?('Save\\old.cdat'))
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
