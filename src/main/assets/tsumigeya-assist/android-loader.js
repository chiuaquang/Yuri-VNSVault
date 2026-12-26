(function(){'use strict';if(window.TsumigeyaAssist)return;const base='/__yuri_assist__/';const assist=window.TsumigeyaAssist={base:base,errors:[],options:{},version:1};assist.read=function(n){const x=new XMLHttpRequest();x.open('GET',base+n,false);x.send();if(x.status!==200)throw Error('Không thể đọc '+n);return JSON.parse(x.responseText)};
function load(n){const x=new XMLHttpRequest();x.open('GET',base+n,false);x.send();if(x.status!==200)throw Error('Không thể tải '+n);const s=document.createElement('script');s.textContent=x.responseText;document.head.appendChild(s)};
const sent=new Set(),sending=new Set();
window.TsumigeyaIOSBridge={syncMissing:function(lines,cb){
 const todo=Array.from(new Set(lines)).filter(t=>typeof t==="string"&&t.length<=4096&&!sent.has(t)&&!sending.has(t));
 const uploads=[];
 for(let i=0;i<todo.length;i+=100){const block=todo.slice(i,i+100);block.forEach(t=>sending.add(t));uploads.push(fetch('/__lx__/capture',{method:'POST',headers:{'Content-Type':'application/json','X-Tsumigeya-Token':window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({texts:block})}).then(r=>{if(r.ok)block.forEach(t=>sent.add(t));}).catch(()=>{}).finally(()=>block.forEach(t=>sending.delete(t))));}
 Promise.all(uploads).then(()=>fetch(base+'translations.json')).then(r=>r.json()).then(cb||function(){}).catch(()=>{});
}};
assist.enableTranslation=function(mode){try{
 const options=assist.read('config.json');assist.options=options;
 const e=options.engine;if(e!=='TyranoScript'&&!e.startsWith('RPG Maker M'))return false;
 if(!assist.translate){load(e==='TyranoScript'?'tyrano-translation.js':'translation.js');}
 if(!assist.translate)return false;
 if(assist.replaceDictionary)assist.replaceDictionary(assist.read('translations.json'));
 if(assist.setDisplayMode)assist.setDisplayMode(mode||options.displayMode||'translated');
 return true;
 }catch(e){assist.errors.push(String(e));return false;}
};
// Small revision poll; pull the full translation dictionary only when it changes.
let revision=null,refreshing=false;
setInterval(function(){if(refreshing||!String(assist.options.engine||'').startsWith('RPG Maker M'))return;refreshing=true;
 fetch(base+'dictionary-state.json',{cache:'no-store'}).then(r=>r.json()).then(st=>{
  if(!st.enabled)return;
  if(!assist.translate){if(!st.auto)return;assist.enableTranslation("translated");}
  if(st.revision===revision)return;
  return fetch(base+'translations.json',{cache:'no-store'}).then(r=>r.json()).then(next=>{if(assist.replaceDictionary)assist.replaceDictionary(next);revision=st.revision;});
 }).catch(()=>{}).finally(()=>refreshing=false);
},2500);
try{assist.options=assist.read('config.json');const e=assist.options.engine;if(assist.options.translation||assist.options.liveTranslation)assist.enableTranslation(assist.options.liveTranslation?"translated":assist.options.displayMode);if(e==='TyranoScript'){if(assist.options.cheats){load('tyrano-cheats.js');load('tyrano-panel.js')}}else if(e==='HTML5'){if(assist.options.cheats){load('web-cheats.js');load('web-panel.js')}}else{if(assist.options.cheats){load('cheats.js');load('panel.js')}}}catch(e){assist.errors.push(String(e));console.warn('[Yuri]',e)}
})();
