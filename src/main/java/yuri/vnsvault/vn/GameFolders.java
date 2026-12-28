package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Storage locations and physical-directory identity shared by every scan entry point. */
final class GameFolders {
    private GameFolders() {}

    // Android shared storage can resolve Games and games to the same directory
    // while getCanonicalPath preserves both spellings. Prefer filesystem identity.
    static String key(File folder) {
        File canonical;
        try { canonical = folder.getCanonicalFile(); }
        catch (IOException | SecurityException e) { canonical = folder.getAbsoluteFile(); }
        try {
            BasicFileAttributes a = Files.readAttributes(canonical.toPath(), BasicFileAttributes.class);
            if (a.isDirectory() && a.fileKey() != null) return "dir:" + a.fileKey();
        } catch (IOException | RuntimeException ignored) {}
        return "path:" + canonical.getPath();
    }

    /** Enumerate actual names rather than probing both Games/games aliases. */
    static List<File> namedDirectories(File parent, String name) {
        ArrayList<File> result = new ArrayList<>();
        if (parent == null) return result;
        try {
            File[] dirs = parent.listFiles(f -> f.isDirectory() && f.getName().equalsIgnoreCase(name));
            if (dirs != null) {
                Arrays.sort(dirs, Comparator.comparing(File::getName));
                Collections.addAll(result, dirs);
            }
        } catch (SecurityException ignored) {}
        return result;
    }

    static ArrayList<File> appRoots(File imports, File internal, File legacy, File[] external) {
        ArrayList<File> roots = new ArrayList<>();
        roots.add(imports);
        roots.addAll(namedDirectories(internal, "games"));
        roots.addAll(namedDirectories(legacy, "games"));
        if (external != null) for (File f : external) roots.addAll(namedDirectories(f, "games"));
        return roots;
    }

    static ArrayList<File> publicRoots(File imports, Collection<File> volumes) {
        ArrayList<File> roots = new ArrayList<>();
        roots.add(imports);
        for (File v : volumes) {roots.addAll(namedDirectories(v, "games"));roots.addAll(namedDirectories(v, "mkxp-z"));}
        return roots;
    }

    static boolean skip(File folder) {
        String name = folder.getName().toLowerCase(Locale.ROOT);
        File parent = folder.getParentFile();
        return name.equals("__macosx")
            || ((name.equals("translations")||name.equals("offline models")||name.equals("rtp")) && parent != null && (parent.getName().equalsIgnoreCase("Yuri VNSVault")||parent.getName().equalsIgnoreCase("mkxp-z")));
    }

    /** Create both markers before importing assets; never overwrite existing marker data. */
    static void prepare(File root) throws IOException {
        if ((!root.mkdirs() && !root.isDirectory()) || !root.canWrite())
            throw new IOException("Không ghi được " + root);
        for (String name : new String[]{".nomedia", ".nosearch"}) {
            File marker = new File(root, name);
            if (!marker.isFile() && !marker.createNewFile() && !marker.isFile())
                throw new IOException("Không tạo được " + marker);
            if (!marker.isFile()) throw new IOException("Không tạo được " + marker);
        }
    }

    /** One shared physical-identity set per scan, including overlapping roots. */
    static int scan(Collection<File> roots, List<Game> found, ImportProgress progress) throws IOException {
        return scan(roots,found,progress,null);
    }
    static int scan(Collection<File> roots, List<Game> found, ImportProgress progress, File managed) throws IOException {
        Set<String> visited = new HashSet<>();
        Set<String> games = new HashSet<>();
        int readable = 0;
        IOException firstError=null;
        for (File root : roots) {
            ImportProgress.check();
            if (!DirectFolder.readable(root) || !visited.add(key(root))) continue;
            readable++;
            if (progress != null) progress.phase("Đang quét: " + root.getAbsolutePath());
            ArrayList<Game> local = new ArrayList<>();
            try{Game.scanFast(root, local, managed);}catch(InterruptedIOException e){throw e;}catch(IOException e){if(firstError==null)firstError=e;}
            for (Game game : local) {
                ImportProgress.check();
                if (games.add(game.storageKey())) found.add(game);
            }
        }
        if(found.isEmpty()&&firstError!=null)throw firstError;
        return readable;
    }
}
