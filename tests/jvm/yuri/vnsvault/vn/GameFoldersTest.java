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
    static void putWolfTitle(File root,String title,int enc) throws IOException {
        File file=new File(root,"Data/BasicData/Game.dat");file.getParentFile().mkdirs();
        byte[] b=title.getBytes(enc==0x55?java.nio.charset.StandardCharsets.UTF_8:java.nio.charset.Charset.forName("windows-31j"));
        try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))){out.write(new byte[]{0,'W',0,0,'O','L',0,'F','M',(byte)enc});out.writeInt(Integer.reverseBytes(8));out.write(new byte[8]);out.writeInt(Integer.reverseBytes(1));out.writeInt(Integer.reverseBytes(b.length+1));out.write(b);out.writeByte(0);}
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
        File wolf=new File(volume,"Wolf/Project");put(wolf,"Data/BasicData/Game.dat");put(wolf,"Data/MapData/Map001.mps");
        check(Game.WOLF.equals(Game.detect(wolf).engine),"WOLF loose markers detect as WOLF, no EXE needed");
        List<Game> linked=scan(Collections.singletonList(new File(volume,"Wolf")));check(linked.size()==1&&linked.get(0).linked&&Game.WOLF.equals(linked.get(0).engine),"WOLF nested direct scan");
        ArrayList<Game> imported=new ArrayList<>();Game.scan(new File(volume,"Wolf"),imported,0);check(imported.size()==1&&Game.WOLF.equals(imported.get(0).engine),"WOLF post-archive import path");
        File packed=new File(volume,"PackedWOLF"),wolfArchive=new File(packed,"Data.wolf");packed.mkdirs();Files.write(wolfArchive.toPath(),new byte[24]);check(Game.WOLF.equals(Game.detect(packed).engine),"WOLF archive recognized for native parser validation");
        File mixed=new File(volume,"RenpyWithWolfFile");put(mixed,"game/script.rpy");Files.write(new File(mixed,"Data.wolf").toPath(),new byte[24]);check("Ren'Py".equals(Game.detect(mixed).engine),"Existing RenPy engine keeps precedence over unrelated WOLF archive marker");
        File invalid=new File(volume,"NotWolf");put(invalid,"Game.exe");put(invalid,"Data/BasicData/Game.dat");check(Game.detect(invalid)==null,"generic EXE + dat not misidentified");
        File symlink=new File(volume,"LinkWolf");symlink.mkdirs();Files.createSymbolicLink(new File(symlink,"Data").toPath(),new File(wolf,"Data").toPath());check(Game.detect(symlink)==null,"WOLF data symlink not recognized");
        putWolfTitle(wolf,"テストゲーム",0);check(Game.wolfTitle(wolf).equals("テストゲーム"),"WOLF legacy CP932 title decoded without opening other data");
        putWolfTitle(wolf,"Trò chơi mẫu",0x55);Game named=Game.detect(wolf);Game.inferMetadata(named);check(named.title.equals("Trò chơi mẫu"),"WOLF UTF-8 game title used rather than archive wrapper");
        putWolfTitle(wolf,"bad\nname",0x55);check(Game.wolfTitle(wolf).isEmpty(),"Malformed control-code title rejected");
        if(args.length>0){File real=new File(args[0]);check(Game.WOLF.equals(Game.detect(real).engine),"actual user game WOLF detection");ArrayList<Game> actual=new ArrayList<>();Game.scan(real.getParentFile(),actual,0);check(actual.size()==1&&Game.WOLF.equals(actual.get(0).engine),"actual extracted archive scan");check(!Game.wolfTitle(real).isEmpty(),"actual WOLF title metadata read");}
        System.out.println("GameFoldersTest: "+passed+" checks passed");
    }
}
