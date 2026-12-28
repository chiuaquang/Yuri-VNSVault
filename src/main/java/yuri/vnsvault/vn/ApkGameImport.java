package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Import a supported game from the APK's assets, never install APK or run its Dalvik/native code. */
final class ApkGameImport {
    private static final String UNSUPPORTED =
            "APK không chứa dữ liệu game RPG Maker MV/MZ hoặc Ren’Py có thể trích xuất. " +
            "APK chia nhỏ, dữ liệu OBB/tải ngoài, game mã hóa hoặc phụ thuộc mã Android riêng không được hỗ trợ.";

    static void extract(File apk, File dest) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            Map<String, ZipEntry> assets = new LinkedHashMap<>();
            HashSet<String> seenEntries = new HashSet<>();
            boolean manifest = false;
            int count = 0;
            Enumeration<? extends ZipEntry> all = zip.entries();
            while (all.hasMoreElements()) {
                ImportProgress.check();
                ZipEntry entry = all.nextElement();
                if (++count > ArchivePath.MAX_ENTRIES)
                    throw new IOException("APK có quá nhiều tệp");
                String name = ArchivePath.checked(entry.getName(), false);
                if (!seenEntries.add(name)) throw new IOException("APK có đường dẫn trùng");
                if (name.equals("AndroidManifest.xml") && !entry.isDirectory()) manifest = true;
                if (!entry.isDirectory() && name.startsWith("assets/")) assets.put(name, entry);
            }
            if (!manifest) throw new IOException("Tệp không phải APK hợp lệ");

            Map<String, String> outputs = choose(assets.keySet());
            if (outputs.isEmpty()) throw new IOException(UNSUPPORTED);
            long expected=0;
            for(String key:outputs.keySet()){ImportProgress.check();long size=assets.get(key).getSize();if(size<0||size>ArchivePath.MAX_BYTES-expected)throw new IOException("Dữ liệu game trong APK quá lớn");expected+=size;}
            ImportProgress.expect(expected);
            long total = 0;
            byte[] bytes = new byte[FastZipGameImport.BUFFER];
            for (Map.Entry<String, String> output : outputs.entrySet()) {
                ImportProgress.check();
                ZipEntry entry = assets.get(output.getKey());
                long size = entry.getSize();
                if (size < 0 || size > ArchivePath.MAX_BYTES - total)
                    throw new IOException("Dữ liệu game trong APK quá lớn");
                File target = ArchivePath.newOutput(dest, output.getValue());
                ImportProgress.file(output.getValue());
                CRC32 crc = new CRC32();
                long written = 0;
                try (InputStream in = zip.getInputStream(entry); OutputStream out = new FileOutputStream(target)) {
                    int n;
                    while ((n = in.read(bytes)) != -1) {
                        ImportProgress.check();
                        written += n;
                        if (written > size || n > ArchivePath.MAX_BYTES - total)
                            throw new IOException("Dữ liệu APK vượt kích thước đã khai báo");
                        total += n;
                        crc.update(bytes, 0, n);
                        out.write(bytes, 0, n);
                        ImportProgress.bytes(n);
                    }
                }
                if (written != size || (entry.getCrc() != -1 && entry.getCrc() != crc.getValue()))
                    throw new IOException("Dữ liệu APK bị lỗi CRC hoặc thiếu");
            }
            ImportProgress.finish();
        }
    }

    private static Map<String, String> choose(Set<String> assets) throws IOException {
        // Ordinary Cordova/Capacitor/RPG Android wrappers expose a complete web root.
        TreeSet<String> webRoots = new TreeSet<>();
        for (String name : assets) {
            if (!name.endsWith("/index.html")) continue;
            String prefix = name.substring(0, name.length() - "index.html".length());
            boolean core = assets.contains(prefix + "js/rpg_core.js") ||
                    assets.contains(prefix + "js/rpg_managers.js") ||
                    assets.contains(prefix + "js/rmmz_core.js") ||
                    assets.contains(prefix + "js/rmmz_managers.js");
            if (core && assets.contains(prefix + "data/System.json")) webRoots.add(prefix);
        }
        List<String> renRoots = new ArrayList<>();
        for (String prefix : new String[]{"assets/x-game/", "assets/game/"}) {
            boolean scripts = false;
            for (String name : assets) {
                if (!name.startsWith(prefix)) continue;
                String rel = renameRenpy(name.substring(prefix.length()), prefix.equals("assets/x-game/"));
                String lower = rel.toLowerCase(Locale.ROOT);
                if (!lower.startsWith("tl/") && (lower.endsWith(".rpy") || lower.endsWith(".rpyc") || lower.endsWith(".rpa"))) {
                    scripts = true;
                    break;
                }
            }
            if (scripts) renRoots.add(prefix);
        }
        if (webRoots.size() + renRoots.size() > 1)
            throw new IOException("APK chứa nhiều cấu trúc game; hãy chọn bản game đã giải nén riêng.");
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        if (!webRoots.isEmpty()) {
            String prefix = webRoots.first();
            for (String name : assets)
                if (name.startsWith(prefix)) result.put(name, name.substring(prefix.length()));
        } else if (!renRoots.isEmpty()) {
            String prefix = renRoots.get(0);
            boolean encoded = prefix.equals("assets/x-game/");
            for (String name : assets)
                if (name.startsWith(prefix))
                    result.put(name, "game/" + renameRenpy(name.substring(prefix.length()), encoded));
        }
        // Ren'Py x-escaping can collapse two different entry names after decoding.
        HashSet<String> paths = new HashSet<>();
        for (String target : result.values())
            if (!paths.add(ArchivePath.checked(target, false)))
                throw new IOException("APK có đường dẫn game trùng sau khi giải mã tên tệp");
        return result;
    }

    private static String renameRenpy(String path, boolean encoded) throws IOException {
        if (!encoded) return ArchivePath.checked(path, false);
        StringBuilder out = new StringBuilder();
        for (String part : path.split("/", -1)) {
            if (!part.startsWith("x-")) throw new IOException("APK Ren’Py dùng cấu trúc tệp không đồng nhất");
            if (out.length() > 0) out.append('/');
            out.append(part.substring(2));
        }
        return ArchivePath.checked(out.toString(), false);
    }
}
