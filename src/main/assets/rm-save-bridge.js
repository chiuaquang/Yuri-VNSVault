(function () {
    'use strict';
    if (window.__tsumigeyaSaveBridgeInstalled) return;
    window.__tsumigeyaSaveBridgeInstalled = true;

    var TOKEN = window.__TSUMIGEYA_TOKEN__ || '';
    if (!TOKEN) return;

    function apiURL(name) {
        return '/__tsumigeya__/save/' + encodeURIComponent(name);
    }

    function syncGetText(name) {
        var xhr = new XMLHttpRequest();
        xhr.open('GET', apiURL(name), false);
        xhr.setRequestHeader('X-Tsumigeya-Token', TOKEN);
        xhr.send();
        if (xhr.status === 200) return xhr.responseText;
        if (xhr.status === 404) return null;
        throw new Error('Save read failed: HTTP ' + xhr.status);
    }

    function syncPutText(name, text) {
        var xhr = new XMLHttpRequest();
        xhr.open('PUT', apiURL(name), false);
        xhr.setRequestHeader('X-Tsumigeya-Token', TOKEN);
        xhr.setRequestHeader('Content-Type', 'application/octet-stream');
        xhr.send(text);
        if (xhr.status < 200 || xhr.status >= 300) {
            throw new Error('Save failed: HTTP ' + xhr.status);
        }
    }

    function syncDelete(name) {
        var xhr = new XMLHttpRequest();
        xhr.open('DELETE', apiURL(name), false);
        xhr.setRequestHeader('X-Tsumigeya-Token', TOKEN);
        xhr.send();
        if (xhr.status < 200 || xhr.status >= 300) {
            throw new Error('Save delete failed: HTTP ' + xhr.status);
        }
    }

    // The game sees a virtual directory, never Android's private path. MV
    // plugins can override localFilePath for their own native .rpgsave files.
    var MV_ROOT = '/__yuri_mv_game__/', MV_SAVE_DIR = MV_ROOT + 'save/';
    function defaultDirectory() { return MV_SAVE_DIR; }
    // Pure virtual path arithmetic for synchronous plugin path helpers. This
    // does not expose fs, OS paths, process execution, or Node outside a path
    // calculation. Restore pre-existing globals even when a plugin throws.
    function joinVirtualPath() {
        var parts = [];
        for (var i=0; i<arguments.length; i++) {
            if (typeof arguments[i] !== 'string') throw new TypeError('Expected path');
            if (arguments[i]) parts.push(arguments[i].replace(/\\/g,'/'));
        }
        if (!parts.length) return '.';
        var raw=parts.join('/'), absolute=raw.charAt(0)==='/', trailing=/\/$/.test(raw), stack=[];
        raw.split('/').forEach(function(part){
            if (!part||part==='.') return;
            if (part==='..'&&stack.length&&stack[stack.length-1]!=='..') stack.pop();
            else if (part!=='..'||!absolute) stack.push(part);
        });
        var result=(absolute?'/':'')+stack.join('/')||'.';
        return trailing&&!/\/$/.test(result)?result+'/':result;
    }
    var virtualPath = Object.freeze({join:joinVirtualPath,dirname:function(path){
        if(typeof path!=='string')throw new TypeError('Expected path');
        var value=path.replace(/\\/g,'/').replace(/\/+$/,'');
        if(!value&&path.charAt(0)==='/')return '/';
        var end=value.lastIndexOf('/');return end<0?'.':end===0?'/':value.slice(0,end);
    }});
    var virtualProcess=Object.freeze({mainModule:Object.freeze({filename:MV_ROOT+'index.html'})});
    function withVirtualPath(callback) {
        var previousRequire=Object.getOwnPropertyDescriptor(window,'require'),
            previousProcess=Object.getOwnPropertyDescriptor(window,'process'),changedRequire=false,changedProcess=false,
            utils=window.Utils,originalNw=utils&&Object.getOwnPropertyDescriptor(utils,'isNwjs'),changedNw=false,
            browser=utils&&typeof utils.isNwjs==='function'&&!utils.isNwjs();
        try {
            if(typeof window.require==='undefined') {
                Object.defineProperty(window,'require',{configurable:true,value:function(name){
                    if(name==='path')return virtualPath;
                    if(name==='process')return virtualProcess;
                    var err=new Error('Unsupported path helper module: '+name);err.code='MODULE_NOT_FOUND';throw err;
                }});changedRequire=true;
            }
            if(typeof window.process==='undefined') {
                Object.defineProperty(window,'process',{configurable:true,value:virtualProcess});changedProcess=true;
            }
            if(browser&&(changedRequire||changedProcess)) {
                Object.defineProperty(utils,'isNwjs',{configurable:true,value:function(){return false;}});changedNw=true;
            }
            return callback();
        } finally {
            if(changedNw) {if(originalNw)Object.defineProperty(utils,'isNwjs',originalNw);else delete utils.isNwjs;}
            if(changedProcess) {if(previousProcess)Object.defineProperty(window,'process',previousProcess);else delete window.process;}
            if(changedRequire) {if(previousRequire)Object.defineProperty(window,'require',previousRequire);else delete window.require;}
        }
    }
    function nativeSaveLocation(path) {
        if (typeof path !== 'string') throw new Error('Unsupported MV save path');
        path = path.replace(/\\/g, '/');
        if (path.indexOf(MV_ROOT) !== 0) throw new Error('Unsupported MV save path');
        var parts=path.slice(MV_ROOT.length).split('/'), dir=parts[0], name=parts[1];
        if(parts.length!==2||!/^[-A-Za-z0-9_]{1,64}$/.test(dir)||
           !/^[^./\\:<>"|?*\x00-\x1f][^/\\:<>"|?*\x00-\x1f]{0,180}\.rpgsave(?:\.bak)?$/i.test(name)) {
            throw new Error('Unsupported MV save filename');
        }
        return {name:name,dir:dir.toLowerCase()==='save'?null:dir};
    }
    function nativeSaveName(path) {
        var location=nativeSaveLocation(path);
        if(location.dir!==null)throw new Error('Alternate MV game save data is read-only');
        return location.name;
    }
    function standardMvFileName(savefileId) {
        if (savefileId < 0) return 'config.rpgsave';
        if (savefileId === 0) return 'global.rpgsave';
        return 'file' + savefileId + '.rpgsave';
    }
    function mvPath(SM, savefileId) {
        // Resolve the final plugin wrappers, including their own path helpers.
        return typeof SM.localFilePath === 'function'
            ? withVirtualPath(function(){return SM.localFilePath(savefileId);})
            : MV_SAVE_DIR + standardMvFileName(savefileId);
    }
    function mvFileName(SM, savefileId) {
        return nativeSaveName(mvPath(SM,savefileId));
    }
    function legacyAchievementName(savefileId, name) {
        // Yuri previously generated this wrong filename. It is unambiguous;
        // do not migrate negative custom IDs from config.rpgsave, which may
        // contain real settings. Leave existing source/legacy data intact.
        return savefileId === 'Torigoya Achievement2' && name === 'achievements.rpgsave'
            ? 'fileTorigoya Achievement2.rpgsave' : null;
    }
    function readMv(SM, id, backup) {
        var location=nativeSaveLocation(mvPath(SM,id)), suffix = backup ? '.bak' : '';
        if(location.dir!==null) {
            // Some games intentionally load a packaged template/global save
            // from a sibling game-data directory (e.g. ndata). Only fetch
            // a validated native save file from the same game origin. Never
            // route it into the editable save namespace or modify the game.
            var xhr=new XMLHttpRequest();
            xhr.open('GET','/'+encodeURIComponent(location.dir)+'/'+encodeURIComponent(location.name+suffix),false);
            xhr.setRequestHeader('X-Tsumigeya-Token',TOKEN);xhr.send();
            if(xhr.status===200)return xhr.responseText;
            if(xhr.status===404)return null;
            throw new Error('Packaged MV save read failed: HTTP '+xhr.status);
        }
        var name=location.name,data=syncGetText(name+suffix),legacy=legacyAchievementName(id,name);
        return data===null&&legacy?syncGetText(legacy+suffix):data;
    }
    function deleteMv(SM, id, backup) {
        var name = mvFileName(SM, id), suffix = backup ? '.bak' : '';
        syncDelete(name + suffix);
        var legacy = legacyAchievementName(id, name);
        if (legacy) syncDelete(legacy + suffix);
    }
    function hookLateDirectory() {
        var SM=window.StorageManager;
        if(!SM||typeof SM.saveToWebStorage!=='function'||typeof SM.localFileDirectoryPath!=='function')return;
        var original=SM.localFileDirectoryPath;
        if(original===defaultDirectory||original.__yuriVirtualPath)return;
        // Preserve the plugin's own branch/flag logic, instead of replacing
        // it with a guessed path or collapsing separate data directories.
        var wrapped=function(){var self=this,args=arguments;return withVirtualPath(function(){return original.apply(self,args);});};
        wrapped.__yuriVirtualPath=true;SM.localFileDirectoryPath=wrapped;
    }

    // UTA_CommonSave invokes desktop fs synchronously, even when MV is in a
    // browser, because the existing bridge enables StorageManager.localMode.
    // Redirect only its local save I/O; the plugin's data/codec/commands stay
    // untouched. This works without exposing Node or arbitrary filesystem APIs.
    function hookCommonSave() {
        var SM = window.StorageManager;
        if (!SM || typeof SM.saveToWebStorage !== 'function' || SM.__yuriCommonSaveBridged) return;
        var names = ['localFilePathCommonSave', 'loadFromLocalFileCommonSave', 'saveToLocalFileCommonSave',
            'localFileExistsCommonSave', 'removeLocalFileCommonSave'];
        if (!names.every(function (name) { return typeof SM[name] === 'function'; })) return;
        // UTA is frequently renamed by game authors. Identify the actual
        // desktop-I/O contract and codec, not the plugin filename.
        var fsRequire=/\brequire\s*\(\s*['"]fs['"]\s*\)/;
        var contract=[['loadFromLocalFileCommonSave',/\.readFileSync\s*\(/,/\bLZString\.decompressFromBase64\s*\(/],
            ['saveToLocalFileCommonSave',/\.writeFileSync\s*\(/,/\bLZString\.compressToBase64\s*\(/],
            ['localFileExistsCommonSave',/\.existsSync\s*\(/],['removeLocalFileCommonSave',/\.unlinkSync\s*\(/]];
        if(!contract.every(function(row){var text=Function.prototype.toString.call(SM[row[0]]);return fsRequire.test(text)&&row.slice(1).every(function(pattern){return pattern.test(text);});}))return;
        try {if(nativeSaveName(withVirtualPath(function(){return SM.localFilePathCommonSave();}))!=='common.rpgsave')return;}catch(e){return;}
        function filename(manager) {
            var name = nativeSaveName(withVirtualPath(function(){return manager.localFilePathCommonSave();}));
            if (name !== 'common.rpgsave') throw new Error('Unsupported UTA common save path');
            return name;
        }
        SM.loadFromLocalFileCommonSave = function () {
            return LZString.decompressFromBase64(syncGetText(filename(this)));
        };
        SM.saveToLocalFileCommonSave = function (json) {
            syncPutText(filename(this), LZString.compressToBase64(json));
        };
        SM.localFileExistsCommonSave = function () {
            return syncGetText(filename(this)) !== null;
        };
        SM.removeLocalFileCommonSave = function () {
            syncDelete(filename(this));
        };
        SM.__yuriCommonSaveBridged = true;
    }

    function hookStorageManager() {
        if (typeof window.StorageManager === 'undefined') return false;
        var SM = window.StorageManager;
        if (SM.__tsumigeyaBridged) return true;
        SM.__tsumigeyaBridged = true;

        // RPG Maker MZ（Promise 异步存档 API）
        if (typeof SM.saveZip === 'function' && typeof SM.loadZip === 'function') {
            SM.isLocalMode = function () { return true; };
            SM.saveZip = function (saveName, zip) {
                var fileName = saveName + '.rmmzsave';
                return fetch(apiURL(fileName), {
                    method: 'PUT',
                    headers: {
                        'X-Tsumigeya-Token': TOKEN,
                        'Content-Type': 'application/octet-stream'
                    },
                    body: zip
                }).then(function (res) {
                    if (!res.ok) throw new Error('MZ save failed: HTTP ' + res.status);
                });
            };
            SM.loadZip = function (saveName) {
                var fileName = saveName + '.rmmzsave';
                return fetch(apiURL(fileName), {
                    headers: { 'X-Tsumigeya-Token': TOKEN }
                }).then(function (res) {
                    if (!res.ok) throw new Error('MZ load failed: HTTP ' + res.status);
                    return res.text();
                });
            };
            SM.exists = function (saveName) {
                return syncGetText(saveName + '.rmmzsave') !== null;
            };
            SM.remove = function (saveName) {
                syncDelete(saveName + '.rmmzsave');
            };
            return true;
        }

        // RPG Maker MV（同步存档 API）
        if (typeof SM.saveToWebStorage === 'function') {
            SM.isLocalMode = function () { return true; };
            if(typeof SM.localFileDirectoryPath!=='function')SM.localFileDirectoryPath=defaultDirectory;
            hookLateDirectory();
            SM.saveToLocalFile = function (savefileId, json) {
                var data = LZString.compressToBase64(json);
                syncPutText(mvFileName(this, savefileId), data);
            };
            SM.loadFromLocalFile = function (savefileId) {
                var data = readMv(this, savefileId, false);
                return data !== null ? LZString.decompressFromBase64(data) : null;
            };
            SM.localFileExists = function (savefileId) {
                return readMv(this, savefileId, false) !== null;
            };
            SM.removeLocalFile = function (savefileId) {
                deleteMv(this, savefileId, false);
            };
            SM.backup = function (savefileId) {
                var data = readMv(this, savefileId, false);
                if (data !== null) syncPutText(mvFileName(this, savefileId) + '.bak', data);
            };
            SM.backupExists = SM.localFileBackupExists = function (savefileId) {
                return readMv(this, savefileId, true) !== null;
            };
            SM.loadFromLocalBackupFile = function (savefileId) {
                var data = readMv(this, savefileId, true);
                return data !== null ? LZString.decompressFromBase64(data) : null;
            };
            SM.cleanBackup = function (savefileId) {
                deleteMv(this, savefileId, true);
            };
            SM.restoreBackup = function (savefileId) {
                var data = readMv(this, savefileId, true);
                if (data !== null) {
                    syncPutText(mvFileName(this, savefileId), data);
                    deleteMv(this, savefileId, true);
                }
            };
            return true;
        }
        return false;
    }

    // Keep game plugin wrappers installed after the early StorageManager
    // interception; only the plugin's dedicated common-save helpers need
    // to be adapted after all dynamically loaded plugin scripts finish.
    if (typeof window.__YuriAfterMvPlugins === 'function') {
        window.__YuriAfterMvPlugins(function () {
            hookStorageManager();
            hookLateDirectory();
            hookCommonSave();
        });
    }
    if (!hookStorageManager()) {
        var timer = setInterval(function () {
            if (hookStorageManager()) clearInterval(timer);
        }, 30);
        window.addEventListener('load', function () {
            hookStorageManager();
        });
    }
}());
