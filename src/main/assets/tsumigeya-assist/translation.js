(function () {
    'use strict';
    var assist = window.TsumigeyaAssist;
    try {
        var dictionary = assist.read('translations.json');
        if (!dictionary || Array.isArray(dictionary) || typeof dictionary !== 'object') throw new Error('Bản dịch không phải dạng từ điển');
        var has = Object.prototype.hasOwnProperty;
        var targets = Object.create(null), trimmed = Object.create(null), templates = [], missing = Object.create(null), missingOrder = [], missingHead = 0;
        var dirty = false, fileSystem = null, directory = null, captureSuppressed = 0, dictionaryStat = null, configStat = null;
        var MISSING_LIMIT = 5000;
        var opts = assist.options || {};
        var fontScale = typeof opts.fontScale === 'number' && opts.fontScale > 0 && opts.fontScale <= 1 ? opts.fontScale : 0.92;
        var selectedFont = opts.selectedFont === true;
        var mvFontName = 'YuriSelectedFont', mvFontStyle = null, mvFontUrl = '';
        var fontSizeExplicit = opts.fontSizeExplicit === true;
        var scaling = new WeakSet(), startingMessages=new WeakSet(), rawRenderDepth = 0;
        function withRawRender(fn) { rawRenderDepth++; try { return fn(); } finally { rawRenderDepth--; } }
        // Bitmap receives both full labels and individual glyphs. A glyph is
        // never a translation unit, even if a dictionary contains that letter.
        function singleGlyph(t) { return typeof t==='string' && /^\P{M}\p{M}*$/u.test(t); }
        function isTranslatedText(t) { return typeof t==='string' && !!(targets[t] || targets[t.replace(/^[ \t]+|[ \t]+$/g,'')]); }
        var wordWrap = opts.wordWrap !== false;
        function widthScale(x) { return typeof x === "number" && isFinite(x) ? Math.max(0.5, Math.min(1, x)) : 1; }
        var wrapWidth = widthScale(opts.wrapWidth);
        var displayMode = (opts.displayMode === 'bilingual' || opts.displayMode === 'original') ? opts.displayMode : 'translated';
        var NO_LINE_START = /^[，。！？、；：）】》」』”’.,!?;:\)\]\}\-—…]/;
        var ESCAPE_RE = /^([\\\x1b][A-Za-z]+(?:\[[^\]\r\n]*\]|<[^<>\r\n]*>)?|[\\\x1b][{}.!|><^$\\])/;

        // Keep only linguistic game text; never feed editor IDs, comments,
        // paths or standalone control placeholders to translation providers.
        var SAFE_TOKEN = /\\(?:[A-Za-z]+(?:\[[^\]\r\n]*\])?|#\[[^\]\r\n]*\]|[^\r\n])|#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})\b|%\{[^{}\r\n]+\}|\{\{[^{}\r\n]*\}\}|\{[^{}\r\n]*\}|\[[^\[\]\r\n]*\]|<[/!?]?[A-Za-z_][^<>\r\n]*>|%(?:\([^)]+\))?(?:\d+\$)?[#0 +\-]*[0-9]*(?:\.[0-9]+)?[sdifoxXegc%]|%\d+|\$[A-Za-z_][A-Za-z_0-9]*(?:\.[A-Za-z_][A-Za-z_0-9]*)*|【[A-Z]{1,8}[-_]?\d{1,8}[A-Z]*】|[①-⑳◆◇■□]|\b(?:[A-Za-z]{1,8}\d{1,8}[A-Za-z]{0,5}|B?\d{1,4}F|[A-Za-z]{1,8}[-_]\d{1,8}|[A-Za-z0-9]+(?:_[A-Za-z0-9-]+)+)\b|(?:https?:\/\/|file:\/\/)[^\s<>]+|(?:img|audio|Graphics|Audio|Data|Scripts|game|www|assets|plugins|tl)\/[\w.\/-]+|\b[\w-]+\.(?:png|jpe?g|webp|gif|bmp|ogg|m4a|wav|mp3|js|json|rb|rpyc?|rpa|rvdata2?|rxdata|exe|dll|ini|zip|rar)\b/g;
        // Plugin parameters can be arithmetic expressions passed to
        // convertEscapeCharacters before eval(). Never translate identifiers,
        // even if an old dictionary already contains a corrupted translation.
        var EXP_TOKEN = /[ \t]+|(?:[A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*|\[[0-9]+\])*|[0-9]+(?:\.[0-9]+)?|\.[0-9]+)|[+*/%<>=!&|?:-]{1,3}|[()]/y;
        function formulaLike(text) {
            if(typeof text!=='string'||text.length>2048)return false;
            var t=text.trim();
            if (!/[A-Za-z_$]/.test(t)||!/[+*/%<>=!&|?:-]/.test(t))return false;
            // Ordinary hyphenated words ("Well-being") are not expressions.
            if(!/[+*/%<>=!&|?:]/.test(t)&&!/(?:[0-9.$_]|[a-z][A-Z]|[ \t]-[ \t])/.test(t))return false;
            var pos=0,depth=0,binary=false,operand=true;
            while(pos<t.length){
                EXP_TOKEN.lastIndex=pos;var match=EXP_TOKEN.exec(t);
                if(!match)return false;
                var token=match[0];pos=EXP_TOKEN.lastIndex;
                if(/^[ \t]/.test(token))continue;
                if(token==='('){if(!operand)return false;depth++;continue;}
                if(token===')'){if(operand||--depth<0)return false;continue;}
                if(/^[+*/%<>=!&|?:-]/.test(token)){
                    if(operand){if(!/^[+!-]{1,2}$/.test(token))return false;}
                    else{binary=true;operand=true;}
                    continue;
                }
                if(!operand)return false;operand=false;
            }
            return binary&&!operand&&depth===0;
        }
        function hasFormulaLine(text){return text.split(/\r\n|\r|\n/).some(formulaLike);}
        function safeText(text) {
            if (typeof text!=='string'||!text.trim()||text.length>8192) return false;
            var t=text.trim();
            if (hasFormulaLine(t)||/^(?:\/\/|#|@|\/\*|\$[A-Za-z_]|[A-Za-z_$][\w.$\[\]']*\s*(?:=|\+=|-=|==|=>)\s*.+|[A-Za-z_][\w.:]*\s*\([^)]*\)\s*;?)$/s.test(t) ||
                /^(?:\/\/|[#@]|\/\*)/.test(t)||/^(?:[-—]{2,}|[◆◇■□①-⑳]).*(?:[-—]{2,}|[◆◇■□①-⑳])$/s.test(t)||
                /^\S*[_$]\S*$/.test(t)||/^(?:battlebacks?[12]?|autotiles|tilesets)$/i.test(t)||
                /^\S+\.(?:png|jpg|ogg|wav|json|js|rvdata2?)$/i.test(t))return false;
            var rest=t.replace(SAFE_TOKEN,' ').trim();
            return /\p{L}/u.test(rest)&&!/^\S*[_$]\S*$/.test(rest);
        }
        function safePair(src,dst) {
            if(!safeText(src)||typeof dst!=='string'||!dst.trim()||dst.length>16384||hasFormulaLine(dst))return false;
            if(JSON.stringify(src.match(/\r\n|\r|\n/g)||[])!==JSON.stringify(dst.match(/\r\n|\r|\n/g)||[]))return false;
            var a=src.match(SAFE_TOKEN)||[],b=dst.match(SAFE_TOKEN)||[],positional=function(t){return /^%[1-9][0-9]*$/.test(t);};
            if(!a.some(positional)&&!b.some(positional))return JSON.stringify(a)===JSON.stringify(b);
            // RPG Maker format() resolves explicit %n by argument identity.
            // Preserve anonymous/escaped controls and line breaks as barriers.
            var layout=new RegExp(SAFE_TOKEN.source+'|\\r\\n|\\r|\\n','g');
            function groups(text){var out=[],run=[];function flush(){run.sort();out=out.concat(run);run=[];}
                (text.match(layout)||[]).forEach(function(t){if(positional(t))run.push(t);else{flush();out.push(t);}});flush();return out;}
            return JSON.stringify(groups(src))===JSON.stringify(groups(dst));
        }
        function cleanDictionary(next){
            var clean=Object.create(null);Object.keys(next).forEach(function(key){if(safePair(key,next[key]))clean[key]=next[key];});return clean;
        }
        assist.safeText=safeText;assist.safePair=safePair;
        dictionary=cleanDictionary(dictionary);
        var dictionarySize=Object.keys(dictionary).length,templateMemo=new Map();
        function indexEntry(key,value) {
            if (typeof value !== 'string') return;
            targets[value] = true;
            var core=key.replace(/^[ \t]+|[ \t]+$/g,''),v=value.replace(/^[ \t]+|[ \t]+$/g,'');
            targets[v]=true;
            if(core!==key&&core&&safePair(core,v)){
                if(has.call(dictionary,core)&&dictionary[core].replace(/^[ \t]+|[ \t]+$/g,'')!==v||has.call(trimmed,core)&&trimmed[core]!==v)trimmed[core]=null;
                else trimmed[core]=v;
            }else if(has.call(trimmed,key)&&trimmed[key]!==v)trimmed[key]=null;
            // RPG Maker and custom localization tables substitute numbered
            // parameters at runtime. Reuse a saved translation for the expanded
            // text rather than translating the same template on every value.
            var placeholder=/(?:%\d+|<value\d*>)/;
            if(!placeholder.test(key)||!placeholder.test(value))return;
            var parts=key.split(/(%\d+|<value\d*>)/),names=[],pattern='^';
            // Prevent pathological template regexes from freezing the render
            // thread. Exact dictionary lookups are unaffected.
            if(key.length>512||parts.length>9)return;
            for(var i=2;i<parts.length-1;i+=2)if(!parts[i])return; // ambiguous adjacent values
            for(var i=0;i<parts.length;i++){
                if(/^(?:%\d+|<value\d*>)$/.test(parts[i])){names.push(parts[i]);pattern+='([\\s\\S]+?)';}
                else pattern+=parts[i].replace(/[.*+?^${}()|[\]\\]/g,'\\$&');
            }
            try{templates.push({re:new RegExp(pattern+'$'),names:names,target:value,length:key.length,prefix:parts[0],suffix:parts[parts.length-1]});}catch(e){}
        }
        function reindex() {
            targets=Object.create(null);trimmed=Object.create(null);templates=[];
            Object.keys(dictionary).forEach(function(key){indexEntry(key,dictionary[key]);});
            templates.sort(function(a,b){return b.length-a.length;});templateMemo.clear();
        }
        reindex();

        try {
            if (typeof require === 'function') {
                fileSystem = require('fs');
                if (assist.base.indexOf('file:') === 0) directory = require('url').fileURLToPath(assist.base);
                else if (typeof nw !== 'undefined' && nw.App && nw.App.startPath) {
                    directory = require('path').join(nw.App.startPath, decodeURIComponent(new URL(assist.base).pathname));
                    if (directory.slice(-1) !== require('path').sep) directory += require('path').sep;
                }
                if (!directory || fileSystem.lstatSync(require('path').resolve(directory)).isSymbolicLink()) throw new Error('Thư mục trợ giúp không hợp lệ');
                var prior = directory + 'missing.json';
                if (fileSystem.existsSync(prior) && !fileSystem.lstatSync(prior).isSymbolicLink()) {
                    var previous = JSON.parse(fileSystem.readFileSync(prior, 'utf8'));
                    if (Array.isArray(previous)) previous.slice(0, MISSING_LIMIT).forEach(function (text) {
                        if (safeText(text) && text.length <= 4096 && !missing[text]) { missing[text] = true; missingOrder.push(text); }
                    });
                }
            }
        } catch (ignored) { fileSystem = null; }

        function capture(text) {
            if (captureSuppressed || missing[text] || targets[text] || !safeText(text) || targets[text.replace(/^[ \t]+|[ \t]+$/g,'')] || !text.length || text.length > 4096 ||
                !/[\u3040-\u30ff\u3400-\u9fffA-Za-z]/.test(text)) return;
            if (missingOrder.length - missingHead >= MISSING_LIMIT) {
                delete missing[missingOrder[missingHead]];
                missingHead++;
                if (missingHead > MISSING_LIMIT) { missingOrder = missingOrder.slice(missingHead); missingHead = 0; }
            }
            missing[text] = true; missingOrder.push(text); dirty = true;
        }

        // A revision-specific URL/family prevents a stale browser font when
        // changing the selection while playing. Only app-local prepared fonts.
        function changeFont(next) {
            if (typeof next.selectedFont === 'boolean') selectedFont=next.selectedFont;
            var url=typeof next.mvFontUrl==='string'?next.mvFontUrl:mvFontUrl;
            if (!selectedFont) url='';
            if (url && !/^\/__yuri_assist__\/mv-font\/[a-f0-9-]{36}$/.test(url)) return;
            if (url===mvFontUrl && (!url || mvFontStyle)) return;
            mvFontUrl=url; mvFontName=url?'YuriMV-'+url.slice(url.lastIndexOf('/')+1):'YuriSelectedFont';
            if (typeof document==='undefined' || !document.head) return;
            if (!mvFontStyle) { mvFontStyle=document.createElement('style'); document.head.appendChild(mvFontStyle); }
            mvFontStyle.textContent=url?'@font-face{font-family:'+mvFontName+';src:url("'+url+'");font-display:swap;}':'';
            if (selectedFont&&document.fonts&&document.fonts.load)
                document.fonts.load('16px '+mvFontName).catch(function(){});
        }
        function applyConfig(next) {
            if (!next || typeof next !== 'object') return;
            changeFont(next);
            if (typeof next.fontScale === 'number' && next.fontScale > 0 && next.fontScale <= 1) fontScale = next.fontScale;
            if (typeof next.fontSizeExplicit === 'boolean') fontSizeExplicit = next.fontSizeExplicit;
            if (typeof next.wordWrap === 'boolean') wordWrap = next.wordWrap;
            if (typeof next.wrapWidth === 'number') wrapWidth = widthScale(next.wrapWidth);
            if (next.displayMode === 'translated' || next.displayMode === 'bilingual' || next.displayMode === 'original') {
                displayMode = next.displayMode;
            }
        }

        setInterval(function () {
            if (!fileSystem || !directory) {
                if (dirty && window.TsumigeyaIOSBridge && typeof window.TsumigeyaIOSBridge.syncMissing === 'function') {
                    var batch = Object.keys(missing);
                    if (batch.length) {
                        dirty = false;
                        window.TsumigeyaIOSBridge.syncMissing(batch, function (next) {
                            if (next && !Array.isArray(next) && typeof next === 'object') addDictionary(next);
                        });
                    }
                }
                return;
            }
            try {
                if (fileSystem.lstatSync(require('path').resolve(directory)).isSymbolicLink()) return;
                var dictionaryFile = directory + 'translations.json';
                if (!fileSystem.lstatSync(dictionaryFile).isSymbolicLink()) {
                    var stat = fileSystem.statSync(dictionaryFile);
                    if (!dictionaryStat || stat.mtimeMs !== dictionaryStat.mtimeMs || stat.size !== dictionaryStat.size) {
                        dictionaryStat = { mtimeMs: stat.mtimeMs, size: stat.size };
                        var next = JSON.parse(fileSystem.readFileSync(dictionaryFile, 'utf8'));
                        if (next && !Array.isArray(next) && typeof next === 'object') addDictionary(next);
                    }
                }
                var configFile = directory + 'config.json';
                if (fileSystem.existsSync(configFile) && !fileSystem.lstatSync(configFile).isSymbolicLink()) {
                    var cstat = fileSystem.statSync(configFile);
                    if (!configStat || cstat.mtimeMs !== configStat.mtimeMs || cstat.size !== configStat.size) {
                        configStat = { mtimeMs: cstat.mtimeMs, size: cstat.size };
                        applyConfig(JSON.parse(fileSystem.readFileSync(configFile, 'utf8')));
                    }
                }
                if (dirty) {
                    var destination = directory + 'missing.json', temp = directory + 'missing.tmp';
                    if ((fileSystem.existsSync(destination) && fileSystem.lstatSync(destination).isSymbolicLink()) ||
                        (fileSystem.existsSync(temp) && fileSystem.lstatSync(temp).isSymbolicLink())) return;
                    fileSystem.writeFileSync(temp, JSON.stringify(Object.keys(missing)), { encoding: 'utf8', flag: 'w' });
                    fileSystem.renameSync(temp, destination); dirty = false;
                }
            } catch (e) { /* 写入或热更新失败不影响游戏；下一次轮询重试。 */ }
        }, 1500);

        function addDictionary(next,replace) {
            var changed=false,refresh=false,rebuild=false,additions=[];
            // Revision snapshots commonly contain all 16k+ unchanged rows.
            // Compare values first; run expensive safety validation only for
            // changed rows. A small live response never clones the dictionary.
            if(replace!==false)Object.keys(dictionary).forEach(function(key){
                if(!has.call(next,key)){delete dictionary[key];dictionarySize--;changed=true;refresh=true;rebuild=true;}
            });
            Object.keys(next).forEach(function(key){
                var value=next[key],exists=has.call(dictionary,key);
                if(exists&&dictionary[key]===value)return;
                if(!safePair(key,value)){
                    if(replace!==false&&exists){delete dictionary[key];dictionarySize--;changed=true;refresh=true;rebuild=true;}return;
                }
                dictionary[key]=value;changed=true;
                if(exists){refresh=true;rebuild=true;}
                else{dictionarySize++;additions.push(key);if(key.indexOf('\n')>=0)refresh=true;}
            });
            if(!changed)return;
            if(rebuild)reindex();
            else{
                var oldTemplates=templates.length;
                additions.forEach(function(key){indexEntry(key,dictionary[key]);});
                if(templates.length!==oldTemplates)templates.sort(function(a,b){return b.length-a.length;});
            }
            var compact=false;
            Object.keys(missing).forEach(function(text){if(has.call(dictionary,text)||targets[text]){delete missing[text];compact=true;dirty=true;}});
            if(compact){var kept=[];for(var i=missingHead;i<missingOrder.length;i++)if(missing[missingOrder[i]])kept.push(missingOrder[i]);missingOrder=kept;missingHead=0;}
            lookupMemo.clear();templateMemo.clear();
            if(refresh&&assist.translationReady)refreshLoaded();
            if(window.__YuriLive&&window.__YuriLive.dictionaryChanged)window.__YuriLive.dictionaryChanged();
        }

        function fromTemplate(text) {
            if(templateMemo.has(text))return templateMemo.get(text);
            function memo(value){if(text.length<=512){templateMemo.set(text,value);if(templateMemo.size>512)templateMemo.delete(templateMemo.keys().next().value);}return value;}
            for (var i = 0; i < templates.length; i++) {
                var template=templates[i];if(template.prefix&&!text.startsWith(template.prefix)||template.suffix&&!text.endsWith(template.suffix))continue;var match=template.re.exec(text);
                if (!match) continue;
                // Repeated placeholders represent one value; reject a match
                // where that position differs instead of inventing a value.
                var values=Object.create(null),valid=true;
                function slotName(name){return name==='<value>'?'<value1>':name;}
                template.names.forEach(function(name,n){var slot=slotName(name),actual=match[n+1];if(has.call(values,slot)&&values[slot]!==actual)valid=false;else values[slot]=actual;});
                if(!valid)continue;
                return memo(template.target.replace(/%\d+|<value\d*>/g,function(whole){
                    var slot=slotName(whole);return has.call(values,slot)?values[slot]:whole;
                }));
            }
            return memo(null);
        }

        function exactStored(text) {
            if(typeof text!=='string')return null;
            if(has.call(dictionary,text)&&typeof dictionary[text]==='string')return dictionary[text];
            var m=/^([ \t]*)([\s\S]*?)([ \t]*)$/.exec(text);
            if(!m||!m[2])return null;
            var core=m[2];if(has.call(trimmed,core)&&trimmed[core]===null)return null;
            var candidate=has.call(dictionary,core)?dictionary[core].replace(/^[ \t]+|[ \t]+$/g,''):trimmed[core];
            if(typeof candidate!=='string')return null;
            var result=m[1]+candidate+m[3];
            return safePair(text,result)?result:null;
        }
        var lookupMemo=new Map();
        function lookup(text,visual) {
            if(typeof text!=='string')return text;
            if(visual&&isTranslatedText(text))return text;
            var saved=exactStored(text);if(saved!==null)return saved;
            if(targets[text])return text;
            if(lookupMemo.has(text)){var value=lookupMemo.get(text);if(value===text&&!captureSuppressed)capture(text);return value;}
            if (!safeText(text)) return text;
            if (text.indexOf('\n') >= 0) {
                var lines = text.split('\n');
                var anyChanged = false;
                var mapped = lines.map(function (line) {
                    var out = lookup(line,visual);
                    if (out !== line) anyChanged = true;
                    return out;
                });
                if (anyChanged) return mapped.join('\n');
                return text;
            }
            var applied=text.length<=4096?fromTemplate(text):null;
            var value=applied===null?text:applied;
            if(text.length<=512){lookupMemo.set(text,value);if(lookupMemo.size>1024)lookupMemo.delete(lookupMemo.keys().next().value);}
            if(applied===null)capture(text);
            return value;
        }

        function translate(text, isDialogue, visual) {
            if (typeof text !== 'string') return text;
            if (displayMode === 'original' || rawRenderDepth) return text;
            var out = lookup(text,visual);
            if (isDialogue && displayMode === 'bilingual' && out !== text) {
                return out + '\n' + text;
            }
            return out;
        }

        // 按窗口可用宽度对译文自动折行，保护控制符不被截断并避免中文标点落到行首。
        function wrapText(text, maxWidth, measureFn, iconWidth, initialFontSize) {
            if (typeof text !== 'string' || !text || !(maxWidth > 0) || typeof measureFn !== 'function') return text;
            maxWidth = Math.min(maxWidth, Math.max(1, Math.floor(maxWidth * wrapWidth)));
            iconWidth = iconWidth > 0 ? iconWidth : 34;
            var output = [], fontSize = initialFontSize;
            // Explicit page breaks and cursor positioning belong to the game.
            // A custom absolute-position command cannot be safely reflowed.
            if (/[\\\x1b](?:PX|PY)\[/i.test(text)) return text;
            function measure(s) { return measureFn(s, fontSize); }
            // Work with whole words, preserve original whitespace and keep both raw
            // backslash codes and RPG Maker's converted ESC codes atomic.
            text.split(/(\n|\f)/).forEach(function (para, index) {
                if (index % 2) {
                    output.push(para);
                    if (para === '\f') fontSize = initialFontSize;
                    return;
                }
                var lines = [];
                var line = '', width = 0, part = '', partWidth = 0, gap = '', gapWidth=0;
                function flush() {
                    if (!part) return;
                    if (width > 0 && width + gapWidth + partWidth > maxWidth) {
                        lines.push(line); line = ''; width = 0;
                        // Replace the separating whitespace with a visual line break.
                        // A leading/trailing gap must not force an over-wide line.
                        gap=''; gapWidth=0;
                    }
                    if (gapWidth+partWidth<=maxWidth) { line+=gap; width+=gapWidth; }
                    gap=''; gapWidth=0;
                    line += part; width += partWidth; part = ''; partWidth = 0;
                }
                function glyph(ch, w) {
                    if (partWidth + w > maxWidth && partWidth > 0) flush();
                    part += ch; partWidth += w;
                }
                for (var i = 0; i < para.length;) {
                    var rest = para.slice(i), esc = ESCAPE_RE.exec(rest);
                    if (esc) {
                        var code = esc[1], w = /^[\\\x1b]I\[\d+\]$/i.test(code) ? iconWidth : 0;
                        // Icon is one indivisible, visible glyph. Font/color/wait
                        // commands remain attached to the next text, never split.
                        if (w) flush();
                        glyph(code, w); i += code.length;
                        // MV/MZ measure the following glyphs using the new
                        // size. Do not call the game's escape processor here:
                        // it can trigger side effects in custom plugins.
                        if (typeof fontSize === 'number') {
                            if (/^[\\\x1b]\{$/.test(code) && fontSize <= 96) fontSize += 12;
                            if (/^[\\\x1b]\}$/.test(code) && fontSize >= 24) fontSize -= 12;
                            var sizeMatch = /^[\\\x1b]FS\[(\d+)\]$/i.exec(code);
                            if (sizeMatch) fontSize = Number(sizeMatch[1]);
                        }
                        if (w) flush();
                        continue;
                    }
                    // Keep Vietnamese combining marks and surrogate pairs intact.
                    var len = rest.codePointAt(0)>0xffff ? 2 : 1;
                    while (len<rest.length && /[\u0300-\u036f\u1ab0-\u1aff\u1dc0-\u1dff\u20d0-\u20ff\ufe20-\ufe2f]/.test(rest.charAt(len))) len++;
                    var ch = rest.slice(0,len), space = /^\s+$/.test(ch);
                    // East Asian text benefits from normal character boundaries;
                    // English/Vietnamese use natural whitespace boundaries.
                    if (space) {
                        flush(); gap += ch; gapWidth += measure(ch);
                    } else if (/[\u3040-\u30ff\u3400-\u9fff]/.test(ch)) {
                        flush(); glyph(ch, measure(ch)); flush();
                    } else glyph(ch, measure(ch));
                    i += ch.length;
                }
                flush(); if(width+gapWidth<=maxWidth)line+=gap; lines.push(line); output.push(lines.join('\n'));
            });
            return output.join('');
        }

        function showModeToast(mode) {
            if (typeof document === 'undefined' || !document.body) return;
            var label = mode === 'bilingual' ? 'Song ngữ (Shift+F9)' : (mode === 'original' ? 'Nguyên bản (Shift+F9)' : 'Bản dịch (Shift+F9)');
            var el = document.getElementById('tsumigeya-tr-toast');
            if (!el) {
                el = document.createElement('div');
                el.id = 'tsumigeya-tr-toast';
                el.style.cssText = 'position:fixed;top:14px;left:14px;z-index:2147483647;padding:6px 12px;border-radius:8px;background:rgba(20,22,26,0.85);color:#fff;font:13px/1.4 -apple-system,"PingFang SC",sans-serif;pointer-events:none;transition:opacity 0.25s;box-shadow:0 4px 12px rgba(0,0,0,0.35);';
                document.body.appendChild(el);
            }
            el.textContent = label;
            el.style.opacity = '1';
            clearTimeout(el._timer);
            el._timer = setTimeout(function () { el.style.opacity = '0'; }, 1600);
        }

        function setDisplayMode(mode) {
            if (mode !== 'translated' && mode !== 'bilingual' && mode !== 'original') return;
            if(displayMode===mode)return;
            displayMode = mode;
            if(assist.translationReady)refreshLoaded();
            if(window.__YuriLive&&window.__YuriLive.dictionaryChanged)window.__YuriLive.dictionaryChanged();
            showModeToast(mode);
        }

        function cycleDisplayMode() {
            var order = ['translated', 'bilingual', 'original'];
            var next = order[(order.indexOf(displayMode) + 1) % order.length];
            setDisplayMode(next);
        }

        if (typeof window.addEventListener === 'function') {
            window.addEventListener('keydown', function (ev) {
                if (ev && ev.shiftKey && ev.key === 'F9') {
                    cycleDisplayMode();
                    if (typeof ev.preventDefault === 'function') ev.preventDefault();
                }
            });
        }

        assist.translate = translate;
        assist.isRawRender = function(){return rawRenderDepth>0;};
        assist.withRawRender = withRawRender;
        assist.isTranslatedText = isTranslatedText;
        assist.replaceDictionary = function (next) { if (next && !Array.isArray(next) && typeof next === "object") addDictionary(next); };
        assist.dictionaryCount = function () { return dictionarySize; };
        assist.exactText = exactStored;
        assist.knownText = function(text) { var saved=exactStored(text);if(saved!==null)return saved;if(targets[text]||typeof text==='string'&&targets[text.replace(/^[ \t]+|[ \t]+$/g,'')])return text;return templates.length&&typeof text==='string'&&text.length<=4096&&safeText(text)?fromTemplate(text):null; };
        assist.mergeDictionary = function(next) { if(!next||Array.isArray(next)||typeof next!=="object")return;addDictionary(next,false); };
        assist.flushMissing = function () { if(window.TsumigeyaIOSBridge) window.TsumigeyaIOSBridge.syncMissing(Object.keys(missing)); };
        assist.wrapText = wrapText;
        assist.setDisplayMode = setDisplayMode;
        assist.getDisplayMode = function () { return displayMode; };
        assist.setMvAppearance = function(next) {
            if (!next || typeof next !== 'object') return false;
            applyConfig({ selectedFont: next.selectedFont, mvFontUrl: next.mvFontUrl,
                fontScale: next.fontScale, fontSizeExplicit: next.fontSizeExplicit,
                wordWrap: next.wordWrap, wrapWidth: next.wrapWidth });
            return true;
        };

        // Keep the original game text for safe snapshot refreshes. If a
        // game plugin actually changes a field later, treat that as its new
        // source rather than restoring stale text. No game code is replayed.
        var originalFields=new WeakMap();
        function field(object,key,dialogue){
            if(!object||typeof object[key]!=='string')return;
            var cache=originalFields.get(object);if(!cache){cache=Object.create(null);originalFields.set(object,cache);}
            var slot=cache[key], value=object[key];
            if(!slot||slot.last!==value){slot={source:value,last:value};cache[key]=slot;}
            var next=translate(slot.source,!!dialogue);object[key]=next;slot.last=next;
        }
        function refreshLoaded(){
            ['$dataActors','$dataClasses','$dataSkills','$dataItems','$dataWeapons','$dataArmors','$dataEnemies','$dataStates','$dataSystem','$dataMapInfos','$dataMap','$dataCommonEvents','$dataTroops'].forEach(function(name){if(window[name])database(window[name]);});
        }
        var fields = ['name', 'nickname', 'profile', 'description', 'message1', 'message2', 'message3', 'message4'];
        function nativeSparseLocalization() {
            var l=window.L10nMV;
            // L10nMV merges a positional string/choice overlay after stock
            // onLoad. Mutating the Japanese event list before that merge
            // changes slot consumption; retaining old source metadata also
            // overwrites the active language. Leave its data entirely raw and
            // resolve the dictionary at the existing visible render hooks.
            return !!(l&&typeof l.LoadL10nDataFile==='function'&&typeof l.ApplyToEventList==='function'&&
                typeof l.MergeCommonEventsData==='function'&&typeof l.MergeMapEventsData==='function');
        }
        function protectSparseOverlay() {
            if(!nativeSparseLocalization())return;
            var l=window.L10nMV,code=l.EventCode,status=l.ApplyStatus;
            // The native positional merger can write undefined or an array
            // into a dialogue row when a source language pack has fewer
            // strings than its current event page. Check the exact native
            // command/return contract, then reject the whole mismatched page
            // before any native mutation. Keep its original language text;
            // L10nMV still decides whether to warn or fail in strict mode.
            if(!code||code.Dialog!==401||code.ScrollText!==405||code.Choice!==102||code.ChoiceWhen!==402||
               !status||status.OK!==0||status.StringsNotValid!==1||status.EventsNotValid!==2||status.CountNotMatch!==3)return;
            hook(l,'ApplyToEventList',function(original){return function(overlay,list){
                if(!Array.isArray(overlay)||!overlay.length)return status.StringsNotValid;
                if(!Array.isArray(list)||!list.length)return status.EventsNotValid;
                var slot=0;
                for(var i=0;i<list.length;i++){
                    var cmd=list[i],p=cmd&&cmd.parameters;
                    if(!cmd||[code.Dialog,code.ScrollText,code.Choice].indexOf(cmd.code)<0)continue;
                    if(!Array.isArray(p)||!p.length)return status.EventsNotValid;
                    if(cmd.code===code.Dialog||cmd.code===code.ScrollText){
                        if(typeof p[0]!=='string')return status.EventsNotValid;
                        if(!p[0])continue;
                        if(slot>=overlay.length)return status.CountNotMatch;
                        if(typeof overlay[slot]!=='string')return status.StringsNotValid;
                    }else{
                        if(!Array.isArray(p[0])||!p[0].every(function(t){return typeof t==='string';}))return status.EventsNotValid;
                        if(slot>=overlay.length)return status.CountNotMatch;
                        var c=overlay[slot];
                        if(!Array.isArray(c)||!c.every(function(t){return typeof t==='string';}))return status.StringsNotValid;
                        if(c.length!==p[0].length)return status.CountNotMatch;
                    }
                    slot++;
                }
                return slot===overlay.length?original.apply(this,arguments):status.CountNotMatch;
            };});
        }
        function database(object) {
            if(nativeSparseLocalization())return;
            captureSuppressed++;
            try { translateDatabase(object); } finally { captureSuppressed--; }
        }
        function translateDatabase(object) {
            var knownDatabase = ['$dataActors', '$dataClasses', '$dataSkills', '$dataItems', '$dataWeapons', '$dataArmors', '$dataEnemies', '$dataStates'].some(function (name) { return window[name] === object; });
            if (knownDatabase && Array.isArray(object)) object.forEach(function (row) {
                if (!row || typeof row !== 'object') return;
                fields.forEach(function (key) { field(row,key,false); });
            });
            if (object === window.$dataSystem) {
                ['gameTitle', 'currencyUnit'].forEach(function (key) { field(object,key,false); });
                ['elements', 'skillTypes', 'weaponTypes', 'armorTypes', 'equipTypes'].forEach(function (key) {
                    if (Array.isArray(object[key])) object[key].forEach(function(v,i){field(object[key],i,false);});
                });
                function terms(value) {
                    if(value&&typeof value==='object')Object.keys(value).forEach(function(k){if(typeof value[k]==='string')field(value,k,false);else terms(value[k]);});
                }
                if (object.terms) terms(object.terms);
            }
            if (object === window.$dataMap) {
                field(object,"displayName",false);
                (object.events || []).forEach(function (event) { if (event) (event.pages || []).forEach(function (p) { commands(p.list); }); });
            }
            if (object === window.$dataCommonEvents) (object || []).forEach(function (e) { if (e) commands(e.list); });
            if (object === window.$dataTroops) {
                (object || []).forEach(function (t) {
                    if (!t) return;
                    (t.pages || []).forEach(function (p) { commands(p.list); });
                });
            }
        }
        function commands(list) {
            if (!Array.isArray(list)) return;
            var i = 0;
            while (i < list.length) {
                var cmd = list[i], p = cmd && cmd.parameters;
                if (!p) { i++; continue; }
                if (cmd.code === 401 || cmd.code === 405) {
                    var start = i, lines = [];
                    while (i < list.length && list[i] && list[i].code === cmd.code && list[i].parameters && typeof list[i].parameters[0] === 'string') {
                        if(typeof list[i]._yuriOriginalText!=="string")list[i]._yuriOriginalText=list[i].parameters[0];
                        lines.push(list[i]._yuriOriginalText);
                        i++;
                    }
                    // A malformed/custom 401/405 parameter is not text.
                    // Always advance even if the first row is non-string.
                    if(i===start){i++;continue;}
                    var merged = lines.join('\n');
                    if (displayMode !== 'original' && has.call(dictionary, merged) && typeof dictionary[merged] === 'string') {
                        var translatedBlock = displayMode === 'bilingual' && dictionary[merged] !== merged
                            ? (dictionary[merged] + '\n' + merged) : dictionary[merged];
                        var outLines = translatedBlock.split('\n');
                        for (var k = 0; k < lines.length; k++) {
                            if (k < lines.length - 1) list[start + k].parameters[0] = k < outLines.length ? outLines[k] : '';
                            else list[start + k].parameters[0] = k < outLines.length ? outLines.slice(k).join('\n') : '';
                        }
                    } else {
                        for (var j = start; j < i; j++) {
                            list[j].parameters[0] = translate(list[j]._yuriOriginalText, true);
                        }
                    }
                    continue;
                }
                if (cmd.code === 102 && Array.isArray(p[0])) {if(!Array.isArray(cmd._yuriOriginalChoices))cmd._yuriOriginalChoices=p[0].slice();p[0]=cmd._yuriOriginalChoices.map(function(c){return translate(c,false);});}
                if (cmd.code === 101 && p.length > 4) {if(typeof cmd._yuriOriginalSpeaker!=='string')cmd._yuriOriginalSpeaker=p[4];p[4]=translate(cmd._yuriOriginalSpeaker,false);}
                if ([320, 324, 325].indexOf(cmd.code) >= 0) field(p,1,false);
                i++;
            }
        }
        function hook(object, key, wrap) {
            if (!object || typeof object[key] !== 'function') return;
            var original = object[key]; object[key] = wrap(original);
        }
        // Apply relative size at both native drawing and measurement boundaries,
        // including sprites, HUDs and plugin-created bitmaps. A nested native
        // text measurement must never scale twice or mutate the game font state.
        function effectiveScale() {
            return fontSizeExplicit || displayMode !== 'original' ? fontScale : 1;
        }
        function withScaledFont(bitmap, fn) {
            var base = bitmap.fontSize, scale = effectiveScale();
            if (scale === 1 || typeof base !== 'number' || !isFinite(base) || base <= 0 || scaling.has(bitmap)) return fn();
            var size = Math.max(Math.min(8, base), Math.round(base * scale));
            scaling.add(bitmap);
            try { bitmap.fontSize = size; } catch (ignored) {
                try { bitmap.fontSize = base; } catch (_) {}
                scaling.delete(bitmap); return fn();
            }
            try { return fn(); }
            finally { try { bitmap.fontSize = base; } catch (_) {} scaling.delete(bitmap); }
        }
        function fitting(original) {
            return function (text, x, y, maxWidth) {
                var self=this, args = Array.prototype.slice.call(arguments), translated = rawRenderDepth||singleGlyph(text)?text:translate(text, false, true);
                args[0] = translated;
                return withRawRender(function(){return withScaledFont(self, function () {
                    // Preserve all arguments and the native vertical baseline.
                    // Fit labels newly enlarged by a replacement face too.
                    if (typeof translated !== 'string' || translated.length <= 1 || !(maxWidth > 0) || (!selectedFont && ((translated === text && !targets[text]) || displayMode === 'original')))
                        return original.apply(self, args);
                    var width, saved = self.fontSize;
                    try { width = self.measureTextWidth(translated); } catch (ignored) { return original.apply(self,args); }
                    if (typeof saved === 'number' && width > maxWidth) {
                        var size = Math.max(Math.min(8,saved), Math.floor(saved * maxWidth / width));
                        if (size < saved) {
                            try { self.fontSize = size; } catch (ignored) { return original.apply(self,args); }
                            try { return original.apply(self, args); }
                            finally { try { self.fontSize = saved; } catch (_) {} }
                        }
                    }
                    return original.apply(self, args);
                });});
            };
        }
        function install() {
            if (!window.DataManager || !window.Bitmap || !window.Window_Base) return false;
            protectSparseOverlay();
            // Apply the live selected face to native render AND measurement,
            // preserving all game-supplied fallback fonts, bold/italic state.
            hook(Bitmap.prototype, '_makeFontNameText', function (original) { return function () {
                if (!selectedFont) return original.apply(this, arguments);
                var prior = this.fontFace;
                try { this.fontFace = mvFontName + ',' + prior; } catch (ignored) { return original.apply(this,arguments); }
                try { return original.apply(this, arguments); }
                finally { try { this.fontFace = prior; } catch (_) {} }
            }; });
            changeFont(opts);
            hook(DataManager, 'onLoad', function (original) { return function (object) { original.apply(this, arguments); database(object); }; });
            hook(Bitmap.prototype, 'drawText', fitting);
            var rawMeasureTextWidth = Bitmap.prototype.measureTextWidth;
            hook(Bitmap.prototype, 'measureTextWidth', function (original) { return function (text) {
                var self=this;
                var measured=rawRenderDepth||singleGlyph(text)?text:translate(text,false,true);
                return withScaledFont(self,function(){ return original.call(self, measured); });
            }; });
            function reflowMessage(self,text,state) {
                if(!wordWrap||!(fontSizeExplicit||displayMode!=='original')||typeof text!=='string'||!self.contents||typeof self.contentsWidth!=='function')return text;
                var width=self.contentsWidth();
                if(typeof self.contents.width==='number'&&self.contents.width>0)width=Math.min(width,self.contents.width);
                if(!(width>0))return text;
                var faceOffset=(window.$gameMessage&&typeof $gameMessage.faceName==='function'&&$gameMessage.faceName())?168:0;
                if(state){
                    var left=typeof state.left==='number'?state.left:typeof state.startX==='number'?state.startX:state.x;
                    if(typeof left==='number'&&isFinite(left))faceOffset=state.rtl?width-left:left;
                }else if(typeof self.newLineX==='function'){
                    try{var offset=self.newLineX({rtl:false});if(isFinite(offset)&&offset>=0)faceOffset=offset;}catch(ignored){}
                }
                var maxW=width-Math.max(0,faceOffset)-4;
                if(!(maxW>16))return text;
                var originalSize=self.contents.fontSize,baseSize=originalSize;
                // Native startMessage has reset the actual font, including game
                // plugins. The pre-start conversion fallback uses standard size.
                if(!state){
                    if(typeof self.standardFontSize==='function')baseSize=self.standardFontSize();
                    else if(window.$gameSystem&&typeof $gameSystem.mainFontSize==='function')baseSize=$gameSystem.mainFontSize();
                }
                var scale=effectiveScale();
                if(typeof baseSize==='number'&&scale!==1)baseSize=Math.max(Math.min(8,baseSize),Math.round(baseSize*scale));
                try{return wrapText(text,maxW,function(part,size){
                    if(typeof size==='number')self.contents.fontSize=size;
                    return rawMeasureTextWidth.call(self.contents,part);
                },window.ImageManager&&(ImageManager.iconWidth||ImageManager._iconWidth||32)+2,baseSize);}
                catch(ignored){return text;}
                finally{self.contents.fontSize=originalSize;}
            }
            if(window.Window_Message)hook(Window_Message.prototype,'startMessage',function(original){return function(){
                var self=this,args=arguments,result;
                // Avoid inserting line breaks into a raw name/voice command
                // before plugins convert it. Wrap the actual ready-to-draw text.
                startingMessages.add(self);
                try{result=original.apply(self,args);}finally{startingMessages.delete(self);}
                var state=self._textState;
                if(state&&state.index===0&&typeof state.text==='string'){
                    var wrapped=reflowMessage(self,state.text,state);
                    if(wrapped!==state.text){
                        state.text=wrapped;
                        if(typeof self.calcTextHeight==='function'){
                            try{state.height=withRawRender(function(){return self.calcTextHeight(state,false);});}catch(ignored){}
                        }
                    }
                }
                return result;
            };});
            // Convert escape sequences is a public engine utility, NOT a
            // rendering API. Plugins also use it for formulas, file names,
            // commands and conditions. Translate at real visual call sites.
            // Translate only at full-text visual entry points. Native MV
            // typewriters draw one glyph at a time; MZ flushes text-state
            // buffers. Both must measure/draw the already resolved text raw.
            ['drawText','drawTextEx','textSizeEx'].forEach(function(key){
                hook(Window_Base.prototype,key,function(original){return function(text){
                    var self=this,args=Array.prototype.slice.call(arguments);
                    if(typeof text==='string'&&!rawRenderDepth)args[0]=translate(text,false,true);
                    return withRawRender(function(){return original.apply(self,args);});
                };});
            });
            ['processNormalCharacter','processCharacter','flushTextState','processAllText'].forEach(function(key){
                hook(Window_Base.prototype,key,function(original){return function(){
                    var self=this,args=arguments;
                    return withRawRender(function(){return original.apply(self,args);});
                };});
            });
            if(window.Window_Message)hook(Window_Message.prototype,'updateMessage',function(original){return function(){
                var self=this,args=arguments;
                return withRawRender(function(){return original.apply(self,args);});
            };});
            hook(Window_Base.prototype, 'convertEscapeCharacters', function (original) { return function (text) {
                var gm=window.$gameMessage, onDialogue=window.Window_Message&&this instanceof window.Window_Message;
                var onScroll=window.Window_ScrollText&&this instanceof window.Window_ScrollText;
                // The stock message renderer converts exactly its current
                // allText(). Arbitrary conversions in any window stay raw.
                if(rawRenderDepth||!(onDialogue||onScroll)||typeof text!=='string')return original.apply(this,arguments);
                var active=gm&&(typeof gm.allText==='function'?gm.allText():Array.isArray(gm._texts)?gm._texts.join('\n'):null);
                if(text!==active||hasFormulaLine(text))return original.apply(this,arguments);
                var translated = translate(text, false, true);
                var args=Array.prototype.slice.call(arguments);args[0]=translated;
                var converted = original.apply(this,args);
                // Normal startMessage has a more accurate actual text-state
                // width after plugins finish placement and size changes.
                if(onDialogue&&!startingMessages.has(this))converted=reflowMessage(this,converted,null);
                return converted;
            }; });
            if (window.Window_Command) hook(Window_Command.prototype, 'addCommand', function (original) { return function () {
                var args = Array.prototype.slice.call(arguments); args[0] = translate(args[0], false); return original.apply(this, args);
            }; });
            if (window.Game_Message) {
                hook(Game_Message.prototype, 'add', function (original) { return function (text) { return original.call(this, translate(text, true)); }; });
                hook(Game_Message.prototype, 'setChoices', function (original) { return function () {
                    var args = Array.prototype.slice.call(arguments); args[0] = args[0].map(function (c) { return translate(c, false); }); return original.apply(this, args);
                }; });
            }
            ['$dataActors', '$dataClasses', '$dataSkills', '$dataItems', '$dataWeapons', '$dataArmors', '$dataEnemies', '$dataStates', '$dataSystem', '$dataMapInfos', '$dataMap', '$dataCommonEvents', '$dataTroops'].forEach(function (name) {
                if (window[name]) database(window[name]);
            });
            assist.translationReady = true; return true;
        }
        if (!install()) {
            var attempts = 0, timer = setInterval(function () {
                try { if (install() || ++attempts > 300) clearInterval(timer); }
                catch (e) { clearInterval(timer); assist.errors.push('Không khởi tạo được dịch: ' + e.message); }
            }, 100);
        }
    } catch (e) { assist.errors.push('Dịch thất bại: ' + e.message); }
}());
