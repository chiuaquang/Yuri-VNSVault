package yuri.vnsvault.shared;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Bounded metadata-only discovery. Names are hints, never a proof of authenticity. */
public final class CubismSdkDiscovery {
 private static final int MAX_DOWNLOAD_ENTRIES=2048, MAX_CANDIDATES=32, MAX_GAME_ENTRIES=4096, MAX_GAME_DEPTH=8;
 private CubismSdkDiscovery(){}
 public static boolean officialName(String name){
  return name!=null&&name.matches("(?i)CubismSdkForNative(?:[-_][a-z0-9._-]{1,100})?\\.zip");
 }
 public static final class Candidate{
  public final File path;public final long length,modified;private final Object key;
  Candidate(File p,BasicFileAttributes a){path=p;length=a.size();modified=a.lastModifiedTime().toMillis();key=a.fileKey();}
  public String label(){return path.getName()+" · "+Math.max(1,length/(1024*1024))+" MB";}
  public InputStream open(File download)throws IOException{
   Candidate now=inspect(download,path);
   if(now==null||length!=now.length||modified!=now.modified||!Objects.equals(key,now.key))throw new IOException("SDK đã thay đổi; hãy xác nhận lại tệp.");
   return Files.newInputStream(now.path.toPath(),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);
  }
 }
 private static Candidate inspect(File download,File f)throws IOException{
  if(!officialName(f.getName()))return null;
  File root=download.getCanonicalFile(),canonical=f.getCanonicalFile();
  if(!root.equals(canonical.getParentFile())||!canonical.equals(f.getAbsoluteFile())||Files.isSymbolicLink(f.toPath()))return null;
  BasicFileAttributes a=Files.readAttributes(canonical.toPath(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
  if(!a.isRegularFile()||a.size()<22||a.size()>CubismCoreFile.MAX_ARCHIVE)return null;
  return new Candidate(canonical,a);
 }
 public static List<Candidate> candidates(File download){
  List<Candidate> out=new ArrayList<>();
  try{
   File root=download.getCanonicalFile();
   try(DirectoryStream<Path> entries=Files.newDirectoryStream(root.toPath())){
    int count=0;for(Path path:entries){
     if(++count>MAX_DOWNLOAD_ENTRIES||out.size()>=MAX_CANDIDATES)break;
     try{Candidate c=inspect(root,path.toFile());if(c!=null)out.add(c);}catch(Exception ignored){}
    }
   }
  }catch(Exception ignored){}
  out.sort((a,b)->{int byTime=Long.compare(b.modified,a.modified);return byTime!=0?byTime:a.path.getName().compareToIgnoreCase(b.path.getName());});
  return out;
 }
 /** Filename ranking is only a hint. The chosen file is always confirmed
  * by the user and independently checked against the actual native exports. */
 public static List<Candidate> prefer(List<Candidate> candidates,String required){
  if(required==null||candidates.size()<2)return candidates;
  List<Candidate> known=new ArrayList<>();
  for(Candidate candidate:candidates){
   String name=candidate.path.getName().toLowerCase(Locale.ROOT);
   boolean legacy=name.equals("cubismsdkfornative-5-r.4.1.zip")||name.equals("cubismsdkfornative-5-r.4_1.zip");
   boolean modern=name.equals("cubismsdkfornative-5-r.6.zip");
   if(CubismCoreFile.LEGACY.equals(required)&&legacy||CubismCoreFile.MODERN.equals(required)&&modern)known.add(candidate);
  }
  return known.isEmpty()?candidates:known;
 }
 private static final class Dir{final Path path;final int depth;Dir(Path p,int d){path=p;depth=d;}}
 /** Evidence based on filenames only, never open game scripts or archives.
  * A negative result is unknown (e.g. packed RPA), not absence of Live2D. */
 public static boolean visibleGameEvidence(File root){
  try{
   Path base=new File(root,"game").getCanonicalFile().toPath();
   if(!base.startsWith(root.getCanonicalFile().toPath())||Files.isSymbolicLink(new File(root,"game").toPath())||!Files.isDirectory(base,LinkOption.NOFOLLOW_LINKS))return false;
   Deque<Dir> q=new ArrayDeque<>();q.add(new Dir(base,0));int count=0;
   while(!q.isEmpty()&&count<MAX_GAME_ENTRIES){
    Dir dir=q.removeFirst();
    try(DirectoryStream<Path> entries=Files.newDirectoryStream(dir.path)){
     for(Path p:entries){
      if(++count>MAX_GAME_ENTRIES)return false;
      if(Files.isSymbolicLink(p))continue;
      String name=p.getFileName().toString().toLowerCase(Locale.ROOT);
      if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&(name.endsWith(".moc3")||name.endsWith(".model3.json")))return true;
      if(dir.depth<MAX_GAME_DEPTH&&Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))q.add(new Dir(p,dir.depth+1));
     }
    }catch(Exception ignored){}
   }
  }catch(Exception ignored){}
  return false;
 }
}
