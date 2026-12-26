package yuri.vnsvault.renpy;
import java.text.Normalizer;
import java.util.*;
import org.json.*;

/** Presentation-only categorization of known, real engine variables. Never creates a cheat target. */
final class TrainerCatalog {
 static final String ALL="all", MONEY="money", ITEMS="items", RELATION="relation", STATS="stats",
   PROGRESS="progress", LOCKED="locked", OTHER="other";
 static final String[] IDS={ALL,MONEY,ITEMS,RELATION,STATS,PROGRESS,LOCKED,OTHER};
 static final String[] LABELS={"Tất cả","Tiền","Vật phẩm","Thiện cảm","Chỉ số","Tiến độ","Đã khóa","Biến khác"};
 private static final Set<String> MONEY_WORDS=words("gold cash money coin coins wallet currency credits credit dollar dollars gems gem bank balance savings yen euro rupee rupees funds income tien vang ruby rubies");
 private static final Set<String> ITEM_WORDS=words("inventory item items inv bag backpack stock supplies consumables equipment potion potions materials loot warehouse storage weapons armour armor items_owned owned_items vatpham");
 private static final Set<String> ITEM_CONTAINERS=words("inventory items inv bag backpack stock supplies consumables equipment materials loot warehouse storage weapons resources possessions counts quantities itemcounts");
 private static final Set<String> ITEM_MATERIAL=words("potion potions herb herbs wood stone food water medicine ammo ammunition resource resources ticket tickets key keys gift gifts");
 private static final Set<String> REL_WORDS=words("aff affections affection relationship relationships relation relations love romance favor favour friendship trust loyalty liking like hearts heart bond fondness intimacy reputation attraction affectionpoints likability respect thiencam quanhe");
 private static final Set<String> STAT_WORDS=words("hp mp sp ep ap xp exp health hitpoints mana magic energy stamina hunger thirst fatigue sleep strength str dexterity dex intelligence int agility agi vitality vit charisma luck defense defence armor attack atk speed level rank experience skill skills score points power endurance stat stats attribute attributes chiso");
 private static final Set<String> PROGRESS_WORDS=words("day days week weeks month months hour hours minute minutes chapter chapters route quest quests mission missions progression progress unlocked unlock flag flags event events scene scenes stage step completed achievement achievements");
 private static final Set<String> UI_WORDS=words("screen widget button textbox label text font color colour texture image width height alpha opacity selected selection select scroll position xoffset yoffset xpos ypos padding margin index cursor page visible visibility animation icon tooltip");
 private static final Set<String> COUNT_WORDS=words("count counts quantity quantities qty amount stack stacks owned possession have number num total");
 private static final Set<String> IDENT_WORDS=words("id ids identifier type name title description icon price cost value pricelevel");

 static Set<String> words(String s){return new HashSet<>(Arrays.asList(s.split(" +")));}
 static String normalize(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFD).replaceAll("\\p{M}+","").replace('đ','d').replace('Đ','D').toLowerCase(Locale.ROOT);}
 static String[] tokens(String raw){
  return normalize(raw.replaceAll("([a-z0-9])([A-Z])","$1 $2").replaceAll("([A-Z])([A-Z][a-z])","$1 $2")).split("[^\\p{L}\\p{N}]+");
 }
 static boolean has(String[] tokens,Set<String> flags){for(String t:tokens)if(flags.contains(t))return true;return false;}
 static boolean num(JSONObject r){String type=r.optString("type");return "integer".equals(type)||"number".equals(type);}
 static String label(String category){for(int i=0;i<IDS.length;i++)if(IDS[i].equals(category))return LABELS[i];return category;}
 /** Structured IDs supply raw field names, not display-only hints; legacy snapshots fall back to name. */
 static String rawPath(JSONObject row){
  try{JSONArray path=new JSONArray(row.optString("key"));StringBuilder out=new StringBuilder();for(int i=0;i<path.length();i++){
    Object part=path.get(i);if(part instanceof JSONArray){JSONArray step=(JSONArray)part;if(step.length()>=2)out.append(' ').append(step.optString(1));}
    else if(i>0)out.append(' ').append(String.valueOf(part));
   }String raw=out.toString().trim();if(!raw.isEmpty())return raw;
  }catch(Exception ignored){}
  return row.optString("name");
 }
 static String leaf(JSONObject row){
  try{JSONArray path=new JSONArray(row.optString("key"));Object last=path.get(path.length()-1);if(last instanceof JSONArray)return ((JSONArray)last).optString(1);if(last!=null)return String.valueOf(last);}catch(Exception ignored){}
  String name=row.optString("name");String[] parts=name.split("[.\\[\\]]+");return parts.length==0?name:parts[parts.length-1];
 }
 private static boolean directInventoryEntry(JSONObject row){
  try{JSONArray p=new JSONArray(row.optString("key"));if(p.length()<2)return false;JSONArray leaf=p.optJSONArray(p.length()-1),parent=p.optJSONArray(p.length()-2);
   if(leaf!=null&&parent!=null&&("dict".equals(leaf.optString(0))&&has(tokens(parent.optString(1)),ITEM_CONTAINERS)||"list".equals(leaf.optString(0))&&has(tokens(parent.optString(1)),COUNT_WORDS)))return true;
   // v0.2.17 shallow legacy snapshot ["dict","inventory","Potion"]
   if(p.length()==3&&"dict".equals(p.optString(0)))return has(tokens(p.optString(1)),ITEM_CONTAINERS);
  }catch(Exception ignored){}return false;
 }
 static String category(JSONObject row){
  String raw=rawPath(row),end=leaf(row);
  String[] all=tokens(raw),last=tokens(end);
  boolean numeric=num(row),bool="boolean".equals(row.optString("type"));
  if(!numeric&&!bool)return OTHER;
  // Do not infer any cheat semantics from UI/layout coordinates or IDs.
  if(has(last,UI_WORDS)||has(last,IDENT_WORDS)&&!has(last,COUNT_WORDS))return OTHER;
  if(numeric&&has(last,MONEY_WORDS))return MONEY;
  if(has(last,REL_WORDS))return RELATION;
  if(numeric&&has(last,STAT_WORDS)&&!has(all,ITEM_CONTAINERS))return STATS;
  boolean itemContext=has(all,ITEM_WORDS)||has(last,ITEM_MATERIAL);
  if(itemContext&&(directInventoryEntry(row)||has(last,COUNT_WORDS)||has(last,ITEM_MATERIAL))){
   // Existing map/list entries or explicit count/ownership fields only.
   // Nested item metadata (price, heal effect, weight, durability) isn't a quantity.
   return ITEMS;
  }
  if(itemContext)return OTHER;
  if(numeric&&has(all,MONEY_WORDS))return MONEY;
  if(has(all,REL_WORDS))return RELATION;
  if(numeric&&has(all,STAT_WORDS))return STATS;
  if(has(all,PROGRESS_WORDS))return PROGRESS;
  return OTHER;
 }
 static List<JSONObject> filter(JSONArray rows,String category,String query,int max){
  ArrayList<JSONObject> out=new ArrayList<>();String q=normalize(query).trim();if(rows==null||max<=0)return out;
  for(int i=0;i<rows.length();i++){
   JSONObject row=rows.optJSONObject(i);if(row==null||!matches(row,category))continue;
   String hay=normalize(row.optString("name")+" "+rawPath(row)+" "+row.optString("value")+" "+label(category(row))+" "+friendly(row));
   if(!q.isEmpty()&&!hay.contains(q))continue;
   out.add(row);if(out.size()>=max)break;
  }return out;
 }
 static boolean matches(JSONObject row,String cat){return ALL.equals(cat)||LOCKED.equals(cat)&&row.optBoolean("locked")||cat.equals(category(row));}
 static int count(JSONArray rows,String category){int n=0;if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r!=null&&matches(r,category))n++;}return n;}
 static String friendly(JSONObject row){
  String raw=rawPath(row),leaf=leaf(row),cat=category(row);String[] t=tokens(leaf);
  if(MONEY.equals(cat)){if(has(t,words("gold vang")))return "Vàng";if(has(t,words("gem gems ruby rubies")))return "Đá quý";if(has(t,words("coin coins")))return "Xu";return "Tiền / số dư";}
  if(RELATION.equals(cat))return "Thiện cảm / quan hệ";
  if(STATS.equals(cat)){
   if(has(t,words("hp health hitpoints")))return "Máu / HP";if(has(t,words("mp mana magic")))return "Mana / MP";
   if(has(t,words("xp exp experience")))return "Kinh nghiệm";if(has(t,words("level rank")))return "Cấp độ";
   if(has(t,words("stamina energy")))return "Thể lực";if(has(t,words("atk attack strength str power")))return "Sức mạnh";
   if(has(t,words("def defense defence armor")))return "Phòng thủ";return "Chỉ số";
  }
  if(ITEMS.equals(cat))return "boolean".equals(row.optString("type"))?"Cờ vật phẩm":"Số lượng vật phẩm";
  if(PROGRESS.equals(cat))return "Biến tiến độ";
  return leaf.isEmpty()?raw:leaf;
 }
 static long[] increments(String cat){return MONEY.equals(cat)?new long[]{10,100,1000}:RELATION.equals(cat)?new long[]{1,5,10}:new long[]{1,10,100};}
 private TrainerCatalog(){}
}
