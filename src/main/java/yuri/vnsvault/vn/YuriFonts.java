package yuri.vnsvault.vn;
import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.FontFile;

/** One private, deduplicated font library, with a separate selection for every game. */
final class YuriFonts {
 static final String KEY="-font-id",SANS="noto-sans",SERIF="noto-serif";
 static final int RGSS_MAX_MOUNTS=8;
 static final long RGSS_MAX_IMPORTED_BYTES=32L*1024*1024;
 static final class Entry {
  final String id,family,asset,extension;final boolean vietnamese;
  Entry(String id,String family,String asset,String ext,boolean vi){this.id=id;this.family=family;this.asset=asset;extension=ext;vietnamese=vi;}
  String label(){return family+(asset!=null?" · Có sẵn":" · Đã nhập")+(vietnamese?" · Tiếng Việt":" · Thiếu ký tự Việt");}
  String fileName(){return "Yuri-"+id+"."+extension;}
 }
 static final Entry[] BUILTIN={new Entry(SANS,"Noto Sans","NotoSans-Regular.ttf","ttf",true),new Entry(SERIF,"Noto Serif","NotoSerif-Regular.ttf","ttf",true)};
 static final String SAMPLE="Tiếng Việt – Truyện, chữ ă â ê ô ơ ư đ. Ắ Ắ Ữ Ỷ";
 static boolean supported(Game g){return g.engine.startsWith("RPG Maker M")||Game.rgss(g.engine)||g.engine.equals("Ren'Py")||g.engine.equals("NScripter")||g.engine.equals("TyranoScript")||g.engine.equals("RPG Maker 2000/2003");}
 static File base(Context c){return new File(c.getFilesDir(),"yuri-fonts");}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("yuri-font-library",0);}
 static List<Entry> entries(Context c){
  List<Entry> out=new ArrayList<>(Arrays.asList(BUILTIN));Map<String,?> all=prefs(c).getAll();
  for(String id:all.keySet())if(id.matches("[a-f0-9]{64}")&&all.get(id) instanceof String){
   String[] data=((String)all.get(id)).split("\\n",-1);if(data.length!=3||!data[1].matches("ttf|otf"))continue;
   Entry e=new Entry(id,data[0],null,data[1],"true".equals(data[2]));
   if(file(c,e).isFile())out.add(e);
  }
  out.subList(2,out.size()).sort(Comparator.comparing(e->e.family.toLowerCase(Locale.ROOT)));
  return out;
 }
 /** Mount the chosen face first, both built-ins, then a bounded set of
  * already registered faces. Native mkxp enumerates these before game Ruby,
  * so a new imported font still requires reopening. Never mount an entire
  * unbounded font library or an arbitrary path. */
 static List<Entry> rgssLaunchEntries(Context c,Game g){
  LinkedHashMap<String,Entry> fonts=new LinkedHashMap<>();
  Set<String> families=new HashSet<>();long imported=0;
  Entry selected=selected(c,g);if(selected!=null){fonts.put(selected.id,selected);families.add(selected.family.toLowerCase(Locale.ROOT));if(selected.asset==null)imported=file(c,selected).length();}
  for(Entry e:BUILTIN){fonts.putIfAbsent(e.id,e);families.add(e.family.toLowerCase(Locale.ROOT));}
  for(Entry e:entries(c)){
   if(fonts.size()>=RGSS_MAX_MOUNTS)break;
   if(e.asset!=null||fonts.containsKey(e.id)||families.contains(e.family.toLowerCase(Locale.ROOT)))continue;
   long bytes=file(c,e).length();
   if(bytes<=0||bytes>FontFile.MAX_BYTES||bytes>RGSS_MAX_IMPORTED_BYTES-imported)continue;
   fonts.put(e.id,e);families.add(e.family.toLowerCase(Locale.ROOT));imported+=bytes;
  }
  return new ArrayList<>(fonts.values());
 }
 static Entry byId(Context c,String id){if(id==null||id.isEmpty())return null;for(Entry e:entries(c))if(e.id.equals(id))return e;return null;}
 static Entry selected(Context c,Game g){if(!supported(g))return null;String id=c.getSharedPreferences("translation",0).getString(g.id+KEY,"");for(Entry e:entries(c))if(e.id.equals(id))return e;return null;}
 static String label(Context c,Game g){Entry e=selected(c,g);return e==null?"Font gốc của game":e.family;}
 static File mount(Context c,Entry e){return new File(base(c),e.id);}
 static File file(Context c,Entry e){return new File(new File(mount(c,e),"Fonts"),e.fileName());}
 static synchronized File prepare(Context c,Entry e)throws Exception{
  File f=file(c,e);if(f.isFile())return f;if(e.asset==null)throw new IOException("Font đã bị xóa");
  f.getParentFile().mkdirs();File temp=File.createTempFile("font-",".tmp",f.getParentFile());
  try(InputStream in=c.getAssets().open("yuri-fonts/"+e.asset)){FontFile.copy(in,temp);FontFile.inspect(temp);if(!temp.renameTo(f))throw new IOException("Không lưu được font");}finally{temp.delete();}
  return f;
 }
 static synchronized Entry importFont(Context c,Uri uri)throws Exception{
  File temp=File.createTempFile("font-",".tmp",c.getCacheDir());
  try(InputStream in=c.getContentResolver().openInputStream(uri)){
   FontFile.copy(in,temp);FontFile info=FontFile.inspect(temp);String id=FontFile.hash(temp);
   for(Entry e:entries(c))if(e.id.equals(id))return e;
   // Ask Android's actual font loader before registering this local file.
   Typeface.createFromFile(temp);
   Entry e=new Entry(id,info.family,null,info.extension,info.vietnamese);File dest=file(c,e);dest.getParentFile().mkdirs();
   if(!temp.renameTo(dest))try(InputStream source=new FileInputStream(temp)){FontFile.copy(source,dest);}
   prefs(c).edit().putString(id,info.family+"\n"+info.extension+"\n"+info.vietnamese).apply();
   return e;
  }finally{temp.delete();}
 }
 static void choose(Activity a,Game g,Runnable updated){
  List<Entry> entries=entries(a);String[] names=new String[entries.size()+1];names[0]="Font gốc của game";int current=0;
  Entry selected=selected(a,g);for(int i=0;i<entries.size();i++){Entry e=entries.get(i);names[i+1]=e.label();if(selected!=null&&selected.id.equals(e.id))current=i+1;}
  new AlertDialog.Builder(a).setTitle("Chọn font cho "+g.title).setSingleChoiceItems(names,current,(d,w)->{
   d.dismiss();SharedPreferences.Editor edit=a.getSharedPreferences("translation",0).edit();
   if(w==0)edit.remove(g.id+KEY).remove(g.id+"-family");else edit.putString(g.id+KEY,entries.get(w-1).id);
   edit.apply();Toast.makeText(a,"Font áp dụng khi khởi chạy lại game",Toast.LENGTH_SHORT).show();if(updated!=null)updated.run();
  }).setNegativeButton("Hủy",null).show();
 }
 static Typeface preview(Context c,Entry e){try{return e.asset!=null?Typeface.createFromAsset(c.getAssets(),"yuri-fonts/"+e.asset):Typeface.createFromFile(file(c,e));}catch(Exception ignored){return Typeface.DEFAULT;}}
 static synchronized void remove(Context c,Entry e){if(e.asset!=null)return;file(c,e).delete();prefs(c).edit().remove(e.id).apply();}
}
