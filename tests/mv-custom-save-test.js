'use strict';
// Original synthetic fixtures for the plugin save API contracts. No game data.
const assert = require('assert'), vm = require('vm'), fs = require('fs');
const assets = 'src/main/assets/';
function fixture(withNode, enabledCommon = true) {
    const files = new Map(), packaged=new Map(), callbacks = [], calls = [];
    let readStatus = 0, writeStatus = 0, deleteStatus = 0;
    function Xhr() {}
    Xhr.prototype.open = function(method, url, async) {
        assert.strictEqual(async, false);
        this.method = method;
        this.packaged=!url.startsWith('/__tsumigeya__/save/');
        if(this.packaged){assert.strictEqual(method,'GET');this.filename=decodeURIComponent(url);assert(/^\/[A-Za-z0-9_-]+\/[^/]+\.rpgsave(?:\.bak)?$/i.test(this.filename));}
        else {this.filename=decodeURIComponent(url.slice('/__tsumigeya__/save/'.length));assert(!this.filename.includes('/')&&!this.filename.includes('\\'));}
    };
    Xhr.prototype.setRequestHeader = function(key, value) {
        if (key === 'X-Tsumigeya-Token') assert.strictEqual(value, 'token');
    };
    Xhr.prototype.send = function(body) {
        calls.push([this.method, this.filename]);
        if (this.method === 'PUT') {
            this.status = writeStatus || 200;
            if (!writeStatus) files.set(this.filename, body);
        } else if (this.method === 'DELETE') {
            this.status = deleteStatus || 200;
            if (!deleteStatus) files.delete(this.filename);
        } else {
            const source=this.packaged?packaged:files;
            this.status = readStatus || (source.has(this.filename) ? 200 : 404);
            if (this.status === 200) this.responseText = source.get(this.filename);
        }
    };
    const ctx = {
        XMLHttpRequest: Xhr, __TSUMIGEYA_TOKEN__: 'token',
        __YuriAfterMvPlugins(cb) { callbacks.push(cb); },
        Utils: { isNwjs() { return typeof ctx.require==='function'&&typeof ctx.process==='object'; } },
        LZString: { compressToBase64(s) { return Buffer.from(s).toString('base64'); },
            decompressFromBase64(s) { return s === null ? '' : Buffer.from(s, 'base64').toString(); } },
        $plugins: [{name: 'RenamedSharedSave', status: true}],
        StorageManager: {
            saveToWebStorage() { throw Error('unexpected web storage'); },
            localFileDirectoryPath() { return ctx.require('path').join('/__yuri_mv_game__','save/'); },
            localFilePath(id) { return this.localFileDirectoryPath() + (id < 0 ? 'config.rpgsave' : id === 0 ? 'global.rpgsave' : `file${id}.rpgsave`); },
            save(id, json) { return this.saveToLocalFile(id, json); },
            load(id) { return this.loadFromLocalFile(id); },
        },
    };
    ctx.window = ctx; vm.createContext(ctx);
    if (withNode) vm.runInContext(fs.readFileSync(assets+'mv-node-compat.js','utf8'),ctx);
    vm.runInContext(fs.readFileSync(assets+'rm-save-bridge.js','utf8'),ctx);
    const sm = ctx.StorageManager, priorPath = sm.localFilePath;
    // Simulate late-installed RPG Maker plugins with named/negative custom IDs.
    sm.localFilePath = function(id) {
        if (id === 'Torigoya Achievement2') return this.localFileDirectoryPath()+'achievements.rpgsave';
        if (id === -1001) return this.localFileDirectoryPath()+'AnotherNewGameMk2.rpgsave';
        return priorPath.call(this,id);
    };
    // Late native path logic keeps alternate game-provided template data distinct.
    vm.runInContext(`StorageManager.localFileDirectoryPath=function(alternate){
        if(Utils.isNwjs())throw Error('false NW.js');
        const path=require('path');return path.join(path.dirname(process.mainModule.filename),alternate?'seed_files/':'save/');
    };`,ctx);
    const customPath=sm.localFilePath;
    sm.localFilePath=function(id){if(id===999)return this.localFileDirectoryPath(true)+'global.rpgsave';return customPath.call(this,id);};
    sm.localFilePathCommonSave = function() { return this.localFileDirectoryPath()+'common.rpgsave'; };
    // Renamed UTA-style contract with desktop calls in the source. Inactive
    // unrelated shapes must remain untouched, even with matching method names.
    if(enabledCommon) vm.runInContext(`
        StorageManager.loadFromLocalFileCommonSave=function(){var f=require('fs');return LZString.decompressFromBase64(f.readFileSync(this.localFilePathCommonSave(),'utf8'));};
        StorageManager.saveToLocalFileCommonSave=function(value){var f=require('fs');f.writeFileSync(this.localFilePathCommonSave(),LZString.compressToBase64(value));};
        StorageManager.localFileExistsCommonSave=function(){return require('fs').existsSync(this.localFilePathCommonSave());};
        StorageManager.removeLocalFileCommonSave=function(){require('fs').unlinkSync(this.localFilePathCommonSave());};`,ctx);
    else for(const method of ['loadFromLocalFile','saveToLocalFile','localFileExists','removeLocalFile']) sm[method+'CommonSave']=function(){throw Error('desktop fs plugin helper was not bridged');};
    sm.existsCommonSave = function() { return this.localFileExistsCommonSave(); };
    sm.saveCommonSave = function(json) { return this.saveToLocalFileCommonSave(json); };
    sm.loadCommonSave = function() { return this.loadFromLocalFileCommonSave(); };
    sm.removeCommonSave = function() { return this.removeLocalFileCommonSave(); };
    callbacks.forEach(cb=>cb());
    return {ctx,sm,files,packaged,calls, failRead(n){readStatus=n;}, failWrite(n){writeStatus=n;}, failDelete(n){deleteStatus=n;}};
}
for (const withNode of [false,true]) {
    const {ctx,sm,files,packaged,calls,failRead,failWrite,failDelete} = fixture(withNode);
    assert.strictEqual(sm.localFileDirectoryPath(),'/__yuri_mv_game__/save/');
    assert.strictEqual(ctx.Utils.isNwjs(),false);
    if (!withNode) assert.strictEqual(ctx.require,undefined);
    else {
        const path=ctx.require('path');
        assert.strictEqual(path.join('/__yuri_mv_game__','save/'),'/__yuri_mv_game__/save/');
        assert.strictEqual(path.join('a','..','b'), 'b');
        assert.strictEqual(path.join('/a','../..','b/'), '/b/');
        assert.strictEqual(path.join('a','..',''), '.');
        assert.throws(()=>path.join('/a',1),/Expected path/);
    }
    assert(!sm.localFileExists(999));
    packaged.set('/seed_files/global.rpgsave',ctx.LZString.compressToBase64('seed'));
    files.set('global.rpgsave',ctx.LZString.compressToBase64('private'));
    assert.strictEqual(sm.load(999),'seed');assert.strictEqual(sm.load(0),'private');
    assert.throws(()=>sm.save(999,'wrong'),/read-only/);assert.throws(()=>sm.removeLocalFile(999),/read-only/);
    assert.strictEqual(sm.load(999),'seed');assert.strictEqual(sm.load(0),'private');
    if(!withNode){assert.equal(ctx.require,undefined);assert.equal(ctx.process,undefined);}
    sm.save(-1,'{"config":1}'); sm.save(-1001,'{"extra":2}');
    assert.strictEqual(sm.load(-1),'{"config":1}');
    assert.strictEqual(sm.load(-1001),'{"extra":2}');
    assert(files.has('config.rpgsave')&&files.has('AnotherNewGameMk2.rpgsave'));
    const aid='Torigoya Achievement2',legacy='fileTorigoya Achievement2.rpgsave';
    files.set(legacy,ctx.LZString.compressToBase64('{"unlockInfo":[]}'));
    assert(sm.localFileExists(aid));
    assert.strictEqual(sm.load(aid),'{"unlockInfo":[]}');
    sm.save(aid,'{"unlockInfo":[[1,true]]}');
    assert(files.has('achievements.rpgsave')&&files.has(legacy));
    sm.backup(aid); assert(sm.localFileBackupExists(aid));
    assert.strictEqual(sm.loadFromLocalBackupFile(aid),'{"unlockInfo":[[1,true]]}');
    sm.save(aid,'changed'); sm.restoreBackup(aid);
    assert.strictEqual(sm.load(aid),'{"unlockInfo":[[1,true]]}');
    assert(!sm.backupExists(aid));
    assert(!sm.existsCommonSave()); assert.strictEqual(sm.loadCommonSave(),'');
    sm.saveCommonSave('{"switch":true,"name":"Việt"}');
    assert(sm.existsCommonSave()); assert(files.has('common.rpgsave'));
    assert.strictEqual(sm.loadCommonSave(),'{"switch":true,"name":"Việt"}');
    failRead(403); assert.throws(()=>sm.existsCommonSave(),/HTTP 403/); failRead(0);
    failWrite(500); assert.throws(()=>sm.saveCommonSave('bad'),/HTTP 500/); failWrite(0);
    assert.strictEqual(sm.loadCommonSave(),'{"switch":true,"name":"Việt"}');
    failDelete(500); assert.throws(()=>sm.removeCommonSave(),/HTTP 500/); failDelete(0);
    assert(sm.existsCommonSave()); sm.removeCommonSave(); assert(!sm.existsCommonSave());
    sm.removeLocalFile(aid); assert(!sm.localFileExists(aid));
    const before=calls.length, original=sm.localFilePath;
    for (const bad of ['../outside.rpgsave','/etc/passwd','/wrong/save.rpgsave','/__yuri_mv_game__/save/../outside.rpgsave','/__yuri_mv_game__/save/plugin.js','/__yuri_mv_game__/save/a/b.rpgsave']) {
        sm.localFilePath=()=>bad; assert.throws(()=>sm.save(1,'x'),/Unsupported MV save/);
    }
    sm.localFilePath=original;
    sm.localFilePathCommonSave=()=>sm.localFileDirectoryPath()+'file1.rpgsave';
    assert.throws(()=>sm.saveCommonSave('wrong'),/Unsupported UTA common save path/);
    assert.strictEqual(calls.length,before);
}
const disabled=fixture(false,false);
assert.throws(()=>disabled.sm.existsCommonSave(),/desktop fs plugin helper/);
console.log('PASS MV native custom slot paths, isolated config/achievements/new game + common save, no false NW.js, safe backup/error/delete and denied arbitrary file paths (with and without Node compatibility).');
