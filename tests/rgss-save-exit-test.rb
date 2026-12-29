# Regression for RGSS2 outer Main rescue + final unconditional exit(0).
# No original game script, data, or save is needed for this fixture.
require "tmpdir"
require "fileutils"
source=File.expand_path("../mkxp-runtime/src/main/assets/patches/rgss_boot.rb",__dir__)
def assert(value,message);raise message unless value;end
[:reported_missing,:handled_missing,:normal_shutdown].each do |scenario|
  pid=fork do
    Dir.mktmpdir("yuri-save-exit") do |dir|
      FileUtils.cp(source,dir)
      $RGSS_SCRIPTS=Array.new(129)
      load File.join(dir,"rgss_boot.rb")
      eval(<<~'CODE',binding,'Section1')
        class Scene_File
          def do_load
            read_save_data
          end
          def read_save_data
            raise Errno::ENOENT,'Graphics/System/example'
          end
        end
        class Scene_Map
          def start; :ready; end
        end
        class Scene_End
          def command_shutdown; :quit;end
        end
      CODE
      assert(Object.new.private_methods.include?(:print) && Kernel.respond_to?(:print),"print visibility changed")
      assert(Kernel.print("")==nil,"native print return changed")
      # Compile checkpoint immediately before the main loop. The old game
      # reports the missing resource inside its rescue, then the next script
      # calls exit 0; user save data itself is never written.
      print_error=scenario!=:handled_missing
      eval(<<~CODE,binding,'Section127')
        begin
          Scene_File.new.do_load
        rescue Errno::ENOENT
          print("Unable to find fixture file.") if #{print_error}
        end
        Scene_End.new.command_shutdown if #{scenario==:normal_shutdown}
      CODE
      begin
        eval("exit 0",binding,"Section128")
        raise "SystemExit swallowed"
      rescue SystemExit=>error
        assert(error.status==0,"exit status changed")
      end
      log=File.binread(File.join(dir,"rgss-boot.log")).force_encoding("UTF-8")
      fatal_path=File.join(dir,"rgss-errors","default.txt")
      assert(log.include?("Save/load Scene_File.do_load enter"),"load boundary not observed")
      assert(log.include?("Ruby save/load missing file at Section1:"),"precursor not observed")
      assert(log.include?("Ruby raise SystemExit status=0 at Section128:1"),"final exit missing")
      assert(!log.include?("Graphics/System/example"),"private error detail leaked into checkpoints")
      if scenario==:reported_missing
        diagnostic=File.read(fatal_path)
        assert(diagnostic.include?("Errno::ENOENT") && diagnostic.include?("Graphics/System/example"),"actual rescued error missing")
        assert(log.include?("Zero exit after game's missing-file report"),"actual terminal correlation missing")
      else
        assert(!File.exist?(fatal_path),"handled missing or normal shutdown mislabeled fatal")
      end
    end
    exit! 0
  end
  Process.wait(pid)
  assert($?.success?,"save/exit scenario failed: #{scenario}")
  puts "PASS #{scenario}: save/load trace, correct exit, and private diagnostics"
end
