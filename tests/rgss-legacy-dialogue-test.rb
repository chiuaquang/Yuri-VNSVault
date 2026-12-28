# encoding: UTF-8
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect; end
Size=Struct.new(:width,:height)
class Bitmap
  attr_reader :drawn,:cleared
  def initialize;@drawn=[];@cleared=[];end
  def draw_text(*args);@drawn<<args[-1];end
  def clear_rect(*args);@cleared<<args;end
  def text_size(t);Size.new(t.size*8,24);end
  def width;120;end
  def height;128;end
end
module Graphics
  def self.update;:frame;end
  def self.width;640;end
  def self.height;480;end
end
class Game_Message
  attr_accessor :texts
  def face_name;"";end
  def initialize;@texts=[];end
  def clear;@texts=[];end
  def has_text?;!@texts.empty?;end
end
LegacyCommand=Struct.new(:code,:parameters)
class Game_Interpreter
  attr_reader :calls,:list
  def initialize;@calls=0;end
  def setup(list,event_id=0);@list=list;@index=0;:setup_result;end
  def execute_command;@calls+=1;true;end
end
class Window_Base; end
class Window_Message < Window_Base
  attr_reader :drawn,:updates,:contents
  def initialize;@contents_showing=false;@text=nil;@updates=0;@drawn=[];@contents=Bitmap.new;end
  def openness;@contents_showing ? 255 : 0;end
  def pause;@contents_showing;end
  def visible;true;end
  def disposed?;false;end
  def x;0;end
  def y;320;end
  def update;@updates+=1;start_message unless @contents_showing;end
  def start_message
    @drawn << ($game_temp.message_text || $game_message.texts.join("\n"))
    @contents_showing=true;@text=nil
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
    primary=Game_Interpreter.new
    $game_system=Struct.new(:map_interpreter).new(primary)
    $game_map=Struct.new(:interpreter,:map_id).new(primary,1)
    $data_common_events=[nil,Struct.new(:list).new([LegacyCommand.new(401,["Shared #{edition} dialogue"]),LegacyCommand.new(355,['secret_script()'])])]
    upcoming=[LegacyCommand.new(117,[1]),LegacyCommand.new(401,["Upcoming #{edition} dialogue"]),LegacyCommand.new(102,[["Continue #{edition}"]]),LegacyCommand.new(355,['skip_code()'])]
    check("#{edition} setup preserves original result, prepares dialogue before executing any event",primary.setup(upcoming)==:setup_result && primary.calls==0)
    early_keys=JSON.parse(File.read(File.join(dir,'prefetch.json')))
    check("#{edition} main event and loaded common event dialogue predicted, no script",early_keys.first(3)==["Shared #{edition} dialogue","Upcoming #{edition} dialogue","Continue #{edition}"])
    secondary=Game_Interpreter.new
    secondary.setup([LegacyCommand.new(401,["Parallel #{edition} event"])])
    secondary.execute_command
    check("#{edition} parallel event cannot replace active foreground prediction",JSON.parse(File.read(File.join(dir,'prefetch.json')))==early_keys && secondary.calls==1 && primary.calls==0)
    check("#{edition} prefetch does not change original commands",upcoming[0].parameters==[1] && upcoming[1].parameters==["Upcoming #{edition} dialogue"])
    $game_system=$game_map=$data_common_events=nil
    line="Hello #{edition} player"
    $game_temp.message_text=edition=='XP' ? line : nil
    $game_message.texts=edition=='VX' ? [line] : []
    window=Window_Message.new
    window.update
    check("#{edition} missing translation opens native original immediately",window.updates==1 && window.drawn==[line])
    check("#{edition} missing translation is queued to foreground provider",JSON.parse(File.read(File.join(dir,'current.json')))==[line])
    80.times { window.update }
    check("#{edition} native updates continue without provider response",window.updates==81 && window.drawn==[line])
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{line=>"Xin chào #{edition}"}}))
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} late response redraws safe complete original once",window.contents.drawn==["Xin chào #{edition}"] && window.contents.cleared.size==1 && window.drawn==[line])
    TsumigeyaRuntime.instance_variable_set(:@last_caption,Time.now.to_f-2)
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} finished translation does not revive stale pending indicator",!JSON.parse(File.read(File.join(dir,'caption.json')))['pending'] && window.contents.cleared.size==1)
    window.update
    check("#{edition} visible window not blocked",window.updates==82)
    # A foreground response already delivered before showing a page is applied
    # at the native render boundary even with a previously unchanged file stat.
    ready="Ready #{edition}"
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{ready=>"Sẵn sàng #{edition}"}}))
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    $game_temp.message_text=edition=='XP' ? ready : nil
    $game_message.texts=edition=='VX' ? [ready] : []
    immediate=Window_Message.new;immediate.update
    check("#{edition} already-delivered response applied on first draw",immediate.drawn==["Sẵn sàng #{edition}"] && immediate.updates==1)
    choice_source="Pick #{edition} option"
    $game_temp.message_text=edition=='XP' ? choice_source : nil
    $game_message.texts=edition=='VX' ? [choice_source] : []
    choice_game=edition=='XP' ? $game_temp : $game_message
    def choice_game.choice_max;1;end
    choice=Window_Message.new;choice.update
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{choice_source=>"Chọn #{edition}"}}))
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    10.times { choice.update }
    check("#{edition} choices are not held or late-repainted, native update runs once per frame",choice.drawn==[choice_source] && choice.contents.cleared.empty? && choice.updates==11)
    def choice_game.choice_max;0;end
    if edition=='VX'
      typing_source='Not yet paused in VX'
      $game_message.texts=[typing_source]
      typing=Window_Message.new;typing.update
      typing.instance_variable_set(:@text,'remaining')
      File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{typing_source=>'Đang đọc'}}))
      TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
      check('VX late response does not rewind partially revealed page',typing.contents.cleared.empty? && typing.updates==1)
      typing.instance_variable_set(:@text,nil)
      TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
      check('VX completion transition repaints once without another native start',typing.contents.drawn==['Đang đọc'] && typing.contents.cleared.size==1 && typing.drawn==[typing_source])
    end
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

    # Native exported Data may already contain Vietnamese. It has no new
    # translation to substitute, but must still be measured and wrapped.
    $game_temp.message_text=edition=='XP' ? long_translation : nil
    $game_message.texts=edition=='VX' ? [long_translation] : []
    exported=Window_Message.new;exported.update
    check("#{edition} pretranslated native Data wraps at first draw",exported.drawn.first.lines.size>1 && exported.drawn.first.lines.map(&:chomp).join(' ')==long_translation)
    check("#{edition} pretranslated native page is complete without another provider call",TsumigeyaRuntime.resolve_dialogue(long_translation)==[long_translation,true])

    colored_source="\\C[1]#{long_source}"
    colored_translation="\\C[1]#{long_translation}"
    File.write(File.join(dir,'translations.json'),JSON.generate({colored_source=>colored_translation}))
    TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil)
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    $game_temp.message_text=edition=='XP' ? colored_source : nil
    $game_message.texts=edition=='VX' ? [colored_source] : []
    colored=Window_Message.new;colored.update
    rendered=colored.drawn.first
    check("#{edition} stock raw color control wraps within native width",rendered && rendered.lines.size>1 && rendered.scan(/\\C\[1\]/).size==1 && rendered.gsub(/\\C\[1\]/,'').lines.map(&:chomp).join(' ')==long_translation)
    custom="\\CUSTOM[3]#{long_translation}"
    check("#{edition} unknown raw controls never reflowed",TsumigeyaRuntime.legacy_wrapped(colored,'different',custom)==custom)

    binary_source="I'm not ready…".b
    File.write(File.join(dir,'translations.json'),JSON.generate({"I'm not ready…"=>"Tôi chưa sẵn sàng…"}))
    TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil)
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    $game_temp.message_text=edition=='XP' ? binary_source : nil
    $game_message.texts=edition=='VX' ? [binary_source] : []
    bwindow=Window_Message.new;bwindow.update
    check("#{edition} legacy binary UTF-8 matches stored source punctuation",bwindow.drawn.first.to_s.lines.map(&:chomp).join(' ')=="Tôi chưa sẵn sàng…")
    def wrapped.width;120;end
    short='Bản dịch vừa hộp thoại'
    clamped=TsumigeyaRuntime.legacy_wrapped(wrapped,'different',short)
    max=edition=='XP' ? 80 : 84
    check("#{edition} oversized backing bitmap uses visible window minus padding",clamped.lines.size>1 && clamped.lines.map(&:chomp).join(' ')==short && clamped.lines.all?{|part|wrapped.contents.text_size(part.chomp).width<=max})
    saved_source="First paragraph\nSecond paragraph"
    saved_value="Đoạn đầu\nĐoạn sau"
    File.write(File.join(dir,'translations.json'),JSON.generate({saved_source=>saved_value}))
    TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil)
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    $game_temp.message_text=edition=='XP' ? saved_source : nil
    $game_message.texts=edition=='VX' ? saved_source.split("\n") : []
    saved=Window_Message.new;saved.update
    check("#{edition} saved whole paragraph used before per-line fallback",saved.drawn==[saved_value])
    # Users may choose offline play or disable live translation; saved
    # corrections still have to be visible in the actual native renderer.
    TsumigeyaRuntime.instance_variable_get(:@config)['live']=false
    $game_temp.message_text=edition=='XP' ? saved_source : nil
    $game_message.texts=edition=='VX' ? saved_source.split("\n") : []
    saved_only=Window_Message.new;saved_only.update
    check("#{edition} saved translation still shown with live provider disabled",saved_only.drawn==[saved_value] && saved_only.updates==1)
    TsumigeyaRuntime.instance_variable_get(:@config)['live']=true

    # First draw uses saved lines immediately, even though the rest of the
    # page is unresolved. New rows update an active plain page one at a time.
    one="First #{edition}";two="Next #{edition}";three="Last #{edition}"
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{one=>'Đầu'}}))
    $game_temp.message_text=edition=='XP' ? [one,two,three].join("\n") : nil
    $game_message.texts=edition=='VX' ? [one,two,three] : []
    mixed=Window_Message.new;mixed.update
    check("#{edition} partially translated page uses saved target on first draw",mixed.drawn.first=="Đầu\n#{two}\n#{three}")
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{one=>'Đầu',two=>'Tiếp'}}))
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} next translated row repaints immediately without waiting for all rows",mixed.contents.drawn.last(3)==['Đầu','Tiếp',three] && mixed.contents.cleared.size==1)
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{one=>'Đầu',two=>'Tiếp',three=>'Cuối'}}))
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} final row replaces source without restarting event",mixed.contents.drawn.last(3)==['Đầu','Tiếp','Cuối'] && mixed.contents.cleared.size==2 && mixed.updates==1)
    missing="Late #{edition} line"
    $game_temp.message_text=edition=='XP' ? missing : nil
    $game_message.texts=edition=='VX' ? [missing] : []
    before=Window_Message.new;before.update;before.update
    check("#{edition} missing original opens once without any timeout, keeps priority",before.drawn==[missing]&&before.updates==2&&JSON.parse(File.read(File.join(dir,'current.json')))==[missing])
    File.write(File.join(dir,'translations.json'),JSON.generate({missing=>'Đã dịch'}))
    TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil);TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} late saved reply repaints displayed bitmap without starting message again",before.contents.drawn==['Đã dịch']&&before.contents.cleared.size==1&&before.drawn==[missing])
    # Advance before another dictionary revision: do not paint the old page.
    $game_temp.message_text=edition=='XP' ? "Other message" : nil
    $game_message.texts=edition=='VX' ? ["Other message"] : []
    File.write(File.join(dir,'translations.json'),JSON.generate({missing=>'Bản mới'}))
    TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil);TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} stale page is not redrawn after queue changes",before.contents.cleared.size==1)
    # Full dictionary replacements arriving close together are coalesced, but
    # the tiny pair-pinned current response remains available immediately.
    mirror_source="Next #{edition} mirror"
    File.write(File.join(dir,'translations.json'),JSON.generate({mirror_source=>'Bản mới'}))
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} rapid durable snapshot does not rebuild dictionary on each tick",TsumigeyaRuntime.dictionary_value(mirror_source).nil?)
    $game_temp.message_text=edition=='XP' ? mirror_source : nil
    $game_message.texts=edition=='VX' ? [mirror_source] : []
    File.write(File.join(dir,'dialogue-response.json'),JSON.generate({'source'=>'en','target'=>'vi','translations'=>{mirror_source=>'Bản mới'}}))
    mirrored=Window_Message.new;mirrored.update
    check("#{edition} foreground response still opens translated during mirror coalescing",mirrored.drawn==['Bản mới'] && mirrored.updates==1)
    TsumigeyaRuntime.instance_variable_set(:@dict_reload_at,Process.clock_gettime(Process::CLOCK_MONOTONIC)-3)
    TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
    check("#{edition} latest durable dictionary is eventually applied",TsumigeyaRuntime.dictionary_value(mirror_source)=='Bản mới')
    too_tall=('rất dài '*40).strip
    check("#{edition} no overflow injected when new page cannot be guaranteed",TsumigeyaRuntime.legacy_wrapped(wrapped,'different',too_tall)==too_tall)

  end
  Object.send(:remove_const,:Window_Message)
  class Window_Message < Window_Base
    attr_reader :drawn
    def initialize;@drawn=[];@text=nil;end
    def openness;0;end
    def update;start_message;end
    def process_all_text;raise 'VX custom method is not stock Ace fiber';end
    private
    def start_message;@drawn << $game_message.texts.join("\n");end
  end
  TsumigeyaRuntime.instance_variable_get(:@config)['edition']='VX'
  File.write(File.join(dir,'translations.json'),JSON.generate({'Read this sign'=>'Đọc biển này'}))
  TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil);TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  $game_message.texts=['Read this sign'];w=Window_Message.new;w.update
  check('VX custom process_all_text does not suppress private legacy start_message',w.drawn==['Đọc biển này'] && w.private_methods.include?(:start_message))
  $game_message.texts=['Custom unread line'];w=Window_Message.new;w.update
  check('VX custom window missing translation still calls private legacy renderer immediately',w.drawn==['Custom unread line'])
  # Essentials explicitly localizes map/script text before replacing dynamic
  # placeholders. Other categories (e.g. gameplay identifiers) stay intact.
  module MessageTypes
    SCRIPT_TEXTS=24
    EVENT_TEXTS=0
    def self.getFromHash(type,key);key;end
    def self.getFromMapHash(map,key);key;end
  end
  TsumigeyaRuntime.instance_variable_get(:@config)['edition']='XP'
  File.write(File.join(dir,'translations.json'),JSON.generate({'Hello {1}!'=>'Xin chào {1}!','Look here'=>'Nhìn đây'}))
  TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil);TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  check('Essentials XP script message translated before placeholder replacement',MessageTypes.getFromHash(24,'Hello {1}!')=='Xin chào {1}!')
  check('Essentials XP map message uses saved dictionary',MessageTypes.getFromMapHash(3,'Look here')=='Nhìn đây')
  check('Essentials XP unrelated lookup category stays unchanged',MessageTypes.getFromHash(1,'Look here')=='Look here')
  check('RGSS Ruby script lines excluded from capture',!TsumigeyaRuntime.useful_text?('if $game_switches[1]') && !TsumigeyaRuntime.useful_text?('RPG::Actor') && !TsumigeyaRuntime.useful_text?("Hello\n$game_variables[1] = 5"))
  check('RGSS ordinary conditional dialogue and menu labels retained',TsumigeyaRuntime.useful_text?('If you have time, help me.') && TsumigeyaRuntime.useful_text?('End'))
  check('RGSS rejects code-shaped dictionary value',!TsumigeyaRuntime.safe_translation?('Hello there','return true'))
  check('RGSS inline resource paths kept byte-for-byte',TsumigeyaRuntime.safe_translation?('Open Graphics/Pictures/door.png','Mở Graphics/Pictures/door.png') && !TsumigeyaRuntime.safe_translation?('Open Graphics/Pictures/door.png','Mở cửa.png'))
  # Essentials renderer uses neither stock Window_Message nor newline
  # joined message queue. Keep the exact game-side shape, but no game code.
  class Window_AdvancedTextPokemon
    attr_reader :shown
    def text=(value);@shown=value;end
  end
  def pbMessageDisplay(window,message,*args)
    window.text=message
    :rendered
  end
  ECommand=Struct.new(:code,:parameters)
  class Interpreter
    attr_reader :list,:drawn,:calls
    def initialize(rows)
      @list=rows.each_with_index.map { |row,i| ECommand.new(i==0 ? 101 : 401,[row]) }
      @list << ECommand.new(0,[])
      @index=0;@calls=0
    end
    def command_101
      @calls+=1
      message=@list[@index].parameters[0].dup
      while @list[@index+1].code==401
        @index+=1
        row=@list[@index].parameters[0]
        message << ' ' unless row.empty? || message.end_with?(' ')
        message << row
      end
      translated=MessageTypes.getFromMapHash(3,message)
      win=Window_AdvancedTextPokemon.new
      pbMessageDisplay(win,translated)
      @drawn=win.shown
      true
    end
  end
  config=TsumigeyaRuntime.instance_variable_get(:@config)
  config['live']=false;config['auto']=false
  first='Please open the door.';second='Then step inside.'
  tr_first='Hãy mở cánh cửa.';tr_second='Sau đó hãy bước vào.'
  direct='Welcome to the town.'
  translations={first=>tr_first,second=>tr_second,direct=>'Chào mừng đến thị trấn.'}
  File.write(File.join(dir,'translations.json'),JSON.generate(translations))
  TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil)
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  event=Interpreter.new([first,second])
  check('Essentials actual space-joined custom renderer resolves saved individual event rows, no live provider',event.command_101 && event.drawn==tr_first+' '+tr_second && event.calls==1)
  check('Essentials original event list unchanged',event.list.first(2).map { |cmd| cmd.parameters[0] }==[first,second])
  check('Essentials out-of-context text is not guessed by matching substrings',MessageTypes.getFromMapHash(3,first+' '+second)==first+' '+second)
  window=Window_AdvancedTextPokemon.new
  check('Essentials direct visible full-message renderer uses saved dictionary once',pbMessageDisplay(window,direct)==:rendered && window.shown==translations[direct])
  File.write(File.join(dir,'translations.json'),JSON.generate(translations.merge(first+' '+second=>'Bản dịch toàn đoạn đã duyệt.')))
  TsumigeyaRuntime.instance_variable_set(:@dict_mtime,nil)
  TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update
  whole=Interpreter.new([first,second]);whole.command_101
  check('Essentials exact saved full message wins over reconstructed rows',whole.drawn=='Bản dịch toàn đoạn đã duyệt.')

end
