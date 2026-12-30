const fs=require('fs'),vm=require('vm'),assert=require('assert');
const source=fs.readFileSync('src/main/assets/tsumigeya-assist/translation.js','utf8');
let pending=new Map(), sequence=0;
const assist={read:()=>({'Hello world':'Xin chào thế giới','Start':'Bắt đầu'}),options:{displayMode:'translated'},errors:[]};
class Bitmap { constructor(){this.fontSize=24;} initialize(){} drawText(...args){return {args,size:this.fontSize};} measureTextWidth(t){return t.length*this.fontSize/24;} }
class Base {resetFontSettings(){} convertEscapeCharacters(t){return t;} }
class Msg {add(t){this.text=t;} setChoices(t){this.choices=t;} }
const ctx={TsumigeyaAssist:assist,DataManager:{onLoad(){}},Bitmap,Window_Base:Base,Game_Message:Msg,document:undefined,
setInterval:f=>{pending.set(++sequence,f);return sequence;},clearInterval:i=>pending.delete(i),setTimeout:f=>0,clearTimeout:i=>{},console,addEventListener:()=>{}};
ctx.window=ctx;
vm.runInNewContext(source,ctx);
assert.equal(assist.translationReady,true);
assert.equal(assist.dictionaryCount(),2);
const m=new Msg();m.add('Hello world');assert.equal(m.text,'Xin chào thế giới');
m.setChoices(['Start']);assert.equal(m.choices[0],'Bắt đầu');
assist.replaceDictionary({'Another line':'Dòng khác'});
m.add('Another line');assert.equal(m.text,'Dòng khác');
assert.equal(assist.dictionaryCount(),1);
console.log('PASS RPG MV/MZ message and choice hooks use and refresh the active dictionary');

const bitmap=new Bitmap();
const saved=bitmap.drawText('Another line',6,7,5,36,'center');
assert.deepEqual(saved.args,['Dòng khác',6,7,5,36,'center'],'all six native Bitmap arguments survive translation');
assert(saved.size<24,'fit Vietnamese label to its original width');
assert.equal(bitmap.fontSize,24,'native font setting restored after one draw');
assert.equal(bitmap.drawText('Dòng khác',6,7,5,36,'right').size,saved.size,'pretranslated database labels still fit');
const wrap=assist.wrapText;
assert.equal(wrap('Chào các bạn',8,s=>s.length),'Chào các\nbạn','wrap at Vietnamese word boundaries');
const colored='Hello \x1bC[1]beautiful world';
const wrapped=wrap(colored,10,s=>s.length);
assert(wrapped.includes('\x1bC[1]beautiful'),'converted RPG escape code remains intact');
assert(wrapped.replace(/\n/g,' ')===colored,'no original text lost during wrap');
const icon='Go \x1bI[12] now';
assert(wrap(icon,10,s=>s.length,8).includes('\x1bI[12]'),'icon remains unbroken');
assert(wrap('a\u0301b',1,s=>s.length).includes('a\u0301'),'combining marks stay with base glyph');
console.log('PASS native drawText alignment, pretranslated fit, word-wrap and control codes');

assert(wrap('Hello     beautiful world',10,s=>s.length).split('\n').every(line=>line.length<=10),'spacing cannot push translated text beyond available width');

// A real MV/MZ helper instance with a narrower per-game setting.
const narrower={read:()=>({'Hello':'Xin chào'}),options:{displayMode:'translated',wrapWidth:0.5},errors:[]};
const ctx2={...ctx,TsumigeyaAssist:narrower,Bitmap:class {measureTextWidth(t){return t.length;}drawText(){}},Window_Base:class {convertEscapeCharacters(t){return t;} resetFontSettings(){}},Game_Message:class {add(t){this.text=t;}setChoices(){} }};
ctx2.window=ctx2;vm.runInNewContext(source,ctx2);
const narrowed=narrower.wrapText('Chào các bạn',16,s=>s.length);
assert.equal(narrowed,'Chào các\nbạn','50% of visible width wraps earlier');
assert(narrowed.split('\n').every(l=>l.length<=8));
console.log('PASS selected Word Wrap width is applied to MV/MZ measured renderer');

// Native message-conversion path measures inline enlargement without permanently
// changing the font or discarding explicit page separators.
const assist3={read:()=>({}),options:{displayMode:'translated',fontScale:1},errors:[]};
class SizedBitmap {
    constructor(){this.fontSize=48;}
    measureTextWidth(t){return t.length*this.fontSize/4;}
    drawText(){}
}
class MessageBase {
    convertEscapeCharacters(t){return t;}
    resetFontSettings(){}
}
class WindowMessage extends MessageBase {
    constructor(){super();this.contents=new SizedBitmap();}
    contentsWidth(){return 100;}
    newLineX(){return 0;}
    standardFontSize(){return 24;}
}
let activeMessage="";
const ctx3={...ctx,TsumigeyaAssist:assist3,Bitmap:SizedBitmap,Window_Base:MessageBase,Window_Message:WindowMessage,$gameMessage:{allText:()=>activeMessage,faceName:()=>""},Game_Message:class {add(t){this.text=t;}setChoices(){} }};
ctx3.window=ctx3;vm.runInNewContext(source,ctx3);
const win=new WindowMessage();
for (const sizeCode of ['\x1b{','\x1bFS[36]']) {
    const input=sizeCode+'abcdefghijklm nop';
    activeMessage=input;const actual=win.convertEscapeCharacters(input);
    assert(actual.includes('\n'),'native message wraps enlarged font');
    assert(actual.replace(sizeCode,'').split('\n').every(s=>s.length*9<=96),'enlarged glyphs fit native width');
    assert.equal(actual.replace(/\n/g,'').replace(/ /g,''),input.replace(/ /g,''),'escape and every glyph retained');
    assert.equal(win.contents.fontSize,48,'measurement restores prior game font');
}
const pages='Before\fAfter';
activeMessage=pages;assert.equal(win.convertEscapeCharacters(pages),pages,'explicit page boundary survives');
const positioned='\x1bPX[10]abcdefghijklm nop';
activeMessage=positioned;assert.equal(win.convertEscapeCharacters(positioned),positioned,'absolute-position plugin text left unchanged');
console.log('PASS native MV/MZ inline sizes and page/control boundaries');
const fontAssist={read:()=>({}),options:{displayMode:'original',selectedFont:true,fontFamily:'YuriSelectedFont'},errors:[]};
class FontBitmap {
    constructor(){this.fontFace='GameFont';}
    initialize(){}
    _makeFontNameText(){return '20px '+this.fontFace;}
    drawText(){return this._makeFontNameText();}
    measureTextWidth(){return this._makeFontNameText();}
}
const fontCtx={...ctx,TsumigeyaAssist:fontAssist,Bitmap:FontBitmap,Window_Base:class {resetFontSettings(){} convertEscapeCharacters(t){return t;}},Game_Message:class {add(t){this.text=t;}setChoices(){}}};
fontCtx.window=fontCtx;vm.runInNewContext(source,fontCtx);
const fb=new FontBitmap();
assert.equal(fb.drawText('text',0,0,100),'20px YuriSelectedFont,GameFont');
assert.equal(fb.measureTextWidth('text'),'20px YuriSelectedFont,GameFont');
assert.equal(fb.fontFace,'GameFont');
console.log('PASS selected font reaches native MV/MZ bitmap rendering and measurement without changing game font state');

// Real Bitmap hooks cover native menus/choices and arbitrary HUD/sprite text,
// not just Window_Base.resetFontSettings. Nested measurement must scale once.
const allFont={read:()=>({}),options:{displayMode:'original',selectedFont:false,fontScale:0.92,fontSizeExplicit:false},errors:[]};
class AllBitmap {
  constructor(){this.fontSize=30;this.fontFace='OriginalGame';this.fontBold=true;}
  _makeFontNameText(){return this.fontSize+'px '+this.fontFace;}
  drawText(t,x,y,w,h,a){return {text:t,size:this.fontSize,face:this._makeFontNameText(),measured:this.measureTextWidth(String(t)),bold:this.fontBold,align:a};}
  measureTextWidth(t){return t.length*this.fontSize;}
}
const allCtx={...ctx,TsumigeyaAssist:allFont,Bitmap:AllBitmap,Window_Base:class {resetFontSettings(){} convertEscapeCharacters(t){return t;}},Game_Message:class {add(t){return t;}setChoices(){}}};
allCtx.window=allCtx;vm.runInNewContext(source,allCtx);
const any=new AllBitmap();
assert.equal(any.drawText('HUD',0,0,1000,40,'center').size,30,'original font and size unchanged without explicit setting');
const fontUrl='/__yuri_assist__/mv-font/11111111-1111-1111-1111-111111111111';
assert(allFont.setMvAppearance({selectedFont:true,mvFontUrl:fontUrl,fontSizeExplicit:true,fontScale:0.5,wordWrap:true,wrapWidth:0.6}));
for(const text of ['Menu','Choice','A\x1bC[1] controlled label',42]) {
  const result=any.drawText(text,0,0,1000,40,'center');
  assert.equal(result.size,15);assert.equal(result.face,'15px YuriMV-11111111-1111-1111-1111-111111111111,OriginalGame');
  assert.equal(result.measured,String(text).length*15,'nested draw measurement scales exactly once');
  assert.equal(result.text,text);assert.equal(result.align,'center');assert(result.bold);
  assert.equal(any.fontSize,30);assert.equal(any.fontFace,'OriginalGame');
}
assert.equal(any.measureTextWidth('ABC'),45,'standalone native measure uses selected scale too');
allFont.setMvAppearance({selectedFont:true,mvFontUrl:'/__yuri_assist__/mv-font/22222222-2222-2222-2222-222222222222',fontSizeExplicit:true,fontScale:.8,wordWrap:false,wrapWidth:1});
assert.equal(any.drawText('Save',0,0,1000,40,'left').face,'24px YuriMV-22222222-2222-2222-2222-222222222222,OriginalGame');
allFont.setMvAppearance({selectedFont:false,mvFontUrl:'',fontSizeExplicit:true,fontScale:1,wordWrap:false,wrapWidth:1});
assert.equal(any.drawText('Save',0,0,1000,40,'left').face,'30px OriginalGame','live original font and original size restore');
assert.equal(allFont.getDisplayMode(),'original','font controls do not enable translation');
console.log('PASS all native MV/MZ text uses live relative font/size, numeric text, nested measurement, original mode and revision font switch');

// A custom locale table expands <value>/<valueN> before rendering; use
// the stored template and preserve values, without feeding another provider.
assist.replaceDictionary({'You received <value> coins.':'Bạn nhận <value> xu.','<value1> / <value1> ready':'<value1> / <value1> sẵn sàng','Count %1 items':'Số lượng %1 vật phẩm'});
assert.equal(assist.knownText('You received 12 coins.'),'Bạn nhận 12 xu.');
assert.equal(assist.translate('You received 27 coins.',false),'Bạn nhận 27 xu.');
assert.equal(assist.knownText('7 / 7 ready'),'7 / 7 sẵn sàng');
assert.equal(assist.knownText('7 / 8 ready'),null);
assert.equal(assist.knownText('Count 5 items'),'Số lượng 5 vật phẩm');
console.log('PASS locale-table dynamic values use the saved template without changing values');
