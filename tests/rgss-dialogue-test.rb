# encoding: UTF-8
# Synthetic stock RGSS3 all_text path plus the actual alias shape used by
# custom message-log plugins. No commercial game scripts or dialogue.
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect; end
Size=Struct.new(:width,:height)
class Bitmap
  attr_reader :drawn,:cleared
  def initialize;@drawn=[];@cleared=[];end
  def width;400;end
  def height;96;end
  def draw_text(*args);@drawn<<args[-1];end
  def text_size(t);Size.new(t.size*8,24);end
  def clear_rect(*args);@cleared<<args;end
end
module Graphics
  def self.update;:frame;end
  def self.width;544;end
  def self.height;416;end
end
class Game_Message
  attr_accessor :texts
  def initialize;clear;end
  def add(t);@texts<<t;end
  def clear;@texts=[];end
  def has_text?;!@texts.empty?;end
  def choice?;false;end
  def num_input?;false;end
  def item_choice?;false;end
  def all_text;@texts.inject(''){|r,t|r+t+"\n"};end
end
Command=Struct.new(:code,:parameters)
class Game_Interpreter
  attr_reader :calls
  def initialize(list);@list=list;@index=0;@calls=0;end
  def execute_command;@calls+=1; true;end
  def next_command;@index+=1;end
end
class Window_Base; end
class Window_Message < Window_Base
  attr_reader :drawn,:log,:renderer_calls,:contents
  def initialize;@contents=Bitmap.new;@drawn='';@log=[];@renderer_calls=0;end
  def x;20;end
  def y;280;end
  def padding;12;end
  def new_line_x;112;end
  def line_height;24;end
  def visible;true;end
  def disposed?;false;end
  def convert_escape_characters(t);t.gsub('[name]','Hero').gsub(/\\C\[(\d+)\]/) { "\x1bC[#{$1}]" };end
  def new_page(text,pos);pos.merge!(x:new_line_x,y:0,height:line_height);end
  def need_new_page?(text,pos);pos[:y]+pos[:height]>contents.height;end
  def process_new_line(text,pos);pos[:y]+=line_height;end
  def input_pause;end
  def process_all_text
    @renderer_calls+=1
    text=convert_escape_characters($game_message.all_text)
    new_page(text,{})
    @drawn << text.slice!(0,1) until text.empty?
  end
  alias custom_log_process_all_text process_all_text
  def process_all_text
    @log << convert_escape_characters($game_message.all_text)
    custom_log_process_all_text
  end
  def start
    @fiber=Fiber.new {process_all_text;Fiber.yield;$game_message.clear}
    @fiber.resume
  end
  def resume;@fiber.resume;end
end
$game_message=Game_Message.new
def tick
  TsumigeyaRuntime.instance_variable_set(:@last,0)
  Graphics.update
end
def check(label,condition)
  raise "FAIL #{label}" unless condition
  puts "PASS #{label}"
end
def reply(dir,values)
  File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>values}))
end
def caption(dir);JSON.parse(File.read(File.join(dir,'caption.json')));end
Dir.mktmpdir do |dir|
  FileUtils.cp(File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__),File.join(dir,'rgss.rb'))
  File.write(File.join(dir,'config.json'),JSON.generate({'identity'=>'test','edition'=>'VX Ace','sourceLanguage'=>'en','targetLanguage'=>'vi','translation'=>true,'live'=>true,'auto'=>false,'cheats'=>false,'displayMode'=>'translated'}))
  File.write(File.join(dir,'translations.json'),JSON.generate({'Hello [name]'=>'Chào [name]','Second sentence'=>'Câu thứ hai'}))
  load File.join(dir,'rgss.rb')
  tick
  # Prefetch happens before text is displayed and never executes or edits
  # the event's script/comment/metadata commands.
  list=[Command.new(355,['dangerous_script()']),Command.new(108,['Internal comment']),Command.new(101,['FaceAsset',0]),Command.new(401,['Upcoming dialogue']),Command.new(102,[['Choose a path','Keep walking']])]
  interpreter=Game_Interpreter.new(list)
  check('Interpreter result unchanged and command executes once',interpreter.execute_command==true&&interpreter.calls==1)
  check('Only visible future text is queued, no code or asset names',JSON.parse(File.read(File.join(dir,'prefetch.json')))==['Upcoming dialogue','Choose a path','Keep walking'])
  check('Original event strings unchanged',list[3].parameters==['Upcoming dialogue'])
  reply(dir,{'Upcoming dialogue'=>'Lời thoại sắp tới','Choose a path'=>'Chọn đường đi'})
  tick
  $game_message.add('Upcoming dialogue')
  check('Queued message is prioritized before renderer starts',JSON.parse(File.read(File.join(dir,'current.json')))==['Upcoming dialogue'])
  win=Window_Message.new;win.start
  check('Prefetched translation renders instantly in native text box',win.drawn=="Lời thoại sắp tới\n"&&!caption(dir)['active'])
  win.resume
  $game_message.add('Hello [name]');$game_message.add('Second sentence')
  win=Window_Message.new;win.start
  check('Actual all_text alias chain displays full translated lines, not char fragments',win.drawn=="Chào Hero\nCâu thứ hai\n"&&win.log==[win.drawn]&&win.renderer_calls==1)
  check('Raw game message left intact',$game_message.texts==['Hello [name]','Second sentence'])
  check('Cached translation never draws duplicate caption',!caption(dir)['active'])
  win.resume
  File.write(File.join(dir,'translations.json'),JSON.generate({"Saved first paragraph\nSaved second paragraph"=>"Đoạn đầu\nĐoạn sau"}));tick
  $game_message.add('Saved first paragraph');$game_message.add('Saved second paragraph')
  check('Cached whole paragraph prioritized without enqueuing constituent lines',JSON.parse(File.read(File.join(dir,'current.json')))==["Saved first paragraph\nSaved second paragraph"])
  win=Window_Message.new;win.start
  check('Saved paragraph rendered immediately with native line breaks',win.drawn=="Đoạn đầu\nĐoạn sau\n"&&!caption(dir)['active'])
  win.resume;tick
  missing=JSON.parse(File.read(File.join(dir,'missing.json')))
  check('Saved paragraph does not produce missing translation requests',!missing.include?('Saved first paragraph')&&!missing.include?('Saved second paragraph'))
  long='Đây là một đoạn văn tiếng Việt dài hơn chiều rộng hộp thoại và cần tự động xuống dòng đúng giới hạn'
  File.write(File.join(dir,'translations.json'),JSON.generate({'Long translation'=>long,'Control wrapping'=>"\\C[1]#{long}"}));tick
  $game_message.add('Long translation')
  win=Window_Message.new;win.start
  lines=win.drawn.lines.map(&:chomp)
  check('Native translated dialogue wraps measured words within face-safe width',lines.size>1&&lines.all?{|line|win.contents.text_size(line).width<=284}&&lines.join(' ')==long)
  check('Wrap is render-only and original dictionary unchanged',$game_message.texts==['Long translation']&&JSON.parse(File.read(File.join(dir,'translations.json')))['Long translation']==long)
  win.resume
  $game_message.add(long)
  exported=Window_Message.new;exported.start
  check('VX Ace pretranslated native Data wraps before glyph layout',exported.drawn.lines.size>1 && exported.drawn.lines.map(&:chomp).join(' ')==long)
  exported.resume
  $game_message.add('Long translation')
  narrow=Window_Message.new
  def narrow.width;340;end
  def narrow.height;120;end
  narrow.start
  narrowed=narrow.drawn.lines.map(&:chomp)
  check('Oversized native contents wrap to narrower visible inner message frame',narrowed.all?{|line|narrow.contents.text_size(line).width<=200}&&narrowed.join(' ')==long)
  narrow.resume
  $game_message.add('\\C[1]Control wrapping')
  File.write(File.join(dir,'translations.json'),JSON.generate({'\\C[1]Control wrapping'=>"\\C[1]#{long}"}));tick
  win=Window_Message.new;win.start
  check('Stock color escape remains intact during native wrapping',win.drawn.scan(/\x1bC\[1\]/).size==1&&win.drawn.lines.size>1&&win.drawn.gsub(/\x1bC\[1\]/,'').lines.map(&:chomp).join(' ')==long)
  win.resume
  $game_message.add('Control wrapping')
  File.write(File.join(dir,'translations.json'),JSON.generate({'Control wrapping'=>long}));tick
  TsumigeyaRuntime.instance_variable_get(:@config)['wordWrap']=false
  win=Window_Message.new;win.start
  check('Disabled word wrap keeps native translated text as one line',win.drawn==long+"\n")
  win.resume
  TsumigeyaRuntime.instance_variable_get(:@config)['wordWrap']=true
  TsumigeyaRuntime.instance_variable_get(:@config)['wrapWidth']=0.5
  custom=TsumigeyaRuntime.wrap_dialogue_text(long,win.contents,284,nil,false)
  check('Custom wrap width uses half of native visible bitmap',custom.lines.map(&:chomp).all?{|line|win.contents.text_size(line).width<=142}&&custom.lines.map(&:chomp).join(' ')==long)
  TsumigeyaRuntime.instance_variable_get(:@config).delete('wrapWidth')
  check('Custom escape sequences remain unchanged',TsumigeyaRuntime.wrap_dialogue_text("\x1bCUSTOM[3]"+long,win.contents,100,nil,true)=="\x1bCUSTOM[3]"+long)
  check('Existing newline and atomic bracket placeholders remain intact',TsumigeyaRuntime.wrap_dialogue_text("Hello\n[BRAVE] is an example",win.contents,100,nil,true).include?("Hello\n[BRAVE]"))
  $game_message.add('Waiting sentence')
  win=Window_Message.new;win.start
  current=JSON.parse(File.read(File.join(dir,'current.json')))
  check('Current original captured before first glyph and pending caption has face-safe geometry',current==['Waiting sentence']&&win.drawn.empty?&&caption(dir)['pending']&&caption(dir)['x']==144&&caption(dir)['width']==288)
  reply(dir,{'Waiting sentence'=>'Đã dịch ngay'});tick;win.resume
  check('Fast reply within message fiber substitutes in actual text box without replay',win.drawn=="Đã dịch ngay\n"&&win.renderer_calls==1&&!caption(dir)['active'])
  win.resume
  check('Clear removes current priority and caption immediately',JSON.parse(File.read(File.join(dir,'current.json'))).empty?&&!caption(dir)['active'])
  $game_message.add('First new line');$game_message.add('Second new line')
  win=Window_Message.new;win.start
  reply(dir,{'First new line'=>'Dòng thứ nhất'});tick;win.resume
  check('Partial fast response remains pending while second line is translating',win.drawn.empty?&&caption(dir)['pending'])
  reply(dir,{'First new line'=>'Dòng thứ nhất','Second new line'=>'Dòng thứ hai'});tick;win.resume
  check('All current lines resolve without full dictionary persistence',win.drawn=="Dòng thứ nhất\nDòng thứ hai\n")
  win.resume
  File.write(File.join(dir,'translations.json'),JSON.generate({'Reviewed text'=>'Bản đã sửa'}));tick
  reply(dir,{'Reviewed text'=>'Bản máy cũ'})
  $game_message.add('Reviewed text');win=Window_Message.new;win.start
  check('Reviewed durable result wins over an old fast response',win.drawn=="Bản đã sửa\n")
  win.resume
  $game_message.add('Slow but valid response')
  win=Window_Message.new;win.start;sleep 1.7;win.resume
  check('Normal provider delay beyond old 1.6 second limit does not draw English',win.drawn.empty?)
  reply(dir,{'Slow but valid response'=>'Đã có bản dịch'});tick;win.resume
  check('Delayed reply appears in native dialogue without English flash',win.drawn=="Đã có bản dịch\n"&&win.renderer_calls==1)
  win.resume
  MapEvent=Struct.new(:x,:y)
  near=MapEvent.new(1,1);near.instance_variable_set(:@list,[Command.new(355,['bad_code()']),Command.new(401,['Nearby dialogue'])])
  far=MapEvent.new(100,100);far.instance_variable_set(:@list,[Command.new(401,['Far away dialogue'])])
  $game_map=Struct.new(:events,:map_id).new({1=>near,2=>far},2)
  $game_player=Struct.new(:x,:y).new(0,0)
  tick
  ahead=JSON.parse(File.read(File.join(dir,'prefetch.json')))
  check('Nearby loaded map dialogue is queued before interacting, not far or script',ahead.include?('Nearby dialogue')&&!ahead.include?('Far away dialogue')&&!ahead.include?('bad_code()'))
  $game_map=nil;$game_player=nil
  # Test timeout fallback using a short synthetic deadline, not production wait.
  def TsumigeyaRuntime.live_wait_seconds;0.05;end
  # Import/saved dictionary can arrive without an IPC response.
  def TsumigeyaRuntime.live_wait_seconds;2.0;end
  $game_message.add('Imported while pending')
  win=Window_Message.new;win.start
  File.write(File.join(dir,'translations.json'),JSON.generate({'Imported while pending'=>'Đã nhập bản dịch'}))
  TsumigeyaRuntime.instance_variable_set(:@waiting_dictionary_check,nil)
  tick;win.resume
  check('Saved dictionary is checked even while dialogue waits, without a fast response',win.drawn=="Đã nhập bản dịch\n"&&win.renderer_calls==1)
  win.resume
  def TsumigeyaRuntime.live_wait_seconds;0.05;end
  $game_message.add('Late plain sentence')
  win=Window_Message.new;win.start;sleep 0.08;win.resume
  check('Bounded wait returns original when provider is late',win.drawn=="Late plain sentence\n"&&caption(dir)['pending'])
  reply(dir,{'Late plain sentence'=>'Đã dịch muộn'});tick
  check('Late plain page redraw replaces only text-area pixels, no event replay',win.contents.drawn==['Đã dịch muộn']&&win.contents.cleared==[[112,0,288,96]]&&win.renderer_calls==1&&!caption(dir)['active'])
  win.resume
  $game_message.add('[Student] The answer is here.')
  win=Window_Message.new;win.start;sleep 0.08;win.resume
  File.write(File.join(dir,'translations.json'),JSON.generate({'[Student] The answer is here.'=>'[Student] Câu trả lời đây.'}));tick
  check('Literal bracketed speaker survives saved late native redraw',win.contents.drawn==['[Student] Câu trả lời đây.']&&win.renderer_calls==1&&!caption(dir)['active'])
  File.write(File.join(dir,'translations.json'),JSON.generate({'[Student] The answer is here.'=>'[Student] Câu trả lời mới.'}));tick
  check('Saved revision redraws same active page without replaying the renderer',win.contents.drawn.last=='[Student] Câu trả lời mới.'&&win.contents.cleared.size==2&&win.renderer_calls==1)
  win.resume
  $game_message.add('Hello [name] late')
  win=Window_Message.new;win.start;sleep 0.08;win.resume
  reply(dir,{'Hello [name] late'=>'Chào [name] nhé'});tick
  check('Expanded custom placeholder is not re-evaluated during late redraw',win.drawn=="Hello Hero late\n"&&win.contents.cleared.empty?&&win.renderer_calls==1)
  win.resume
  $game_message.add('\\C[1]Late controlled sentence')
  win=Window_Message.new;win.start;sleep 0.08;win.resume
  reply(dir,{'\\C[1]Late controlled sentence'=>'\\C[1]Câu có màu'});tick
  data=caption(dir)
  check('Late controlled text never covers the original box or replays controls',!data['active']&&!data['pending']&&data['translated']==''&&win.contents.cleared.empty?&&win.renderer_calls==1)
  win.new_page('',{});tick
  check('Page turn clears stale caption',!caption(dir)['active'])
  win.resume
  check('Game clear hides caption after choice/event navigation',!caption(dir)['active'])
  # Full-game auto without live mode still predicts map event text, so the
  # background queue can prioritize it before the window opens.
  cfg=JSON.parse(File.read(File.join(dir,'config.json')))
  cfg['live']=false;cfg['auto']=true;cfg['translation']=true;cfg['displayMode']='translated'
  File.write(File.join(dir,'config.json'),JSON.generate(cfg));tick
  TsumigeyaRuntime.instance_variable_set(:@prefetch_time,nil)
  TsumigeyaRuntime.instance_variable_set(:@prefetch_position,nil)
  future=Game_Interpreter.new([Command.new(401,['Automatic upcoming sentence'])])
  future.execute_command
  check('Automatic-only translation asks for upcoming event dialogue',JSON.parse(File.read(File.join(dir,'prefetch.json'))).include?('Automatic upcoming sentence'))

end
