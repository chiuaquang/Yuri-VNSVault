const fs=require('fs'),vm=require('vm'),assert=require('assert');
const source=fs.readFileSync('src/main/assets/tyrano-save-bridge.js','utf8');
let calls=[],stores=new Map(),gameFiles=new Map(),local=new Map(),oldCalls=0,confirmCalls=0;
function launch(game,options={}){
 if(!stores.has(game))stores.set(game,new Map());
 const privateStore=stores.get(game);
 const $={getStorage:()=>{oldCalls++;throw Error('Node unavailable');},setStorage:()=>{oldCalls++;throw Error('Node unavailable');},
   confirmSaveClear:()=>{confirmCalls++;local.clear();}};
 function XHR(){this.open=(method,url,async)=>{this.method=method;this.url=url;assert.equal(async,false);};
  this.setRequestHeader=(key,v)=>{if(key==='X-Tsumigeya-Token')this.token=v;};
  this.send=(body)=>{
   assert.equal(this.token,'fixture');calls.push({game,method:this.method,url:this.url});
   if(this.url.startsWith('/__tsumigeya__/save/tyrano/')){
    if(options.failedRead&&this.method==='GET'){this.status=503;return;}
    if(this.method==='PUT'){if(options.failedWrite){this.status=503;return;}privateStore.set(this.url,body);this.status=200;return;}
    this.status=privateStore.has(this.url)?200:404;this.responseText=privateStore.get(this.url)||'';return;
   }
   if(this.method==='GET'){this.status=gameFiles.has(this.url)?200:404;this.responseText=gameFiles.get(this.url)||'';return;}
   throw Error('Unexpected request');
  };
 }
 const window={__TSUMIGEYA_TOKEN__:'fixture',jQuery:$,localStorage:{getItem:k=>{if(options.blocked)throw Error('SecurityError');return local.has(k)?local.get(k):null;}},
  LZString:{decompress:s=>s.startsWith('CMP:')?s.slice(4):null}};
 const ctx={window,XMLHttpRequest:XHR,Map,Set,JSON,console:{error(){},warn(){}},escape,unescape,encodeURIComponent,btoa:s=>Buffer.from(s,'binary').toString('base64'),setInterval,clearInterval};
 vm.runInNewContext(source,ctx);return $;
}
const gameA=launch('a',{blocked:true});
assert.equal(gameA.getStorage('game_sf','webstorage'),null,'new game works without DOM storage');
gameA.setStorage('game_sf',{chapter:1},'webstorage');
assert.equal(JSON.parse(gameA.getStorage('game_sf','webstorage')).chapter,1);
const reopened=launch('a',{blocked:true});
assert.equal(JSON.parse(reopened.getStorageFile('game_sf')).chapter,1,'file mode and disabled WebView restore private save');
let b=launch('b',{blocked:true});assert.equal(b.getStorage('game_sf','webstorage'),null,'same key isolated by game');
const before=calls.length;reopened.setStorage('game_sf',{chapter:1},'file');
assert.equal(calls.length,before,'identical save no unnecessary write');
local.set('older_sf',escape(JSON.stringify({value:'Tiếng Việt 日本語'})));
const c=launch('c');assert.equal(JSON.parse(c.getStorage('older_sf','webstorage')).value,'Tiếng Việt 日本語');
assert(local.has('older_sf'),'migration keeps original browser save');
local.set('compressed_sf','CMP:'+escape(JSON.stringify({slot:7})));
assert.equal(JSON.parse(c.getStorageCompress('compressed_sf')).slot,7,'compressed localStorage migrates');
gameFiles.set('/__yuri_assist__/tyrano-legacy-save/pc_sf.sav',escape(JSON.stringify({slot:8})));
assert.equal(JSON.parse(c.getStorage('pc_sf','file')).slot,8,'Windows .sav copied through game server');
assert(gameFiles.has('/__yuri_assist__/tyrano-legacy-save/pc_sf.sav'),'original .sav retained');
local.set('corrupted_sf','broken bytes');
assert.throws(()=>c.getStorage('corrupted_sf','webstorage'),/save/i);
assert.throws(()=>c.setStorage('corrupted_sf',{empty:true},'webstorage'),/save/i);
c.confirmSaveClear();assert(local.has('corrupted_sf'),'automatic corrupt dialog never clears old storage');
assert.equal(confirmCalls,0);
const p=launch('d');p.setStorage('game_sf',{old:1},'file');
const d=launch('d',{failedRead:true});assert.throws(()=>d.getStorage('game_sf','file'),/HTTP 503/);assert.throws(()=>d.setStorage('game_sf',{},'file'));
const original=[...stores.get('d').values()][0];assert.equal(original,'{"old":1}','I/O failure leaves original private file');
const f=launch('d',{failedWrite:true});assert.throws(()=>f.setStorage('game_sf',{new:2},'file'));assert.equal([...stores.get('d').values()][0],original);
const e=launch('d');e.removeStorage('game_sf','file');assert.equal(e.getStorage('game_sf','file'),null);
assert([...stores.get('d').values()].includes(original),'reversible delete leaves backup');
local.set('game_sf',escape('{"stale":1}'));assert.equal(launch('d').getStorage('game_sf','webstorage'),null,'deleted save cannot resurrect old storage');
assert.equal(oldCalls,0,'incompatible PC/browser helpers never executed');
assert(calls.every(x=>!x.url.includes('..')),'no traversal requests');
console.log('PASS Tyrano file/web/compressed save, private isolation, migration, corrupt and I/O failure safety');
