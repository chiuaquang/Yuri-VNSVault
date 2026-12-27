# encoding: utf-8
# Opt-in by recognized script signatures, applied only to mkxp-z's decoded
# in-memory RGSS sections before script evaluation. Never write game files,
# replace arbitrary methods, suppress exceptions, or change gameplay rules.
module YuriRgssLegacyCompat
  module_function

  # The original LNX popup class explicitly supports a nil-data placeholder
  # and initializes the native Sprite. Its XP-sideview extension accidentally
  # bypasses that path; mkxp-z then errors when the placeholder is disposed.
  def base_popup_support?(source)
    source.match?(/class Sprite_PopupBase < Sprite\s*\r?\n.*?def initialize\(data = nil\)\s*\r?\n[ \t]*if data == nil \|\| !data\.battler\.battle_member\?\s*\r?\n(?:[ \t]*#[^\r\n]*\r?\n)*[ \t]*super\(nil\)\s*\r?\n[ \t]*@remove = true\s*\r?\n[ \t]*return\s*\r?\n/m)
  end

  def repair_popup(source)
    result=source
    # Match exactly the two sideview initializer shapes and their known
    # existing alias. Changing only guard lines preserves stack line numbers.
    [['Sprite_PopupBase','Sprite','XP_POPUP_DEFAULT',true],
     ['Sprite_PopupLevelUp','Sprite_PopupSliding','XP_LEVELUP_POPUP_DEFAULT',false]].each do |klass,parent,default,alias_required|
      header="^class #{klass} < #{parent}[ \\t]*\\r?\\n(?:[ \\t]*(?:#[^\\r\\n]*)?\\r?\\n)*"
      header += "[ \\t]*alias :sv_xp_initialize :initialize[ \\t]*\\r?\\n" if alias_required
      regex=Regexp.new("("+header+"[ \\t]*def initialize\\(data = nil\\)[ \\t]*\\r?\\n[ \\t]*)return if data == nil([ \\t]*\\r?\\n[ \\t]*@mode = data\\.mode[ \\t]*\\r?\\n[ \\t]*@mode = SVXP::#{default} if @mode == nil[ \\t]*\\r?\\n[ \\t]*)return if @mode\\[0\\] == 3([ \\t]*\\r?\\n[ \\t]*sv_xp_initialize\\(data\\)[ \\t]*\\r?\\n)")
      result=result.gsub(regex) do
        match=Regexp.last_match
        match[1]+"return sv_xp_initialize(nil) if data == nil"+match[2]+
          "return sv_xp_initialize(nil) if @mode[0] == 3"+match[3]
      end
    end
    result
  end

  # Some VX Ace menu templates use an existing expression callback that
  # draws a value as a side effect, then inserts its return into text. MKXP
  # Bitmap.draw_text returns the bitmap receiver; RGSS expects no visible
  # expression result for a draw. Suppress only Bitmap return objects here,
  # leaving actual numbers, strings, nil and all errors unchanged.
  def repair_template(source)
    return source unless source.include?("class CAO::CM::Canvas") &&
      source.include?("def convert_escape_characters(text)") &&
      source.include?("contents.draw_text(*args)")
    source.gsub(/(^[ \t]*result\.gsub!\(\/<%\(\.\*\?\)%>\/\)[ \t]*\{[ \t]*)eval\(\$1\)([ \t]*\}[ \t]*\r?$)/) do
      match=Regexp.last_match
      match[1]+%q{yuri_result = eval($1); yuri_result.is_a?(Bitmap) ? '' : yuri_result}+match[2]
    end
  end

  def apply(sections)
    return [0,0] unless sections.is_a?(Array)
    sources=sections.select{|entry|entry.is_a?(Array)&&entry[3].is_a?(String)&&entry[3].valid_encoding?}
    has_base=sources.any?{|entry|base_popup_support?(entry[3])}
    popup_count=0
    template_count=0
    sources.each do |entry|
      source=entry[3]
      # Malformed source is untouched; the native interpreter owns errors.
      begin
        updated=has_base ? repair_popup(source) : source
        popup_count+=1 if updated!=source
        final=repair_template(updated)
        template_count+=1 if final!=updated
        entry[3]=final if final!=source
      rescue StandardError
        nil
      end
    end
    [popup_count,template_count]
  end
end

begin
  if defined?($RGSS_SCRIPTS)
    popup,template=YuriRgssLegacyCompat.apply($RGSS_SCRIPTS)
    if defined?(YuriRgssBoot) && (popup>0 || template>0)
      YuriRgssBoot.note("RGSS legacy fixes: popup sections=#{popup}, bitmap template sections=#{template}")
    end
  end
rescue StandardError
  # Compatibility detection must never prevent original scripts from loading.
end
