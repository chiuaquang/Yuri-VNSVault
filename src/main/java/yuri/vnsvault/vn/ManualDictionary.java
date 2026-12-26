package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.ManualTranslation;
import yuri.vnsvault.shared.TranslationStorage;

/** Update exactly one source key atomically. The caller serializes with provider writes. */
final class ManualDictionary {
    private ManualDictionary() {}
    static LinkedHashMap<String, String> read(File file) throws Exception {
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
    static LinkedHashMap<String, String> update(File file, String source, String translated) throws Exception {
        requireValid(source, translated);
        LinkedHashMap<String, String> dict = read(file);
        dict.put(source, translated);
        TranslationStorage.write(file, new JSONObject(dict).toString());
        return dict;
    }
    static void requireValid(String source, String translated) throws IOException {
        if (!TranslationCore.useful(source) || !TranslationCore.valid(source, translated) ||
                !ManualTranslation.valid(source, translated))
            throw new IOException("Bản dịch không giữ nguyên mã game, số dòng hoặc văn bản gốc không hợp lệ.");
    }
}
