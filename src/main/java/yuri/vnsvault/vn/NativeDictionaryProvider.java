package yuri.vnsvault.vn;
import android.content.*;import android.database.Cursor;import android.net.Uri;import android.os.ParcelFileDescriptor;import android.os.Bundle;import android.content.pm.PackageManager;import java.io.*;import java.util.*;import org.json.*;import yuri.vnsvault.shared.LiveRowFailure;
/** Dictionary and online live-translation broker, restricted to the signed companion. */
public final class NativeDictionaryProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  List<String> parts=uri.getPathSegments();
  if("r".equals(mode)&&(parts.size()==2||parts.size()==3)&&"font".equals(parts.get(1))){
   try{Game g=authorizedGame(parts.get(0));YuriFonts.Entry font=parts.size()==2?YuriFonts.selected(getContext(),g):YuriFonts.byId(getContext(),parts.get(2));
    if(font!=null)return ParcelFileDescriptor.open(YuriFonts.prepare(getContext(),font),ParcelFileDescriptor.MODE_READ_ONLY);
   }catch(SecurityException e){throw e;}catch(Exception e){throw new FileNotFoundException("Font unavailable");}
   throw new FileNotFoundException("Font unavailable");
  }
  if(!"r".equals(mode)||(parts.size()!=1&&parts.size()!=3))throw new FileNotFoundException();
  try{Game g=authorizedGame(parts.get(0));Context c=getContext();
   String from=parts.size()==1?AssistConfig.source(c,g):parts.get(1),to=parts.size()==1?AssistConfig.target(c,g):parts.get(2);
   PortableTranslation.checkPair(from,to);
   AssistConfig.restoreForLaunch(c,g,from,to);
   File f=TranslationLanguage.dictionary(c.getFilesDir(),g.id,from,to);
   if(f.isFile())return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
  }catch(SecurityException e){throw e;}catch(Exception e){throw new FileNotFoundException("Dictionary unavailable");}throw new FileNotFoundException("Dictionary unavailable");
 }

 /** ContentProvider.call does not rely on URI permissions alone. No credentials or game files are exposed. */
 private Game authorizedGame(String id)throws Exception{
  Context c=getContext();c.enforceCallingPermission(RenpyNative.PERMISSION,"RenPy companion only");String caller=getCallingPackage();
  if(!RenpyNative.PACKAGE.equals(caller)||c.getPackageManager().checkSignatures(c.getPackageName(),caller)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("Companion signature required");
  UUID.fromString(id);JSONArray a=new JSONArray(c.getSharedPreferences("library",0).getString("games","[]"));
  for(int n=0;n<a.length();n++){Game g=new Game(a.getJSONObject(n));if(id.equals(g.id)&&g.engine.equals("Ren'Py"))return g;}
  throw new FileNotFoundException("Không tìm thấy game Ren’Py");
 }
 @Override public Bundle call(String method,String arg,Bundle extras){
  if(!"settings".equals(method)&&!"translate".equals(method)&&!"exportRpy".equals(method)&&!"manualEdit".equals(method)&&!"dictionaryState".equals(method)&&!"modelReady".equals(method)&&!"capture".equals(method)&&!"fontOptions".equals(method)&&!"fontSelect".equals(method)&&!"fontScale".equals(method))return super.call(method,arg,extras);
  Bundle out=new Bundle();try{
   Game g=authorizedGame(arg);
   if("fontOptions".equals(method)){
    Context c=getContext();ArrayList<String> ids=new ArrayList<>(),labels=new ArrayList<>();
    ids.add("");labels.add("Font gốc của game");YuriFonts.Entry selected=YuriFonts.selected(c,g);
    // Binder response stays bounded even with a very large local library.
    for(YuriFonts.Entry e:YuriFonts.entries(c)){if(ids.size()>=201)break;ids.add(e.id);labels.add(e.label());}
    if(selected!=null&&!ids.contains(selected.id)){ids.add(selected.id);labels.add(selected.label());}
    out.putStringArrayList("fontIds",ids);out.putStringArrayList("fontLabels",labels);out.putBoolean("ok",true);return out;
   }
   if("fontSelect".equals(method)){
    if(extras==null||!extras.containsKey("fontId"))throw new IOException("Thiếu font");
    Context c=getContext();String id=extras.getString("fontId",null);
    if(id==null)throw new IOException("Font không hợp lệ");
    YuriFonts.Entry selected=id.isEmpty()?null:YuriFonts.byId(c,id);
    if(!id.isEmpty()&&selected==null)throw new IOException("Font không còn trong thư viện");
    if(selected!=null)YuriFonts.prepare(c,selected);
    SharedPreferences.Editor edit=c.getSharedPreferences("translation",0).edit();
    if(selected==null)edit.remove(g.id+YuriFonts.KEY).remove(g.id+"-family");else edit.putString(g.id+YuriFonts.KEY,selected.id);
    if(!edit.commit())throw new IOException("Không lưu được font");
    out.putBoolean("ok",true);return out;
   }
   if("fontScale".equals(method)){
    int value=extras==null?0:extras.getInt("fontScale",0);
    if(value<50||value>150)throw new IOException("Cỡ chữ phải từ 50 đến 150%");
    if(!getContext().getSharedPreferences("translation",0).edit().putInt(g.id+"-renpy-font-scale",value).commit())throw new IOException("Không lưu được cỡ chữ");
    out.putBoolean("ok",true);return out;
   }
   if(extras==null)throw new IOException("Thiếu cấu hình");
   String s=extras.getString("source","en"),t=extras.getString("target","vi"),choice=extras.getString("choice","mlkit");
   if(!s.equals(TranslationLanguage.normalize(s,true))||!t.equals(TranslationLanguage.normalize(t,false))||s.equals(t)||!yuri.vnsvault.shared.LiveChoices.valid(choice))throw new IOException("Cặp ngôn ngữ hoặc dịch vụ không hợp lệ");
   Context c=getContext();
   if("capture".equals(method)){
    ArrayList<String> lines=extras.getStringArrayList("lines");if(lines==null)throw new IOException("Thiếu văn bản");RenpyRuntimeCapture.merge(c.getFilesDir(),g.id,s,lines);out.putBoolean("ok",true);return out;
   }
   if("modelReady".equals(method)){
    if(!yuri.vnsvault.shared.LiveChoices.localModel(choice))throw new IOException("Chỉ kiểm tra model GGUF tại máy.");
    OfflineModels.Spec spec=OfflineModels.get(choice);OfflineModels.checkPair(spec,s,t);
    if(android.os.Build.VERSION.SDK_INT<28)throw new IOException("Model GGUF cần Android 9 trở lên.");
    OfflineModels.verify(spec,()->false,null);out.putBoolean("ok",true);return out;
   }
   if("dictionaryState".equals(method)){
    SharedPreferences state=c.getSharedPreferences("translation",0);out.putBoolean("ok",true);out.putBoolean("pairMatches",s.equals(AssistConfig.source(c,g))&&t.equals(AssistConfig.target(c,g)));File dictionary=TranslationLanguage.dictionary(c.getFilesDir(),g.id,s,t);out.putBoolean("dictionaryOnly",state.getBoolean(g.id+"-dictionary-only",!state.contains(g.id)&&dictionary.isFile()&&dictionary.length()>2));out.putBoolean("enabled",AssistConfig.translationEnabled(c,g,s,t));out.putString("revision",dictionary.lastModified()+":"+dictionary.length());out.putBoolean("auto",AutoTranslationService.runningFor(g,s,t));return out;
   }
   if("manualEdit".equals(method)){
    String original=extras.getString("text",""),translated=extras.getString("translation","");
    synchronized(RenpyNative.class){synchronized(ManualDictionary.class){
     File dictFile=TranslationLanguage.dictionary(c.getFilesDir(),g.id,s,t);
     if(s.equals(AssistConfig.source(c,g))&&t.equals(AssistConfig.target(c,g)))AssistConfig.restoreVisible(c,g);
     ManualDictionary.requireValid(original,translated);
     LinkedHashMap<String,String> dict=ManualDictionary.read(dictFile);
     try{File visible=yuri.vnsvault.shared.TranslationStorage.renpy(g.root(),s,t);Map<String,String> runtime=new LinkedHashMap<>();RenpyLocalization.mergeJson(visible,runtime);runtime.forEach(dict::putIfAbsent);}catch(Exception ignored){}
     try{File visible=yuri.vnsvault.shared.TranslationStorage.downloadExisting(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),g.title,g.id,s,t);Map<String,String> runtime=new LinkedHashMap<>();RenpyLocalization.mergeJson(visible,runtime);runtime.forEach(dict::putIfAbsent);}catch(Exception ignored){}
     dict.put(original,translated);ManualDictionary.replace(dictFile,dict);
     // Companion has its cache and public mirror; writing here makes this reviewed key authoritative in the workshop.
     if(s.equals(AssistConfig.source(c,g))&&t.equals(AssistConfig.target(c,g)))try{AssistConfig.mirrorDictionary(c,g);}catch(Exception ignored){}
     // Native flush exports merged visible and reviewed dictionaries; it requests RPY after persistence.
    }}
    out.putBoolean("ok",true);return out;
   }
   if("exportRpy".equals(method)){if(!"vi".equals(t)||!s.equals(AssistConfig.source(c,g)))throw new IOException("Xuất RPY cần cặp dịch đang chọn với tiếng Việt đích");out.putString("status",RenpyLocalization.exportSaved(c,g));out.putBoolean("ok",true);return out;}
   if("settings".equals(method)){
    android.content.SharedPreferences.Editor edit=c.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang",s).putString(g.id+"-target-lang",t).putString(g.id+"-renpy-live-choice",choice).putBoolean(g.id,extras.getBoolean("enabled",false));if(extras.containsKey("dictionaryOnly"))edit.putBoolean(g.id+"-dictionary-only",extras.getBoolean("dictionaryOnly"));edit.commit();
    out.putBoolean("ok",true);return out;
   }
   if(!yuri.vnsvault.shared.LiveChoices.online(choice)&&!yuri.vnsvault.shared.LiveChoices.localModel(choice))throw new IOException("Dịch vụ trực tuyến không hợp lệ");
   String original=extras.getString("text","");if(original.isEmpty()||original.length()>8192)throw new IOException("Văn bản quá dài hoặc rỗng");
   if(!TranslationCore.useful(original))throw LiveRowFailure.skip();
   File dictionary=TranslationLanguage.dictionary(c.getFilesDir(),g.id,s,t);
   AssistConfig.restoreForLaunch(c,g,s,t);
   String existing=ManualDictionary.lookup(dictionary,original);if(existing==null)existing=TranslationReservation.value(dictionary,original);
   if(existing!=null&&TranslationCore.valid(original,existing)){out.putBoolean("ok",true);out.putString("text",existing);return out;}
   Object claim=new Object();List<String> keys=Collections.singletonList(original);
   if(!TranslationReservation.claim(dictionary,keys,claim,0)){out.putBoolean("pending",true);out.putString("error","Câu đang được tự động dịch");return out;}
   try{
   existing=ManualDictionary.lookup(dictionary,original);if(existing==null)existing=TranslationReservation.value(dictionary,original);
   if(existing!=null&&TranslationCore.valid(original,existing)){out.putBoolean("ok",true);out.putString("text",existing);return out;}
   SharedPreferences prefs=c.getSharedPreferences("translate_settings",0);
   String provider=yuri.vnsvault.shared.LiveChoices.provider(choice),model=yuri.vnsvault.shared.LiveChoices.model(choice);
   // Same bounded, no-redirect HTTP route and Index request protocol as RPG Maker live translation.
   try(LiveTranslationSession x=new LiveTranslationSession(null,s,t,provider,model,TranslationPrompt.combine(c,prefs.getString(g.id+"-prompt","Xưng hô tự nhiên, giữ mã game.")),prefs.getString(g.id+"-glossary",""))){
    x.configureOffline(c);if(yuri.vnsvault.shared.LiveChoices.configuredService(provider))x.configurePaid(ModelSettings.get(c,provider));String translated=LiveTranslationSession.nativeRow(original,()->provider.equals("index")?x.translateIndex(Collections.singletonList(original)).get(0):yuri.vnsvault.shared.LiveChoices.ai(provider)?x.translateAi(Collections.singletonList(original)).get(0):yuri.vnsvault.shared.LiveChoices.localModel(provider)?OfflineTranslator.gameText(c,provider,s,t,original,()->!x.enabled,true):x.translateGameText(original));
    Map<String,String> saved=ManualDictionary.mergeMissing(dictionary,Collections.singletonMap(original,translated));
    out.putBoolean("ok",true);out.putString("text",saved.getOrDefault(original,translated));
   }}finally{TranslationReservation.release(dictionary,keys,claim);}
  }catch(SecurityException e){throw e;}catch(LiveRowFailure e){out.putString("rowFailure",e.kind);out.putString("error",e.getMessage());}catch(Exception e){out.putString("error",("exportRpy".equals(method)||"manualEdit".equals(method)||"fontOptions".equals(method)||"fontSelect".equals(method)||"fontScale".equals(method))&&e instanceof IOException?e.getMessage():ProviderFailure.reason(e));Throwable cause=ProviderFailure.unwrap(e);if(cause instanceof ProviderFailure&&((ProviderFailure)cause).busy)out.putBoolean("pending",true);out.putBoolean("stop",cause instanceof ProviderFailure&&((ProviderFailure)cause).stop);}
  return out;
 }
 @Override public String getType(Uri u){return "application/json";}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
