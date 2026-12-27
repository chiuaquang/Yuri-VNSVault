package android.os;
import java.io.File;
public final class Environment {
 public static final String DIRECTORY_DOWNLOADS="Download",DIRECTORY_DOCUMENTS="Documents";
 public static File downloads;
 public static boolean isExternalStorageManager(){return downloads!=null;}
 public static File getExternalStorageDirectory(){if(downloads==null)throw new UnsupportedOperationException();return downloads.getParentFile();}
 public static File getExternalStoragePublicDirectory(String path){if(downloads==null)throw new UnsupportedOperationException();return downloads;}
}
