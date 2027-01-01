'use strict';
const assert=require('assert'),vm=require('vm'),fs=require('fs');
const bridge=fs.readFileSync(process.argv[2]||'src/main/assets/mv-node-compat.js','utf8');
let boot, calls=[],state={},saves={};
function Xhr(){this.status=200;}
Xhr.prototype.open=function(method,url,async){assert.equal(async,false);this.method=method;this.url=url;if(url==='/__yuri_assist__/mv-node')assert.equal(method,'POST');else assert(url.startsWith('/__tsumigeya__/save/'));};
Xhr.prototype.setRequestHeader=function(key,value){if(key==='X-Tsumigeya-Token')assert.equal(value,'fixture-token');};
Xhr.prototype.send=function(body){
 if(this.url.startsWith('/__tsumigeya__/save/')){
  if(this.method==='PUT'){saves[this.url]=body;this.responseText='';return;}
  if(this.method==='DELETE'){delete saves[this.url];this.responseText='';return;}
  if(!(this.url in saves)){this.status=404;return;}this.responseText=saves[this.url];return;
 }
 let req=JSON.parse(body);calls.push(req);if(req.op==='exists')this.responseText=JSON.stringify({exists:!!state[req.path]});else if(req.op==='read'){if(!(req.path in state)){this.status=404;return;}this.responseText=JSON.stringify({text:state[req.path]});}else {state[req.path]=req.text;this.responseText='{"written":1}';}};
const context={XMLHttpRequest:Xhr,__TSUMIGEYA_TOKEN__:'fixture-token',__YuriAfterMvPlugins(cb){boot=cb;},Utils:{isNwjs(){return typeof context.require==='function'&&typeof context.process==='object';}}};
context.window=context;vm.createContext(context);vm.runInContext(bridge,context);
assert.equal(context.require,undefined);assert(boot);boot();
const fsApi=context.require('fs'),pathApi=context.require('path'),pr=context.require('process');
assert.strictEqual(context.Utils.isNwjs(),false);assert.strictEqual(pr.versions.node,undefined);
const base=pathApi.dirname(pr.mainModule.filename),icon=base+'\\img\\system\\game_end_icon3.rpgmvp',credit=base+'\\data\\auth.txt';
assert.equal(fsApi.existsSync(icon),false);state[icon]='opaque';assert.equal(fsApi.existsSync(icon),true);
fsApi.writeFileSync(credit,'Å Việt\n');assert.equal(fsApi.readFileSync(credit,{encoding:'utf8'}),'Å Việt\n');
assert.throws(()=>fsApi.readFileSync(base+'/file.bin'));assert.throws(()=>context.require('child_process'),/Unsupported module/);
assert.throws(()=>context.require('nw.gui'),/Unsupported module/);assert.throws(()=>context.require('__proto__'),/Unsupported module/);
let existingRequire=function(){};const existing={window:null,require:existingRequire,__YuriAfterMvPlugins(cb){cb();},Utils:{isNwjs(){return false;}}};existing.window=existing;vm.runInNewContext(bridge,existing);assert.equal(existing.require,existingRequire);
assert(!('exec' in fsApi));assert(!('versions' in pathApi));assert(calls.length===4);
console.log('PASS MV node browser compatibility: delayed boot, actual results, UTF-8 writes, no fake Node or arbitrary modules.');
// Stock MV renderer must not enter NW.js-specific window/devtools code.
const scene={initNwjs(){if(context.Utils.isNwjs())context.require('nw.gui').Window.get();}};
scene.initNwjs();
assert.equal(context.process.platform,undefined);
// Actual Yuri save bridge stays independent from the narrowly scoped fs module.
context.StorageManager={saveToWebStorage(){},isLocalMode(){return context.Utils.isNwjs();},saveToLocalFile(){context.require('fs').mkdirSync('save');}};
context.LZString={compressToBase64(s){return Buffer.from(s,'utf8').toString('base64');},decompressFromBase64(s){return Buffer.from(s,'base64').toString('utf8');}};
const saveBridge=fs.readFileSync(process.argv[3]||'src/main/assets/rm-save-bridge.js','utf8');
vm.runInContext(saveBridge,context);
const sm=context.StorageManager;assert(sm.isLocalMode());assert(!context.Utils.isNwjs());
sm.saveToLocalFile(1,'{"locale":"Việt"}');assert(sm.localFileExists(1));assert.equal(sm.loadFromLocalFile(1),'{"locale":"Việt"}');
sm.backup(1);assert(sm.backupExists(1));sm.saveToLocalFile(1,'changed');sm.restoreBackup(1);assert.equal(sm.loadFromLocalFile(1),'{"locale":"Việt"}');
sm.removeLocalFile(1);assert(!sm.localFileExists(1));assert.equal(calls.length,4); // no save operations hit the limited fs bridge
console.log('PASS stock browser renderer branch and actual Yuri save bridge save/load/backup/restore/delete stay independent of compatibility.');
