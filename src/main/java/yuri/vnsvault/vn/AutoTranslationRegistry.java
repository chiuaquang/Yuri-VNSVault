package yuri.vnsvault.vn;
/** Shared process-local signal for lightweight game dictionary refresh, no Android dependencies. */
final class AutoTranslationRegistry {
 static volatile String gameId="";
 static boolean runningGame(Game game){return game!=null&&game.id.equals(gameId);}
 private AutoTranslationRegistry(){}
}
