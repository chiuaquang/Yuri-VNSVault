package yuri.vnsvault.godot47;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.IOException;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;
import yuri.vnsvault.shared.GodotEmbeddedPck;

/** Signed bridge contract for a single original seekable embedded EXE. */
final class DirectLaunchInput {
 final String id,token,fingerprint,name;
 final long wholeSize,offset,length;
 private DirectLaunchInput(String id,String token,String fp,String name,long size,long offset,long length){
  this.id=id;this.token=token;this.fingerprint=fp;this.name=name;wholeSize=size;this.offset=offset;this.length=length;
 }
 static boolean validId(String s){try{return s!=null&&UUID.fromString(s).toString().equals(s);}catch(IllegalArgumentException e){return false;}}
 static boolean validExe(String n){return GodotEmbeddedPck.validName(n);}
 static DirectLaunchInput parse(Intent i)throws IOException{
  String id=i.getStringExtra("game_id"),token=i.getStringExtra("token"),fp=i.getStringExtra("fingerprint"),name=i.getStringExtra("main_pack");
  ArrayList<String> names=i.getStringArrayListExtra("packs");long[] sizes=i.getLongArrayExtra("sizes");
  long off=i.getLongExtra("embedded_offset",-1),len=i.getLongExtra("embedded_length",-1);
  if(!i.getBooleanExtra("embedded_exe",false)||!validId(id)||!validId(token)||fp==null||!fp.matches("[0-9a-f]{64}")||!validExe(name)
    ||names==null||names.size()!=1||!name.equals(names.get(0))||sizes==null||sizes.length!=1
    ||sizes[0]<128||sizes[0]>GodotPck.MAX_TOTAL||off<0||len<116||off>sizes[0]-12||len!=sizes[0]-12-off)
    throw new IOException("DIRECT_SESSION_INVALID");
  return new DirectLaunchInput(id,token,fp,name,sizes[0],off,len);
 }
 Uri sourceUri(){return new Uri.Builder().scheme("content").authority(ImportActivity.AUTHORITY).appendPath(token).appendPath("0").build();}
 Intent playIntent(Context context){
  return new Intent(context,PlayActivity.class).putExtra("game_id",id).putExtra("token",token).putExtra("fingerprint",fingerprint)
   .putExtra("main_pack",name).putStringArrayListExtra("packs",new ArrayList<>(Collections.singletonList(name)))
   .putExtra("sizes",new long[]{wholeSize}).putExtra("embedded_exe",true).putExtra("embedded_offset",offset).putExtra("embedded_length",length);
 }
}
