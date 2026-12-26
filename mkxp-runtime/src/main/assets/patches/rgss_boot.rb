# encoding: utf-8
# Bounded RGSS startup diagnostics written to the application's private runtime
# directory only. Never log script source, dialogue, variables or save content.
module YuriRgssBoot
  PATH = File.join(File.dirname(__FILE__), "rgss-boot.log")
  @count = 0
  @seen = {}
  @first_frame = false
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
      @trace = TracePoint.new(:script_compiled) do |event|
        begin
          seq = event.instruction_sequence
          path = seq.path.to_s
          # mkxp-z runs sections through eval. Don't log file paths or code.
          if path =~ /\A(\d{3,5}):/
            key = "script #{$1}"
          elsif path =~ /Section(\d+)/i
            key = "section #{$1}"
          else
            next
          end
          if !@seen[key] && @seen.size < 320
            @seen[key] = true
            note("Compiling #{key}")
          end
        rescue StandardError
          nil
        end
      end
      @trace.enable
    rescue StandardError
      nil
    end
    def first_frame
      return if @first_frame
      @first_frame = true
      note("Graphics.update completed")
      @trace.disable if @trace && @trace.enabled?
    rescue StandardError
      nil
    end
  end
end

YuriRgssBoot.note("Ruby preload reached; RGSS scripts decoded")
YuriRgssBoot.trace
if defined?(Graphics) && Graphics.respond_to?(:update)
  module YuriRgssBootGraphics
    def update(*args, &block)
      result = super(*args, &block)
      YuriRgssBoot.first_frame
      result
    end
  end
  Graphics.singleton_class.prepend(YuriRgssBootGraphics)
end
