# encoding: UTF-8
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect; end
Size=Struct.new(:width,:height)
class Bitmap
  def draw_text(*args);end
  def text_size(t);Size.new(t.size*8,24);end
  def width;120;end
  def height;128;end
end
module Graphics
  def self.update;:frame;end
end
class Game_Message
  attr_accessor :texts
  def face_name;"";end
  def initialize;@texts=[];end
  def clear;@texts=[];end
  def has_text?;!@texts.empty?;end
end
class Window_Base; end
class Window_Message < Window_Base
  attr_reader :drawn,:updates,:contents
  def initialize;@contents_showing=false;@text=nil;@updates=0;@drawn=[];@contents=Bitmap.new;end
  def openness;0;end
  def update;@updates+=1;start_message;end
  def start_message
    @drawn << ($game_temp.message_text || $game_message.texts.join("\n"))
    @contents_showing=true;@text="visible"
  end
end
def check(label,condition);raise "FAIL #{label}" unless condition;puts "PASS #{label}";end
$game_temp=Struct.new(:message_text).new
$game_message=Game_Message.new
Dir.mktmpdir do |dir|
  FileUtils.cp(File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__),File.join(dir,'rgss.rb'))
  File.write(File.join(dir,'config.json'),JSON.generate({'identity'=>'test','edition'=>'XP','sourceLanguage'=>'en','targetLanguage'=>'vi','translation'=>true,'live'=>true,'auto'=>false,'cheats'=>false,'displayMode'=>'translated'}))
  File.write(File.join(dir,'translations.json'),'{}')
  load File.join(dir,'rgss.rb')
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  %w[XP VX].each do |edition|
    TsumigeyaRuntime.instance_variable_get(:@config)['edition']=edition
    line="Hello #{edition} player"
    $game_temp.message_text=edition=='XP' ? line : nil
    $game_message.texts=edition=='VX' ? [line] : []
    window=Window_Message.new
    window.update
    check("#{edition} idle window waits without drawing English",window.updates==0&&window.drawn.empty?)
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{line=>"Xin chào #{edition}"}}))
    window.update
    check("#{edition} opens native dialogue with translation",window.updates==1&&window.drawn==["Xin chào #{edition}"])
    window.update
    check("#{edition} visible window not blocked",window.updates==2)
    long_source="Additional #{edition} line"
    long_translation="Bản dịch dài vừa đủ xuống nhiều hàng"
    File.write(File.join(dir,'translations.json'),JSON.generate({long_source=>long_translation}))
    TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil)
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    $game_temp.message_text=edition=='XP' ? long_source : nil
    $game_message.texts=edition=='VX' ? [long_source] : []
    wrapped=Window_Message.new;wrapped.update
    output=wrapped.drawn.first
    check("#{edition} translated words wrap within visible page",output&&output.lines.size>1&&output.lines.map(&:chomp).join(' ')==long_translation&&output.lines.all?{|t|wrapped.contents.text_size(t.chomp).width<=112})
    check("#{edition} dictionary remains original unwrapped content",JSON.parse(File.read(File.join(dir,'translations.json')))[long_source]==long_translation)
    too_tall=('rất dài '*40).strip
    check("#{edition} no overflow injected when new page cannot be guaranteed",TsumigeyaRuntime.legacy_wrapped(wrapped,'different',too_tall)==too_tall)

  end
end
