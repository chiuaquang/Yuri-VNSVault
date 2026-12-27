package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.ManualTranslation;
import yuri.vnsvault.shared.TranslationStorage;

/** Update exactly one source key atomically. The caller serializes with provider writes. */
final class ManualDictionary {
    private ManualDictionary() {}
    private static final LinkedHashMap<String,Lookup> lookups=new LinkedHashMap<>();
    private static final class Lookup {
        final long stamp,size;final Map<String,String> values;
        Lookup(File f,Map<String,String> values){stamp=f.lastModified();size=f.length();this.values=values;}
    }
    static synchronized String lookup(File file,String source)throws Exception {
        String path=file.getAbsolutePath();Lookup cached=lookups.get(path);
        if(cached==null||cached.stamp!=file.lastModified()||cached.size!=file.length()){
            cached=new Lookup(file,read(file));lookups.put(path,cached);
            while(lookups.size()>4)lookups.remove(lookups.keySet().iterator().next());
        }
        return cached.values.get(source);
    }
    private static void invalidate(File f){lookups.remove(f.getAbsolutePath());WorkshopCache.invalidateDictionary(f);}

    static synchronized LinkedHashMap<String, String> read(File file) throws Exception {
        // Reading a legacy dictionary should not discard every valid entry
        // because one row is an obsolete object/number. Writers still refuse
        // malformed files rather than destroying that legacy data.
        LinkedHashMap<String,String> result=new LinkedHashMap<>();
        if(file.isFile()){
            JSONObject obj=new JSONObject(TranslationCore.read(file));
            for(Iterator<String> it=obj.keys();it.hasNext();){
                String key=it.next();Object value=obj.opt(key);
                if(value instanceof String&&TranslationCore.valid(key,(String)value))result.put(key,(String)value);
            }
        }
        return result;
    }
    private static LinkedHashMap<String,String> filtered(Map<String,String> raw){
        LinkedHashMap<String,String> result=new LinkedHashMap<>();
        for(Map.Entry<String,String> e:raw.entrySet())if(TranslationCore.valid(e.getKey(),e.getValue()))result.put(e.getKey(),e.getValue());
        return result;
    }
    private static LinkedHashMap<String,String> readRaw(File file) throws Exception {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        if (file.isFile()) {
            JSONObject obj = new JSONObject(TranslationCore.read(file));
            for (Iterator<String> keys = obj.keys(); keys.hasNext();) {
                String key = keys.next();
                Object value = obj.opt(key);
                if (!(value instanceof String))throw new IOException("Từ điển chứa mục không phải văn bản; giữ nguyên tệp cũ.");
                result.put(key, (String)value);
            }
        }
        return result;
    }
    static synchronized LinkedHashMap<String, String> update(File file, String source, String translated) throws Exception {
        requireValid(source, translated);
        LinkedHashMap<String, String> dict = readRaw(file);
        dict.put(source, translated);
        TranslationStorage.write(file, new JSONObject(dict).toString());invalidate(file);
        return filtered(dict);
    }
    /** Preserve reviewed/current entries; new provider results add missing keys only. */
    static synchronized LinkedHashMap<String,String> mergeMissing(File file,Map<String,String> incoming)throws Exception {
        LinkedHashMap<String,String> current=readRaw(file);boolean changed=false;
        for(Map.Entry<String,String> entry:incoming.entrySet())if(TranslationCore.valid(entry.getKey(),entry.getValue())){
            String existing=current.get(entry.getKey());
            if(existing==null||!TranslationCore.valid(entry.getKey(),existing)){current.put(entry.getKey(),entry.getValue());changed=true;}
        }
        if(changed){TranslationStorage.write(file,new JSONObject(current).toString());invalidate(file);}
        return filtered(current);
    }
    static synchronized LinkedHashMap<String,String> replace(File file,Map<String,String> incoming)throws Exception {
        LinkedHashMap<String,String> current=readRaw(file);
        for(Map.Entry<String,String> entry:incoming.entrySet())if(TranslationCore.valid(entry.getKey(),entry.getValue()))current.put(entry.getKey(),entry.getValue());
        TranslationStorage.write(file,new JSONObject(current).toString());invalidate(file);return filtered(current);
    }
    static synchronized LinkedHashMap<String,String> remove(File file,String source)throws Exception {
        LinkedHashMap<String,String> current=readRaw(file);if(current.remove(source)!=null){TranslationStorage.write(file,new JSONObject(current).toString());invalidate(file);}return filtered(current);
    }
    static void requireValid(String source, String translated) throws IOException {
        if (!TranslationCore.useful(source) || !TranslationCore.valid(source, translated) ||
                !ManualTranslation.valid(source, translated))
            throw new IOException("Bản dịch không giữ nguyên mã game, số dòng hoặc văn bản gốc không hợp lệ.");
    }
}
