package yuri.vnsvault.vn;

import java.io.IOException;
import java.util.*;
import org.json.*;

/** Removed entries keep their exact identity for the game's private saves,
 * translation dictionary, settings and cover. This operation never deletes
 * a file, whether an imported copy or a linked folder. */
final class LibraryRemoval {
 static final class Change {
  final ArrayList<Game> active,removed;
  final Game game;
  Change(ArrayList<Game> active,ArrayList<Game> removed,Game game){this.active=active;this.removed=removed;this.game=game;}
 }
 static String encode(List<Game> rows)throws JSONException{
  JSONArray encoded=new JSONArray();for(Game g:rows)encoded.put(g.json());return encoded.toString();
 }
 static ArrayList<Game> decode(String encoded)throws JSONException{
  JSONArray rows=new JSONArray(encoded);ArrayList<Game> out=new ArrayList<>();HashSet<String> ids=new HashSet<>();
  for(int i=0;i<rows.length();i++){Game g=new Game(rows.getJSONObject(i));if(g.id.isEmpty()||!ids.add(g.id))throw new JSONException("Mục game đã xóa không hợp lệ hoặc trùng ID");out.add(g);}
  return out;
 }
 private static Game byId(List<Game> rows,String id){for(Game g:rows)if(g.id.equals(id))return g;return null;}
 static Change remove(List<Game> active,List<Game> removed,String id)throws IOException{
  Game selected=byId(active,id);if(selected==null)throw new IOException("Không còn tìm thấy game trong thư viện.");
  ArrayList<Game> a=new ArrayList<>(active),r=new ArrayList<>(removed);
  a.removeIf(g->g.id.equals(id));r.removeIf(g->g.id.equals(id));r.add(0,selected);
  return new Change(a,r,selected);
 }
 /** Physical deletion succeeded; no recoverable library tombstone. */
 static Change removePermanently(List<Game> active,List<Game> removed,String id)throws IOException{
  Game selected=byId(active,id);if(selected==null)throw new IOException("Không còn tìm thấy game trong thư viện.");
  ArrayList<Game> a=new ArrayList<>(active),r=new ArrayList<>(removed);
  a.removeIf(g->g.id.equals(id));r.removeIf(g->g.id.equals(id));
  return new Change(a,r,selected);
 }
 /** Re-import of the same folder and engine reactivates the old ID rather
  * than making a duplicate slot with disconnected saves. Removed ports are
  * reserved, since WebView storage can be tied to the original origin. */
 static Change register(List<Game> active,List<Game> removed,Game incoming)throws IOException{
  String key=incoming.storageKey();
  for(Game g:active)if(g.storageKey().equals(key))return null;
  Game match=null;
  for(Game g:removed){
   if(g.storageKey().equals(key)){
    if(match!=null||!g.engine.equals(incoming.engine))
     throw new IOException("Thư mục trùng một game đã xóa nhưng engine hoặc mục lưu không khớp. Hãy khôi phục mục cũ riêng để giữ dữ liệu.");
    match=g;
   }else if(g.id.equals(incoming.id))throw new IOException("ID game trùng với mục đã xóa.");
  }
  if(match!=null)return restore(active,removed,match.id);
  if(byId(active,incoming.id)!=null)throw new IOException("ID game trùng mục trong thư viện.");
  Set<Integer> used=new HashSet<>();for(Game g:active)used.add(g.port);for(Game g:removed)used.add(g.port);
  if(used.contains(incoming.port)){
   int start=new Random().nextInt(35000);int free=-1;
   for(int i=0;i<35000;i++){int candidate=20000+(start+i)%35000;if(!used.contains(candidate)){free=candidate;break;}}
   if(free<0)throw new IOException("Không còn cổng game riêng.");incoming.port=free;
  }
  ArrayList<Game> a=new ArrayList<>(active),r=new ArrayList<>(removed);a.add(incoming);
  return new Change(a,r,incoming);
 }
 static Change restore(List<Game> active,List<Game> removed,String id)throws IOException{
  Game selected=byId(removed,id);if(selected==null)throw new IOException("Không còn tìm thấy game đã xóa.");
  for(Game g:active){
   if(g.id.equals(id)||g.storageKey().equals(selected.storageKey()))
    throw new IOException("Game này đã có một mục trong thư viện. Hãy xóa mục trùng trước khi khôi phục mục cũ để giữ ID và save của từng mục.");
   // Ports also identify old WebView storage. Do not move another game's
   // origin or silently change the selected port to resolve a collision.
   if(g.port==selected.port)throw new IOException("Một game khác đang dùng cùng cổng lưu dữ liệu. Không đổi cổng tự động để tránh mất save WebView.");
  }
  ArrayList<Game> a=new ArrayList<>(active),r=new ArrayList<>(removed);
  a.add(selected);r.removeIf(g->g.id.equals(id));
  return new Change(a,r,selected);
 }
}
