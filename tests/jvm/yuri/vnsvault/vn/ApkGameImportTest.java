package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.*;

public class ApkGameImportTest {
    static void check(boolean b, String text) {
        if (!b) throw new AssertionError(text);
        System.out.println("PASS " + text);
    }
    static File fixture(File root, String name, String... paths) throws IOException {
        File apk = new File(root, name);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(apk))) {
            for (String path : paths) {
                out.putNextEntry(new ZipEntry(path));
                out.write(path.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return apk;
    }
    static void rejected(File apk, File root, String desc) throws IOException {
        try {
            ApkGameImport.extract(apk, root);
            throw new AssertionError(desc);
        } catch (IOException expected) {
            System.out.println("PASS " + desc);
        }
    }
    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("yuri-apk").toFile();
        try {
            File mv = new File(root, "mv");
            ApkGameImport.extract(fixture(root, "game.apk", "AndroidManifest.xml",
                "classes.dex", "lib/arm64-v8a/libx.so", "assets/www/index.html",
                "assets/www/js/rpg_core.js", "assets/www/data/System.json",
                "assets/www/audio/bgm/song.ogg", "assets/www/img/face.png"), mv);
            check(new File(mv, "index.html").isFile() && new File(mv, "data/System.json").isFile()
                    && new File(mv, "audio/bgm/song.ogg").isFile(), "APK MV www root extracted preserving assets");
            check(!new File(mv, "classes.dex").exists() && !new File(mv, "lib").exists(),
                    "APK native code not extracted");
            File mz = new File(root, "mz");
            ApkGameImport.extract(fixture(root, "mz.apk", "AndroidManifest.xml",
                "assets/public/index.html", "assets/public/js/rmmz_core.js",
                "assets/public/data/System.json"), mz);
            check(Game.detect(mz) != null && "RPG Maker MZ".equals(Game.detect(mz).engine), "APK MZ public root recognized");
            check(Game.detect(mv) != null && "RPG Maker MV".equals(Game.detect(mv).engine), "APK MV recognized");
            File ren = new File(root, "ren");
            ApkGameImport.extract(fixture(root, "ren.apk", "AndroidManifest.xml",
                "assets/x-game/x-chapters/x-script.rpyc", "assets/x-game/x-images/x-hero.png",
                "assets/x-game/x-tl/x-english/x-lines.rpy", "assets/private.mp3"), ren);
            check(new File(ren, "game/chapters/script.rpyc").isFile() &&
                    new File(ren, "game/tl/english/lines.rpy").isFile(), "Ren'Py Android x-escaped game paths decoded");
            check(!new File(ren, "private.mp3").exists(), "Android private engine not extracted");
            check(Game.detect(ren) != null && "Ren'Py".equals(Game.detect(ren).engine), "Nested Ren'Py scripts recognized");
            File plain = new File(root, "plain");
            ApkGameImport.extract(fixture(root, "plain.apk", "AndroidManifest.xml",
                "assets/game/archive.rpa"), plain);
            check(new File(plain, "game/archive.rpa").isFile(), "Plain Ren'Py APK assets supported");
            rejected(fixture(root, "no.apk", "AndroidManifest.xml", "classes.dex"),
                new File(root, "no"), "Unsupported generic APK rejected");
            rejected(fixture(root, "zip.apk", "assets/game/archive.rpa"),
                new File(root, "zip"), "Non-APK ZIP rejected");
            rejected(fixture(root, "escape.apk", "AndroidManifest.xml", "assets/game/archive.rpa",
                "assets/game/../../../outside.rpa"), new File(root, "escape"), "APK traversal rejected");
            check(!new File(root, "outside.rpa").exists(), "Traversal did not write outside destination");
            rejected(fixture(root, "mixed.apk", "AndroidManifest.xml", "assets/game/archive.rpa",
                "assets/www/index.html", "assets/www/js/rpg_core.js", "assets/www/data/System.json"),
                new File(root, "mixed"), "Ambiguous APK containing two engines rejected");
            check(ArchivePath.checked("folder\\data.json", true).equals("folder/data.json"), "Windows RAR path normalized");
            for (String bad : new String[]{"../bad", "C:\\bad", "/bad", "a/../b", "a/.yuri-import-incomplete"}) {
                try { ArchivePath.checked(bad, true); throw new AssertionError("Unsafe path accepted"); }
                catch (IOException expected) { System.out.println("PASS unsafe archive path rejected: " + bad); }
            }
        } finally {
            cleanup(root);
        }
    }
    static void cleanup(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) cleanup(c);
        f.delete();
    }
}
