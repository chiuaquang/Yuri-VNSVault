(function () {
    'use strict';
    var assist = window.TsumigeyaAssist, dictionary = assist.read('translations.json') || {}, targets = Object.create(null), missing = [], missingSet = new Set(), missingDirty = false, fs = null, directory = null, hooked = false;
    var dictionaryStat = null, opts = assist.options || {};
    function rebuildTargets() {
        targets = Object.create(null);
        if (!dictionary || typeof dictionary !== 'object') return;
        var keys = Object.keys(dictionary);
        for (var i = 0; i < keys.length; i++) {
            var val = dictionary[keys[i]];
            if (typeof val === 'string' && val.length) targets[val] = true;
        }
    }
    rebuildTargets();
    var displayMode = opts.displayMode === 'original' ? 'original' : 'translated';
    var fontScale = typeof opts.fontScale === 'number' && opts.fontScale > 0 && opts.fontScale <= 1 ? opts.fontScale : 0.92;
    var fontFamily = typeof opts.fontFamily === 'string' ? opts.fontFamily.trim() : '';
    try {
        fs = require('fs');
        directory = assist.base.indexOf('file:') === 0 ? require('url').fileURLToPath(assist.base) : require('path').join(nw.App.startPath, decodeURIComponent(new URL(assist.base).pathname));
        if (fs.lstatSync(directory).isSymbolicLink()) throw Error('Thư mục trợ giúp là liên kết tượng trưng');
    } catch (_) { fs = null; }

    function injectFontStyle() {
        if (typeof document === 'undefined' || !document.head) return;
        if (!fontFamily && fontScale === 1) return;
        var style = document.getElementById('tsumigeya-tyrano-style');
        if (!style) {
            style = document.createElement('style');
            style.id = 'tsumigeya-tyrano-style';
            document.head.appendChild(style);
        }
        var rules = [];
        if (fontFamily) rules.push('font-family:"' + fontFamily.replace(/"/g, '') + '","PingFang SC","Hiragino Sans",sans-serif !important;');
        if (fontScale !== 1) rules.push('line-height:1.45;');
        style.textContent = '.message_inner,.glink_button,.tyrano_button{' + rules.join('') + '}';
    }
    injectFontStyle();

    if (typeof window.addEventListener === 'function') {
        window.addEventListener('keydown', function (ev) {
            if (ev && ev.shiftKey && ev.key === 'F9') {
                displayMode = displayMode === 'original' ? 'translated' : 'original';
                if (typeof ev.preventDefault === 'function') ev.preventDefault();
            }
        });
    }

    // Only display fields of the supported native tags are translated. In
    // particular never pass code, tag/label names, file paths or expressions
    // to a model, and never introduce untrusted markup into the game.
    var has = function (o, k) { return Object.prototype.hasOwnProperty.call(o, k); };
    function useful(text) {
        return typeof text === 'string' && text.length <= 4096 &&
            !/^\s*(?:[&#@*;]|\/\/|\/\*|(?:if|while|for|eval)\s*\(|(?:let|const|var)\s+)/i.test(text) &&
            !/[<>]/.test(text) && !/^\S*[_$]\S*$/.test(text) &&
            !/^\s*(?:[A-Za-z_$][\w.$\[\]'"]*\s*(?:=|\+=|-=|==|===|=>)|(?:function|class)\s+[A-Za-z_$]|[A-Za-z_$][\w.$]*\s*\([^)]*\)\s*;)/i.test(text) &&
            !/^[A-Za-z]{1,8}[-_]?\d{1,8}[A-Za-z]*$/.test(text.trim()) &&
            !/\.(?:png|jpg|jpeg|webp|ogg|wav|mp3|js|ks|json|exe|dat|ttf|otf)$/i.test(text.trim()) &&
            /\p{L}/u.test(text.replace(/\[[^\]]*\]|\{[^}]*\}|\\[A-Za-z]+(?:\[[^\]]*\])?|\$[\w.]+/g, ''));
    }
    function pair(original, value) {
        if (!useful(original) || typeof value !== 'string' || !value.trim() ||
            value.length > 16384 || /[<>]/.test(value) || /^\s*&/.test(value)) return false;
        var controls = /\[[^\]]*\]|\{[^}]*\}|\\(?:[A-Za-z]+(?:\[[^\]]*\])?|.)|\$[\w.]+|%(?:\d+\$)?[sdif%]|\r\n|\r|\n/g;
        return JSON.stringify(original.match(controls) || []) === JSON.stringify(value.match(controls) || []);
    }
    function exact(text) {
        return has(dictionary, text) && pair(text, dictionary[text]) ? dictionary[text] : null;
    }
    function known(text) {
        var value = exact(text);
        return value !== null ? value : has(targets, text) ? text : null;
    }
    function remember(text) {
        if (!useful(text)) return;
        recent.delete(text); recent.set(text, true);
        while (recent.size > 40) recent.delete(recent.keys().next().value);
    }
    function capture(text) {
        if (useful(text) && !has(targets, text) && !missingSet.has(text)) {
            missing.push(text);missingSet.add(text);
            if (missing.length > 5000) missingSet.delete(missing.shift());
            missingDirty = true;
        }
    }
    function translate(text) {
        if (typeof text !== 'string' || displayMode === 'original') return text;
        var v = known(text);
        if (v !== null) return v;
        capture(text);
        return text;
    }
    assist.translate = translate;
    assist.replaceDictionary = function(next){
        if(next && !Array.isArray(next) && typeof next === "object"){
            dictionary=next; rebuildTargets();
            // A workshop save may finish while a live request is queued.
            pending.forEach(function(q,t){if(known(t)!==null){q.resolve(known(t));pending.delete(t);}});
            missing=missing.filter(function(t){return known(t)===null;});missingSet=new Set(missing);
        }
    };
    assist.dictionaryCount=function(){return Object.keys(dictionary).length;};
    assist.getDisplayMode=function(){return displayMode;};
    assist.setDisplayMode=function(mode){displayMode=mode==="original"?"original":"translated";};
    assist.flushMissing=function(){if(window.TsumigeyaIOSBridge) window.TsumigeyaIOSBridge.syncMissing(missing.slice());};

    // Android live translation: reuse the token-protected LocalServer provider.
    // Serialize small urgent batches, deduplicate, and never wait indefinitely.
    var enabled=false, generation=0, pending=new Map(), recent=new Map(), cooldown=new Map();
    var running=false, timer=0, lastError='', activeText='', activeValue='';
    function setEnabled(on) {
        enabled=!!on;generation++;running=false;clearTimeout(timer);timer=0;lastError='';
        pending.forEach(function(q){q.resolve(known(q.text)||q.text);});pending.clear();cooldown.clear();
    }
    function schedule(delay) {
        if(!enabled||running||timer||!pending.size)return;
        timer=setTimeout(function(){timer=0;pump();},delay||45);
    }
    function enqueue(text, urgent) {
        var value=known(text);
        if(value!==null||!enabled||displayMode==='original'||!useful(text))return Promise.resolve(value===null?text:value);
        if(cooldown.has(text)&&Date.now()-cooldown.get(text)<30000)return Promise.resolve(text);
        if(pending.has(text)){var old=pending.get(text);old.urgent=old.urgent||urgent;return old.promise;}
        if(pending.size>=48){
            var victim=urgent&&Array.from(pending.values()).find(function(q){return !q.urgent&&!q.inflight;});
            if(!victim)return Promise.resolve(text);
            pending.delete(victim.text);victim.resolve(victim.text);
        }
        var resolve,promise=new Promise(function(r){resolve=r;});
        pending.set(text,{text:text,urgent:urgent,promise:promise,resolve:resolve,created:Date.now(),inflight:false});
        schedule();return promise;
    }
    function pump() {
        if(!enabled||running)return;
        var items=Array.from(pending.values()).filter(function(q){return !q.inflight;});
        items.sort(function(a,b){return Number(b.urgent)-Number(a.urgent);});
        items=items.slice(0,8);if(!items.length)return;
        running=true;var ticket=generation, delay=45;
        items.forEach(function(q){q.inflight=true;});
        fetch('/__yuri_assist__/live',{method:'POST',headers:{'Content-Type':'application/json','X-Tsumigeya-Token':window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({texts:items.map(function(q){return q.text;})})})
          .then(function(r){if(!r.ok)throw Error('HTTP '+r.status);return r.json();})
          .then(function(data){
            if(ticket!==generation)return;
            var found=data.translations||{};
            items.forEach(function(q){
                // Ignore unrequested response keys. Only accept safe text pairs.
                if(has(found,q.text)&&pair(q.text,found[q.text])&&exact(q.text)===null){
                    Object.defineProperty(dictionary,q.text,{value:found[q.text],enumerable:true,writable:true,configurable:true});
                    targets[found[q.text]]=true;
                }
                var value=known(q.text);
                if(value!==null){pending.delete(q.text);q.resolve(value);return;}
                if(data.busy&&data.enabled!==false&&Date.now()-q.created<30000){q.inflight=false;delay=350;return;}
                pending.delete(q.text);q.resolve(q.text);cooldown.set(q.text,Date.now());
            });
            while(cooldown.size>500)cooldown.delete(cooldown.keys().next().value);
            lastError=data.error||'';
            if(data.enabled===false){enabled=false;pending.forEach(function(q){q.resolve(q.text);});pending.clear();}
          }).catch(function(e){
            if(ticket!==generation)return;lastError=String(e.message||e);
            items.forEach(function(q){pending.delete(q.text);q.resolve(q.text);cooldown.set(q.text,Date.now());});
          }).finally(function(){if(ticket===generation){running=false;schedule(delay);}});
    }
    function fields(name){return name==='text'?'val':name==='glink'||name==='ptext'||name==='button'?'text':null;}
    function scenario(kag, name, parameters) {
        var f=kag&&kag.ftag, idx=f&&f.current_order_index, list=f&&f.array_tag;
        if(!Number.isInteger(idx)||!Array.isArray(list)||!list[idx]||list[idx].name!==name)return null;
        var pm=list[idx].pm||{}, field=fields(name);
        if(!field||pm[field]!==parameters[field])return null;
        return {f:f,idx:idx,list:list,storage:kag.stat&&kag.stat.current_scenario};
    }
    function prefetch(s) {
        if(!enabled||!s)return;
        for(var i=s.idx+1;i<Math.min(s.list.length,s.idx+9);i++){
            var item=s.list[i], key=item&&fields(item.name), pm=item&&item.pm;
            if(key&&pm){enqueue(pm[key],false);continue;}
            // Only pass known display-only controls. Never look ahead through
            // branches, jumps, script/evaluation, macros or unknown plugins.
            if(!item||!/^(?:l|p|r|cm|er|ct|font|resetfont|chara_ptext)$/.test(item.name))break;
        }
    }
    function wrap(tags) {
        if (!tags) return;
        [['text', 'val'], ['glink', 'text'], ['ptext', 'text'], ['button', 'text']].forEach(function (entry) {
            var tag = tags[entry[0]]; if (!tag || typeof tag.start !== 'function' || tag.start.tsumigeyaTranslated) return;
            var start = tag.start;
            tag.start = function (parameters) {
                var self=this, name=entry[0], field=entry[1], kag=self.kag || (window.TYRANO && TYRANO.kag);
                if(!parameters||kag&&kag.stat&&(kag.stat.is_script||kag.stat.is_html))return start.call(self,parameters);
                var text=parameters[field];
                if(!useful(text)||displayMode==='original')return start.call(self,parameters);
                remember(text);
                var cached=known(text), ctx=scenario(kag,name,parameters);
                function render(){
                    var copy=Object.assign({},parameters);
                    copy[field]=translate(text);
                    if(name==='text'){activeText=text;activeValue=copy[field];}
                    return start.call(self,copy);
                }
                if(cached!==null){prefetch(ctx);return render();}
                capture(text);
                if(!enabled)return render();
                var work=enqueue(text,true);prefetch(ctx);
                // Custom plugin invocations and fast skip stay synchronous.
                // For an actual serial scenario tag, hold only this one tag
                // for a short bounded interval; never replay it after render.
                if(!ctx||kag.stat&&(kag.stat.is_skip||kag.stat.is_auto))return render();
                var settled=false;
                function finish(){
                    if(settled)return;settled=true;clearTimeout(deadline);
                    if(ctx.f.current_order_index!==ctx.idx||ctx.f.array_tag!==ctx.list||
                       (kag.stat&&kag.stat.current_scenario)!==ctx.storage)return;
                    render();
                }
                var deadline=setTimeout(finish,1800);
                work.then(finish,finish);
            };
            tag.start.tsumigeyaTranslated = true;
        });
    }
    window.__YuriLive={
        setEnabled:setEnabled,isEnabled:function(){return enabled;},
        editingEntries:function(){return Array.from(recent.keys()).reverse().map(function(t){return {source:t,translation:exact(t)||''};});},
        applyManual:function(t,v){if(!pair(t,v))return false;Object.defineProperty(dictionary,t,{value:v,enumerable:true,writable:true,configurable:true});rebuildTargets();remember(t);return true;},
        status:function(){var saved=activeText&&exact(activeText)!==null?1:0;return {live:enabled,mode:displayMode,pending:pending.size,lines:activeText?1:0,saved:saved,applied:saved&&activeValue===exact(activeText)?1:0,error:lastError};}
    };
    if(opts.liveTranslation)setEnabled(true);
    if (window.tyrano && window.tyrano.plugin && window.tyrano.plugin.kag) wrap(window.tyrano.plugin.kag.tag);
    function hook() {
        if (!window.TYRANO || !TYRANO.kag || !TYRANO.kag.ftag) return;
        var tags = TYRANO.kag.ftag.master_tag;
        if (!tags || !tags.text) return;
        wrap(tags); hooked = true; assist.translationReady=true; clearInterval(poll);
    }
    var poll = setInterval(hook, 100);
    hook();
    setInterval(function () {
        if (!fs || !directory) {
            if (missing.length && window.TsumigeyaIOSBridge && typeof window.TsumigeyaIOSBridge.syncMissing === 'function') {
                window.TsumigeyaIOSBridge.syncMissing(missing.slice(), function (next) {
                    if (next && !Array.isArray(next) && typeof next === 'object') {
                        dictionary = next;
                        rebuildTargets();
                        missing = missing.filter(function (s) { return !Object.prototype.hasOwnProperty.call(dictionary, s); });missingSet=new Set(missing);
                    }
                });
            }
            return;
        }
        try {
            var path = require('path'), names = ['translations.json', 'missing.json', 'missing.tmp'];
            if (fs.lstatSync(directory).isSymbolicLink()) return;
            if (names.some(function (n) { var p = path.join(directory, n); return fs.existsSync(p) && fs.lstatSync(p).isSymbolicLink(); })) return;
            var dictPath = path.join(directory, 'translations.json');
            var stat = fs.statSync(dictPath);
            if (!dictionaryStat || stat.mtimeMs !== dictionaryStat.mtimeMs || stat.size !== dictionaryStat.size) {
                dictionaryStat = { mtimeMs: stat.mtimeMs, size: stat.size };
                var next = JSON.parse(fs.readFileSync(dictPath, 'utf8'));
                if (next && !Array.isArray(next) && typeof next === 'object') {
                    dictionary = next;
                    rebuildTargets();
                }
                var before = missing.length;
                missing = missing.filter(function (s) { return !Object.prototype.hasOwnProperty.call(dictionary, s); });missingSet=new Set(missing);
                if (missing.length !== before) missingDirty = true;
            }
            if (missingDirty) {
                fs.writeFileSync(path.join(directory, 'missing.tmp'), JSON.stringify(missing));
                fs.renameSync(path.join(directory, 'missing.tmp'), path.join(directory, 'missing.json'));
                missingDirty = false;
            }
        } catch (_) { /* 游戏继续显示原文；下次轮询重试。 */ }
    }, 1500);
}());
