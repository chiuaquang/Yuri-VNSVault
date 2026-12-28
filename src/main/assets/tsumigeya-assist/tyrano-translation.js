(function () {
    'use strict';
    var assist = window.TsumigeyaAssist, dictionary = assist.read('translations.json') || {}, targets = Object.create(null), missing = [], missingSet = new Set(), missingDirty = false, fs = null, directory = null, hooked = false;
    var dictionaryStat = null, opts = assist.options || {}, trimmed = Object.create(null), newlineAliases=Object.create(null), approved=Object.create(null);
    function rebuildTargets() {
        targets = Object.create(null);trimmed=Object.create(null);newlineAliases=Object.create(null);approved=Object.create(null);
        if (!dictionary || typeof dictionary !== 'object') return;
        var keys = Object.keys(dictionary);
        for (var i = 0; i < keys.length; i++) {
            var val = dictionary[keys[i]];
            if(pair(keys[i],val))indexPair(keys[i],val);
        }
    }
    var displayMode = opts.displayMode === 'original' ? 'original' : 'translated';
    try {
        fs = require('fs');
        directory = assist.base.indexOf('file:') === 0 ? require('url').fileURLToPath(assist.base) : require('path').join(nw.App.startPath, decodeURIComponent(new URL(assist.base).pathname));
        if (fs.lstatSync(directory).isSymbolicLink()) throw Error('Thư mục trợ giúp là liên kết tượng trưng');
    } catch (_) { fs = null; }

    if (typeof window.addEventListener === 'function') {
        window.addEventListener('keydown', function (ev) {
            if (ev && ev.shiftKey && ev.key === 'F9') {
                assist.setDisplayMode(displayMode === 'original' ? 'translated' : 'original');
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
    // Workshop extracts trimmed physical lines; Tyrano can retain indentation
    // or combine physical lines into one text tag. Alias only horizontal edge
    // whitespace and reject conflicts. Never strip punctuation or code.
    function edges(text){return /^([ \t\u00a0\u3000]*)([\s\S]*?)([ \t\u00a0\u3000]*)$/.exec(text);}
    function indexPair(key,value){
        // Validate only when loading/adding a row, not each time it is painted.
        approved[key]=value;targets[value]=true;
        if(!/[\r\n]/.test(value)){var v=edges(value);if(v&&v[2])targets[v[2]]=true;}
        if(/[\r\n]/.test(key)||/[\r\n]/.test(value)){
            var nk=key.replace(/\r\n|\r/g,'\n'),nv=value.replace(/\r\n|\r/g,'\n');
            if(has(newlineAliases,nk)&&newlineAliases[nk]!==nv)newlineAliases[nk]=null;
            else if(!has(newlineAliases,nk))newlineAliases[nk]=nv;
            return;
        }
        var k=edges(key),v=edges(value);if(!k||!v||!k[2]||!v[2])return;
        if(has(trimmed,k[2])&&trimmed[k[2]]!==v[2])trimmed[k[2]]=null;
        else if(!has(trimmed,k[2]))trimmed[k[2]]=v[2];
    }
    rebuildTargets();
    function exact(text) {
        if(has(approved,text))return approved[text];
        if(typeof text!=='string')return null;
        if(/[\r\n]/.test(text)){
            var nk=text.replace(/\r\n|\r/g,'\n'),nv=newlineAliases[nk];
            if(typeof nv!=='string')return null;
            var breaks=text.match(/\r\n|\r|\n/g)||[],i=0;
            var mapped=nv.replace(/\n/g,function(){return breaks[i++]||'\n';});
            return i===breaks.length&&pair(text,mapped)?mapped:null;
        }
        var m=edges(text);if(!m||!m[2]||!has(trimmed,m[2])||typeof trimmed[m[2]]!=='string')return null;
        var value=m[1]+trimmed[m[2]]+m[3];
        return pair(text,value)?value:null;
    }
    function knownLine(text){
        var value=exact(text);
        if(value!==null)return value;
        var m=edges(text);
        return has(targets,text)||(m&&has(targets,m[2]))?text:null;
    }
    function plan(text){
        var full=knownLine(text);
        if(full!==null)return {value:full,missing:[],saved:1};
        var parts=text.split(/(\r\n|\r|\n)/),missing=[],saved=0;
        for(var i=0;i<parts.length;i+=2){
            var line=parts[i],value=knownLine(line);
            if(value!==null){parts[i]=value;saved++;continue;}
            if(useful(line))missing.push(line);
        }
        return {value:parts.join(''),missing:missing,saved:saved};
    }
    function known(text){
        if(typeof text!=='string')return null;
        var out=plan(text);return !out.missing.length&&out.saved?out.value:null;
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
        var out=plan(text);out.missing.forEach(capture);return out.value;
    }
    assist.translate = translate;
    assist.replaceDictionary = function(next){
        if(next && !Array.isArray(next) && typeof next === "object"){
            dictionary=next; rebuildTargets();
            // A workshop save may finish while a live request is queued.
            pending.forEach(function(q,t){if(known(t)!==null){q.resolve(known(t));pending.delete(t);}});
            missing=missing.filter(function(t){return known(t)===null;});missingSet=new Set(missing);
            if(activeDisplay)tryLateDisplay(activeDisplay);refreshLabels();
        }
    };
    assist.dictionaryCount=function(){return Object.keys(dictionary).length;};
    assist.getDisplayMode=function(){return displayMode;};
    assist.setDisplayMode=function(mode){displayMode=mode==="original"?"original":"translated";if(displayMode==='original')restoreLabels();else refreshLabels();if(window.__YuriTyranoAppearance)window.__YuriTyranoAppearance.setTranslationActive(displayMode!=="original");};
    assist.flushMissing=function(){if(window.TsumigeyaIOSBridge) window.TsumigeyaIOSBridge.syncMissing(missing.slice());};

    // Android live translation: reuse the token-protected LocalServer provider.
    // Serialize small urgent batches, deduplicate, and never wait indefinitely.
    var enabled=false, generation=0, pending=new Map(), recent=new Map(), cooldown=new Map();
    var running=false, timer=0, lastError=opts.liveError||'', activeText='', activeValue='', activeDisplay=null;
    function setEnabled(on) {
        enabled=!!on;generation++;running=false;clearTimeout(timer);timer=0;lastError='';
        pending.forEach(function(q){q.resolve(known(q.text)||q.text);});pending.clear();cooldown.clear();
    }
    function schedule(delay) {
        if(!enabled||running||timer||!pending.size)return;
        timer=setTimeout(function(){timer=0;pump();},delay||45);
    }
    function enqueueLine(text, urgent) {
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
    function enqueue(text,urgent){
        if(typeof text!=='string'||!useful(text))return Promise.resolve(text);
        var out=plan(text);
        return Promise.all(out.missing.map(function(row){return enqueueLine(row,urgent);})).then(function(){return plan(text).value;});
    }
    function pump() {
        if(!enabled||running)return;
        var items=Array.from(pending.values()).filter(function(q){return !q.inflight;});
        items.sort(function(a,b){return Number(b.urgent)-Number(a.urgent);});
        // Send the active line separately from speculative rows (serial providers).
        items=items.slice(0,1);if(!items.length)return;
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
                    indexPair(q.text,found[q.text]);
                    if(activeDisplay)tryLateDisplay(activeDisplay);refreshLabels();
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
    function fields(name){return name==='text'?'val':name==='glink'||name==='ptext'||name==='button'||name==='link'?'text':null;}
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
    function isOn(value){return value===true||value==="true";}
    function plain(text){return typeof text==='string'&&!/[<>\[\]{}\\$%]/.test(text);}
    function currentSpan(kag){
        try{
            var jq=kag.getMessageInnerLayer(),inner=jq&&jq[0];
            if(!inner||typeof inner.querySelectorAll!=='function')return null;
            var spans=inner.querySelectorAll('.current_span');
            return spans.length===1?spans[0]:null;
        }catch(_){return null;}
    }
    function tryLateDisplay(record){
        if(!record||record!==activeDisplay||displayMode==='original'||!plain(record.source)||!plain(record.rendered))return;
        var value=plan(record.source).value;
        if(value===record.rendered||!plain(value)||!pair(record.source,value))return;
        var kag=record.kag,stat=kag&&kag.stat,ftag=kag&&kag.ftag;
        if(!stat||!ftag||!record.ctx||ftag.array_tag!==record.ctx.list||stat.current_scenario!==record.ctx.storage)return;
        var index=ftag.current_order_index;
        if(!Number.isInteger(index)||index<record.ctx.idx||index>record.ctx.idx+3)return;
        for(var n=record.ctx.idx+1;n<=index;n++){var tag=record.ctx.list[n];if(!tag||!/^(?:l|p|r|wait)$/.test(tag.name))return;}
        var adding=stat.is_adding_text;
        if(adding!==true&&adding!==false&&adding!=="true"&&adding!=="false")return;
        if(isOn(adding)){
            if(!record.retry&&record.attempts<20){record.attempts++;record.retry=setTimeout(function(){record.retry=0;tryLateDisplay(record);},100);}
            return;
        }
        if(isOn(stat.is_script)||isOn(stat.is_html)||isOn(stat.is_skip)||isOn(stat.is_auto))return;
        var span=record.span||currentSpan(kag);
        if(!span||span!==currentSpan(kag)||span.isConnected===false||span.textContent!==record.rendered)return;
        if(typeof span.getClientRects==='function'&&!span.getClientRects().length)return;
        if(span.querySelectorAll){
            var children=span.querySelectorAll('*');
            for(var i=0;i<children.length;i++){
                var child=children[i],cls=typeof child.className==='string'?child.className:'';
                if(String(child.tagName).toUpperCase()!=='SPAN'||(cls&&!/^(?:char|character)(?:\s+(?:char|character))*$/.test(cls)))return;
                if(child.getAttribute&&(child.getAttribute('onclick')||child.getAttribute('id')||child.getAttribute('data-event-tag')))return;
            }
        }
        // Never replay a native scenario tag; only update the same plain span.
        span.textContent=value;record.rendered=value;activeValue=value;
    }
    // Speaker IDs and label destinations are program state. Translate only the
    // text actually rendered in the name box or a concrete newly drawn choice.
    var speaker=null, choiceRecords=[];
    function visibleNode(node){
        if(!node||node.isConnected===false||typeof node.textContent!=='string')return false;
        if(typeof node.getClientRects==='function'&&!node.getClientRects().length)return false;
        if(typeof window.getComputedStyle==='function'){var css=window.getComputedStyle(node);if(css&&(css.visibility==='hidden'||css.display==='none'))return false;}
        return true;
    }
    function plainLabel(node){
        // Don't replace nested markup, child event handlers, images or icons.
        return visibleNode(node)&&(!node.children||node.children.length===0)&&plain(node.textContent);
    }
    function labelLeaf(node){
        if(!visibleNode(node))return null;
        if(plainLabel(node))return node;
        // A single styling span is safe to edit without removing markup.
        var child=node.children&&node.children.length===1&&node.children[0];
        if(child&&/^(?:SPAN|P)$/.test(String(child.tagName).toUpperCase())&&child.textContent===node.textContent&&plainLabel(child))return child;
        return null;
    }
    function labelNodes(className){
        if(typeof document==='undefined'||typeof document.getElementsByClassName!=='function'||typeof className!=='string'||!className.trim()||className.length>128)return [];
        return Array.from(document.getElementsByClassName(className)).map(labelLeaf).filter(Boolean);
    }
    function speakerNode(kag){
        // Modern Tyrano exposes the exact same name-area selector used by
        // chara_ptext itself. Older versions use the configured ptext class.
        try{
            var area=kag&&kag.chara&&typeof kag.chara.getCharaNameArea==='function'&&kag.chara.getCharaNameArea();
            if(area){var nativeNodes=Array.from(area).map(labelLeaf).filter(Boolean);if(nativeNodes.length===1)return nativeNodes[0];}
        }catch(_){}
        var key=kag&&kag.stat&&kag.stat.chara_ptext,found=labelNodes(key);
        return found.length===1?found[0]:null;
    }
    function applyLabel(r){
        if(!r||displayMode==='original'||!plainLabel(r.node)||r.node.textContent!==r.rendered||
          !r.kag||!r.kag.stat||r.kag.stat.current_scenario!==r.scene||isOn(r.kag.stat.is_script)||isOn(r.kag.stat.is_html))return false;
        if(r.speaker&&speakerNode(r.kag)!==r.node)return false;
        if(!r.speaker&&r.kag.ftag&&r.kag.ftag.array_tag!==r.list)return false;
        var value=known(r.source);
        if(value!==null&&value!==r.rendered&&plain(value)&&pair(r.source,value)){
            // Keep DOM node/event handler/engine state intact; do not replay tag.
            r.node.textContent=value;r.rendered=value;
        }
        return true;
    }
    function observeSpeaker(kag,force){
        if(displayMode==='original'||!kag||!kag.stat||isOn(kag.stat.is_script)||isOn(kag.stat.is_html))return;
        var node=speakerNode(kag);
        if(!node){speaker=null;return;}
        if(!force&&speaker&&speaker.node===node&&speaker.scene===kag.stat.current_scenario&&node.textContent===speaker.rendered){applyLabel(speaker);return;}
        var source=node.textContent;
        if(!useful(source)||!plain(source)){speaker=null;return;}
        speaker={speaker:true,node:node,source:source,rendered:source,kag:kag,scene:kag.stat.current_scenario};
        remember(source);applyLabel(speaker);
        if(known(source)===null){capture(source);if(enabled)enqueue(source,true);}
    }
    function choiceNodes(name,pm){
        if(name==='glink')return labelNodes('glink_button').concat(labelNodes('button_graphic'));
        if(name==='ptext'&&pm&&typeof pm.name==='string')return labelNodes(pm.name);
        return [];
    }
    function trackChoice(name,pm,text,value,before,kag){
        if(!kag||!kag.stat||!plain(text)||!plain(value))return;
        var nodes=choiceNodes(name,pm).filter(function(n){return (name==='ptext'||before.indexOf(n)<0)&&n.textContent===value;});
        if(nodes.length!==1)return;
        var r={node:nodes[0],source:text,rendered:value,kag:kag,scene:kag.stat.current_scenario,list:kag.ftag&&kag.ftag.array_tag};
        choiceRecords.push(r);while(choiceRecords.length>48)choiceRecords.shift();applyLabel(r);
    }
    function restoreLabels(){
        var rows=choiceRecords.slice();if(speaker)rows.push(speaker);
        rows.forEach(function(r){if(r&&plainLabel(r.node)&&r.node.textContent===r.rendered&&r.kag&&r.kag.stat&&r.kag.stat.current_scenario===r.scene&&(r.speaker||!r.kag.ftag||r.kag.ftag.array_tag===r.list)&&(!r.speaker||speakerNode(r.kag)===r.node)){r.node.textContent=r.source;r.rendered=r.source;}});
    }
    function refreshLabels(){
        if(speaker&&!applyLabel(speaker))speaker=null;
        choiceRecords=choiceRecords.filter(applyLabel);
    }
    function wrapSpeakerTags(tags){
        ['chara_new','chara_mod','chara_name','chara_ptext'].forEach(function(name){
            var tag=tags[name];if(!tag||typeof tag.start!=='function'||tag.start.tsumigeyaSpeaker)return;
            var start=tag.start;
            tag.start=function(pm){
                var kag=this.kag||(window.TYRANO&&window.TYRANO.kag);
                // jname is the display field, but preserve the engine registry
                // because some versions also resolve aliases by display name.
                if(pm&&displayMode!=='original'&&!(kag&&kag.stat&&(isOn(kag.stat.is_script)||isOn(kag.stat.is_html)))&&useful(pm.jname)&&plain(pm.jname)){
                    remember(pm.jname);
                    if(known(pm.jname)===null){capture(pm.jname);if(enabled)enqueue(pm.jname,false);}
                }
                var result=start.call(this,pm);
                if(name==='chara_ptext'||name==='chara_name'||name==='chara_mod')observeSpeaker(kag,false);
                return result;
            };
            tag.start.tsumigeyaSpeaker=true;
        });
    }
    function wrap(tags) {
        if (!tags) return;
        wrapSpeakerTags(tags);
        [['text', 'val'], ['glink', 'text'], ['ptext', 'text'], ['button', 'text'], ['link','text']].forEach(function (entry) {
            var tag = tags[entry[0]]; if (!tag || typeof tag.start !== 'function' || tag.start.tsumigeyaTranslated) return;
            var start = tag.start;
            tag.start = function (parameters) {
                var self=this, name=entry[0], field=entry[1], kag=self.kag || (window.TYRANO && window.TYRANO.kag);
                if(name==='text'){activeDisplay=null;observeSpeaker(kag,false);}
                if(!parameters||kag&&kag.stat&&(isOn(kag.stat.is_script)||isOn(kag.stat.is_html)))return start.call(self,parameters);
                var text=parameters[field];
                if(!useful(text)||displayMode==='original')return start.call(self,parameters);
                remember(text);
                var initial=plan(text),ctx=scenario(kag,name,parameters);
                function render(){
                    var copy=Object.assign({},parameters);
                    copy[field]=translate(text);
                    var record=null;
                    if(name==='text'){activeText=text;activeValue=copy[field];record={source:text,rendered:copy[field],kag:kag,ctx:ctx,span:null,retry:0,attempts:0};activeDisplay=record;}
                    var before=choiceNodes(name,copy);
                    var result=start.call(self,copy);
                    if(name!=='text')trackChoice(name,copy,text,copy[field],before,kag);
                    if(name==='ptext')observeSpeaker(kag,false);
                    if(record&&record===activeDisplay){record.span=currentSpan(kag);tryLateDisplay(record);}
                    return result;
                }
                if(!initial.missing.length){prefetch(ctx);return render();}
                initial.missing.forEach(capture);
                if(!enabled)return render();
                var work=enqueue(text,true);prefetch(ctx);
                // Never delay already translated rows because another row is missing.
                if(initial.saved)return render();
                // Custom plugin invocations and fast skip stay synchronous.
                // For an actual serial scenario tag, hold only this one tag
                // for a short bounded interval; never replay it after render.
                if(!ctx||kag.stat&&(isOn(kag.stat.is_skip)||isOn(kag.stat.is_auto)))return render();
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
        applyManual:function(t,v){if(!pair(t,v))return false;Object.defineProperty(dictionary,t,{value:v,enumerable:true,writable:true,configurable:true});rebuildTargets();remember(t);if(activeDisplay)tryLateDisplay(activeDisplay);refreshLabels();return true;},
        status:function(){var out=activeText?plan(activeText):{saved:0,missing:[],value:''};return {live:enabled,mode:displayMode,pending:pending.size,lines:activeText?out.saved+out.missing.length:0,saved:out.saved,applied:activeValue===out.value?out.saved:0,error:lastError};}
    };
    if(opts.liveTranslation)setEnabled(true);
    if (window.tyrano && window.tyrano.plugin && window.tyrano.plugin.kag) wrap(window.tyrano.plugin.kag.tag);
    function hook() {
        if (!window.TYRANO || !window.TYRANO.kag || !window.TYRANO.kag.ftag) return;
        var tags = window.TYRANO.kag.ftag.master_tag;
        if (!tags || !tags.text) return;
        wrap(tags); if(!hooked){hooked=true;clearInterval(poll);setInterval(hook,1000);} assist.translationReady=true;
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
