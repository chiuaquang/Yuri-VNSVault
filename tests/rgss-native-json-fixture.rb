# Host mock of mkxp's native HTTPLite::JSON.parse: native JSON number handling
# converts integers to Float, and embedded Ruby has no loadable stdlib.
module HTTPLite
  module JSON
    def self.to_native(v)
      case v
      when Integer then v.to_f
      when Array then v.map { |item| to_native(item) }
      when Hash then v.transform_values { |item| to_native(item) }
      else v
      end
    end
    def self.parse(raw); to_native(::JSON.parse(raw)); end
  end
end
module Kernel
  alias yuri_fixture_require require
  def require(name)
    raise LoadError, "Mock embedded Ruby has no #{name}" if %w[json securerandom].include?(name)
    yuri_fixture_require(name)
  end
end
