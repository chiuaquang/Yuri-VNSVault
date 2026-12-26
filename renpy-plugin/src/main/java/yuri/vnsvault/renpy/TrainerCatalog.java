package yuri.vnsvault.renpy;
import java.text.Normalizer;
import java.util.*;
import org.json.*;

/** Presentation-only categorization of known, real engine variables. Never creates a cheat target. */
final class TrainerCatalog {
 static final String ALL="all", MONEY="money", ITEMS="items", RELATION="relation", STATS="stats",
   PROGRESS="progress", LOCKED="locked", OTHER="other";
 static final String[] IDS={ALL,MONEY,ITEMS,RELATION,STATS,PROGRESS,LOCKED};
 static final String[] LABELS={"Tất cả","Tiền","Vật phẩm","Thiện cảm","Chỉ số","Tiến độ","Đã khóa"};
 private static final Set<String> MONEY_WORDS=words("gold cash money coin coins wallet currency credits credit dollar dollars gems gem bank balance savings yen euro rupee rupees funds income tien vang ruby rubies");
 private static final Set<String> ITEM_WORDS=words("inventory item items inv bag backpack stock supplies consumables equipment potion potions materials loot warehouse storage weapons armour armor items_owned owned_items vatpham");
 private static final Set<String> ITEM_CONTAINERS=words("inventory items inv bag backpack stock supplies consumables equipment materials loot warehouse storage weapons resources possessions counts quantities itemcounts");
 private static final Set<String> ITEM_MATERIAL=words("potion potions herb herbs wood stone food water medicine ammo ammunition resource resources ticket tickets key keys gift gifts");
 private static final Set<String> REL_WORDS=words("aff affections affection relationship relationships relation relations love romance favor favour friendship trust loyalty liking like hearts heart bond fondness intimacy reputation attraction affectionpoints likability respect thiencam quanhe");
 private static final Set<String> STAT_WORDS=words("hp mp sp ep ap xp exp health hitpoints mana magic energy stamina hunger thirst fatigue sleep strength str dexterity dex intelligence int agility agi vitality vit charisma luck courage defense defence armor attack atk speed level rank experience skill skills score points power endurance stat stats attribute attributes chiso");
 private static final Set<String> PROGRESS_WORDS=words("day days week weeks month months hour hours minute minutes chapter chapters route quest quests mission missions progression progress unlocked unlock flag flags event events scene scenes stage step completed complete achievement achievements");
 private static final Set<String> UI_WORDS=words("screen widget button textbox label text font color colour texture image width height alpha opacity selected selection select scroll position xoffset yoffset xpos ypos padding margin index cursor page visible visibility animation icon tooltip");
 private static final Set<String> COUNT_WORDS=words("count counts quantity quantities qty amount stack stacks owned possession have number num total");
 private static final Set<String> IDENT_WORDS=words("id ids identifier type name title description icon price cost pricelevel");
 private static final Set<String> INTERNAL=words("renpy config persistent preferences gui mainmenu mouse overlay style build layout theme im audio sound music python script code function callable callback callbacks file filename filepath path paths package module modules import imports debug developer class classes cache screen screens widget widgets text font image sprite animation cursor color colour coordinate coordinates keyboard input save saves menu menuitem log version traceback eventhandler registry descriptor descriptors temp");
 private static final Set<String> SAFE_FLAGS=words("completed complete unlocked owned have possession");
 private static final Set<String> SAFE_CONTEXT=words("player hero character characters npc npcs girl girls boy boys party actor actors stats attributes relationships relations relationship relation inventory item items bag backpack wallet bank quest quests mission missions progress achievement achievements");
 private static final Set<String> ITEM_META=words("price cost weight durability healing heal effect effects damage attack defense description rarity cooldown speed");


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
 static boolean allowed(JSONObject row){return !OTHER.equals(category(row));}
 static String category(JSONObject row){
  String raw=rawPath(row),end=leaf(row);String[] all=tokens(raw),last=tokens(end);
  boolean numeric=num(row),bool="boolean".equals(row.optString("type"));
  Object value=row.opt("value");
  if(numeric){if(!(value instanceof Number)||!Double.isFinite(((Number)value).doubleValue())||Math.abs(((Number)value).doubleValue())>1e12)return OTHER;if("integer".equals(row.optString("type"))&&((Number)value).doubleValue()!=Math.rint(((Number)value).doubleValue()))return OTHER;}
  else if(!bool||!(value instanceof Boolean))return OTHER;
  if(!validPath(row)||has(all,INTERNAL)||has(all,UI_WORDS)||has(last,IDENT_WORDS)&&!has(last,COUNT_WORDS))return OTHER;
  boolean itemContext=has(all,ITEM_CONTAINERS)||has(last,ITEM_MATERIAL)||has(all,ITEM_WORDS)&&!has(last,STAT_WORDS);
  if(itemContext){
   if(has(last,ITEM_META))return OTHER;
   if(directInventoryEntry(row)||has(last,COUNT_WORDS)||has(last,ITEM_MATERIAL)||bool&&has(last,SAFE_FLAGS))return ITEMS;
   return OTHER;
  }
  if(numeric&&(has(last,MONEY_WORDS)||has(last,COUNT_WORDS)&&has(all,MONEY_WORDS)))return MONEY;
  if(numeric&&(has(last,REL_WORDS)||directNamedMap(row,REL_WORDS)))return RELATION;
  if(numeric&&has(last,STAT_WORDS))return STATS;
  if(bool&&has(last,SAFE_FLAGS)&&has(all,PROGRESS_WORDS))return PROGRESS;
  return OTHER;
 }
 private static boolean validPath(JSONObject row){
  try{JSONArray p=new JSONArray(row.optString("key"));if(p.length()<1||p.length()>4)return false;
   for(int i=0;i<p.length();i++){JSONArray step=p.optJSONArray(i);if(step==null||step.length()!=2)return false;String k=step.optString(0),name=step.optString(1);
    if(i==0&&!"store".equals(k)||i>0&&!("dict".equals(k)||"list".equals(k)||"object".equals(k)))return false;
    if("list".equals(k)){if(!(step.opt(1) instanceof Number)||step.optLong(1,-1)<0||step.optLong(1,-1)>1000000000000L)return false;}
    else if(name.isEmpty()||name.startsWith("_")||name.length()>200||name.indexOf('\n')>=0||name.indexOf('\r')>=0)return false;
    if(("store".equals(k)||"object".equals(k))&&!name.matches("[A-Za-z][A-Za-z0-9_]*"))return false;
   }return true;
  }catch(Exception e){return false;}
 }
 private static boolean directNamedMap(JSONObject row,Set<String> words){
  try{JSONArray p=new JSONArray(row.optString("key"));if(p.length()<2)return false;JSONArray leaf=p.getJSONArray(p.length()-1),parent=p.getJSONArray(p.length()-2);return "dict".equals(leaf.optString(0))&&has(tokens(parent.optString(1)),words);}catch(Exception e){return false;}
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
 static boolean matches(JSONObject row,String cat){return allowed(row)&&(ALL.equals(cat)||LOCKED.equals(cat)&&row.optBoolean("locked")||cat.equals(category(row)));}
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
 static String displayLabel(JSONObject row){
  String friendly=friendly(row),cat=category(row),hint="";
  String raw=row.optString("name");
  if(ITEMS.equals(cat)){java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\(([^()]{1,80})\\)").matcher(raw);while(m.find())hint=m.group(1);}
  if(hint.isEmpty())try{
   JSONArray p=new JSONArray(row.optString("key"));
   for(int n=p.length()-1;n>=0;n--){JSONArray step=p.getJSONArray(n);String part=step.optString(1);String[] tok=tokens(part);
    if("list".equals(step.optString(0)))continue;
    if(ITEMS.equals(cat)&&"dict".equals(step.optString(0))) {hint=part;break;}
    if(n==p.length()-1){String words=part.replaceAll("([a-z0-9])([A-Z])","$1 $2").replaceAll("[_-]+"," ");ArrayList<String> extra=new ArrayList<>();for(String x:words.split(" +")){String[] t=tokens(x);if(!has(t,MONEY_WORDS)&&!has(t,REL_WORDS)&&!has(t,STAT_WORDS)&&!has(t,ITEM_WORDS)&&!has(t,COUNT_WORDS)&&!has(t,SAFE_FLAGS)&&!has(t,PROGRESS_WORDS)&&!has(t,SAFE_CONTEXT))extra.add(x);}hint=String.join(" ",extra);if(!hint.isEmpty())break;}
    else if(!has(tok,SAFE_CONTEXT)&&!has(tok,ITEM_WORDS)&&!has(tok,MONEY_WORDS)&&!has(tok,REL_WORDS)){hint=part;break;}
   }
  }catch(Exception ignored){}
  hint=hint.replaceAll("([a-z0-9])([A-Z])","$1 $2").replaceAll("[^\\p{L}\\p{N} -]"," ").replaceAll(" +"," ").trim();
  if(hint.length()>45)hint=hint.substring(0,45).trim();
  if(hint.isEmpty())return friendly;
  hint=hint.substring(0,1).toUpperCase(Locale.ROOT)+hint.substring(1);
  return friendly+" · "+hint;
 }
 static long[] increments(String cat){return MONEY.equals(cat)?new long[]{10,100,1000}:RELATION.equals(cat)?new long[]{1,5,10}:new long[]{1,10,100};}
 private TrainerCatalog(){}
}
