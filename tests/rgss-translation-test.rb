# encoding: UTF-8
# Synthetic game classes and output only; verifies the real RGSS preload.
require 'tmpdir'
require 'fileutils'
require 'json'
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
  bmp=Bitmap.new
  bmp.draw_text(0,0,100,20,'Hello world')
  check('RGSS bitmap uses exact translated string',bmp.drawn=='Xin chào')
  w=Window_Base.new;w.draw_text_ex(0,0,'Choose a weapon')
  check('Rich choice text translated before glyph splitting',w.rendered=='Chọn vũ khí')
  $game_message.texts=['Dialogue [name]']
  check('Message pipeline preserves placeholder',Window_Message.new.start_message==['Hội thoại [name]'])
  bmp.draw_text(0,0,100,20,'New runtime sentence')
  tick
  check('Visible missing string captured',JSON.parse(File.read(File.join(dir,'missing.json'))).include?('New runtime sentence'))
  check('Original recent history includes translated and missing text',JSON.parse(File.read(File.join(dir,'recent.json'))).include?('Hello world'))
  File.write(File.join(dir,'translations.json'),JSON.generate({'Hello world'=>'Bản sửa','New runtime sentence'=>'Câu mới'}))
  tick
  bmp.draw_text(0,0,100,20,'New runtime sentence')
  check('Live dictionary hot reload',bmp.drawn=='Câu mới')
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
