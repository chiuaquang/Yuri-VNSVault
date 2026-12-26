package yuri.vnsvault.shared;

import java.util.*;
import java.util.regex.*;

/** Exact source keys, bounded history and validation for user-reviewed dialogue. */
public final class ManualTranslation {
    private static final Pattern CODE = Pattern.compile(
            "\\\\(?:[A-Za-z]+(?:\\[[^\\]\\r\\n]*\\])?|[^\\r\\n])|\\{[^{}\\r\\n]*\\}|\\[[^\\[\\]\\r\\n]*\\]|%(?:\\([^)]+\\))?(?:\\d+\\$)?[#0 +\\-]*[0-9]*(?:\\.[0-9]+)?[sdifoxXegc%]|%\\d+|\\$[A-Za-z_][A-Za-z_0-9]*|\\r\\n|\\r|\\n");
    private ManualTranslation() {}
    public static boolean valid(String original, String translated) {
        return original != null && !original.trim().isEmpty() && original.length() <= 8192 &&
                translated != null && !translated.trim().isEmpty() && translated.length() <= 16384 &&
                tokens(original).equals(tokens(translated));
    }
    private static List<String> tokens(String s) {
        ArrayList<String> list = new ArrayList<>();
        Matcher m = CODE.matcher(s);
        while (m.find()) list.add(m.group());
        return list;
    }
    public static final class Recent {
        private final LinkedHashSet<String> order = new LinkedHashSet<>();
        private final int limit;
        public Recent(int limit) { this.limit = limit; }
        public synchronized void add(String source) {
            if (source == null || source.trim().isEmpty() || source.length() > 8192) return;
            order.remove(source);
            order.add(source);
            while (order.size() > limit) order.remove(order.iterator().next());
        }
        public synchronized void clear() { order.clear(); }
        public synchronized List<String> newest() {
            ArrayList<String> result = new ArrayList<>(order);
            Collections.reverse(result);
            return result;
        }
    }
}
