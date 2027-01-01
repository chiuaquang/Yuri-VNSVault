'use strict';
const assert=require('assert'),fs=require('fs'),vm=require('vm');
const boot=fs.readFileSync('src/main/assets/mv-plugin-boot.js','utf8');
// Synthetic optional integration with the same explicit-unavailable contract.
const optional=`
var steamworks=require('./js/libs/greenworks');
var Archeia={Steamworks:{SceneManager_initialize:SceneManager.initialize}};
SceneManager.initialize=function(){this.initSteamworks();Archeia.Steamworks.SceneManager_initialize.call(this);};
SceneManager.initSteamworks=function(){this._steamInitialized=steamworks.initAPI();};
SceneManager.steamworksInitialized=function(){return this._steamInitialized;};
SceneManager.identity=function(){return this.steamworksInitialized()?steamworks.getSteamId():null;};
SceneManager.grant=function(callback){if(this.steamworksInitialized())steamworks.activateAchievement('fixture',callback);};`;
function fixture(source=optional,description='<Archeia_Steamworks>',status=true,networkStatus=200,realRequire){
 const listeners=[],requests=[];
 let ctx={window:null,document:{baseURI:'http://127.0.0.1:9999/',currentScript:null},URL,
  location:{origin:'http://127.0.0.1:9999'},console:{warn(){}},
  addEventListener(type,fn){assert.equal(type,'load');listeners.push(fn);},
  removeEventListener(type,fn){const i=listeners.indexOf(fn);if(i>=0)listeners.splice(i,1);},
  SceneManager:{initialize(){ctx.originalInit=true;}},
  XMLHttpRequest:function(){this.open=(m,u,a)=>{assert.equal(m,'GET');assert.equal(a,false);requests.push(u);};this.send=()=>{this.status=networkStatus;this.responseText=source;};}
 };
 ctx.window=ctx;if(realRequire)ctx.require=realRequire;vm.createContext(ctx);vm.runInContext(boot,ctx);
 const fire=target=>[...listeners].forEach(fn=>fn({target}));
 ctx.PluginManager={setup(){ctx.setupCalled=true;}};
 fire({src:'http://127.0.0.1:9999/js/rpg_managers.js'});
 // Inline manifest exercises the early PluginManager.setup wrapper too.
 ctx.$plugins=[{name:'RenamedOptionalPlatform',description,status}];ctx.PluginManager.setup(ctx.$plugins);
 assert(ctx.setupCalled);
 function evaluate(script,path='/js/plugins/RenamedOptionalPlatform.js'){
  ctx.document.currentScript={src:'http://127.0.0.1:9999'+path};
  try{return vm.runInContext(script,ctx);}finally{ctx.document.currentScript=null;}
 }
 return {ctx,requests,evaluate,finish:()=>fire(ctx.document)};
}
const f=fixture();assert.equal(f.requests.length,1);assert.equal(f.ctx.require,undefined);
assert.equal(f.evaluate('typeof require','/js/plugins/OtherPlugin.js'),'undefined');
assert.throws(()=>f.evaluate("require('fs')"),/Unsupported desktop module/);
f.evaluate(optional);f.finish();assert.equal(f.ctx.require,undefined);assert(!Object.hasOwn(f.ctx,'require'));assert.equal(f.ctx.process,undefined);
f.ctx.SceneManager.initialize();assert(f.ctx.originalInit);assert.strictEqual(f.ctx.SceneManager.steamworksInitialized(),false);assert.strictEqual(f.ctx.SceneManager.identity(),null);
let grant=false;f.ctx.SceneManager.grant(()=>{grant=true;});assert(!grant);
for(const negative of [fixture(optional,'NotSteam'),fixture(optional,'<Archeia_Steamworks>',false),fixture(optional,'<Archeia_Steamworks>',true,404),fixture(optional+'\nsteamworks.isSubscribedApp(42);')]){
 assert.throws(()=>negative.evaluate(optional),/require is not defined/);negative.finish();assert.equal(negative.ctx.require,undefined);
}
const real=()=>({initAPI:()=>true}),existing=fixture(optional,'<Archeia_Steamworks>',true,200,real);assert.strictEqual(existing.ctx.require,real);assert.equal(existing.requests.length,0);existing.evaluate(optional);existing.finish();assert.strictEqual(existing.ctx.require,real);
console.log('PASS optional Steam integration only: renamed manifest/verified source contract, failed init without identity or success; unrelated/disabled/missing/entitlement-shaped code untouched, original require preserved.');
