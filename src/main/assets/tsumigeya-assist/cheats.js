(function () {
    'use strict';
    var assist = window.TsumigeyaAssist;
    var locks = Object.create(null), scan = null, noClip = false, noEncounter = false, speed = 1, movement = null, resetRevision = 0;
    var holdTurboEnabled = true, holdTurboSpeed = 3, holdTurboActive = false, skipAnimationMode = 'off', recollectionBackup = null;
    var RECOLLECTION_RE = /回想|cg|シーン|scene|gallery|ギャラリー|思い出|エロ|recoll|album|アルバム|鑑賞|閲覧|全開放|全解放/i;
    var api = assist.cheats = {};
    function effectiveSpeed() { return holdTurboEnabled && holdTurboActive ? Math.max(speed, holdTurboSpeed) : speed; }
    function shouldSkipAnimation() { return skipAnimationMode === 'always' || (skipAnimationMode === 'fast' && effectiveSpeed() > 1); }
    api.ready = function () { return !!(window.$gameParty && window.$gameVariables && window.$gameSwitches && window.$gamePlayer && window.$gameMap && $gameMap.mapId() > 0 && !(window.Scene_Title && SceneManager._scene instanceof Scene_Title)); };
    function ready() { if (!api.ready()) throw new Error('Hãy vào game hoặc tải bản lưu trước.'); }
    function integer(value, min, max) {
        var n = Number(value);
        if (!isFinite(n) || Math.floor(n) !== n || n < min || n > max) throw new Error('Nhập ' + min + ' đến ' + max + ' (số nguyên).');
        return n;
    }
    function scalar(value) {
        if (typeof value === 'number' && isFinite(value) && Math.abs(value) <= 9007199254740991) return value;
        if (typeof value === 'boolean' || (typeof value === 'string' && value.length <= 4096)) return value;
        throw new Error('Chỉ sửa số hữu hạn, boolean hoặc văn bản ngắn; không ghi đè đối tượng phức hợp.');
    }
    function actor(id) { var a = $gameActors.actor(integer(id, 1, ($dataActors || []).length - 1)); if (!a) throw new Error('Không tìm thấy nhân vật.'); return a; }
    function item(kind, id) {
        var list = kind === 'items' ? $dataItems : kind === 'weapons' ? $dataWeapons : kind === 'armors' ? $dataArmors : null;
        if (!list) throw new Error('Loại vật phẩm không hợp lệ.');
        var i = list[integer(id, 1, list.length - 1)]; if (!i) throw new Error('Không tìm thấy vật phẩm.'); return i;
    }
    function tableOf(kind) {
        var list = kind === 'items' ? window.$dataItems : kind === 'weapons' ? window.$dataWeapons : kind === 'armors' ? window.$dataArmors : null;
        if (!list) throw new Error('Loại vật phẩm không hợp lệ.');
        return list;
    }
    function itemKey(kind, id) { return 'item:' + kind + ':' + id; }
    // 分栏来自数据库自己的类型表，标题跟随游戏术语，不硬编码。
    api.itemTabs = function () {
        ready();
        var sys = window.$dataSystem || {}, tabs = [{ kind: 'items', sub: 1, title: 'Vật phẩm' }];
        var seen = Object.create(null);
        (window.$dataArmors || []).forEach(function (a) { if (a && a.etypeId > 0) seen['armors:' + a.etypeId] = a.etypeId; });
        (window.$dataWeapons || []).forEach(function (w) { if (w && w.wtypeId > 0) seen['weapons:' + w.wtypeId] = w.wtypeId; });
        Object.keys(seen).sort().forEach(function (id) {
            var kind = id.split(':')[0], n = seen[id];
            var title = kind === 'armors' ? ((sys.armorTypes && sys.armorTypes[n]) || 'Giáp ' + n)
                                          : ((sys.weaponTypes && sys.weaponTypes[n]) || 'Vũ khí ' + n);
            tabs.push({ kind: kind, sub: n, title: title });
        });
        tabs.push({ kind: 'items', sub: 2, title: 'Vật phẩm quan trọng' });
        return tabs;
    };
    api.catalog = function (kind, sub) {
        ready();
        var list = tableOf(kind), mode = sub === undefined || sub === null ? null : Number(sub);
        return list.filter(function (entry) {
            if (!entry) return false;
            if (mode === null) return true;
            if (kind === 'items') return entry.itypeId === mode;
            if (kind === 'armors') return entry.etypeId === mode;
            return entry.wtypeId === mode;
        }).map(function (entry) {
            var key = itemKey(kind, entry.id);
            return {
                id: entry.id, key: key,
                name: entry.name || 'Chưa đặt tên',
                desc: entry.description || '',
                value: $gameParty.numItems(entry),
                max: $gameParty.maxItems(entry),
                locked: locks[key] !== undefined
            };
        });
    };
    api.list = function (kind) {
        ready();
        if (kind === 'variables' || kind === 'switches') {
            var names = kind === 'variables' ? $dataSystem.variables : $dataSystem.switches;
            return names.map(function (name, id) { return { id: id, name: name || 'Chưa đặt tên', value: kind === 'variables' ? $gameVariables.value(id) : $gameSwitches.value(id), key: kind + ':' + id }; }).slice(1);
        }
        var list = { items: window.$dataItems, weapons: window.$dataWeapons, armors: window.$dataArmors, actors: window.$dataActors, maps: window.$dataMapInfos, common: window.$dataCommonEvents }[kind];
        if (!list) throw new Error('Kiểu dữ liệu chưa biết.');
        return list.filter(Boolean).map(function (entry) {
            var value = ['items', 'weapons', 'armors'].indexOf(kind) >= 0 ? $gameParty.numItems(entry) : '';
            return { id: entry.id, name: entry.name || 'Chưa đặt tên', value: value };
        });
    };
    api.get = function (key) {
        ready(); var p = key.split(':'), id = Number(p[1]);
        if (key === 'gold') return $gameParty.gold();
        if (p[0] === 'item') return $gameParty.numItems(item(p[1], Number(p[2])));
        if (p[0] === 'variables') return $gameVariables.value(integer(id, 1, $dataSystem.variables.length - 1));
        if (p[0] === 'switches') return $gameSwitches.value(integer(id, 1, $dataSystem.switches.length - 1));
        if (p[0] === 'actor') {
            var a = actor(id);
            if (['hp', 'mp', 'tp', 'level'].indexOf(p[2]) >= 0) return a[p[2]];
            if (/^param[0-7]$/.test(p[2])) return a.param(Number(p[2].slice(5)));
        }
        throw new Error('Không hỗ trợ sửa mục tiêu này.');
    };
    api.set = function (key, value) {
        ready(); var p = key.split(':'), id = Number(p[1]);
        if (key === 'gold') { var gold = integer(value, 0, $gameParty.maxGold()); $gameParty.gainGold(gold - $gameParty.gold()); return; }
        if (p[0] === 'item') {
            var held = item(p[1], Number(p[2])), cap = $gameParty.maxItems(held);
            var want = integer(value, 0, cap);
            $gameParty.gainItem(held, want - $gameParty.numItems(held));
            return;
        }
        if (p[0] === 'variables') { scalar(value); if (typeof value === 'number' && Math.floor(value) !== value) throw new Error('Engine này chỉ lưu biến số nguyên.'); $gameVariables.setValue(integer(id, 1, $dataSystem.variables.length - 1), value); return; }
        if (p[0] === 'switches') { if (typeof value !== 'boolean') throw new Error('Công tắc chỉ có thể đặt true hoặc false.'); $gameSwitches.setValue(integer(id, 1, $dataSystem.switches.length - 1), value); return; }
        if (p[0] === 'actor') {
            var a = actor(id), field = p[2];
            if (field === 'hp') a.setHp(integer(value, 0, a.mhp));
            else if (field === 'mp') a.setMp(integer(value, 0, a.mmp));
            else if (field === 'tp') a.setTp(integer(value, 0, a.maxTp()));
            else if (field === 'level') a.changeLevel(integer(value, 1, a.maxLevel()), false);
            else if (/^param[0-7]$/.test(field)) {
                var n = Number(field.slice(5));
                var minimum = typeof a.paramMin === 'function' ? a.paramMin(n) : 0;
                var maximum = typeof a.paramMax === 'function' ? a.paramMax(n) : 999999;
                var target = integer(value, minimum, maximum), delta = target - a.param(n);
                if (typeof a.paramBase === 'function' && typeof a.paramPlus === 'function' && typeof a.paramRate === 'function' && typeof a.paramBuffRate === 'function') {
                    var rate = a.paramRate(n) * a.paramBuffRate(n);
                    if (!isFinite(rate) || rate <= 0) throw new Error('Hệ số thuộc tính hiện tại không thể đặt trực tiếp.');
                    delta = target / rate - (a.paramBase(n) + a.paramPlus(n));
                }
                if (!isFinite(delta)) throw new Error('Hệ số hiện tại làm phần tăng vượt phạm vi an toàn.');
                a.addParam(n, delta);
                if (a.param(n) !== target) { a.addParam(n, -delta); throw new Error('Plugin game giới hạn thay đổi thuộc tính; đã hoàn tác lần sửa này.'); }
            }
            else throw new Error('Thuộc tính nhân vật không được hỗ trợ.');
            return;
        }
        throw new Error('Không hỗ trợ sửa mục tiêu này.');
    };
    api.lock = function (key, value) { api.set(key, value); locks[key] = { value: value }; };
    api.unlock = function (key) { delete locks[key]; };
    api.locks = function () { return Object.keys(locks).map(function (key) { return { key: key, value: locks[key].value }; }); };
    api.inventory = function (kind, id, count) { ready(); var i = item(kind, id); $gameParty.gainItem(i, integer(count, 0, $gameParty.maxItems(i)) - $gameParty.numItems(i)); };
    api.nudge = function (kind, id, delta) {
        ready();
        var i = item(kind, id), cap = $gameParty.maxItems(i);
        var next = Math.max(0, Math.min(cap, $gameParty.numItems(i) + integer(delta, -999999, 999999)));
        $gameParty.gainItem(i, next - $gameParty.numItems(i));
        return next;
    };
    api.setAll = function (kind, sub, value) {
        ready();
        var target = integer(value, 0, 999999), changed = 0;
        api.catalog(kind, sub).forEach(function (row) {
            var i = item(kind, row.id), want = Math.min(target, $gameParty.maxItems(i));
            $gameParty.gainItem(i, want - $gameParty.numItems(i));
            changed++;
        });
        return changed;
    };
    // 装备直接写槽位：走 changeEquip 会从背包里扣掉一件装备。
    api.equips = function (actorID) {
        ready();
        var a = actor(actorID), slots = typeof a.equipSlots === 'function' ? a.equipSlots() : [];
        var types = (window.$dataSystem && $dataSystem.equipTypes) || [];
        return slots.map(function (etypeId, index) {
            var held = a._equips && a._equips[index], id = held && held._itemId ? held._itemId : 0;
            var kind = etypeId === 1 ? 'weapons' : 'armors';
            var table = kind === 'weapons' ? window.$dataWeapons : window.$dataArmors;
            return {
                index: index, etypeId: etypeId, kind: kind, id: id,
                slot: etypeId === 1 ? 'Vũ khí' : (types[etypeId] || 'Ô trang bị ' + etypeId),
                name: id && table && table[id] ? table[id].name : '(Trống)'
            };
        });
    };
    api.equip = function (actorID, index, kind, itemID) {
        ready();
        var a = actor(actorID), slot = integer(index, 0, 9), n = Number(itemID) || 0;
        if (!a._equips || !a._equips[slot] || typeof a._equips[slot].setObject !== 'function') throw new Error('Engine hiện tại không hỗ trợ đổi trang bị trực tiếp.');
        var entry = n ? item(kind, n) : null;
        if (entry && typeof a.canEquip === 'function' && !a.canEquip(entry)) throw new Error('Nhân vật không thể dùng trang bị này.');
        a._equips[slot].setObject(entry);
        if (typeof a.refresh === 'function') a.refresh();
        return api.equips(actorID);
    };
    api.recover = function () { ready(); $gameParty.members().forEach(function (a) { a.recoverAll(); }); };
    api.battle = function (mode) {
        ready(); if (!$gameParty.inBattle()) throw new Error('Hiện không trong trận chiến.');
        if (mode !== 'win' && mode !== 'escape') throw new Error('Thao tác chiến đấu không hợp lệ.');
        var scene = SceneManager._scene;
        if (!(scene instanceof Scene_Battle)) throw new Error('Chờ cảnh chiến đấu chuẩn bị xong.');
        if (BattleManager._phase === 'battleEnd' || BattleManager._phase === 'aborting') throw new Error('Trận chiến đang kết thúc, không lặp thao tác.');
        if ((window.$gameTroop && $gameTroop.isEventRunning()) || (window.$gameMessage && $gameMessage.isBusy()) ||
            (typeof BattleManager.isBusy === 'function' && BattleManager.isBusy())) throw new Error('Chờ sự kiện, hội thoại hoặc hoạt ảnh chiến đấu kết thúc rồi thử lại.');
        if (mode === 'win') BattleManager.processVictory();
        else BattleManager.abort();
        // 部分插件将结算改为公共事件却保留输入阶段；让事件继续，不重新开放战斗指令。
        if (BattleManager._phase === 'input' && window.$gameTroop && $gameTroop.isEventRunning()) BattleManager._phase = 'turn';
        if (typeof scene.endCommandSelection === 'function') scene.endCommandSelection();
        ['_partyCommandWindow', '_actorCommandWindow', '_skillWindow', '_itemWindow', '_actorWindow', '_enemyWindow'].forEach(function (name) {
            var control = scene[name]; if (!control) return;
            if (typeof control.deactivate === 'function') control.deactivate();
            if (typeof control.hide === 'function') control.hide();
        });
    };
    api.toggle = function (kind, enabled) {
        ready(); if (kind === 'clip') noClip = !!enabled;
        else if (kind === 'encounter') noEncounter = !!enabled;
        else throw new Error('Công tắc chưa biết.');
    };
    api.speed = function (value) { speed = integer(value, 1, 5); };
    api.holdTurbo = function (enabled, rate) {
        holdTurboEnabled = !!enabled;
        if (!holdTurboEnabled) holdTurboActive = false;
        if (rate !== undefined && rate !== null) holdTurboSpeed = integer(rate, 2, 5);
    };
    api.setHoldTurboActive = function (active) { holdTurboActive = !!(holdTurboEnabled && active); };
    api.skipAnimation = function (mode) {
        if (mode !== 'off' && mode !== 'fast' && mode !== 'always') throw new Error('Chế độ bỏ qua hoạt ảnh không hợp lệ.');
        skipAnimationMode = mode;
    };
    api.moveSpeed = function (value) {
        ready(); var next = integer(value, 1, 6);
        if (!movement || movement.player !== $gamePlayer) movement = { player: $gamePlayer, original: $gamePlayer.moveSpeed() };
        $gamePlayer.setMoveSpeed(next);
    };
    api.state = function () {
        return {
            resetRevision: resetRevision, clip: noClip, encounter: noEncounter, speed: speed,
            holdTurbo: holdTurboEnabled, holdTurboSpeed: holdTurboSpeed, holdTurboActive: holdTurboActive,
            skipAnimation: skipAnimationMode, canUndoRecollection: !!recollectionBackup,
            moveSpeed: api.ready() ? $gamePlayer.moveSpeed() : null
        };
    };
    api.teleport = function (map, x, y) {
        ready(); if ($gameParty.inBattle() || $gamePlayer.isTransferring()) throw new Error('Không chuyển cảnh lại khi đang chiến đấu hoặc chuyển cảnh.');
        map = integer(map, 1, $dataMapInfos.length - 1); if (!$dataMapInfos[map]) throw new Error('Không tìm thấy bản đồ.');
        var name = String(map); while (name.length < 3) name = '0' + name;
        var xhr = new XMLHttpRequest(); xhr.open('GET', 'data/Map' + name + '.json', false); xhr.send();
        if (xhr.status && xhr.status !== 200) throw new Error('Không đọc được bản đồ đích.');
        var data = JSON.parse(xhr.responseText);
        $gamePlayer.reserveTransfer(map, integer(x, 0, data.width - 1), integer(y, 0, data.height - 1), 2, 0);
    };
    function mapDimension(axis) {
        if (typeof $gameMap[axis] === 'function') return Number($gameMap[axis]()) || 0;
        if (window.$dataMap && typeof $dataMap[axis] === 'number') return $dataMap[axis];
        return 0;
    }
    function classifyEvent(event, data) {
        var list = null, hasTransfer = false, hasReward = false, hasDialog = false;
        try { list = typeof event.list === 'function' ? event.list() : null; } catch (_) { list = null; }
        if (list && list.length) {
            for (var i = 0; i < list.length; i++) {
                var code = list[i] && list[i].code;
                if (code === 201) { hasTransfer = true; break; }
                if (code === 126 || code === 127 || code === 128) hasReward = true;
                else if (code === 101) hasDialog = true;
            }
        }
        if (hasTransfer) return 'transfer';
        if (hasReward || /宝|chest|item|箱/i.test((data && data.name) || '')) return 'chest';
        if (event._trigger === 0 && (hasDialog || (event._characterName && event._characterName.length > 0))) return 'npc';
        return 'event';
    }
    api.minimap = function () {
        ready();
        var mapId = $gameMap.mapId();
        var info = window.$dataMapInfos && $dataMapInfos[mapId];
        return {
            mapId: mapId,
            mapName: (info && info.name) || ('Bản đồ #' + mapId),
            width: mapDimension('width'),
            height: mapDimension('height'),
            player: {
                x: Number($gamePlayer.x) || 0,
                y: Number($gamePlayer.y) || 0,
                d: typeof $gamePlayer.direction === 'function' ? $gamePlayer.direction() : 2
            },
            events: $gameMap.events().map(function (event) {
                var data = typeof event.event === 'function' ? event.event() : null;
                var active = event._pageIndex >= 0;
                return {
                    id: event.eventId(),
                    name: (data && data.name) || '',
                    x: Number(event.x) || 0,
                    y: Number(event.y) || 0,
                    active: active,
                    trigger: event._trigger,
                    kind: active ? classifyEvent(event, data) : 'inactive'
                };
            })
        };
    };
    api.locate = function (x, y) {
        ready();
        if ($gameParty.inBattle() || $gamePlayer.isTransferring()) throw new Error('Không thể đổi vị trí khi chiến đấu hoặc chuyển cảnh.');
        var width = mapDimension('width'), height = mapDimension('height');
        var tx = integer(x, 0, width > 0 ? width - 1 : 9999);
        var ty = integer(y, 0, height > 0 ? height - 1 : 9999);
        if (typeof $gamePlayer.locate === 'function') $gamePlayer.locate(tx, ty);
        else $gamePlayer.reserveTransfer($gameMap.mapId(), tx, ty, 2, 0);
    };
    api.recollectionCandidates = function () {
        ready();
        var names = (window.$dataSystem && $dataSystem.switches) || [];
        var matches = [];
        for (var i = 1; i < names.length; i++) {
            var name = names[i];
            if (name && RECOLLECTION_RE.test(name)) {
                matches.push({ id: i, name: name, key: 'switches:' + i, value: $gameSwitches.value(i) });
            }
        }
        return matches;
    };
    api.unlockRecollection = function (ids) {
        ready();
        var maxId = ((window.$dataSystem && $dataSystem.switches) || []).length - 1;
        var list = ids && ids.length ? ids : api.recollectionCandidates().map(function (entry) { return entry.id; });
        if (!list.length) throw new Error('Không tìm thấy công tắc hồi tưởng hoặc CG.');
        var backup = [], changed = 0;
        for (var i = 0; i < list.length; i++) {
            var id = integer(list[i], 1, maxId);
            var prev = !!$gameSwitches.value(id);
            backup.push({ id: id, prev: prev });
            if (!prev) { $gameSwitches.setValue(id, true); changed++; }
        }
        recollectionBackup = backup;
        return { changed: changed, total: list.length };
    };
    api.undoRecollection = function () {
        ready();
        if (!recollectionBackup || !recollectionBackup.length) throw new Error('Không có bản ghi mở khóa hồi tưởng để hoàn tác.');
        var count = 0;
        recollectionBackup.forEach(function (entry) {
            if (!!$gameSwitches.value(entry.id) !== entry.prev) {
                $gameSwitches.setValue(entry.id, entry.prev);
                count++;
            }
        });
        recollectionBackup = null;
        return count;
    };
    api.events = function () {
        ready(); return $gameMap.events().map(function (event) { var data = event.event(); return { id: event.eventId(), name: data.name, x: event.x, y: event.y, active: event._pageIndex >= 0, trigger: event._trigger }; });
    };
    api.event = function (kind, id) {
        ready(); if ($gameParty.inBattle() || $gameMap.isEventRunning()) throw new Error('Chờ sự kiện hoặc trận chiến hiện tại kết thúc.');
        if (kind === 'common') { id = integer(id, 1, $dataCommonEvents.length - 1); if (!$dataCommonEvents[id]) throw new Error('Không tìm thấy sự kiện chung.'); $gameTemp.reserveCommonEvent(id); }
        else if (kind === 'map') { var event = $gameMap.event(integer(id, 1, 999999)); if (!event || event._pageIndex < 0) throw new Error('Sự kiện không tồn tại hoặc chưa có trang hoạt động.'); event.start(); }
        else throw new Error('Loại sự kiện không hợp lệ.');
    };
    function snapshot() {
        var values = Object.create(null);
        api.list('variables').forEach(function (e) { if (typeof e.value === 'number' && isFinite(e.value)) values[e.key] = { value: e.value, name: e.name }; });
        values.gold = { value: $gameParty.gold(), name: 'Vàng' };
        $gameParty.members().forEach(function (a) { ['hp', 'mp', 'tp', 'level'].forEach(function (p) { values['actor:' + a.actorId() + ':' + p] = { value: a[p], name: a.name() + ' ' + p }; }); });
        return values;
    }
    api.scan = function (mode, target) {
        ready(); var values = snapshot();
        if (mode === 'unknown' || mode === 'exact') {
            scan = Object.keys(values).filter(function (key) { return mode === 'unknown' || values[key].value === Number(target); }).map(function (key) { return { key: key, name: values[key].name, value: values[key].value }; });
        } else {
            if (!scan) throw new Error('Hãy tạo phạm vi tìm kiếm trước.');
            scan = scan.filter(function (row) {
                var next = values[row.key]; if (!next) return false;
                var a = next.value, b = row.value;
                return mode === 'increased' ? a > b : mode === 'decreased' ? a < b : mode === 'changed' ? a !== b : mode === 'unchanged' ? a === b : mode === 'equal' ? a === Number(target) : false;
            }).map(function (row) { return { key: row.key, name: row.name, value: values[row.key].value }; });
        }
        return scan.slice();
    };
    api.reset = function () {
        if (movement && window.$gamePlayer === movement.player) movement.player.setMoveSpeed(movement.original);
        resetRevision++; movement = null; locks = Object.create(null); scan = null; noClip = false; noEncounter = false; speed = 1;
        holdTurboActive = false; skipAnimationMode = 'off'; recollectionBackup = null;
    };
    // 反射层：只接受 $ 开头的属性路径，拒绝原型链，写入只允许标量。
    var PATH_RE = /^\$[A-Za-z_$][\w$]*(\.[A-Za-z_$][\w$]*|\[\d{1,6}\])*$/;
    var BLOCKED = ['__proto__', 'constructor', 'prototype'];
    function pathValue(path) {
        var text = String(path === null || path === undefined ? '' : path).trim();
        if (!PATH_RE.test(text)) throw new Error('Chỉ chấp nhận đường dẫn thuộc tính bắt đầu bằng $, ví dụ $gameParty._gold.');
        if (/(^|[.[\]])(__proto__|constructor|prototype)([.[\]]|$)/.test(text)) throw new Error('Không được truy cập chuỗi prototype.');
        return Function('return (' + text + ')')();
    }
    api.probe = function (path, depth) {
        ready();
        var root = pathValue(path);
        var limit = Math.min(Math.max(Number(depth) || 3, 1), 6), budget = 4000;
        var seen = typeof WeakSet === 'function' ? new WeakSet() : null;
        function walk(value, level) {
            if (--budget < 0) return { type: 'truncated' };
            var t = typeof value;
            if (value === null) return { type: 'null' };
            if (t === 'number' || t === 'boolean') return { type: t, value: value };
            if (t === 'string') return { type: 'string', value: value.length > 500 ? value.slice(0, 500) + '…' : value };
            if (t === 'function') return { type: 'function', value: value.name || '(Chưa đặt tên)' };
            if (t === 'undefined') return { type: 'undefined' };
            if (seen && seen.has(value)) return { type: 'circular' };
            if (seen) seen.add(value);
            var isArray = Object.prototype.toString.call(value) === '[object Array]';
            var keys = isArray ? null : Object.keys(value);
            var total = isArray ? value.length : keys.length;
            var node = { type: isArray ? 'array' : 'object', size: total };
            if (level >= limit || total === 0) return node;
            node.children = [];
            for (var i = 0; i < Math.min(total, 200); i++) {
                var k = isArray ? i : keys[i], child;
                try { child = walk(value[k], level + 1); } catch (e) { child = { type: 'error', value: e.message }; }
                node.children.push({ key: String(k), value: child });
            }
            if (total > 200) node.truncated = total - 200;
            return node;
        }
        return walk(root, 0);
    };
    api.assign = function (path, value) {
        ready();
        var text = String(path === null || path === undefined ? '' : path).trim();
        var bracket = /\[(\d{1,6})\]$/.exec(text), parentPath, key;
        if (bracket) { parentPath = text.slice(0, bracket.index); key = Number(bracket[1]); }
        else {
            var cut = text.lastIndexOf('.');
            if (cut < 0) throw new Error('Không thể thay thế đối tượng toàn cục.');
            parentPath = text.slice(0, cut); key = text.slice(cut + 1);
        }
        if (BLOCKED.indexOf(String(key)) >= 0) throw new Error('Không được sửa chuỗi prototype.');
        var parent = pathValue(parentPath);
        if (!parent || typeof parent !== 'object') throw new Error('Không tìm thấy đối tượng cha.');
        var current = parent[key];
        if (current !== null && typeof current === 'object') throw new Error('Mục tiêu không phải giá trị đơn; vào lớp tiếp theo để sửa.');
        parent[key] = scalar(value);
        return parent[key];
    };
    function install() {
        if (!window.Game_Player || !window.Scene_Map || !window.SceneManager || !window.DataManager) return false;
        var through = Game_Player.prototype.isThrough;
        Game_Player.prototype.isThrough = function () { return noClip || through.apply(this, arguments); };
        var encounter = Game_Player.prototype.canEncounter;
        Game_Player.prototype.canEncounter = function () { return !noEncounter && encounter.apply(this, arguments); };
        var update = SceneManager.updateMain;
        SceneManager.updateMain = function () {
            // 不重复调渲染和输入；额外更新限于地图/战斗逻辑，避免加速加载循环。
            var result = update.apply(this, arguments);
            var rate = effectiveSpeed();
            if (rate > 1 && api.ready() && !this.isSceneChanging() && (this._scene instanceof Scene_Map || (window.Scene_Battle && this._scene instanceof Scene_Battle))) {
                for (var i = 1; i < rate; i++) { if (this.isSceneChanging()) break; this.updateScene(); }
            }
            return result;
        };
        function patchAnimationSprite(ctor) {
            if (!ctor || !ctor.prototype || typeof ctor.prototype.update !== 'function') return;
            var origAnimUpdate = ctor.prototype.update;
            ctor.prototype.update = function () {
                if (shouldSkipAnimation()) {
                    if (typeof this._duration === 'number' && this._duration > 1) this._duration = 1;
                    if (this._handle && typeof this._handle.stop === 'function') {
                        try { this._handle.stop(); } catch (_) {}
                        this._playing = false;
                    }
                }
                return origAnimUpdate.apply(this, arguments);
            };
        }
        patchAnimationSprite(window.Sprite_Animation);
        patchAnimationSprite(window.Sprite_AnimationMV);
        if (window.Window_BattleLog && typeof Window_BattleLog.prototype.messageSpeed === 'function') {
            var origMsgSpeed = Window_BattleLog.prototype.messageSpeed;
            Window_BattleLog.prototype.messageSpeed = function () {
                return shouldSkipAnimation() ? 1 : origMsgSpeed.apply(this, arguments);
            };
        }
        if (typeof document !== 'undefined' && typeof document.addEventListener === 'function') {
            document.addEventListener('keydown', function (event) {
                if (!holdTurboEnabled || event.key !== 'Tab' || event.ctrlKey || event.metaKey || event.altKey || assist.panelOpen) return;
                var tag = event.target && event.target.tagName ? String(event.target.tagName).toUpperCase() : '';
                if (tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT') return;
                event.preventDefault();
                holdTurboActive = true;
            }, true);
            document.addEventListener('keyup', function (event) {
                if (event.key === 'Tab') holdTurboActive = false;
            }, true);
            document.addEventListener('visibilitychange', function () {
                if (document.hidden) holdTurboActive = false;
            });
        }
        if (typeof window.addEventListener === 'function') {
            window.addEventListener('blur', function () { holdTurboActive = false; });
        }
        ['setupNewGame', 'extractSaveContents'].forEach(function (name) {
            var original = DataManager[name]; if (typeof original !== 'function') return;
            DataManager[name] = function () { api.reset(); return original.apply(this, arguments); };
        });
        setInterval(function () {
            if (!api.ready()) return;
            Object.keys(locks).forEach(function (key) {
                try { if (api.get(key) !== locks[key].value) api.set(key, locks[key].value); }
                catch (e) { delete locks[key]; assist.errors.push('Đã mở khóa: ' + key + '，' + e.message); }
            });
        }, 150);
        assist.cheatsReady = true; return true;
    }
    if (!install()) { var attempts = 0, timer = setInterval(function () { if (install() || ++attempts > 300) clearInterval(timer); }, 100); }
}());
