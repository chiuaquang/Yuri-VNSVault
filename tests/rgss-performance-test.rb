# encoding: UTF-8
# Host-side fixture uses the actual Graphics.update / Bitmap.draw_text /
# Window_Message.start_message hooks; never runs commercial game code.
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect
  attr_reader :x,:y,:width,:height
  def initialize(x,y,w,h);@x,@y,@width,@height=x,y,w,h;end
end
class Font
  attr_accessor :name,:size,:bold,:italic,:shadow,:outline
  def initialize;@name='Default';@size=16;@bold=@italic=@shadow=@outline=false;end
  def self.exist?(name);true;end
end
class Bitmap
  attr_reader :width,:height,:drawn,:cleared,:measured
  attr_accessor :font
  def initialize(w=480,h=192);@width,@height=w,h;@font=Font.new;@drawn=[];@cleared=[];@measured=0;end
  def draw_text(*args);@drawn<<args;end
  def text_size(t);@measured+=1;Rect.new(0,0,t.length*@font.size/2,@font.size+4);end
  def clear;@drawn=[];end
  def clear_rect(*args);@cleared<<args;end
  def disposed?;false;end
end
module Graphics
  def self.update;:frame;end
  def self.width;640;end
  def self.height;480;end
end
class Game_Message
  attr_accessor :texts
  def initialize;@texts=[];end
  def clear;@texts=[];end
  def has_text?;!@texts.empty?;end
  def face_name;"";end
end
class Window_Base;end
class Window_Message < Window_Base
  attr_reader :drawn,:updates,:contents
  def initialize;@contents_showing=false;@text=nil;@updates=0;@drawn=[];@contents=Bitmap.new;end
  def openness;@contents_showing ? 255 : 0;end
  def pause;@contents_showing;end
  def visible;true;end
  def disposed?;false;end
  def x;0;end
  def y;250;end
  def update;@updates+=1;start_message unless @contents_showing;end
  def start_message;@drawn << $game_message.texts.join("\n");@contents_showing=true;@text=nil;end
end
class Scene_Map;end
$scene=Scene_Map.new
$game_message=Game_Message.new
def clock;Process.clock_gettime(Process::CLOCK_MONOTONIC);end
def check(label,condition);raise "FAIL #{label}" unless condition;puts "PASS #{label}";end
def tick;TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update;end
def write_json(dir,name,rows)
  file=File.join(dir,name);temp=file+'.tmp';File.write(temp,JSON.generate(rows));File.rename(temp,file)
end
bench_only=ENV['BENCH_ONLY']=='1'
Dir.mktmpdir do |dir|
  source=ENV['YURI_RGSS_SOURCE'] || File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__)
  FileUtils.cp(source,File.join(dir,'rgss.rb'))
  write_json(dir,'config.json',{'identity'=>'perf','edition'=>'VX','sourceLanguage'=>'en','targetLanguage'=>'vi','translation'=>true,'live'=>false,'auto'=>false,'cheats'=>false,'displayMode'=>'translated'})
  rows={}
  16430.times { |i| rows["Visible English dialogue number #{i}"]="Lời thoại tiếng Việt số #{i}" }
  rows['Open the door']='Mở cửa'
  rows['Known town']='Thị trấn'
  rows['  Padded dialogue  ']='  Lời thoại  '
  rows['Code \C[1] remains']='Mã \C[1] giữ nguyên'
  rows["Cat says hello\nSave the game?"]="Mèo chào bạn\nLưu game?"
  rows["Choice with newline\r\nNext line"]="Lựa chọn\r\nDòng tiếp"
  rows["One trailing line"]="Một dòng"
  rows['Invalid \C[1]']="Không giữ mã"
  rows["Ambiguous\rOne"]="Một\rA"
  rows["Ambiguous\r\nOne"]="Hai\r\nA"

  write_json(dir,'translations.json',rows)
  load File.join(dir,'rgss.rb')
  tick
  $game_message.texts=['Open the door']
  known=Window_Message.new;known.update
  check('16434-row dictionary available on initial native VX message',known.drawn==['Mở cửa'])
  check('Saved padding alias is intact',TsumigeyaRuntime.dictionary_value('Padded dialogue')=='Lời thoại')
  check('Already translated CRLF page uses saved LF without changing native breaks',
    TsumigeyaRuntime.resolve_dialogue("Cat says hello\r\nSave the game?")==["Mèo chào bạn\r\nLưu game?",true])
  check('Native final newline is preserved when dictionary stores only sentence',
    TsumigeyaRuntime.resolve_dialogue("One trailing line\r\n")==["Một dòng\r\n",true])
  check('Saved CRLF matches runtime LF',TsumigeyaRuntime.dictionary_value("Choice with newline\nNext line")=="Lựa chọn\nDòng tiếp")
  check('Conflicting layout variants are not guessed',TsumigeyaRuntime.dictionary_value("Ambiguous\nOne").nil?)
  check('Invalid saved control token is still rejected',TsumigeyaRuntime.dictionary_value('Invalid \C[1]').nil?)
  $game_message.texts=["Cat says hello","Save the game?"]
  page=Window_Message.new;page.update
  check('Already saved cat-page text is translated on its first native VX draw',page.drawn==["Mèo chào bạn\nLưu game?"])

  started=clock
  iterations=(ENV["LOOKUPS"] || "20000").to_i
  iterations.times { TsumigeyaRuntime.dictionary_value('Code \C[1] remains');TsumigeyaRuntime.dictionary_value('New visible line') }
  puts format('BENCH %d repeated guarded dictionary lookups %.3f ms',iterations*2,(clock-started)*1000)
  bitmap=Bitmap.new
  started=clock
  200.times do
    bitmap.clear
    bitmap.draw_text(0,0,200,24,'Known town')
    bitmap.draw_text(0,24,200,24,'New visible line')
  end
  puts format('BENCH 400 native bitmap draws %.3f ms (%d native measurements)',(clock-started)*1000,bitmap.measured)
  check('Repeated visible bitmap draws keep exact translation',bitmap.drawn.first[4]=='Thị trấn')
  check('A new font size invalidates glyph dimension cache',begin
    count=bitmap.measured;bitmap.font.size=19;bitmap.clear;bitmap.draw_text(0,0,200,24,'Known town');bitmap.measured>count
  end)
  revised=rows.merge('Open the door'=>'Mở cửa đã sửa','New saved dialogue'=>'Đoạn mới đã dịch')
  write_json(dir,'translations.json',revised)
  started=clock;tick
  puts format('BENCH hot durable 16435-row reload initial Graphics.update %.3f ms',(clock-started)*1000)
  if bench_only
    puts "BENCH old dictionary active after reload: #{TsumigeyaRuntime.dictionary_value('Open the door')=='Mở cửa'}"
    next
  end
  check('Large update stages alias index but exact reviewed correction is immediately available',TsumigeyaRuntime.instance_variable_get(:@dict_stage) && TsumigeyaRuntime.dictionary_value('Open the door')=='Mở cửa đã sửa')
  check('Fresh saved exact row available before staged index finishes',TsumigeyaRuntime.dictionary_value('New saved dialogue')=='Đoạn mới đã dịch')
  $game_message.texts=['New saved dialogue']
  staged=Window_Message.new;staged.update
  check('Saved row inside staging snapshot displays translated on first render',staged.drawn==['Đoạn mới đã dịch'])
  $game_message.texts=['Fresh current dialogue']
  current=Window_Message.new;current.update
  check('Unresolved VX queue starts native message immediately while index is building',current.drawn==['Fresh current dialogue'] && current.updates==1)
  write_json(dir,'dialogue-response.json',{'source'=>'en','target'=>'vi','translations'=>{'Fresh current dialogue'=>'Lời thoại mới','Next unvisited map line'=>'Câu bản đồ tiếp theo'}})
  # Do not force the slow 4 Hz background tick. The real native frame path
  # should consume the immediate response before it completes a large index.
  TsumigeyaRuntime.instance_variable_set(:@last,Time.now.to_f)
  TsumigeyaRuntime.instance_variable_set(:@foreground_poll_at,nil)
  Graphics.update
  check('Tiny foreground reply updates native page before large index finishes',current.contents.drawn.last[4]=='Lời thoại mới' && current.contents.cleared.size==1 && TsumigeyaRuntime.instance_variable_get(:@dict_stage))
  current.update;check('Native input/update remains unblocked',current.updates==2)
  frames=0;longest=0.0;started=clock
  while TsumigeyaRuntime.instance_variable_get(:@dict_stage) && frames<1000
    t=clock;Graphics.update;longest=[longest,clock-t].max;frames+=1
  end
  puts format('BENCH staged index %d frame callbacks / %.3f ms cumulative / %.3f ms longest host frame',frames,(clock-started)*1000,longest*1000)
  check('New full snapshot becomes active after bounded frame steps',frames>1 && frames<1000 && TsumigeyaRuntime.dictionary_value('Open the door')=='Mở cửa đã sửa')
  # Provider may publish a completely different reply before a map transition.
  write_json(dir,'dialogue-response.json',{'source'=>'en','target'=>'vi','translations'=>{'Another event'=>'Sự kiện khác'}})
  TsumigeyaRuntime.reload_current_response
  check('Foreground reply preserved across durable snapshot swap',TsumigeyaRuntime.dictionary_value('Fresh current dialogue')=='Lời thoại mới')
  $game_message.texts=['Next unvisited map line'];next_window=Window_Message.new;next_window.update
  check('Prefetched row survives transition and first native render is Vietnamese',next_window.drawn==['Câu bản đồ tiếp theo'])
  check('Cached negative lookup invalidates after revised dictionary',TsumigeyaRuntime.dictionary_value('New saved dialogue')=='Đoạn mới đã dịch')
  check('No stale bitmap measurement loop on repeated rows',bitmap.measured<30)
  # No new disk write when exact foreground key list is unchanged.
  TsumigeyaRuntime.publish_current(['Fresh current dialogue'])
  stat=File.stat(File.join(dir,'current.json')).ino
  TsumigeyaRuntime.publish_current(['Fresh current dialogue'])
  check('Identical foreground queue not rewritten to disk',File.stat(File.join(dir,'current.json')).ino==stat)
  response_path=File.join(dir,'dialogue-response.json')
  write_json(dir,'dialogue-response.json',{'source'=>'en','target'=>'vi','translations'=>{'Same size one'=>'Câu một'}})
  TsumigeyaRuntime.reload_current_response
  old_stat=File.stat(response_path)
  write_json(dir,'dialogue-response.json',{'source'=>'en','target'=>'vi','translations'=>{'Same size two'=>'Câu hai'}})
  File.utime(old_stat.atime,old_stat.mtime,response_path)
  TsumigeyaRuntime.reload_current_response
  check('Atomic same-size and same-time response is not missed',TsumigeyaRuntime.dictionary_value('Same size two')=='Câu hai')

end
