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
      value.encode('UTF-8')
    rescue EncodingError
      value.dup.force_encoding('Windows-31J').encode('UTF-8')
    end
    def translate(value, capture = true)
      return value unless value.is_a?(String) && @config['translation']
      key = text(value)
      if capture && key.size.between?(2,4096) && key.match?(/[A-Za-z\p{Han}\p{Hiragana}\p{Katakana}]/) &&
         !@target_set.key?(key)
        if @recent.first != key
          @recent.delete(key)
          @recent.unshift(key)
          @recent = @recent.first(15)
          @recent_dirty = true
        end
        if !@dictionary.key?(key) && !@missing_set.key?(key)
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
      return @dictionary[key] if @dictionary.key?(key)
      value
    rescue StandardError
      value
    end
    def translate_drawn(value)
      # 逐字窗口会绘制译文的单字；不要把这些碎片重新加入待翻译队列。
      translate(value, !(value.is_a?(String) && text(value).length == 1))
    end
    def with_font(bitmap, value)
      preferred = @config['fontFamily'].is_a?(String) && !@config['fontFamily'].strip.empty? ? @config['fontFamily'].strip : nil
      chosen = if preferred && defined?(Font) && Font.exist?(preferred)
        preferred
      elsif defined?(Font) && Font.exist?('Arial Unicode MS')
        'Arial Unicode MS'
      end
      if @config['translation'] && value.is_a?(String) && text(value).match?(/[^\u0000-\u007f]/) &&
         chosen && bitmap.respond_to?(:font)
        font = bitmap.font; prior = font.name
        begin
          font.name = chosen
          yield
        ensure
          font.name = prior
        end
      else
        yield
      end
    end
    def translate_message
      return unless @config['translation']
      if @config['edition'] == 'XP' && defined?($game_temp) && $game_temp && $game_temp.message_text.is_a?(String)
        original = $game_temp.message_text
        translated = translate(original)
        $game_temp.message_text = translated == original ? original.split("\n", -1).map { |line| translate(line) }.join("\n") : translated
      elsif defined?($game_message) && $game_message && $game_message.respond_to?(:texts)
        lines = $game_message.texts
        lines.map! { |line| translate(line) } if lines.is_a?(Array)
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
            args[2] = TsumigeyaRuntime.translate(args[2]) if args[2].is_a?(String)
            super(*args, &block)
          ensure
            @yuri_rich_drawing = false
          end
        end
      end)
    end
    def hook_messages
      return unless @config['translation'] && defined?(Window_Message)
      return if @message_class == Window_Message.object_id
      @message_class = Window_Message.object_id
      # XP/VX 常逐字绘制；必须在拆字之前翻译整句，而不是让绘制钩子只看到单个字母。
      [:refresh, :start_message].each do |name|
        next unless Window_Message.method_defined?(name)
        original = Window_Message.instance_method(name)
        flag = "@tsumigeya_message_#{name}"
        wrapper = Module.new do
          define_method(name) do |*args, &block|
            return original.bind(self).call(*args, &block) if instance_variable_get(flag)
            begin
              instance_variable_set(flag, true)
              TsumigeyaRuntime.translate_message
              super(*args, &block)
            ensure
              instance_variable_set(flag, false)
            end
          end
        end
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
      return if @config_mtime == stat.mtime && @config_size == stat.size
      next_config = read('config.json')
      return unless next_config.is_a?(Hash) && next_config['identity'] == @config['identity'] &&
        next_config['sourceLanguage'] == @config['sourceLanguage'] && next_config['targetLanguage'] == @config['targetLanguage']
      clear_cheats if @config['cheats'] && !next_config['cheats']
      @extract_requested = true if next_config['translation'] && !@config['translation']
      @visual_dirty = true if next_config['translation'] != @config['translation'] || next_config['displayMode'] != @config['displayMode']
      @config = next_config
      @config_mtime = stat.mtime; @config_size = stat.size
    rescue StandardError
      # A partial or mismatched config must not interrupt the game.
    end
    def reload_dictionary
      file = path('translations.json')
      stat = File.stat(file)
      return if @dict_mtime == stat.mtime && @dict_size == stat.size
      next_dictionary = read('translations.json')
      if next_dictionary.is_a?(Hash) && next_dictionary.all? { |k,v| k.is_a?(String) && v.is_a?(String) }
        @visual_dirty = true if @recent && @recent.any? { |key| @dictionary[key] != next_dictionary[key] }
        @dictionary = next_dictionary
        @target_set = {}
        @dictionary.each_value { |v| @target_set[v] = true }
        @dict_mtime = stat.mtime
        @dict_size = stat.size
        before = @missing.length
        @missing.reject! { |s| @dictionary.key?(s) || @target_set.key?(s) }
        if @missing.length != before
          @missing_set = {}
          @missing.each { |s| @missing_set[s] = true }
          @missing_dirty = true
        end
      end
    rescue StandardError
      # 译文损坏不阻断游戏或独立的状态编辑；保留已有字典，稍后重试。
    end
    def health(stage, error_class=nil)
      write('health.json',{state:'ready',stage:stage,backend:YuriRgssJson::BACKEND,updated:Time.now.to_f,errorClass:error_class})
      YuriRgssBoot.note("Yuri assistance #{stage}") if defined?(YuriRgssBoot) && YuriRgssBoot.respond_to?(:note)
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
      # Count actual Graphics.update calls, not requested frame_rate. Publish once
      # per second even if cheat panel is disabled; stale files are ignored by UI.
      @fps_start ||= now
      @fps_count = (@fps_count || 0) + 1
      elapsed = now - @fps_start
      return unless elapsed >= 1.0
      write('fps.json',{fps:(@fps_count/elapsed).round(1),updated:now})
      @fps_start = now; @fps_count = 0
    rescue StandardError
      @fps_start = now; @fps_count = 0
    end
    def tick
      now = Time.now.to_f
      measure_fps(now)
      return if now - @last < 0.25
      @last = now
      begin
        reload_config
        reload_dictionary
        hook_messages
        hook_rich_text
        refresh_visible_commands
        if @recent_dirty
          write('recent.json',@recent)
          @recent_dirty = false
        end
        if @missing_dirty
          write('missing.json',@missing)
          @missing_dirty = false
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
        step_extract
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
        if !@last_state_at || now-@last_state_at>=1.0 || @last_state_ack!=@ack || @last_state_ready!=ready || @last_state_session!=@session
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
      @config = read('config.json'); @dictionary = {}; @target_set = {}; @missing = []; @missing_set = {}; @missing_dirty = true; @recent = []; @recent_dirty = true; @last = 0; reset; reload_dictionary
    end
  end
end
TsumigeyaRuntime.install
module TsumigeyaRuntime
  # 游戏脚本常用 alias 包装原 API；预加载的 prepend 被 alias 捕获时，重入必须直达原实现。
  DRAW_TEXT = Bitmap.instance_method(:draw_text) unless const_defined?(:DRAW_TEXT)
  TEXT_SIZE = Bitmap.instance_method(:text_size) unless const_defined?(:TEXT_SIZE)
  GRAPHICS_UPDATE = Graphics.method(:update) unless const_defined?(:GRAPHICS_UPDATE)
end
module TsumigeyaBitmap
  def draw_text(*arguments)
    return TsumigeyaRuntime::DRAW_TEXT.bind(self).call(*arguments) if @tsumigeya_drawing
    begin
      @tsumigeya_drawing = true
      index = arguments[0].is_a?(Rect) ? 1 : 4
      arguments[index] = TsumigeyaRuntime.translate_drawn(arguments[index]) if arguments.size > index
      TsumigeyaRuntime.with_font(self, arguments[index]) { super(*arguments) }
    ensure
      @tsumigeya_drawing = false
    end
  end
  def text_size(text)
    return TsumigeyaRuntime::TEXT_SIZE.bind(self).call(text) if @tsumigeya_measuring
    begin
      @tsumigeya_measuring = true
      translated = TsumigeyaRuntime.translate_drawn(text)
      TsumigeyaRuntime.with_font(self, translated) { super(translated) }
    ensure
      @tsumigeya_measuring = false
    end
  end
end
Bitmap.prepend(TsumigeyaBitmap)
module TsumigeyaGraphics
  def update(*args)
    return TsumigeyaRuntime::GRAPHICS_UPDATE.call(*args) if @tsumigeya_updating
    begin
      @tsumigeya_updating = true
      TsumigeyaRuntime.tick
      super(*args)
    ensure
      @tsumigeya_updating = false
    end
  end
end
Graphics.singleton_class.prepend(TsumigeyaGraphics)
TsumigeyaRuntime.health('installed')
