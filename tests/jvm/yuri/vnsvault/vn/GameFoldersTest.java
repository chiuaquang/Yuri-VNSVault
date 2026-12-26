package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class GameFoldersTest {
    static int passed;
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); passed++; System.out.println("PASS "+what); }
    static void put(File root, String path) throws IOException {
        File file = new File(root,path); file.getParentFile().mkdirs(); Files.write(file.toPath(), new byte[]{1});
    }
    static List<Game> scan(Collection<File> roots) throws IOException {
        ArrayList<Game> result = new ArrayList<>();
        GameFolders.scan(roots,result,null); return result;
    }
    public static void main(String[] args) throws Exception {
        File volume = Files.createTempDirectory("yuri-scan").toFile();
        File imports = new File(volume,"Download/Yuri VNSVault"), privateRoot = new File(volume,"private"), external = new File(volume,"external");
        GameFolders.prepare(imports);
        check(new File(imports,".nomedia").isFile() && new File(imports,".nosearch").isFile(),"Storage markers created before any game import");
        Files.write(new File(imports,".nosearch").toPath(),new byte[]{42});
        GameFolders.prepare(imports);
        check(Files.readAllBytes(new File(imports,".nosearch").toPath())[0]==42,"Repeated storage setup preserves markers");
        Files.delete(new File(imports,".nomedia").toPath());
        GameFolders.prepare(imports);
        check(new File(imports,".nomedia").isFile(),"Missing marker recreated");
        put(imports,"WiredDreams-0.1.0-win/game/scripts/chapter.rpy");
        put(imports,"RPG/Deep/MZ/www/index.html"); put(imports,"RPG/Deep/MZ/www/js/rmmz_core.js");
        put(imports,"Translations/backup/game/script.rpy");
        put(imports,"Archive.zip"); put(imports,"APK.apk");
        put(imports,"Partial/game/script.rpy"); put(imports,"Partial/.yuri-import-incomplete");
        put(privateRoot,"games/Legacy/Data/Scripts.rvdata2");
        put(external,"games/External/RPG_RT.ldb");
        File games = new File(volume,"Games");
        put(games,"Yuri-VNSVault/OldCopy/game/script.rpy");
        Files.createSymbolicLink(new File(volume,"games").toPath(),games.toPath());
        List<Game> managed = scan(GameFolders.appRoots(imports, privateRoot, privateRoot, new File[]{external}));
        check(managed.size()==4 && managed.stream().anyMatch(g->g.title.equals("WiredDreams-0.1.0-win")),"App Games scan discovers current Download and legacy private locations");
        check(managed.stream().noneMatch(g->g.title.equals("OldCopy") || g.title.equals("backup") || g.title.equals("Partial")),"Managed scan excludes unrelated Games, translation cache, unfinished imports");
        List<Game> broader = scan(GameFolders.publicRoots(imports,Arrays.asList(volume,volume)));
        check(broader.size()==3 && broader.stream().filter(g->g.title.equals("OldCopy")).count()==1,"Public scan deduplicates Games/games aliases and repeated volumes");
        check(GameFolders.key(games).equals(GameFolders.key(new File(volume,"games"))),"Same physical directory has same key");
        List<Game> overlap = scan(Arrays.asList(imports,new File(imports,"RPG"),new File(imports,"RPG/Deep/MZ")));
        check(overlap.size()==2,"Overlapping folders yield each extracted game once");
        Files.delete(new File(volume,"games").toPath());
        put(volume,"games/Separate/game/script.rpy");
        check(scan(GameFolders.publicRoots(imports,Arrays.asList(volume))).size()==4,"Distinct case-sensitive folders remain independently discoverable");
        check(new File(imports,"WiredDreams-0.1.0-win/game/scripts/chapter.rpy").isFile(),"Scanning leaves original files untouched");
        System.out.println("GameFoldersTest: "+passed+" checks passed");
    }
}
