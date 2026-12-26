package yuri.vnsvault.shared;
/** Stable choice IDs shared by Android launcher and native Ren'Py companion. */
public final class LiveChoices {
 public static final String[] IDS={"index9","index2","index35","mlkit","google","ai","cloud","deepl","deeplx"};
 public static final String[] LABELS={"Index-Translate 9B (khuyên dùng)","Index-Translate 2B","Index-Translate 35B-A3B","Google ML Kit (offline)","Google Free (thử nghiệm)","AI / LLM (Models)","Google Cloud Translation","DeepL API","DeepLX"};
 private LiveChoices(){}
 public static boolean valid(String id){for(String x:IDS)if(x.equals(id))return true;return false;}
 public static String normalize(String id){return valid(id)?id:"mlkit";}
 public static int index(String id){for(int j=0;j<IDS.length;j++)if(IDS[j].equals(id))return j;return 3;}
 public static String label(String id){return LABELS[index(id)];}
 public static boolean online(String id){return valid(id)&&!"mlkit".equals(id);}
 public static String provider(String id){return id!=null&&id.startsWith("index")?"index":normalize(id);}
 public static boolean configuredService(String id){return "ai".equals(id)||"cloud".equals(id)||"deepl".equals(id)||"deeplx".equals(id);}
 public static String model(String id){return "index2".equals(id)?"Index-Translate-2B":"index35".equals(id)?"Index-Translate-35B-A3B":"Index-Translate-9B";}
}
