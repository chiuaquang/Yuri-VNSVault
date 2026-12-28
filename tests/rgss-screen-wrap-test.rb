# encoding: UTF-8
# Synthetic custom dialogue window reproduces a game whose width follows
# translated text and whose left edge becomes negative on a 640px canvas.
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect
  attr_reader :x,:y,:width,:height
  def initialize(x,y,w,h);@x,@y,@width,@height=x,y,w,h;end
end
class Font
  attr_accessor :name,:size,:bold,:italic,:outline,:shadow
  def initialize;@name='Default';@size=24;end
  def self.exist?(name);true;end
end
class Bitmap
  attr_reader :drawn,:cleared,:font,:width,:height
  def initialize(w=720,h=140);@width=w;@height=h;@font=Font.new;@drawn=[];@cleared=[];end
  def text_size(value);Rect.new(0,0,value.scan(/\X/).size*@font.size/2,@font.size+2);end
  def draw_text(x,y,w,h,value,*rest); @drawn<<[x,y,w,h,value,@font.size,text_size(value).width];end
  def clear;@drawn=[];end
  def clear_rect(*args);@cleared<<args;@drawn=[];end
  def disposed?;false;end
end
module Graphics
  def self.width;640;end
  def self.height;480;end
  def self.update;:frame;end
end
class Game_Message
  attr_accessor :texts
  def initialize;@texts=[];end
  def face_name;'';end
  def has_text?;!@texts.empty?;end
  def all_text;@texts.join("\n")+"\n";end
end
class Window_Base;end
class Window_Message < Window_Base
  attr_accessor :width,:x,:height,:y
  attr_reader :contents,:native_calls,:drawn
  def initialize
    @x=-48;@width=736;@y=110;@height=144;@contents=Bitmap.new
    @contents_showing=false;@text=nil;@native_calls=0
  end
  def padding;16;end
  def line_height;28;end
  def new_line_x;0;end
  def openness;255;end
  def pause;true;end
  def visible;true;end
  def disposed?;false;end
  def auto_frame(value)
    # This is intentionally greater than the canvas: custom RPG scripts
    # calculate width from the longest translated row including padding.
    natural=[736,value.lines.map{|l|contents.text_size(l.chomp).width}.max.to_i+32].max
    self.width=natural
    self.x=(Graphics.width-natural)/2
  end
  def native_draw(value)
    @drawn=value
    value.lines.each_with_index do |line,i|
      contents.draw_text(0,i*line_height,[width-32,1].max,line_height,line.chomp)
    end
  end
  def start_message
    @native_calls+=1
    value=$game_temp.message_text || $game_message.texts.join("\n")
    auto_frame(value)
    native_draw(value)
    @contents_showing=true;@text=nil
    :original_result
  end
  def new_page(value,pos)
    auto_frame(value)
    pos.merge!(x:0,y:0,height:line_height)
  end
  def process_all_text
    @native_calls+=1
    value=$game_message.all_text
    pos={}
    new_page(value,pos)
    native_draw(value)
    :original_result
  end
end
def check(label,condition);raise "FAIL #{label}" unless condition;puts "PASS #{label}";end
$game_temp=Struct.new(:message_text).new
$game_message=Game_Message.new
edition=ARGV[0] || 'XP'
source="These days seem to pass faster than I can understand.\nEnjoy your youth, it does not last forever."
target="Những ngày dường như vượt qua nhanh hơn tôi có thể nhận được.\nTận hưởng tuổi trẻ của bạn, Lad, nó không tồn tại mãi mãi."
Dir.mktmpdir do |dir|
  FileUtils.cp(File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__),File.join(dir,'rgss.rb'))
  config={'identity'=>'layout','edition'=>edition,'sourceLanguage'=>'en','targetLanguage'=>'vi','translation'=>true,'live'=>false,'auto'=>false,'cheats'=>false,'displayMode'=>'translated','wordWrap'=>true,'fontScale'=>1.0,'wrapWidth'=>1.0,'fontVietnameseFallback'=>'Noto Sans'}
  File.write(File.join(dir,'config.json'),JSON.generate(config))
  File.write(File.join(dir,'translations.json'),JSON.generate({source=>target}))
  load File.join(dir,'rgss.rb')
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  $game_temp.message_text=edition=='XP' ? source : nil
  $game_message.texts=edition=='XP' ? [] : source.split("\n")
  win=Window_Message.new
  res=edition=='VX Ace' ? win.process_all_text : win.start_message
  check("#{edition} original renderer called exactly once",res==:original_result && win.native_calls==1)
  check("#{edition} oversized auto-sized message frame is fully inside screen",win.x>=0 && win.x+win.width<=Graphics.width)
  words=win.drawn.split(/\s+/).join(' ')
  check("#{edition} wrapped text retains all Vietnamese words including left edge",words==target.split(/\s+/).join(' '))
  check("#{edition} every measured text row fits visible inner width",win.contents.drawn.all?{|x,y,w,h,_,size,measured| x>=0 && x+measured<=win.width-32 && x+w<=win.width-32 })
  check("#{edition} original permanent font not modified",win.contents.font.size==24 && win.contents.font.name=='Default')
  check("#{edition} original dictionary remains unmodified",JSON.parse(File.read(File.join(dir,'translations.json')))[source]==target)
  # A bounded font reduction rather than overflow if only two lines can fit.
  text='Một đoạn hội thoại dài cần được xuống dòng đúng cách để người chơi có thể đọc đầy đủ mọi chữ.'
  layout=TsumigeyaRuntime.fitted_dialogue_layout(text,Bitmap.new,410,2,false)
  check("#{edition} long two-line page adaptively fits using readable reduction",layout[:fits] && layout[:size] && layout[:size]<24 && layout[:size]>=14 && layout[:text].lines.size<=2 && layout[:text].split(/\s+/).join(' ')==text)
  # Simulate an active Android menu writing the new config atomically while
  # the already drawn literal message is still on screen.
  config['fontScale']=0.75;config['wrapWidth']=0.75
  next_config=File.join(dir,'config.next')
  File.write(next_config,JSON.generate(config));File.rename(next_config,File.join(dir,'config.json'))
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  check("#{edition} live font size and word wrap apply to current page without restarting game",win.contents.cleared.size>=1 && win.native_calls==1 && win.contents.drawn.all?{|x,y,w,h,_,size,measured|size<=18 && measured <= ((win.width-36)*0.75).floor} && win.contents.drawn.map{|row|row[4]}.join(' ').split(/\s+/).join(' ')==target.split(/\s+/).join(' '))
  # Already localized Data without any dictionary key still receives
  # screen-safe layout when its text unambiguously contains Vietnamese.
  local_text='Đây là một lời thoại Việt hóa được lưu trong Data của game, không còn khóa tiếng Anh để tra từ điển.'
  $game_temp.message_text=edition=='XP' ? local_text : nil
  $game_message.texts=edition=='XP' ? [] : [local_text]
  localized=Window_Message.new;edition=='VX Ace' ? localized.process_all_text : localized.start_message
  check("#{edition} localized native Data without a dictionary also stays onscreen",localized.x>=0 && localized.x+localized.width<=640 && localized.drawn.split(/\s+/).join(' ')==local_text)
  # User can disable wrapping without changing window positions; original
  # mode bypasses translation-specific geometry.
  cfg=TsumigeyaRuntime.instance_variable_get(:@config)
  cfg['displayMode']='original'
  $game_temp.message_text=edition=='XP' ? source : nil;$game_message.texts=source.split("\n")
  native=Window_Message.new;edition=='VX Ace' ? native.process_all_text : native.start_message
  check("#{edition} original mode does not clamp custom window",native.x<0 && native.width>640)
end
