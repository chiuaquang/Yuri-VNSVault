package yuri.vnsvault.shared;

import java.io.*;
import java.util.*;

/** Read every version from the build's packaged Ver.md, without network access. */
public final class ReleaseHistory {
 private ReleaseHistory(){}
 public static final class Entry {
  public final String version,title,subtitle,details;
  Entry(String header,String text){
   title=header;
   int split=header.indexOf(' ');
   version=(split<0?header:header.substring(0,split)).replaceFirst("^v","");
   String rest=split<0?"":header.substring(split+1).trim();
   subtitle=rest.replaceFirst("^[—–-]\\s*","");
   details=text.trim();
  }
 }
 public static List<Entry> read(Reader input)throws IOException{
  ArrayList<Entry> entries=new ArrayList<>();
  BufferedReader reader=input instanceof BufferedReader?(BufferedReader)input:new BufferedReader(input);
  String header=null;StringBuilder details=new StringBuilder();String line;
  while((line=reader.readLine())!=null){
   if(line.startsWith("## ")){
    if(header!=null)entries.add(new Entry(header,details.toString()));
    header=line.substring(3).trim();details.setLength(0);
   }else if(header!=null){
    // Display Markdown headings and bullets as normal text in a native UI.
    if(line.startsWith("### "))line=line.substring(4);
    else if(line.startsWith("- "))line="• "+line.substring(2);
    details.append(line).append('\n');
   }
  }
  if(header!=null)entries.add(new Entry(header,details.toString()));
  return Collections.unmodifiableList(entries);
 }
}
