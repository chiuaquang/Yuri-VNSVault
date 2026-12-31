package yuri.vnsvault.shared;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

public final class RenpyGameLoaderTest {
 static int count;
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);count++;System.out.println("PASS "+m);}
 static void write(File root,String rel,String s)throws IOException{File f=new File(root,rel);f.getParentFile().mkdirs();Files.writeString(f.toPath(),s);}
 interface Action{void run()throws Exception;}
 static void reject(Action r,String msg)throws Exception{boolean ok=false;try{r.run();}catch(IOException e){ok=true;}check(ok,msg);}
 static String sha(String s)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
 static final String LOADER="# Synthetic harmless fixture (not executable in this test)\nclass TestArchiveHandler:\n    archive_extension = '.fixture'\narchive_handlers.append(TestArchiveHandler)\ndef index_archives():\n    pass\ndef load(name):\n    return None\n";
 static final String STOCK="# Synthetic stock loader fixture only. This intentionally is not the production pinned module.\ndef load(name):\n    return None\n";
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("renpy-loader-game").toFile(),privateRoot=Files.createTempDirectory("renpy-origin-loader-").toFile();
  write(root,"renpy/vc_version.py","version = '8.5.2.12345678'\n");write(root,"renpy/__init__.py","");write(root,"game/script_version.txt","(8, 3, 7)");
  write(root,"renpy/loader.py",LOADER);write(root,"game/archive.fixture","synthetic archive metadata 12345678");
  RenpyGameLoader.Candidate c=RenpyGameLoader.inspect(root);
  check(c!=null&&".fixture".equals(c.extension)&&c.sha256.equals(sha(LOADER)),"Custom archive recognized from game-supplied loader metadata without execution");
  check(c.compatible("8.5.3")&&!c.compatible("8.3.7")&&!c.compatible("8.5.0"),"Only inspected 8.5.2→8.5.3 pairing offered");
  String gameId=UUID.randomUUID().toString(),otherId=UUID.randomUUID().toString();
  check(!c.approved(gameId,"8.5.3",null),"First launch still requires explicit confirmation");
  String approved=c.approvalToken(gameId,"8.5.3");
  check(approved!=null&&c.approved(gameId,"8.5.3",approved),"Same game ID, loader bytes and runtime reuse approval");
  check(!c.approved(otherId,"8.5.3",approved),"Identical loader in another game does not inherit approval");
  check(!c.approved(gameId,"8.3.4",approved)&&!c.approved(gameId,"8.5.0",approved),"Changing selected runtime never inherits approval");
  check(c.approvalToken(null,"8.5.3")==null&&c.approvalToken("invalid","8.5.3")==null&&!c.approved(null,"8.5.3",null),"Missing or invalid game ID never persists trust");
  check(!c.approved(gameId,"8.5.3","invalid"),"Malformed stored approval always requires confirmation");
  write(privateRoot,"renpy/vc_version.py","version = '8.5.3.12345678'\n");write(privateRoot,"renpy/loader.py",STOCK);write(privateRoot,"renpy/loader.pyc","old cached bytecode");write(privateRoot,"renpy/__pycache__/loader.cpython-312.pyc","old cached bytecode");
  reject(()->RenpyGameLoader.installOriginal(root,"8.5.3",c.sha256,privateRoot),"Default installer rejects unpinned runtime");
  reject(()->RenpyGameLoader.installOriginal(root,"8.5.3","wrong",privateRoot,sha(STOCK)),"Unapproved loader rejected before file changes");
  check(Files.readString(new File(privateRoot,"renpy/loader.py").toPath()).equals(STOCK),"Failed verification leaves stock source alone");
  RenpyGameLoader.installOriginal(root,"8.5.3",c.sha256,privateRoot,sha(STOCK));
  check(Files.readString(new File(privateRoot,"renpy/loader.py").toPath()).equals(LOADER),"Original source byte-for-byte copied to isolated runtime only");
  check(!new File(privateRoot,"renpy/loader.pyc").exists()&&!new File(privateRoot,"renpy/__pycache__/loader.cpython-312.pyc").exists(),"Old stock loader bytecode removed only from isolated runtime");
  check(Files.readString(new File(root,"renpy/loader.py").toPath()).equals(LOADER)&&Files.readString(new File(root,"game/archive.fixture").toPath()).equals("synthetic archive metadata 12345678"),"Original game and archive untouched");
  File shared=Files.createTempDirectory("renpy-stock").toFile();write(shared,"renpy/vc_version.py","version='8.5.3.1234'");write(shared,"renpy/loader.py",STOCK);
  reject(()->RenpyGameLoader.installOriginal(root,"8.5.3",c.sha256,shared,sha(STOCK)),"Shared runtime path rejected");
  write(root,"renpy/loader.py",LOADER+"# Changed after approval\n");
  RenpyGameLoader.Candidate changed=RenpyGameLoader.inspect(root);
  check(changed!=null&&!changed.approved(gameId,"8.5.3",approved),"Changed original source digest requires new approval");
  reject(()->RenpyGameLoader.installOriginal(root,"8.5.3",c.sha256,privateRoot,sha(STOCK)),"Changed loader requires new approval");
  Files.delete(new File(root,"game/archive.fixture").toPath());check(RenpyGameLoader.inspect(root)==null,"Loader alone does not make an unrelated directory a custom game");
  write(root,"game/archive.fixture","synthetic archive metadata 12345678");Files.delete(new File(root,"renpy/loader.py").toPath());
  Files.createSymbolicLink(new File(root,"renpy/loader.py").toPath(),new File(privateRoot,"renpy/loader.py").toPath());
  check(RenpyGameLoader.inspect(root)==null,"Symlinked custom source rejected");
  Files.delete(new File(root,"renpy/loader.py").toPath());write(root,"renpy/loader.py",LOADER);
  write(root,"renpy/vc_version.py","version = '8.3.4.24120703'");
  RenpyGameLoader.Candidate old=RenpyGameLoader.inspect(root);
  check(old!=null&&old.compatible("8.3.4")&&!old.compatible("8.3.7")&&!old.compatible("8.5.3"),"Exact 8.3.4 custom loader allowed; script marker and other runtime never substituted");
  check(!old.approved(gameId,"8.3.4",approved)&&old.sha256.equals(c.sha256),"Same digest with newly selected compatible runtime still asks");
  String oldApproval=old.approvalToken(gameId,"8.3.4");
  check(old.approved(gameId,"8.3.4",oldApproval),"Exact 8.3.4 approval can be remembered");
  check(!c.approved(gameId,"8.5.3",oldApproval),"Changing back to the previous runtime requires new approval");
  write(privateRoot,"renpy/vc_version.py","version = '8.3.4.24120703'");write(privateRoot,"renpy/loader.py",STOCK);
  RenpyGameLoader.installOriginal(root,"8.3.4",old.sha256,privateRoot,sha(STOCK));
  check(Files.readString(new File(privateRoot,"renpy/loader.py").toPath()).equals(LOADER),"8.3.4 uses the same isolated original-loader mechanism");
  File archive=new File(root,"game/archive.fixture");
  try(RandomAccessFile sparse=new RandomAccessFile(archive,"rw")){sparse.seek((1L<<32)+31);sparse.write(42);}
  check(RenpyGameLoader.archiveDiagnostics(root,".fixture").equals(Arrays.asList("Original archive 1 bytes=4294967328 tail-readable=true")),"64-bit archive size and end-of-file read above 4 GiB");
  Files.delete(archive.toPath());
  check(RenpyGameLoader.archiveDiagnostics(root,".fixture").isEmpty(),"Removed archive not reported as readable");
  System.out.println("TOTAL CUSTOM RENPY LOADER PASS: "+count);
 }
}
