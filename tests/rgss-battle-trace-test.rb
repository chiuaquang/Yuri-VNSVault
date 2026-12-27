require "tmpdir"
require "fileutils"
source = File.expand_path("../mkxp-runtime/src/main/assets/patches/rgss_boot.rb", __dir__)
def assert(x,msg);raise msg unless x;end
Dir.mktmpdir("yuri-battle-trace") do |dir|
  FileUtils.cp(source,dir)
  $RGSS_SCRIPTS=Array.new(6)
  File.write(File.join(dir,"rgss_trace_detail"),"0")
  load File.join(dir,"rgss_boot.rb")
  eval("class Game_Interpreter; def command_301; BattleManager.setup; Scene_Battle.new.start; end; end",binding,"{0000}")
  eval("module BattleManager; def self.setup; :ready; end; end",binding,"{0001}")
  eval("class Scene_Battle; def start; create_spriteset; create_all_windows; end; def create_spriteset; :sprite; end; def create_all_windows; raise Errno::ENOENT,'fixture-icon'; end; end",binding,"{0002}")
  # Model late scripts aliasing a prior method exactly like RGSS plugins.
  eval("class Scene_Battle; alias old_start start; def start; old_start; end; end",binding,"{0003}")
  eval("begin; Game_Interpreter.new.command_301; rescue Errno::ENOENT; begin; exit 0; rescue SystemExit; end; end",binding,"{0004}")
  log=File.read(File.join(dir,"rgss-boot.log"))
  assert(log.include?("Battle Game_Interpreter.command_301 enter"),"interpreter not observed")
  assert(log.include?("Battle BattleManager.setup enter"),"manager not observed")
  assert(log.include?("Battle Scene_Battle.start enter"),"scene not observed")
  assert(log.include?("Battle Scene_Battle.create_all_windows enter"),"battle UI not observed")
  assert(log.include?("Ruby raise Errno::ENOENT"),"missing resource unobserved")
  assert(log.include?("Ruby raise SystemExit status=0"),"silent exit unobserved")
  assert(log.include?("fixture-icon"),"resource name missing")
  assert(Scene_Battle.instance_method(:start).source_location.first=="{0003}","method replaced")
  puts "PASS: battle method target trace follows actual alias chain, missing asset and SystemExit captured without replacing methods"
end
