package yuri.vnsvault.vn;
import org.json.*;
import java.util.*;
public class MetadataTest {
 static int count=0;
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);count++;}
 public static void main(String[] args)throws Exception{
  check(Metadata.steamId("https://store.steampowered.com/app/2392500/Ever17/").equals("2392500"),"Steam URL");
  check(Metadata.steamId("steam:2392500").equals("2392500"),"Steam stored ID");
  check(Metadata.steamId("Ever17").isEmpty(),"Title not mistaken for ID");
  check(Metadata.vnId("Game v17 chapter").isEmpty(),"VN title not mistaken for ID");
  check(Metadata.vnId("https://vndb.org/v17#main").equals("v17"),"VN URL");
  check(Metadata.inferredProvider("RJ042095").equals(Metadata.DLSITE),"DLsite routing");
  check(Metadata.inferredProvider("https://dev.itch.io/my-game").equals(Metadata.ITCH),"itch URL");
  check(Metadata.safeUrl("https://localhost/game").isEmpty(),"localhost rejected");
  check(Metadata.safeUrl("https://127.0.0.1/game").isEmpty(),"literal IP rejected");
  check(Metadata.safeUrl("http://example.com/game").isEmpty(),"http rejected");
  check(Metadata.safeUrl("https://user:secret@example.com/game").isEmpty(),"embedded credentials rejected");
  JSONObject query=Metadata.vnRequest("Ever17");
  check(query.getJSONArray("filters").getString(0).equals("search"),"VN by title");
  check(Metadata.vnRequest("v17").getJSONArray("filters").getString(0).equals("id"),"VN by ID");
  check(Metadata.dlRequest("RJ042095").getJSONArray("filters").getJSONArray(2).getString(1).equals("RJ042095"),"DLsite mapped lookup");
  JSONObject vn=new JSONObject("{\"results\":[{\"id\":\"v17\",\"title\":\"Ever17\",\"released\":null,\"developers\":[{\"name\":\"KID\"}],\"image\":{\"url\":\"https://t.vndb.org/cover.jpg\",\"sexual\":0,\"votecount\":4},\"screenshots\":[{\"url\":\"https://t.vndb.org/safe.jpg\",\"sexual\":0,\"votecount\":1},{\"url\":\"https://t.vndb.org/unsafe.jpg\",\"sexual\":1,\"votecount\":3},{\"url\":\"https://t.vndb.org/unknown.jpg\",\"sexual\":0,\"votecount\":0}]}]}");
  Metadata.Work w=Metadata.vnList(vn).get(0);
  check(w.date.isEmpty(),"nullable date");
  check(w.creator.equals("KID"),"creator");
  check(w.cover.endsWith("cover.jpg"),"safe cover");
  check(w.previews.size()==1&&w.previews.get(0).endsWith("safe.jpg"),"screen safety");
  vn.getJSONArray("results").getJSONObject(0).getJSONObject("image").put("sexual",1);
  check(Metadata.vnList(vn).get(0).cover.isEmpty(),"cover filter");
  JSONObject dl=new JSONObject("{\"results\":[{\"title\":\"Demo\",\"producers\":[{\"name\":\"Sample Studio\"}],\"vns\":[{\"id\":\"v17\"}],\"extlinks\":[{\"name\":\"dlsite\",\"url\":\"https://www.dlsite.com/home/work/=/product_id/RJ042095.html\"},{\"name\":\"dlsite\",\"url\":\"https://www.dlsite.com/home/work/=/product_id/RJ123456.html\"}]}]}");
  List<Metadata.Work> dlResults=Metadata.dlList(dl,"RJ042095");check(dlResults.size()==1,"DLsite exact match");
  check(dlResults.get(0).vnId.equals("v17"),"VN enrichment mapping");
  check(dlResults.get(0).creator.equals("Sample Studio"),"DLsite producer");
  JSONObject steam=new JSONObject("{\"name\":\"Ever17\",\"developers\":[\"KID\"],\"header_image\":\"https://cdn.example.com/cover.jpg\",\"required_age\":0,\"content_descriptors\":{\"ids\":[]}}");
  Metadata.Work sw=Metadata.steamWork("2392500",steam);
  check(sw.id.equals("steam:2392500")&&!sw.cover.isEmpty(),"Steam metadata normalized");
  steam.getJSONObject("content_descriptors").getJSONArray("ids").put(4);check(Metadata.steamWork("2392500",steam).cover.isEmpty(),"Steam mature content filter");
  Game g=new Game(new JSONObject().put("title","Tên chỉnh").put("creator","Tác giả chỉnh").put("cover","custom.jpg").put("remoteCover","old.jpg"));
  Metadata.apply(g,w,false);
  check(g.title.equals("Tên chỉnh")&&g.creator.equals("Tác giả chỉnh")&&g.cover.equals("custom.jpg"),"preserve old metadata and cover");
  Metadata.apply(g,w,true,true);
  check(g.title.equals("Ever17")&&g.creator.equals("KID"),"explicit overwrite");
  Metadata.Work blank=new Metadata.Work();Metadata.apply(g,blank,false);check(!g.remoteCover.isEmpty(),"do not remove old cover");
  check(Metadata.seed(g,Metadata.DLSITE).equals(g.title),"unrelated ID not reused");
  System.out.println("MetadataTest: "+count+" assertions passed");
 }
}
