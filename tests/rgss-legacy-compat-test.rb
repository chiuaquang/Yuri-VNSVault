# Synthetic RGSS classes, recreating the exact native failure and the
# menu's existing expression evaluation. No third-party game assets.
require_relative '../mkxp-runtime/src/main/assets/patches/rgss_legacy_compat'
def assert(ok,description)
  raise description unless ok
  puts "PASS #{description}"
end
class MKXPError < StandardError; end
class Sprite
  attr_reader :native, :disposed
  def initialize(viewport=nil)
    @native=true
    @viewport=viewport
  end
  def dispose
    raise MKXPError,'No instance data for variable (missing call to super?)' unless @native
    @disposed=true
  end
end
module SVXP
  XP_POPUP_DEFAULT=[1]
  XP_LEVELUP_POPUP_DEFAULT=[1]
end
BattleActor=Struct.new(:battle_member?)
PopupInfo=Struct.new(:battler,:mode,:viewport)
base=<<~'SRC'
class Sprite_PopupBase < Sprite
  def initialize(data = nil)
    if data == nil || !data.battler.battle_member?
      super(nil)
      @remove = true
      return
    end
    super(data.viewport)
    @remove = false
  end
  def create_number
    :number_cache
  end
  def removed?
    @remove
  end
end
class Sprite_PopupSliding < Sprite_PopupBase
end
class Sprite_PopupLevelUp < Sprite_PopupSliding
end
class Popup_Data
  def initialize
    spb=Sprite_PopupBase.new
    spb.create_number
    spb.dispose
    @cache_ready=true
  end
  attr_reader :cache_ready
end
SRC
extension=<<~'SRC'
class Sprite_PopupBase < Sprite
  # compatibility extension
  alias :sv_xp_initialize :initialize
  def initialize(data = nil)
    return if data == nil
    @mode = data.mode
    @mode = SVXP::XP_POPUP_DEFAULT if @mode == nil
    return if @mode[0] == 3
    sv_xp_initialize(data)
  end
end
class Sprite_PopupLevelUp < Sprite_PopupSliding
  # level-up extension
  def initialize(data = nil)
    return if data == nil
    @mode = data.mode
    @mode = SVXP::XP_LEVELUP_POPUP_DEFAULT if @mode == nil
    return if @mode[0] == 3
    sv_xp_initialize(data)
  end
end
SRC
class Bitmap
  attr_reader :values
  def initialize; @values=[]; end
  # Native mkxp-z returns receiver instead of nil.
  def draw_text(*args); @values << args; self; end
end
module CAO; module CM; end; end
menu=<<~'SRC'
class CAO::CM::Canvas
  attr_reader :contents
  def initialize; @contents=Bitmap.new; end
  def draw_text(*args)
    contents.draw_text(*args)
  end
  def convert_escape_characters(text)
    result = text.dup
    result.gsub!(/<%(.*?)%>/)     { eval($1) }
    result
  end
end
SRC
eval(base)
eval(extension)
begin
  Popup_Data.new
  raise 'original bug was not reproduced'
rescue MKXPError => e
  assert(e.message.include?('No instance data'),'original battle popup reproduces native exception')
end
eval(menu)
canvas=CAO::CM::Canvas.new
assert(canvas.convert_escape_characters('HP <% draw_text(0,0,80,24,100,2) %>').include?('#<Bitmap:'),'original menu reproduces object text')
sections=[[0,'base',nil,base],[0,'extension',nil,extension],[0,'canvas',nil,menu]]
assert(YuriRgssLegacyCompat.apply(sections)==[1,1],'both known script shapes patched')
assert(sections[0][3]==base,'unrelated base code unchanged')
assert(sections[1][3].lines.size==extension.lines.size && sections[2][3].lines.size==menu.lines.size,'traceback lines preserved')
# Reload original base first so extension alias binds to original initializer.
eval(sections[0][3]); eval(sections[1][3]); eval(sections[2][3])
assert(Popup_Data.new.cache_ready,'first battle initializes number cache and disposes native placeholder')
disabled=PopupInfo.new(BattleActor.new(true),[3],nil)
[Sprite_PopupBase,Sprite_PopupLevelUp].each do |klass|
  dummy=klass.new; assert(dummy.native && dummy.removed?,'nil placeholder initialized and hidden')
  dummy.dispose; assert(dummy.disposed,'nil placeholder disposes')
  hidden=klass.new(disabled); assert(hidden.native&&hidden.removed?,'disabled popup stays invisible but native initialized')
  hidden.dispose; assert(hidden.disposed,'disabled popup disposes')
  real=klass.new(PopupInfo.new(BattleActor.new(true),[1],nil))
  assert(real.native && !real.removed?,'normal popup still initializes and is visible')
end
canvas=CAO::CM::Canvas.new
assert(canvas.convert_escape_characters('HP <% draw_text(0,0,80,24,100,2) %>')=='HP ','side-effect draw no longer prints Bitmap identity')
assert(canvas.contents.values==[[0,0,80,24,100,2]],'number drawn exactly once with original values')
assert(canvas.convert_escape_characters('<% 72 %> / <% "test" %>')=='72 / test','numeric and string expressions preserved')
begin
  canvas.convert_escape_characters('<% raise "real error" %>')
  raise 'exception hidden'
rescue RuntimeError=>e
  assert(e.message=='real error','genuine template error propagates')
end
assert(YuriRgssLegacyCompat.apply(sections)==[0,0],'patch idempotent')
unrecognized=[[0,'other',nil,extension.dup],[0,'other2',nil,menu.sub('CAO::CM::Canvas','OtherCanvas')]]
assert(YuriRgssLegacyCompat.apply(unrecognized)==[0,0],'unmatched plugin left alone')
