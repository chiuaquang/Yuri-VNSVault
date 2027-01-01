// Register before main.js. MV/MZ's PluginManager appends scripts dynamically
// (async=false), and these may finish after parser-injected assist scripts.
// The window load event waits for them. Registering here, before the game's
// onload handler, lets Yuri wrap the FINAL plugin methods before Scene_Boot.
(function(){
'use strict';
if(window.__YuriAfterMvPlugins)return;
var pending=[],ready=false;
// Optional desktop Steamworks integration has a documented unavailable branch.
// Supply only an explicit failed initialization, only while the identified
// optional plugin script is evaluating. Never emulate Steam accounts, ownership,
// cloud, achievements or success; other require calls remain unavailable.
var steamGetter=null,wrappedSetup=null,setupOwner=null,originalSetup=null,steamChecks=Object.create(null);
function optionalSteamSource(plugin){
 // Require the verified optional-init control flow as well as its manifest
 // marker. An unrelated Steam plugin or entitlement path is not adapted.
 try{
  var xhr=new XMLHttpRequest(),url=new URL('js/plugins/'+encodeURIComponent(plugin.name)+'.js',document.baseURI);
  if(url.origin!==location.origin)return false;
  xhr.open('GET',url.href,false);xhr.send();
  if(xhr.status!==200||xhr.responseText.length>512*1024)return false;
  var source=xhr.responseText;
  if(!/\brequire\s*\(\s*['"]\.\/js\/libs\/greenworks(?:\.js)?['"]\s*\)/.test(source)
   ||!/\bSceneManager\.initialize\s*=\s*function\s*\(\s*\)\s*\{\s*this\.initSteamworks\(\s*\)\s*;\s*Archeia\.Steamworks\.SceneManager_initialize\.call\(\s*this\s*\)\s*;?\s*\}/.test(source)
   ||!/\bthis\._steamInitialized\s*=\s*steamworks\.initAPI\(\s*\)/.test(source)
   ||!/\bSceneManager\.steamworksInitialized\s*=\s*function\s*\(\s*\)\s*\{\s*return\s+this\._steamInitialized\s*;?\s*\}/.test(source))return false;
  var allowedCalls=['initAPI','saveTextToFile','readTextFromFile','isCloudEnabledForUser','isCloudEnabled','enableCloud','getCloudQuota',
   'getSteamId','activateAchievement','getAchievementNames','getNumberOfAchievements','clearAchievement','getAchievement','getCurrentGameLanguage',
   'getNumberOfPlayers','activateGameOverlay','isGameOverlayEnabled','activateGameOverlayToWebPage'];
  var methodPattern=/\bsteamworks\.([A-Za-z_][A-Za-z0-9_]*)\s*\(/g,match;
  while((match=methodPattern.exec(source))!==null)if(allowedCalls.indexOf(match[1])===-1)return false;
  return true;
 }catch(e){return false;}
}
function checkedOptionalSteam(plugin){
 if(!Object.prototype.hasOwnProperty.call(steamChecks,plugin.name))steamChecks[plugin.name]=optionalSteamSource(plugin);
 return steamChecks[plugin.name];
}
function unavailableSteam(plugins){
 if(steamGetter||typeof window.require!=='undefined'||Object.prototype.hasOwnProperty.call(window,'require')||!Array.isArray(plugins))return;
 var allowed=plugins.filter(function(plugin){
  return plugin&&plugin.status===true&&typeof plugin.name==='string'&&/^[^/\\?#:%\x00-\x1f]{1,180}$/.test(plugin.name)
   &&typeof plugin.description==='string'&&plugin.description.indexOf('<Archeia_Steamworks>')!==-1&&checkedOptionalSteam(plugin);
 }).map(function(plugin){return plugin.name+'.js';});
 if(!allowed.length)return;
 var missing=Object.freeze({initAPI:function(){return false;}}),warned=false;
 steamGetter=function(){
  var script=document.currentScript;
  if(!script||!script.src)return undefined;
  var url;try{url=new URL(script.src,document.baseURI);}catch(e){return undefined;}
  if(url.origin!==location.origin)return undefined;
  var path;try{path=decodeURIComponent(url.pathname);}catch(e){return undefined;}
  if(!allowed.some(function(name){return path.endsWith('/js/plugins/'+name);}))return undefined;
  return function(name){
   if(name!=='./js/libs/greenworks'&&name!=='./js/libs/greenworks.js'){
    var error=new Error('Unsupported desktop module: '+name);error.code='MODULE_NOT_FOUND';throw error;
   }
   if(!warned){warned=true;console.warn('[Yuri] Steamworks is unavailable on Android; the plugin can use its normal offline branch.');}
   return missing;
  };
 };
 Object.defineProperty(window,'require',{configurable:true,get:steamGetter,set:function(value){
  Object.defineProperty(window,'require',{configurable:true,writable:true,value:value});
 }});
}
function beforePlugins(event){
 if(event.target===window||event.target===document)return;
 if(Array.isArray(window.$plugins))unavailableSteam(window.$plugins);
 // Handle an inline plugin list or setup passed a different list. The normal
 // MV parser loads rpg_managers.js before main.js starts dynamic plugins.
 var manager=window.PluginManager;
 if(wrappedSetup||!manager||typeof manager.setup!=='function')return;
 setupOwner=manager;originalSetup=manager.setup;
 wrappedSetup=function(plugins){unavailableSteam(plugins);return originalSetup.apply(this,arguments);};
 manager.setup=wrappedSetup;
}
window.addEventListener('load',beforePlugins,true);
window.__YuriAfterMvPlugins=function(task){if(ready)task();else pending.push(task);};
function loaded(event){
 if(event.target!==document&&event.target!==window)return;
 window.removeEventListener('load',loaded,true);
 window.removeEventListener('load',beforePlugins,true);
 var requireDescriptor=Object.getOwnPropertyDescriptor(window,'require');
 if(steamGetter&&requireDescriptor&&requireDescriptor.get===steamGetter)delete window.require;
 if(setupOwner&&setupOwner.setup===wrappedSetup)setupOwner.setup=originalSetup;
 ready=true;
 var tasks=pending;pending=[];
 tasks.forEach(function(task){try{task();}catch(e){console.warn('[Yuri] MV assist boot',e);}});
}
window.addEventListener('load',loaded,true);
})();
