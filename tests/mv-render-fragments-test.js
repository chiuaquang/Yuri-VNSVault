"use strict";
const assert=require("node:assert/strict"),fs=require("fs"),vm=require("vm");
const root="src/main/assets/tsumigeya-assist/";
const translation=fs.readFileSync(process.env.YURI_TEST_TRANSLATION||root+"translation.js","utf8"),live=fs.readFileSync(process.env.YURI_TEST_LIVE||root+"live.js","utf8");
function run(edition){
 let requests=[];
 const dict=Object.assign(process.env.YURI_MV_DICTIONARY?JSON.parse(fs.readFileSync(process.env.YURI_MV_DICTIONARY,"utf8")):{},{"I":"Tôi","i":"tôi","a":"một","Yukine":"Yukine","Hello there":"Tôi là Yukine","Tôi là Yukine":"Wrong second translation","in":"trong","Open door":"Mở cửa","100 + textSize * 10":"100 + Textsize * 10","開":"Mở"});
 const assist={read:()=>dict,options:{displayMode:"translated",fontScale:1,wordWrap:false,liveTranslation:true},errors:[]};
 class Bitmap{
  constructor(){this.fontSize=24;this.drawn=[];this.measured=[];}
  drawText(t){this.drawn.push(t);this.measureTextWidth(t);}
  measureTextWidth(t){this.measured.push(t);return String(t).length;}
 }
 class Base{
  constructor(){this.contents=new Bitmap();}
  calcTextHeight(){return 24;} resetFontSettings(){} lineHeight(){return 36;}
  convertEscapeCharacters(t){return t;}
  textWidth(t){return this.contents.measureTextWidth(t);}
  drawText(t){this.contents.drawText(t,0,0,1000);}
  drawTextEx(t){this.render(this.convertEscapeCharacters(t));}
  textSizeEx(t){this.render(this.convertEscapeCharacters(t));}
  processNormalCharacter(state){const c=state.text[state.index++],w=this.textWidth(c);this.contents.drawText(c,state.x,0,w*2);state.x+=w;}
  flushTextState(state){const t=state.buffer,w=this.textWidth(t);this.contents.drawText(t,state.x,0,w*2);state.x+=w;state.buffer="";}
  processCharacter(state){this.processNormalCharacter(state);}
  render(t){
   let state={text:t,index:0,x:0,y:0,height:24,left:0};
   if(edition==="MV")while(state.index<t.length)this.processCharacter(state);
   else {for(const chunk of t.match(/.{1,2}/gu)||[]){state.buffer=chunk;this.flushTextState(state);}}
   return state.x;
  }
 }
 class Message extends Base{
  contentsWidth(){return this.width||1000;}
  convertEscapeCharacters(t){let result=super.convertEscapeCharacters(t);return result.replace(/\x1bN<[^>]*>/g,"");}
  startMessage(){this._textState={index:0,text:this.convertEscapeCharacters(gm.allText())};this.newPage(this._textState);this.updatePlacement();this.updateBackground();this.open();}
  newPage(state){state.x=state.left=this.margin||0;state.height=this.calcTextHeight(state,false);}
  updatePlacement(){if(this.nextWidth){this.width=this.nextWidth;this.contents.width=this.nextWidth;}}
  updateBackground(){} open(){}
  renderFrame(){return this.render(this._textState.text);}
 }
 class GameMessage{constructor(){this._texts=[];this._choices=[];}add(t){this._texts.push(t);}allText(){return this._texts.join("\n");}setChoices(t){this._choices=t;}isBusy(){return false;}}
 class Interpreter{}
 const gm=new GameMessage(),ctx={TextManager:{currencyUnit:"G"},DataManager:{onLoad(){}},Bitmap,Window_Base:Base,Window_Message:Message,Game_Message:GameMessage,Game_Interpreter:Interpreter,$gameMessage:gm,TsumigeyaAssist:assist,setInterval:()=>1,clearInterval:()=>{},setTimeout:()=>0,clearTimeout:()=>{},fetch:async(u,o)=>{requests.push(JSON.parse(o.body));return {ok:true,json:async()=>({translations:{}})};},console};
 ctx.window=ctx;
 // Optional exact game-engine input is local and never bundled with this test.
 if(edition==="MV"&&process.env.YURI_MV_WINDOWS){
  const native=fs.readFileSync(process.env.YURI_MV_WINDOWS,"utf8");
  for(const name of ["drawText","textWidth","drawTextEx","processCharacter","processNormalCharacter","convertEscapeCharacters"]){
   const begin=native.indexOf("Window_Base.prototype."+name+" = function(");
   const end=native.indexOf("\n};",begin)+3;
   assert(begin>=0&&end>begin,name);
   vm.runInNewContext(native.slice(begin,end),ctx);
  }
  const begin=native.indexOf("Window_Message.prototype.startMessage = function("),end=native.indexOf("\n};",begin)+3;
  assert(begin>=0&&end>begin);
  vm.runInNewContext(native.slice(begin,end),ctx);
 }
 vm.runInNewContext(translation,ctx);vm.runInNewContext(live,ctx);
 assert.equal(assist.translationReady,true);
 const drain="Stole %3 of %1's %2!",drainVi="Đã lấy %3 %2 của %1!";
 assert(assist.safePair(drain,drainVi),edition+" numbered arguments reorder safely");
 for(const bad of ["Đã lấy %3 %2 của %2!","Đã lấy %3 của %1!"])assert(!assist.safePair(drain,bad));
 assert(!assist.safePair("First %1\nSecond %2","Đầu %2\nSau %1"));
 assert(!assist.safePair("First %1 \\C[2] second %2","Đầu %2 \\C[2] sau %1"));
 assert(!assist.safePair("First %1 %s %2","Đầu %2 %s %1"));
 assist.mergeDictionary({[drain]:drainVi});assert.equal(assist.knownText(drain),drainVi);
 // MV/MZ String.format uses %n argument identity, not encounter order.
 const format=(t,...args)=>t.replace(/%(\d+)/g,(_,n)=>args[Number(n)-1]);
 assert.equal(format(drainVi,"Alice","MP",25),"Đã lấy 25 MP của Alice!");
 assert.equal(assist.knownText("Stole 25 of Alice's MP!"),"Đã lấy 25 MP của Alice!");
 const dynamicKey="<value1> points distributed\nto everyone.",dynamicTarget="Đã chia <value1> điểm\ncho mọi người.";
 assert(assist.safeText(dynamicKey)&&assist.safePair(dynamicKey,dynamicTarget),edition+" full dynamic numeric template accepted by real dictionary guard");
 assert(!assist.safePair(dynamicKey,dynamicTarget.replace("<value1>","<value2>")),edition+" altered numeric key rejected");
 assist.mergeDictionary({[dynamicKey]:dynamicTarget});
 assert.equal(assist.knownText("32 points distributed\nto everyone."),"Đã chia 32 điểm\ncho mọi người.",edition+" persisted dynamic template resolves actual numeric value");
 const codeBitmap=new Bitmap(),pendingBefore=ctx.__YuriLive.status().pending;
 for(const unsafe of ["100 + textSize * 10","hero_hp","img/pictures/Title.png","$gameSwitches[1] = 3","\\CE[148]","Map003","<name>"]){
  assert(!assist.safeText(unsafe),edition+" raw code/asset key excluded: "+unsafe);codeBitmap.drawText(unsafe);assert.equal(codeBitmap.drawn.at(-1),unsafe);
 }
 assert.equal(ctx.__YuriLive.status().pending,pendingBefore,edition+" raw code and asset names not queued by direct bitmap hook");
 for(const label of ["Weak","Trainer","A visible custom label."])assert(assist.safeText(label));
 codeBitmap.drawText("A visible custom label.");assert.equal(ctx.__YuriLive.status().pending,pendingBefore+1,edition+" direct full bitmap label captured safely");
 let msg=new Message();msg.render("Yukine");
 assert.equal(msg.contents.drawn.join(""),"Yukine",edition+" native render must not translate name glyphs");
 assert.equal(msg.contents.measured.join(""),edition==="MV"?"YYuukkiinnee":"YuYukiki nene".replace(" ",""),edition+" native measure must use same untouched glyphs");
 // Explicit full dialogue must still translate, including a genuine one-character sentence.
 gm.add("I");assert.equal(gm._texts[0],"Tôi");
 gm.setChoices(["Hello there","I"]);assert.equal(gm._choices.join("|"),"Tôi là Yukine|Tôi",edition+" choice translation resolved once");
 gm._texts.length=0;gm.add("Hello there");
 assert.equal(gm._texts[0],"Tôi là Yukine",edition+" saved dialogue resolved exactly once");
 msg=new Message();msg.startMessage();msg.renderFrame();
 assert.equal(msg.contents.drawn.join(""),"Tôi là Yukine",edition+" dialogue not retranslated during rendering");
 let label=new Base();label.drawTextEx("Open door");assert.equal(label.contents.drawn.join(""),"Mở cửa",edition+" full visual label still translated");
 label=new Base();label.drawText("開");assert.equal(label.contents.drawn.join(""),"Mở",edition+" explicitly visible one-character label can translate");
 const direct=new Bitmap();direct.drawText("i");assert.equal(direct.drawn.join(""),"i",edition+" arbitrary individual glyph never translated");
 assert.equal(direct.measureTextWidth("a"),1,edition+" single glyph width is not translated");
 try{assist.withRawRender(()=>{throw new Error("test");});}catch(_){}assert.equal(assist.isRawRender(),false,edition+" render scope restored after an exception");
 assert.equal(label.convertEscapeCharacters("100 + textSize * 10"),"100 + textSize * 10",edition+" formula still raw");
 // Verify a raw chunk which would be a complete word out of context.
 const raw=new Base();raw.render("in");assert.equal(raw.contents.drawn.join(""),"in",edition+" chunks left alone");
 // Simulate a game plugin stripping an actor name, resizing the window
 // during placement, and leaving a face/margin offset. Wrapping must happen
 // at the final width, not the width from the earlier conversion callback.
 assist.setMvAppearance({wordWrap:true,wrapWidth:1,fontScale:1});
 gm._texts=["\x1bN<Yukine>Xin chào các bạn. Tôi sẽ tiếp tục đi tới ngôi làng phía trước."];
 msg=new Message();msg.nextWidth=38;msg.margin=5;msg.startMessage();
 const wrapped=msg._textState.text;
 assert(wrapped.includes("\n"),edition+" long message wraps after actual plugin placement");
 assert(wrapped.split("\n").every(t=>t.length<=29),edition+" every line fits actual width less margin");
 assert.equal(wrapped.replace(/\s+/g," "),"Xin chào các bạn. Tôi sẽ tiếp tục đi tới ngôi làng phía trước.",edition+" no missing text or name-marker debris");
 assist.setMvAppearance({wordWrap:false});msg=new Message();msg.nextWidth=38;msg.margin=5;msg.startMessage();
 assert(!msg._textState.text.includes("\n"),edition+" explicit wrap off respected");
 console.log("PASS "+edition+" glyph/fragment rendering, measured width, cached full dialogue, labels, formula and actual-width reflow");
}
run("MV");run("MZ");
