package yuri.vnsvault.vn;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class RgssSaveBackupTest {
 @Test public void backupAndRestoreNeverTouchData()throws Exception {
  File base=Files.createTempDirectory("rgss-backup-test").toFile();
  File game=new File(base,"game");game.mkdirs();
  File save=new File(game,"Save01.rvdata2"),resource=new File(game,"Data/Scripts.rvdata2"),nested=new File(game,"Save/Slot12.rvdata2");
  try {
   Files.write(save.toPath(),new byte[]{1,2});resource.getParentFile().mkdirs();Files.write(resource.toPath(),new byte[]{9});nested.getParentFile().mkdirs();Files.write(nested.toPath(),new byte[]{7});
   File zip=new File(base,"saves.zip");RgssSaveBackup.backup(game,zip);
   try(ZipFile z=new ZipFile(zip)){assertNotNull(z.getEntry("Save01.rvdata2"));assertNotNull(z.getEntry("Save/Slot12.rvdata2"));assertEquals(2,z.size());}
   Files.write(save.toPath(),new byte[]{4});File stage=new File(base,"stage"),bak=new File(base,"bak");
   try(InputStream in=new FileInputStream(zip)){RgssSaveBackup.stage(in,stage);}RgssSaveBackup.restore(stage,game,bak);
   assertArrayEquals(new byte[]{1,2},Files.readAllBytes(save.toPath()));assertArrayEquals(new byte[]{4},Files.readAllBytes(new File(bak,"Save01.rvdata2").toPath()));assertArrayEquals(new byte[]{9},Files.readAllBytes(resource.toPath()));
  }finally{FilesUtil.remove(base);}
 }
 @Test public void rejectUnsafeArchiveAndDuplicate()throws Exception{
  assertFalse(RgssSaveBackup.allowed("../Save01.rvdata2"));assertFalse(RgssSaveBackup.allowed("Data/Actors.rvdata2"));assertFalse(RgssSaveBackup.allowed("Save/Scripts.rvdata2"));
  File base=Files.createTempDirectory("rgss-bad-save").toFile();try{ByteArrayOutputStream raw=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(raw)){z.putNextEntry(new ZipEntry("Save01.rvdata2"));z.write(1);z.closeEntry();z.putNextEntry(new ZipEntry("save01.rvdata2"));z.write(2);z.closeEntry();}
   try{RgssSaveBackup.stage(new ByteArrayInputStream(raw.toByteArray()),base);fail();}catch(IOException expected){}
  }finally{FilesUtil.remove(base);}
 }
 @Test public void blocksBackupDuringGameSession()throws Exception{
  android.content.Context c=RuntimeEnvironment.getApplication();try(com.hatkid.mkxpz.RgssGameLock first=com.hatkid.mkxpz.RgssGameLock.acquire(c,"test-game")){try{com.hatkid.mkxpz.RgssGameLock.acquire(c,"test-game");fail();}catch(IOException expected){}}
  try(com.hatkid.mkxpz.RgssGameLock next=com.hatkid.mkxpz.RgssGameLock.acquire(c,"test-game")){assertNotNull(next);}
 }
}
