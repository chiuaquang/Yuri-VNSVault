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
  UpdateNotificationJob.setEnabled(c,true);
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  JobScheduler jobs=c.getSystemService(JobScheduler.class);
  JobInfo job=jobs.getPendingJob(UpdateNotificationJob.JOB_ID);
  assertNotNull("periodic check is scheduled after permission",job);
  assertTrue(job.isPeriodic());assertTrue(job.isPersisted());assertEquals(UpdateNotificationJob.PERIOD_MS,job.getIntervalMillis());
  assertEquals(NotificationManager.IMPORTANCE_HIGH,nm.getNotificationChannel(UpdateNotificationJob.CHANNEL).getImportance());
  String base=ReleaseUpdate.REPO;
  ReleaseUpdate.Info newVersion=new ReleaseUpdate.Info("0.2.50","v0.2.50","Nội dung cập nhật ví dụ",base+"/releases/tag/v0.2.50",base+"/releases/download/v0.2.50/Yuri-VNSVault-v0.2.50-arm64.apk",null,40000000L);
  assertTrue(UpdateNotificationJob.notifyUpdate(c,newVersion));
  Notification n=Shadows.shadowOf(nm).getNotification(UpdateNotificationJob.NOTIFICATION_ID);
  assertNotNull(n);assertTrue(n.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("v0.2.50"));
  assertTrue(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().contains("Nội dung cập nhật ví dụ"));
  assertNotNull(n.contentIntent);assertFalse("same version is not notified repeatedly",UpdateNotificationJob.notifyUpdate(c,newVersion));
  UpdateNotificationJob.setEnabled(c,false);
  assertNull(jobs.getPendingJob(UpdateNotificationJob.JOB_ID));
  assertNull(Shadows.shadowOf(nm).getNotification(UpdateNotificationJob.NOTIFICATION_ID));
  assertFalse(UpdateNotificationJob.notifyUpdate(c,newVersion));
 }
}
