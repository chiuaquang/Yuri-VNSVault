# encoding: utf-8
# mkxp-z reads load_data through PhysFS (exact case, unlike Windows) but
# writes save_data through Ruby File.open. Recover only an existing loose
# game-local save when the native reader cannot find it. Never invent a
# missing save, rescue a corrupt Marshal stream, or use a different game.
module YuriRgssSaveCompat
  ROOT = (File.realpath(Dir.pwd) rescue nil) unless const_defined?(:ROOT)
  SAVE_FOLDERS = %w[save saves savedata save_data].freeze unless const_defined?(:SAVE_FOLDERS)
  SAVE_EXT = /\.(?:rxdata|rvdata|rvdata2|sav|cdat|dat)\z/i unless const_defined?(:SAVE_EXT)
  MAX_BYTES = 512 * 1024 * 1024 unless const_defined?(:MAX_BYTES)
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
      entries=Dir.entries(dir)
      return [name,false] if entries.include?(name)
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
    def missing_open?(error,name)
      return false unless name.is_a?(String)
      # Native NoFileError maps to Errno::ENOENT carrying the input name.
      # A Marshal _load method may itself raise ENOENT; never re-run it.
      location=error.backtrace_locations && error.backtrace_locations.first
      return false if location && location.base_label!='load_data'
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
    def write_name(name)
      path=resolve(name,true)
      path ? path.delete_prefix(ROOT+File::SEPARATOR) : name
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
      raise unless file && File.size(file)<=YuriRgssSaveCompat::MAX_BYTES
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
