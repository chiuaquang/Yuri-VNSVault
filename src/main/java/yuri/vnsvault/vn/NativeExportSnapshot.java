package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;

/** A native export is a fresh, read-only snapshot of the selected pair.
 * Never use an old workshop screen map or overwrite reviewed rows. */
final class NativeExportSnapshot {
 private NativeExportSnapshot(){}
 static LinkedHashMap<String,String> read(Game game,File dictionary,String source)throws Exception {
  LinkedHashMap<String,String> rows=ManualDictionary.read(dictionary);
  if(Game.rgss(game.engine)&&"en".equals(source))rows.entrySet().removeIf(e->!RenpySourceFilter.englishScript(e.getKey()));
  if(rows.isEmpty())throw new IOException("Chưa có bản dịch để xuất");
  return rows;
 }
}
