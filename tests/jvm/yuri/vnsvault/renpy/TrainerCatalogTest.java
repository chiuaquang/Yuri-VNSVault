package yuri.vnsvault.renpy;
import org.json.*;
public final class TrainerCatalogTest {
 static int count;
 static void ok(boolean p,String s){if(!p)throw new AssertionError(s);System.out.println("PASS "+s);count++;}
 static JSONObject row(String type,Object value,String name,Object... terms)throws Exception{
  JSONArray path=new JSONArray();for(int i=0;i<terms.length;i+=2)path.put(new JSONArray().put(terms[i]).put(terms[i+1]));
  return new JSONObject().put("type",type).put("name",name).put("key",path.toString()).put("value",value);
 }
 public static void main(String[] args)throws Exception{
  JSONObject money=row("integer",120,"playerGold","store","playerGold");
  ok(TrainerCatalog.MONEY.equals(TrainerCatalog.category(money))&&TrainerCatalog.friendly(money).equals("Vàng"),"Camel-case money names");
  JSONObject bank=row("number",43.5,"wallet.balance","store","wallet","object","balance");
  ok(TrainerCatalog.MONEY.equals(TrainerCatalog.category(bank)),"Nested wallet balance");
  JSONObject item=row("integer",2,"player.inventory[Potion]","store","player","object","inventory","dict","Potion");
  JSONObject countItem=row("integer",5,"bag[0] (Potion).count","store","bag","list",0,"object","count");
  ok(TrainerCatalog.ITEMS.equals(TrainerCatalog.category(item))&&TrainerCatalog.ITEMS.equals(TrainerCatalog.category(countItem)),"Real inventory values and explicit nested count");
  JSONObject itemPrice=row("integer",50,"inventory[Potion].price","store","inventory","dict","Potion","object","price");
  JSONObject itemHealing=row("integer",5,"inventory[Potion].healing","store","inventory","dict","Potion","object","healing");
  ok(TrainerCatalog.OTHER.equals(TrainerCatalog.category(itemPrice))&&TrainerCatalog.OTHER.equals(TrainerCatalog.category(itemHealing)),"No fake count from item metadata");
  JSONObject itemId=row("integer",12,"inventory[0]","store","inventory","list",0);
  JSONObject armour=row("integer",30,"hero.armor","store","hero","object","armor");
  ok(TrainerCatalog.OTHER.equals(TrainerCatalog.category(itemId))&&TrainerCatalog.STATS.equals(TrainerCatalog.category(armour)),"Inventory list IDs are not counts; real armour stat preserved");
  JSONObject affection=row("integer",7,"characters[Alice].affection","store","characters","dict","Alice","object","affection");
  JSONObject relation=row("integer",8,"relationshipPoints","store","relationshipPoints");
  ok(TrainerCatalog.RELATION.equals(TrainerCatalog.category(affection))&&TrainerCatalog.RELATION.equals(TrainerCatalog.category(relation)),"Actual named relationship fields");
  JSONObject stat=row("integer",40,"hero.hp","store","hero","object","hp").put("locked",true);
  ok(TrainerCatalog.STATS.equals(TrainerCatalog.category(stat))&&TrainerCatalog.friendly(stat).equals("Máu / HP"),"Actual HP stats and locked state");
  JSONObject progress=row("boolean",false,"questCompleted","store","questCompleted");
  ok(TrainerCatalog.PROGRESS.equals(TrainerCatalog.category(progress)),"Quest progress flag");
  JSONObject ui=row("integer",4,"cashLabelWidth","store","cashLabelWidth");
  JSONObject unrelated=row("string","money","name","store","name");
  ok(TrainerCatalog.OTHER.equals(TrainerCatalog.category(ui))&&TrainerCatalog.OTHER.equals(TrainerCatalog.category(unrelated)),"String and UI metadata aren't numeric cheats");
  JSONArray rows=new JSONArray().put(money).put(bank).put(item).put(countItem).put(itemPrice).put(itemHealing).put(affection).put(relation).put(stat).put(progress).put(ui).put(unrelated);
  ok(TrainerCatalog.count(rows,TrainerCatalog.LOCKED)==1&&TrainerCatalog.count(rows,TrainerCatalog.ALL)==8,"Category and lock counts use real rows");
  ok(TrainerCatalog.filter(rows,TrainerCatalog.MONEY,"vang",10).get(0)==money,"Vietnamese accent-insensitive matching");
  ok(TrainerCatalog.filter(rows,TrainerCatalog.ITEMS,"Potion",10).size()==2,"Search actual inventory names");
  ok(TrainerCatalog.filter(rows,TrainerCatalog.RELATION,"Alice",10).size()==1,"Search character name");
  ok(TrainerCatalog.filter(rows,TrainerCatalog.ALL,"",3).size()==3&&TrainerCatalog.filter(rows,TrainerCatalog.STATS,"nonexistent",10).isEmpty(),"Search cap and empty results");
  JSONObject forbidden=row("integer",4,"script.gold","store","script","object","gold");
  JSONObject currencyUi=row("integer",4,"screen.player.gold","store","screen","object","player","object","gold");
  JSONObject arbitrary=row("integer",23,"counter","store","counter");
  ok(!TrainerCatalog.allowed(forbidden)&&!TrainerCatalog.allowed(currencyUi)&&!TrainerCatalog.allowed(arbitrary)&&!TrainerCatalog.allowed(unrelated),"Hide code, framework, arbitrary counters, strings");
  ok(TrainerCatalog.displayLabel(affection).contains("Alice")&&!TrainerCatalog.displayLabel(affection).contains("[")&&!TrainerCatalog.displayLabel(affection).contains("."),"Human-readable character name only");
  ok(TrainerCatalog.displayLabel(countItem).contains("Potion")&&!TrainerCatalog.displayLabel(countItem).contains("["),"Human-readable item hint without code");
  ok(!TrainerCatalog.allowed(row("integer",5,"gold","store","gold").put("value","bad")),"Reject incompatible snapshot types");
  ok(TrainerCatalog.increments(TrainerCatalog.MONEY)[2]==1000&&TrainerCatalog.increments(TrainerCatalog.RELATION)[1]==5,"Category-specific numeric increments");
  System.out.println("TOTAL TRAINER CATALOG PASS: "+count);
 }
}
