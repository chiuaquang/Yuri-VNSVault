package yuri.vnsvault.vn;

import java.io.File;
import java.io.IOException;

/** Validate archive names independently from the decoder. Never create links or write outside staging. */
final class ArchivePath {
    static final int MAX_ENTRIES = 250000;
    static final long MAX_BYTES = 64L * 1024 * 1024 * 1024;

    static void requireSpace(long available,long needed,String action)throws IOException{
        // Some Android providers report zero when available space is unknown.
        // Never reject based on that sentinel, but fail early on known scarcity.
        if(available>0&&needed>available)throw new IOException("Không đủ dung lượng "+action+": cần "+needed+" byte, còn "+available+" byte.");
    }

    static String checked(String raw, boolean windows) throws IOException {
        if (raw == null) throw new IOException("Tên tệp nén không hợp lệ");
        String name = windows ? raw.replace('\\', '/') : raw;
        while (name.startsWith("./")) name = name.substring(2);
        while (name.endsWith("/")) name = name.substring(0, name.length() - 1);
        if (name.isEmpty() || name.length() > 4096 || name.startsWith("/") ||
                name.indexOf('\\') >= 0 || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0)
            throw new IOException("Đường dẫn tệp nén không an toàn");
        for (String part : name.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..") || part.equals(".yuri-import-incomplete"))
                throw new IOException("Đường dẫn tệp nén không an toàn");
        }
        return name;
    }

    static File destination(File root, String name) throws IOException {
        File base = root.getCanonicalFile();
        File dest = new File(base, checked(name, false)).getCanonicalFile();
        if (!dest.getPath().startsWith(base.getPath() + File.separator))
            throw new IOException("Tệp nén vượt khỏi thư mục đích");
        return dest;
    }

    static void ensureDirectory(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs())
            throw new IOException("Không tạo được thư mục giải nén: " + dir.getName());
    }

    static File newOutput(File root, String name) throws IOException {
        File dest = destination(root, name);
        ensureDirectory(dest.getParentFile());
        if (!dest.createNewFile()) throw new IOException("Tệp nén có đường dẫn trùng: " + name);
        return dest;
    }
}
