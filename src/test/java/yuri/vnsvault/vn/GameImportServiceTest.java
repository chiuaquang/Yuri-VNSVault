package yuri.vnsvault.vn;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class GameImportServiceTest {
 @Test public void backgroundQueuePreservesOrderAndWipesPasswordOnCancellation() throws Exception {
  Application c=RuntimeEnvironment.getApplication();
  Uri u1=Uri.parse("content://fixture/game1.zip"),u2=Uri.parse("content://fixture/game2.7z");
  char[] p="test-only".toCharArray();
  GameImportService.Submission first=null,second=null;
  try{
   first=GameImportService.enqueue(c,u1,null,false,null);
   assertFalse(first.queued);
   assertEquals(first.token,GameImportService.snapshot().token);
   Intent start=Shadows.shadowOf(c).getNextStartedService();
   assertNotNull(start);assertEquals(GameImportService.START,start.getAction());assertEquals(u1,start.getData());
   assertFalse(GameImportService.snapshot().background);
   GameImportService.background(c,first.token);
   assertTrue(GameImportService.snapshot().background);
   second=GameImportService.enqueue(c,u2,null,false,p);
   assertTrue(second.queued);assertEquals(first.token,GameImportService.snapshot().token);assertEquals(1,GameImportService.snapshot().waiting);
   Intent next=Shadows.shadowOf(c).getNextStartedService();
   assertNotNull(next);assertEquals(u2,next.getData());assertNull(next.getExtras());
   GameImportService.cancel(first.token);
   assertEquals(second.token,GameImportService.snapshot().token);assertTrue(GameImportService.snapshot().background);
   GameImportService.cancel(second.token);
   assertNull(GameImportService.snapshot());
   for(char ch:p)assertEquals('\0',ch);
  }finally{if(first!=null)GameImportService.cancel(first.token);if(second!=null)GameImportService.cancel(second.token);}
 }
}
