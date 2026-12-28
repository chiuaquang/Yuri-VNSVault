package android.content;
import java.util.*;
public class SharedPreferences {
 private final Map<String,Object> values=new HashMap<>();
 public synchronized boolean getBoolean(String key,boolean fallback){Object v=values.get(key);return v instanceof Boolean?(Boolean)v:fallback;}
 public synchronized int getInt(String k,int v){Object x=values.get(k);return x instanceof Integer?(Integer)x:v;}
 public synchronized long getLong(String k,long v){Object x=values.get(k);return x instanceof Long?(Long)x:v;}
 public synchronized float getFloat(String k,float v){Object x=values.get(k);return x instanceof Float?(Float)x:v;}
 public synchronized String getString(String k,String v){Object x=values.get(k);return x instanceof String?(String)x:v;}
 public synchronized Map<String,?> getAll(){return new HashMap<>(values);}
 public Editor edit(){return new Editor(this);}
 public static class Editor{
  private final SharedPreferences owner;private final Map<String,Object> changes=new HashMap<>();private final Set<String> removals=new HashSet<>();
  public Editor(){owner=null;}Editor(SharedPreferences owner){this.owner=owner;}
  public Editor putBoolean(String key,boolean v){changes.put(key,v);removals.remove(key);return this;}
  public Editor putInt(String key,int v){changes.put(key,v);removals.remove(key);return this;}
  public Editor putLong(String key,long v){changes.put(key,v);removals.remove(key);return this;}
  public Editor putFloat(String key,float v){changes.put(key,v);removals.remove(key);return this;}
  public Editor putString(String key,String v){changes.put(key,v);removals.remove(key);return this;}
  public Editor remove(String key){changes.remove(key);removals.add(key);return this;}
  public boolean commit(){if(owner!=null)synchronized(owner){for(String key:removals)owner.values.remove(key);owner.values.putAll(changes);}return true;}
  public void apply(){commit();}
 }
 public synchronized boolean contains(String key){return values.containsKey(key);}
}
