require "tmpdir"
require "fileutils"
source = File.expand_path("../mkxp-runtime/src/main/assets/patches/rgss_boot.rb", __dir__)
def assert(value, message)
  raise message unless value
end
Dir.mktmpdir("yuri-boot-trace") do |dir|
  FileUtils.cp(source, dir)
  # Model the actual 313-section fixture without any game text.
  $RGSS_SCRIPTS = Array.new(313)
  File.write(File.join(dir,"rgss_trace_detail"),"0")
  load File.join(dir,"rgss_boot.rb")
  313.times { |i| eval("1+1", binding, "%03d:synthetic" % i) }
  log=File.read(File.join(dir,"rgss-boot.log"))
  assert(log.include?("Compiling script 000"),"missing first section")
  assert(log.include?("Compiling script 312"),"missing last section")
  assert(log.scan(/Compiling script/).length < 25,"normal trace wrote too often")
  assert(log.include?("Startup trace complete"),"trace didn't complete")
  assert(!YuriRgssBoot.instance_variable_get(:@trace).enabled?,"trace leaked past startup")
  assert(!log.include?("synthetic"),"script name leaked")
  puts "PASS normal startup trace: #{log.scan(/Compiling script/).length}/313 checkpoints; disabled before main loop"
end
# Separate load after clearing module constants to check detailed retry behavior.
Object.send(:remove_const,:YuriRgssBoot)
Dir.mktmpdir("yuri-boot-detail") do |dir|
  FileUtils.cp(source, dir)
  $RGSS_SCRIPTS = Array.new(32)
  File.write(File.join(dir,"rgss_trace_detail"),"1")
  load File.join(dir,"rgss_boot.rb")
  32.times { |i| eval("1+1", binding, "{%04d}" % i) }
  log=File.read(File.join(dir,"rgss-boot.log"))
  assert(log.scan(/Compiling script/).length==32,"detailed retry missing sections")
  assert(!YuriRgssBoot.instance_variable_get(:@trace).enabled?,"detailed trace leaked")
  puts "PASS compatibility retry: all 32 sections logged and trace disabled"
end
