const fs=require('fs'),vm=require('vm'),assert=require('assert');
(async()=>{
 const source=fs.readFileSync('src/main/assets/tsumigeya-assist/android-loader.js','utf8');
 let state={enabled:false,auto:false,revision:'0:0'},fetches=[],replacements=[],intervals=[];
 let window={__TSUMIGEYA_TOKEN__:'test'};
 function XHR(){this.open=(method,url)=>{this.url=url;};this.send=()=>{
  this.status=200;
  if(this.url.endsWith('config.json'))this.responseText=JSON.stringify({engine:'RPG Maker MV',translation:state.enabled,liveTranslation:false});
  else if(this.url.endsWith('translations.json'))this.responseText='{}';else this.responseText='// mocked script';
 };}
 const ctx={window,XMLHttpRequest:XHR,setInterval:fn=>intervals.push(fn),
  document:{createElement:()=>({}),head:{appendChild:()=>{window.TsumigeyaAssist.translate=x=>x;window.TsumigeyaAssist.replaceDictionary=d=>replacements.push(d);}}},
  fetch:(url)=>{fetches.push(url);let data=url.endsWith('dictionary-state.json')?state:{hello:state.revision};return Promise.resolve({json:()=>Promise.resolve(data)});},
  console,Promise,Set,Error,JSON,Array,String};
 vm.runInNewContext(source,ctx);
 assert.equal(intervals.length,1,'lightweight revision poll registered');
 async function tick(){intervals[0]();await new Promise(r=>setImmediate(r));}
 await tick();
 assert.equal(fetches.filter(x=>x.endsWith('translations.json')).length,0,'disabled translation does not fetch full dictionary');
 state={enabled:true,auto:true,revision:'1:44'};await tick();
 assert.equal(fetches.filter(x=>x.endsWith('translations.json')).length,1,'auto translation hot-enables and fetches data');
 await tick();
 assert.equal(fetches.filter(x=>x.endsWith('translations.json')).length,1,'same revision does not fetch again');
 state={enabled:true,auto:true,revision:'2:88'};await tick();
 assert.equal(fetches.filter(x=>x.endsWith('translations.json')).length,2,'new revision triggers one fetch');
 assert.deepEqual(replacements[replacements.length-1],{hello:'2:88'},'new dictionary applied through runtime replacement');
 state={enabled:true,auto:false,revision:'3:100'};await tick();
 assert.equal(fetches.filter(x=>x.endsWith('translations.json')).length,3,'final checkpoint refreshed after job stops');
 console.log('PASS automatic RPG dictionary revision refresh, enable, unchanged revision, final save');
})().catch(e=>{console.error(e);process.exit(1);});
