const fs=require('fs'),vm=require('vm'),assert=require('assert');
const source=fs.readFileSync('src/main/assets/tsumigeya-assist/tyrano-translation.js','utf8');
(async()=>{
 let renders=[],requests=[],deferred=[],timers=new Map(),intervals=[],seq=0;
 let stat={current_scenario:'chapter.ks',is_skip:'false',is_auto:'false',is_script:'false',is_html:'false',is_adding_text:false},tag={},currentSpan=null;
 for(const name of ['text','glink','button','ptext'])tag[name]={start(pm){renders.push({name,pm});if(name==='text')currentSpan={textContent:pm.val,isConnected:true,getClientRects:()=>[{}],querySelectorAll:()=>[]};}};
 const kag={stat,getMessageInnerLayer:()=>[{querySelectorAll:()=>currentSpan?[currentSpan]:[]}],ftag:{array_tag:[],current_order_index:0,master_tag:tag}};
 for(const key of Object.keys(tag))tag[key].kag=kag;
 const assist={options:{liveTranslation:true},read:()=>({'Hello world':'Xin chào thế giới','Pick this':'Chọn cái này','Use [name]':'Dùng [name]'})};
 const window={TYRANO:{kag},TsumigeyaAssist:assist,__TSUMIGEYA_TOKEN__:'fixture'};
 const ctx={window,TYRANO:window.TYRANO,Map,Set,Promise,Date,Object,JSON,Array,String,Number,console,
  setTimeout:(f,ms)=>{timers.set(++seq,{f,ms});return seq;},clearTimeout:id=>timers.delete(id),
  setInterval:f=>{intervals.push(f);return intervals.length;},clearInterval:()=>{},
  fetch:(url,opts)=>{assert.equal(url,'/__yuri_assist__/live');assert.equal(opts.headers['X-Tsumigeya-Token'],'fixture');requests.push(JSON.parse(opts.body).texts);return new Promise(r=>deferred.push(r));}};
 vm.runInNewContext(source,ctx);
 const live=window.__YuriLive;
 assert.equal(assist.translationReady,true);
 function invoke(name,field,value,extra={},after=[]){
  const pm={[field]:value,...extra};kag.ftag.current_order_index=0;kag.ftag.array_tag=[{name,pm},...after];
  tag[name].start(pm);return pm;
 }
 function flush(ms){for(const [id,t] of [...timers])if(t.ms===ms){timers.delete(id);t.f();}}
 const micro=()=>new Promise(r=>setImmediate(r));
 function response(d){assert(deferred.length,'live request exists');deferred.shift()({ok:true,json:()=>Promise.resolve(d)});}
 const orig=invoke('text','val','Hello world');
 assert.equal(renders[0].pm.val,'Xin chào thế giới','saved translated dialogue first render');
 assert.equal(orig.val,'Hello world','original scenario parameters untouched');
 assert.equal(requests.length,0,'cached render never requests provider');
 invoke('glink','text','Pick this',{target:'*end',storage:'other.ks'});
 assert.equal(renders[1].pm.text,'Chọn cái này');
 assert.equal(renders[1].pm.target,'*end');assert.equal(renders[1].pm.storage,'other.ks');
 invoke('text','val','Needs translation',{},[{name:'r',pm:{}},{name:'text',pm:{val:'Next dialogue'}},{name:'jump',pm:{target:'*skip'}},{name:'text',pm:{val:'Unreachable branch'}}]);
 assert.equal(renders.length,2,'unknown serial text waits without blocking event loop');
 flush(45);assert.deepEqual(requests[0],['Needs translation'],'active line dispatched before speculative prefetch');
 response({translations:{'Needs translation':'Cần bản dịch'},enabled:true});
 await micro();assert.equal(renders[2].pm.val,'Cần bản dịch','provider before deadline draws translated text exactly once');
 flush(1800);assert.equal(renders.length,3,'successful wait cancelled deadline');
 flush(45);assert.deepEqual(requests[1],['Next dialogue']);response({translations:{'Next dialogue':'Thoại tiếp theo'},enabled:true});await micro();
 invoke('text','val','Next dialogue');assert.equal(renders[3].pm.val,'Thoại tiếp theo','prefetch render instantly');
 invoke('text','val','Late result');
 flush(45);flush(1800);
 assert.equal(renders[4].pm.val,'Late result','provider timeout does not freeze game');
 response({translations:{'Late result':'Kết quả đến sau'},enabled:true});await micro();
 assert.equal(renders.length,5,'late result never replays native tag or advances game');assert.equal(currentSpan.textContent,'Kết quả đến sau');assert.equal(live.status().applied,1);
 invoke('text','val','Late result');assert.equal(renders[5].pm.val,'Kết quả đến sau','late result applies next time');
 invoke('text','val','Scene changed');flush(45);kag.ftag.current_order_index=1;
 response({translations:{'Scene changed':'Đổi cảnh'},enabled:true});await micro();
 assert.equal(renders.length,6,'stale callback cannot execute after navigation');
 invoke('text','val','Dangerous original');flush(45);
 response({translations:{'Dangerous original':'<img src=x onerror=alert(1)>'},enabled:true});await micro();
 assert.equal(renders[6].pm.val,'Dangerous original','unsafe model markup rejected');
 assert.equal(live.applyManual('Use [name]','Dùng [unknown]'),false,'manual edit preserves placeholders');
 invoke('text','val','Use [name]');assert.equal(renders[7].pm.val,'Dùng [name]');
 stat.is_script=true;invoke('text','val','Hello world');assert.equal(renders[8].pm.val,'Hello world');stat.is_script=false;
 invoke('button','text','&f.button_name',{target:'*a'});assert.equal(renders[9].pm.text,'&f.button_name','dynamic expression remains untouched');
 assist.replaceDictionary({'Hello world':'Chào bạn'});invoke('text','val','Hello world');assert.equal(renders[10].pm.val,'Chào bạn','dictionary revision replaced immediately');
 assist.setDisplayMode('original');invoke('text','val','Hello world');assert.equal(renders[11].pm.val,'Hello world');
 assist.setDisplayMode('translated');invoke('text','val','Stop live');flush(45);live.setEnabled(false);await micro();
 assert.equal(renders[12].pm.val,'Stop live','disabling live releases pending tag');
 response({translations:{'Stop live':'Dừng'},enabled:true});await micro();assert.equal(renders.length,13,'stale provider result ignored');
 assert(!requests.flat().includes('&f.button_name'));
 live.setEnabled(true);
 invoke('text','val','sf.flag = true;');
 assert.equal(renders[13].pm.val,'sf.flag = true;','assignment outside script tag preserved conservatively');
 flush(45);assert(!requests.flat().includes('sf.flag = true;'),'assignment not dispatched to provider');
 let before=renders.length;
 invoke('text','val','今天天气很好，我们一起散步。');flush(45);flush(1800);
 assert.equal(renders.length,before+1);assert.equal(currentSpan.textContent,'今天天气很好，我们一起散步。');
 stat.is_adding_text=true;
 response({translations:{'今天天气很好，我们一起散步。':'Hôm nay thời tiết rất tốt, chúng ta đi dạo cùng nhau.'},enabled:true});await micro();
 assert.equal(currentSpan.textContent,'今天天气很好，我们一起散步。');
 stat.is_adding_text=false;flush(100);
 assert.equal(currentSpan.textContent,'Hôm nay thời tiết rất tốt, chúng ta đi dạo cùng nhau.');assert.equal(renders.length,before+1);
 invoke('text','val','带变量 [name] 的中文句子');flush(45);flush(1800);
 response({translations:{'带变量 [name] 的中文句子':'Câu có biến [name] bằng tiếng Trung'},enabled:true});await micro();
 assert.equal(currentSpan.textContent,'带变量 [name] 的中文句子');
 invoke('text','val','带变量 [name] 的中文句子');assert.equal(renders[renders.length-1].pm.val,'Câu có biến [name] bằng tiếng Trung');
 invoke('text','val','另一个普通句子');flush(45);flush(1800);
 let oldSpan=currentSpan;invoke('text','val','新的场景');flush(1800);
 response({translations:{'另一个普通句子':'Câu cũ'},enabled:true});await micro();
 assert.equal(oldSpan.textContent,'另一个普通句子');assert.equal(currentSpan.textContent,'新的场景');
 // Initial template tag translation must work before the first polling tick.
 const earlyWindow={TsumigeyaAssist:{options:{},read:()=>({'最初の台詞':'Lời thoại đầu tiên'})},tyrano:{plugin:{kag:{tag:{text:{start:pm=>pm.val},glink:{start:pm=>pm.text}}}}}};
 vm.runInNewContext(source,{window:earlyWindow,Map,Set,Object,JSON,Number,String,Array,Promise,setInterval:()=>1,clearInterval:()=>{}});
 assert.equal(earlyWindow.tyrano.plugin.kag.tag.text.start({val:'最初の台詞'}),'Lời thoại đầu tiên');
 assert.equal(earlyWindow.tyrano.plugin.kag.tag.glink.start({text:'最初の台詞'}),'Lời thoại đầu tiên');
 // Capturing duplicate unknown lines uses constant-time membership; flush
 // sends one entry even when the same line is requested repeatedly.
 let captured=[];earlyWindow.TsumigeyaIOSBridge={syncMissing:lines=>captured=lines};
 for(let i=0;i<2000;i++)earlyWindow.TsumigeyaAssist.translate('Repeated unknown line');
 earlyWindow.TsumigeyaAssist.flushMissing();
 assert.equal(captured.length,1);
 console.log('PASS Tyrano cached dialogue/choices, async wait and prefetch, deadline/stale safety, revision and code protection');
})().catch(e=>{console.error(e);process.exit(1);});
