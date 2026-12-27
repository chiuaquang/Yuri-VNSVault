# encoding: UTF-8
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect; end
class Bitmap
  def draw_text(*args);end
  def text_size(t);nil;end
end
module Graphics
  def self.update;:frame;end
end
class Game_Message
  attr_accessor :texts
  def initialize;@texts=[];end
  def clear;@texts=[];end
  def has_text?;!@texts.empty?;end
end
class Window_Base; end
class Window_Message < Window_Base
  attr_reader :drawn,:updates
  def initialize;@contents_showing=false;@text=nil;@updates=0;@drawn=[];end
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
  end
end
