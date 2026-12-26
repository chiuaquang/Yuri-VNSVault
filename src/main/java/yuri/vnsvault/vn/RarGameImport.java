package yuri.vnsvault.vn;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import me.zhanghai.android.libarchive.Archive;
import me.zhanghai.android.libarchive.ArchiveEntry;
import me.zhanghai.android.libarchive.ArchiveException;

/** RAR/RAR5 decoder via libarchive. Only ordinary files and directories are written. */
final class RarGameImport {
    static void extract(File rar, File dest) throws IOException {
        long archive;
        try {
            archive = Archive.readNew();
        } catch (LinkageError e) {
            throw new IOException("Thiết bị không tải được bộ giải nén RAR", e);
        }
        try {
            Archive.readSupportFilterNone(archive);
            Archive.readSupportFormatRar(archive);
            Archive.readSupportFormatRar5(archive);
            Archive.readOpenFileName(archive, rar.getAbsolutePath().getBytes(StandardCharsets.UTF_8), 131072);
            int count = 0;
            long total = 0;
            ByteBuffer buffer = ByteBuffer.allocateDirect(131072);
            byte[] bytes = new byte[131072];
            HashSet<String> paths = new HashSet<>();
            for (long entry; (entry = Archive.readNextHeader(archive)) != 0; ) {
                ImportProgress.check();
                if (++count > ArchivePath.MAX_ENTRIES) throw new IOException("RAR có quá nhiều tệp");
                if (ArchiveEntry.isEncrypted(entry)) throw new IOException("RAR có mật khẩu; hãy giải nén trước khi nhập.");
                String name = ArchiveEntry.pathnameUtf8(entry);
                if (name == null) {
                    byte[] raw = ArchiveEntry.pathname(entry);
                    if (raw == null) throw new IOException("Tên tệp RAR không hợp lệ");
                    name = new String(raw, StandardCharsets.UTF_8);
                }
                name = ArchivePath.checked(name, true);
                if (!paths.add(name)) throw new IOException("RAR có đường dẫn trùng");
                int type = ArchiveEntry.filetype(entry);
                if (ArchiveEntry.hardlink(entry) != null || ArchiveEntry.symlink(entry) != null)
                    throw new IOException("RAR chứa liên kết tệp không được hỗ trợ");
                if (type == ArchiveEntry.AE_IFDIR) {
                    ArchivePath.ensureDirectory(ArchivePath.destination(dest, name));
                    continue;
                }
                if (type != ArchiveEntry.AE_IFREG)
                    throw new IOException("RAR chứa loại tệp không được hỗ trợ");
                long size = ArchiveEntry.size(entry);
                if (size < 0 || size > ArchivePath.MAX_BYTES - total)
                    throw new IOException("Dữ liệu RAR quá lớn");
                File file = ArchivePath.newOutput(dest, name);
                ImportProgress.file(name);
                long written = 0;
                try (OutputStream out = new FileOutputStream(file)) {
                    while (true) {
                        ImportProgress.check();
                        buffer.clear();
                        Archive.readData(archive, buffer);
                        int n = buffer.position();
                        if (n == 0) break;
                        written += n;
                        if (written > size || n > ArchivePath.MAX_BYTES - total)
                            throw new IOException("Dữ liệu RAR vượt kích thước đã khai báo");
                        total += n;
                        ImportProgress.bytes(n);
                        buffer.flip();
                        buffer.get(bytes, 0, n);
                        out.write(bytes, 0, n);
                    }
                }
                if (written != size) throw new IOException("Dữ liệu RAR bị thiếu");
            }
            if (count == 0) throw new IOException("RAR không có tệp");
        } catch (ArchiveException e) {
            throw new IOException("Không thể giải nén RAR. Tệp có thể bị hỏng, có mật khẩu, chia nhiều phần hoặc kiểu nén không được hỗ trợ. Hãy giải nén trước khi nhập.", e);
        } finally {
            try { Archive.free(archive); } catch (ArchiveException ignored) {}
        }
    }
}
