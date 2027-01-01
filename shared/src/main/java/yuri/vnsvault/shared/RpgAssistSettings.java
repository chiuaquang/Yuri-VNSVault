package yuri.vnsvault.shared;

import android.content.SharedPreferences;

/** Keep the common RPG help panel wired to each runtime's existing preferences. */
public final class RpgAssistSettings {
 private RpgAssistSettings(){}
 public static boolean live(SharedPreferences p,String id,boolean rgss){
  return !LiveChoices.retired(p.getString(id+(rgss?"-rgss-live-choice":"-live-provider"),""))&&p.getBoolean(id+(rgss?"-rgss-live":"-live"),false);
 }
 public static String choice(SharedPreferences p,String id,boolean rgss,String defaultChoice){
  String fallback=LiveChoices.normalize(defaultChoice);
  if(rgss)return LiveChoices.normalize(p.getString(id+"-rgss-live-choice",fallback));
  // MV/MZ stored provider + model long before the common help panel.
  // Recover the selected Index size as well as the standalone provider IDs.
  String provider=p.getString(id+"-live-provider",LiveChoices.provider(fallback));
  String model=p.getString(id+"-live-model",LiveChoices.model(fallback));
  for(String value:LiveChoices.IDS){
   if(!LiveChoices.provider(value).equals(provider))continue;
   if(!"index".equals(provider)||LiveChoices.model(value).equals(model))return value;
  }
  return "index".equals(provider)?"index9":fallback;
 }
 /** Selecting a translation mode in-game must not leave the display on
  * the previously selected original-only view. An explicit bilingual view
  * remains available and is preserved. */
 public static String displayOnEnable(String saved){return "bilingual".equals(saved)?"bilingual":"translated";}
 public static void save(SharedPreferences p,String id,boolean rgss,boolean translate,boolean trainer,
                         boolean live,String selected,String display,boolean wrap,float font){
  stage(p.edit(),id,rgss,translate,trainer,live,selected,display,wrap,font).apply();
 }
 public static SharedPreferences.Editor stage(SharedPreferences.Editor editor,String id,boolean rgss,boolean translate,boolean trainer,
                         boolean live,String selected,String display,boolean wrap,float font){
  String choice=LiveChoices.normalize(selected);
  String mode="bilingual".equals(display)||"original".equals(display)?display:"translated";
  editor
      .putBoolean(id,translate||live)
      .putBoolean(id+"-trainer",trainer)
      .putBoolean(id+"-dictionary-only",!live)
      .putString(id+"-display",mode)
      .putBoolean(id+"-wrap",wrap)
      .putFloat(id+"-font",Math.max(.5f,Math.min(1f,font)));
  if(rgss){
   editor.putBoolean(id+"-rgss-live",live).putString(id+"-rgss-live-choice",choice);
  }else{
   editor.putBoolean(id+"-live",live)
       .putString(id+"-live-provider",LiveChoices.provider(choice))
       .putString(id+"-live-model",LiveChoices.model(choice));
  }
  return editor;
 }
}
