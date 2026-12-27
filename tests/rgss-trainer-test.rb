# encoding: UTF-8
# Synthetic RGSS3 game classes only; exercises the actual preloaded Graphics.update
# bridge and state/command files. No commercial game scripts or assets.
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Bitmap
  def draw_text(*args); end
  def text_size(*args); end
end
module Graphics
  class << self
    attr_accessor :frame_rate
    def update; :frame; end
  end
end
Graphics.frame_rate=60
class Game_Player
  attr_accessor :encounter_count
  def initialize; @move_speed=4; @encounter_count=5; end
  def passable?(*args); false; end
  def make_encounter_count; @encounter_count=5; end
end
class Scene_Map; end
class Scene_Title; end
class Scene_Battle
  def show_animation(*args); :animation; end
end
module SceneManager
  class << self
    attr_accessor :scene
  end
end
class Actor
  attr_accessor :hp,:mp,:tp,:level,:exp,:name,:rate
  attr_reader :id,:equips
  def initialize
    @id=1;@name='Hero';@hp=20;@mp=5;@tp=4;@level=2;@exp=3;@params=[100,30,20,15,5,7,10,11];@rate=1.0;@equips=[nil,nil]
  end
  def param(i); [param_max(i),[param_min(i),(@params[i]*@rate).to_i].max].min; end
  def param_max(i); 999; end
  def param_min(i); i==0 ? 1 : 0; end
  def param_rate(i); @rate; end
  def param_buff_rate(i); 1.0; end
  def add_param(i,v); @params[i]+=v; end
  def mhp; param(0); end
  def mmp; param(1); end
  def max_tp; 100; end
  def max_level; 99; end
  def change_level(n,show); @level=n; end
  def change_exp(n,show); @exp=n; end
  def recover_all; @hp=mhp;@mp=mmp; end
  def equip_slots; [0,1]; end
  def equippable?(item); item.name!='Forbidden'; end
  def force_change_equip(i,item); @equips[i]=item; end
end
class Party
  attr_reader :gold,:members
  def initialize(actor); @gold=2;@members=[actor];@inventory=Hash.new(0);end
  def max_gold; 999999; end
  def gain_gold(n); @gold+=n; end
  def item_number(item); @inventory[item]; end
  def gain_item(item,v); @inventory[item]+=v; end
  def max_item_number(item); 99; end
end
Item = Struct.new(:id,:name,:etype_id)
System = Struct.new(:variables,:switches)
Troop = Struct.new(:members)
Enemy = Struct.new(:hp)
module BattleManager
  class << self
    attr_reader :aborted
    def process_abort; @aborted=true; end
  end
end
def check(name,condition)
  raise "FAIL: #{name}" unless condition
  puts "PASS #{name}"
end
def tick
  TsumigeyaRuntime.instance_variable_set(:@last,0)
  TsumigeyaRuntime.instance_variable_set(:@last_state_at,0)
  Graphics.update
end
def state(dir)
  JSON.parse(File.read(File.join(dir,'state.json')))
end
def cmd(dir,action,key='',value=nil,override={})
  before=state(dir)
  id=Random.new.bytes(8).unpack('H*')[0]
  command={'id'=>id,'action'=>action,'key'=>key,'value'=>value,'identity'=>before['identity'],'session'=>before['session'],'expires'=>Time.now.to_f+8}.merge(override)
  File.write(File.join(dir,'command.json'),JSON.generate(command))
  tick
  [state(dir),id]
end
def accepted(dir,action,key,value)
  result,id=cmd(dir,action,key,value)
  raise "Command rejected #{key}: #{result['error']}" unless result['ack']==id && result['error'].nil?
  result
end
Dir.mktmpdir('yuri-rgss-trainer') do |dir|
  hook=File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__)
  FileUtils.cp(hook,File.join(dir,'rgss.rb'))
  File.write(File.join(dir,'config.json'),JSON.generate({'identity'=>'fixture','edition'=>'VX Ace','cheats'=>true,'translation'=>false}))
  File.write(File.join(dir,'translations.json'),'{}')
  actor=Actor.new
  $game_party=Party.new(actor)
  $game_variables=[0,4,'unsafe object',0]
  $game_switches=[false,false,true]
  $data_system=System.new(['','Quest','Text','Gold'],['','Door','Event'])
  $game_player=Game_Player.new
  $data_items=[nil,Item.new(1,'Potion',0)]
  $data_weapons=[nil,Item.new(1,'Sword',0),Item.new(2,'Forbidden',0)]
  $data_armors=[nil,Item.new(1,'Shield',1)]
  $game_troop=Troop.new([Enemy.new(90)])
  SceneManager.scene=Scene_Map.new
  load File.join(dir,'rgss.rb')
  check('Graphics hook preserves native frame return',tick==:frame)
  TsumigeyaRuntime.instance_variable_set(:@fps_start,Time.now.to_f-1.1)
  tick
  # No background full-table scan when the Trainer is closed.
  before=File.stat(File.join(dir,'state.json')).ino
  TsumigeyaRuntime.instance_variable_set(:@last_state_at,Time.now.to_f-2)
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  check('Closed Trainer skips periodic full snapshot',File.stat(File.join(dir,'state.json')).ino==before)
  File.write(File.join(dir,'trainer-active'),'1')
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  check('Trainer request resumes snapshot publication',File.stat(File.join(dir,'state.json')).ino!=before)
  File.delete(File.join(dir,'trainer-active'))
  fps=JSON.parse(File.read(File.join(dir,'fps.json')))
  check('Fallback update frequency correctly identified',fps['fps'].is_a?(Numeric) && fps['fps']>0 && fps['updated']>0 && fps['source']=='update')
  def Graphics.average_frame_rate; 56.3; end
  TsumigeyaRuntime.instance_variable_set(:@fps_start,Time.now.to_f-1.1)
  TsumigeyaRuntime.instance_variable_set(:@fps_count,500)
  tick
  fps=JSON.parse(File.read(File.join(dir,'fps.json')))
  check('Native FPS ignores an inflated update count',fps['fps']==56.3 && fps['source']=='render')
  initial=state(dir)
  check('State ready and category metadata',initial['ready'] && initial['variables'].any? { |r| r['key']=='actor:1:param0' && r['category']=='actors' })
  check('Only numeric variables exposed',initial['variables'].none? { |r| r['key']=='variables:2' })
  check('Equipment choices filter incompatible items',initial['equipment'][0]['options'].map { |r| r['name'] }==['Sword'])
  accepted(dir,'set','gold',1000);check('Gold update through game API',$game_party.gold==1000)
  accepted(dir,'exec','goldAdd',100);check('Quick gold action',$game_party.gold==1100)
  accepted(dir,'set','item:0:1',8);check('Item inventory update',$game_party.item_number($data_items[1])==8)
  accepted(dir,'exec','itemAll',{'kind'=>1,'count'=>4});check('Group inventory update',$game_party.item_number($data_weapons[1])==4)
  accepted(dir,'set','item:2:1',3);check('Armor inventory update',$game_party.item_number($data_armors[1])==3)
  accepted(dir,'set','actor:1:hp',55);check('Actor HP edit',actor.hp==55)
  accepted(dir,'set','actor:1:mp',20);check('Actor MP edit',actor.mp==20)
  accepted(dir,'set','actor:1:tp',70);check('Actor TP edit',actor.tp==70)
  accepted(dir,'set','actor:1:level',12);check('Actor level edit',actor.level==12)
  accepted(dir,'set','actor:1:param0',230);check('Actor permanent max HP via API',actor.mhp==230)
  accepted(dir,'set','actor:1:param2',50);check('Actor attack via API',actor.param(2)==50)
  actor.rate=2.0;old=actor.param(2)
  failed,_=cmd(dir,'set','actor:1:param2',old+1);check('Unsupported modifier rolls back parameter',failed['error'] && actor.param(2)==old)
  actor.rate=1.0
  accepted(dir,'exec','equip',{'actor'=>1,'slot'=>0,'item'=>1});check('Compatible equip applied',actor.equips[0]==$data_weapons[1])
  bad,_=cmd(dir,'exec','equip',{'actor'=>1,'slot'=>0,'item'=>2});check('Forbidden equip denied',bad['error'] && actor.equips[0]==$data_weapons[1])
  accepted(dir,'set','switches:1',true);check('Switch writes Boolean',$game_switches[1])
  accepted(dir,'lock','variables:1',99);$game_variables[1]=10;tick;check('Lock reapplied on frame',$game_variables[1]==99)
  accepted(dir,'unlock','variables:1',nil);$game_variables[1]=15;tick;check('Unlock leaves game values alone',$game_variables[1]==15)
  bad,_=cmd(dir,'set','actor:1:eval',77);check('Arbitrary actor method denied',bad['error'])
  bad,_=cmd(dir,'set','item:-1:1',77);check('Negative kind denied',bad['error'] && $game_party.item_number($data_armors[1])==3)
  bad,_=cmd(dir,'set','variables:2',77);check('Non-numeric variable cannot be overwritten',bad['error'] && $game_variables[2]=='unsafe object')
  stale,id=cmd(dir,'set','gold',5,{'session'=>'not-session'});check('Stale session command rejected',stale['ack']!=id && $game_party.gold==1100)
  accepted(dir,'exec','clip',true);check('No-clip hook enabled',$game_player.passable?(0,0))
  accepted(dir,'exec','encounter',true);tick;check('Encounters suppressed',$game_player.encounter_count==999999)
  accepted(dir,'exec','speed',3);check('Game frame rate configured',Graphics.frame_rate==180)
  accepted(dir,'exec','moveSpeed',6);check('Map speed configured',$game_player.instance_variable_get(:@move_speed)==6)
  SceneManager.scene=Scene_Battle.new
  accepted(dir,'exec','skipAnimation',true);check('Battle animation skip hook',SceneManager.scene.show_animation(nil,1).nil?)
  accepted(dir,'exec','battleWin',true);check('Battle win affects enemies only',$game_troop.members[0].hp==0)
  accepted(dir,'exec','battleEscape',true);check('Battle escape calls engine API',BattleManager.aborted)
  accepted(dir,'exec','recover',true);check('Recover actor',actor.hp==actor.mhp && actor.mp==actor.mmp)
  accepted(dir,'reset','',nil)
  check('Reset disables hooks and restores frame and movement speed',!$game_player.passable?(0,0)&&Graphics.frame_rate==60&&$game_player.instance_variable_get(:@move_speed)==4&&SceneManager.scene.show_animation(nil,1)==:animation&&$game_player.encounter_count==5)
  SceneManager.scene=Scene_Title.new;tick;check('Title screen trainer not ready',!state(dir)['ready'])
end
