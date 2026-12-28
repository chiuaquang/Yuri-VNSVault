# encoding: utf-8
# Bounded RGSS startup diagnostics written to the application's private runtime
# directory only. Startup trace never logs source, dialogue, variables or saves.
# Fatal errors are kept separately for explicit user export.
module YuriRgssBoot
  PATH = File.join(File.dirname(__FILE__), "rgss-boot.log")
  @count = 0
  @seen = {}
  class << self
    def note(text)
      return if @count >= 360
      @count += 1
      File.open(PATH, "ab") do |io|
        io.write("#{Time.now.strftime('%H:%M:%S')} #{text.to_s.gsub(/[\r\n]/,' ')[0,240]}\n")
      end
    rescue StandardError
      # Diagnostics must never prevent the game from running.
      nil
    end
    def error_path
      marker=File.join(File.dirname(__FILE__),'rgss_error_game')
      id=File.file?(marker) ? File.read(marker,129).strip : 'default'
      return nil unless id.match?(/\A[A-Za-z0-9][A-Za-z0-9_-]{0,127}\z/)
      dir=File.join(File.dirname(__FILE__),'rgss-errors')
      Dir.mkdir(dir) unless File.directory?(dir)
      return nil if File.symlink?(dir)
      path=File.join(dir,id+'.txt')
      return nil if File.symlink?(path)
      path
    rescue StandardError
      nil
    end
    def error_text(value,limit=4096)
      value.to_s.encode('UTF-8',invalid: :replace,undef: :replace)[0,limit]
    rescue StandardError
      '[unavailable]'
    end
    def record_error(kind,detail)
      path=error_path
      return unless path
      if !@error_started
        @error_started=true
        File.binwrite(path,"Yuri RGSS error • #{Time.now}\n")
      end
      return if File.size(path)>24576
      File.open(path,'ab'){|io|io.write("#{error_text(kind,80)}\n#{error_text(detail,6000)}\n\n")}
      note("Fatal game diagnostic captured")
    rescue StandardError
      nil
    end
    def record_exception(error)
      return unless error.is_a?(Exception)
      frames=Array(error.backtrace).first(16).map{|frame|error_text(frame,220)}.join("\n")
      record_error(error.class.name,"#{error_text(error.message)}\n#{frames}")
    rescue StandardError
      nil
    end
    # Some RGSS games catch fatal exceptions themselves and invoke MessageBoxA,
    # then exit with status 0. Preserve the exception before the game's own
    # formatter can fail. Only install on an actual MessageBox.fatalerror method.
    def watch_fatal_handler
      return unless defined?(TracePoint)
      install = lambda do
        if defined?(::MessageBox) && ::MessageBox.respond_to?(:fatalerror) && !@fatal_hooked
          @fatal_hooked=true
          ::MessageBox.singleton_class.prepend(Module.new do
            def fatalerror(error,*args,&block)
              YuriRgssBoot.record_exception(error)
              super(error,*args,&block)
            end
          end)
          @fatal_watch.disable if @fatal_watch
        end
      end
      install.call
      return if @fatal_hooked
      @fatal_watch=TracePoint.new(:end){|_| install.call}
      @fatal_watch.enable
    rescue StandardError
      nil
    end
    # Only record raises at the battle boundary or SystemExit. Native
    # mkxp-z treats SystemExit as a normal return, so it can hide the exact
    # source of a silent exit. Do NOT suppress or rescue game exceptions.
    def watch_exit
      return unless defined?(TracePoint)
      @raise_count=0
      @raise_watch=TracePoint.new(:raise) do |event|
        begin
          error=event.raised_exception
          system_exit=error.is_a?(SystemExit)
          fatal_class=error.is_a?(SystemStackError) || error.is_a?(NoMemoryError)
          # A custom script may catch a critical exception or show a dialog
          # itself then exit. Record bounded classes and section locations.
          next unless system_exit || fatal_class || (@battle_active && @raise_count<24)
          @raise_count+=1 unless system_exit
          kind=error.class.name
          details=if system_exit
                    " status=#{error.status}"
                  elsif error.is_a?(Errno::ENOENT)
                    " missing=#{error_text(error.message,120)}"
                  else
                    ""
                  end
          frames=Array(error.backtrace).first(4).map do |frame|
            # Numeric script section and line only, or a bounded method label.
            f=error_text(frame,220)
            if f =~ /\A(\{\d+\}|Section\d+)(?::(\d+))?/i
              "#{$1}:#{$2}"
            elsif f =~ /\A(\d{3,5}):.*:(\d+):/
              "Section#{$1}:#{$2}"
            else
              f.sub(%r{\A.*/},'')
            end
          end.join(" <- ")
          note("Ruby raise #{kind}#{details} at #{frames}")
          record_exception(error) if fatal_class || (system_exit && error.status!=0)
        rescue StandardError
          nil
        end
      end
      @raise_watch.enable
    rescue StandardError
      nil
    end
    # Ruby 3.1 in mkxp-z supports target-specific TracePoint; only observe
    # a handful of battle entry points. No method aliasing, no per-frame
    # trace, no source/code or gameplay state logged.
    def install_battle_probes
      return if @battle_probes_installed
      @battle_probes_installed=true
      @battle_probes=[]
      @battle_notes=0
      targets=[]
      targets << [::Game_Interpreter,:command_301,false] if defined?(::Game_Interpreter)
      targets << [::BattleManager,:setup,true] if defined?(::BattleManager)
      if defined?(::SceneManager)
        [:run,:exit].each{|m| targets << [::SceneManager,m,true]}
      end
      if defined?(::Scene_Battle)
        [:start,:create_spriteset,:create_all_windows,:post_start,:terminate].each{|m| targets << [::Scene_Battle,m,false]}
      end
      targets.each do |klass,name,singleton|
        begin
          method=singleton ? klass.method(name) : klass.instance_method(name)
          label="#{klass.name}.#{name}"
          probe=TracePoint.new(:call,:return) do |event|
            begin
              # A targeted trace also sees nested block events only if
              # requested; :call/:return is the method boundary.
              next unless event.method_id==name
              @battle_active=true if event.event==:call && [:command_301,:start].include?(name)
              if @battle_notes<60
                note("Battle #{label} #{event.event==:call ? 'enter' : 'leave'}")
                if name==:exit && event.event==:call
                  note("Scene exit caller: #{caller_locations(1,4).map{|loc|error_text(loc.to_s,130)}.join(' <- ')}")
                end
                @battle_notes+=1
              end
              @battle_active=false if name==:terminate && event.event==:return
            rescue StandardError
              nil
            end
          end
          probe.enable(target: method)
          @battle_probes << probe
        rescue StandardError
          nil
        end
      end
      note("Battle probes installed: #{@battle_probes.length}") unless @battle_probes.empty?
    rescue StandardError
      nil
    end
    def trace
      return unless defined?(TracePoint)
      # On a large title the old trace opened and closed a file hundreds of
      # times on the startup thread. Checkpoints preserve stall diagnostics,
      # while compatibility retries may explicitly request per-script detail.
      expected = defined?($RGSS_SCRIPTS) && $RGSS_SCRIPTS.respond_to?(:length) ? $RGSS_SCRIPTS.length : nil
      detail_path = File.join(File.dirname(__FILE__), "rgss_trace_detail")
      detailed = File.file?(detail_path) && File.read(detail_path, 8).to_s.strip == "1"
      note("Script sections: #{expected || 'unknown'}; trace=#{detailed ? 'detailed' : 'checkpoints'}")
      @trace = TracePoint.new(:script_compiled) do |event|
        begin
          seq = event.instruction_sequence
          path = seq.path.to_s
          # Recognize all mkxp section formats, never log source or script names.
          if path =~ /\A(\d{3,5}):/ || path =~ /\ASection(\d+)\z/i || path =~ /\A\{(\d+)\}\z/
            index = $1.to_i
          else
            next
          end
          if !@seen[index] && @seen.size < 640
            @seen[index] = true
            last = expected && index == expected - 1
            note("Compiling script %03d" % index) if detailed || @seen.size <= 2 || index % 16 == 0 || last
            # In the user's 313-section title, the main loop starts in
            # section 311. Install before the final sections execute.
            if expected && index>=expected-2
              install_battle_probes
              # Common windows are defined by this point, before the main
              # splash/confirmation screen can paint characters individually.
              if defined?(TsumigeyaRuntime)
                [:hook_messages,:hook_rich_text,:hook_essentials_messages,:hook_prefetch].each do |hook|
                  begin; TsumigeyaRuntime.public_send(hook); rescue StandardError; end
                end
              end
            end
            # The final compiled section generally enters the game's main loop;
            # no reason to keep the interpreter's trace hook active afterwards.
            if last || @seen.size >= 640
              note("Startup trace complete")
              @trace.disable
            end
          end
        rescue StandardError
          nil
        end
      end
      @trace.enable
    rescue StandardError
      nil
    end
  end
end

YuriRgssBoot.note("Ruby preload reached; RGSS scripts decoded")
YuriRgssBoot.trace
YuriRgssBoot.watch_fatal_handler
YuriRgssBoot.watch_exit
at_exit do
  error=$!
  if error && (!error.is_a?(SystemExit) || error.status!=0)
    YuriRgssBoot.record_exception(error)
  end
end
# Do not prepend/alias Graphics.update. RGSS plugins commonly alias update
# after preload; a prepended probe would then call itself recursively.
