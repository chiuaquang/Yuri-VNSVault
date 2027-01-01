'use strict';
const fs=require('fs'),vm=require('vm'),assert=require('assert');
const script=fs.readFileSync('src/main/assets/tsumigeya-assist/translation.js','utf8');
const live=fs.readFileSync('src/main/assets/tsumigeya-assist/live.js','utf8');
const dictionary={"日本語の一行目。\n日本語の二行目。\n日本語の三行目。":"Dòng đầu.\n\nDòng cuối.","First localized sentence.":"Câu đầu được dịch.","Second localized sentence.":"Câu thứ hai.","Third localized sentence.":"Câu thứ ba.","Continue with the quest":"Tiếp tục nhiệm vụ","A named actor":"Nhân vật"};
let c={console, setInterval:()=>1,clearInterval(){},setTimeout:()=>1,clearTimeout(){},TsumigeyaAssist:{read:()=>dictionary,errors:[],options:{displayMode:'translated',wordWrap:false,fontScale:1}},fetch:async()=>{throw Error('no provider in fixture')}};
c.window=c;vm.createContext(c);
vm.runInContext(`
function Bitmap(){this.fontSize=28;this.text='';} Bitmap.prototype.drawText=function(t){this.text=t};Bitmap.prototype.measureTextWidth=function(t){return String(t).length};
function Window_Base(){this.contents=new Bitmap()} Window_Base.prototype.convertEscapeCharacters=function(t){return t};Window_Base.prototype.drawText=function(t){this.contents.drawText(t)};
function Game_Message(){this.clear()} Game_Message.prototype.clear=function(){this._texts=[];this._choices=[]};Game_Message.prototype.add=function(t){this._texts.push(t)};Game_Message.prototype.setChoices=function(c){this._choices=c};Game_Message.prototype.allText=function(){return this._texts.join('\\n')};Game_Message.prototype.isBusy=function(){return false};
function Game_Interpreter(){} Game_Interpreter.prototype.command101=function(){let i=this._index+1;while(this._list[i]&&this._list[i].code===401) $gameMessage.add(this._list[i++].parameters[0]);if(this._list[i]&&this._list[i].code===102)$gameMessage.setChoices(this._list[i].parameters[0]);return true};
var $gameMessage=new Game_Message(),DataManager={onLoad:function(){}};
var L10nMV={EventCode:{Dialog:401,Choice:102,ChoiceWhen:402,ScrollText:405},ApplyStatus:{OK:0,StringsNotValid:1,EventsNotValid:2,CountNotMatch:3},LoadL10nDataFile(){},MergeCommonEventsData(){},MergeMapEventsData(){},ApplyToEventList:function(overlay,list){
 // Representative positional overlay contract: empty base rows are skipped,
 // choices consume an array and must never receive a text string instead.
 let at=0;for(const cmd of list){if(cmd.code===401&&cmd.parameters[0])cmd.parameters[0]=overlay[at++];else if(cmd.code===102){const choices=overlay[at++];if(!Array.isArray(choices))throw TypeError('choice slot mismatch');cmd.parameters[0]=choices.slice();}}return at;
}};
var $dataCommonEvents=[null,{list:[{code:101,parameters:['',0,0,2]},{code:401,parameters:['日本語の一行目。']},{code:401,parameters:['日本語の二行目。']},{code:401,parameters:['日本語の三行目。']},{code:102,parameters:[['進む']]},{code:0,parameters:[]}]}];
var $dataActors=[null,{name:'A named actor',characterName:'Actor1'}];
`,c);
vm.runInContext(script,c);vm.runInContext(live,c);
assert(c.TsumigeyaAssist.translationReady);
const base=JSON.stringify(c.$dataCommonEvents);
vm.runInContext('DataManager.onLoad($dataCommonEvents)',c);
assert.equal(JSON.stringify(c.$dataCommonEvents),base,'base text and choice slots unchanged despite cached empty middle line');
vm.runInContext(`L10nMV.ApplyToEventList(['First localized sentence.','Second localized sentence.','Third localized sentence.',['Continue with the quest']],$dataCommonEvents[1].list);DataManager.onLoad($dataCommonEvents);DataManager.onLoad($dataActors);`,c);
const localized=JSON.stringify(c.$dataCommonEvents);
assert.equal(c.$dataActors[1].name,'A named actor');
assert.equal(c.$dataCommonEvents[1].list[2].parameters[0],'Second localized sentence.');
vm.runInContext(`var gi=new Game_Interpreter();gi._index=0;gi._list=$dataCommonEvents[1].list;gi.command101();var hud=new Window_Base();hud.drawText($dataActors[1].name);`,c);
assert.equal(c.$gameMessage._texts.join('|'),'Câu đầu được dịch.|Câu thứ hai.|Câu thứ ba.');
assert.equal(c.$gameMessage._choices[0],'Tiếp tục nhiệm vụ');assert.equal(c.hud.contents.text,'Nhân vật');
assert.equal(JSON.stringify(c.$dataCommonEvents),localized,'runtime original event and choice slots preserved');
c.TsumigeyaAssist.mergeDictionary({'First localized sentence.':'Câu cập nhật.'});assert.equal(JSON.stringify(c.$dataCommonEvents),localized,'dictionary refresh cannot rewrite localized event slots');
// The original localized overlay may be shorter than its event after
// a game update. Never apply a partial positional merge or corrupt choices.
let mismatch=vm.runInContext("L10nMV.ApplyToEventList(['Too few lines.'],$dataCommonEvents[1].list)",c);
assert.equal(mismatch,3);assert.equal(JSON.stringify(c.$dataCommonEvents),localized);
console.log('PASS short native overlay rejected atomically, unchanged event and choice');
c.TsumigeyaAssist.setDisplayMode('original');assert.equal(JSON.stringify(c.$dataCommonEvents),localized,'original mode does not restore obsolete Japanese data');
console.log('PASS L10nMV sparse overlay gets raw base commands, visible selected-language translation, safe choice shape and mode switch');

// A plugin or unusual imported event can contain a non-string first
// dialogue row. Generic MV/MZ must never spin in onLoad or rewrite it.
vm.runInContext(`L10nMV=null;$dataMap={events:[null,{pages:[{list:[{code:401,parameters:[null]},{code:405,parameters:[["not text"]]},{code:401,parameters:["First localized sentence."]}]}]}]};DataManager.onLoad($dataMap);`,c,{timeout:1000});
assert.equal(c.$dataMap.events[1].pages[0].list[0].parameters[0],null);
assert.equal(JSON.stringify(c.$dataMap.events[1].pages[0].list[1].parameters[0]),'["not text"]');
assert.equal(c.$dataMap.events[1].pages[0].list[2].parameters[0],"First localized sentence.");
console.log('PASS generic malformed MV dialogue does not hang render thread or mutate non-text');
