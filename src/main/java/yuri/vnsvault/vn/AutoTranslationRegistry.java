package yuri.vnsvault.vn;
/** Shared process-local signal for lightweight game dictionary refresh, no Android dependencies. */
final class AutoTranslationRegistry {
 static volatile String gameId="",source="",target="";
 static volatile boolean paused=false;
 static boolean translating(Game game,String from,String to){return runningGame(game)&&!paused&&source.equals(from)&&target.equals(to);}
 static boolean runningGame(Game game){return game!=null&&game.id.equals(gameId);}
 private AutoTranslationRegistry(){}
}
