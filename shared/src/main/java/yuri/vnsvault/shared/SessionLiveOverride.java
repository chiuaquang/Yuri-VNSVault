package yuri.vnsvault.shared;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
/** In-memory per-game skip is never persisted to the selected offline model preferences. */
public final class SessionLiveOverride {
 private static final Set<String> skipped=ConcurrentHashMap.newKeySet();
 private SessionLiveOverride(){}
 public static void set(String game,boolean skip){if(skip)skipped.add(game);else skipped.remove(game);}
 public static boolean skipped(String game){return skipped.contains(game);}
}
