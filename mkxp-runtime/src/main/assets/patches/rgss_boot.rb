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
# Do not prepend/alias Graphics.update. RGSS plugins commonly alias update
# after preload; a prepended probe would then call itself recursively.
