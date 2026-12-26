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
load File.expand_path("../mkxp-runtime/src/main/assets/patches/rgss_startmap_logo.rb",__dir__)
module DataManager
 def self.setup_startmap
  $game_map=build_map(true)
 end
end
DataManager.setup_startmap
pages=$game_map.events[2].instance_variable_get(:@event).pages
check(pages[0].list[0].parameters==[99],"mandatory common event unchanged")
check(pages[1].list[0].parameters==[12,"true"] && pages[2].list[0].parameters==[12,"true"],"two exact confirm gates bypassed")
check(pages[2].list[3].parameters==["GameManager.title"],"actual title transition unchanged")
check(!YuriStartMapConfirm.instance_variable_get(:@return_trace).enabled?,"targeted trace disabled after first map setup")
DataManager.setup_startmap
pages=$game_map.events[2].instance_variable_get(:@event).pages
check(pages[1].list[0].parameters==[11,13],"later title return unmodified")
$game_map=build_map(false)
check(!YuriStartMapConfirm.apply_once,"different map structure rejected")
check($game_map.events[2].instance_variable_get(:@event).pages[1].list[0].parameters==[11,13],"mismatched map unmodified")
