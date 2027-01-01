// Narrow game-scoped compatibility. No Node, Buffer, eval, subprocess or OS access.
(function(){
'use strict';
if(typeof window.__YuriAfterMvPlugins!=='function')return;
window.__YuriAfterMvPlugins(function(){
 if(typeof window.require!=='undefined'||typeof window.process!=='undefined')return;
 if(!window.Utils||typeof window.Utils.isNwjs!=='function'||window.Utils.isNwjs())return;
 var token=window.__TSUMIGEYA_TOKEN__,mount='/__yuri_mv_game__';
 if(!token)return;
 function request(op,path,text){
  if(typeof path!=='string')throw new TypeError('Expected file path');
  var xhr=new XMLHttpRequest();
  xhr.open('POST','/__yuri_assist__/mv-node',false);
  xhr.setRequestHeader('X-Tsumigeya-Token',token);
  xhr.setRequestHeader('Content-Type','application/json; charset=utf-8');
  xhr.send(JSON.stringify({op:op,path:path,text:text}));
  if(xhr.status!==200){
   var error=new Error('Game file bridge failed: HTTP '+xhr.status);
   error.code=xhr.status===404?'ENOENT':xhr.status===403?'EACCES':'EIO';
   throw error;
  }
  return JSON.parse(xhr.responseText);
 }
 function utf8(options,writing){
  var enc=typeof options==='string'?options:options&&options.encoding;
  if(writing&&enc===undefined)return;
  if(typeof enc!=='string'||!/^utf-?8$/i.test(enc))throw new Error('Only UTF-8 text is supported');
 }
 var fs=Object.freeze({
  existsSync:function(path){return request('exists',path).exists===true;},
  readFileSync:function(path,options){utf8(options,false);return request('read',path).text;},
  writeFileSync:function(path,text,options){utf8(options,true);if(typeof text!=='string')throw new TypeError('Only text writes are supported');request('write',path,text);}
 });
 // Pure path arithmetic only; joining a path never grants filesystem access.
 function joinPath(){
  var parts=[];
  for(var i=0;i<arguments.length;i++){
   if(typeof arguments[i]!=='string')throw new TypeError('Expected path');
   if(arguments[i])parts.push(arguments[i].replace(/\\/g,'/'));
  }
  if(!parts.length)return '.';
  var joined=parts.join('/'),absolute=joined.charAt(0)==='/',trailing=/\/$/.test(joined),stack=[];
  joined.split('/').forEach(function(part){
   if(!part||part==='.')return;
   if(part==='..'&&stack.length&&stack[stack.length-1]!=='..')stack.pop();
   else if(part!=='..'||!absolute)stack.push(part);
  });
  var result=(absolute?'/':'')+stack.join('/');
  if(!result)result='.';
  return trailing&&result.charAt(result.length-1)!=='/'?result+'/':result;
 }
 var pathApi=Object.freeze({
  dirname:function(path){if(typeof path!=='string')throw new TypeError('Expected path');var value=path.replace(/\\/g,'/').replace(/\/+$/,'');var end=value.lastIndexOf('/');return end<0?'.':end===0?'/':value.slice(0,end);},
  join:joinPath
 });
 var processApi=Object.freeze({mainModule:Object.freeze({filename:mount+'/index.html'}),versions:Object.freeze({}),cwd:function(){return mount;}});
 var modules=Object.freeze({fs:fs,path:pathApi,process:processApi});
 // RPG Maker MV detects a full NW.js runtime by testing require+process.
 // This is not NW.js: preserve the genuine browser runtime decision, so
 // native NW window/devtools APIs and unrelated local-save paths stay off.
 window.Utils.isNwjs=function(){return false;};
 window.process=processApi;
 window.require=function(name){
  if(!Object.prototype.hasOwnProperty.call(modules,name)){var err=new Error('Unsupported module: '+name);err.code='MODULE_NOT_FOUND';throw err;}
  return modules[name];
 };
});
}());
