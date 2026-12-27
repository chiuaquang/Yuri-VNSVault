package yuri.vnsvault.vn;
import android.content.Context;
import android.webkit.WebView;
import com.hatkid.mkxpz.touch.VirtualPointerView;

/** WebView's CSS viewport receives mouse input from the shared persistent cursor. */
final class WebPointerView extends VirtualPointerView {
 WebPointerView(Context context,WebView web){super(context,(action,button,x,y)->emit(web,action,button,x,y));}
 static String script(int action,int button,float x,float y,int width,int height){
  if(width<=0||height<=0)return "";
  float fx=Math.max(0,Math.min(.9999f,x/width)),fy=Math.max(0,Math.min(.9999f,y/height));
  String type,pointerType="";
  switch(action){
   case MOVE:type="mousemove";pointerType="pointermove";break;
   case DOWN:type="mousedown";pointerType="pointerdown";break;
   case UP:type="mouseup";pointerType="pointerup";break;
   case CLICK:type=button==MIDDLE?"auxclick":"click";break;
   case CONTEXT_MENU:type="contextmenu";break;
   default:return "";
  }
  int domButton=button==RIGHT?2:button==MIDDLE?1:0,buttons=(action==UP||action==CLICK||action==CONTEXT_MENU)?0:button;
  if(action==MOVE)domButton=0; // movement never means a new button press
  return "(function(){var x=innerWidth*"+fx+",y=innerHeight*"+fy+",t=document.elementFromPoint(x,y)||document.body;"
   +"while(t&&t.shadowRoot&&t.shadowRoot.elementFromPoint){var q=t.shadowRoot.elementFromPoint(x,y);if(!q||q===t)break;t=q;}"
   +"if(!t)return;var data={view:window,bubbles:true,cancelable:true,composed:true,clientX:x,clientY:y,button:"+domButton+",buttons:"+buttons+",detail:"+(action==CLICK?1:0)+"};"
   +(!pointerType.isEmpty()?"if(window.PointerEvent){try{t.dispatchEvent(new PointerEvent('"+pointerType+"',Object.assign({},data,{pointerId:1,pointerType:'mouse',isPrimary:true,button:"+(action==MOVE?-1:domButton)+"})));}catch(e){}}":"")
   +"t.dispatchEvent(new MouseEvent('"+type+"',data));})()";
 }
 private static void emit(WebView web,int action,int button,float x,float y){
  String js=script(action,button,x,y,web.getWidth(),web.getHeight());
  if(!js.isEmpty())web.evaluateJavascript(js,null);
 }
}
