# encoding: UTF-8
# Synthetic game classes and output only; verifies the real RGSS preload.
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect; end
class Bitmap
  attr_reader :drawn
  def draw_text(*args); @drawn=args[-1]; end
  def text_size(text); text.length; end
end
module Graphics
  def self.update; :frame; end
end
class Window_Base
  attr_reader :rendered
  def draw_text_ex(x,y,text); @rendered=text; end
end
class Window_Command < Window_Base
  attr_reader :index,:refresh_count,:text_image
  def initialize; @index=1; @refresh_count=0; @text_image=Bitmap.new;refresh;end
  def visible; true; end
  def disposed?; false; end
  def select(i); @index=i;end
  def refresh; @refresh_count+=1; @text_image.draw_text(0,0,100,20,'Start journey'); end
end
class Scene_Title
  attr_reader :command_window
  def initialize; @command_window=Window_Command.new;end
end
module SceneManager
  class << self; attr_accessor :scene;end
end
class Window_Message < Window_Base
  def start_message; $game_message.texts.dup; end
end
class Message
  attr_accessor :texts
  def initialize; @texts=[]; end
end
$game_message=Message.new
def check(label,condition)
  raise "FAIL #{label}" unless condition
  puts "PASS #{label}"
end
def tick
  TsumigeyaRuntime.instance_variable_set(:@last,0)
  Graphics.update
end
Dir.mktmpdir do |dir|
  FileUtils.cp(File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__),File.join(dir,'rgss.rb'))
  config={'identity'=>'synthetic','edition'=>'VX Ace','sourceLanguage'=>'en','targetLanguage'=>'vi','translation'=>true,'cheats'=>false,'displayMode'=>'translated'}
  File.write(File.join(dir,'config.json'),JSON.generate(config))
  File.write(File.join(dir,'translations.json'),JSON.generate({'Hello world'=>'Xin chào','Choose a weapon'=>'Chọn vũ khí','Dialogue [name]'=>'Hội thoại [name]'}))
  load File.join(dir,'rgss.rb')
  tick
  health=JSON.parse(File.read(File.join(dir,'health.json')))
  check('Preload and first frame run with no loadable Ruby stdlib',health['state']=='ready'&&health['stage']=='frame'&&health['backend']=='mkxp-json')
  payload={a:[true,false,nil,3,2.5,"Tiếng Việt\n\t\\\"\u0001"]}
  check('Strict JSON encoder preserves controls, Unicode, numbers and symbols',JSON.parse(YuriRgssJson.generate(payload))=={'a'=>payload[:a]})
  check('Native float integral values normalized for Trainer',YuriRgssJson.parse('{"value":3}')['value'].is_a?(Integer))
  SceneManager.scene=Scene_Title.new
  tick
  check('Title command text captured before any game party',JSON.parse(File.read(File.join(dir,'missing.json'))).include?('Start journey'))
  bmp=Bitmap.new
  bmp.draw_text(0,0,100,20,'Hello world')
  check('RGSS bitmap uses exact translated string',bmp.drawn=='Xin chào')
  # Battle-effect plugins may pass bytes the Ruby wrapper can't transcode.
  # The original API still receives exactly those bytes once.
  bad="\xff".b
  bmp.draw_text(0,0,100,20,bad)
  check('Invalid battle text passes original bytes to draw',bmp.drawn==bad)
  check('Invalid battle text measurement stays with original bitmap',bmp.text_size(bad)==bad.length)
  module Font
    def self.exist?(_);raise 'synthetic font lookup failure';end
  end
  def bmp.font;raise 'synthetic disposed font';end
  bmp.draw_text(0,0,100,20,'Hello world')
  check('Optional font failure cannot prevent battle bitmap draw',bmp.drawn=='Xin chào')
  count=0
  begin
    TsumigeyaRuntime.with_font(bmp,'Xin chào'){count+=1;raise 'original battle draw error'}
    raise 'expected draw error'
  rescue RuntimeError=>e
    check('Game exception propagates unchanged; native drawing never retried',count==1 && e.message=='original battle draw error')
  end
  w=Window_Base.new;w.draw_text_ex(0,0,'Choose a weapon')
  check('Rich choice text translated before glyph splitting',w.rendered=='Chọn vũ khí')
  $game_message.texts=['Dialogue [name]']
  check('Message pipeline preserves placeholder',Window_Message.new.start_message==['Hội thoại [name]'])
  bmp.draw_text(0,0,100,20,'New runtime sentence')
  tick
  check('Visible missing string captured',JSON.parse(File.read(File.join(dir,'missing.json'))).include?('New runtime sentence'))
  check('Original recent history includes translated and missing text',JSON.parse(File.read(File.join(dir,'recent.json'))).include?('Hello world'))
  File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{'New runtime sentence'=>'Câu vừa dịch'}}))
  TsumigeyaRuntime.reload_current_response
  bmp.draw_text(0,0,100,20,'New runtime sentence')
  check('Recent on-screen bitmap uses small reply before durable dictionary mirror',bmp.drawn=='Câu vừa dịch')
  File.write(File.join(dir,'translations.json'),JSON.generate({'Hello world'=>'Bản sửa','New runtime sentence'=>'Câu mới','Start journey'=>'Bắt đầu hành trình'}))
  tick
  bmp.draw_text(0,0,100,20,'New runtime sentence')
  check('Live dictionary hot reload',bmp.drawn=='Câu mới')
  title=SceneManager.scene.command_window
  check('Visible title command redraws after dictionary revision and keeps selection',title.text_image.drawn=='Bắt đầu hành trình'&&title.index==1&&title.refresh_count==2)
  check('Completed line removed from missing queue',!JSON.parse(File.read(File.join(dir,'missing.json'))).include?('New runtime sentence'))
  Bitmap.class_eval do
    alias_method :game_original_draw_text, :draw_text
    def draw_text(*args); game_original_draw_text(*args); end
  end
  bmp.draw_text(0,0,100,20,'Hello world')
  check('Alias recursion guarded; modified dictionary survives',bmp.drawn=='Bản sửa')
  config['displayMode']='original';File.write(File.join(dir,'config.json'),JSON.generate(config));tick
  bmp.draw_text(0,0,100,20,'Hello world')
  check('Original display mode changes without restarting',bmp.drawn=='Hello world')
  config['translation']=false;File.write(File.join(dir,'config.json'),JSON.generate(config));tick
  bmp.draw_text(0,0,100,20,'Untranslated during off mode');tick
  check('Disabled translation does not capture text',!JSON.parse(File.read(File.join(dir,'missing.json'))).include?('Untranslated during off mode'))
  # Runtime fallback is incremental and does not call load_data.
  config['translation']=true;File.write(File.join(dir,'config.json'),JSON.generate(config));tick
  $data_actors=[Struct.new(:name).new('Actor name')]
  $data_classes=$data_skills=$data_items=$data_weapons=$data_armors=$data_enemies=$data_states=[]
  $data_common_events=$data_troops=[]
  TsumigeyaRuntime.extract
  10.times { TsumigeyaRuntime.step_extract }
  check('Incremental runtime fallback includes loaded names',JSON.parse(File.read(File.join(dir,'extracted.json'))).include?('Actor name'))
end
