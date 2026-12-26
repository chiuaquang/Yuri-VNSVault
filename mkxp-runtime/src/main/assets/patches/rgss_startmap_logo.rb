# encoding: utf-8
# Loaded only after Java has verified both exact map/CE fingerprints and opt-in.
# No Graphics or Input overrides, no game files written, no CE initialization skipped.
module YuriStartMapConfirm
  class << self
    def note(s)
      YuriRgssBoot.note(s) if defined?(YuriRgssBoot)
    rescue StandardError
      nil
    end
    def apply_once
      return false unless defined?($game_map) && $game_map && $game_map.map_id == 3
      event = $game_map.events[2]
      raw = event && event.instance_variable_get(:@event)
      return false unless raw && raw.id == 2 && raw.pages.length == 3
      p0,p1,p2 = raw.pages
      return false unless [p0,p1,p2].all? { |p| p.trigger == 3 }
      # Keep the entire initialization and self-switch page intact.
      return false unless p0.list.map(&:code) == [117,108,123,0] && p0.list[0].parameters == [99]
      return false unless p1.list.map(&:code) == [111,108,123,0,411,0,412,0]
      return false unless p2.list.map(&:code) == [111,108,408,355,0,411,0,412,0]
      return false unless p2.list[3].parameters.length == 1 &&
        p2.list[3].parameters[0].to_s.strip == "GameManager.title"
      a,b = p1.list[0].parameters,p2.list[0].parameters
      return false unless a == [11,13] && b == [11,13] && !a.frozen? && !b.frozen?
      return false unless p1.list[0].indent == 0 && p2.list[0].indent == 0 &&
        p1.list[2].indent == 1 && p2.list[3].indent == 1
      begin
        # RGSS command 111 branch 12 evaluates Ruby condition. Only these
        # two exact post-initialization confirm checks are replaced.
        a.replace([12,"true"])
        b.replace([12,"true"])
      rescue StandardError
        a.replace([11,13]) unless a.frozen?
        b.replace([11,13]) unless b.frozen?
        return false
      end
      note("Optional logo confirm bypass applied; initialization preserved")
      true
    rescue StandardError
      note("Logo confirm unchanged: incompatible startup map")
      false
    end
    def arm_return
      # Target a single method, not every interpreter call.
      @return_trace = TracePoint.new(:return) do |ev|
        if ev.method_id == :setup_startmap && ev.self.equal?(DataManager)
          @return_trace.disable
          note("Logo confirm unchanged: map guard did not match") unless apply_once
        end
      end
      @return_trace.enable(target: DataManager.method(:setup_startmap))
    rescue StandardError
      @return_trace.disable if @return_trace
      note("Logo confirm unchanged: target trace unsupported")
    end
    def install
      if defined?(DataManager) && DataManager.respond_to?(:setup_startmap)
        arm_return
      else
        @definition_trace = TracePoint.new(:end) do |ev|
          if defined?(DataManager) && ev.self.equal?(DataManager) && DataManager.respond_to?(:setup_startmap)
            @definition_trace.disable
            arm_return
          end
        end
        @definition_trace.enable
      end
    rescue StandardError
      @definition_trace.disable if @definition_trace
      note("Logo confirm unchanged: startup trace unavailable")
    end
  end
end
YuriStartMapConfirm.install
