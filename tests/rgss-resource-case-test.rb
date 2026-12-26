require 'tmpdir'
require 'fileutils'
source=File.expand_path('../mkxp-runtime/src/main/assets/patches/rgss_resource_case.rb',__dir__)
def assert(x,msg);raise msg unless x;end
class Bitmap
  def self.new(*args)
    return args if args.size==2
    path=args.first
    raise RuntimeError,'broken decoder' if path.end_with?('Broken')
    dir=File.dirname(path); name=File.basename(path)
    entries=Dir.exist?(dir) ? Dir.entries(dir) : []
    exact=entries.find{|n|n==name || n.start_with?(name+'.')}
    raise Errno::ENOENT,path unless exact
    [dir,exact].join('/')
  end
end
Dir.mktmpdir('resource-case') do |root|
  Dir.chdir(root) do
    FileUtils.mkdir_p('Graphics/System')
    %w[IconSet.png window.png Exact.png Broken.png Ambig.PNG AMBIG.png].each{|n|File.write("Graphics/System/#{n}",'fixture')}
    load source
    assert(Bitmap.new(128,32)==[128,32],'numeric ctor changed')
    assert(Bitmap.new('Graphics/System/Iconset')=='Graphics/System/IconSet.png','actual battle icon')
    assert(Bitmap.new('Graphics/System/Window')=='Graphics/System/window.png','actual window')
    assert(Bitmap.new('graphics/system/Iconset')=='Graphics/System/IconSet.png','case in directory')
    assert(Bitmap.new('Graphics/System/Exact')=='Graphics/System/Exact.png','exact original')
    assert(Bitmap.new('Graphics/System/Iconset')=='Graphics/System/IconSet.png','cached path')
    assert(!File.exist?('Graphics/System/Iconset.png'),'modified game')
    ['Graphics/System/ambig','Graphics/System/Missing','Graphics/../missing'].each do |path|
      begin;Bitmap.new(path);raise 'missing error suppressed';rescue Errno::ENOENT;end
    end
    begin;Bitmap.new('Graphics/System/Broken');raise 'decoder error suppressed';rescue RuntimeError=>e;assert(e.message=='broken decoder','different error');end
    class << Bitmap
      alias test_game_alias new
      def new(*args);test_game_alias(*args);end
    end
    assert(Bitmap.new('Graphics/System/Iconset')=='Graphics/System/IconSet.png','game alias recursion')
    puts 'PASS: exact/native path, battle icon/window, directory case, cached path, ambiguous/missing, decoder errors, game alias, no writes'
  end
end
