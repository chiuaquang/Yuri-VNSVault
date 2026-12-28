const assert=require('assert'),fs=require('fs'),vm=require('vm');
const source=fs.readFileSync('src/main/assets/tsumigeya-assist/tyrano-panel.js','utf8');
const listeners={},win={innerWidth:1200,innerHeight:640};
let host,panel,gameClicks=0,changes=0;
function find(node, predicate){if(predicate(node))return node;for(const child of node.children){const result=find(child,predicate);if(result)return result;}}
function dim(node,side,fallback){return Math.min(parseFloat(node.style[side])||fallback,Math.max(1,win[side==='width'?'innerWidth':'innerHeight']-24));}
class Element {
 constructor(tag){this.tagName=tag.toUpperCase();this.children=[];this.style={};this.hidden=false;this.events={};this.className='';this.value='';this.scrollTop=0;this.scrollHeight=100;this.clientHeight=100;this.classList={toggle(){},add(){},remove(){}};}
 appendChild(n){this.children.push(n);n.parentNode=this;return n;}
 attachShadow(){this.shadowRoot=new Element('shadow');return this.shadowRoot;}
 addEventListener(n,fn){(this.events[n]??=[]).push(fn);}
 setAttribute(){}
 set textContent(t){this.text=t;this.children=[];}
 get textContent(){return this.text||'';}
 getBoundingClientRect(){
   const expanded=panel&&!panel.hidden;
   const w=expanded?dim(panel,'width',880):120,h=expanded?dim(panel,'height',640):30;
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
function fire(target,n,data={}){const e={type:n,button:0,buttons:1,clientX:0,clientY:0,defaultPrevented:false,stopped:false,immediate:false,preventDefault(){this.defaultPrevented=true;},stopPropagation(){this.stopped=true;},stopImmediatePropagation(){this.immediate=true;this.stopped=true;},...data};for(const fn of (target===win?listeners[n]:target.events[n])||[]){fn(e);if(e.immediate)break;}return e;}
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

toggle.onclick();
const body=find(panel,e=>e.className==='body'),list=find(panel,e=>e.className==='list');
const edit=find(list,e=>e.textContent==='Ghi giá trị');
const sidebar=find(panel,e=>e.className==='sidebar');
assert(sidebar&&sidebar.tagName==='NAV');assert.equal(sidebar.children.filter(e=>e.tagName==='BUTTON').length,2,'only the existing Tyrano tools are in RPG-like sidebar');
assert(source.includes('width:min(880px,calc(100vw - 24px))'),'RPG Maker panel width cap retained with mobile fit');
list.scrollHeight=300;list.clientHeight=200;body.scrollHeight=700;body.clientHeight=350;
function route(target){const chain=[];for(let n=target;n;n=n.parentNode)chain.push(n);chain.push(host,document.body,win);return chain;}
function touchPoint(y,x=50){return {identifier:7,clientX:x,clientY:y};}
function touchEvent(type,y,node=edit){let t=touchPoint(y);return fire(win,type,{touches:type==='touchend'||type==='touchcancel'?[]:[t],changedTouches:[t],clientY:y,clientX:50,composedPath:()=>route(node)});}
function click(target,y){const e=fire(win,'click',{clientX:50,clientY:y,composedPath:()=>route(target)});if(!e.stopped){if(target===edit)edit.onclick();else gameClicks++;}return e;}
let before=changes;
touchEvent('touchstart',300);let first=touchEvent('touchmove',260);
assert(first.defaultPrevented&&first.stopped,'recognized swipe blocks game touch handling');
assert.equal(list.scrollTop,40);assert.equal(body.scrollTop,0);
touchEvent('touchmove',150);
assert.equal(list.scrollTop,100,'inner list scrolls to its own limit');
assert.equal(body.scrollTop,50,'remaining swipe scrolls outer panel continuously');
touchEvent('touchmove',90,document.body);assert.equal(body.scrollTop,110,'drag continues when finger leaves list/panel');
let ended=touchEvent('touchend',90,document.body);assert(ended.defaultPrevented&&ended.stopped);
assert(click(document.body,90).stopped&&gameClicks===0,'swipe release outside never triggers game click');
assert.equal(changes,before,'no variable edit on swipe');
list.scrollTop=0;body.scrollTop=110;
touchEvent('touchstart',120);touchEvent('touchmove',170);touchEvent('touchmove',230);touchEvent('touchend',230);
assert.equal(list.scrollTop,0);assert.equal(body.scrollTop,0,'reverse scrolling chains at the upper boundary too');
// The next genuine tap (sub-slop movement) is not eaten by swipe guard.
const value=find(list,e=>e.className==='var-input');value.value='44';
touchEvent('touchstart',100);assert(!touchEvent('touchmove',98).defaultPrevented);assert(!touchEvent('touchend',98).defaultPrevented);assert(!click(edit,98).stopped);
assert.equal(changes,before+1,'tap edit remains functional after scrolling');
// A normal real desktop mouse click is not treated as virtual cursor scrolling.
list.scrollTop=0;fire(win,'mousedown',{isTrusted:true,button:0,clientY:100,composedPath:()=>route(edit)});
fire(win,'mousemove',{isTrusted:true,buttons:1,clientY:10,composedPath:()=>route(edit)});assert.equal(list.scrollTop,0);
fire(win,'mouseup',{isTrusted:true,clientY:10,composedPath:()=>route(edit)});
// Yuri mouse pointer emits untrusted left-button drag while cursor is enabled.
fire(win,'mousedown',{isTrusted:false,button:0,clientY:300,clientX:50,composedPath:()=>route(edit)});
let virtual=fire(win,'mousemove',{isTrusted:false,buttons:1,clientY:220,clientX:50,composedPath:()=>route(edit)});
assert(virtual.stopped&&virtual.defaultPrevented);assert.equal(list.scrollTop,80);
fire(win,'mousemove',{isTrusted:false,buttons:1,clientY:170,clientX:50,composedPath:()=>route(edit)});
assert.equal(list.scrollTop,100);assert.equal(body.scrollTop,30);
fire(win,'mouseup',{isTrusted:false,clientY:170,clientX:50,composedPath:()=>route(edit)});
assert(click(edit,170).stopped&&changes===before+1,'virtual cursor drag cannot activate edit');
console.log('PASS Tyrano continuous nested touch scrolling, reverse scroll, swipe click suppression, tap editing, virtual cursor drag and RPG Maker sidebar');
