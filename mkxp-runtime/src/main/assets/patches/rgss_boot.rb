# encoding: utf-8
# Bounded RGSS startup diagnostics written to the application's private runtime
# directory only. Never log script source, dialogue, variables or save content.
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
# Do not prepend/alias Graphics.update. RGSS plugins commonly alias update
# after preload; a prepended probe would then call itself recursively.
