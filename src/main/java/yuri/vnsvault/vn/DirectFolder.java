package yuri.vnsvault.vn;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import java.io.File;
import java.io.IOException;

/** Resolve a user-selected Android ExternalStorageProvider folder, without copying it. */
final class DirectFolder {
    static boolean enabled() {
        return Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager();
    }
    static boolean localTree(Uri uri) {
        return uri != null && "com.android.externalstorage.documents".equals(uri.getAuthority());
    }
    static File resolve(Context context, Uri uri) {
        if (!localTree(uri)) return null;  // Cloud providers are not filesystem paths.
        try {
            String id = DocumentsContract.isDocumentUri(context,uri)?DocumentsContract.getDocumentId(uri):DocumentsContract.getTreeDocumentId(uri);
            int split = id.indexOf(':');
            if (split <= 0 || split == id.length() - 1) return null;
            String volume = id.substring(0, split);
            String path = id.substring(split + 1);
            File root = null;
            if (volume.equalsIgnoreCase("primary")) root = Environment.getExternalStorageDirectory();
            else if (volume.equalsIgnoreCase("home")) root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
            else if (Build.VERSION.SDK_INT >= 30) {
                StorageManager manager = context.getSystemService(StorageManager.class);
                if (manager != null) for (StorageVolume v : manager.getStorageVolumes()) {
                    if (v.getUuid() != null && volume.equalsIgnoreCase(v.getUuid())) { root = v.getDirectory(); break; }
                }
            }
            if (root == null) return null;
            return inside(root, path);
        } catch (Exception ignored) { return null; }
    }
    // Canonical path guard: selected subtree only; never expand access to the volume root.
    static File inside(File volume, String relative) throws IOException {
        if (relative == null || relative.isEmpty() || relative.startsWith("/") || relative.contains("\\") || relative.indexOf('\0') >= 0) return null;
        for (String part : relative.split("/")) if (part.equals("..") || part.equals(".")) return null;
        File base = volume.getCanonicalFile(), child = new File(base, relative).getCanonicalFile();
        if (!child.getPath().startsWith(base.getPath() + File.separator)) return null;
        return child;
    }
    static boolean readable(File path) {
        try{return path != null && path.isDirectory() && path.canRead() && path.list() != null;}catch(SecurityException e){return false;}
    }
}
