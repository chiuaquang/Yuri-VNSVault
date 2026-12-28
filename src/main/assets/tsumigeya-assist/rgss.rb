# encoding: UTF-8
# Android mkxp clears Ruby's load path and only ships the core interpreter.
# HTTPLite::JSON is a native mkxp binding; no networking is used here.
module YuriRgssJson
  if defined?(HTTPLite::JSON) && HTTPLite::JSON.respond_to?(:parse)
    PARSER = HTTPLite::JSON.method(:parse)
    BACKEND = 'mkxp-json'
  else
    require 'json' unless defined?(JSON)
    PARSER = JSON.method(:parse)
    BACKEND = 'ruby-json'
  end
  ESCAPES = {"\""=>'\"', "\\"=>'\\\\', "\b"=>'\\b', "\f"=>'\\f', "\n"=>'\\n', "\r"=>'\\r', "\t"=>'\\t'}.freeze
  class << self
    def parse(raw)
      normalize(PARSER.call(raw))
    end
    def normalize(value, depth=0)
      raise 'JSON nesting limit' if depth > 64
      case value
      when Hash
        value.each { |k,v| value[k] = normalize(v, depth+1) }
      when Array
        value.map! { |v| normalize(v, depth+1) }
      when Float
        return value.to_i if value.finite? && value.abs <= 2**53 && value == value.to_i
      end
      value
    end
    # HTTPLite's stringify uses JSON5 and does not support Symbol keys;
    # generate strict JSON for Android's reader, using only Ruby core.
    def quote(value)
      '"' + value.to_s.encode('UTF-8', invalid: :replace, undef: :replace).gsub(/["\\\x00-\x1f]/) { |c| ESCAPES[c] || ('\\u%04x' % c.ord) } + '"'
    end
    def generate(value, depth=0)
      raise 'JSON nesting limit' if depth > 64
      case value
      when String, Symbol then quote(value)
      when Integer then value.to_s
      when Float then value.finite? ? value.to_s : 'null'
      when TrueClass then 'true'
      when FalseClass then 'false'
      when NilClass then 'null'
      when Array then '[' + value.map { |v| generate(v, depth+1) }.join(',') + ']'
      when Hash then '{' + value.map { |k,v| quote(k) + ':' + generate(v, depth+1) }.join(',') + '}'
      else raise 'Unsupported JSON value'
      end
    end
    def nonce
      begin
        bytes = Random.urandom(16) if Random.respond_to?(:urandom)
        return bytes.unpack('H*')[0] if bytes && bytes.bytesize == 16
      rescue StandardError, NotImplementedError
        nil
      end
      # Local stale-command guard, not an authentication secret.
      begin
        Random.new.bytes(16).unpack('H*')[0]
      rescue StandardError, NotImplementedError
        '%016x%016x' % [(Time.now.to_f * 1000000).to_i & 0xffffffffffffffff, rand(2**63)]
      end
    end
  end
end

module TsumigeyaRuntime
  DIRECTORY = File.dirname(__FILE__)
  class << self
    attr_reader :session
    def path(name)
      file = File.join(DIRECTORY, name)
      raise 'Tệp trợ giúp không được là liên kết tượng trưng' if File.symlink?(DIRECTORY) || File.symlink?(file)
      file
    end
    def read(name)
      file = path(name)
      raise 'Tệp trợ giúp quá lớn' if File.size(file) > 32 * 1024 * 1024
      YuriRgssJson.parse(File.binread(file))
    end
    def write(name, value)
      temp = path(name.sub('.json', '.tmp'))
      File.binwrite(temp, YuriRgssJson.generate(value))
      File.rename(temp, path(name))
    end
    def clear_cheats
      if @base_fps && defined?(Graphics) && Graphics.respond_to?(:frame_rate=)
        Graphics.frame_rate = @base_fps
      end
      if @orig_move_speed && defined?($game_player) && $game_player
        $game_player.instance_variable_set(:@move_speed, @orig_move_speed) rescue nil
      end
      if @no_encounter && defined?($game_player) && $game_player && $game_player.respond_to?(:make_encounter_count)
        $game_player.make_encounter_count rescue nil
      end
      @locks = {}; @clip = false; @no_encounter = false; @skip_animation = false; @speed = 1; @orig_move_speed = nil
    end
    def reset
      clear_cheats
      @session = YuriRgssJson.nonce; @ack = nil; @error = nil
    end
    def clip?; !!@clip; end
    def skip_animation?; !!@skip_animation; end
    def hook_battle
      return false unless defined?(Scene_Battle) && (Scene_Battle.method_defined?(:show_animation) || Scene_Battle.private_method_defined?(:show_animation))
      return true if @battle_class == Scene_Battle.object_id
      @battle_class = Scene_Battle.object_id
      Scene_Battle.prepend(Module.new do
        def show_animation(*args,&block)
          return if TsumigeyaRuntime.skip_animation?
          super(*args,&block)
        end
      end)
      true
    end
    def in_battle?
      scene = defined?(SceneManager) && SceneManager.respond_to?(:scene) ? SceneManager.scene : (defined?($scene) ? $scene : nil)
      !!(scene && scene.class.name == 'Scene_Battle')
    end
    def hook_player
      return unless defined?(Game_Player) && @player_class != Game_Player.object_id
      @player_class = Game_Player.object_id
      if Game_Player.method_defined?(:passable?)
        Game_Player.prepend(Module.new do
          def passable?(*args)
            return true if TsumigeyaRuntime.clip?
            super(*args)
          end
        end)
      elsif Game_Player.method_defined?(:debug_through?)
        Game_Player.prepend(Module.new do
          def debug_through?
            return true if TsumigeyaRuntime.clip?
            super
          end
        end)
      end
    end
    PARAM_LABELS = %w[HP-tối-đa MP-tối-đa Tấn-công Phòng-thủ Tấn-công-phép Phòng-thủ-phép Nhanh-nhẹn May-mắn].freeze
    ACTOR_LABELS = {'hp'=>'HP hiện tại','mp'=>'MP hiện tại','sp'=>'SP hiện tại','tp'=>'TP hiện tại','level'=>'Cấp độ','exp'=>'Kinh nghiệm'}.freeze
    def party_members
      members = $game_party.respond_to?(:members) ? $game_party.members : $game_party.actors
      (members || []).compact
    end
    def actor_by_id(id)
      party_members.find { |actor| actor.respond_to?(:id) && actor.id == id }
    end
    def actor_fields(actor)
      fields = ACTOR_LABELS.keys.select do |field|
        actor.respond_to?(field) && (actor.respond_to?(field+'=') || (field == 'level' && actor.respond_to?(:change_level)) || (field == 'exp' && actor.respond_to?(:change_exp)))
      end
      fields += (0..7).map { |i| "param#{i}" } if actor.respond_to?(:param) && actor.respond_to?(:add_param)
      fields
    end
    def actor_value(actor, field)
      return nil unless actor && actor_fields(actor).include?(field)
      v = field.start_with?('param') ? actor.param(field[-1].to_i) : actor.public_send(field)
      v.is_a?(Numeric) && v.finite? && v.abs <= 10**12 ? v : nil
    rescue StandardError
      nil
    end
    def valid_key?(key)
      key.is_a?(String) && key.bytesize <= 100 && (key == 'gold' ||
        key.match?(/\A(?:variables|switches):[1-9]\d{0,8}\z/) ||
        key.match?(/\Aitem:[012]:[1-9]\d{0,8}\z/) ||
        key.match?(/\Aactor:[1-9]\d{0,8}:(?:hp|mp|sp|tp|level|exp|param[0-7])\z/))
    end
    def set_actor_param(actor, field, old, value)
      id = field[-1].to_i
      max = actor.respond_to?(:param_max) ? actor.param_max(id) : 999999
      min = actor.respond_to?(:param_min) ? actor.param_min(id) : (id == 0 ? 1 : 0)
      raise 'Chỉ số nhân vật vượt phạm vi' unless value.between?(min,max)
      return if old == value
      # VX Ace computes parameters from base + permanent bonus, traits and buffs.
      # Never alter the shared database/class table or arbitrary instance variables.
      rate = (actor.respond_to?(:param_rate) ? actor.param_rate(id) : 1.0) * (actor.respond_to?(:param_buff_rate) ? actor.param_buff_rate(id) : 1.0)
      raise 'Chỉ số này đang bị khóa bởi hiệu ứng hoặc plugin' unless rate.is_a?(Numeric) && rate.finite? && rate > 0
      delta = ((value-old)/rate.to_f).round
      raise 'Chỉ số vượt phạm vi an toàn' unless delta.abs <= 999999
      old_hp = actor.hp if actor.respond_to?(:hp)
      old_mp = actor.mp if actor.respond_to?(:mp)
      actor.add_param(id,delta)
      unless actor.param(id) == value
        actor.add_param(id,-delta)
        actor.hp = old_hp if !old_hp.nil? && actor.respond_to?(:hp=)
        actor.mp = old_mp if !old_mp.nil? && actor.respond_to?(:mp=)
        raise 'Hiệu ứng hoặc plugin không chấp nhận giá trị này; chỉ số đã được khôi phục'
      end
    end
    def exec_action(key, value)
      case key
      when 'recover'
        party_members.each do |actor|
          if actor.respond_to?(:recover_all)
            actor.recover_all
          else
            actor.hp = actor.respond_to?(:mhp) ? actor.mhp : actor.maxhp if actor.respond_to?(:hp=)
            actor.mp = actor.mmp if actor.respond_to?(:mp=) && actor.respond_to?(:mmp)
            actor.sp = actor.maxsp if actor.respond_to?(:sp=) && actor.respond_to?(:maxsp)
          end
        end
      when 'clip'
        raise 'Chỉ dùng bật/tắt' unless value == true || value == false
        @clip = value
        hook_player
      when 'encounter'
        raise 'Chỉ dùng bật/tắt' unless value == true || value == false
        @no_encounter = value
        if @no_encounter && defined?($game_player) && $game_player
          $game_player.instance_variable_set(:@encounter_count, 999999) rescue nil
        elsif !@no_encounter && defined?($game_player) && $game_player && $game_player.respond_to?(:make_encounter_count)
          $game_player.make_encounter_count rescue nil
        end
      when 'skipAnimation'
        raise 'Chỉ dùng bật/tắt' unless value == true || value == false
        raise 'Game không hỗ trợ bỏ hoạt ảnh theo API chuẩn' if value && !hook_battle
        @skip_animation = value
      when 'speed'
        raise 'Nhập số nguyên' unless value.is_a?(Integer)
        rate = value
        raise 'Tốc độ phải từ 1 đến 5 lần' unless rate.between?(1, 5)
        @base_fps ||= (defined?(Graphics) && Graphics.respond_to?(:frame_rate) ? Graphics.frame_rate : (@config['edition'] == 'XP' ? 40 : 60))
        @speed = rate
        Graphics.frame_rate = @base_fps * @speed if defined?(Graphics) && Graphics.respond_to?(:frame_rate=)
      when 'moveSpeed'
        raise 'Nhập số nguyên' unless value.is_a?(Integer)
        ms = value
        raise 'Tốc độ di chuyển phải từ 1 đến 6' unless ms.between?(1, 6)
        raise 'Hiện không ở cảnh bản đồ' unless defined?($game_player) && $game_player
        @orig_move_speed ||= ($game_player.instance_variable_get(:@move_speed) rescue 4)
        $game_player.instance_variable_set(:@move_speed, ms)
      when 'goldAdd'
        raise 'Nhập số nguyên hợp lệ' unless value.is_a?(Integer) && value.abs <= 10**12
        delta = value
        max_g = $game_party.respond_to?(:max_gold) ? $game_party.max_gold : 9999999
        target = [[$game_party.gold + delta, 0].max, max_g].min
        $game_party.gain_gold(target - $game_party.gold)
      when 'battleWin'
        raise 'Hiện không trong trận chiến' unless in_battle?
        raise 'Không tìm thấy đội địch' unless defined?($game_troop) && $game_troop
        enemies = $game_troop.respond_to?(:members) ? $game_troop.members : ($game_troop.respond_to?(:enemies) ? $game_troop.enemies : [])
        enemies.each { |e| e.hp = 0 if e && e.respond_to?(:hp=) }
      when 'battleEscape'
        raise 'Hiện không trong trận chiến' unless in_battle?
        if defined?(BattleManager) && BattleManager.respond_to?(:process_abort)
          BattleManager.process_abort
        elsif defined?($scene) && $scene && $scene.respond_to?(:battle_end)
          $scene.battle_end(1)
        else
          raise 'Phiên bản hiện tại không hỗ trợ rút lui trực tiếp'
        end
      when 'itemAll'
        # value: { "kind": 0|1|2, "count": 99 }
        raise 'Loại và số lượng không hợp lệ' unless value.is_a?(Hash) && value['kind'].is_a?(Integer) && value['kind'].between?(0,2) && value['count'].is_a?(Integer)
        kind = value['kind']
        want = value['count']
        raise 'Số lượng phải từ 0 đến 999' unless want.between?(0, 999)
        table = [$data_items, $data_weapons, $data_armors][kind]
        raise 'Loại vật phẩm không hợp lệ' unless table
        table.each do |item|
          next unless item && item.name && !item.name.empty?
          max = $game_party.respond_to?(:max_item_number) ? $game_party.max_item_number(item) : 99
          target = [want, max].min
          if @config['edition'] == 'XP'
            cur = [$game_party.method(:item_number), $game_party.method(:weapon_number), $game_party.method(:armor_number)][kind].call(item.id)
            [$game_party.method(:gain_item), $game_party.method(:gain_weapon), $game_party.method(:gain_armor)][kind].call(item.id, target - cur)
          else
            cur = $game_party.item_number(item)
            $game_party.gain_item(item, target - cur)
          end
        end
      when 'equip'
        raise 'Trang bị không hợp lệ' unless value.is_a?(Hash) && %w[actor slot item].all? { |k| value[k].is_a?(Integer) } && value['actor'] > 0 && value['slot'].between?(0,31) && value['item'] >= 0
        actor = actor_by_id(value['actor'])
        slot = value['slot']
        raise 'Game không hỗ trợ chỉnh ô trang bị này' unless actor && actor.respond_to?(:equip_slots) && actor.respond_to?(:equips) && actor.respond_to?(:force_change_equip) && slot < actor.equip_slots.size
        type = actor.equip_slots[slot]
        table = type == 0 ? $data_weapons : $data_armors
        item = value['item'] == 0 ? nil : table[value['item']]
        if value['item'] > 0
          raise 'Trang bị không phù hợp ô hoặc nghề' unless item && item.respond_to?(:etype_id) && item.etype_id == type && actor.respond_to?(:equippable?) && actor.equippable?(item)
        end
        actor.force_change_equip(slot,item)
        raise 'Game không chấp nhận trang bị' unless actor.equips[slot] == item
      else
        raise 'Không hỗ trợ thao tác nhanh này'
      end
    end
    def quick_state
      return {} unless ready?
      ms = defined?($game_player) && $game_player ? ($game_player.instance_variable_get(:@move_speed) rescue 4) : 4
      {
        clip: !!@clip,
        encounter: !!@no_encounter,
        skipAnimation: !!@skip_animation,
        speed: @speed || 1,
        moveSpeed: ms.to_i,
        inBattle: in_battle?,
        gold: $game_party.gold
      }
    end
    def text(value)
      # XP/VX Marshal 4.8 strings have no encoding tag; mkxp may expose
      # English UTF-8 punctuation as ASCII-8BIT. Prefer valid UTF-8 bytes
      # before legacy Shift-JIS, matching the on-disk extraction keys.
      if value.encoding == Encoding::BINARY
        utf8=value.dup.force_encoding(Encoding::UTF_8)
        return utf8 if utf8.valid_encoding?
        return value.dup.force_encoding('Windows-31J').encode('UTF-8')
      end
      value.encode('UTF-8')
    rescue EncodingError
      utf8=value.dup.force_encoding(Encoding::UTF_8)
      return utf8 if utf8.valid_encoding?
      value.dup.force_encoding('Windows-31J').encode('UTF-8')
    end
    # Match game control tokens before translating visible strings. The Java
    # broker has the stricter engine-independent guard; this prevents unsafe
    # dictionary entries from ever reaching a Ruby message renderer.
    TEXT_TOKENS = /\\(?:[A-Za-z]+(?:\[[^\]\r\n]*\])?|#\[[^\]\r\n]*\]|[^\r\n])|#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})\b|%\{[^{}\r\n]+\}|\{\{[^{}\r\n]*\}\}|\{[^{}\r\n]*\}|\[[^\[\]\r\n]*\]|<[\/!?]?[A-Za-z_][^<>\r\n]*>|%(?:\([^)]+\))?(?:\d+\$)?[#0 +\-]*[0-9]*(?:\.[0-9]+)?[sdifoxXegc%]|%\d+|\$[A-Za-z_][A-Za-z_0-9]*(?:\.[A-Za-z_][A-Za-z_0-9]*)*|【[A-Z]{1,8}[-_]?\d{1,8}[A-Z]*】|[①-⑳◆◇■□]|(?<![\p{L}\p{N}_])(?:[\p{L}\p{N}]+(?:_[\p{L}\p{N}-]+)+|[A-Za-z]{1,8}\d{1,8}[A-Za-z]{0,5}|B?\d{1,4}F|[A-Za-z]{1,8}[-_]\d{1,8})(?![\p{L}\p{N}_])|(?i:(?:https?:\/\/|file:\/\/)[^\s<>]+|(?:[A-Za-z]:)?(?:[\p{L}\p{N}_-]+\\)+[\p{L}\p{N}_.-]+|(?:img|audio|Graphics|Audio|Data|Scripts|game|www|assets|plugins|tl)\/[\p{L}\p{N}_.\/-]+|(?:[\p{L}\p{N}_-]+\/){2,}[\p{L}\p{N}_.-]+|[\p{L}\p{N}_-]+\.(?:png|jpe?g|webp|gif|bmp|ogg|m4a|wav|mp3|mid|avi|mp4|webm|ttf|otf|js|json|rb|rpyc?|rpa|rvdata2?|rxdata|rgss[23]?a|rpgm[vom]|exe|dll|ini|dat|zip|7z|rar))(?![\p{L}\p{N}_])/u
    # Reject standalone engine/script commands without rejecting natural
    # dialogue such as "If you have time" or mixed inline control codes.
    def code_line?(value)
      return false unless value.is_a?(String)
      value.split(/\r\n|\r|\n/,-1).any? do |line|
        t=line.strip
        next false if t.gsub(TEXT_TOKENS, '').empty?
        t.match?(/\A(?:[@$]|\/\/|\/\*|\*\/|<!--|(?:function|var|let|const)\s+\w+\s*[=;(:]|[A-Za-z_][\w.:]*\s*\([^)]*\)\s*;?\z|[A-Za-z_$][\w.$\[\]']*\s*(?:=|\+=|-=|==|===|=>)\s*.+)/m) ||
        t.match?(/\A(?:(?:if|unless|elsif|while|until|case|when|return|yield)\s+(?:[$@][A-Za-z_].*|(?:true|false|nil)\b.*|[A-Za-z_]\w*(?:::[A-Za-z_]\w*)+.*|[A-Za-z_][\w.]*\s*(?:==|!=|<=|>=|=>).*)|(?:class|module)\s+[A-Z][\w:]*(?:\s*<.*)?|def\s+[a-z_][\w.!?=]*(?:\([^)]*\))?|[A-Z]\w*(?:::[A-Za-z_]\w*)+(?:\.[A-Za-z_]\w*[!?]?)?;?|(?:[A-Za-z_][\w]*\.)+[A-Za-z_]\w*[!?]?\s+(?:[$@].*|['"].*|[0-9]+(?:\s*,.*)?)|(?:end|else|begin|rescue|ensure)\s*;)\z/m)
      end
    rescue StandardError
      false
    end
    def useful_text?(value)
      return false unless value.is_a?(String) && value.bytesize<=32768
      return useful_text_uncached?(value) if value.bytesize>4096
      language=@config && @config['sourceLanguage']
      if @useful_language!=language || !@useful_cache
        @useful_language=language;@useful_cache={}
      end
      return @useful_cache[value] if @useful_cache.key?(value)
      @useful_cache.clear if @useful_cache.size>=4096
      @useful_cache[value]=useful_text_uncached?(value)
    end
    def useful_text_uncached?(value)
      return false unless value.is_a?(String) && value.size.between?(1,8192)
      t = value.strip
      return false if t.empty? || code_line?(t) || t.match?(/\Abattlebacks?\s*[12]?\z/i) || t.match?(/\A(?:[@#]|\/\/|\/\*|\*\/|<!--|\$[A-Za-z_]|(?:function|def|class)\s+\w+\s*[(:]|(?:var|let|const)\s+\w+\s*[=;]|(?:if|while|for|switch|eval)\s*\(|[A-Za-z_][\w.:]*\s*\([^)]*\)\s*;?\z|[A-Za-z_$][\w.$\[\]']*\s*(?:=|\+=|-=|==|===|=>)\s*.+)/im)
      return false if t.match?(/\A(?:[-—]{2,}|[①-⑳◆◇■□]).*(?:[-—]{2,}|[①-⑳◆◇■□])\z/m)
      return false if t.match?(/\A\S*[_$]\S*\z|\A\S+\.(?:png|jpe?g|webp|gif|bmp|ogg|wav|mp3|rb|rpyc?|json|rvdata2?|rxdata|exe|dll|ini|dat)\z/i)
      residue = t.gsub(TEXT_TOKENS,' ').strip
      return false unless residue.match?(/\p{L}/)
      return false if @config['sourceLanguage'] == 'en' && residue.match?(/[\p{Han}\p{Hiragana}\p{Katakana}\p{Hangul}\p{Cyrillic}\p{Arabic}]/)
      true
    rescue StandardError
      false
    end
    def safe_translation?(original, translated)
      return false unless original.is_a?(String) && translated.is_a?(String) &&
        original.bytesize<=32768 && translated.bytesize<=65536
      return safe_translation_uncached?(original,translated) if original.bytesize>4096 || translated.bytesize>8192
      language=@config && @config['sourceLanguage']
      if @validation_language!=language || !@validation_cache
        @validation_language=language;@validation_cache={}
      end
      cached=@validation_cache[original]
      return cached[1] if cached && cached[0]==translated
      result=safe_translation_uncached?(original,translated)
      @validation_cache.clear if @validation_cache.size>=2048
      @validation_cache[original]=[translated.dup.freeze,result]
      result
    end
    def safe_translation_uncached?(original, translated)
      translated.is_a?(String) && !translated.strip.empty? && translated.size <= 16384 &&
        useful_text?(original) && !code_line?(translated) && original.scan(TEXT_TOKENS) == translated.scan(TEXT_TOKENS) &&
        original.scan(/\r\n|\r|\n|\f/) == translated.scan(/\r\n|\r|\n|\f/)
    rescue StandardError
      false
    end
    def trim_padding(value)
      value.match?(/\A[ \t]|[ \t]\z/) ? value.gsub(/\A[ \t]+|[ \t]+\z/,'') : value
    end
    def index_variant(key,value,dictionary=@dictionary,trimmed=@trimmed_dictionary)
      # Only build aliases for padding variants, never normalize control
      # sequences or guess when two original strings translate differently.
      return unless key.is_a?(String) && value.is_a?(String)
      core=trim_padding(key)
      return if core==key || core.empty?
      candidate=trim_padding(value)
      return unless safe_translation?(core,candidate)
      exact=dictionary[core]
      if (exact.is_a?(String) && trim_padding(exact)!=candidate) || (trimmed.key?(core) && trimmed[core]!=candidate)
        trimmed[core]=nil
      else
        trimmed[core]=candidate
      end
    end
    # Native bitmap text_size/draw_text, resolver and prefetch can ask for
    # the same key several times per frame. Keep only bounded lookup results;
    # every dictionary revision (including tiny provider replies) invalidates
    # positive/negative memo entries so manual corrections are never hidden.
    def dictionary_value(key)
      return nil unless key.is_a?(String) && key.bytesize<=32768
      # A newly saved exact row is usable immediately, even while the large
      # alias/target index is being constructed. Existing reviewed entries
      # are updated by an exact staged key; no half-built alias index.
      if @dict_stage
        staged=@dict_stage[:dictionary][key]
        return staged if safe_translation?(key,staged)
        if !@dictionary.key?(key) && (key.include?("\r") || key.include?("\n"))
          staged=dictionary_value_from(key,@dict_stage[:dictionary],{})
          return staged if staged
        end
      end
      return dictionary_value_from(key,@dictionary,@trimmed_dictionary) if key.bytesize>4096
      if @lookup_revision!=@dictionary_revision || !@lookup_cache
        @lookup_revision=@dictionary_revision
        @lookup_cache={}
      end
      return @lookup_cache[key] if @lookup_cache.key?(key)
      @lookup_cache.clear if @lookup_cache.size>=4096
      @lookup_cache[key]=dictionary_value_from(key,@dictionary,@trimmed_dictionary)
    end
    def dictionary_value_from(key,dictionary,trimmed)
      candidate = dictionary[key]
      return candidate if safe_translation?(key,candidate)
      return nil unless key.is_a?(String)
      # VX custom windows and XP often append a terminal newline or normalize
      # CRLF. Look up saved exact text before any new provider work. Restore
      # the native page separators and never accept conflicting variants.
      if key.include?("\r") || key.include?("\n")
        source_breaks=key.scan(/\r\n|\r|\n/)
        tail=key[/((?:\r\n|\r|\n)+)\z/].to_s
        body=tail.empty? ? key : key[0...-tail.length]
        result=[]
        [key,body].uniq.each do |shape|
          canonical=shape.gsub(/\r\n|\r|\n/,"\n")
          [shape,canonical,canonical.gsub("\n","\r\n"),canonical.gsub("\n","\r")].uniq.each do |form|
            next if form==key
            value=dictionary[form]
            next unless safe_translation?(form,value)
            output=value.gsub(/\r\n|\r|\n/,"\n")
            output += tail.gsub(/\r\n|\r|\n/,"\n") if shape==body && !tail.empty?
            next unless output.count("\n")==source_breaks.size
            index=0
            output=output.gsub("\n"){ sep=source_breaks[index];index+=1;sep }
            result << output if safe_translation?(key,output)
          end
        end
        return result.first if !result.empty? && result.uniq.size==1
        return nil if result.uniq.size>1
      end
      unless key.match?(/\A[ \t]|[ \t]\z/)
        alias_value=trimmed[key]
        return safe_translation?(key,alias_value) ? alias_value : nil unless candidate.is_a?(String)
        return nil
      end
      parts=/\A([ \t]*)(.*?)([ \t]*)\z/m.match(key)
      return nil unless parts && !parts[2].empty?
      core=parts[2]
      return nil if trimmed.key?(core) && trimmed[core].nil?
      source=dictionary[core]; candidate=source.is_a?(String) ? trim_padding(source) : trimmed[core]
      return nil unless candidate.is_a?(String)
      result=parts[1]+candidate+parts[3]
      safe_translation?(key,result) ? result : nil
    end
    def already_target?(value)
      @target_set.key?(value) || @target_set.key?(trim_padding(value))
    end
    def translate(value, capture = true)
      return value unless value.is_a?(String) && @config['translation']
      key = text(value)
      if capture && key.size.between?(2,4096) && useful_text?(key) &&
         !already_target?(key)
        if @recent.first != key
          @recent.delete(key)
          @recent.unshift(key)
          @recent = @recent.first(15)
          @recent_dirty = true
        end
        if !dictionary_value(key) && !@missing_set.key?(key)
          @missing << key
          @missing_set[key] = true
          if @missing.length > 5000
            dropped = @missing.shift
            @missing_set.delete(dropped)
          end
          @missing_dirty = true
        end
      end
      return value if @config['displayMode'] == 'original'
      translated = dictionary_value(key)
      return translated.dup if translated
      value
    rescue StandardError
      value
    end
    # Bitmap measurement and static menu refreshes repeat the same strings
    # many times each frame. Cache only the visual result, never game data.
    def draw_scene
      defined?(SceneManager) && SceneManager.respond_to?(:scene) ? SceneManager.scene : (defined?($scene) ? $scene : nil)
    end
    def sync_draw_scene
      scene=draw_scene
      return if @draw_scene.equal?(scene)
      @draw_scene=scene
      @draw_pending=[]
      @visible_draw_keys=[]
      @seen_draw_keys={}
      @draw_cache={}
    end
    def note_visible_draw(key)
      return unless @config['translation'] && @config['displayMode']!='original'
      sync_draw_scene
      return if @seen_draw_keys[key] || !useful_text?(key) || already_target?(key)
      @seen_draw_keys.clear if @seen_draw_keys.size>=512
      @seen_draw_keys[key]=true
      translate(key) # same guarded history/dictionary pipeline as dialogue
      if (@config['live'] || @config['auto']) && !dictionary_value(key)
        @visible_draw_keys.delete(key)
        @visible_draw_keys << key
        @visible_draw_keys.shift while @visible_draw_keys.size>48
      end
    rescue StandardError
      nil
    end
    EARLY_UI_LABELS={
      'Yes'=>'Có','No'=>'Không','YES'=>'CÓ','NO'=>'KHÔNG',
      '[Disable/enable full-screen mode with F5]'=>'[Bật/tắt toàn màn hình bằng F5]',
      'Disable/enable full-screen mode with F5'=>'Bật/tắt toàn màn hình bằng F5',
      'Switch to full-screen mode?'=>'Chuyển sang chế độ toàn màn hình?'
    }.freeze
    def menu_label_fallback(key,translated)
      # Small exact UI-label correction, never change a dictionary entry
      # or a reviewed value other than the unambiguous machine error.
      return translated unless @config['translation'] && @config['displayMode']!='original' &&
        %w[en auto].include?(@config['sourceLanguage']) && @config['targetLanguage']=='vi'
      # Standard confirmation labels and explicit keyboard help are
      # visual-only, including pre-title custom windows with no Scene yet.
      # Never modify an existing reviewed dictionary entry.
      return EARLY_UI_LABELS[key] if translated==key && EARLY_UI_LABELS.key?(key)
      scene=draw_scene
      return translated unless scene && scene.class.name.to_s.match?(/\AScene_(?:Menu|Save|Load|File|Title|End|Options?|Config|System)(?:\z|[_A-Z])/)
      if key=='Cancel' && translated==key
        'Hủy'
      elsif key=='Save' && (translated==key || translated.downcase=='tiết kiệm')
        'Lưu game'
      else
        translated
      end
    rescue StandardError
      translated
    end
    def translate_drawn(value,capture=true)
      # Never coerce Bitmap, Color, numeric values or custom objects to text.
      return value unless @config['translation'] && @config['displayMode']!='original' && value.is_a?(String) && value.length>1
      sync_draw_scene if capture
      @draw_cache ||= {}
      if @draw_cache_revision!=@dictionary_revision || @draw_cache_mode!=@config['displayMode']
        @draw_cache.clear
        @draw_cache_revision=@dictionary_revision; @draw_cache_mode=@config['displayMode']
      end
      key=text(value)
      # Built-in visual labels are already available immediately; avoid
      # queueing a redundant provider request for them on startup.
      local_label=%w[en auto].include?(@config['sourceLanguage']) && @config['targetLanguage']=='vi' && EARLY_UI_LABELS.key?(key)
      note_visible_draw(key) if capture && !@seen_draw_keys[key] && !local_label
      cached=@draw_cache[key]
      return cached unless cached.nil? || cached==value
      @draw_cache.clear if @draw_cache.size>=1024
      known=dictionary_value(key)
      result=menu_label_fallback(key,known ? known.dup : value)
      @draw_cache[key]=result.is_a?(String) ? result.dup : value
    rescue StandardError
      value
    end
    # Native menu bitmaps often never redraw after their initial refresh.
    # Track only a bitmap cleared by the game in the current scene, and
    # only disjoint draw rectangles that were blank beforehand. No screen
    # reads, GPU copies, scene refreshes, or game script/event replay.
    def draw_rect(args)
      if args[0].is_a?(Rect)
        r=args[0]; v=[r.x,r.y,r.width,r.height]
      else
        v=args[0,4]
      end
      v if v.size==4 && v.all? { |n| n.is_a?(Integer) } && v[2]>0 && v[3]>0
    rescue StandardError
      nil
    end
    def overlap_rect?(a,b)
      a[0]<b[0]+b[2] && b[0]<a[0]+a[2] && a[1]<b[1]+b[3] && b[1]<a[1]+a[3]
    end
    def bitmap_state(bitmap)
      state=bitmap.instance_variable_get(:@yuri_draw_region)
      state if state && !state[:unsafe] && state[:scene].equal?(@draw_scene)
    end
    def remember_bitmap_clear(bitmap)
      sync_draw_scene
      return unless NATIVE_BITMAP_MUTATORS[:clear_rect] && @config['translation'] && @draw_scene && !in_battle? && bitmap.respond_to?(:disposed?) && !bitmap.disposed?
      bitmap.instance_variable_set(:@yuri_draw_region,{scene:@draw_scene,occupied:[],pending:[]})
    rescue StandardError
      nil
    end
    def native_bitmap_path?(bitmap,name,original)
      next_method=bitmap.method(name).super_method
      next_method && next_method.unbind==original
    rescue StandardError
      false
    end
    def bitmap_mutation(bitmap,name,args)
      state=bitmap_state(bitmap)
      return unless state
      rect=case name
      when :fill_rect,:gradient_fill_rect,:clear_rect,:stretch_blt then draw_rect(args)
      when :set_pixel then [args[0],args[1],1,1] if args[0].is_a?(Integer) && args[1].is_a?(Integer)
      when :blt
        r=args[3]
        [args[0],args[1],r.width,r.height] if r.is_a?(Rect) && args[0].is_a?(Integer) && args[1].is_a?(Integer)
      end
      if rect
        record_bitmap_region(state,rect)
      else
        state[:unsafe]=true
        state[:pending].each { |record| record[:valid]=false }
      end
    rescue StandardError
      state[:unsafe]=true if state
    end
    def record_bitmap_region(state,rect)
      state[:pending].each { |record| record[:valid]=false if record[:valid] && overlap_rect?(record[:region],rect) }
      blank=!state[:occupied].any? { |old| overlap_rect?(old,rect) }
      if state[:occupied].size>=128
        state[:unsafe]=true
        state[:pending].each { |record| record[:valid]=false }
        return false
      end
      state[:occupied] << rect
      blank
    end
    # Native text_size is the expensive SDL_ttf measurement path, shared by
    # wrapping, fitting and repaint tracking. Reuse dimensions for the same
    # string/font signature; a font/style change naturally misses the cache.
    def cached_native_dimensions(bitmap,measured)
      font=bitmap.respond_to?(:font) ? bitmap.font : nil
      family=font.name if font && font.respond_to?(:name)
      size=font.size if font && font.respond_to?(:size)
      unless (family.is_a?(String) || (family.is_a?(Array) && family.all? { |n| n.is_a?(String) })) && size.is_a?(Integer) && measured.is_a?(String) && measured.bytesize<=4096
        native=TEXT_SIZE.bind(bitmap).call(measured)
        return [native.width,native.height]
      end
      key=[family,size,(font.bold if font.respond_to?(:bold)),(font.italic if font.respond_to?(:italic)),measured]
      @region_measurements||={}
      cached=@region_measurements[key]
      return cached if cached
      native=TEXT_SIZE.bind(bitmap).call(measured)
      result=[native.width,native.height].freeze
      @region_measurements.clear if @region_measurements.size>=256
      copied=family.is_a?(Array) ? family.map { |n| n.dup.freeze }.freeze : family.dup.freeze
      @region_measurements[[copied,*key[1,3],measured.dup.freeze].freeze]=result
    end
    def draw_region(bitmap,rect,value,align=0)
      return nil unless rect && bitmap.respond_to?(:width) && bitmap.respond_to?(:height) && bitmap.respond_to?(:font)
      x,y,w,h=rect
      return nil if x<0 || y<0 || x>=bitmap.width || y>=bitmap.height || w>16384 || h>16384
      size=bitmap.font.size
      return nil unless size.is_a?(Integer) && size.between?(6,72)
      # Only native numeric classes get a measurement conversion. Never
      # coerce an arbitrary Ruby object, Bitmap or game-defined class.
      measured=value.is_a?(String) ? value : ((value.instance_of?(Integer) || value.instance_of?(Float)) ? value.to_s : nil)
      return [x,[0,y-8].max,w,[bitmap.height,y+h+8].min-[0,y-8].max] unless measured && measured.size<=4096
      width_measured,height_measured=cached_native_dimensions(bitmap,measured)
      return nil unless height_measured.is_a?(Integer) && height_measured>0
      # mkxp native drawText vertically centers the raw glyph surface,
      # then may add one pixel shadow and two pixels outline.
      extra=(bitmap.font.respond_to?(:shadow) && bitmap.font.shadow ? 1 : 0)+(bitmap.font.respond_to?(:outline) && bitmap.font.outline ? 2 : 0)
      # Reserve the whole row if the glyph fits; otherwise reserve its
      # actual native vertical extent. Adjacent non-overlapping rows work.
      gy=y+((h-height_measured)/2.0).floor
      top=[0,[y,gy].min].max; bottom=[bitmap.height,[y+h,gy+height_measured+extra].max].min
      width=width_measured.is_a?(Integer) ? [w,width_measured+extra+2].min : w
      left=align==1 ? x+(w-width)/2 : align==2 ? x+w-width : x
      left=[x,left-2].max; right=[bitmap.width,x+w,left+width+4].min
      return nil unless right>left && bottom>top
      [left,top,right-left,bottom-top]
    rescue StandardError
      nil
    end
    def before_bitmap_draw(bitmap,args,index,original,rendered)
      state=bitmap_state(bitmap)
      return unless state
      # Legacy engines paint many individual glyphs per frame. Native
      # Window_Message handles their translation before rendering; deferred
      # bitmap repaint cannot safely replace a glyph stream. Invalidate any
      # reservations instead of making a TTF measurement for every glyph.
      if original.is_a?(String) && original.length<=1
        bitmap_mutation(bitmap,:unknown,[])
        return
      end
      unless native_bitmap_path?(bitmap,:draw_text,DRAW_TEXT)
        bitmap_mutation(bitmap,:unknown,[])
        return
      end
      rect=draw_rect(args)
      region=draw_region(bitmap,rect,rendered,args[index+1] || 0)
      unless region
        state[:unsafe]=true
        state[:pending].each { |record| record[:valid]=false }
        return
      end
      blank=record_bitmap_region(state,region)
      return unless blank && @config['displayMode']!='original' &&
        original.is_a?(String) && original==rendered
      key=text(original)
      return unless key.length.between?(2,4096) && useful_text?(key) &&
        !dictionary_value(key) && !already_target?(key)
      # At most 32 pending native rows; no extra native draw until a
      # translation actually becomes available.
      @draw_pending.reject! { |record| !record[:valid] }
      return if @draw_pending.size>=32 || !NATIVE_BITMAP_MUTATORS[:clear_rect]
      align=args[index+1]
      return unless align.nil? || (align.is_a?(Integer) && align.between?(0,2))
      font=bitmap.font.dup
      record={bitmap:bitmap,state:state,region:region,rect:rect,align:align,key:key,font:font,valid:true}
      state[:pending] << record
      @draw_pending << record
    rescue StandardError
      nil
    end
    def refresh_drawn_text
      return if !@draw_pending || @draw_pending.empty?
      sync_draw_scene
      return unless @config['translation'] && @config['displayMode']!='original'
      return if @draw_refresh_revision==@dictionary_revision
      # At most four rows per tick, no synchronous model/network waits.
      budget=4
      @draw_pending.each do |record|
        next unless record[:valid]
        bitmap=record[:bitmap]
        unless !bitmap.disposed? && bitmap_state(bitmap).equal?(record[:state])
          record[:valid]=false
          next
        end
        translated=dictionary_value(record[:key])
        next unless translated && translated!=record[:key]
        break if budget<=0
        budget-=1; record[:valid]=false
        original_font=nil; args=nil; cleared=false
        begin
          original_font=bitmap.font.dup
          bitmap.font=record[:font]
          args=record[:rect]+[translated]
          args << record[:align] unless record[:align].nil?
          # The reserved region was blank before the original draw and no
          # later tracked mutation touched it. Clear only that area; invoke
          # native methods directly, not a subclass or script wrapper.
          with_font(bitmap,translated,false) do
            parts=translated_bitmap_args(bitmap,args,4,record[:key],translated)
            safe=parts.all? do |part|
              region=draw_region(bitmap,draw_rect(part),part[4],part[5] || 0)
              # The new glyph may grow horizontally in its original row,
              # but no other draw, image, or mutation may occupy that area.
              region && record[:state][:occupied].none? { |occupied| !occupied.equal?(record[:region]) && overlap_rect?(occupied,region) }
            end
            if safe
              NATIVE_BITMAP_MUTATORS[:clear_rect].bind(bitmap).call(*record[:region])
              cleared=true
              parts.each do |part|
                with_bitmap_fit(bitmap,part,4) { DRAW_TEXT.bind(bitmap).call(*part) }
                region=draw_region(bitmap,draw_rect(part),part[4],part[5] || 0)
                record_bitmap_region(record[:state],region) if region
              end
            end
          end
        rescue StandardError
          # Optional repaint must not interrupt the game. Restore the
          # original text if translation/native rendering failed.
          begin
            if cleared && args
              bitmap.font=record[:font]
              NATIVE_BITMAP_MUTATORS[:clear_rect].bind(bitmap).call(*record[:region])
              args[4]=record[:key]
              DRAW_TEXT.bind(bitmap).call(*args)
            end
          rescue StandardError
            nil
          end
        ensure
          if original_font
            begin; bitmap.font=original_font; rescue StandardError; end
          end
        end
      end
      @draw_pending.reject! { |record| !record[:valid] }
      @draw_refresh_revision=@dictionary_revision if budget>0 || @draw_pending.empty?
    end
    # Respect native rectangle and alignment; only a genuinely tall box
    # with room for several measured lines may wrap. Never grow a row,
    # shift neighboring UI, or split a control-token sequence.
    def wrap_width_limit(width)
      value=@config['wrapWidth']
      scale=value.is_a?(Numeric) && value.to_f.finite? ? [[value.to_f,0.5].max,1.0].min : 1.0
      [width,[(width*scale).floor,1].max].min
    rescue StandardError
      width
    end
    def translated_bitmap_args(bitmap,args,index,original,translated)
      return [args] unless original.is_a?(String) && translated.is_a?(String) && (original!=translated || (@config['translation'] && @config['displayMode']!='original' && already_target?(translated)))
      r=draw_rect(args)
      return [args] unless r && bitmap.respond_to?(:width) && bitmap.respond_to?(:height)
      x,y,w,h=r
      # Some custom dialogue draws a centered rectangle extending beyond
      # its contents. Constrain only translated centered text to the
      # intersecting visible rectangle, not arbitrary offscreen sprites.
      align=args[index+1]
      if x<0 && align==1 && x+w>0 && w>=bitmap.width
        w=[x+w,bitmap.width].min; x=0
      end
      return [args] unless x>=0 && y>=0 && x<bitmap.width && y<bitmap.height
      # A script may pass a width larger than its actual contents bitmap.
      # Clamp translated text to the available region, retaining alignment.
      safe_w=[w,bitmap.width-x].min
      safe_h=[h,bitmap.height-y].min
      align=args[index+1]
      return [args] unless align.nil? || (align.is_a?(Integer) && align.between?(0,2))
      make=lambda { |xx,yy,ww,hh,line| out=[xx,yy,ww,hh,line];out << align unless align.nil?;out }
      fallback=make.call(x,y,safe_w,safe_h,translated)
      return [fallback] unless @config['wordWrap']!=false && translated.length>=24 &&
        translated.match?(/\s/) && !translated.match?(/[\\\r\n\f]/) &&
        bitmap.respond_to?(:font) && bitmap.font.size.is_a?(Integer) && safe_h>=bitmap.font.size*2+6
      wrap_w=wrap_width_limit(safe_w)
      measure=lambda { |line| cached_native_dimensions(bitmap,line) }
      single_width,single_height=measure.call(translated)
      return [fallback] unless single_width>wrap_w && single_height>0
      line_height=single_height+4
      max_lines=[safe_h/line_height,8].min
      return [fallback] if max_lines<2
      lines=[]; line=''
      # Keep bracketed values (e.g. [player name]) together. Other game
      # controls stay byte-for-byte and are never split by this path.
      translated.scan(/\[[^\]\r\n]*\]|\S+/).each do |word|
        candidate=line.empty? ? word : line+' '+word
        if measure.call(candidate)[0]<=wrap_w
          line=candidate
        elsif !line.empty?
          lines << line
          return [fallback] if lines.size>=max_lines || measure.call(word)[0]>wrap_w
          line=word
        else
          return [fallback]
        end
      end
      lines << line unless line.empty?
      return [fallback] if lines.size<2 || lines.size>max_lines || lines.flat_map { |str| str.scan(TEXT_TOKENS) } != translated.scan(TEXT_TOKENS)
      lines.each_with_index.map { |str,i| make.call(x,y+i*line_height,safe_w,line_height,str) }
    rescue StandardError
      [args]
    end
    def draw_translated_bitmap(bitmap,args,index,original,translated)
      result=nil
      translated_bitmap_args(bitmap,args,index,original,translated).each do |native_args|
        if original.is_a?(String) && translated.is_a?(String) && ((@config['translation'] && @config['displayMode']!='original' && (original!=translated || already_target?(translated))) || (@config['selectedFont'] && translated.length>1))
          i=native_args[0].is_a?(Rect) ? 1 : 4
          result=with_bitmap_fit(bitmap,native_args,i) { yield(native_args) }
        else
          result=yield(native_args)
        end
      end
      result
    end
    # A long translated single-row menu/label should fit its original box,
    # not be drawn at the original large size or overwrite adjacent controls.
    # Never change persistent font state, and invoke native draw exactly once.
    def with_bitmap_fit(bitmap,args,index)
      font=nil; prior=nil; changed=false
      begin
        r=draw_rect(args); value=args[index]
        if r && value.is_a?(String) && !value.match?(/[\\\r\n\x1b]/) && bitmap.respond_to?(:font)
          font=bitmap.font; prior=font.size
          measured_width,_=cached_native_dimensions(bitmap,value)
          width=[r[2]-4,1].max
          if prior.is_a?(Integer) && prior>8 && measured_width.is_a?(Numeric) && measured_width>width
            size=[8,(prior*width.to_f/measured_width).floor].max
            if size<prior
              font.size=size; changed=true
            end
          end
        end
      rescue StandardError
        # Unsupported/custom font object: let the original game draw it.
        begin; font.size=prior if font && prior; rescue StandardError; end
      end
      begin
        yield
      ensure
        begin; font.size=prior if changed; rescue StandardError; end
      end
    end
    def available_font?(name)
      @frame_font_exists||={}
      return @frame_font_exists[name] if @frame_font_exists.key?(name)
      @frame_font_exists[name]=Font.exist?(name)
    end
    def vietnamese_text?(value)
      value.is_a?(String) && text(value).match?(/[À-ÖØ-öø-ÿĂăĐđĨĩŨũƠơƯư\u0300-\u036f\u1ea0-\u1ef9]/u)
    end
    def translated_dialogue_font?(bitmap)
      d=@current_dialogue
      d && d[:vietnamese_font] && d[:window] && d[:window].contents.equal?(bitmap)
    rescue StandardError
      false
    end
    def with_font(bitmap, value, scale_size=true)
      # The chosen family applies to native bitmap text (including numeric UI). Failure
      # resolving or applying an optional font must not cancel a battle draw.
      font = nil
      prior = nil
      changed = false
      begin
        if (value.is_a?(String) || value.instance_of?(Integer) || value.instance_of?(Float)) && bitmap.respond_to?(:font) && defined?(Font)
          preferred = @config['fontFamily'].is_a?(String) && !@config['fontFamily'].strip.empty? ? @config['fontFamily'].strip : nil
          fallback=@config['fontVietnameseFallback']
          needs_vietnamese=@config['translation'] && @config['displayMode']!='original' &&
            @config['targetLanguage']=='vi' && (vietnamese_text?(value) || translated_dialogue_font?(bitmap))
          # When the native game/default font lacks Vietnamese, the bundled
          # verified Noto Sans is mounted privately. Explicit compatible
          # user fonts keep priority; an incompatible one remains for the
          # game's other characters/labels but not broken Vietnamese glyphs.
          chosen = if needs_vietnamese && fallback.is_a?(String) && !fallback.empty? &&
            (!@config['selectedFont'] || @config['selectedFontVietnamese']==false) && available_font?(fallback)
            fallback
          elsif @config['selectedFont'] && preferred && available_font?(preferred)
            preferred
          elsif needs_vietnamese && available_font?('Arial Unicode MS')
            'Arial Unicode MS'
          end
          if chosen
            font = bitmap.font
            prior = font.name
            unless prior==chosen || (prior.is_a?(Array) && prior.first==chosen)
              font.name=chosen
              changed=true
            end
          end
        end
      rescue StandardError
        # Preserve the game's original draw if the optional translation font
        # cannot be obtained, including objects disposed by battle scripts.
        if font && prior
          begin; font.name = prior; rescue StandardError; end
        end
      end
      begin
        with_dialogue_size(bitmap,scale_size ? effective_font_size(bitmap) : nil) { yield }
      ensure
        # Do not mask a genuine game exception or repeat the original draw.
        if changed
          begin; font.name = prior; rescue StandardError; end
        end
      end
    end
    # Read upcoming visible event parameters only. Never run an event, evaluate
    # script commands, alter a branch, or replace the interpreter's list.
    def prefetch_candidates(list, from, keys, limit, deadline, depth=0)
      return unless list.is_a?(Array)
      (list[from,128] || []).each do |command|
        break if keys.size>=limit || Process.clock_gettime(Process::CLOCK_MONOTONIC)>=deadline
        params=command.parameters
        next unless params.is_a?(Array)
        # XP/VX often call a shared dialogue scene using command 117.
        # Inspect the already loaded common-event list once; never execute
        # commands or recurse through unbounded nested event calls.
        if depth==0 && %w[XP VX].include?(@config['edition']) && command.code==117 &&
            defined?($data_common_events) && $data_common_events.is_a?(Array) &&
            params[0].is_a?(Integer) && params[0]>0
          common=$data_common_events[params[0]]
          if common && common.respond_to?(:list)
            prefetch_candidates(common.list,0,keys,limit,deadline,1)
          end
          next
        end
        candidates=case command.code
        when 401,405 then [params[0]]
        when 101 then @config['edition']=='XP' ? [params[0]] : []
        when 102 then params[0].is_a?(Array) ? params[0] : []
        else []
        end
        candidates.each do |value|
          next unless value.is_a?(String)
          key=text(value)
          next unless key.size.between?(2,4096) && useful_text?(key) && !@target_set.key?(key)
          next if dictionary_value(key)
          keys << key unless keys.include?(key)
          break if keys.size>=limit
        end
      end
    end
    def publish_prefetch
      visible=(@visible_draw_keys || []).reject { |key| dictionary_value(key) || already_target?(key) }
      keys=((@event_ahead || []) + visible + (@map_ahead || [])).uniq.reject { |key| dictionary_value(key) || already_target?(key) }.first(48)
      return if keys==@prefetch_keys
      @prefetch_keys=keys
      write('prefetch.json',keys)
    end
    # Sample only loaded, active map event pages near the player. Do not
    # load maps from disk, run a page, evaluate branching, or touch scripts.
    def prefetch_map
      return unless @config['translation'] && (@config['live'] || @config['auto']) && @config['displayMode']!='original'
      return if unresolved_legacy_dialogue?
      return unless defined?($game_map) && $game_map && defined?($game_player) && $game_player
      return if in_battle?
      events=$game_map.respond_to?(:events) ? $game_map.events : nil
      return unless events.is_a?(Hash)
      now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      return if @map_ahead_time && now-@map_ahead_time<0.75
      map_id=$game_map.respond_to?(:map_id) ? $game_map.map_id : $game_map.object_id
      if @ahead_map_id!=map_id
        @ahead_map_id=map_id; @event_ahead=[]; @prefetch_position=nil
      end
      px=$game_player.x; py=$game_player.y
      pos=[map_id,px,py]
      return if @map_ahead_position==pos && @map_ahead_time && now-@map_ahead_time<2.0
      @map_ahead_position=pos; @map_ahead_time=now
      deadline=now+0.003
      nearby=[]
      events.each_value do |e|
        break if Process.clock_gettime(Process::CLOCK_MONOTONIC)>=deadline
        next unless e && e.respond_to?(:x) && e.respond_to?(:y)
        distance=(px-e.x).abs+(py-e.y).abs
        nearby << [distance,e] if distance<=14
      end
      keys=[]
      nearby.sort_by { |pair| pair[0] }.first(12).each do |pair|
        e=pair[1]
        prefetch_candidates(e.instance_variable_get(:@list),0,keys,48,deadline)
        break if keys.size>=48 || Process.clock_gettime(Process::CLOCK_MONOTONIC)>=deadline
      end
      @map_ahead=keys
      publish_prefetch
    rescue StandardError
      nil
    end
    def legacy_primary_interpreter
      root=if @config['edition']=='XP'
        $game_system.map_interpreter if defined?($game_system) && $game_system && $game_system.respond_to?(:map_interpreter)
      else
        $game_map.interpreter if defined?($game_map) && $game_map && $game_map.respond_to?(:interpreter)
      end
      return nil unless root && root.instance_variable_get(:@list).is_a?(Array)
      # Child interpreters are the foreground common events. Keep their
      # upcoming lines ahead of unrelated looping/parallel map events.
      4.times do
        child=root.instance_variable_get(:@child_interpreter)
        break unless child && child.instance_variable_get(:@list).is_a?(Array)
        root=child
      end
      root
    rescue StandardError
      nil
    end
    def prefetch_legacy_event(interpreter, setup=false)
      return unless @config['translation'] && (@config['live'] || @config['auto']) && @config['displayMode']!='original'
      return unless %w[XP VX].include?(@config['edition'])
      primary=legacy_primary_interpreter
      return if primary && !primary.equal?(interpreter)
      list=interpreter.instance_variable_get(:@list)
      index=interpreter.instance_variable_get(:@index)
      return unless list.is_a?(Array) && index.is_a?(Integer) && index>=0 && index<list.length
      now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      signature=[interpreter.object_id,list.object_id,index]
      previous=@legacy_ahead_position
      same_event=previous && previous[0,2]==signature[0,2]
      return if same_event && previous[2]==index && (!setup || (@legacy_ahead_time && now-@legacy_ahead_time<0.10))
      # New foreground event setup is not throttled behind the last map or
      # parallel event. Repeated updates on the same list remain budgeted.
      return if same_event && !setup && @legacy_ahead_time && now-@legacy_ahead_time<0.10
      if defined?($game_map) && $game_map
        map_id=$game_map.respond_to?(:map_id) ? $game_map.map_id : $game_map.object_id
        if @ahead_map_id!=map_id
          @ahead_map_id=map_id; @map_ahead=[]
        end
      end
      @legacy_ahead_position=signature; @legacy_ahead_time=now
      keys=[]
      prefetch_candidates(list,index,keys,40,now+0.003)
      @event_ahead=keys
      publish_prefetch
    rescue StandardError
      nil
    end
    def prefetch_event(interpreter)
      return prefetch_legacy_event(interpreter) if %w[XP VX].include?(@config['edition'])
      return unless @config['translation'] && (@config['live'] || @config['auto']) && @config['displayMode'] != 'original'
      list=interpreter.instance_variable_get(:@list)
      index=interpreter.instance_variable_get(:@index)
      return unless list.is_a?(Array) && index.is_a?(Integer) && index>=0
      # Sample once per event position, not on every graphics frame.
      signature=[interpreter.object_id,list.object_id,index]
      previous=@prefetch_position
      return if previous && previous[0,2]==signature[0,2] && index>=previous[2] && index<previous[2]+6
      now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      # Parallel/looping events must not monopolize the render thread.
      return if @prefetch_time && now-@prefetch_time<0.10
      @prefetch_position=signature
      @prefetch_time=now
      deadline=now+0.003
      keys=[]
      prefetch_candidates(list,index,keys,32,deadline)
      @event_ahead=keys
      publish_prefetch
    rescue StandardError
      nil
    end
    def hook_prefetch
      klass=defined?(Game_Interpreter) ? Game_Interpreter : (defined?(Interpreter) ? Interpreter : nil)
      return unless klass && (klass.method_defined?(:execute_command) || klass.private_method_defined?(:execute_command))
      return if @prefetch_class==klass.object_id
      @prefetch_class=klass.object_id
      original=klass.instance_method(:execute_command)
      legacy=%w[XP VX].include?(@config['edition'])
      setup=klass.instance_method(:setup) if legacy && (klass.method_defined?(:setup) || klass.private_method_defined?(:setup))
      setup_private=setup && klass.private_method_defined?(:setup)
      klass.prepend(Module.new do
        if setup
          define_method(:setup) do |*args,&block|
            return setup.bind(self).call(*args,&block) if @yuri_prefetch_setup
            begin
              @yuri_prefetch_setup=true
              result=super(*args,&block)
              TsumigeyaRuntime.prefetch_legacy_event(self,true)
              result
            ensure
              @yuri_prefetch_setup=false
            end
          end
          private :setup if setup_private
        end
        define_method(:execute_command) do |*args,&block|
          return original.bind(self).call(*args,&block) if @yuri_prefetch_running
          begin
            @yuri_prefetch_running=true
            TsumigeyaRuntime.prefetch_event(self)
            super(*args,&block)
          ensure
            @yuri_prefetch_running=false
          end
        end
      end)
    end
    def current_keys(raw)
      # Keep every separator and page marker; don't send the same paragraph plus
      # every constituent line to a provider. Existing exact paragraph entries win.
      return [raw] if dictionary_value(raw)
      if raw.end_with?("\n") && dictionary_value(raw[0...-1])
        return [raw[0...-1]]
      end
      parts = raw.split(/(\r\n|\r|\n|\f)/,-1)
      parts.select { |p| useful_text?(p) }.uniq.first(32)
    end
    def translated_page?(value)
      return false unless value.is_a?(String)
      return true if already_target?(text(value))
      parts=value.split(/\r\n|\r|\n|\f/).select { |part| useful_text?(part) }
      !parts.empty? && parts.all? { |part| already_target?(text(part)) }
    rescue StandardError
      false
    end
    def resolve_dialogue(raw)
      return [raw,true] if @config['displayMode'] == 'original'
      exact = dictionary_value(raw)
      return [exact.dup,true] if exact
      if raw.end_with?("\n")
        body = raw[0...-1]
        exact = dictionary_value(body)
        return [exact.dup+"\n",true] if exact
      end
      complete = true
      resolved = raw.split(/(\r\n|\r|\n|\f)/,-1).map do |part|
        next part unless useful_text?(part)
        next part if already_target?(text(part))
        tr = dictionary_value(part)
        complete = false unless tr
        tr || part
      end.join
      [resolved,complete]
    end
    def current_translation
      return unless @current_dialogue
      result, complete = resolve_dialogue(@current_dialogue[:raw])
      # For fallback captions, never duplicate untranslated English source.
      # Strip engine escape control tokens rather than evaluate them again.
      translated = if complete && result != @current_dialogue[:raw]
        result.gsub(TEXT_TOKENS,'').tr("\f","\n").strip
      else
        ''
      end
      [result, complete, translated]
    end
    # Custom RGSS message systems size the window from translated text_size.
    # Unlike ordinary UI, the message window must stay inside the game canvas
    # (not the Android overlay). Do not resize unrelated windows or viewports.
    def translated_layout_value?(original,value)
      return false unless value.is_a?(String)
      return true if value!=original || translated_page?(value)
      # An already localized native Data file may have no matching entry in
      # the local dictionary. Vietnamese-specific letters identify that
      # layout without guessing generic accented Latin source text.
      @config['targetLanguage']=='vi' && @config['sourceLanguage']!='vi' &&
        text(value).match?(/[ĂăĐđƠơƯư\u1ea0-\u1ef9]/u)
    rescue StandardError
      false
    end
    def message_layout_enabled?(window)
      d=@current_dialogue
      @config['translation'] && @config['wordWrap']!=false && @config['displayMode']!='original' &&
        d && d[:window].equal?(window) && d[:layout_translated]
    rescue StandardError
      false
    end
    def message_canvas_width(window)
      return nil unless Graphics.respond_to?(:width)
      width=Graphics.width.to_i
      return nil unless width.between?(96,8192)
      vp=window.viewport if window.respond_to?(:viewport)
      if vp
        return nil unless vp.respond_to?(:rect) && vp.rect
        r=vp.rect
        return nil if (vp.respond_to?(:ox) && vp.ox!=0) || (vp.respond_to?(:oy) && vp.oy!=0)
        return nil unless r.x>=0 && r.width>0
        width=[width-r.x,r.width].min
      end
      width>=96 ? width : nil
    rescue StandardError
      nil
    end
    def bounded_message_dimension(window, kind, value, force=false)
      return value unless force || message_layout_enabled?(window)
      return value unless value.is_a?(Numeric) && value.finite?
      max=message_canvas_width(window)
      return value unless max
      limited=if kind==:width
        value>max ? max : value
      elsif kind==:x && window.respond_to?(:width) && window.width.is_a?(Numeric) && window.width>0
        [[value,0].max,[max-window.width,0].max].min
      else
        value
      end
      if limited!=value && @current_dialogue && @current_dialogue[:window].equal?(window)
        @current_dialogue[:geometry_clamped]=true
      end
      limited
    rescue StandardError
      value
    end
    def clamp_message_frame(window, force=false)
      return false unless force || message_layout_enabled?(window)
      return false unless window && window.respond_to?(:width) && window.respond_to?(:width=) &&
        window.respond_to?(:x) && window.respond_to?(:x=) && message_canvas_width(window)
      return false if window.respond_to?(:disposed?) && window.disposed?
      original_width,original_x=window.width,window.x
      width=bounded_message_dimension(window,:width,original_width,true)
      if width!=original_width
        if defined?(Window) && window.is_a?(Window) && Window.method_defined?(:width=)
          Window.instance_method(:width=).bind(window).call(width)
        else
          window.width=width
        end
      end
      x=bounded_message_dimension(window,:x,original_x,true)
      if x!=original_x
        if defined?(Window) && window.is_a?(Window) && Window.method_defined?(:x=)
          Window.instance_method(:x=).bind(window).call(x)
        else
          window.x=x
        end
      end
      width!=original_width || x!=original_x
    rescue StandardError
      false
    end
    def hook_message_geometry
      return unless defined?(Window_Message)
      return if @message_geometry_class==Window_Message.object_id
      @message_geometry_class=Window_Message.object_id
      methods=[:width=,:x=].select { |m| Window_Message.method_defined?(m) }
      return if methods.empty?
      Window_Message.prepend(Module.new do
        methods.each do |m|
          define_method(m) do |value|
            kind=m==:'width=' ? :width : :x
            super(TsumigeyaRuntime.bounded_message_dimension(self,kind,value))
          end
        end
      end)
    end
    # Scoped size changes: native drawing and measurement share the exact
    # selected size, but unrelated windows and persistent game fonts do not.
    def effective_font_size(bitmap)
      return nil if @layout_measuring
      page=page_font_size(bitmap)
      return page if page
      return nil unless @config['fontSizeExplicit'] || (@config['translation'] && @config['displayMode']!='original')
      scale=@config['fontScale']
      return nil unless scale.is_a?(Numeric) && scale.finite? && bitmap.respond_to?(:font)
      scale=[[scale.to_f,0.5].max,1.0].min
      return nil if scale==1.0
      base=bitmap.font.size
      return nil unless base.is_a?(Integer) && base>0
      [(base*scale).round,[base,8].min].max
    rescue StandardError
      nil
    end
    def page_font_size(bitmap)
      d=@current_dialogue
      return nil if @layout_measuring || !d || !d[:window] || !d[:layout_translated]
      return nil unless @config['translation'] && @config['displayMode']!='original' && d[:window].contents.equal?(bitmap)
      return d[:layout_font_size] if d[:layout_font_size]
      scale=@config['fontScale']
      return nil unless scale.is_a?(Numeric) && scale.finite? && bitmap.respond_to?(:font) && bitmap.font.size.is_a?(Integer)
      [[(bitmap.font.size*[[scale.to_f,0.5].max,1.0].min).round,8].max,72].min
    rescue StandardError
      nil
    end
    def with_dialogue_size(bitmap,size)
      font=nil; previous=nil; changed=false
      begin
        if size.is_a?(Integer) && size>0 && bitmap.respond_to?(:font)
          font=bitmap.font; previous=font.size
          if previous.is_a?(Integer) && previous!=size
            font.size=size; changed=true
          end
        end
      rescue StandardError
        # Optional size must never prevent the original drawing call.
      end
      yield
    ensure
      begin; font.size=previous if changed; rescue StandardError; end
    end
    def plain_layout_text?(value)
      value.is_a?(String) && !value.empty? && value.valid_encoding? &&
        !value.match?(/[\\\x00-\x08\x0b-\x1f]/) && !value.match?(/<\/?[A-Za-z][^<>]*>|\{[^{}]*\}/) &&
        value.scan(TEXT_TOKENS).empty?
    rescue StandardError
      false
    end
    # If a custom or legacy engine has fewer rows than the translated text
    # requires, try a bounded, readable font reduction. Never truncate words,
    # change script controls, or create extra native dialogue pages.
    def fitted_dialogue_layout(value,bitmap,width,limit,controls=false,compact_height=nil)
      old_measuring=@layout_measuring
      default={text:value,size:nil,line_height:nil,fits:false}
      return default unless value.is_a?(String) && bitmap && width.is_a?(Numeric) && width>=48
      return default unless !limit || limit>0
      plain=plain_layout_text?(value)
      unless plain && bitmap.respond_to?(:font) && bitmap.font.size.is_a?(Integer)
        wrapped=wrap_dialogue_text(value,bitmap,width,limit,controls)
        rows=wrapped.split("\n",-1);rows.pop if rows.last==''
        fits=!plain || (rows.all?{|row|TEXT_SIZE.bind(bitmap).call(row).width<=wrap_width_limit(width)} && (!limit || rows.length<=limit))
        return {text:wrapped,size:nil,line_height:nil,fits:fits}
      end
      @layout_measuring=true
      base=bitmap.font.size
      scale=@config['fontScale']
      scale=scale.is_a?(Numeric) && scale.finite? ? [[scale.to_f,0.5].max,1.5].min : 1.0
      requested=[[ (base*scale).round,8].max,72].min
      minimum=[10,(requested*0.60).floor].max
      sizes=[requested]
      if limit || compact_height
        [0.88,0.74,0.60].each do |ratio|
          size=[minimum,(requested*ratio).floor].max
          sizes << size if size<requested
        end
      end
      sizes.uniq.each do |size|
        candidate=nil
        with_dialogue_size(bitmap,size) do
          candidate=wrap_dialogue_text(value,bitmap,width,nil,controls)
          rows=candidate.split("\n",-1); rows.pop if rows.last==''
          next if rows.empty?
          with_font(bitmap,candidate) do
            sizes_px=rows.map { |row| cached_native_dimensions(bitmap,row) }
            next unless sizes_px.all? { |w,_| w.is_a?(Numeric) && w<=wrap_width_limit(width) }
            h=compact_height ? [sizes_px.map{|_,height|height.to_i}.max+2,size+2].max : nil
            allowed=compact_height && h>0 ? (compact_height/h).floor : limit
            next if allowed && rows.length>allowed
            default={text:candidate,size:(size==base ? nil : size),line_height:h,fits:true}
          end
        end
        break if default[:fits]
        break unless limit || compact_height
      end
      default
    rescue StandardError
      {text:value,size:nil,line_height:nil,fits:false}
    ensure
      @layout_measuring=old_measuring
    end
    # A custom message window can use oversized backing contents. RGSS
    # clips pixels to the visible inner window and screen, not that bitmap.
    # Clamp right/bottom content coordinates using every known bound, with
    # conservative fallback to the bitmap for older/custom APIs.
    def visible_contents_bounds(window,bitmap)
      pad=if window.respond_to?(:padding)
        window.padding
      elsif window.respond_to?(:standard_padding,true)
        window.send(:standard_padding)
      else
        @config['edition']=='XP' || @config['edition']=='VX' ? 16 : 12
      end
      pad=pad.is_a?(Numeric) && pad>=0 ? pad.to_i : 12
      bottom_pad=window.respond_to?(:padding_bottom) && window.padding_bottom.is_a?(Numeric) ? window.padding_bottom.to_i : pad
      ox=window.respond_to?(:ox) && window.ox.is_a?(Numeric) ? window.ox.to_i : 0
      oy=window.respond_to?(:oy) && window.oy.is_a?(Numeric) ? window.oy.to_i : 0
      right=bitmap.width; bottom=bitmap.height
      right=[right,window.width.to_i-pad*2+ox].min if window.respond_to?(:width) && window.width.is_a?(Numeric) && window.width>pad*2
      bottom=[bottom,window.height.to_i-pad-bottom_pad+oy].min if window.respond_to?(:height) && window.height.is_a?(Numeric) && window.height>pad+bottom_pad
      right=[right,[Graphics.width.to_i-[window.x.to_i,0].max-pad+ox,0].max].min if defined?(Graphics) && Graphics.respond_to?(:width) && window.respond_to?(:x)
      bottom=[bottom,Graphics.height.to_i-window.y.to_i-pad+oy].min if defined?(Graphics) && Graphics.respond_to?(:height) && window.respond_to?(:y)
      [right,bottom,pad,ox,oy]
    rescue StandardError
      [bitmap.width,bitmap.height,12,0,0]
    end
    def caption_geometry
      return {} unless @current_dialogue
      win=@current_dialogue[:window]
      return {} unless win && win.respond_to?(:contents) && win.contents
      return {} if win.respond_to?(:disposed?) && win.disposed?
      return {} if win.respond_to?(:visible) && !win.visible
      return {} if @current_dialogue[:pages].to_i>1
      right,bottom,padding,ox,oy=visible_contents_bounds(win,win.contents)
      if @current_dialogue[:page_pos]
        left,top,_=@current_dialogue[:page_pos].map(&:to_i)
      elsif @current_dialogue[:legacy]
        left,top=legacy_geometry(win,@current_dialogue[:legacy])
      else
        left=win.respond_to?(:new_line_x,true) ? win.send(:new_line_x).to_i : 0
        top=0
      end
      return {} unless left.is_a?(Integer) && top.is_a?(Integer)
      return {} if left<ox || top<oy || left>=right || top>=bottom
      {x:win.x.to_i+padding.to_i+left-ox,y:win.y.to_i+padding.to_i+top-oy,width:right-left,height:bottom-top,screenWidth:Graphics.width,screenHeight:Graphics.height,left:left,top:top}
    rescue StandardError
      {}
    end
    # Like the MV/MZ helper, measure with the renderer's own bitmap/font, not
    # character counts. This changes only the copy consumed by Window_Message;
    # the dictionary, event parameters and original message remain unchanged.
    def wrap_dialogue_text(value, bitmap, width, line_limit=nil, controls=false)
      return value unless value.is_a?(String) && value.valid_encoding? && value.bytesize.between?(1,8192)
      return value unless width.is_a?(Numeric) && width>=48 && bitmap.respond_to?(:text_size)
      width=wrap_width_limit(width)
      return value if width<48
      return value if value.match?(/[\r\x00-\x08\x0b-\x1a\x1c-\x1f]/)
      # Only known stock escape codes have predictable visible width. Custom
      # size/position/font/wordwrap commands are left to the original renderer.
      return value if !controls && value.match?(/[\\\x1b]/)
      return value if value.match?(/<\/?[A-Za-z][^<>]*>|\{[^{}]*\}/)
      original=value
      measured={}
      calls=0
      answer=nil
      with_font(bitmap,value) do
        size=lambda do |token|
          return measured[token] if measured.key?(token)
          calls+=1
          raise 'Dialogue measure budget' if calls>384
          measured[token]=case token
          when /\A\x1b[Cc]\[\d{1,4}\]\z/, /\A\x1b[.$|!><^]\z/ then 0
          when /\A\\[Cc]\[\d{1,4}\]\z/
            raise 'Unexpected raw RPG escape' unless controls==:legacy
            0
          when /\A\x1b[Ii]\[\d{1,4}\]\z/ then 26
          else
            raise 'Unknown RPG escape' if token.include?("\x1b") || token.include?("\\")
            measured_width,_=cached_native_dimensions(bitmap,token)
            raise 'Invalid bitmap measurement' unless measured_width.is_a?(Numeric) && measured_width>=0
            measured_width
          end
        end
        output=[]
        value.split("\n",-1).each do |paragraph|
          tokens=paragraph.scan(/\\[Cc]\[\d{1,4}\]|\x1b(?:[CcIi]\[\d{1,4}\]|[.$|!><^])|\[[^\[\]\n]*\]|[ \t]+|[^\x1b\\\[\s]+|./m)
          raise 'Invalid dialogue tokens' unless tokens.join==paragraph
          line=''; line_width=0; gap=''; gap_width=0
          # Keep a word (including an adjacent control/token) together while
          # possible. Split very long plain words only at grapheme boundaries.
          groups=[]
          tokens.each do |token|
            space=token.match?(/\A[ \t]+\z/)
            if groups.last && groups.last[0]==space
              groups.last[1]<<token
            else
              groups<<[space,[token]]
            end
          end
          groups.each do |space,units|
            length=units.sum { |unit| size.call(unit) }
            if space
              gap<<units.join; gap_width+=length
              next
            end
            if line_width>0 && line_width+gap_width+length>width
              output<<line
              line='';line_width=0;gap='';gap_width=0
            end
            if line.empty? && gap_width+length>width
              gap='';gap_width=0
            end
            line<<gap;line_width+=gap_width;gap='';gap_width=0
            units.each do |unit|
              n=size.call(unit)
              if n>width && !unit.start_with?("\x1b","[")
                unit.scan(/\X/).each do |glyph|
                  w=size.call(glyph)
                  raise 'Glyph wider than dialogue' if w>width
                  if line_width>0 && line_width+w>width
                    output<<line;line='';line_width=0
                  end
                  line<<glyph;line_width+=w
                end
              else
                raise 'Control or token wider than dialogue' if n>width
                if line_width>0 && line_width+n>width
                  output<<line;line='';line_width=0
                end
                line<<unit;line_width+=n
              end
            end
          end
          # Existing trailing whitespace is kept if it fits; no new blank page.
          line<<gap if line_width+gap_width<=width
          output<<line
          raise 'Too many dialogue lines' if output.size>256
        end
        # Stock renderers may have a terminal newline. It isn't a further line
        # of visible dialogue, and we retain it exactly.
        visible=output.size-(output.last=='' ? 1 : 0)
        answer=output.join("\n") if !line_limit || visible<=line_limit
      end
      answer || original
    rescue StandardError
      value
    end
    def remember_native_page(window, rendered, pos)
      d=@current_dialogue; context=@message_render
      return unless d && context && d[:window].equal?(window) && context[:fiber].equal?(Fiber.current) && d[:pages].to_i==1
      return unless rendered.is_a?(String) && context[:result].is_a?(String) && pos.is_a?(Hash)
      # Late redraw may only paint text already rendered literally. If the
      # game's converter expanded a name/variable or interpreted an escape,
      # calling that converter again could execute game-specific code.
      d[:literal_page]=(rendered == context[:result])
      d[:page_pos]=[pos[:x],pos[:y],pos[:height]] if [:x,:y,:height].all? { |k| pos[k].is_a?(Numeric) }
    rescue StandardError
      nil
    end
    def wrap_native_page(window, rendered, pos)
      d=@current_dialogue; context=@message_render
      return unless d && context && d[:window].equal?(window) && context[:fiber].equal?(Fiber.current)
      return unless @config['wordWrap']!=false && @config['displayMode']!='original'
      return unless d[:pages].to_i==1 && context[:result].is_a?(String) && translated_layout_value?(d[:raw],context[:result])
      return unless rendered.is_a?(String) && !rendered.frozen? && pos.is_a?(Hash)
      clamp_message_frame(window)
      bitmap=window.contents
      return unless bitmap && pos[:x].is_a?(Numeric) && pos[:y].is_a?(Numeric) && pos[:height].is_a?(Numeric)
      return unless pos[:x]>=0 && pos[:y]>=0 && pos[:height]>0
      right,bottom,_,ox,oy=visible_contents_bounds(window,bitmap)
      return if pos[:x]<ox || pos[:y]<oy
      available=right-pos[:x]-4
      lines=((bottom-pos[:y])/pos[:height]).floor
      return if lines<1
      # Native Ace's own page turn handles inserted plain lines. For a custom
      # renderer or messages with control codes, fit the original single page.
      paginates=window.respond_to?(:need_new_page?,true) && window.respond_to?(:process_new_line,true) && window.respond_to?(:input_pause,true)
      has_controls=rendered.include?("\x1b")
      limit=paginates && !has_controls ? nil : lines
      layout=fitted_dialogue_layout(rendered,bitmap,available,limit,true)
      d[:layout_font_size]=layout[:size]
      d[:layout_needs_repair]=!layout[:fits] && plain_layout_text?(rendered)
      wrapped=layout[:text]
      rendered.replace(wrapped) unless wrapped==rendered
    rescue StandardError
      nil
    end
    def legacy_geometry(window, edition)
      return [window.send(:new_line_x).to_i,0] if window.respond_to?(:new_line_x,true)
      return [4,0] if edition=='XP'
      return [$game_message.face_name.to_s.empty? ? 0 : 112,0] if edition=='VX' && $game_message.respond_to?(:face_name)
      [nil,nil]
    rescue StandardError
      [nil,nil]
    end
    def legacy_queue(edition)
      if edition=='XP' && defined?($game_temp) && $game_temp && $game_temp.respond_to?(:message_text)
        raw=$game_temp.message_text
        return text(raw) if raw.is_a?(String)
      elsif %w[VX VX\ Ace].include?(edition) && defined?($game_message) && $game_message && $game_message.respond_to?(:texts)
        lines=$game_message.texts
        return lines.map { |line| text(line) }.join("\n") if lines.is_a?(Array) && lines.all? { |line| line.is_a?(String) }
      end
    rescue StandardError
      nil
    end
    def legacy_choices?(edition)
      msg=edition=='XP' ? $game_temp : $game_message
      return true unless msg
      [:choice?,:num_input?,:item_choice?].any? { |m| msg.respond_to?(m) && msg.public_send(m) } ||
        [:choice_max,:num_input_variable_id,:num_input_digits_max].any? { |m| msg.respond_to?(m) && msg.public_send(m).to_i>0 }
    rescue StandardError
      true
    end
    def legacy_page_active?(d)
      window=d[:window];edition=d[:legacy]
      return false unless legacy_queue(edition)==d[:legacy_queue]
      return false if window.respond_to?(:disposed?) && window.disposed?
      return false if window.respond_to?(:visible) && !window.visible
      if edition=='XP'
        window.instance_variable_get(:@contents_showing)==true
      else
        window.respond_to?(:openness) && (window.openness>0 || window.instance_variable_get(:@opening)) &&
          !window.instance_variable_get(:@closing)
      end
    rescue StandardError
      false
    end
    def legacy_page_finished?(d)
      return false unless d[:finished] && legacy_page_active?(d) && !legacy_choices?(d[:legacy])
      if d[:legacy]=='XP'
        # Stock XP refresh fills its bitmap immediately before @contents_showing.
        true
      else
        # Stock VX draws until @text becomes nil, then pauses on a finished
        # page. Never rewind update_message, input, or the interpreter.
        window=d[:window]
        window.instance_variable_defined?(:@text) &&
          (window.instance_variable_get(:@text).nil? || window.instance_variable_get(:@text)=='') &&
          window.respond_to?(:openness) && window.openness>0 && window.respond_to?(:pause) && window.pause
      end
    rescue StandardError
      false
    end
    def legacy_wrapped(window, original, translated)
      return translated unless window && translated.is_a?(String) && translated_layout_value?(original,translated)
      return translated if @config['wordWrap']==false || @config['displayMode']=='original'
      xp=@config['edition']=='XP'
      return translated unless xp || @config['edition']=='VX'
      message=xp ? $game_temp : $game_message
      return translated if !message || [:choice?,:num_input?,:item_choice?].any? { |m| message.respond_to?(m) && message.public_send(m) }
      return translated if [:choice_max,:num_input_variable_id,:num_input_digits_max].any? { |m| message.respond_to?(m) && message.public_send(m).to_i>0 }
      @legacy_layout_clamped=clamp_message_frame(window,true)
      bitmap=window.contents
      return translated unless bitmap
      left = if window.respond_to?(:new_line_x,true)
        window.send(:new_line_x).to_i
      elsif xp
        4
      elsif message.respond_to?(:face_name)
        message.face_name.to_s.empty? ? 0 : 112
      else
        return translated
      end
      height=window.respond_to?(:line_height,true) ? window.send(:line_height).to_i : (xp ? 32 : 24)
      return translated if height<=0 || left<0
      right,bottom,_,ox,oy=visible_contents_bounds(window,bitmap)
      return translated if left<ox || oy>0
      available=right-left-4
      lines=(bottom/height).floor
      return translated if lines<1
      # Stock XP/VX color changes do not occupy a glyph. Preserve them
      # byte-for-byte while measuring the visible text; any other raw
      # escape (variables, script/plugin commands) is still left untouched.
      @legacy_layout=fitted_dialogue_layout(translated,bitmap,available,lines,:legacy)
      @legacy_layout[:text]
    rescue StandardError
      translated
    end
    def plain_page_redraw(result)
      d=@current_dialogue
      return false unless d && d[:finished] && d[:pages].to_i==1
      return false if d[:legacy] && !legacy_page_finished?(d)
      # No escaping or input handlers are re-executed. Only a fully rendered,
      # plain one-page message with no choices can have its pixels replaced.
      return false if d[:raw].match?(/[\\\x0c\x00-\x08\x0b\x0e-\x1f]/) || result.match?(/[\\\x0c\x00-\x08\x0b\x0e-\x1f]/)
      # Bracketed speaker names or visible identifiers are safe only when the
      # native converted page was identical to the input. Never assume a
      # custom placeholder such as [name] remained literal.
      raw_tokens=d[:raw].scan(TEXT_TOKENS); result_tokens=result.scan(TEXT_TOKENS)
      unless raw_tokens.empty? && result_tokens.empty?
        return false unless !d[:legacy] && d[:literal_page] && raw_tokens==result_tokens &&
          raw_tokens.all? { |token| token.match?(/\A\[[^\[\]\r\n]+\]\z/) }
      end
      return false if !d[:legacy] && !d[:literal_page]
      unless d[:legacy]
        msg=defined?($game_message) ? $game_message : nil
        return false if [:choice?,:num_input?,:item_choice?].any? { |method| msg.respond_to?(method) && msg.public_send(method) }
      end
      geometry=caption_geometry
      return false if geometry.empty?
      window=d[:window]; bitmap=window.contents
      return false unless bitmap.respond_to?(:clear_rect)
      line_height=if d[:page_pos]
        d[:page_pos][2].to_i
      elsif window.respond_to?(:line_height,true)
        window.send(:line_height).to_i
      elsif d[:legacy]
        d[:legacy]=='XP' ? 32 : 24
      else
        0
      end
      return false unless line_height>0
      layout=nil
      if @config['wordWrap']!=false
        layout=fitted_dialogue_layout(result,bitmap,geometry[:width]-4,(geometry[:height]/line_height).floor,false)
        unless layout[:fits]
          layout=fitted_dialogue_layout(result,bitmap,geometry[:width]-4,(geometry[:height]/line_height).floor,false,geometry[:height])
        end
        result=layout[:text]
        line_height=layout[:line_height] || line_height
      end
      lines=result.split(/\r\n|\r|\n/,-1);lines.pop if lines.last==''
      return false if lines.empty? || lines.length*line_height>geometry[:height]
      drawn=false
      old_measuring=@layout_measuring; @layout_measuring=true
      begin
        with_dialogue_size(bitmap,layout && layout[:size]) do
          with_font(bitmap,result) do
            if lines.all? { |line| measured=TEXT_SIZE.bind(bitmap).call(line); measured.respond_to?(:width) && measured.width<=geometry[:width] }
              bitmap.clear_rect(geometry[:left],geometry[:top],geometry[:width],geometry[:height])
              lines.each_with_index { |line,i| DRAW_TEXT.bind(bitmap).call(geometry[:left],geometry[:top]+i*line_height,geometry[:width],line_height,line) }
              drawn=true
            end
          end
        end
      ensure
        @layout_measuring=old_measuring
      end
      drawn
    rescue StandardError
      false
    end
    def message_page(window)
      return unless @current_dialogue && @current_dialogue[:window].equal?(window)
      @current_dialogue[:pages]=@current_dialogue[:pages].to_i+1
      if @current_dialogue[:pages]>1
        publish_caption(false)
      end
    end
    def publish_caption(active, pending=false, translated='')
      sequence = @current_dialogue ? @current_dialogue[:sequence] : ''
      geometry=caption_geometry
      active=false if geometry.empty? && !pending
      payload = {active:active,pending:pending,translated:translated.to_s[0,4096],updated:Time.now.to_f,sequence:sequence}.merge(geometry)
      write('caption.json',payload)
      @last_caption = Time.now.to_f
    rescue StandardError
      nil
    end
    def publish_current(keys)
      keys=keys.reject { |key| !@dictionary.key?(key) && dictionary_value(key) }.first(32)
      return if @published_current==keys
      write('current.json',keys)
      @published_current=keys.map(&:dup)
    rescue StandardError
      nil
    end
    def clear_dialogue
      @current_dialogue = nil
      @legacy_current_keys=nil
      publish_current([])
      publish_caption(false)
    end
    def reload_current_response
      return unless @current_dialogue || @prefetch_keys || @legacy_current_keys || (@recent && !@recent.empty?)
      file = path('dialogue-response.json')
      return unless File.file?(file)
      stat = File.stat(file)
      return if @response_mtime == stat.mtime && @response_size == stat.size && @response_ino == stat.ino
      response = read('dialogue-response.json')
      @response_mtime=stat.mtime; @response_size=stat.size; @response_ino=stat.ino
      return unless response.is_a?(Hash) && response['source']==@config['sourceLanguage'] && response['target']==@config['targetLanguage']
      rows=response['translations']
      return unless rows.is_a?(Hash)
      # Keep completed prefetch rows even if the player moves to another
      # event before its response arrives. The bridge is pair-pinned and bounded.
      @fast_rows||={}
      changed=false
      rows.first(256).each do |key,value|
        if !dictionary_value(key) && safe_translation?(key,value)
          @visual_dirty = true if @recent && @recent.include?(key)
          @fast_rows.delete(key); @fast_rows[key]=value
          @fast_rows.shift while @fast_rows.size>256
          @dictionary[key]=value
          changed=true
          index_variant(key,value)
          @target_set[value]=true
          @target_set[trim_padding(value)]=true
        end
      end
      @dictionary_revision=(@dictionary_revision || 0)+1 if changed
    rescue StandardError
      nil
    end
    def update_caption(response_checked=false)
      return unless @current_dialogue
      legacy=@current_dialogue[:legacy]
      inactive=if legacy
        legacy_queue(legacy)!=@current_dialogue[:legacy_queue] ||
          (@current_dialogue[:finished] && !legacy_page_active?(@current_dialogue))
      else
        defined?($game_message) && $game_message && $game_message.respond_to?(:has_text?) && !$game_message.has_text?
      end
      if !@config['translation'] || @config['displayMode']=='original' || inactive
        clear_dialogue
        return
      end
      reload_current_response unless response_checked
      d=@current_dialogue
      if d[:layout_translated] && !d[:layout_repaired] && (d[:geometry_clamped] || d[:layout_needs_repair]) &&
          d[:finished] && (!legacy || legacy_page_finished?(d))
        d[:layout_repaired]=true
        clamp_message_frame(d[:window])
        plain_page_redraw(d[:shown_result])
      end
      # The legacy original remains playable while translation is outstanding.
      # Only re-resolve on a new dictionary revision or once native rendering
      # reaches a safe finished page; never repeatedly measure the same page.
      if legacy
        ready=legacy_page_finished?(@current_dialogue)
        phase_changed=@current_dialogue[:redraw_ready]!=ready
        revision_changed=@current_dialogue[:revision]!=@dictionary_revision
        @current_dialogue[:redraw_ready]=ready
        provider_active=!!(@config['auto'] || (@config['live'] && !live_wait_stopped?))
        provider_changed=@current_dialogue[:provider_active]!=provider_active
        @current_dialogue[:provider_active]=provider_active
        unless revision_changed || phase_changed || provider_changed || !@current_dialogue[:caption_initialized]
          # Keep the existing status dot alive, without running the dictionary
          # resolver and bitmap measurement continuously on an untranslated page.
          publish_caption(true,true,'') if @current_dialogue[:caption_pending] && (!@last_caption || Time.now.to_f-@last_caption>=1.0)
          return
        end
        @current_dialogue[:caption_initialized]=true
      else
        dirty=@current_dialogue[:late] || @current_dialogue[:revision]!=@dictionary_revision
        return unless dirty
      end
      @current_dialogue[:revision]=@dictionary_revision
      result,complete,translated=current_translation
      changed=result!=@current_dialogue[:shown_result]
      @current_dialogue[:layout_translated]=true if !@current_dialogue[:layout_translated] && translated_layout_value?(@current_dialogue[:raw],result)
      if @current_dialogue[:pages].to_i>1
        publish_caption(false)
        return
      end
      # Legacy pages are already rendered while the provider works. A safe
      # literal page can repaint each completed row, leaving only truly
      # unresolved rows in the source language. Never replay event commands.
      partial_legacy=legacy && !complete && result!=@current_dialogue[:raw]
      if changed && ((complete && !translated.empty?) || partial_legacy) && plain_page_redraw(result)
        @current_dialogue[:shown_result]=result.dup
        @current_dialogue[:vietnamese_font]=vietnamese_text?(result)
        @current_dialogue[:late]=!complete
        pending=!complete && @current_dialogue[:provider_active]
        @current_dialogue[:caption_pending]=pending
        @current_dialogue[:caption_text]=translated
        publish_caption(!!pending,!!pending,'')
        return
      end
      @current_dialogue[:late]=!complete || (changed && !translated.empty? && (!@current_dialogue[:finished] || (@current_dialogue[:legacy] && !legacy_page_finished?(@current_dialogue))))
      pending=!complete && (legacy ? @current_dialogue[:provider_active] : (@config['live'] || @config['auto']))
      active=pending
      now=Time.now.to_f
      if @current_dialogue[:caption_text]!=translated || @current_dialogue[:caption_pending]!=pending || !@last_caption || now-@last_caption>=1.0
        @current_dialogue[:caption_text]=translated
        @current_dialogue[:caption_pending]=pending
        publish_caption(active,pending,'')
      end
    end
    def begin_message(window)
      @message_render = {window:window,fiber:Fiber.current,result:nil}
    end
    def end_message(window)
      @message_render=nil if @message_render && @message_render[:window].equal?(window)
      @current_dialogue[:finished]=true if @current_dialogue && @current_dialogue[:window].equal?(window)
    end
    def live_wait_seconds
      # A slow provider must not force English into a page after 1.6 s.
      # The selected dialogue fiber yields to the normal game loop each frame.
      @config['liveProvider']=='mlkit' ? 12.0 : 35.0
    end
    def live_wait_stopped?
      now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      return @live_stopped if @live_state_check && now-@live_state_check<0.25
      @live_state_check=now; @live_stopped=false
      return false unless File.file?(path('dialogue-state.json'))
      state=read('dialogue-state.json')
      @live_stopped=state.is_a?(Hash) && state['stopped']==true &&
        state['source']==@config['sourceLanguage'] && state['target']==@config['targetLanguage'] &&
        state['provider']==@config['liveProvider'] && Time.now.to_f-state['updated'].to_f<40.0
    rescue StandardError
      false
    end
    def all_message_text(raw)
      context=@message_render
      return raw unless context && context[:fiber].equal?(Fiber.current) && raw.is_a?(String) && @config['translation']
      return context[:result].dup if context[:result]
      raw=text(raw)
      keys=current_keys(raw)
      keys.each { |key| translate(key) }
      @current_dialogue={raw:raw.dup,keys:keys,sequence:YuriRgssJson.nonce,late:false,window:context[:window],pages:0,finished:false}
      publish_current(keys)
      # The tiny current.json above is sufficient for the foreground worker.
      # Leave full history/missing queue I/O to the regular frame tick.
      reload_current_response
      result, complete, _ = current_translation
      # VX Ace stock Window_Message resumes @fiber once per frame. Only yield
      # from that exact fiber, never block the render thread or a main-fiber plugin.
      actual=context[:window].instance_variable_get(:@fiber)
      if !complete && (@config['live'] || @config['auto']) && actual && actual.equal?(Fiber.current)
        deadline=Process.clock_gettime(Process::CLOCK_MONOTONIC)+live_wait_seconds
        publish_caption(true,true,'')
        while !complete && @config['translation'] && @config['displayMode']!='original' && (@config['live'] || @config['auto']) && (@config['auto'] || !live_wait_stopped?) && Process.clock_gettime(Process::CLOCK_MONOTONIC)<deadline
          Fiber.yield
          reload_current_response
          result,complete,_=current_translation
        end
      end
      result=raw if !@config['translation'] || @config['displayMode']=='original'
      context[:result]=result.dup
      @current_dialogue[:shown_result]=result.dup
      @current_dialogue[:vietnamese_font]=vietnamese_text?(result)
      @current_dialogue[:layout_translated]=translated_layout_value?(raw,result)
      @current_dialogue[:revision]=@dictionary_revision
      @current_dialogue[:late]=!complete
      if complete
        publish_caption(false)
      else
        update_caption
      end
      result.dup
    rescue StandardError
      context[:result]=raw.dup if context
      raw
    end
    def capture_queued_message(message)
      return unless @config['translation'] && (@config['live'] || @config['auto']) && @config['displayMode']!='original'
      lines=message.respond_to?(:texts) ? message.texts : nil
      return unless lines.is_a?(Array)
      raw=lines.select { |line| line.is_a?(String) }.map { |line| text(line) }.join("\n")
      keys=current_keys(raw)
      publish_current(keys)
    rescue StandardError
      nil
    end
    def hook_game_message
      return unless defined?(Game_Message)
      return if @game_message_class==Game_Message.object_id
      @game_message_class=Game_Message.object_id
      mod=Module.new
      if Game_Message.method_defined?(:all_text)
        original=Game_Message.instance_method(:all_text)
        mod.define_method(:all_text) do |*args,&block|
          return original.bind(self).call(*args,&block) if @yuri_all_text
          begin
            @yuri_all_text=true
            TsumigeyaRuntime.all_message_text(super(*args,&block))
          ensure
            @yuri_all_text=false
          end
        end
      end
      if Game_Message.method_defined?(:add)
        original_add=Game_Message.instance_method(:add)
        mod.define_method(:add) do |*args,&block|
          return original_add.bind(self).call(*args,&block) if @yuri_early_add
          begin
            @yuri_early_add=true
            result=super(*args,&block)
            TsumigeyaRuntime.capture_queued_message(self)
            result
          ensure
            @yuri_early_add=false
          end
        end
      end
      if Game_Message.method_defined?(:clear)
        original_clear=Game_Message.instance_method(:clear)
        mod.define_method(:clear) do |*args,&block|
          return original_clear.bind(self).call(*args,&block) if @yuri_clear_text
          begin
            @yuri_clear_text=true
            TsumigeyaRuntime.clear_dialogue
            super(*args,&block)
          ensure
            @yuri_clear_text=false
          end
        end
      end
      Game_Message.prepend(mod)
    end
    def translate_message(window=nil)
      return unless @config['translation'] && @config['displayMode']!='original'
      edition=@config['edition']
      original=legacy_queue(edition)
      return unless original.is_a?(String) && !original.empty?
      previous=@current_dialogue
      return if previous && previous[:legacy]==edition && previous[:window].equal?(window) &&
        previous[:legacy_queue]==original && (!previous[:finished] || legacy_page_active?(previous))
      keys=current_keys(original)
      # Read any already-arrived foreground/prefetch response before the native
      # renderer starts. Missing rows must never suspend Window_Message#update:
      # a stock XP/VX interpreter is waiting on that window to consume its queue.
      if window && %w[XP VX].include?(edition)
        @legacy_current_keys=keys
      end
      reload_current_response
      keys.each { |key| translate(key) }
      translated,complete=resolve_dialogue(original)
      @legacy_layout=nil; @legacy_layout_clamped=false
      wrapped=legacy_wrapped(window,original,translated)
      if edition=='XP'
        $game_temp.message_text=wrapped
      elsif edition=='VX' || edition=='VX Ace'
        lines=$game_message.texts
        return unless lines.is_a?(Array)
        # Keep original row boundaries unless the measured wrap itself added
        # lines. Saved paragraph rows have the same native separator signature.
        if wrapped==translated && lines.any? { |line| line.include?("\n") }
          cursor=0
          split=translated.split("\n",-1)
          lines.replace(lines.map { |line| length=line.count("\n")+1; part=split[cursor,length].join("\n");cursor+=length;part })
        else
          lines.replace(wrapped.split("\n",-1))
        end
      else
        return
      end
      if window && %w[XP VX].include?(edition)
        @current_dialogue={raw:original.dup,keys:keys,sequence:YuriRgssJson.nonce,late:!complete,
          window:window,pages:1,finished:false,legacy:edition,legacy_queue:wrapped.dup,
          shown_result:translated.dup,vietnamese_font:vietnamese_text?(translated),
          layout_translated:translated_layout_value?(original,translated),
          layout_font_size:(@legacy_layout && @legacy_layout[:size]),geometry_clamped:@legacy_layout_clamped,
          layout_needs_repair:(!@legacy_layout.nil? && !@legacy_layout[:fits] && plain_layout_text?(translated)),revision:@dictionary_revision}
        @legacy_current_keys=keys
        publish_current(keys)
      end
    rescue StandardError
      nil
    end
    def legacy_rendered(window)
      d=@current_dialogue
      if d && d[:legacy] && d[:window].equal?(window)
        d[:finished]=true
        d[:geometry_clamped]=true if clamp_message_frame(window)
      end
    end
    def hook_rich_text
      return unless @config['translation'] && defined?(Window_Base) && Window_Base.method_defined?(:draw_text_ex)
      return if @rich_class == Window_Base.object_id
      @rich_class = Window_Base.object_id
      original = Window_Base.instance_method(:draw_text_ex)
      Window_Base.prepend(Module.new do
        define_method(:draw_text_ex) do |*args, &block|
          return original.bind(self).call(*args, &block) if @yuri_rich_drawing
          begin
            @yuri_rich_drawing = true
            if args[2].is_a?(String)
              # Translate before draw_text_ex explodes text into individual
              # glyphs; preserve the dictionary's exact reviewed value.
              args[2] = TsumigeyaRuntime.translate_drawn(args[2])
            end
            super(*args, &block)
          ensure
            @yuri_rich_drawing = false
          end
        end
      end)
    end
    # Essentials' real Interpreter joins consecutive event rows with
    # spaces before MessageTypes.getFromMapHash, unlike stock XP's newline
    # queue. The workshop extracts individual 101/401 strings. Only rebuild
    # a translation for the exact joined message currently being executed.
    def essentials_join(rows)
      out=rows.first.to_s.dup
      rows.drop(1).each do |row|
        out << ' ' if !row.empty? && !out.end_with?(' ')
        out << row
      end
      out
    end
    def essentials_event_rows(interpreter)
      list=interpreter.instance_variable_get(:@list)
      index=interpreter.instance_variable_get(:@index)
      return unless list.is_a?(Array) && index.is_a?(Integer) && index>=0
      commands=list[index,32] || []
      rows=[]
      commands.each do |command|
        break unless command.respond_to?(:code) && command.code==(rows.empty? ? 101 : 401)
        params=command.parameters
        break unless params.is_a?(Array) && params[0].is_a?(String)
        rows << text(params[0])
      end
      rows if rows.size>1
    rescue StandardError
      nil
    end
    def essentials_event_scope(interpreter)
      rows=essentials_event_rows(interpreter)
      return yield unless rows && @config['translation'] && @config['displayMode']!='original'
      @essentials_contexts ||= {}
      fiber=Fiber.current
      prior=@essentials_contexts[fiber]
      @essentials_contexts[fiber]=rows
      begin
        yield
      ensure
        prior ? @essentials_contexts[fiber]=prior : @essentials_contexts.delete(fiber)
      end
    end
    def essentials_map_translation(result)
      translated=translate(result,false)
      return translated unless translated==result
      rows=@essentials_contexts && @essentials_contexts[Fiber.current]
      if rows && result.is_a?(String) && text(result)==essentials_join(rows)
        # Translate only saved exact rows. Do not touch interpreter @list or
        # change control order, variables, choices, event indices or execution.
        resolved=rows.map { |row| translate(row) }
        joined=essentials_join(resolved)
        return joined if joined!=result && safe_translation?(text(result),joined)
      end
      translate(result)
    rescue StandardError
      result
    end
    def hook_essentials_interpreter
      klass=defined?(Interpreter) ? Interpreter : nil
      return unless klass && (klass.method_defined?(:command_101) || klass.private_method_defined?(:command_101))
      return if @essentials_interpreter_class==klass.object_id
      @essentials_interpreter_class=klass.object_id
      original=klass.instance_method(:command_101)
      private_method=klass.private_method_defined?(:command_101)
      wrapper=Module.new do
        define_method(:command_101) do |*args,&block|
          return original.bind(self).call(*args,&block) if @yuri_essentials_event
          begin
            @yuri_essentials_event=true
            TsumigeyaRuntime.essentials_event_scope(self) { super(*args,&block) }
          ensure
            @yuri_essentials_event=false
          end
        end
      end
      wrapper.send(:private,:command_101) if private_method
      klass.prepend(wrapper)
    end
    # Some Essentials scripts call pbMessageDisplay directly and never use
    # _INTL/MessageTypes. This is the full-message boundary before the game's
    # formatter interprets escape codes and lays out individual glyphs.
    def essentials_display_translation(message)
      return message unless message.is_a?(String) && @config['translation'] &&
        @config['displayMode']!='original'
      return message if @essentials_contexts && @essentials_contexts[Fiber.current]
      normalized=text(message)
      return message if normalized.match?(/[\x00-\x08\x0b\x0e-\x1f]/)
      return message if already_target?(normalized)
      translate(message,false)
    rescue StandardError
      message
    end
    def hook_essentials_display
      return unless defined?(Window_AdvancedTextPokemon)
      return unless Object.method_defined?(:pbMessageDisplay) || Object.private_method_defined?(:pbMessageDisplay)
      return if @essentials_display_hooked
      @essentials_display_hooked=true
      original=Object.instance_method(:pbMessageDisplay)
      private_method=Object.private_method_defined?(:pbMessageDisplay)
      wrapper=Module.new do
        define_method(:pbMessageDisplay) do |*args,&block|
          return original.bind(self).call(*args,&block) if @yuri_essentials_display
          begin
            @yuri_essentials_display=true
            args[1]=TsumigeyaRuntime.essentials_display_translation(args[1]) if args.size>=2
            super(*args,&block)
          ensure
            @yuri_essentials_display=false
          end
        end
      end
      wrapper.send(:private,:pbMessageDisplay) if private_method
      Object.prepend(wrapper)
    end
    def hook_essentials_messages
      return unless @config['edition']=='XP' && defined?(MessageTypes) && MessageTypes.respond_to?(:getFromHash) && MessageTypes.respond_to?(:getFromMapHash) && MessageTypes.const_defined?(:SCRIPT_TEXTS)
      hook_essentials_interpreter
      hook_essentials_display
      return if @essentials_message_class==MessageTypes.object_id
      @essentials_message_class=MessageTypes.object_id
      script_type=MessageTypes.const_get(:SCRIPT_TEXTS)
      event_type=MessageTypes.const_defined?(:EVENT_TEXTS) ? MessageTypes.const_get(:EVENT_TEXTS) : nil
      MessageTypes.singleton_class.prepend(Module.new do
        define_method(:getFromHash) do |type,key,*args,&block|
          result=super(type,key,*args,&block)
          # Localize only explicit script/event-text lookups, before the game
          # replaces {1}, {2}, etc. Keep item/species identifiers and key intact.
          type==script_type || type==event_type ? TsumigeyaRuntime.translate(result) : result
        end
        define_method(:getFromMapHash) do |*args,&block|
          TsumigeyaRuntime.essentials_map_translation(super(*args,&block))
        end
      end)
    rescue StandardError
      nil
    end
    def hook_messages
      return unless @config['translation'] && defined?(Window_Message)
      return if @message_class == Window_Message.object_id
      # Do not mistake a VX plugin that happens to define process_all_text
      # for the stock VX Ace fiber. Also avoid marking an unfinished class.
      ace_fiber=@config['edition']=='VX Ace' && (Window_Message.method_defined?(:process_all_text) || Window_Message.private_method_defined?(:process_all_text))
      legacy_methods=[:refresh,:start_message].select { |name| Window_Message.method_defined?(name) || Window_Message.private_method_defined?(name) }
      return unless ace_fiber || !legacy_methods.empty?
      @message_class = Window_Message.object_id
      hook_message_geometry
      if ace_fiber
        hook_game_message
        original=Window_Message.instance_method(:process_all_text)
        page_method=Window_Message.instance_method(:new_page) if Window_Message.method_defined?(:new_page) || Window_Message.private_method_defined?(:new_page)
        Window_Message.prepend(Module.new do
          if page_method
            define_method(:new_page) do |*args,&block|
              TsumigeyaRuntime.message_page(self)
              result=super(*args,&block)
              TsumigeyaRuntime.remember_native_page(self,args[0],args[1])
              TsumigeyaRuntime.wrap_native_page(self,args[0],args[1])
              result
            end
          end
          define_method(:process_all_text) do |*args,&block|
            return original.bind(self).call(*args,&block) if @yuri_processing_all
            begin
              @yuri_processing_all=true
              TsumigeyaRuntime.begin_message(self)
              super(*args,&block)
            ensure
              TsumigeyaRuntime.end_message(self)
              @yuri_processing_all=false
            end
          end
        end)
        return
      end
      # Legacy XP/VX: translate from available data at the original native
      # refresh/start_message boundary. Never skip an update to wait for a
      # provider. Late safe plain-page redraw is handled by update_caption.
      hook_game_message
      legacy_methods.each do |name|
        private_method=Window_Message.private_method_defined?(name)
        original = Window_Message.instance_method(name)
        flag = "@tsumigeya_message_#{name}"
        wrapper = Module.new do
          define_method(name) do |*args, &block|
            return original.bind(self).call(*args, &block) if instance_variable_get(flag)
            begin
              instance_variable_set(flag, true)
              TsumigeyaRuntime.translate_message(self)
              result=super(*args, &block)
              TsumigeyaRuntime.legacy_rendered(self)
              result
            ensure
              instance_variable_set(flag, false)
            end
          end
        end
        wrapper.send(:private,name) if private_method
        Window_Message.prepend(wrapper)
      end
    end
    def ready?
      scene = defined?(SceneManager) && SceneManager.respond_to?(:scene) ? SceneManager.scene : (defined?($scene) ? $scene : nil)
      return false if scene && %w[Scene_Title Scene_Load Scene_Gameover].include?(scene.class.name)
      defined?($game_party) && $game_party && defined?($game_variables) && $game_variables && defined?($data_system) && $data_system
    end
    def rows
      return [] unless ready?
      result = [{key:'gold',name:'Vàng',value:$game_party.gold,category:'quick'}]
      party_members.each do |actor|
        actor_fields(actor).each do |field|
          val = actor_value(actor,field)
          next if val.nil?
          label = field.start_with?('param') ? PARAM_LABELS[field[-1].to_i].tr('-',' ') : ACTOR_LABELS[field]
          result << {key:"actor:#{actor.id}:#{field}",name:"#{text(actor.name)} · #{label}",value:val,category:'actors',actorId:actor.id}
        end
      end
      [$data_items, $data_weapons, $data_armors].each_with_index do |items,kind|
        (items || []).each do |item|
          next unless item && item.respond_to?(:name) && item.name && !item.name.empty?
          value = if @config['edition'] == 'XP'
            [$game_party.method(:item_number),$game_party.method(:weapon_number),$game_party.method(:armor_number)][kind].call(item.id)
          else
            $game_party.item_number(item)
          end
          type = kind == 0 ? 'items' : (kind == 1 ? 'weapons' : 'armors')
          result << {key:"item:#{kind}:#{item.id}",name:text(item.name),value:value,category:type}
          break if result.size >= 10000
        end
      end
      $data_system.variables.each_with_index do |name,i|
        next if i == 0
        value = $game_variables[i]
        next unless value.is_a?(Numeric) && value.finite? && value.abs <= 10**12
        result << {key:"variables:#{i}",name:"Biến #{i} #{text(name.to_s)}",value:value,category:'variables'}
        break if result.size >= 10000
      end
      $data_system.switches.each_with_index do |name,i|
        result << {key:"switches:#{i}",name:"Công tắc #{i} #{text(name.to_s)}",value:!!$game_switches[i],category:'switches'} if i > 0
        break if result.size >= 10000
      end
      result.first(10000).each { |r| r[:locked] = @locks.key?(r[:key]) }
    end
    def equipment_rows
      return [] unless ready?
      result = []
      party_members.each do |actor|
        next unless actor.respond_to?(:equip_slots) && actor.respond_to?(:equips) && actor.respond_to?(:force_change_equip)
        actor.equip_slots.first(32).each_with_index do |kind,index|
          item = actor.equips[index]
          table = kind == 0 ? $data_weapons : $data_armors
          options = (table || []).select { |candidate| candidate && candidate.respond_to?(:etype_id) && candidate.etype_id == kind && actor.respond_to?(:equippable?) && actor.equippable?(candidate) }
          result << {actorId:actor.id,actor:text(actor.name),slot:index,kind:kind,id:item ? item.id : 0,name:item ? text(item.name) : 'Trống',options:options.first(800).map { |candidate| {id:candidate.id,name:text(candidate.name)[0,256]} }}
          return result if result.size >= 32
        end
      end
      result
    end
    def read_value(key)
      return nil unless ready? && valid_key?(key)
      parts = key.split(':')
      id = parts[-1].to_i
      case parts[0]
      when 'gold'
        $game_party.gold
      when 'variables'
        return nil unless id > 0 && id < $data_system.variables.size
        v = $game_variables[id]
        (v.is_a?(Numeric) && v.finite? && v.abs <= 10**12) ? v : nil
      when 'switches'
        return nil unless id > 0 && id < $data_system.switches.size
        !!$game_switches[id]
      when 'item'
        kind = parts[1].to_i
        table = [$data_items, $data_weapons, $data_armors][kind]
        item = table && table[id]
        return nil unless item
        if @config['edition'] == 'XP'
          [$game_party.method(:item_number), $game_party.method(:weapon_number), $game_party.method(:armor_number)][kind].call(item.id)
        else
          $game_party.item_number(item)
        end
      when 'actor'
        actor_value(actor_by_id(parts[1].to_i), parts[2])
      else
        nil
      end
    end
    def set(key, value)
      old = read_value(key)
      raise 'Biến không tồn tại hoặc không chỉnh sửa được' if old.nil?
      if old == true || old == false
        raise 'Công tắc chỉ dùng giá trị boolean' unless value == true || value == false
      elsif key.start_with?('variables:')
        raise 'Nhập giá trị hợp lệ' unless value.is_a?(Numeric) && value.finite? && value.abs <= 10**12
      else
        raise 'Nhập số nguyên hợp lệ' unless value.is_a?(Integer) && value.abs <= 10**12
      end
      parts = key.split(':'); id = parts[-1].to_i
      case parts[0]
      when 'gold'
        raise 'Vàng vượt phạm vi' unless value.between?(0, $game_party.respond_to?(:max_gold) ? $game_party.max_gold : 9999999)
        $game_party.gain_gold(value - old)
      when 'variables' then $game_variables[id] = value
      when 'switches' then $game_switches[id] = value
      when 'item'
        kind = parts[1].to_i; item = [$data_items,$data_weapons,$data_armors][kind][id]
        max = $game_party.respond_to?(:max_item_number) ? $game_party.max_item_number(item) : 99
        raise 'Số lượng vật phẩm vượt phạm vi' unless value.between?(0,max)
        if @config['edition'] == 'XP'
          [$game_party.method(:gain_item),$game_party.method(:gain_weapon),$game_party.method(:gain_armor)][kind].call(id,value-old)
        else
          $game_party.gain_item(item,value-old)
        end
      when 'actor'
        actor = actor_by_id(parts[1].to_i); field = parts[2]
        return set_actor_param(actor,field,old,value) if field.start_with?('param')
        max = case field
          when 'hp' then actor.respond_to?(:mhp) ? actor.mhp : actor.maxhp
          when 'mp' then actor.respond_to?(:mmp) ? actor.mmp : (actor.respond_to?(:maxmp) ? actor.maxmp : nil)
          when 'sp' then actor.maxsp
          when 'tp' then actor.respond_to?(:max_tp) ? actor.max_tp : 100
          when 'level' then actor.respond_to?(:max_level) ? actor.max_level : 99
          when 'exp' then 999999999
        end
        raise 'Chỉ số nhân vật vượt phạm vi' unless max && value.between?(field == 'level' ? 1 : 0,max)
        if field == 'level' && actor.respond_to?(:change_level)
          actor.change_level(value,false)
        elsif field == 'exp' && actor.respond_to?(:change_exp)
          actor.change_exp(value,false)
        else
          actor.public_send(field+'=',value)
        end
      end
      current = read_value(key)
      raise 'Plugin game không chấp nhận giá trị đích; chưa đặt khóa' unless current == value
    end
    def each_event_text(list)
      (list || []).each do |command|
        code = command.code
        params = command.parameters || []
        case code
        when 401,405
          yield text(params[0]) if params[0].is_a?(String)
        when 101
          yield text(params[0]) if @config['edition'] == 'XP' && params[0].is_a?(String)
        when 102
          (params[0] || []).each { |v| yield text(v) if v.is_a?(String) } if params[0].is_a?(Array)
        when 402,320,324,325
          yield text(params[1]) if params[1].is_a?(String)
        end
        yield nil
      end
    end
    def extract
      # Static Java reader handles all on-disk maps, packed files and localized TES.
      # Runtime fallback samples already loaded data only, never opens every map in Graphics.update.
      return if @extract_task || @extraction_done
      @extract_values = {}; @extract_bytes = 0
      @extract_task = Enumerator.new do |output|
        [$data_actors,$data_classes,$data_skills,$data_items,$data_weapons,$data_armors,$data_enemies,$data_states].each do |table|
          (table || []).each do |row|
            next unless row
            %w[name nickname profile description message1 message2 message3 message4].each do |field|
              if row.respond_to?(field)
                v = row.public_send(field)
                output << text(v) if v.is_a?(String)
              end
            end
            output << nil  # Yield even rows without visible text.
          end
        end
        ($data_common_events || []).each do |event|
          each_event_text(event.list) { |v| output << v } if event
          output << nil
        end
        ($data_troops || []).each do |troop|
          (troop.pages || []).each { |page| each_event_text(page.list) { |v| output << v } } if troop
          output << nil
        end
      end
    end
    def step_extract
      return unless @extract_task && @config['translation']
      deadline = Process.clock_gettime(Process::CLOCK_MONOTONIC) + 0.005
      128.times do
        v = @extract_task.next
        if v.is_a?(String) && v.size.between?(1,4096) && !v.strip.empty? && !@extract_values.key?(v)
          @extract_values[v] = true; @extract_bytes += v.bytesize
        end
        if @extract_values.size >= 12000 || @extract_bytes >= 1024*1024
          finish_extract
          break
        end
        break if Process.clock_gettime(Process::CLOCK_MONOTONIC) >= deadline
      end
    rescue StopIteration
      finish_extract
    rescue StandardError
      @extract_task = nil; @extraction_done = true
    end
    def finish_extract
      write('extracted.json',@extract_values.keys)
      @extract_task = nil; @extraction_done = true; @extract_values = nil
    end
    def reload_config
      file = path('config.json')
      stat = File.stat(file)
      return if @config_mtime == stat.mtime && @config_size == stat.size && @config_ino == stat.ino
      next_config = read('config.json')
      return unless next_config.is_a?(Hash) && next_config['identity'] == @config['identity'] &&
        next_config['sourceLanguage'] == @config['sourceLanguage'] && next_config['targetLanguage'] == @config['targetLanguage']
      clear_cheats if @config['cheats'] && !next_config['cheats']
      @extract_requested = true if next_config['translation'] && !@config['translation']
      @visual_dirty = true if next_config['translation'] != @config['translation'] || next_config['displayMode'] != @config['displayMode']
      if %w[fontScale fontSizeExplicit fontFamily selectedFont selectedFontVietnamese fontVietnameseFallback wordWrap wrapWidth].any? { |k| next_config[k]!=@config[k] }
        @visual_dirty=true
        @draw_cache={}
        @draw_pending.each { |record| record[:valid]=false } if @draw_pending
        @draw_pending=[]
        @region_measurements={}
        @frame_font_exists={}
        if @current_dialogue
          @current_dialogue[:layout_font_size]=nil
          @current_dialogue[:layout_repaired]=false
          @current_dialogue[:layout_needs_repair]=true
        end
      end
      if (@config['live'] || @config['auto']) && !(next_config['live'] || next_config['auto'])
        @prefetch_keys=nil; @prefetch_position=nil; @legacy_ahead_position=nil; @event_ahead=nil; @map_ahead=nil
        write('prefetch.json',[])
      end
      if next_config['translation']!=@config['translation'] || next_config['displayMode']!=@config['displayMode']
        @draw_pending=[]; @draw_cache={}
      end
      @visible_draw_keys=[] unless next_config['live'] || next_config['auto']
      @config = next_config
      @config_mtime = stat.mtime; @config_size = stat.size; @config_ino = stat.ino
    rescue StandardError
      # A partial or mismatched config must not interrupt the game.
    end
    def unresolved_legacy_dialogue?
      !!(@current_dialogue && @current_dialogue[:legacy] && @current_dialogue[:late])
    end
    def new_dictionary_stage(dictionary,stat)
      {dictionary:dictionary,keys:dictionary.keys,offset:0,targets:{},trimmed:{},
        missing:@missing.dup,missing_offset:0,resolved_missing:{},mtime:stat.mtime,size:stat.size,ino:stat.ino}
    end
    # On initial launch saved translations must be ready before the renderer
    # starts. Hot reloads of large dictionaries are different: construct the
    # indices in a private staging object over several native frame callbacks.
    # This avoids replacing a complete live dictionary with a half-built one.
    def index_dictionary_rows(stage,limit,deadline)
      now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      dictionary=stage[:dictionary];keys=stage[:keys];targets=stage[:targets];trimmed=stage[:trimmed]
      while limit>0 && stage[:offset]<keys.size && (deadline.nil? || now<deadline)
        key=keys[stage[:offset]];value=dictionary[key]
        raise 'Invalid translation dictionary row' unless key.is_a?(String) && value.is_a?(String)
        targets[value]=true;targets[trim_padding(value)]=true
        index_variant(key,value,dictionary,trimmed)
        stage[:offset]+=1;limit-=1
        now=Process.clock_gettime(Process::CLOCK_MONOTONIC) if (stage[:offset]&31)==0
      end
      return false if stage[:offset]<keys.size
      # Prune the old missing queue in slices as well. New missing rows that
      # arrive while indexing stay queued for the next revision/provider.
      missing=stage[:missing]
      while limit>0 && stage[:missing_offset]<missing.size && (deadline.nil? || now<deadline)
        key=missing[stage[:missing_offset]]
        if targets.key?(key) || targets.key?(trim_padding(key)) || dictionary_value_from(key,dictionary,trimmed)
          stage[:resolved_missing][key]=true
        end
        stage[:missing_offset]+=1;limit-=1
        now=Process.clock_gettime(Process::CLOCK_MONOTONIC) if (stage[:missing_offset]&31)==0
      end
      stage[:missing_offset]>=missing.size
    end
    def install_dictionary_snapshot(stage)
      dictionary=stage[:dictionary]
      @visual_dirty = true if @recent && @recent.any? { |key| @dictionary[key] != dictionary[key] }
      @dictionary=dictionary;@target_set=stage[:targets];@trimmed_dictionary=stage[:trimmed]
      # A snapshot started before a reply may not contain that row yet.
      # Retain only recent rows absent from the snapshot; reviewed durable
      # values always win. Never lose pretranslated text during index swaps.
      if @fast_rows
        @fast_rows.delete_if { |key,_| dictionary.key?(key) }
        @fast_rows.each do |key,value|
          next unless safe_translation?(key,value)
          @dictionary[key]=value;index_variant(key,value)
          @target_set[value]=true;@target_set[trim_padding(value)]=true
        end
      end
      @dictionary_revision=(@dictionary_revision || 0)+1
      # Foreground replies may have arrived while indexing. Reapply the
      # current tiny response after the atomic durable snapshot swap.
      @dict_mtime=stage[:mtime];@dict_size=stage[:size];@dict_ino=stage[:ino]
      before=@missing.length;resolved=stage[:resolved_missing]
      @missing.reject! { |key| resolved.key?(key) }
      if @missing.length!=before
        @missing_set={};@missing.each { |key| @missing_set[key]=true }
        @missing_dirty=true
      end
    end
    def step_dictionary_index
      stage=@dict_stage
      return unless stage
      # Yield a small fixed budget to Ruby/native rendering every frame.
      if index_dictionary_rows(stage,512,Process.clock_gettime(Process::CLOCK_MONOTONIC)+0.002)
        @dict_stage=nil
        install_dictionary_snapshot(stage)
        reload_current_response
      end
    rescue StandardError
      @dict_stage=nil
    end
    def reload_dictionary
      return if @dict_stage
      file=path('translations.json');stat=File.stat(file)
      return if @dict_mtime==stat.mtime && @dict_size==stat.size && @dict_ino==stat.ino
      raise 'Tệp trợ giúp quá lớn' if stat.size>32*1024*1024
      if %w[XP VX].include?(@config['edition']) && (@config['live'] || @config['auto'])
        now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
        return if @dict_mtime && @dict_reload_at && now-@dict_reload_at<2.0
        @dict_reload_at=now
      else
        @dict_reload_at=nil
      end
      # String-only dictionaries do not need recursive number normalization.
      # Validate every key/value during indexing before publishing any row.
      dictionary=YuriRgssJson::PARSER.call(File.binread(file))
      return unless dictionary.is_a?(Hash)
      stage=new_dictionary_stage(dictionary,stat)
      if @dict_mtime && dictionary.size>=4096
        @dict_stage=stage
        @dictionary_revision=(@dictionary_revision || 0)+1 # invalidate negative/draw caches immediately
        @visual_dirty=true if @recent && @recent.any? { |key| dictionary.key?(key) && @dictionary[key]!=dictionary[key] }
      elsif index_dictionary_rows(stage,stage[:keys].size+stage[:missing].size+1,nil)
        install_dictionary_snapshot(stage)
      end
    rescue StandardError
      # Invalid snapshots leave the complete previously active dictionary intact.
    end
    # Privacy-safe health metadata lets the user distinguish an empty saved
    # dictionary, disabled translation and an unsupported message renderer.
    def health(stage, error_class=nil, trace=true)
      write('health.json',{state:'ready',stage:stage,backend:YuriRgssJson::BACKEND,updated:Time.now.to_f,errorClass:error_class,
        edition:@config && @config['edition'],translation:!!(@config && @config['translation']),
        displayMode:@config && @config['displayMode'],source:@config && @config['sourceLanguage'],target:@config && @config['targetLanguage'],
        loadedRows:@dictionary ? @dictionary.size : 0,legacyHook:!!@message_class,essentialsHook:!!@essentials_message_class,
        visibleKeys:@seen_draw_keys ? @seen_draw_keys.size : 0,recentKeys:@recent ? @recent.size : 0})
      YuriRgssBoot.note("Yuri assistance #{stage}") if trace && defined?(YuriRgssBoot) && YuriRgssBoot.respond_to?(:note)
    rescue StandardError
      nil
    end
    def refresh_health
      signature=[@dictionary_revision,@config['translation'],@config['displayMode'],!!@message_class,!!@essentials_message_class,
        (@recent && !@recent.empty?),(@seen_draw_keys && !@seen_draw_keys.empty?)]
      return if signature==@health_signature
      @health_signature=signature
      health(@first_frame ? 'frame' : 'installed',nil,false)
    rescue StandardError
      nil
    end
    def refresh_visible_commands
      return unless @visual_dirty
      @visual_dirty = false
      scene = defined?(SceneManager) && SceneManager.respond_to?(:scene) ? SceneManager.scene : (defined?($scene) ? $scene : nil)
      return unless scene && (scene.class.name.to_s.start_with?('Scene_Title') || scene.class.name.to_s.start_with?('Scene_Menu'))
      return unless defined?(Window_Command)
      scene.instance_variables.first(64).each do |name|
        window = scene.instance_variable_get(name)
        next unless window.is_a?(Window_Command) && window.respond_to?(:refresh)
        next if window.respond_to?(:disposed?) && window.disposed?
        next if window.respond_to?(:visible) && !window.visible
        index = window.index if window.respond_to?(:index)
        # Rebuild display only, never call handlers, update, or game-event methods.
        window.refresh
        window.select(index) if index.is_a?(Integer) && index >= 0 && window.respond_to?(:select)
      end
    rescue StandardError
      nil
    end
    def measure_fps(now)
      unless @first_frame
        @first_frame = true
        health('frame')
      end
      # Graphics.update can return without rendering while frozen or
      # frame skipping. Native mkxp-z's average is sampled on buffer
      # redraw, not each Ruby update call. Never show an update burst as FPS.
      @fps_start ||= now
      @fps_count = (@fps_count || 0) + 1
      elapsed = now - @fps_start
      return unless elapsed >= 1.0
      if defined?(Graphics) && Graphics.respond_to?(:average_frame_rate)
        measured=Graphics.average_frame_rate.to_f
        fps=measured.finite? && measured>0 && measured<=1000 ? measured.round(1) : -1
        write('fps.json',{fps:fps,updated:now,source:'render'})
      else
        # Old runtime/test backend: only display a clearly labeled update rate.
        write('fps.json',{fps:(@fps_count/elapsed).round(1),updated:now,source:'update'})
      end
      @fps_start = now; @fps_count = 0
    rescue StandardError
      @fps_start = now; @fps_count = 0
    end
    # Poll only the tiny foreground response around every 70 ms while a
    # legacy page is awaiting translation. Do not tie it to full dictionary,
    # prefetch or extraction work. A second native input/update never stalls.
    def service_legacy_response
      return unless unresolved_legacy_dialogue?
      now=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      return if @foreground_poll_at && now-@foreground_poll_at<0.07
      @foreground_poll_at=now
      revision=@dictionary_revision
      reload_current_response
      ready=legacy_page_finished?(@current_dialogue)
      update_caption(true) if revision!=@dictionary_revision || @current_dialogue[:redraw_ready]!=ready
    rescue StandardError
      nil
    end
    def tick
      now = Time.now.to_f
      measure_fps(now)
      if !@font_cache_at || now-@font_cache_at>=1.0
        @frame_font_exists.clear if @frame_font_exists
        @font_cache_at=now
      end
      service_legacy_response
      step_dictionary_index
      return if now - @last < 0.25
      @last = now
      begin
        reload_config
        reload_current_response if @current_dialogue && @current_dialogue[:legacy]
        # While the message fiber waits, consume the tiny response first. Avoid
        # parsing a large dictionary on the render thread during the wait budget.
        if @current_dialogue && !@current_dialogue[:late] && !@current_dialogue[:finished] && @message_render && !@message_render[:result]
          reload_current_response
          # Saved/imported translations are not always included in the small
          # foreground response. Recheck the durable snapshot periodically,
          # even while a waiting message fiber is paused.
          if !@waiting_dictionary_check || now-@waiting_dictionary_check>=0.8
            @waiting_dictionary_check=now
            reload_dictionary
          end
        else
          @waiting_dictionary_check=nil
          reload_dictionary
        end
        sync_draw_scene
        hook_messages
        hook_essentials_messages
        hook_prefetch
        prefetch_map
        publish_prefetch if @config['translation'] && (@config['live'] || @config['auto']) && @config['displayMode']!='original'
        reload_current_response
        hook_rich_text
        refresh_health
        update_caption
        refresh_visible_commands
        refresh_drawn_text
        if @recent_dirty
          write('recent.json',@recent)
          @recent_dirty = false
        end
        if @missing_dirty && (@missing.size<64 || !@missing_flush_at || now-@missing_flush_at>=1.0)
          write('missing.json',@missing)
          @missing_flush_at=now; @missing_dirty = false
        end
        if ready? && @party != $game_party.object_id
          reset; @party = $game_party.object_id
          extract if @config['translation']
          @extract_requested = false
        end
        if @extract_requested && ready? && @config['translation']
          @extract_requested = false
          extract
        end
        step_extract unless unresolved_legacy_dialogue? && (@config['live'] || @config['auto'])
        return unless @config['cheats']
        hook_player
        if @no_encounter && ready? && defined?($game_player) && $game_player
          $game_player.instance_variable_set(:@encounter_count, 999999) rescue nil
        end
        @locks.dup.each do |key,value|
          begin; set(key,value); rescue StandardError; @locks.delete(key); end
        end
        if File.exist?(path('command.json'))
          command = read('command.json')
          if command['id'] != @ack && command['session'] == @session && command['identity'] == @config['identity'] && command['expires'].is_a?(Numeric) && command['expires'].between?(now,now+10)
            @ack = command['id']; @error = nil
            begin
              raise 'Hãy vào game hoặc tải save trước' unless ready?
              key = command['key']; action = command['action']; value = command['value']
              case action
              when 'reset' then clear_cheats
              when 'unlock' then raise 'Giá trị không hợp lệ' unless valid_key?(key); @locks.delete(key)
              when 'exec' then exec_action(key, value)
              when 'set','lock'
                raise 'Quá nhiều giá trị bị khóa' if action == 'lock' && !@locks.key?(key) && @locks.size >= 128
                set(key,value); @locks.delete(key)
                @locks[key] = value if action == 'lock'
              else raise 'Thao tác không được hỗ trợ'
              end
            rescue StandardError => error
              @error = error.message
            end
          end
        end
        ready = !!ready?
        requested=File.file?(path('trainer-active')) && now-File.mtime(path('trainer-active')).to_f<4.0
        if !@last_state_at || @last_state_at==0 || (requested && now-@last_state_at>=0.75) || @last_state_ack!=@ack || @last_state_ready!=ready || @last_state_session!=@session
          write('state.json',{identity:@config['identity'],session:@session,updated:now,ready:ready,variables:rows,equipment:equipment_rows,ack:@ack,error:@error,quickState:quick_state})
          @last_state_at=now; @last_state_ack=@ack; @last_state_ready=ready; @last_state_session=@session
        end
      rescue StandardError => error
        @error = error.message
        if @last_tick_error != error.class.name
          @last_tick_error = error.class.name
          health('tick-error',error.class.name)
        end
      end
    end
    def install
      @config = read('config.json'); @dictionary = {}; @trimmed_dictionary={}; @target_set = {}; @missing = []; @missing_set = {}; @missing_dirty = true; @recent = []; @recent_dirty = true; @draw_cache={}; @draw_pending=[]; @visible_draw_keys=[]; @seen_draw_keys={}; @last = 0; reset; reload_dictionary
    end
  end
end
TsumigeyaRuntime.install
module TsumigeyaRuntime
  # 游戏脚本常用 alias 包装原 API；预加载的 prepend 被 alias 捕获时，重入必须直达原实现。
  DRAW_TEXT = Bitmap.instance_method(:draw_text) unless const_defined?(:DRAW_TEXT)
  TEXT_SIZE = Bitmap.instance_method(:text_size) unless const_defined?(:TEXT_SIZE)
  GRAPHICS_UPDATE = Graphics.method(:update) unless const_defined?(:GRAPHICS_UPDATE)
  NATIVE_BITMAP_MUTATORS = [:clear,:clear_rect,:fill_rect,:gradient_fill_rect,:blt,:stretch_blt,:set_pixel,:hue_change,:blur,:radial_blur,:raw_data=,:dispose,:snap_to_bitmap,:play,:goto_and_stop,:goto_and_play,:add_frame,:remove_frame,:next_frame,:previous_frame].each_with_object({}) { |name,out| out[name]=Bitmap.instance_method(name) if Bitmap.method_defined?(name) }.freeze
end
module TsumigeyaBitmap
  def draw_text(*arguments)
    return TsumigeyaRuntime::DRAW_TEXT.bind(self).call(*arguments) if @tsumigeya_drawing
    begin
      @tsumigeya_drawing = true
      index = arguments[0].is_a?(Rect) ? 1 : 4
      original=arguments[index]
      translated=arguments.size>index ? TsumigeyaRuntime.translate_drawn(original) : original
      arguments[index]=translated if arguments.size>index
      TsumigeyaRuntime.with_font(self, translated) do
        TsumigeyaRuntime.before_bitmap_draw(self,arguments,index,original,translated)
        TsumigeyaRuntime.draw_translated_bitmap(self,arguments,index,original,translated) { |native_args| super(*native_args) }
      end
    ensure
      @tsumigeya_drawing = false
    end
  end
  def text_size(text)
    return TsumigeyaRuntime::TEXT_SIZE.bind(self).call(text) if @tsumigeya_measuring
    begin
      @tsumigeya_measuring = true
      translated = TsumigeyaRuntime.translate_drawn(text,false)
      TsumigeyaRuntime.with_font(self, translated) { super(translated) }
    ensure
      @tsumigeya_measuring = false
    end
  end
end
Bitmap.prepend(TsumigeyaBitmap)
# Observe only native mutation paths. Reentry through an aliased wrapper
# goes directly to the original method, preserving RGSS plugin compatibility.
Bitmap.prepend(Module.new do
  TsumigeyaRuntime::NATIVE_BITMAP_MUTATORS.each do |name,original|
    define_method(name) do |*args,&block|
      if @yuri_observed_mutation
        return original.bind(self).call(*args,&block)
      end
      begin
        @yuri_observed_mutation=true
        tracked=TsumigeyaRuntime.bitmap_state(self)
        return super(*args,&block) unless tracked || name==:clear
        native=TsumigeyaRuntime.native_bitmap_path?(self,name,original)
        TsumigeyaRuntime.bitmap_mutation(self,native ? name : :unknown,args) if tracked
        result=super(*args,&block)
        TsumigeyaRuntime.remember_bitmap_clear(self) if name==:clear && native
        result
      ensure
        @yuri_observed_mutation=false
      end
    end
  end
end)
module TsumigeyaGraphics
  def update(*args)
    return TsumigeyaRuntime::GRAPHICS_UPDATE.call(*args) if @tsumigeya_updating
    begin
      @tsumigeya_updating = true
      started=Process.clock_gettime(Process::CLOCK_MONOTONIC)
      TsumigeyaRuntime.tick
      elapsed=Process.clock_gettime(Process::CLOCK_MONOTONIC)-started
      if elapsed>=0.035 && defined?(YuriRgssBoot) && (!@yuri_last_slow || started-@yuri_last_slow>=5.0)
        @yuri_last_slow=started
        YuriRgssBoot.note("RGSS assistance slow frame: #{(elapsed*1000).round} ms")
      end
      super(*args)
    ensure
      @tsumigeya_updating = false
    end
  end
end
Graphics.singleton_class.prepend(TsumigeyaGraphics)
TsumigeyaRuntime.health('installed')
