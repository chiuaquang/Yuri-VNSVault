/*
 * Standard Tyrano dialogue/choice appearance. Styling lives in one Yuri
 * stylesheet, not in the game DOM or its serialized save state.
 */
(function(){
'use strict';
if(window.__YuriTyranoAppearance)return;
var assist=window.TsumigeyaAssist||{},config=assist.options||{},translationOn=!!(config.translation||config.liveTranslation)&&config.displayMode!=='original';
var previous='',style=null;
// Standard native text only. Don't touch custom absolutely positioned ptext
// art, vertical Japanese layout, bitmap buttons, ruby glyphs, or controls.
var dialog='.message_inner:not(.vertical_text)>p:not(.vertical_text)>span:not(.icon):not(.button_graphic),.message_inner:not(.vertical_text)>p:not(.vertical_text) .current_span:not(.icon):not(.button_graphic)';
var choices='.glink_button:not(.button_graphic):not(.icon),.chara_name_area:not(.icon)';
var all=':is('+dialog+','+choices+')';
function clamp(v,lo,hi,fallback){v=Number(v);return Number.isFinite(v)?Math.max(lo,Math.min(hi,v)):fallback;}
function cssFor(c,enabled){
 if(!c.tyranoAppearanceExplicit&&!c.selectedFont&&!enabled)return '';
 var scale=clamp(c.fontScale,.5,1,.92),width=clamp(c.wrapWidth,.5,1,1),wrap=c.wordWrap===true;
 var rules=[],url=typeof c.tyranoFontUrl==='string'?c.tyranoFontUrl:'';
 if(c.selectedFont&&/^\/__yuri_assist__\/tyrano-font\/[a-f0-9-]{36}$/.test(url)){
  // Unique family per immutable session revision avoids a stale browser font
  // cache when users switch between two fonts during the game.
  var family='YuriTyrano-'+url.slice(url.lastIndexOf('/')+1);
  rules.push('@font-face{font-family:'+family+';src:url("'+url+'");font-display:swap;}');
  rules.push(all+'{font-family:'+family+',sans-serif !important;}');
 }
 if(scale<1){
  // Tyrano v4-v6 explicitly sets integer "font-size:Npx" on its message
  // span and glink. Match the native inline declaration, never replace it.
  // Stylesheets stay outside the serialized DOM and undo instantly.
  for(var size=8;size<=160;size++){
   var actual=Math.max(8,Math.round(size*scale));
   rules.push(all+':is([style*="font-size: '+size+'px"],[style*="font-size:'+size+'px"]){font-size:'+actual+'px !important;}');
  }
  rules.push(':is('+dialog+'){line-height:1.26 !important;}');
 }
 if(wrap){
  // Limit text to the actual native inner box; do not resize/position the
  // outer message layer or button hitboxes. Normal word breaks keep accents.
  var box='.message_inner:not(.vertical_text)>p:not(.vertical_text)';
  rules.push(box+'{box-sizing:border-box;max-width:'+Math.round(width*100)+'% !important;white-space:normal !important;overflow-wrap:anywhere !important;word-break:normal !important;}');
  rules.push(':is('+dialog+'){white-space:normal !important;overflow-wrap:anywhere !important;word-break:normal !important;}');
 }
 return rules.join('\n');
}
function refresh(){
 if(typeof document==='undefined'||!document.head)return false;
 var css=cssFor(config,translationOn);
 if(css===previous&&style&&style.isConnected)return true;
 if(!style||!style.isConnected){
  style=document.getElementById('yuri-tyrano-appearance');
  if(!style){style=document.createElement('style');style.id='yuri-tyrano-appearance';document.head.appendChild(style);}
 }
 style.textContent=css;previous=css;return true;
}
window.__YuriTyranoAppearance={
 apply:function(next){if(!next||typeof next!=='object')return false;config=Object.assign({},config,next);if('translation' in next||'liveTranslation' in next)translationOn=!!(config.translation||config.liveTranslation)&&config.displayMode!=='original';return refresh();},
 setTranslationActive:function(enabled){translationOn=!!enabled;return refresh();}
};
refresh();
})();
