const assert = require('assert');
const fs = require('fs');
const vm = require('vm');
const html = fs.readFileSync('src/main/assets/easyrpg-shell.html', 'utf8');
const script = Array.from(html.matchAll(/<script>([\s\S]*?)<\/script>/g)).pop()[1];
let tests = 0;
function check(ok, message) { assert.ok(ok, message); console.log('PASS ' + message); tests++; }
function fixture(lang, reject, available = true) {
  let listeners = {}, canvasListeners = {}, time = 0, queue = new Map(), serial = 0, resources = [], url = '', opts = null, focus = 0, init = 0, alerts = 0;
  const status = {textContent: '', style: {}};
  const ctx = {putImageData() {}}, originalPresent = ctx.putImageData;
  const canvas = {getContext(kind) {return kind==='2d'?ctx:null;}, focus() { focus++; }, addEventListener(name, cb) { canvasListeners[name] = cb; }};
  const window = {
    addEventListener(name, cb) { listeners[name] = cb; },
    alert() { alerts++; },
    __YURI_EASY_LANGUAGE__: lang,
    performance: {getEntriesByType() {return resources.map(name => ({name}));}}
  };
  const sandbox = { window, performance: window.performance, document: {getElementById(id) {return id === 'canvas' ? canvas : status;}},
    location:{pathname:'/__tsumigeya__/easyrpg/index.html', search:'?session=private-token'},
    history:{replaceState(a,b,c) {url=c;}},
    Date:{now(){return time;}}, setTimeout(cb,ms){queue.set(++serial,{cb,t:time+ms});return serial;},clearTimeout(id){queue.delete(id);},
    createEasyRpgPlayer: available ? (args => {opts=args;return reject ? Promise.reject(new Error('failed to compile')) : Promise.resolve({initApi(){init++;}});}) : undefined,
    encodeURIComponent, console, Promise
  };
  vm.runInNewContext(script,sandbox);
  return { status, window, listeners, canvasListeners, start: async () => {listeners.load();await Promise.resolve();await Promise.resolve();await Promise.resolve();},
    tick(ms) {const end = time+ms;for(;;){let entry=null;for(const [k,v] of queue) if(v.t<=end&&(!entry||v.t<entry[1].t))entry=[k,v];if(!entry)break;queue.delete(entry[0]);time=entry[1].t;entry[1].cb();}time=end;},
    addResource(name){resources.push('http://127.0.0.1:1234/__tsumigeya__/easyrpg/games/default/'+name);},
    paint(nonblack) { const img = {data:new Uint8ClampedArray(1024)}; for(let i=0;i<img.data.length;i+=4){img.data[i]=nonblack?80:0;img.data[i+3]=255;} canvas.getContext('2d').putImageData(img,0,0); }, get probeDetached(){return ctx.putImageData===originalPresent;},
    get url(){return url;},get options(){return opts;},get init(){return init;},get focus(){return focus;},get alerts(){return alerts;}
  };
}
(async () => {
  const app=fixture('Yuri-VNSVault',false);await app.start();
  check(app.url.endsWith('?game=default&language=Yuri-VNSVault')&&!app.url.includes('session'), 'Boot supplies only official game/language CLI arguments');
  check(app.init===1 && app.focus===1 && app.status.style.display!=='none', 'Module ready does not hide status before game data loads');
  app.addResource('index.json');app.addResource('RPG_RT.ldb');app.tick(500);
  check(app.status.style.display!=='none', 'Wait for critical map tree as well as database');
  app.addResource('RPG_RT.lmt');app.tick(500);check(app.status.style.display!=='none','Critical URL sightings alone do not clear status');
  app.paint(false);app.tick(500);check(app.status.style.display!=='none','Black SDL frame does not establish visible render');
  app.paint(true);app.tick(500);check(app.status.style.display==='none'&&app.probeDetached,'Nonblack SDL frame after data and runtime clears status and unhooks probe');
  app.canvasListeners.webglcontextlost({preventDefault(){}});
  check(app.status.textContent.includes('khôi phục'),'Context loss explicitly indicates recovery');
  app.canvasListeners.webglcontextrestored();check(app.status.style.display==='none','Context restoration clears recovery hint');
  app.options.onAbort('runtime exception');check(app.status.textContent.includes('đã dừng'),'Native abort remains visible instead of black');
  app.canvasListeners.pointerdown();check(app.status.style.display!=='none','Input cannot dismiss fatal error');
  const noLang=fixture('abc&evil=1',false);await noLang.start();check(noLang.url.endsWith('?game=default'),'Invalid generated language cannot inject CLI arguments');
  noLang.tick(20500);check(noLang.status.textContent.includes('Chưa nhận khung hình SDL')&&noLang.probeDetached,'Silent asset timeout shows actionable hint');
  noLang.window.alert('Error:\nMissing asset\nEasyRPG Player will close now.');check(noLang.alerts===1&&noLang.status.textContent.includes('báo lỗi'),'Fatal native alert preserved and persistent status shown');
  const rejected=fixture('',true);await rejected.start();check(rejected.status.textContent.includes('failed to compile'),'WASM startup promise rejection visible');
  const absent=fixture('',false,false);await absent.start();check(absent.status.textContent.includes('Không tải được engine'),'Missing JS diagnostics visible');
  console.log('EasyRPG boot tests: '+tests+' passed');
})().catch(err=>{console.error(err);process.exitCode=1;});
