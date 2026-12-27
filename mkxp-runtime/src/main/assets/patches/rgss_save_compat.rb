# encoding: utf-8
# mkxp-z reads load_data through PhysFS (exact case, unlike Windows) but
# writes save_data through Ruby File.open. Recover only an existing loose
# game-local save when the native reader cannot find it. Never invent a
# missing save, rescue a corrupt Marshal stream, or use a different game.
module YuriRgssSaveCompat
  ROOT = (File.realpath(Dir.pwd) rescue nil) unless const_defined?(:ROOT)
  SAVE_FOLDERS = %w[save saves savedata save_data].freeze unless const_defined?(:SAVE_FOLDERS)
  SAVE_EXT = /\.(?:rxdata|rvdata|rvdata2|sav|cdat|dat|png|bmp|jpe?g|gif|webp)\z/i unless const_defined?(:SAVE_EXT)
  MAX_BYTES = 512 * 1024 * 1024 unless const_defined?(:MAX_BYTES)
  PHYSFS_ERROR = defined?(::PHYSFSError) ? ::PHYSFSError : Errno::ENOENT unless const_defined?(:PHYSFS_ERROR)
  class << self
    def fold(name)
      name.tr('A-Z','a-z')
    end
    def segments(name)
      return nil unless ROOT && name.is_a?(String) && name.valid_encoding? && name.bytesize.between?(1,512)
      return nil if name.include?("\0") || name.include?(':')
      parts=name.tr('\\','/').split('/',-1)
      parts.shift if parts.first=='.'
      return nil if parts.empty? || parts.length>5 || parts.any?{|part| part.empty? || part.start_with?('.')}
      return nil unless parts.last.match?(SAVE_EXT)
      if parts.length==1
        return nil unless fold(parts.last).match?(/\A(?:save|autosave|quicksave)[ _-]?\d*\.(?:rxdata|rvdata|rvdata2|sav|cdat|dat)\z/)
      else
        return nil unless SAVE_FOLDERS.include?(fold(parts.first))
      end
      # Keep ordinary game scripts/data and deliberate changed-directory IO
      # on the original native path, without searching the whole tree.
      return nil unless File.realpath(Dir.pwd)==ROOT
      parts
    rescue StandardError
      nil
    end
    def select_child(dir,name)
      # Common exact spelling uses a single stat instead of enumerating a
      # directory (potentially thousands of files on shared Android storage).
      begin
        File.lstat(File.join(dir,name))
        return [name,false]
      rescue Errno::ENOENT, Errno::ENOTDIR
        # Windows-style names need a bounded case lookup only on a miss.
      end
      entries=Dir.entries(dir)
      matches=entries.select{|entry| fold(entry)==fold(name)}
      [matches.length==1 ? matches.first : nil,matches.length>1]
    end
    def resolve(name,writing=false,missing=nil)
      parts=segments(name)
      return nil unless parts
      path=ROOT
      parts.each_with_index do |part,index|
        last=index==parts.length-1
        selected,ambiguous=select_child(path,part)
        return nil if ambiguous
        if !selected
          # save_data may create a requested slot, but only inside an
          # already existing verified directory. No mkdir or dummy file.
          return missing unless writing && last
          selected=part
        end
        path=File.join(path,selected)
        if !last
          return nil unless File.directory?(path) && !File.symlink?(path)
        elsif File.exist?(path) || File.symlink?(path)
          return nil unless File.file?(path) && !File.symlink?(path)
        else
          return missing unless writing
        end
      end
      parent=File.realpath(File.dirname(path))
      return nil unless parent==ROOT || parent.start_with?(ROOT+File::SEPARATOR)
      path
    rescue StandardError
      nil
    end
    def missing_open?(error,name,method='load_data')
      return false unless name.is_a?(String)
      # Native NoFileError maps to Errno::ENOENT carrying the input name.
      # A Marshal _load method may itself raise ENOENT; never re-run it.
      location=error.backtrace_locations && error.backtrace_locations.first
      return false if location && location.base_label!=method
      error.message==name || error.message.end_with?(" - #{name}")
    rescue StandardError
      false
    end
    def read_path(name)
      missing=Object.new
      path=resolve(name,false,missing)
      return path unless path.equal?(missing)
      parts=segments(name)
      return nil unless parts && parts.length>1
      # Earlier Ruby File.open on Linux could leave a Windows-style backslash
      # filename at the game root. Read that existing file, leaving it intact.
      old=File.join(ROOT,parts.join('\\'))
      return old if File.file?(old) && !File.symlink?(old) && File.realpath(File.dirname(old))==ROOT
      nil
    rescue StandardError
      nil
    end
    def relative(path)
      path && path.delete_prefix(ROOT+File::SEPARATOR)
    end
    def write_name(name)
      # Keep an existing legacy literal-backslash slot rather than creating
      # a second physical file under the normalized folder on the next save.
      relative(read_path(name) || resolve(name,true)) || name
    end
    def read_name(name)
      relative(read_path(name)) || name
    end
    def writable_mode?(args,opts)
      mode=opts[:mode] || args.first
      return (mode & (File::WRONLY|File::RDWR|File::CREAT))!=0 if mode.is_a?(Integer)
      mode.is_a?(String) && (mode.start_with?('w','a') || mode.include?('+'))
    end
    def open_name(name,args,opts)
      writable_mode?(args,opts) ? write_name(name) : read_name(name)
    end
    # Save folders may have Windows-style case/attributes. Resolve only
    # existing game-local folders, never arbitrary directory trees.
    def directory_path(name)
      return nil unless ROOT && name.is_a?(String) && name.valid_encoding? && name.bytesize.between?(1,512)
      return nil if name.include?("\0") || name.include?(':')
      parts=name.tr('\\','/').split('/',-1)
      parts.shift if parts.first=='.'
      return nil if parts.empty? || parts.length>4 || parts.any?{|part| part.empty? || part.start_with?('.')}
      return nil unless SAVE_FOLDERS.include?(fold(parts.first)) && File.realpath(Dir.pwd)==ROOT
      path=ROOT
      parts.each do |part|
        selected,ambiguous=select_child(path,part)
        return nil unless selected && !ambiguous
        path=File.join(path,selected)
        return nil unless File.directory?(path) && !File.symlink?(path)
      end
      path
    rescue StandardError
      nil
    end
    def attribute_path(name)
      read_path(name) || directory_path(name)
    end
    def attributes(name)
      file=attribute_path(name)
      return 0xffffffff unless file
      flags=(@attributes ||= {})[file] || 0
      flags|=0x10 if File.directory?(file)
      flags|=1 unless File.writable?(file)
      flags==0 ? 0x80 : flags
    rescue StandardError
      0xffffffff
    end
    def set_attributes(name,flags)
      file=attribute_path(name)
      return 0 unless file && flags.is_a?(Integer) && flags>0
      # Hidden/system/archive/normal attributes are advisory Windows metadata.
      # Android does not need them to load a save. Never chmod, rename, alter
      # file data, or pretend a missing file exists; do not spoof read-only.
      return 0 unless (flags & ~0xa7)==0 && (flags & 1 != 0)==!File.writable?(file)
      return 0 if flags&0x80!=0 && flags!=0x80
      @attributes ||= {}
      @attributes.clear if @attributes.size>=256
      @attributes[file]=flags & 0x26
      1
    rescue StandardError
      0
    end
    def bitmap_file(name)
      file=read_path(name)
      return nil unless file && File.size(file).between?(1,64*1024*1024)
      signature=File.binread(file,12)
      return nil unless signature.start_with?("\x89PNG\r\n\x1a\n".b,"\xff\xd8\xff".b,"BM".b,"GIF87a".b,"GIF89a".b) ||
        (signature.start_with?("RIFF".b) && signature.byteslice(8,4)=="WEBP".b)
      file
    rescue StandardError
      nil
    end
    def retry_bitmap(name,error)
      native_missing=error.is_a?(Errno::ENOENT) && missing_open?(error,name,'initialize')
      location=error.backtrace_locations && error.backtrace_locations.first
      stale_path=error.is_a?(PHYSFS_ERROR) && !error.is_a?(Errno::ENOENT) &&
        error.message.start_with?('PhysFS: ') && location && location.base_label=='initialize'
      return nil unless native_missing || stale_path
      file=bitmap_file(name)
      return nil unless file
      # Native runtime opens current loose save images directly without
      # rebuilding the recursive path cache. Retry only the true filename.
      path=relative(file)
      return nil if path.include?('\\')
      YuriRgssBoot.note('RGSS save image resolved directly') if defined?(YuriRgssBoot)
      path
    rescue StandardError, PHYSFS_ERROR
      nil
    end
    def save_failure(kind,name)
      return unless segments(name)
      status=read_path(name) ? 'existing loose file' : 'no verified loose file'
      @save_failures ||= {}
      key=[kind,status]
      return if @save_failures[key]
      @save_failures[key]=true
      YuriRgssBoot.note("RGSS save lookup #{kind}: #{status}") if defined?(YuriRgssBoot)
    rescue StandardError
      nil
    end
    def note
      return if @noted
      @noted=true
      YuriRgssBoot.note('Recovered a loose RGSS save via native-first fallback') if defined?(YuriRgssBoot)
    rescue StandardError
      nil
    end
  end
  module Hooks
    def load_data(*args,&block)
      super(*args,&block)
    rescue Errno::ENOENT => native_error
      name=args.first
      raise unless args.length.between?(1,2) && YuriRgssSaveCompat.missing_open?(native_error,name)
      file=YuriRgssSaveCompat.read_path(name)
      unless file && File.size(file)<=YuriRgssSaveCompat::MAX_BYTES
        YuriRgssSaveCompat.save_failure('load_data',name)
        raise
      end
      # Match kernelLoadDataInt: raw mode reads binary string (nil for an
      # empty file); Marshal mode uses the same native Marshal.load wrapper.
      data=File.binread(file)
      YuriRgssSaveCompat.note
      args[1]==true ? (data.empty? ? nil : data) : Marshal.load(data.empty? ? nil : data)
    end
    def save_data(*args,&block)
      if args.length==2 && args[1].is_a?(String)
        args[1]=YuriRgssSaveCompat.write_name(args[1])
      end
      super(*args,&block)
    end
  end
  module FileHooks
    def open(name,*args,**opts,&block)
      super(YuriRgssSaveCompat.open_name(name,args,opts),*args,**opts,&block)
    rescue Errno::ENOENT
      YuriRgssSaveCompat.save_failure('File.open',name)
      raise
    end
    def new(name,*args,**opts,&block)
      super(YuriRgssSaveCompat.open_name(name,args,opts),*args,**opts,&block)
    end
    def read(name,*args,**opts)
      super(YuriRgssSaveCompat.read_name(name),*args,**opts)
    rescue Errno::ENOENT
      YuriRgssSaveCompat.save_failure('File.read',name)
      raise
    end
    def binread(name,*args,**opts)
      super(YuriRgssSaveCompat.read_name(name),*args,**opts)
    rescue Errno::ENOENT
      YuriRgssSaveCompat.save_failure('File.binread',name)
      raise
    end
    def write(name,*args,**opts)
      super(YuriRgssSaveCompat.write_name(name),*args,**opts)
    end
    def binwrite(name,*args,**opts)
      super(YuriRgssSaveCompat.write_name(name),*args,**opts)
    end
    def exist?(name)
      super || !!YuriRgssSaveCompat.attribute_path(name)
    end
    def exists?(name); exist?(name); end
    def file?(name)
      super || !!YuriRgssSaveCompat.read_path(name)
    end
    def directory?(name)
      super || !!YuriRgssSaveCompat.directory_path(name)
    end
    def delete(*names)
      super(*names.map{|name|YuriRgssSaveCompat.read_name(name)})
    end
    def unlink(*names)
      super(*names.map{|name|YuriRgssSaveCompat.read_name(name)})
    end
    def rename(from,to)
      if YuriRgssSaveCompat.segments(from) && YuriRgssSaveCompat.segments(to)
        from=YuriRgssSaveCompat.read_name(from)
        to=YuriRgssSaveCompat.write_name(to)
      end
      super(from,to)
    end
  end
  module FileTestHooks
    def exist?(name)
      super || !!YuriRgssSaveCompat.attribute_path(name)
    end
    def exists?(name); exist?(name); end
    def file?(name)
      super || !!YuriRgssSaveCompat.read_path(name)
    end
    def directory?(name)
      super || !!YuriRgssSaveCompat.directory_path(name)
    end
  end
  NATIVE_BITMAP_INITIALIZE=Bitmap.instance_method(:initialize) if defined?(Bitmap) && !const_defined?(:NATIVE_BITMAP_INITIALIZE)
  module BitmapSaveHooks
    def initialize(*args,&block)
      # Game scripts may alias a preloaded constructor. On reentry call the
      # original native constructor, not a recursive alias chain.
      if @yuri_save_bitmap_initializing
        return YuriRgssSaveCompat::NATIVE_BITMAP_INITIALIZE.bind(self).call(*args,&block)
      end
      begin
        @yuri_save_bitmap_initializing=true
        # Native non-save resource, size constructors and decoding errors
        # continue unchanged; never manufacture a blank thumbnail.
        super(*args,&block)
      rescue Errno::ENOENT,YuriRgssSaveCompat::PHYSFS_ERROR=>error
        name=args.first
        raise unless args.length==1 && name.is_a?(String)
        file=YuriRgssSaveCompat.retry_bitmap(name,error)
        unless file
          YuriRgssSaveCompat.save_failure('Bitmap.new',name)
          raise
        end
        YuriRgssSaveCompat::NATIVE_BITMAP_INITIALIZE.bind(self).call(file,&block)
      ensure
        @yuri_save_bitmap_initializing=false
      end
    end
    private :initialize
  end
  module PrivateHooks
    include Hooks
    private :load_data,:save_data
  end
end
# Kernel module functions are private instance methods as well as public
# singleton methods. Preserve both entry points and their visibility.
if Kernel.private_method_defined?(:load_data) && Kernel.private_method_defined?(:save_data) && Kernel.respond_to?(:load_data) && Kernel.respond_to?(:save_data)
  Kernel.prepend(YuriRgssSaveCompat::PrivateHooks) unless Kernel.ancestors.include?(YuriRgssSaveCompat::PrivateHooks)
  # A singleton class inherits Object/Kernel ancestors too; the inherited
  # Hooks module is not the singleton prepend. Mark that installation separately.
  unless Kernel.singleton_class.instance_variable_defined?(:@yuri_save_compat_installed)
    Kernel.singleton_class.prepend(YuriRgssSaveCompat::Hooks)
    Kernel.singleton_class.instance_variable_set(:@yuri_save_compat_installed,true)
  end
end

# A game's custom save script may use Ruby File.open/FileTest rather than
# Kernel.save_data. Keep these paths consistent for known save names only.
File.singleton_class.prepend(YuriRgssSaveCompat::FileHooks) unless File.singleton_class.ancestors.include?(YuriRgssSaveCompat::FileHooks)
FileTest.singleton_class.prepend(YuriRgssSaveCompat::FileTestHooks) unless FileTest.singleton_class.ancestors.include?(YuriRgssSaveCompat::FileTestHooks)
Bitmap.prepend(YuriRgssSaveCompat::BitmapSaveHooks) if defined?(Bitmap) && !Bitmap.ancestors.include?(YuriRgssSaveCompat::BitmapSaveHooks)
