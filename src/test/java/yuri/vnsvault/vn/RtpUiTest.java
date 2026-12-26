package yuri.vnsvault.vn;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.os.Looper;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

/** Drive the real RTP picker and local-folder import dialog with neutral fixture bytes. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class RtpUiTest {
 @Implements(Environment.class) public static class StorageShadow extends ShadowEnvironment{
  @Implementation(minSdk=30) protected static boolean isExternalStorageManager(){return false;}
 }
 private static void write(File f)throws Exception{f.getParentFile().mkdirs();try(OutputStream o=new FileOutputStream(f)){o.write(new byte[]{1,2,3,4});}}
 @Test public void chooseFolderAndInstallRtp()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.introShowing=false;a.introFirst=false;
  File external=Environment.getExternalStorageDirectory();
  assertNotNull(external);
  File root=new File(external,"YuriRTPFixture");
  write(new File(root,"Graphics/Characters/Hero.png"));write(new File(root,"Audio/BGM/Theme.ogg"));
  a.chooseRtpInput();
  AlertDialog kind=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(kind);
  kind.getListView().performItemClick(kind.getListView().getAdapter().getView(0,null,kind.getListView()),0,0);
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  AlertDialog source=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(source);
  assertEquals("Chọn thư mục",source.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
  source.getButton(AlertDialog.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
  ShadowActivity.IntentForResult request=Shadows.shadowOf(a).getNextStartedActivityForResult();
  assertNotNull(request);assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE,request.intent.getAction());
  Uri uri=Uri.parse("content://com.android.externalstorage.documents/tree/"+Uri.encode("primary:YuriRTPFixture"));
  a.onActivityResult(request.requestCode,Activity.RESULT_OK,new Intent().setData(uri));
  for(int i=0;i<300&&a.busy;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(20);}
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  assertFalse("Import should finish",a.busy);
  assertTrue("RTP import dialog: "+ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView().findViewById(android.R.id.message),new File(a.getFilesDir(),"RTP/Standard/Graphics/Characters/Hero.png").isFile());
  assertTrue(new File(a.getFilesDir(),"RTP/Standard/Audio/BGM/Theme.ogg").isFile());
 }

 @Test public void officialDownloadShowsCorrectEditionAndOpensVendorLink()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.introShowing=false;a.introFirst=false;
  a.chooseRtpDownload();
  AlertDialog editions=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(editions);
  assertEquals(3,editions.getListView().getAdapter().getCount());
  editions.getListView().performItemClick(editions.getListView().getAdapter().getView(2,null,editions.getListView()),2,2);
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  AlertDialog download=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(download);
  assertEquals("Tải từ nhà phát hành",download.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
  assertEquals("Trang hướng dẫn / EULA",download.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
  download.getButton(AlertDialog.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
  Intent intent=Shadows.shadowOf(a).getNextStartedActivity();
  assertNotNull(intent);assertEquals(Intent.ACTION_VIEW,intent.getAction());
  assertEquals(RtpImporter.DOWNLOAD_URLS[2],intent.getDataString());
 }

 private static boolean hasText(android.view.View view,String expected){
  if(view instanceof android.widget.TextView&&expected.contentEquals(((android.widget.TextView)view).getText()))return true;
  if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(hasText(group.getChildAt(i),expected))return true;}
  return false;
 }
 @Test public void modelDialogShowsVerifiedCountAndStopsWaiting()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.introShowing=false;a.introFirst=false;
  java.util.concurrent.CountDownLatch awaiting=new java.util.concurrent.CountDownLatch(1);
  java.util.concurrent.atomic.AtomicBoolean interrupted=new java.util.concurrent.atomic.AtomicBoolean(false);
  a.mlKitOperation("Tải model thử",2,false,progress->{
   progress.accept(new MlKitModelWorkflow.Progress(MlKitModelWorkflow.Phase.DOWNLOADING,"vi",1,2,1200,""));
   awaiting.countDown();
   try{new java.util.concurrent.CountDownLatch(1).await();}catch(InterruptedException ex){interrupted.set(true);throw ex;}
  },()->{},false);
  assertTrue(awaiting.await(2,java.util.concurrent.TimeUnit.SECONDS));
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);
  assertTrue(hasText(dialog.getWindow().getDecorView(),"1 / 2 model sẵn sàng"));
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
  for(int i=0;i<50&&!interrupted.get();i++)Thread.sleep(20);
  assertTrue("Cancel only stops the app's wait",interrupted.get());
  assertFalse(dialog.isShowing());
 }
}
