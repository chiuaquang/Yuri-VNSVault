package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Append-only, app-private chat history. No API credentials, files, or save data are stored. */
final class YuriChatHistory {
 static final int PAGE=50;
 static final class Message {
  final String who,text,quote;final boolean memory;
  Message(String who,String text,String quote,boolean memory){this.who=who;this.text=text;this.quote=quote;this.memory=memory;}
 }
 static final class Page {
  final List<Message> rows,recentChat;final int before,total;
  Page(List<Message> rows,List<Message> recentChat,int before,int total){this.rows=rows;this.recentChat=recentChat;this.before=before;this.total=total;}
 }
 static File file(File root,String gameId)throws IOException {
  String id=gameId==null?"global":"game-"+gameId;
  if(!id.matches("[A-Za-z0-9_-]{1,110}"))throw new IOException("ID hội thoại không hợp lệ");
  File dir=new File(root,"yuri-chat-history");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục hội thoại");
  if(!dir.getCanonicalFile().getParentFile().equals(root.getCanonicalFile()))throw new IOException("Thư mục hội thoại không hợp lệ");
  File path=new File(dir,id+".jsonl");
  if(!path.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()))throw new IOException("Tệp hội thoại không hợp lệ");
  return path;
 }
 static synchronized void append(File file,Message message)throws Exception {
  if(!"Bạn".equals(message.who)&&!"Yuri".equals(message.who))throw new IOException("Người gửi không hợp lệ");
  String line=new JSONObject().put("who",message.who).put("text",YuriChatProtocol.bounded(message.text,YuriChatProtocol.MAX_INPUT)).put("quote",YuriChatProtocol.bounded(message.quote,YuriChatProtocol.MAX_REPLY_QUOTE)).put("memory",message.memory).toString()+"\n";
  try(FileOutputStream out=new FileOutputStream(file,true)){out.write(line.getBytes(StandardCharsets.UTF_8));out.flush();}
 }
 static synchronized Page read(File file,int before)throws IOException {
  Deque<Message> displayed=new ArrayDeque<>(),context=new ArrayDeque<>();int total=0;
  if(file.isFile())try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8))){
   String line;while((line=in.readLine())!=null){if(line.length()>100000)continue;
    try{JSONObject row=new JSONObject(line);String who=row.getString("who");if(!"Bạn".equals(who)&&!"Yuri".equals(who))continue;
     Message item=new Message(who,YuriChatProtocol.bounded(row.getString("text"),YuriChatProtocol.MAX_INPUT),YuriChatProtocol.bounded(row.optString("quote"),YuriChatProtocol.MAX_REPLY_QUOTE),row.optBoolean("memory"));
     if(before<0||total<before){displayed.addLast(item);while(displayed.size()>PAGE)displayed.removeFirst();}
     if(item.memory){context.addLast(item);while(context.size()>YuriChatProtocol.MAX_HISTORY)context.removeFirst();}
     total++;
    }catch(Exception ignored){/* an incomplete last line does not discard prior history */}
   }
  }
  int stop=before<0?total:Math.min(before,total);return new Page(new ArrayList<>(displayed),new ArrayList<>(context),Math.max(0,stop-displayed.size()),total);
 }
 private YuriChatHistory(){}
}
