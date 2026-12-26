# encoding: utf-8
# Only loaded when PhysFS's recursive path cache is disabled. Never scan
# the entire game or write aliases/resources into it.
module YuriRgssResourceCase
  IMAGE_EXT = /\.(?:png|jpe?g|bmp|gif|webp|tga|pcx|tif|tiff)\z/i
  @corrected = {}
  class << self
    def fold(s)
      s.tr('A-Z','a-z')
    end
    def find(path)
      return nil unless path.is_a?(String) && path.valid_encoding? && !path.include?("\0")
      segments = path.tr('\\','/').split('/',-1)
      return nil unless segments.length >= 2 && fold(segments.first)=='graphics'
      return nil if segments.any?{|s| s.empty? || s=='.' || s=='..'}
      requested = segments.pop
      current = '.'
      actual = []
      segments.each do |part|
        entries = Dir.entries(current)
        exact = entries.include?(part) ? part : nil
        candidates = entries.select{|n| fold(n)==fold(part)}
        selected = exact || (candidates.length==1 ? candidates.first : nil)
        return nil unless selected
        current = File.join(current,selected)
        return nil unless File.directory?(current) && !File.symlink?(current)
        actual << selected
      end
      entries=Dir.entries(current)
      matches = entries.select do |n|
        next false unless n.match?(IMAGE_EXT)
        stem = requested.match?(IMAGE_EXT) ? n : n.sub(IMAGE_EXT,'')
        fold(stem)==fold(requested) && File.file?(File.join(current,n)) && !File.symlink?(File.join(current,n))
      end
      # Don't choose among multiple case/format variants unless the native
      # lookup would accept the exact original basename.
      exact = matches.select{|n| (requested.match?(IMAGE_EXT) ? n : n.sub(IMAGE_EXT,''))==requested}
      selected = if exact.length==1 then exact.first
                 elsif matches.length==1 then matches.first
                 end
      return nil unless selected
      result=(actual+[selected]).join('/')
      return nil if result==path
      result
    rescue StandardError
      nil
    end
    def cached(path)
      @corrected[path]
    end
    def remember(path,result)
      @corrected[path.dup.freeze]=result.freeze if @corrected.size<1024
    end
  end
end
if defined?(Bitmap) && !Bitmap.respond_to?(:yuri_resource_original_new)
  class << Bitmap
    alias_method :yuri_resource_original_new, :new
    def new(*args,&block)
      # Preserve width/height and all non-path constructors.
      return yuri_resource_original_new(*args,&block) unless args.length==1 && args[0].is_a?(String)
      path=args[0]
      cached=YuriRgssResourceCase.cached(path)
      begin
        return yuri_resource_original_new(cached || path,&block)
      rescue Errno::ENOENT
        # The native NoFileError maps to ENOENT. Other engine exceptions are
        # propagated unchanged, including broken images and GPU failures.
        corrected=YuriRgssResourceCase.find(path)
        raise unless corrected && corrected!=cached
        bitmap=yuri_resource_original_new(corrected,&block)
        YuriRgssResourceCase.remember(path,corrected)
        YuriRgssBoot.note('Resolved missing loose graphics casing') if defined?(YuriRgssBoot)
        bitmap
      end
    end
  end
end
