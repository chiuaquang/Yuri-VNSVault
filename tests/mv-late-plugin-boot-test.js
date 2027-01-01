// The engine's PluginManager appends async=false scripts during main.js;
// a parser-injected assist script can run before those scripts are executed.
const http=require('http'),fs=require('fs'),path=require('path'),os=require('os'),{execFile}=require('child_process'),assert=require('assert');
const assets=process.env.YURI_ASSIST_ASSETS||'src/main/assets/tsumigeya-assist';
const html=`<!doctype html><html><head><script src="/mv-plugin-boot.js"></script></head><body><div id="result">pending</div>
<script>
window.Bitmap=function(){}; Bitmap.prototype.drawText=function(t){return t};Bitmap.prototype.measureTextWidth=function(t){return t.length};
window.Window_Base=function(){};Window_Base.prototype.convertEscapeCharacters=function(t){return t};
window.DataManager={onLoad:function(){}};
window.Game_Message=function(){this._texts=[];};Game_Message.prototype.add=function(t){this._texts.push(t)};Game_Message.prototype.isBusy=function(){return false};
window.Game_Interpreter=function(){this._list=[{code:101,parameters:[]},{code:401,parameters:['こんにちは']}];this._index=0;};
Game_Interpreter.prototype.command101=function(){gm.add(this._list[1].parameters[0]);return true;};window.gm=new Game_Message();window.$gameMessage=gm;
window.PluginManager={loadScript:function(n){var s=document.createElement('script');s.src=n;s.async=false;document.body.appendChild(s);}};
PluginManager.loadScript('/delayed-plugin.js');
window.onload=function(){try{var it=new Game_Interpreter();it.command101();document.getElementById('result').textContent=(gm._texts[0]==='<WordWrap>Xin chào'&&window.__YuriLive&&TsumigeyaAssist.translationReady&&window.pluginRan)?'PASS':'FAIL '+JSON.stringify({texts:gm._texts,live:!!window.__YuriLive,assist:!!window.TsumigeyaAssist,ready:window.TsumigeyaAssist&&TsumigeyaAssist.translationReady,errors:window.TsumigeyaAssist&&TsumigeyaAssist.errors,pluginRan:window.pluginRan,doc:document.readyState});}
catch(e){document.getElementById('result').textContent='FAIL '+e.message;}};
</script>
<script src="/__yuri_assist__/android-loader.js"></script>
<script src="/__yuri_assist__/live.js"></script>
</body></html>`;
const server=http.createServer((req,res)=>{
 if(req.url==='/'){res.setHeader('Content-Type','text/html; charset=utf-8');return res.end(html);}
 if(req.url==='/mv-plugin-boot.js'){res.setHeader('Content-Type','text/javascript; charset=utf-8');return res.end(fs.readFileSync('src/main/assets/mv-plugin-boot.js'));}
 if(req.url==='/delayed-plugin.js'){res.setHeader('Content-Type','text/javascript; charset=utf-8');return setTimeout(()=>res.end("window.pluginRan=true;Game_Message.prototype.addText=function(t){this.add('<WordWrap>'+t);};Game_Interpreter.prototype.command101=function(){gm.addText(this._list[1].parameters[0]);return true;};"),400);}
 if(req.url.endsWith('/config.json')){res.setHeader('Content-Type','application/json');return res.end(JSON.stringify({engine:'RPG Maker MV',translation:true,liveTranslation:true,displayMode:'translated'}));}
 if(req.url.endsWith('/translations.json')){res.setHeader('Content-Type','application/json');return res.end(JSON.stringify({'こんにちは':'Xin chào'}));}
 if(req.url.endsWith('/dictionary-state.json'))return res.end(JSON.stringify({enabled:true,revision:'1',displayMode:'translated'}));
 if(req.url.startsWith('/__yuri_assist__/')&&/\/(android-loader|translation|live)\.js$/.test(req.url)){
  res.setHeader('Content-Type','text/javascript; charset=utf-8');return res.end(fs.readFileSync(path.join(assets,path.basename(req.url))));
 }
 res.writeHead(404);res.end();
});
server.listen(0,'127.0.0.1',()=>{
 const port=server.address().port;
 // Isolate Chromium startup from the runner's default browser profile and background network.
 const profile=fs.mkdtempSync(path.join(os.tmpdir(),'yuri-mv-headless-'));
 execFile(process.env.CHROMIUM||'chromium',['--headless','--no-sandbox','--disable-gpu','--disable-dev-shm-usage','--no-first-run','--no-default-browser-check','--disable-background-networking','--user-data-dir='+profile,'--dump-dom','--virtual-time-budget=4000','http://127.0.0.1:'+port+'/'],{timeout:90000},(err,out,stderr)=>{
  server.close();
  try{if(err)throw Error('Chromium: '+err.message+' '+(stderr||'').slice(-1000));assert(out.includes('<div id="result">PASS</div>'),out.match(/<div id="result">[^<]*<\/div>/)?.[0]||out.slice(0,200));console.log('PASS MV plugins finish loading before saved and live hooks; first dialogue is translated');}
  catch(e){console.error(e.message);process.exitCode=1;}
  finally{try{fs.rmSync(profile,{recursive:true,force:true,maxRetries:2,retryDelay:100});}catch(e){console.warn('Unable to remove isolated Chromium test profile: '+e.code);}}
 });
});
