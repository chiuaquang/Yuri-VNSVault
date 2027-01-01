package yuri.vnsvault.godot;
import java.io.*;

/** Copy only bounded, structured native diagnostics; never log an arbitrary path or message. */
final class NativePackLog {
 static final String NAME="godot-pack-events.log";
 static File file(File files)throws IOException{
  File root=files.getCanonicalFile();File f=new File(root,NAME);
  if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("UNSAFE_NATIVE_LOG");
  return f;
 }
 static String read(File files){
  try{return yuri.vnsvault.shared.GodotSessionStore.nativeText(file(files));}
  catch(IOException ignored){return "\nPACK_LOG_UNAVAILABLE";}
 }
 private NativePackLog(){}
}
