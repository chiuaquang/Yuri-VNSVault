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
    var MV_SAVE_DIR = '/__yuri_mv_game__/save/';
    function nativeSaveName(path) {
        if (typeof path !== 'string') throw new Error('Unsupported MV save path');
        path = path.replace(/\\/g, '/');
        if (path.indexOf(MV_SAVE_DIR) !== 0) throw new Error('Unsupported MV save path');
        var name = path.slice(MV_SAVE_DIR.length);
        if (!/^[^./\\:<>"|?*\x00-\x1f][^/\\:<>"|?*\x00-\x1f]{0,180}\.rpgsave(?:\.bak)?$/i.test(name)) {
            throw new Error('Unsupported MV save filename');
        }
        return name;
    }

    function standardMvFileName(savefileId) {
        if (savefileId < 0) return 'config.rpgsave';
        if (savefileId === 0) return 'global.rpgsave';
        return 'file' + savefileId + '.rpgsave';
    }

    function mvFileName(SM, savefileId) {
        // Resolve the latest plugin wrapper at time of use, not during early
        // script loading. In particular achievements and extra new-game slots
        // use names different from the standard fileN.rpgsave convention.
        return typeof SM.localFilePath === 'function'
            ? nativeSaveName(SM.localFilePath(savefileId))
            : nativeSaveName(MV_SAVE_DIR + standardMvFileName(savefileId));
    }

    function legacyAchievementName(savefileId, name) {
        // Yuri previously generated this wrong filename. It is unambiguous;
        // do not migrate negative custom IDs from config.rpgsave, which may
        // contain real settings. Leave existing source/legacy data intact.
        return savefileId === 'Torigoya Achievement2' && name === 'achievements.rpgsave'
            ? 'fileTorigoya Achievement2.rpgsave' : null;
    }
    function readMv(SM, id, backup) {
        var name = mvFileName(SM, id), suffix = backup ? '.bak' : '';
        var data = syncGetText(name + suffix), legacy = legacyAchievementName(id, name);
        return data === null && legacy ? syncGetText(legacy + suffix) : data;
    }
    function deleteMv(SM, id, backup) {
        var name = mvFileName(SM, id), suffix = backup ? '.bak' : '';
        syncDelete(name + suffix);
        var legacy = legacyAchievementName(id, name);
        if (legacy) syncDelete(legacy + suffix);
    }

    // UTA_CommonSave invokes desktop fs synchronously, even when MV is in a
    // browser, because the existing bridge enables StorageManager.localMode.
    // Redirect only its local save I/O; the plugin's data/codec/commands stay
    // untouched. This works without exposing Node or arbitrary filesystem APIs.
    function hookCommonSave() {
        var SM = window.StorageManager;
        if (!SM || typeof SM.saveToWebStorage !== 'function' || SM.__yuriCommonSaveBridged) return;
        if (!Array.isArray(window.$plugins) || !window.$plugins.some(function (plugin) {
            return plugin && plugin.status === true && String(plugin.name).toLowerCase() === 'uta_commonsave';
        })) return;
        var names = ['localFilePathCommonSave', 'loadFromLocalFileCommonSave', 'saveToLocalFileCommonSave',
            'localFileExistsCommonSave', 'removeLocalFileCommonSave'];
        if (!names.every(function (name) { return typeof SM[name] === 'function'; })) return;
        function filename(manager) {
            var name = nativeSaveName(manager.localFilePathCommonSave());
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
            SM.localFileDirectoryPath = function () { return MV_SAVE_DIR; };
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
