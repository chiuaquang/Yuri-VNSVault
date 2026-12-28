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
 // Cached workshop rows must replace engine text on the first draw,
 // even with live translation disabled (offline).
 live.setEnabled(false);
 const savedRows={'第一句中文。':'Câu tiếng Việt thứ nhất.','第二句中文。':'Câu tiếng Việt thứ hai.','请选择 [name]':'Hãy chọn [name]','整段第一行。\n整段第二行。':'Dòng một.\nDòng hai.',' 矛盾词 ':'Bản A','矛盾词  ':'Bản B'};
 assist.replaceDictionary(savedRows);
 let requestCount=requests.length;
 const savedBlock='  第一句中文。  \r\n\t第二句中文。\u3000';
 const savedBlockOutput='  Câu tiếng Việt thứ nhất.  \r\n\tCâu tiếng Việt thứ hai.\u3000';
 let originalBlock=invoke('text','val',savedBlock);
 assert.equal(renders.at(-1).pm.val,savedBlockOutput,'individual cached lines render synchronously with original spacing and separators');
 assert.equal(originalBlock.val,savedBlock,'never change scenario source');
 assert.equal(live.status().saved,2);assert.equal(live.status().applied,2);
 invoke('text','val','整段第一行。\r\n整段第二行。');
 assert.equal(renders.at(-1).pm.val,'Dòng một.\r\nDòng hai.','cached whole LF block matches CRLF runtime');
 invoke('glink','text','  请选择 [name]  ',{target:'*answer'});
 assert.equal(renders.at(-1).pm.text,'  Hãy chọn [name]  ');assert.equal(renders.at(-1).pm.target,'*answer');
 invoke('text','val','  矛盾词  ');assert.equal(renders.at(-1).pm.val,'  矛盾词  ','conflicting normalized entries never guess');
 assert.equal(requests.length,requestCount,'offline cached rows never request provider');
 live.setEnabled(true);
 const mixed='第一句中文。\n新的未译句子。\nCâu tiếng Việt thứ hai.';
 invoke('text','val',mixed);
 assert.equal(renders.at(-1).pm.val,'Câu tiếng Việt thứ nhất.\n新的未译句子。\nCâu tiếng Việt thứ hai.','show saved and already-target rows now without waiting for missing row');
 flush(45);assert.deepEqual(requests.at(-1),['新的未译句子。'],'only missing line goes to live provider');
 // Simulate slow/offline provider; cached part remains visible; when the
 // missing row is later delivered the next native render uses it immediately.
 let beforeLate=renders.length;response({translations:{'新的未译句子。':'Câu mới.'},enabled:true});await micro();
 assert.equal(currentSpan.textContent,'Câu tiếng Việt thứ nhất.\nCâu mới.\nCâu tiếng Việt thứ hai.','late missing row replaces current partial plain span');assert.equal(renders.length,beforeLate,'no scenario replay on partial replacement');
 invoke('text','val',mixed);
 assert.equal(renders.at(-1).pm.val,'Câu tiếng Việt thứ nhất.\nCâu mới.\nCâu tiếng Việt thứ hai.');
 let afterMixed=requests.length;flush(45);assert.equal(requests.length,afterMixed,'no retranslating any cached row');
 // Manual edits and dictionary revisions rebuild aliases without stale text.
 assert(live.applyManual('第一句中文。','Câu đã sửa.'));
 invoke('text','val','  第一句中文。  ');assert.equal(renders.at(-1).pm.val,'  Câu đã sửa.  ');
 assist.replaceDictionary({...savedRows,'第一句中文。':'Câu mới từ xưởng.'});
 invoke('text','val','  第一句中文。  ');assert.equal(renders.at(-1).pm.val,'  Câu mới từ xưởng.  ');
 // Simulate a custom plugin replacing native text tag after startup.
 const customTag={kag,start(pm){renders.push({name:'text',pm});}};
 tag.text=customTag;for(const poll of [...intervals])poll();
 invoke('text','val','  第一句中文。  ');assert.equal(renders.at(-1).pm.val,'  Câu mới từ xưởng.  ','replaced native text tag is rehooked');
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
 // Real native tag entry model: chara_new registers a stable internal ID;
 // chara_ptext renders jname or a fallback; glink owns its click listener.
 let nameBox={textContent:'',children:[],isConnected:true,getClientRects:()=>[{}]},buttons=[],nameRegistry={},nativeCalls=[],nameRequests=[],nameDeferred=[],nameTimers=new Map(),nameSeq=0;
 function fixtureNode(text,target){return {textContent:text,children:[],isConnected:true,getClientRects:()=>[{}],target,click(){return target;}};}
 const speakerTags={
  chara_new:{start(pm){nameRegistry[pm.name]=pm.jname;nativeCalls.push(['new',pm]);}},
  chara_ptext:{start(pm){nameBox.textContent=nameRegistry[pm.name]||pm.name;nativeCalls.push(['speaker',pm]);}},
  chara_mod:{start(pm){nativeCalls.push(['mod',pm]);}},
  text:{start(pm){nativeCalls.push(['text',pm]);}},
  glink:{start(pm){buttons.push(fixtureNode(pm.text,pm.target));nativeCalls.push(['choice',pm]);}},
  button:{start(pm){nativeCalls.push(['button',pm]);}},
  link:{start(pm){nativeCalls.push(['link',pm]);}}
 };
 const speakerKag={stat:{chara_ptext:'speaker_box',current_scenario:'speaker.ks',is_adding_text:false},ftag:{array_tag:[],current_order_index:0,master_tag:speakerTags}};
 for(const t of Object.values(speakerTags))t.kag=speakerKag;
 const speakerAssist={options:{liveTranslation:true},read:()=>({'大妈':'Bà bác','继续':'Tiếp tục','离开':'Rời đi'})};
 const speakerWindow={TYRANO:{kag:speakerKag},TsumigeyaAssist:speakerAssist,__TSUMIGEYA_TOKEN__:'fixture'};
 const speakerContext={window:speakerWindow,document:{getElementsByClassName:n=>n==='speaker_box'?[nameBox]:n==='glink_button'?buttons:[]},Map,Set,Promise,Date,Object,JSON,Array,String,Number,console,
  setTimeout:(f,ms)=>{nameTimers.set(++nameSeq,{f,ms});return nameSeq;},clearTimeout:id=>nameTimers.delete(id),
  setInterval:()=>1,clearInterval:()=>{},fetch:(url,opt)=>{nameRequests.push(JSON.parse(opt.body).texts);return new Promise(r=>nameDeferred.push(r));}};
 vm.runInNewContext(source,speakerContext);
 function nameInvoke(name,pm){speakerKag.ftag.array_tag=[{name,pm}];speakerKag.ftag.current_order_index=0;speakerTags[name].start(pm);}
 function nameFlush(ms){for(const [id,t] of [...nameTimers])if(t.ms===ms){nameTimers.delete(id);t.f();}}
 function nameResponse(data){nameDeferred.shift()({ok:true,json:()=>Promise.resolve({enabled:true,translations:data})});}
 const registered={name:'aunt_id',jname:'大妈',storage:'aunt.png'};
 nameInvoke('chara_new',registered);nameInvoke('chara_ptext',{name:'aunt_id',face:'smile'});
 assert.equal(nameBox.textContent,'Bà bác','cached registered speaker immediately rendered');assert.equal(nameRegistry.aunt_id,'大妈');assert.equal(registered.name,'aunt_id');assert.equal(registered.jname,'大妈');
 nameInvoke('glink',{text:'继续',target:'*next',storage:'next.ks'});
 assert.equal(buttons.at(-1).textContent,'Tiếp tục');assert.equal(buttons.at(-1).click(),'*next');assert.equal(nativeCalls.at(-1)[1].storage,'next.ks');
 nameInvoke('link',{text:'离开',target:'*exit'});assert.equal(nativeCalls.at(-1)[1].text,'Rời đi');assert.equal(nativeCalls.at(-1)[1].target,'*exit');
 assert.equal(nameRequests.length,0,'cached speaker and choices do not call model');
 speakerKag.chara={getCharaNameArea:()=>[nameBox]};speakerKag.stat.chara_ptext='different_selector';
 nameInvoke('chara_ptext',{name:'叔叔'});assert.equal(nameBox.textContent,'叔叔');nameFlush(45);
 assert.deepEqual(nameRequests.at(-1),['叔叔'],'2-character unregistered visible CJK name sent');
 nameResponse({'叔叔':'Chú'});await micro();assert.equal(nameBox.textContent,'Chú','late speaker updates visible box without changing native ID');
 nameInvoke('chara_ptext',{name:'老师'});nameFlush(45);nameInvoke('chara_ptext',{name:'aunt_id'});
 nameResponse({'老师':'Thầy giáo'});await micro();assert.equal(nameBox.textContent,'Bà bác','late former speaker never overwrites current speaker');
 nameInvoke('glink',{text:'回家',target:'*home'});nameFlush(45);nameFlush(1800);
 let lateChoice=buttons.at(-1),nativeCount=nativeCalls.length;assert.equal(lateChoice.textContent,'回家');
 nameResponse({'回家':'Về nhà'});await micro();assert.equal(lateChoice.textContent,'Về nhà');assert.equal(lateChoice.click(),'*home');assert.equal(nativeCalls.length,nativeCount,'late choice only changes visible text, no native tag replay');
 nameInvoke('glink',{text:'新选择',target:'*safe'});nameFlush(45);nameFlush(1800);let staleChoice=buttons.at(-1);speakerKag.stat.current_scenario='new.ks';
 nameResponse({'新选择':'Lựa chọn mới'});await micro();assert.equal(staleChoice.textContent,'新选择','prior-scene choice not modified');
 // Rich name markup is skipped rather than destroyed.
 nameBox.children=[{tagName:'IMG'}];nameInvoke('chara_ptext',{name:'aunt_id'});assert.equal(nameBox.textContent,'大妈');
 console.log('PASS Tyrano cached dialogue/choices, async wait and prefetch, deadline/stale safety, revision and code protection');
})().catch(e=>{console.error(e);process.exit(1);});
