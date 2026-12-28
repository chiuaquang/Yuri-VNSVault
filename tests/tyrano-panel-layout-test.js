const assert=require('assert'),fs=require('fs'),vm=require('vm');
const source=fs.readFileSync('src/main/assets/tsumigeya-assist/tyrano-panel.js','utf8');
const listeners={},win={innerWidth:1200,innerHeight:640};
let host,panel,pressed=0,changes=0;
function find(node, predicate){if(predicate(node))return node;for(const child of node.children){const result=find(child,predicate);if(result)return result;}}
function dim(node,side,fallback){return Math.min(parseFloat(node.style[side])||fallback,Math.max(1,win[side==='width'?'innerWidth':'innerHeight']-24));}
class Element {
 constructor(tag){this.tagName=tag.toUpperCase();this.children=[];this.style={};this.hidden=false;this.events={};this.className='';this.value='';this.classList={toggle(){},add(){},remove(){}};}
 appendChild(n){this.children.push(n);return n;}
 attachShadow(){this.shadowRoot=new Element('shadow');return this.shadowRoot;}
 addEventListener(n,fn){(this.events[n]??=[]).push(fn);}
 setAttribute(){}
 set textContent(t){this.text=t;this.children=[];}
 get textContent(){return this.text||'';}
 getBoundingClientRect(){
   const expanded=panel&&!panel.hidden;
   const w=expanded?dim(panel,'width',580):120,h=expanded?dim(panel,'height',560):30;
   let x=host.style.left==='auto'||!host.style.left?win.innerWidth-w-12:parseFloat(host.style.left);
   let y=parseFloat(host.style.top)||12;
   return {left:x,top:y,width:w,height:h,right:x+w,bottom:y+h};
 }
}
const document={createElement:t=>new Element(t),body:new Element('body')};
win.TsumigeyaAssist={cheats:{generation:1,ready:()=>true,list:()=>[{key:'f.money',value:42,locked:false}],set(){changes++;},where:()=>null}};
win.addEventListener=(n,fn)=>(listeners[n]??=[]).push(fn);
const context={window:win,document,console,setInterval(){},setTimeout(){},clearTimeout(){}};vm.runInNewContext(source,context);
host=find(document.body,e=>e.id==='tsumigeya-assist-panel');
panel=find(host.shadowRoot,e=>e.id==='panel');
const toggle=find(host.shadowRoot,e=>e.id==='toggle'),close=find(panel,e=>e.textContent==='Thu gọn'),topbar=find(panel,e=>e.className==='topbar'),resize=find(panel,e=>e.className==='resizer resizer-se');
function fire(target,n,data={}){const e={button:0,buttons:1,clientX:0,clientY:0,preventDefault(){},stopPropagation(){},...data};for(const fn of (target===win?listeners[n]:target.events[n])||[])fn(e);}
function inBounds(){const r=panel.getBoundingClientRect();assert(r.left>=12&&r.top>=12&&r.right<=win.innerWidth-12&&r.bottom<=win.innerHeight-12,JSON.stringify(r));}
function centered(){const r=panel.getBoundingClientRect();assert.equal(r.left,(win.innerWidth-r.width)/2);assert.equal(r.top,(win.innerHeight-r.height)/2);inBounds();}
assert(panel.hidden&&!toggle.hidden);
toggle.onclick();assert(!panel.hidden&&toggle.hidden);centered();
assert(source.includes('#toggle[hidden]{display:none!important}'),'collapsed toggle not included in expanded host bounding box');
const input=find(panel,e=>e.className==='var-input');input.value='43';find(panel,e=>e.textContent==='Ghi giá trị').onclick();assert.equal(changes,1,'existing Trainer action remains functional');
let r=panel.getBoundingClientRect();fire(topbar,'mousedown',{clientX:r.left+3,clientY:r.top+3,target:topbar});fire(win,'mousemove',{clientX:-1000,clientY:10000});fire(win,'mouseup');inBounds();assert.equal(panel.getBoundingClientRect().left,12);
r=panel.getBoundingClientRect();fire(resize,'mousedown',{clientX:r.right,clientY:r.bottom,target:resize});fire(win,'mousemove',{clientX:r.right+1500,clientY:r.bottom+1500});fire(win,'mouseup');inBounds();
close.onclick();assert(panel.hidden&&!toggle.hidden);assert.equal(host.style.right,'12px');assert.equal(host.style.left,'auto');
toggle.onclick();centered();close.onclick();
win.innerWidth=320;win.innerHeight=420;fire(win,'resize');toggle.onclick();centered();inBounds();
r=panel.getBoundingClientRect();fire(resize,'mousedown',{clientX:r.right,clientY:r.bottom,target:resize});fire(win,'mousemove',{clientX:r.right+900,clientY:r.bottom+900});fire(win,'mouseup');inBounds();
win.innerWidth=900;win.innerHeight=450;fire(win,'resize');inBounds();
close.onclick();toggle.onclick();centered();
fire(win,'keydown',{shiftKey:true,key:'F8'});assert(panel.hidden);
console.log('PASS Tyrano Trainer centered open/reopen, collapsed anchor, drag/resize bounds, narrow rotation, existing action and hotkey');
