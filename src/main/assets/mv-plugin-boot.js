// Register before main.js. MV/MZ's PluginManager appends scripts dynamically
// (async=false), and these may finish after parser-injected assist scripts.
// The window load event waits for them. Registering here, before the game's
// onload handler, lets Yuri wrap the FINAL plugin methods before Scene_Boot.
(function(){
'use strict';
if(window.__YuriAfterMvPlugins)return;
var pending=[],ready=false;
window.__YuriAfterMvPlugins=function(task){if(ready)task();else pending.push(task);};
function loaded(event){
 if(event.target!==document&&event.target!==window)return;
 window.removeEventListener('load',loaded,true);
 ready=true;
 var tasks=pending;pending=[];
 tasks.forEach(function(task){try{task();}catch(e){console.warn('[Yuri] MV assist boot',e);}});
}
window.addEventListener('load',loaded,true);
})();
