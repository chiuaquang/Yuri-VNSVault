# encoding: UTF-8
require 'tmpdir'
require 'fileutils'
require 'json'
require_relative 'rgss-native-json-fixture'
class Rect
  attr_reader :x,:y,:width,:height
  def initialize(x,y,w,h);@x,@y,@width,@height=x,y,w,h;end
end
class Font
  attr_accessor :size,:name,:shadow,:outline
  def initialize;@size=12;@name='Default';@shadow=false;@outline=false;end
  def self.exist?(_);true;end
end
class Bitmap
  attr_reader :width,:height,:drawn,:cleared,:last_measure_size,:last_measure_font
  attr_accessor :font
  def initialize(w=320,h=200);@width,@height=w,h;@drawn=[];@cleared=[];@font=Font.new;end
  def draw_text(*args);@drawn<<[args.dup,@font.name,@font.size];end
  def text_size(s);@last_measure_size=@font.size;@last_measure_font=@font.name;Rect.new(0,0,s.length*6,14);end
  def clear;@drawn=[];end
  def clear_rect(*args);@cleared<<args;end
  def fill_rect(*args);end
  def disposed?;!!@disposed;end
  def dispose;@disposed=true;end
end
module Graphics
  def self.update;:frame;end
end
module SceneManager
  class << self;attr_accessor :scene;end
end
class Scene_Save;end
class Scene_CustomQuest
  def refresh;raise 'game refresh must never be called';end
end
def check(label,condition);raise "FAIL #{label}" unless condition; puts "PASS #{label}";end
def tick;TsumigeyaRuntime.instance_variable_set(:@last,0);Graphics.update;end
Dir.mktmpdir do |dir|
  FileUtils.cp(File.expand_path('../src/main/assets/tsumigeya-assist/rgss.rb',__dir__),File.join(dir,'rgss.rb'))
  config={'identity'=>'synthetic','edition'=>'VX Ace','sourceLanguage'=>'en','targetLanguage'=>'vi','translation'=>true,'live'=>true,'cheats'=>false,'displayMode'=>'translated','wordWrap'=>true}
  File.write(File.join(dir,'config.json'),JSON.generate(config))
  File.write(File.join(dir,'translations.json'),'{}')
  load File.join(dir,'rgss.rb')
  SceneManager.scene=Scene_CustomQuest.new
  bitmap=Bitmap.new;bitmap.clear
  bitmap.draw_text(0,0,150,24,'Quest status')
  bitmap.draw_text(0,24,150,24,'Quest reward')
  bitmap.draw_text(0,48,150,24,'Protected row')
  bitmap.fill_rect(0,48,90,24,:color)
  bitmap.draw_text(150,0,100,24,27,2)
  stale=Bitmap.new;stale.clear;stale.draw_text(0,0,140,24,'Disposed row');stale.dispose
  tick
  check('Static custom menu text queued ahead of unrelated capture',JSON.parse(File.read(File.join(dir,'prefetch.json'))).first(2)==['Quest status','Quest reward'])
  dict={'Quest status'=>'Trạng thái','Quest reward'=>'Phần thưởng','Protected row'=>'Không được xóa','Disposed row'=>'Không được vẽ','A detailed request for you'=>'Hãy tìm vật phẩm hiếm trong khu rừng','One short row'=>'Một dòng riêng'}
  File.write(File.join(dir,'translations.json'),JSON.generate(dict));tick
  values=bitmap.drawn.map { |a,_| a[4] }
  check('Two separate custom rows repaint in place without game refresh',values.include?('Trạng thái') && values.include?('Phần thưởng') && bitmap.cleared.size==2)
  check('Later overlapping drawing and disposed bitmap never cleared/repainted',!values.include?('Không được xóa') && stale.cleared.empty?)
  check('Numeric value remains numeric; no generic object stringification',values.include?(27))
  check('Native font restored after late rendering',bitmap.font.name=='Default')
  # Direct drawing uses native dimensions. Large actual rectangles wrap;
  # ordinary one-line fields retain height and geometry.
  bitmap.draw_text(200,72,300,100,'A detailed request for you')
  rows=bitmap.drawn.select { |a,_| a[0]==200 && a[1]>=72 }
  check('Translated descriptive text wraps only within a tall measured box',rows.size>=2 && rows.all? { |a,_| a[2]<=120 && a[1]+a[3]<=172 && a[4].length*6<=120 })
  clipped=Bitmap.new(120,100)
  clipped.draw_text(-30,0,180,100,'A detailed request for you',1)
  check('Custom centered translated dialogue clamps and wraps rather than clipping left',clipped.drawn.size>=2 && clipped.drawn.all?{|a,_,_|a[0]==0 && a[2]<=120 && a[1]+a[3]<=100})
  bitmap.draw_text(200,176,300,24,'One short row')
  check('Translated single row clamps to bitmap width without creating additional rows',bitmap.drawn.last[0]==[200,176,120,24,'Một dòng riêng'])
  bitmap.draw_text(200,176,65,24,'One short row')
  check('Long translated label lowers font size only for its native draw',bitmap.drawn.last[2]<12 && bitmap.font.size==12)
  bitmap.draw_text(200,176,65,24,'Một dòng riêng')
  check('Pretranslated native Data label also fits and restores font',bitmap.drawn.last[2]<12 && bitmap.font.size==12)
  old=Bitmap.new;old.clear;old.draw_text(0,0,150,24,'Previous scene row')
  SceneManager.scene=Scene_CustomQuest.new
  dict['Previous scene row']='Không được sửa'
  File.write(File.join(dir,'translations.json'),JSON.generate(dict));tick
  check('A scene change discards old pending bitmaps',old.cleared.empty?)
  SceneManager.scene=Scene_Save.new
  dict['Save']='Tiết kiệm'
  File.write(File.join(dir,'translations.json'),JSON.generate(dict));tick
  check('Exact standard menu labels have safe Vietnamese fallback',TsumigeyaRuntime.translate_drawn('Save')=='Lưu game' && TsumigeyaRuntime.translate_drawn('Cancel')=='Hủy')
  dict['Save']='Ghi bản lưu'
  File.write(File.join(dir,'translations.json'),JSON.generate(dict));tick
  check('User-reviewed menu translation takes precedence over fallback',TsumigeyaRuntime.translate_drawn('Save')=='Ghi bản lưu')
  TsumigeyaRuntime.instance_variable_get(:@config)['displayMode']='original'
  check('Original display bypasses menu label fallback',TsumigeyaRuntime.translate_drawn('Cancel')=='Cancel')
  TsumigeyaRuntime.instance_variable_get(:@config)['displayMode']='translated'
  SceneManager.scene=Scene_CustomQuest.new
  check('Nonstandard custom dialogue scenes do not receive menu fallback',TsumigeyaRuntime.translate_drawn('Cancel')=='Cancel')
  # Explicit per-game font is active for native glyphs even when the user
  # disables translation; measurement and rendering restore game font state.
  config=TsumigeyaRuntime.instance_variable_get(:@config)
  config['selectedFont']=true
  config['fontFamily']='Noto Serif'
  config['translation']=false
  selected=Bitmap.new
  selected.draw_text(0,0,100,25,'English')
  check('Selected native font applies even with translation disabled and restores game font',selected.drawn.last[1]=='Noto Serif' && selected.font.name=='Default')
  config['selectedFont']=false
  selected.draw_text(0,25,100,25,'English')
  check('Native original font restored when selection cleared',selected.drawn.last[1]=='Default')
  # Actual startup confirmation can draw before SceneManager.scene is set.
  config['translation']=true;config['targetLanguage']='vi';config['fontVietnameseFallback']='Noto Sans'
  config['fontFamily']='Game Font';config['selectedFont']=false
  SceneManager.scene=nil
  early=Bitmap.new;early.clear
  early.draw_text(0,0,250,24,'Yes')
  early.draw_text(0,24,250,24,'No')
  early.draw_text(0,48,300,24,'[Disable/enable full-screen mode with F5]')
  check('Stock startup choices and keyboard hint are Vietnamese on the first native draw',
    early.drawn.map{|a,_,_|a[4]}==['Có','Không','[Bật/tắt toàn màn hình bằng F5]'])
  check('Vietnamese fallback font is applied even with no selected font and then restored',
    early.drawn.all?{|_,font,_|font=='Noto Sans'} && early.font.name=='Default')
  # Simulate the per-glyph renderer used by the legacy and rich windows.
  dialogue=Struct.new(:contents).new(early)
  TsumigeyaRuntime.instance_variable_set(:@current_dialogue,{window:dialogue,vietnamese_font:true})
  early.draw_text(0,72,25,24,'a')
  check('All glyphs of an active Vietnamese dialogue use the same fallback font',early.drawn.last[1]=='Noto Sans' && early.font.name=='Default')
  TsumigeyaRuntime.instance_variable_set(:@current_dialogue,nil)
  config['selectedFont']=true;config['selectedFontVietnamese']=false
  early.draw_text(0,72,250,24,'Yes')
  check('Selected font without Vietnamese uses fallback only for translated Vietnamese',early.drawn.last[1]=='Noto Sans')
  config['selectedFontVietnamese']=true;config['fontFamily']='Noto Serif'
  early.draw_text(0,96,250,24,'No')
  check('Vietnamese-compatible selected font still has priority',early.drawn.last[1]=='Noto Serif')
  dict['Yes']='Đồng ý';File.write(File.join(dir,'translations.json'),JSON.generate(dict));tick
  reviewed=Bitmap.new;reviewed.draw_text(0,0,250,24,'Yes')
  check('Reviewed saved label wins over stock meaning before first draw',reviewed.drawn.last[0][4]=='Đồng ý')
  check('Game keyboard hint is visual-only and not inserted into saved dictionary',!dict.key?('[Disable/enable full-screen mode with F5]'))
  class ::Window_Base
    attr_reader :seen
    def draw_text_ex(x,y,value);@seen=value;end
  end
  TsumigeyaRuntime.hook_rich_text
  rich=Window_Base.new;rich.draw_text_ex(0,0,'Yes')
  check('Rich startup choice passes reviewed full line before glyph drawing',rich.seen=='Đồng ý')
  rich.draw_text_ex(0,0,'No')
  check('Rich startup choice uses immediate fallback before glyph drawing',rich.seen=='Không')

  config=TsumigeyaRuntime.instance_variable_get(:@config);config['displayMode']='original'
  check('Original mode retains user-selected original text',TsumigeyaRuntime.translate_drawn('Yes')=='Yes')
  # Settings are independent from the live translation switch. Test each RGSS
  # edition through actual native draw/measure entrypoints, then restore.
  config['translation']=false
  config['fontSizeExplicit']=true
  %w[XP VX VX_Ace].each do |edition|
    config['edition']=edition.tr('_',' ');config['selectedFont']=true;config['fontFamily']='Noto Serif';config['fontScale']=0.5
    menu=Bitmap.new;menu.font.size=30
    menu.draw_text(0,0,300,36,'Untranslated menu')
    check("#{edition} original-language menu uses selected font and size",menu.drawn.last[1..2]==['Noto Serif',15] && menu.font.name=='Default' && menu.font.size==30)
    menu.draw_text(0,36,300,36,123)
    check("#{edition} numeric HUD remains numeric and uses selected font and size",menu.drawn.last[0][4]==123 && menu.drawn.last[1..2]==['Noto Serif',15])
    menu.text_size('Choice')
    check("#{edition} standalone choice measurement uses same font and size",menu.last_measure_size==15 && menu.last_measure_font=='Noto Serif' && menu.font.size==30)
    config['selectedFont']=false;config['fontScale']=0.8
    menu.draw_text(0,72,300,36,'Save')
    check("#{edition} original family with explicit changed size preserves game family",menu.drawn.last[1..2]==['Default',24])
    config['fontScale']=1.0
    menu.draw_text(0,108,300,36,'Load')
    check("#{edition} restoring original size changes next draw",menu.drawn.last[1..2]==['Default',30])
  end



end
