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
    /** Keep at most two recently merged dictionaries. Atomic file identity
     * (not just millisecond timestamps) invalidates edits/replacements.
     * Reusing validated rows avoids rescanning 16k+ keys after every new line. */
    private static final LinkedHashMap<String,RawState> rawStates=new LinkedHashMap<>(4,.75f,true);
    private static final class RawState{
        final String revision;final Map<String,String> raw,approved;
        RawState(String revision,Map<String,String> raw,Map<String,String> approved){this.revision=revision;this.raw=raw;this.approved=approved;}
    }
    private static String revision(File file){
        try{java.nio.file.attribute.BasicFileAttributes a=java.nio.file.Files.readAttributes(file.toPath(),java.nio.file.attribute.BasicFileAttributes.class);return a.lastModifiedTime()+":"+a.size()+":"+a.fileKey();}catch(Exception ignored){return file.lastModified()+":"+file.length();}
    }
    private static RawState cachedRaw(File file){String path=file.getAbsolutePath();RawState s=rawStates.get(path);if(s!=null&&!s.revision.equals(revision(file))){rawStates.remove(path);return null;}return s;}
    private static void rememberRaw(File file,RawState state){if(state.raw.size()>100000)return;rawStates.put(file.getAbsolutePath(),state);while(rawStates.size()>2)rawStates.remove(rawStates.keySet().iterator().next());}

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
    private static void invalidate(File f){lookups.remove(f.getAbsolutePath());rawStates.remove(f.getAbsolutePath());WorkshopCache.invalidateDictionary(f);}

    static synchronized LinkedHashMap<String, String> read(File file) throws Exception {
        // Reading a legacy dictionary should not discard every valid entry
        // because one row is an obsolete object/number. Writers still refuse
        // malformed files rather than destroying that legacy data.
        RawState cached=cachedRaw(file);if(cached!=null)return new LinkedHashMap<>(cached.approved);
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
        RawState state=cachedRaw(file);
        LinkedHashMap<String,String> raw,approved;
        if(state==null){raw=readRaw(file);approved=filtered(raw);}else{raw=new LinkedHashMap<>(state.raw);approved=new LinkedHashMap<>(state.approved);}
        boolean changed=false;
        for(Map.Entry<String,String> entry:incoming.entrySet()){
            String key=entry.getKey(),value=entry.getValue();
            // Existing reviewed/valid rows always win. Do not revalidate
            // every already-cached source during workshop checkpoint merges.
            if(approved.containsKey(key)||!TranslationCore.valid(key,value))continue;
            raw.put(key,value);approved.put(key,value);changed=true;
        }
        if(changed){TranslationStorage.write(file,new JSONObject(raw).toString());invalidate(file);}
        rememberRaw(file,new RawState(revision(file),raw,approved));
        return new LinkedHashMap<>(approved);
    }
    static synchronized LinkedHashMap<String,String> replace(File file,Map<String,String> incoming)throws Exception {
        LinkedHashMap<String,String> current=readRaw(file);
        for(Map.Entry<String,String> entry:incoming.entrySet())if(TranslationCore.valid(entry.getKey(),entry.getValue()))current.put(entry.getKey(),entry.getValue());
        TranslationStorage.write(file,new JSONObject(current).toString());invalidate(file);return filtered(current);
    }
    /** Compare-and-update only explicitly reviewed existing entries. Never add or rename source keys. */
    static synchronized int rewriteMatching(File file,Map<String,String> before,Map<String,String> after)throws Exception {
        LinkedHashMap<String,String> current=readRaw(file);int count=0;
        for(Map.Entry<String,String> entry:after.entrySet()){
            String key=entry.getKey(),value=entry.getValue(),old=before.get(key);
            if(old==null||!old.equals(current.get(key))||old.equals(value)||!TranslationCore.valid(old,value))continue;
            try{requireValid(key,value);}catch(IOException unsafe){continue;}
            current.put(key,value);count++;
        }
        if(count>0){TranslationStorage.write(file,new JSONObject(current).toString());invalidate(file);}
        return count;
    }
    static synchronized int removeUntranslatedIdentity(File file,Set<String> approved,String source,String target)throws Exception {
        LinkedHashMap<String,String> current=readRaw(file);int removed=0;
        for(String key:approved)if(key.equals(current.get(key))&&UntranslatedText.suspect(source,target,key,key)){current.remove(key);removed++;}
        if(removed>0){TranslationStorage.write(file,new JSONObject(current).toString());invalidate(file);}
        return removed;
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
