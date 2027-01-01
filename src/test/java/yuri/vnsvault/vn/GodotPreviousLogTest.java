package yuri.vnsvault.vn;
import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

/** Keep only bounded aggregate Godot performance markers, never names or raw native output. */
public class GodotPreviousLogTest {
 @Test public void acceptsExactBarePerformanceMetricsAndExistingDiagnostics(){
  List<String> lines=Arrays.asList("RUNTIME 4.7.2","0ms ACTIVITY","DIRECT_FD_READY","DIRECT_FD_FALLBACK",
   "DIRECT_IO 3 8192 4294967296 512 4294967296 753","TEXTURE_DECODE 16 67108864 2500",
   "DECOMP_FALLBACK_COUNT 64","RESOURCE_ERROR_OVERFLOW_COUNT 12","RESOURCE_MISSING webp bc023beaa668344c 7",
   "RESOURCE_FAILED png 3ee9e36a7429a58d 15","ANDROID_EXIT SELF_CLEANUP reason=2 status=9 timestamp=1700000000000");
  String input=String.join("\n",lines);
  assertEquals(input,GodotPreviousLog.sanitize(input));
 }
 @Test public void rejectsMalformedOrPrivatePerformanceMarkers(){
  List<String> rejected=Arrays.asList("DIRECT_IO 1 2 3 4 5","DIRECT_IO 1 2 3 4 5 6 7",
   "DIRECT_IO 1 2 -3 4 5 6","DIRECT_IO 1 2 3 4 5 123456789012345678901",
   "DIRECT_IO 1 2 3 4 5 https://private.example","DIRECT_IO 1 2 3 4 5 /data/private/file",
   "DIRECT_FD_READY /data/private/descriptor","DIRECT_FD_FALLBACK fd=18",
   "TEXTURE_DECODE 1 2","TEXTURE_DECODE 1 2 3 /data/private",
   "TEXTURE_DECODE 1 -2 3","DECOMP_FALLBACK_COUNT 10000000000","DECOMP_FALLBACK_COUNT private","RESOURCE_ERROR_OVERFLOW_COUNT -1","RESOURCE_ERROR_OVERFLOW_COUNT 123456789012345678901","RESOURCE_ERROR_OVERFLOW_COUNT /data/private");
  assertEquals("",GodotPreviousLog.sanitize(String.join("\n",rejected)));
 }
}
