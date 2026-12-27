# Synthetic startup-map structure, no game contents required.
Command=Struct.new(:code,:indent,:parameters)
Page=Struct.new(:trigger,:list)
Event=Struct.new(:id,:pages)
Map=Struct.new(:map_id,:events)
class WrappedEvent
 def initialize(raw);@event=raw;end
end
def command(code,indent=0,params=[]);Command.new(code,indent,params);end
def build_map(match)
 p0=Page.new(3,[command(117,0,[99]),command(108),command(123,0,["A",0]),command(0)])
 p1=Page.new(3,[command(111,0,[11,13]),command(108,1),command(123,1,["B",0]),command(0,1),command(411),command(0,1),command(412),command(0)])
 p2=Page.new(3,[command(111,0,[11,13]),command(108,1),command(408,1),command(355,1,[match ? "GameManager.title" : "Other.start"]),command(0,1),command(411),command(0,1),command(412),command(0)])
 raw=Event.new(2,[p0,p1,p2]);Map.new(3,{2=>WrappedEvent.new(raw)})
end
def check(c,s);raise s unless c;puts "PASS #{s}";end
module YuriRgssBoot
 def self.note(s);end
end
module Graphics
 class << self
  attr_accessor :frame_count
 end
end
module Input
 def self.press?(button);false;end
end
module Process
 class << self
  attr_accessor :test_clock
  alias_method :real_clock_gettime, :clock_gettime
  def clock_gettime(*args);test_clock;end
 end
end
Graphics.frame_count=0
Process.test_clock=100.0
load File.expand_path("../mkxp-runtime/src/main/assets/patches/rgss_startmap_logo.rb",__dir__)
module DataManager
 def self.setup_startmap
  $game_map=build_map(true)
 end
end
DataManager.setup_startmap
pages=$game_map.events[2].instance_variable_get(:@event).pages
check(pages[0].list[0].parameters==[99],"mandatory common event unchanged")
check(pages[1].list[0].parameters==[12,"YuriStartMapConfirm.confirm_or_ready?(1)"] && pages[2].list[0].parameters==[12,"YuriStartMapConfirm.confirm_or_ready?(2)"],"two exact confirm gates receive timed confirm, not unconditional bypass")
check(!YuriStartMapConfirm.ready?(1),"first logo remains visible on initial update")
Graphics.frame_count=120
Process.test_clock=100.5
check(!YuriStartMapConfirm.ready?(1),"fast frame rate cannot skip logo")
Graphics.frame_count=121
Process.test_clock=101.0
check(YuriStartMapConfirm.ready?(1),"first logo auto-confirms after visible interval")
check(!YuriStartMapConfirm.ready?(2),"second logo starts a separate visible interval")
Graphics.frame_count=122
Process.test_clock=105.0
check(!YuriStartMapConfirm.ready?(2),"slow startup with no frame progress cannot skip logo")
Graphics.frame_count=133
check(YuriStartMapConfirm.ready?(2),"second logo auto-confirms only after frames rendered")
Graphics.frame_count=0
check(!YuriStartMapConfirm.ready?(2),"frame counter reset restarts visibility interval")
check(pages[2].list[3].parameters==["GameManager.title"],"actual title transition unchanged")
check(!YuriStartMapConfirm.instance_variable_get(:@return_trace).enabled?,"targeted trace disabled after first map setup")
DataManager.setup_startmap
pages=$game_map.events[2].instance_variable_get(:@event).pages
check(pages[1].list[0].parameters==[11,13],"later title return unmodified")
$game_map=build_map(false)
check(!YuriStartMapConfirm.apply_once,"different map structure rejected")
check($game_map.events[2].instance_variable_get(:@event).pages[1].list[0].parameters==[11,13],"mismatched map unmodified")
