# encoding: utf-8
# Yuri VNSVault Android RGSS compatibility. Pure Ruby implementation inspired
# by Kawariki's Win32API emulation and Tsumigeya's safe compatibility preload.
# Keep MiniFFI intact for native libraries; never try to load Windows DLLs.
# Upstream references and licenses: THIRD_PARTY_NOTICES.md.
module YuriWin32
  @warned = {}
  @styles = {-16 => 0x10000000, -20 => 0}
  @ini = {}
  @window = 1

  class << self
    def note(message)
      return if @warned[message] || @warned.size >= 128
      @warned[message] = true
      if defined?(YuriRgssBoot)
        YuriRgssBoot.note("Windows compatibility: #{message}")
      else
        STDOUT.puts("[Yuri RGSS] #{message}") rescue nil
      end
    end

    def write_bytes(buffer, value, max = nil, offset = 0)
      return false unless buffer.is_a?(String) && !buffer.frozen? && offset >= 0
      buffer.force_encoding(Encoding::BINARY)
      bytes = value.b
      n = [bytes.bytesize, buffer.bytesize - offset, max || bytes.bytesize].min
      return false if n < 0
      buffer[offset, n] = bytes.byteslice(0, n)
      n == bytes.bytesize
    rescue StandardError
      false
    end

    def rect(buffer)
      write_bytes(buffer, [0, 0, Graphics.width, Graphics.height].pack("l<4")) ? 1 : 0
    end

    def decode(value, wide = false)
      return "" if value.nil?
      s = value.to_s.dup
      if wide && (s.encoding == Encoding::UTF_16LE || s.encoding == Encoding::ASCII_8BIT)
        if s.encoding == Encoding::UTF_16LE || (s.bytesize.even? && s.bytes.any? { |b| b == 0 })
          s = s.force_encoding(Encoding::UTF_16LE).encode(Encoding::UTF_8, invalid: :replace, undef: :replace)
        end
      end
      s.split("\0", 2).first.to_s
    rescue StandardError
      ""
    end

    def message_text(value,wide=false)
      s=decode(value,wide)
      if !wide
        s=s.dup.force_encoding(Encoding::UTF_8)
        s=s.dup.force_encoding('Windows-31J').encode('UTF-8',invalid: :replace,undef: :replace) unless s.valid_encoding?
      end
      s.encode('UTF-8',invalid: :replace,undef: :replace)[0,6000]
    rescue StandardError
      ''
    end
    def message_box(args,wide)
      flags=args[3].to_i
      title=message_text(args[2],wide)
      body=message_text(args[1],wide)
      fatal=(flags & 0xf0)==0x10
      if fatal && defined?(YuriRgssBoot)
        YuriRgssBoot.record_error('Windows MessageBox', "#{title}\n#{body}")
      end
      if (flags&0xf)==0 && !body.empty? && Kernel.respond_to?(:msgbox)
        # A real native one-button dialog. Preserve IDOK and do not make
        # choices on behalf of the user for multi-button Win32 dialogs.
        Kernel.msgbox(title.empty? ? body : "#{title}\n\n#{body}")
        return 1
      end
      note("Windows MessageBox button layout unavailable")
      [3,4,5].include?(flags & 0xf) ? 7 : 1
    rescue StandardError
      note("Windows MessageBox unavailable; error retained")
      1
    end

    def ini(file)
      path = decode(file).tr("\\", "/")
      path = "Game.ini" if path.empty?
      # A game may request its own Windows-origin ini; do not expose app files.
      path = File.basename(path) if path =~ /\A[A-Za-z]:\//
      root = File.realpath(Dir.pwd)
      target = File.realpath(File.expand_path(path, root))
      return {} unless target.start_with?(root + File::SEPARATOR) && File.file?(target) && File.size(target) <= 2 * 1024 * 1024
      stamp = File.mtime(target)
      cached = @ini[target]
      return cached[1] if cached && cached[0] == stamp
      result = {}
      section = nil
      raw = File.binread(target)
      text = raw.force_encoding(Encoding::UTF_8)
      unless text.valid_encoding?
        text = raw.force_encoding(Encoding::Windows_31J).encode(Encoding::UTF_8, invalid: :replace, undef: :replace)
      end
      text.each_line do |line|
        entry = line.strip
        next if entry.start_with?(";", "#")
        if entry =~ /\A\[([^\]]+)\]/
          section = $1.strip.downcase
          result[section] ||= {}
        elsif section && entry.include?("=")
          key, value = entry.split("=", 2)
          result[section][key.strip.downcase] = value.strip
        end
      end
      @ini.clear if @ini.size >= 32
      @ini[target] = [stamp, result]
      result
    rescue StandardError
      {}
    end

    def profile_string(args, wide)
      section, key, fallback, buffer, count, file = args
      data = ini(decode(file, wide))
      s = decode(section, wide).downcase
      k = decode(key, wide).downcase
      # Win32 enumerates section/key names via double-null-terminated strings.
      enumerated = section.nil? || key.nil? || section == 0 || key == 0
      value = if section.nil? || section == 0
                data.keys.join("\0") + "\0"
              elsif key.nil? || key == 0
                (data[s] || {}).keys.join("\0") + "\0"
              else
                (data[s] || {}).fetch(k, decode(fallback, wide))
              end
      width = wide ? 2 : 1
      bytes = wide ? value.encode(Encoding::UTF_16LE, invalid: :replace, undef: :replace).b : value.b
      capacity = [count.to_i * width, buffer.is_a?(String) ? buffer.bytesize : 0].min
      return 0 if capacity < width
      terminated = enumerated ? 2 * width : width
      room = [capacity - terminated, 0].max
      room -= room % width
      length = [room, bytes.bytesize].min
      length -= length % width
      return 0 unless write_bytes(buffer, bytes.byteslice(0, length) + "\0".b * [terminated,capacity-length].min)
      length / width
    rescue StandardError
      0
    end

    def pressed(key)
      Input.respond_to?(:pressex?) && Input.pressex?(key.to_i)
    rescue StandardError
      false
    end

    def ticks
      (Process.clock_gettime(Process::CLOCK_MONOTONIC) * 1000).to_i & 0xffffffff
    rescue StandardError
      (Time.now.to_f * 1000).to_i & 0xffffffff
    end

    # The wfcrypt Windows DLL is a Rijndael-CBC adapter for some RGSS
    # TES/save scripts. Delegate ONLY its two exact calls to our dependency-free
    # ARM64 implementation; no Windows executable or game key is bundled.
    def wfcrypt(function, args)
      return 0 unless ["encrypt", "decrypt"].include?(function) && args.length == 6
      data, nb, nk, iv, key, length = args
      return 0 unless [4,6,8].include?(nb) && [4,6,8].include?(nk)
      return 0 unless data.is_a?(String) && !data.frozen? && iv.is_a?(String) && key.is_a?(String) &&
                      length.is_a?(Integer) && length >= 0 && length <= data.bytesize &&
                      length <= 512*1024*1024 && length % (4*nb) == 0 &&
                      iv.bytesize == 4*nb && key.bytesize == 4*nk
      return 0 unless defined?(MiniFFI)
      @wf_native ||= {}
      native = @wf_native[function]
      unless native
        lib_path = File.binread(File.join(File.dirname(__FILE__), "rgss_wfcrypt.path"), 4096).strip
        return 0 unless File.file?(lib_path) && File.basename(lib_path) == "libyuri_wfcrypt.so"
        native = MiniFFI.new(lib_path, "yuri_wf_#{function}", "piippl", "i")
        @wf_native[function] = native
      end
      data.force_encoding(Encoding::BINARY)
      status = native.call(data, nb, nk, iv.b.dup, key.b.dup, length)
      if status == 1
        note("wfcrypt #{function} via native Rijndael compatibility")
        return 1
      end
      note("wfcrypt #{function} did not succeed")
      0
    rescue StandardError => e
      note("wfcrypt #{function} unavailable: #{e.class}")
      0
    end

    def dispatch(dll, function, args)
      f = function.downcase
      case dll
      when "wfcrypt"
        return wfcrypt(f,args)
      when "kernel32", "kernelbase", "profile"
        case f
        when "getprivateprofilestring", "getprivateprofilestringa", "getprivateprofilestringw"
          return profile_string(args, f.end_with?("w"))
        when "getprivateprofileint", "getprivateprofileinta", "getprivateprofileintw"
          wide = f.end_with?("w")
          section, key, fallback, file = args
          value = (ini(decode(file, wide))[decode(section, wide).downcase] || {})[decode(key, wide).downcase]
          return value.nil? ? fallback.to_i : value.to_i
        when "writeprivateprofilestring", "writeprivateprofilestringa", "writeprivateprofilestringw"
          # Don't make filesystem mutations behind the RPG runtime's back.
          note("INI write is not emulated: #{function}")
          return 0
        when "rtlzeromemory", "zeromemory"
          buf, size = args
          write_bytes(buf, "\0".b * [[size.to_i, 0].max, buf.is_a?(String) ? buf.bytesize : 0, 1024 * 1024].min)
          return 0
        when "rtlmovememory", "copymemory"
          dst, src, size = args
          if dst.is_a?(String) && src.is_a?(String)
            write_bytes(dst, src.byteslice(0, [[size.to_i, 0].max, dst.bytesize].min))
          end
          return 0
        when "setfileattributes", "setfileattributesa", "setfileattributesw"
          # Existing game-local saves may be marked hidden/archive on Windows.
          # Emulate only their advisory metadata, never mutate filesystem
          # permissions or claim a missing save exists on Android.
          return 0 unless defined?(YuriRgssSaveCompat)
          return YuriRgssSaveCompat.set_attributes(decode(args[0],f.end_with?("w")),args[1])
        when "getfileattributes", "getfileattributesa", "getfileattributesw"
          return 0xffffffff unless defined?(YuriRgssSaveCompat)
          return YuriRgssSaveCompat.attributes(decode(args[0],f.end_with?("w")))
        when "gettickcount", "gettickcount64" then return ticks
        when "queryperformancecounter", "queryperformancefrequency"
          n = f == "queryperformancefrequency" ? 1000 : ticks
          return write_bytes(args[0], [n].pack("q<")) ? 1 : 0
        when "sleep" then sleep([[args[0].to_i, 0].max, 1000].min / 1000.0); return 0
        when "getcurrentprocessid", "getcurrentthreadid" then return Process.pid
        end
      when "user32", "gdi32"
        case f
        when "getclientrect", "getwindowrect" then return rect(args[1])
        when "systemparametersinfo", "systemparametersinfoa", "systemparametersinfow"
          return args[0].to_i == 0x30 ? rect(args[2]) : 0
        when "findwindow", "findwindowa", "findwindoww", "findwindowex", "findwindowexa", "findwindowexw",
             "getactivewindow", "getforegroundwindow", "getdesktopwindow", "getfocus", "setfocus", "getancestor",
             "getwindow", "getparent"
          return @window
        when "iswindow", "iswindowvisible", "showwindow", "setwindowpos", "movewindow", "setforegroundwindow",
             "updatewindow", "invalidate", "invalidaterect", "redrawwindow", "clienttoscreen", "screentoclient"
          return 1
        when "getwindowlong", "getwindowlonga", "getwindowlongw", "getwindowlongptr", "getwindowlongptra", "getwindowlongptrw"
          return @styles.fetch(args[1].to_i, 0)
        when "setwindowlong", "setwindowlonga", "setwindowlongw", "setwindowlongptr", "setwindowlongptra", "setwindowlongptrw"
          key = args[1].to_i
          old = @styles.fetch(key, 0)
          @styles[key] = args[2].to_i
          return old
        when "getsystemmetrics"
          return Graphics.width if [0,16,78].include?(args[0].to_i)
          return Graphics.height if [1,17,79].include?(args[0].to_i)
          return 1 if [80].include?(args[0].to_i)
          return 0
        when "adjustwindowrect", "adjustwindowrectex" then return 1
        when "getcursorpos"
          x = Input.mouse_x rescue 0
          y = Input.mouse_y rescue 0
          return write_bytes(args[0], [x.to_i, y.to_i].pack("l<2")) ? 1 : 0
        when "showcursor"
          Graphics.show_cursor = args[0].to_i != 0 if Graphics.respond_to?(:show_cursor=)
          return args[0].to_i != 0 ? 0 : -1
        when "getasynckeystate", "getkeystate" then return pressed(args[0]) ? 0x8000 : 0
        when "getkeyboardstate"
          data = (0...256).map { |k| pressed(k) ? 128 : 0 }.pack("C*")
          return write_bytes(args[0], data) ? 1 : 0
        when "mapvirtualkey", "mapvirtualkeya", "mapvirtualkeyw", "mapvirtualkeyex", "mapvirtualkeyexa", "mapvirtualkeyexw"
          return args[0].to_i
        when "messagebox", "messageboxa", "messageboxw"
          return message_box(args,f.end_with?("w"))
        when "getdc", "getwindowdc", "releasedc" then return 1
        when "getdevicecaps"
          return Graphics.width if args[1].to_i == 8
          return Graphics.height if args[1].to_i == 10
          return 32 if args[1].to_i == 12
          return 96 if [88,90].include?(args[1].to_i)
          return 0
        end
      when "winmm"
        case f
        when "timegettime" then return ticks
        when "mcisendstring", "mcisendstringa", "mcisendstringw"
          # Windows MCI video is not a native Android player. Make status
          # terminal so a polling intro cannot stay black forever.
          note("Windows MCI is unavailable; native Ogg Theora movie support remains")
          wide = f.end_with?("w")
          command = decode(args[0], wide).downcase
          if command.start_with?("status ")
            value = wide ? "stopped\0".encode(Encoding::UTF_16LE).b : "stopped\0".b
            write_bytes(args[1], value, args[2].to_i * (wide ? 2 : 1))
          end
          return 0
        end
      end
      note("unimplemented #{dll}##{function}")
      0
    rescue StandardError => e
      note("failed #{dll}##{function}: #{e.class}")
      0
    end
  end
end

# MKXP-Z aliases Win32API to native MiniFFI. Do not reopen that class, as
# doing so changes MiniFFI too. Replace only the alias, like Kawariki.
if Object.const_defined?(:Win32API, false)
  Object.send(:remove_const, :Win32API)
end
class Win32API
  def initialize(dll, function, *_signature)
    @dll = dll.to_s.tr("\\", "/").split("/").last.to_s.sub(/\.dll\z/i, "").downcase
    @function = function.to_s
  end
  def call(*args)
    YuriWin32.dispatch(@dll, @function, args)
  end
  alias Call call
end
# Prevent old Windows-only Ruby require files from replacing native MiniFFI.
["Win32API.rb", "win32api.rb"].each { |name| $LOADED_FEATURES << name unless $LOADED_FEATURES.include?(name) }
YuriWin32.note("preload enabled; MiniFFI preserved")
