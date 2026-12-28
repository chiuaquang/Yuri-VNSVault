package yuri.vnsvault.vn;
import android.Manifest;
import android.app.*;
import android.app.job.*;
import android.content.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class UpdateNotificationJobTest{
 @Test public void periodicBackgroundAndNotificationDeduplication(){
  Application c=RuntimeEnvironment.getApplication();
  Shadows.shadowOf(c).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
  JobScheduler jobs=c.getSystemService(JobScheduler.class);
  jobs.schedule(new JobInfo.Builder(UpdateNotificationJob.JOB_ID,new ComponentName(c,UpdateNotificationJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(3600000L,900000L).build());
  UpdateNotificationJob.setEnabled(c,true);
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  JobInfo job=jobs.getPendingJob(UpdateNotificationJob.JOB_ID);
  assertNotNull("periodic check is scheduled after permission",job);
  assertTrue(job.isPeriodic());assertTrue(job.isPersisted());assertEquals(900000L,job.getIntervalMillis());assertEquals(300000L,job.getFlexMillis());
  UpdateNotificationJob.sync(c);assertEquals(job,jobs.getPendingJob(UpdateNotificationJob.JOB_ID));
  assertEquals(NotificationManager.IMPORTANCE_HIGH,nm.getNotificationChannel(UpdateNotificationJob.CHANNEL).getImportance());
  String base=ReleaseUpdate.REPO;
  String future="9999.0.0",tag="v"+future;
  ReleaseUpdate.Info newVersion=new ReleaseUpdate.Info(future,tag,"Nội dung cập nhật ví dụ",base+"/releases/tag/"+tag,base+"/releases/download/"+tag+"/Yuri-VNSVault-"+tag+"-arm64.apk",null,40000000L);
  UpdateNotificationJob.setForeground(true);
  assertFalse("In-app dialog owns foreground updates",UpdateNotificationJob.notifyUpdate(c,newVersion));
  assertEquals("",UpdateNotificationJob.prefs(c).getString("notified_version",""));
  UpdateNotificationJob.setForeground(false);
  assertTrue(UpdateNotificationJob.notifyUpdate(c,newVersion));
  Notification n=Shadows.shadowOf(nm).getNotification(UpdateNotificationJob.NOTIFICATION_ID);
  assertNotNull(n);assertTrue(n.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains(tag));
  assertTrue(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().contains("Nội dung cập nhật ví dụ"));
  assertNotNull(n.contentIntent);assertEquals(tag,UpdateNotificationJob.tappedRelease(c).tag);assertFalse("same version is not notified repeatedly",UpdateNotificationJob.notifyUpdate(c,newVersion));
  UpdateNotificationJob.setEnabled(c,false);
  assertNull(jobs.getPendingJob(UpdateNotificationJob.JOB_ID));
  assertNull(Shadows.shadowOf(nm).getNotification(UpdateNotificationJob.NOTIFICATION_ID));
  assertFalse(UpdateNotificationJob.notifyUpdate(c,newVersion));
 }
}
