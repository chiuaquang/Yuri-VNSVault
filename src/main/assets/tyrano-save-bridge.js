/*
 * Yuri TyranoScript storage adapter.
 * Keep Tyrano's synchronous JSON contract but store values in the game's
 * private Android save directory, not Node APIs or WebView storage quota.
 */
(function(){
'use strict';
var token=window.__TSUMIGEYA_TOKEN__;
if(!token)return;
if(window.__YuriTyranoSave){window.__YuriTyranoSave.install();return;}
var cache=new Map(),failed=new Set(),warned=false;
function fail(key,message){
 if(key)failed.add(key);
 if(!warned){warned=true;console.error('[Yuri save] '+message);}
 throw new Error('Yuri: '+message+' Dữ liệu cũ được giữ nguyên; không khởi tạo lại save.');
}
function keyName(key){
 if(typeof key!=='string'||!key.length)throw Error('Tên save không hợp lệ');
 // Reversible UTF-8 base64url name. No paths, traversal or external location.
 var bytes=unescape(encodeURIComponent(key));
 if(bytes.length>165)throw Error('Tên save quá dài');
 return btoa(bytes).replace(/\+/g,'-').replace(/\//g,'_').replace(/=+$/,'');
}
function url(key){return '/__tsumigeya__/save/tyrano/'+keyName(key)+'.json';}
function request(method,path,data){
 var x=new XMLHttpRequest();x.open(method,path,false);x.setRequestHeader('X-Tsumigeya-Token',token);
 if(method==='PUT')x.setRequestHeader('Content-Type','application/json; charset=utf-8');
 x.send(data===undefined?null:data);
 return x;
}
function json(value){
 if(typeof value!=='string'||!value.length||value.length>16*1024*1024)throw Error('Save JSON trống hoặc quá lớn');
 JSON.parse(value);return value;
}
function put(key,text,path){
 var x=request('PUT',path||url(key),json(text));
 if(x.status<200||x.status>=300)fail(key,'Không lưu được game (HTTP '+x.status+').');
}
function decodeOld(raw,type){
 if(raw===null||raw===undefined)return null;
 // Tyrano webstorage uses escape(JSON); compressed storage uses
 // LZString.compress(escape(JSON)); file .sav uses escape(JSON).
 // Try only validated serialization formats, never eval game strings.
 var variants=[raw];
 if(window.LZString&&typeof window.LZString.decompress==='function'){
  try{var unpacked=window.LZString.decompress(raw);if(typeof unpacked==='string')variants.unshift(unpacked);}catch(_){}
 }
 for(var i=0;i<variants.length;i++){
  try{return json(variants[i]);}catch(_){}
  try{return json(unescape(variants[i]));}catch(_){}
 }
 throw Error('Không đọc được định dạng save cũ');
}
function migrate(key,type){
 var raw=null,unreadable=false;
 try{raw=window.localStorage&&window.localStorage.getItem(key);}
 catch(_){unreadable=true;}
 if(raw!==null&&raw!==undefined){
  try{return decodeOld(raw,type);}
  catch(_){fail(key,'Save WebView cũ không đọc được.');}
 }
 // A Windows file-mode game may ship a .sav next to index.html. Read only
 // this exact conventional filename via its token-guarded read-only route.
 // No original file is modified, renamed or removed.
 if(type==='file'&&/^[^/\\:\x00-\x1f][^/\\:\x00-\x1f]*$/.test(key)&&key!=='.'&&key!=='..'){
  var x=request('GET','/__yuri_assist__/tyrano-legacy-save/'+encodeURIComponent(key+'.sav'));
  if(x.status===200){try{return decodeOld(x.responseText,'file');}catch(_){fail(key,'Save PC cũ không đọc được.');}}
  if(x.status!==404)fail(key,'Không kiểm tra được save PC (HTTP '+x.status+').');
 }
 // If DOM storage is unavailable, the separate private store still works.
 // Never initialize or overwrite that inaccessible old storage. A known
 // but malformed old value above is a hard read error, not an empty save.
 if(unreadable&&type!=='file')console.warn('[Yuri save] WebView storage đang bị chặn; dùng kho riêng, không ghi đè hay xóa dữ liệu cũ.');
 return null;
}
function get(key,type){
 if(failed.has(key))fail(key,'Không thể đọc save đã báo lỗi.');
 if(cache.has(key)){var prior=cache.get(key);return prior==='null'?null:prior;}
 try{
  var x=request('GET',url(key)), value;
  if(x.status===200)value=json(x.responseText);
  else if(x.status===404){
   value=migrate(key,type);
   if(value!==null)put(key,value); // copy only, retain original
   else value='null';
  }else fail(key,'Không đọc được game (HTTP '+x.status+').');
  cache.set(key,value);
  return value==='null'?null:value;
 }catch(e){fail(key,'Đọc save không thành công: '+(e.message||e));}
}
function set(key,value,type){
 if(failed.has(key))fail(key,'Không ghi đè save đã báo lỗi.');
 // Read first; never replace an unreadable preexisting save with empty data.
 get(key,type);
 var raw=JSON.stringify(value);
 if(cache.get(key)===raw)return;
 try{put(key,raw);cache.set(key,raw);}
 catch(e){fail(key,'Ghi save không thành công: '+(e.message||e));}
}
function remove(key,type){
 var prior=get(key,type);
 if(prior===null)return;
 // User-selected in-game deletion uses a reversible tombstone. Never erase
 // original PC/web storage or the last deleted private save's bytes.
 try{
  put(key,prior,url(key)+'.deleted.json');put(key,'null');cache.set(key,'null');
 }catch(e){fail(key,'Không thể cập nhật save đã xóa: '+(e.message||e));}
}
function install(){
 var $=window.jQuery||window.$;
 if(!$||typeof $.getStorage!=='function'||typeof $.setStorage!=='function')return false;
 if($.getStorage.__yuriPrivateSave)return true;
 $.getStorage=function(k,t){return get(k,t);};
 $.getStorage.__yuriPrivateSave=true;
 $.setStorage=function(k,v,t){set(k,v,t);};
 $.removeStorage=function(k,t){remove(k,t);};
 // Older Tyrano plugins may call the specific storage method directly.
 ['Web','Compress','File'].forEach(function(s){
  var type=s==='File'?'file':s==='Compress'?'webstorage_compress':'webstorage';
  $['getStorage'+s]=function(k){return get(k,type);};
  $['setStorage'+s]=function(k,v){set(k,v,type);};
  $['removeStorage'+s]=function(k){remove(k,type);};
 });
 // A storage/format error is not user authorization to wipe all saves.
 $.confirmSaveClear=function(){console.warn('[Yuri save] Hủy yêu cầu tự khởi tạo lại dữ liệu save.');return false;};
 return true;
}
window.__YuriTyranoSave={install:install};
if(!install()){var attempts=0,id=setInterval(function(){if(install()||++attempts>100)clearInterval(id);},30);}
})();
