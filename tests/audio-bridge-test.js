const fs=require('fs'), vm=require('vm'), assert=require('assert');
const docHandlers={}, winHandlers={};
class FakeContext {constructor(){this.state='suspended';this.calls=0;} resume(){this.calls++;this.state='running';return Promise.resolve();}}
const w={AudioContext:FakeContext,addEventListener:(n,fn)=>winHandlers[n]=fn};
const doc={hidden:false,addEventListener:(n,fn)=>docHandlers[n]=fn};
vm.runInNewContext(fs.readFileSync('src/main/assets/yuri-audio-bridge.js','utf8'),{window:w,document:doc,Reflect,Object,Array});
const ctx=new w.AudioContext();
assert(ctx instanceof FakeContext);
docHandlers.touchend();assert.equal(ctx.calls,1);assert.equal(ctx.state,'running');
ctx.state='suspended';doc.hidden=true;docHandlers.visibilitychange();assert.equal(ctx.calls,1);
doc.hidden=false;docHandlers.visibilitychange();assert.equal(ctx.calls,2);
console.log('PASS audio bridge tracks contexts and resumes on input/foreground');
