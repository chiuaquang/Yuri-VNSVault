(function () {
    'use strict';
    var assist = window.TsumigeyaAssist, api = assist.cheats;
    if (!api) return;

    var host = document.createElement('div');
    host.id = 'tsumigeya-assist-panel';
    host.style.cssText = 'position:fixed;z-index:2147483647;top:12px;right:12px;left:auto;bottom:auto;margin:0;padding:0;border:0;background:transparent;overflow:visible;font:13px/1.45 -apple-system,BlinkMacSystemFont,"SF Pro Text","PingFang SC","Hiragino Sans GB",system-ui,sans-serif;';
    var root = host.attachShadow ? host.attachShadow({ mode: 'open' }) : host;

    var style = document.createElement('style');
    style.textContent = [
        ':host{color:#f4f4f6;color-scheme:dark;font-size:13px;line-height:1.45;-webkit-font-smoothing:antialiased}',
        '*{box-sizing:border-box}',
        '::-webkit-scrollbar{width:7px;height:7px}',
        '::-webkit-scrollbar-track{background:transparent}',
        '::-webkit-scrollbar-thumb{background:rgba(255,255,255,.16);border-radius:99px}',
        '::-webkit-scrollbar-thumb:hover{background:rgba(255,255,255,.28)}',

        '#toggle{display:inline-flex;align-items:center;gap:7px;padding:7px 13px;border-radius:999px;border:1px solid rgba(255,255,255,.16);background:rgba(20,20,24,.88);backdrop-filter:blur(14px);-webkit-backdrop-filter:blur(14px);color:#f4f4f6;font-size:12.5px;font-weight:600;cursor:pointer;box-shadow:0 6px 20px rgba(0,0,0,.45);transition:background .15s,border-color .15s,transform .12s;user-select:none}',
        '#toggle:hover{background:rgba(34,34,40,.95);border-color:rgba(255,255,255,.28)}',
        '#toggle:active{transform:scale(.97)}',

        '#panel{position:relative;display:flex;flex-direction:column;width:min(880px,92vw);height:min(640px,86vh);min-width:0;min-height:0;max-width:96vw;max-height:94vh;background:rgba(22,22,26,.96);backdrop-filter:blur(18px);-webkit-backdrop-filter:blur(18px);border:1px solid rgba(255,255,255,.12);border-radius:14px;box-shadow:0 20px 60px rgba(0,0,0,.65),inset 0 1px 0 rgba(255,255,255,.08);overflow:hidden;transition:opacity .15s}',
        '.resizer{position:absolute;z-index:20;touch-action:none}',
        '.resizer-e{top:0;right:0;width:6px;height:100%;cursor:ew-resize}',
        '.resizer-s{left:0;bottom:0;width:100%;height:6px;cursor:ns-resize}',
        '.resizer-se{right:0;bottom:0;width:14px;height:14px;cursor:nwse-resize;background:linear-gradient(135deg,transparent 50%,rgba(255,255,255,.28) 50%,rgba(255,255,255,.28) 62%,transparent 62%,transparent 76%,rgba(255,255,255,.28) 76%,rgba(255,255,255,.28) 88%,transparent 88%);border-bottom-right-radius:10px}',
        '#panel[hidden]{display:none!important}',
        '#panel.ghost{opacity:.58}',
        '#panel.ghost:hover{opacity:.94}',

        '.topbar{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:10px 14px;background:#121215;border-bottom:1px solid rgba(255,255,255,.08);cursor:move;user-select:none;flex-shrink:0}',
        '.topbar-left{display:flex;align-items:center;gap:9px;min-width:0}',
        '.topbar-title{font-size:13.5px;font-weight:650;letter-spacing:.01em;color:#f4f4f6;margin:0;white-space:nowrap}',
        '.kbd{font-size:11px;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;color:#a1a1aa;background:#202026;border:1px solid rgba(255,255,255,.09);padding:1px 6px;border-radius:5px;white-space:nowrap}',
        '.conn-pill{display:inline-flex;align-items:center;gap:5px;font-size:11.5px;color:#a1a1aa;background:#1c1c21;border:1px solid rgba(255,255,255,.08);padding:2px 8px;border-radius:999px;white-space:nowrap}',
        '.conn-dot{width:7px;height:7px;border-radius:50%;background:#71717a;flex-shrink:0}',
        '.conn-pill.on{color:#86efac;border-color:rgba(34,197,94,.28);background:rgba(34,197,94,.1)}',
        '.conn-pill.on .conn-dot{background:#22c55e;box-shadow:0 0 8px rgba(34,197,94,.7)}',
        '.topbar-right{display:flex;align-items:center;gap:6px;flex-shrink:0}',

        '.shell{display:flex;flex:1;min-height:0;overflow:hidden}',
        'nav.sidebar{width:148px;flex-shrink:0;background:#111114;border-right:1px solid rgba(255,255,255,.08);padding:10px 8px;overflow-y:auto;display:flex;flex-direction:column;gap:2px}',
        '.nav-group{font-size:10.5px;font-weight:600;letter-spacing:.06em;text-transform:uppercase;color:#71717a;padding:10px 9px 4px}',
        '.nav-group:first-child{padding-top:2px}',
        '.nav-item{display:flex;align-items:center;gap:4px;position:relative}',
        'nav.sidebar button{flex:1;text-align:left;padding:7px 10px;border-radius:8px;border:1px solid transparent;background:transparent;color:#a1a1aa;font-size:12.5px;font-weight:500;cursor:pointer;transition:background .12s,color .12s}',
        'nav.sidebar button:hover{background:rgba(255,255,255,.06);color:#f4f4f6}',
        'nav.sidebar button.active{background:#24242b;color:#ffffff;border-color:rgba(255,255,255,.11);font-weight:600}',
        '.nav-badge{position:absolute;right:8px;pointer-events:none;font-size:10.5px;font-weight:600;font-variant-numeric:tabular-nums;padding:0 5px;min-width:17px;height:17px;line-height:17px;text-align:center;border-radius:999px;background:rgba(34,197,94,.18);color:#86efac}',
        '.nav-badge[hidden]{display:none!important}',

        '.main{flex:1;min-width:0;overflow-y:auto;padding:14px 16px;background:#17171b}',
        'section[hidden]{display:none!important}',

        '.footer{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:7px 14px;background:#121215;border-top:1px solid rgba(255,255,255,.08);flex-shrink:0;min-height:32px}',
        '.status{font-size:12px;color:#d4d4d8;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;flex:1;min-width:0}',
        '.status.ok{color:#86efac}',
        '.status.err{color:#fca5a5}',
        '.status.warn{color:#fcd34d}',
        '.footer-tip{font-size:11px;color:#71717a;white-space:nowrap;flex-shrink:0}',

        'button,input,select{font:inherit;color:#f4f4f6;border-radius:7px;border:1px solid rgba(255,255,255,.12);background:#232329;padding:5px 10px;outline:none;transition:background .12s,border-color .12s,color .12s}',
        'input,select{background:#1b1b20;padding:5px 8px}',
        'input:focus,select:focus{border-color:rgba(255,255,255,.36);background:#202026}',
        'input::placeholder{color:#71717a}',
        'input[type=number]{font-variant-numeric:tabular-nums}',
        'input[type=checkbox]{padding:0;width:15px;height:15px;accent-color:#22c55e;cursor:pointer;flex-shrink:0}',
        'button{cursor:pointer;font-weight:500;white-space:nowrap}',
        'button:hover{background:#2d2d36;border-color:rgba(255,255,255,.2)}',
        'button:active{transform:translateY(.5px)}',
        'button.primary{background:#f4f4f6;color:#111114;border-color:#f4f4f6;font-weight:600}',
        'button.primary:hover{background:#ffffff;border-color:#ffffff}',
        'button.accent{background:rgba(34,197,94,.16);color:#86efac;border-color:rgba(34,197,94,.35)}',
        'button.accent:hover{background:rgba(34,197,94,.24)}',
        'button.danger{background:rgba(239,68,68,.12);color:#fca5a5;border-color:rgba(239,68,68,.28)}',
        'button.danger:hover{background:rgba(239,68,68,.22);border-color:rgba(239,68,68,.45)}',
        'button.danger.armed{background:#dc2626;color:#fff;border-color:#ef4444}',
        'button.ghost{background:transparent;border-color:rgba(255,255,255,.1);color:#a1a1aa}',
        'button.ghost:hover{background:rgba(255,255,255,.06);color:#f4f4f6}',
        'button.sm{padding:3px 8px;font-size:12px;border-radius:6px}',
        'button.active{background:#f4f4f6;color:#111114;border-color:#f4f4f6;font-weight:600}',
        'label{display:inline-flex;align-items:center;gap:6px;cursor:pointer;user-select:none}',

        '.grid-2{display:grid;grid-template-columns:repeat(auto-fit,minmax(280px,1fr));gap:12px}',
        '.card{background:#1d1d22;border:1px solid rgba(255,255,255,.085);border-radius:11px;padding:13px 14px;box-shadow:inset 0 1px 0 rgba(255,255,255,.04);display:flex;flex-direction:column;gap:10px}',
        '.card-head{display:flex;align-items:center;justify-content:space-between;gap:8px}',
        '.card-title{font-size:12.5px;font-weight:650;color:#e4e4e7;margin:0;letter-spacing:.01em}',
        '.card-sub{font-size:11.5px;color:#71717a}',
        '.row{display:flex;flex-wrap:wrap;gap:7px;align-items:center}',
        '.row.tight{gap:5px}',
        '.spacer{flex:1}',
        '.note{font-size:12px;color:#a1a1aa;line-height:1.55}',
        '.big-num{font-size:20px;font-weight:700;font-variant-numeric:tabular-nums;color:#f4f4f6;letter-spacing:-.01em}',

        '.seg{display:inline-flex;background:#141418;border:1px solid rgba(255,255,255,.08);border-radius:8px;padding:2px;gap:2px}',
        '.seg button{border:0;background:transparent;color:#a1a1aa;padding:4px 9px;font-size:12px;border-radius:6px}',
        '.seg button:hover{color:#f4f4f6;background:rgba(255,255,255,.06)}',
        '.seg button.active{background:#f4f4f6;color:#111114;font-weight:600}',

        '.switch-row{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:7px 10px;background:#17171c;border:1px solid rgba(255,255,255,.06);border-radius:8px}',
        '.switch-meta{display:flex;flex-direction:column;gap:1px}',
        '.switch-title{font-size:12.5px;font-weight:500;color:#e4e4e7}',
        '.switch-desc{font-size:11px;color:#71717a}',

        '.subnav{display:flex;gap:5px;flex-wrap:wrap;margin-bottom:8px}',
        '.subnav button{padding:4px 10px;font-size:12px;border-radius:999px;background:#202026;border-color:rgba(255,255,255,.09);color:#a1a1aa}',
        '.subnav button:hover{color:#f4f4f6;background:#2a2a33}',
        '.subnav button.active{background:#f4f4f6;color:#111114;border-color:#f4f4f6}',

        '.pills{display:inline-flex;gap:4px;flex-wrap:wrap}',
        '.pills button{padding:3px 9px;font-size:11.5px;border-radius:999px;background:#1c1c22;border-color:rgba(255,255,255,.09);color:#a1a1aa}',
        '.pills button.active{background:#2d2d37;color:#fff;border-color:rgba(255,255,255,.24)}',

        '.mm{display:grid;grid-template-columns:minmax(0,1fr) 256px;gap:10px;height:min(48vh,410px);margin-top:8px}',
        '.mm-list{overflow:auto;border:1px solid rgba(255,255,255,.09);border-radius:9px;background:#141418}',
        '.mm-list table{width:100%;border-collapse:collapse}',
        '.mm-list tr{cursor:pointer;content-visibility:auto;contain-intrinsic-size:auto 29px;transition:background .08s}',
        '.mm-list tr:hover{background:#202028}',
        '.mm-list tr.sel{background:#2c2c38}',
        '.mm-list tr.locked td.n{color:#86efac}',
        '.mm-list td{padding:5px 7px;border-bottom:1px solid rgba(255,255,255,.045);font-size:12.5px;white-space:nowrap}',
        '.mm-list td.c{width:26px;text-align:center}',
        '.mm-list td.id{color:#71717a;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:11.5px}',
        '.mm-list td.n{overflow:hidden;text-overflow:ellipsis;max-width:0;width:100%;color:#e4e4e7}',
        '.mm-list td.v{text-align:right;font-variant-numeric:tabular-nums;color:#a1a1aa;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:12px}',
        '.mm-list td.v.nonzero{color:#f4f4f6;font-weight:600}',
        '.mm-list td.v.on{color:#86efac;font-weight:600}',
        '.mm-side{border:1px solid rgba(255,255,255,.09);border-radius:9px;padding:12px;display:flex;flex-direction:column;gap:9px;overflow:auto;background:#1a1a20}',
        '.mm-side strong{font-size:14px;color:#ffffff;line-height:1.35;word-break:break-word}',
        '.mm-side .desc{flex:1;min-height:48px;color:#a1a1aa;white-space:pre-wrap;line-height:1.55;font-size:12px;background:#141418;border:1px solid rgba(255,255,255,.06);border-radius:7px;padding:8px}',

        '.data{width:100%;border-collapse:collapse;background:#18181d;border:1px solid rgba(255,255,255,.08);border-radius:9px;overflow:hidden}',
        '.data th{text-align:left;padding:7px 9px;font-size:11.5px;font-weight:600;color:#71717a;background:#141418;border-bottom:1px solid rgba(255,255,255,.08)}',
        '.data td{text-align:left;padding:6px 9px;border-bottom:1px solid rgba(255,255,255,.05);font-size:12.5px;vertical-align:middle}',
        '.data tr:last-child td{border-bottom:0}',
        '.data tr.locked-row{background:rgba(34,197,94,.06)}',
        '.data input[type=number],.data input[type=text]{width:104px;padding:4px 7px;font-size:12.5px}',
        '.data select{max-width:210px;padding:4px 7px;font-size:12px}',
        '.val-pill{display:inline-block;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:12px;color:#d4d4d8;background:#23232a;padding:2px 7px;border-radius:5px;font-variant-numeric:tabular-nums}',

        '.tree{font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:12px;line-height:1.65;white-space:pre-wrap;max-height:42vh;overflow:auto;background:#121216;border:1px solid rgba(255,255,255,.08);border-radius:9px;padding:10px;color:#d4d4d8}',

        '.mm-map-wrap{display:flex;gap:12px;align-items:flex-start;flex-wrap:wrap}',
        '.minimap-stage{position:relative;width:296px;height:212px;background:#0e0e12;background-image:linear-gradient(rgba(255,255,255,.035) 1px,transparent 1px),linear-gradient(90deg,rgba(255,255,255,.035) 1px,transparent 1px);background-size:20px 20px;border:1px solid rgba(255,255,255,.12);border-radius:9px;overflow:hidden;flex-shrink:0}',
        '.minimap-dot{position:absolute;width:9px;height:9px;margin:-4.5px 0 0 -4.5px;border-radius:50%;border:1px solid #09090b;padding:0;cursor:pointer}',
        '.minimap-dot.player{width:11px;height:11px;margin:-5.5px 0 0 -5.5px;background:#ff4d6d;border:2px solid #fff;z-index:4;pointer-events:none;box-shadow:0 0 8px rgba(255,77,109,.8)}',
        '.minimap-dot.transfer{background:#38bdf8;z-index:3}',
        '.minimap-dot.chest{background:#fbbf24;z-index:3}',
        '.minimap-dot.npc{background:#4ade80;z-index:2}',
        '.minimap-dot.event{background:#cbd5e1;z-index:2}',
        '.minimap-dot.inactive{background:#52525b;opacity:.55;z-index:1}',
        '.minimap-dot.sel{outline:2px solid #fff;outline-offset:1px;z-index:5}',
        '.minimap-legend{display:flex;flex-wrap:wrap;gap:9px;font-size:11px;color:#a1a1aa}',
        '.minimap-swatch{display:inline-block;width:8px;height:8px;border-radius:50%;margin-right:4px;vertical-align:middle}',
        '#minimap-float{position:fixed;top:12px;left:12px;display:flex;flex-direction:column;background:rgba(18,18,22,.92);backdrop-filter:blur(12px);border:1px solid rgba(255,255,255,.14);border-radius:10px;padding:9px;box-shadow:0 10px 30px rgba(0,0,0,.55);width:264px;height:218px;min-width:190px;min-height:150px;max-width:85vw;max-height:85vh}',
        '#minimap-float[hidden]{display:none!important}',
        '#minimap-float .minimap-stage{flex:1;width:100%;height:auto;min-height:100px}',

        '.mini-list{max-height:190px;overflow:auto;border:1px solid rgba(255,255,255,.08);border-radius:8px;background:#141418}',
        '.mini-row{display:flex;align-items:center;gap:8px;padding:6px 9px;border-bottom:1px solid rgba(255,255,255,.045);font-size:12px}',
        '.mini-row:last-child{border-bottom:0}',
        '.mini-row:hover{background:#1f1f26}',
        '.mini-row .mini-name{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:#e4e4e7}',
        '.mini-row .mini-id{color:#71717a;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:11.5px;flex-shrink:0}',
        '.empty{padding:18px;text-align:center;color:#71717a;font-size:12px}',
        '.stack{display:flex;flex-direction:column;gap:12px}'
    ].join('');
    root.appendChild(style);

    function el(tag, text, parent) {
        var e = document.createElement(tag);
        if (text !== undefined) e.textContent = text;
        if (parent) parent.appendChild(e);
        return e;
    }

    var toggle = el('button', 'Trợ giúp trò chơi', root);
    toggle.id = 'toggle';
    toggle.type = 'button';
    // Yuri's native floating palette is the only launcher inside RPG Maker.
    // Preserve hotkeys and panel controls, but avoid a second overlapping pill.
    toggle.style.display = 'none';
    toggle.title = 'Mở hoặc thu gọn Trainer (Ctrl+Shift+G / Alt+Shift+G / Shift+F8)';

    var panel = el('div', undefined, root);
    panel.id = 'panel';
    panel.hidden = true;

    // 顶栏（可拖动）
    var topbar = el('div', undefined, panel);
    topbar.className = 'topbar';
    var topLeft = el('div', undefined, topbar);
    topLeft.className = 'topbar-left';
    el('h3', 'Trợ giúp trò chơi', topLeft).className = 'topbar-title';
    el('span', '⌃⇧G / ⇧F8', topLeft).className = 'kbd';
    var connPill = el('span', undefined, topLeft);
    connPill.className = 'conn-pill';
    el('span', '', connPill).className = 'conn-dot';
    var connText = el('span', 'Chưa vào game', connPill);

    var topRight = el('div', undefined, topbar);
    topRight.className = 'topbar-right';
    var ghostBtn = el('button', 'Trong suốt', topRight);
    ghostBtn.type = 'button';
    ghostBtn.className = 'ghost sm';
    ghostBtn.title = 'Hiển thị trong suốt để quan sát màn hình game';
    ghostBtn.onclick = function () {
        var on = panel.classList.toggle('ghost');
        ghostBtn.classList.toggle('active', on);
    };
    var closeBtn = el('button', 'Thu gọn', topRight);
    closeBtn.type = 'button';
    closeBtn.className = 'ghost sm';

    // 主体：左侧分组导航 + 右侧内容
    var shell = el('div', undefined, panel);
    shell.className = 'shell';
    var nav = el('nav', undefined, shell);
    nav.className = 'sidebar';
    var main = el('div', undefined, shell);
    main.className = 'main';

    // 底部状态栏
    var footer = el('div', undefined, panel);
    footer.className = 'footer';
    var status = el('div', '', footer);
    status.className = 'status';
    status.setAttribute('role', 'status');
    el('span', 'Thay đổi sẽ được lưu vào save. Nên sao lưu trước.', footer).className = 'footer-tip';

    // 通用拖动：mouseup 挂在捕获阶段，避免被 host 的 stopPropagation 吞掉。
    function enableDrag(handle, box) {
        if (typeof window.addEventListener !== 'function') return;
        var dragging = false, startX = 0, startY = 0, origLeft = 0, origTop = 0;
        function stopDrag() { dragging = false; }
        handle.addEventListener('mousedown', function (e) {
            if (e.button !== undefined && e.button !== 0) return;
            if (e.target && e.target.tagName === 'BUTTON') return;
            if (typeof box.getBoundingClientRect !== 'function') return;
            var rect = box.getBoundingClientRect();
            dragging = true;
            startX = e.clientX;
            startY = e.clientY;
            origLeft = rect.left;
            origTop = rect.top;
            box.style.left = origLeft + 'px';
            box.style.top = origTop + 'px';
            box.style.right = 'auto';
            box.style.bottom = 'auto';
            e.preventDefault();
        });
        window.addEventListener('mousemove', function (e) {
            if (!dragging) return;
            if (typeof e.buttons === 'number' && (e.buttons & 1) === 0) { stopDrag(); return; }
            var maxL = Math.max(0, (window.innerWidth || 1024) - 120);
            var maxT = Math.max(0, (window.innerHeight || 768) - 60);
            var nextL = Math.max(0, Math.min(maxL, origLeft + (e.clientX - startX)));
            var nextT = Math.max(0, Math.min(maxT, origTop + (e.clientY - startY)));
            box.style.left = nextL + 'px';
            box.style.top = nextT + 'px';
        }, true);
        window.addEventListener('mouseup', stopDrag, true);
        window.addEventListener('blur', stopDrag);
    }
    function enableResize(container, posTarget, minW, minH) {
        if (typeof window.addEventListener !== 'function') return;
        [['e', true, false], ['s', false, true], ['se', true, true]].forEach(function (spec) {
            var grip = el('div', undefined, container);
            grip.className = 'resizer resizer-' + spec[0];
            var resizing = false, sx = 0, sy = 0, sw = 0, sh = 0;
            function stopResize() { resizing = false; }
            grip.addEventListener('mousedown', function (e) {
                if (e.button !== undefined && e.button !== 0) return;
                if (typeof container.getBoundingClientRect !== 'function') return;
                var rect = container.getBoundingClientRect();
                var pRect = typeof posTarget.getBoundingClientRect === 'function' ? posTarget.getBoundingClientRect() : rect;
                posTarget.style.left = pRect.left + 'px';
                posTarget.style.top = pRect.top + 'px';
                posTarget.style.right = 'auto';
                posTarget.style.bottom = 'auto';
                resizing = true;
                sx = e.clientX; sy = e.clientY;
                sw = rect.width; sh = rect.height;
                e.preventDefault();
                e.stopPropagation();
            });
            window.addEventListener('mousemove', function (e) {
                if (!resizing) return;
                if (typeof e.buttons === 'number' && (e.buttons & 1) === 0) { stopResize(); return; }
                var maxW = Math.max(minW, (window.innerWidth || 1024) - 24);
                var maxH = Math.max(minH, (window.innerHeight || 768) - 24);
                if (spec[1]) container.style.width = Math.max(minW, Math.min(maxW, sw + (e.clientX - sx))) + 'px';
                if (spec[2]) container.style.height = Math.max(minH, Math.min(maxH, sh + (e.clientY - sy))) + 'px';
            }, true);
            window.addEventListener('mouseup', stopResize, true);
            window.addEventListener('blur', stopResize);
        });
    }
    enableDrag(topbar, host);
    enableResize(panel, host, 520, 360);

    var sections = {}, tabButtons = {}, tabShows = {}, lockBadge = null;

    function say(text, tone) {
        status.textContent = text;
        status.className = 'status' + (tone ? ' ' + tone : '');
    }
    function run(fn) {
        try { return fn(); }
        catch (e) { say(e.message || String(e), 'err'); return undefined; }
    }
    function row(parent, tight) {
        var e = el('div', undefined, parent);
        e.className = tight ? 'row tight' : 'row';
        return e;
    }
    function card(parent, title, subtitle) {
        var c = el('div', undefined, parent);
        c.className = 'card';
        if (title) {
            var h = el('div', undefined, c);
            h.className = 'card-head';
            el('h4', title, h).className = 'card-title';
            if (subtitle) el('span', subtitle, h).className = 'card-sub';
        }
        return c;
    }
    function button(parent, title, fn, cls) {
        var b = el('button', title, parent);
        b.type = 'button';
        if (cls) b.className = cls;
        b.onclick = function () { run(fn); };
        return b;
    }
    // 面板内联二次Xác nhận：首击武装 3.5 秒，再点Thực hiện，不弹阻塞式系统弹窗。
    function riskButton(parent, title, confirmLabel, fn, cls) {
        var armed = false, timer = null;
        var b = el('button', title, parent);
        b.type = 'button';
        b.className = cls || 'danger sm';
        function disarm() {
            armed = false;
            if (timer) { clearTimeout(timer); timer = null; }
            b.textContent = title;
            b.classList.remove('armed');
        }
        b.onclick = function () {
            if (!armed) {
                armed = true;
                b.textContent = confirmLabel || ('Xác nhận' + title + '？');
                b.classList.add('armed');
                say('Nhấn lại để xác nhận thực hiện; tự hủy sau 3 giây.', 'warn');
                timer = setTimeout(disarm, 3500);
                return;
            }
            disarm();
            run(fn);
        };
        return b;
    }
    function input(parent, value, hint, type) {
        var e = el('input', undefined, parent);
        e.type = type || 'text';
        e.value = value;
        e.placeholder = hint || '';
        e.setAttribute('aria-label', hint || 'Giá trị');
        return e;
    }
    function onEnter(field, fn) {
        field.addEventListener('keydown', function (e) {
            if (e.key === 'Enter') { e.preventDefault(); run(fn); }
        });
    }
    function select(parent, choices) {
        var s = el('select', undefined, parent);
        choices.forEach(function (c) { var o = el('option', c[1], s); o.value = c[0]; });
        return s;
    }
    function checkbox(parent, title, fn) {
        var label = el('label', undefined, parent), c = input(label, '', title, 'checkbox');
        el('span', title, label);
        c.onchange = function () { run(function () { fn(c.checked); }); };
        return c;
    }
    function switchRow(parent, title, desc, fn) {
        var wrap = el('label', undefined, parent);
        wrap.className = 'switch-row';
        var meta = el('span', undefined, wrap);
        meta.className = 'switch-meta';
        el('span', title, meta).className = 'switch-title';
        if (desc) el('span', desc, meta).className = 'switch-desc';
        var c = input(wrap, '', title, 'checkbox');
        c.onchange = function () { run(function () { fn(c.checked); }); };
        return c;
    }
    function segmented(parent, choices, onSelect) {
        var wrap = el('div', undefined, parent);
        wrap.className = 'seg';
        var btns = {};
        choices.forEach(function (c) {
            var b = el('button', c[1], wrap);
            b.type = 'button';
            b.onclick = function () { run(function () { onSelect(c[0]); setVal(c[0]); }); };
            btns[String(c[0])] = b;
        });
        function setVal(val) {
            var target = String(val);
            Object.keys(btns).forEach(function (k) { btns[k].classList.toggle('active', k === target); });
        }
        return { el: wrap, set: setVal };
    }
    function parse(text) { try { return JSON.parse(text); } catch (_) { return text; } }

    function navGroup(label) {
        el('div', label, nav).className = 'nav-group';
    }
    function tab(id, title, onShow, withBadge) {
        var s = el('section', undefined, main);
        sections[id] = s;
        s.hidden = true;
        tabShows[id] = onShow || null;
        var item = el('div', undefined, nav);
        item.className = 'nav-item';
        var b = el('button', title, item);
        b.type = 'button';
        b.onclick = function () { selectTab(id); };
        tabButtons[id] = b;
        if (withBadge) {
            var badge = el('span', '0', item);
            badge.className = 'nav-badge';
            badge.hidden = true;
            lockBadge = badge;
        }
        return s;
    }

    var activeTab = 'common';
    function selectTab(id) {
        activeTab = id;
        Object.keys(sections).forEach(function (key) {
            sections[key].hidden = key !== id;
            tabButtons[key].classList.toggle('active', key === id);
        });
        if (tabShows[id]) run(tabShows[id]);
    }
    function updateHeaderStatus() {
        var ready = api.ready();
        connPill.classList.toggle('on', ready);
        connText.textContent = ready ? 'Đã kết nối' : 'Chưa vào game';
        if (lockBadge) {
            var count = api.locks().length;
            lockBadge.textContent = String(count);
            lockBadge.hidden = count === 0;
        }
    }
    function open() {
        panel.hidden = !panel.hidden;
        toggle.hidden = !panel.hidden;
        assist.panelOpen = !panel.hidden;
        if (typeof api.setHoldTurboActive === 'function') api.setHoldTurboActive(false);
        if (window.Input && typeof Input.clear === 'function') Input.clear();
        if (panel.hidden) return;
        updateHeaderStatus();
        say(api.ready() ? 'Đã kết nối với game hiện tại.' : 'Hãy vào game hoặc tải bản lưu trước.', api.ready() ? 'ok' : 'warn');
        selectTab(activeTab);
        syncControls();
    }
    assist.openYuriPanel = function () { if (panel.hidden) open(); };
    toggle.onclick = open;
    closeBtn.onclick = open;

    // 辅助面板输入不能落到游戏里触发移动或Thao tác nhanh键。
    ['keydown', 'keyup', 'keypress', 'mousedown', 'mouseup', 'click', 'wheel', 'touchstart', 'touchend'].forEach(function (name) {
        host.addEventListener(name, function (event) { event.stopPropagation(); });
    });
    host.addEventListener('focusin', function () { if (window.Input && typeof Input.clear === 'function') Input.clear(); });

    function handleHotkey(event) {
        var code = event.code || '', key = event.key || '', kc = event.keyCode || 0;
        var modShift = !!(event.shiftKey && (event.ctrlKey || event.altKey) && !event.metaKey);
        var isPanelKey = (event.shiftKey && (code === 'F8' || key === 'F8' || kc === 119))
            || (modShift && (code === 'KeyG' || key === 'G' || key === 'g' || kc === 71));
        if (isPanelKey) {
            event.preventDefault();
            if (typeof event.stopImmediatePropagation === 'function') event.stopImmediatePropagation();
            open();
            return;
        }
        var isMinimapKey = (event.shiftKey && (code === 'F7' || key === 'F7' || kc === 118))
            || (modShift && (code === 'KeyM' || key === 'M' || key === 'm' || kc === 77));
        if (isMinimapKey) {
            event.preventDefault();
            if (typeof event.stopImmediatePropagation === 'function') event.stopImmediatePropagation();
            toggleFloatMinimap();
        }
    }
    if (typeof window.addEventListener === 'function') window.addEventListener('keydown', handleHotkey, true);
    else document.addEventListener('keydown', handleHotkey, true);

    function lockMap() {
        var map = Object.create(null);
        api.locks().forEach(function (entry) { map[entry.key] = entry.value; });
        return map;
    }

    // 侧边栏结构 & 分栏
    navGroup('Thao tác nhanh');
    var common = tab('common', 'Thường dùng', function () { syncControls(); });
    var actors = tab('actors', 'Nhân vật', function () { refreshActors(); });
    var data = tab('data', 'Vật phẩm', function () { refreshItems(); });

    navGroup('Dữ liệu');
    var varsSection = scalarSection('vars', 'Biến', 'variables');
    var switchesSection = scalarSection('switches', 'Công tắc', 'switches');
    var search = tab('scan', 'Tìm giá trị');

    navGroup('Khám phá và nâng cao');
    var maps = tab('maps', 'Bản đồ và sự kiện', function () { refreshMapsTab(); });
    var tree = tab('tree', 'Duyệt đối tượng', null);
    var lockSection = tab('locks', 'Khóa và trạng thái', function () { refreshLocks(); }, true);

    // 1. Thường dùng
    var commonGrid = el('div', undefined, common);
    commonGrid.className = 'grid-2';

    // 卡片：Vàng và đội hình
    var goldCard = card(commonGrid, 'Vàng và đội hình');
    var goldTop = row(goldCard);
    var goldDisplay = el('span', '—', goldTop);
    goldDisplay.className = 'big-num';
    el('span', '', goldTop).className = 'spacer';
    var goldLockBtn = button(goldTop, 'Khóa vàng', function () {
        if ('gold' in lockMap()) {
            api.unlock('gold');
            say('Đã mở khóa vàng.', 'ok');
        } else {
            var val = Number(goldInput.value);
            api.lock('gold', val);
            say('Đã khóa vàng ' + val + '。', 'ok');
        }
        syncControls();
    }, 'sm');

    var goldQuick = row(goldCard, true);
    var goldInput = input(goldQuick, '0', 'Vàng mục tiêu', 'number');
    goldInput.style.width = '112px';
    function applyGold() {
        api.set('gold', Number(goldInput.value));
        syncControls();
        say('Đã đặt vàng thành ' + api.get('gold') + '。', 'ok');
    }
    onEnter(goldInput, applyGold);
    button(goldQuick, 'Ghi giá trị', applyGold, 'primary sm');
    button(goldQuick, '+10.000', function () {
        var next = api.get('gold') + 10000;
        api.set('gold', next);
        syncControls();
        say('Vàng +10.000, hiện có ' + api.get('gold') + '。', 'ok');
    }, 'sm');
    button(goldQuick, '+100.000', function () {
        var next = api.get('gold') + 100000;
        api.set('gold', next);
        syncControls();
        say('Vàng +100.000, hiện có ' + api.get('gold') + '。', 'ok');
    }, 'sm');

    var teamRow = row(goldCard, true);
    button(teamRow, 'Hồi đầy HP/MP cả đội', function () { api.recover(); say('Đã hồi phục HP, MP và trạng thái bất thường của cả đội.', 'ok'); }, 'accent sm');
    riskButton(teamRow, 'Thắng trận', 'Xác nhận thắng trận?', function () { api.battle('win'); say('Đã kích hoạt thắng trận.', 'ok'); }, 'danger sm');
    riskButton(teamRow, 'Rút lui khỏi trận', 'Xác nhận rút lui?', function () { api.battle('escape'); say('Đã thoát trận chiến hiện tại.', 'ok'); }, 'danger sm');

    // 卡片：探索与Tốc độ
    var moveCard = card(commonGrid, 'Khám phá và tốc độ');
    var clip = switchRow(moveCard, 'Đi xuyên tường', 'Bỏ qua va chạm và chướng ngại vật', function (on) {
        api.toggle('clip', on);
        say(on ? 'Đã bật đi xuyên tường.' : 'Đã tắt đi xuyên tường.', 'ok');
    });
    var encounters = switchRow(moveCard, 'Tắt gặp địch ngẫu nhiên', 'Không gặp địch ẩn khi di chuyển trên bản đồ', function (on) {
        api.toggle('encounter', on);
        say(on ? 'Đã tắt gặp địch ngẫu nhiên.' : 'Đã bật lại gặp địch ngẫu nhiên.', 'ok');
    });

    var speedRow = row(moveCard);
    el('span', 'Tốc độ game', speedRow).className = 'note';
    el('span', '', speedRow).className = 'spacer';
    var speedSeg = segmented(speedRow, [['1', '1×'], ['2', '2×'], ['3', '3×'], ['4', '4×'], ['5', '5×']], function (v) {
        api.speed(v);
        say('Đã đổi tốc độ game thành ' + v + '×。', 'ok');
    });

    var moveRow = row(moveCard);
    el('span', 'Tốc độ di chuyển', moveRow).className = 'note';
    el('span', '', moveRow).className = 'spacer';
    var moveSeg = segmented(moveRow, [['1', '1'], ['2', '2'], ['3', '3'], ['4', '4'], ['5', '5'], ['6', '6']], function (v) {
        api.moveSpeed(v);
        say('Đã đặt tốc độ di chuyển thành ' + v + '。', 'ok');
    });

    // 卡片：按住加速与动画
    var turboCard = card(commonGrid, 'Tua nhanh và hoạt ảnh');
    var holdTurbo = switchRow(turboCard, 'Giữ Tab để tăng tốc tạm thời', 'Giữ Tab để tua nhanh hội thoại và di chuyển, thả để về bình thường', function (on) {
        api.holdTurbo(on, Number(holdRateVal));
        say(on ? 'Đã bật tăng tốc khi giữ Tab.' : 'Đã tắt tăng tốc khi giữ Tab.', 'ok');
    });
    var holdRateVal = '3';
    var holdRow = row(turboCard);
    el('span', 'Hệ số tốc độ tạm thời', holdRow).className = 'note';
    el('span', '', holdRow).className = 'spacer';
    var holdSeg = segmented(holdRow, [['2', '×2'], ['3', '×3'], ['4', '×4'], ['5', '×5']], function (v) {
        holdRateVal = v;
        api.holdTurbo(holdTurbo.checked, Number(v));
        say('Đã đặt hệ số tốc độ Tab thành ×' + v + '。', 'ok');
    });
    holdSeg.set('3');

    var animRow = row(turboCard);
    el('span', 'Hoạt ảnh chiến đấu', animRow).className = 'note';
    el('span', '', animRow).className = 'spacer';
    var animSeg = segmented(animRow, [['off', 'Bình thường'], ['fast', 'Bỏ qua khi tăng tốc'], ['always', 'Luôn bỏ qua']], function (v) {
        api.skipAnimation(v);
        say('Đã cập nhật chế độ bỏ qua hoạt ảnh.', 'ok');
    });

    // 卡片：实用工具与回想
    var toolCard = card(commonGrid, 'Hồi tưởng và bản đồ nhỏ');
    var toolBtns = row(toolCard, true);
    button(toolBtns, 'Bản đồ nhỏ nổi (Ctrl+Shift+M / Shift+F7)', function () { toggleFloatMinimap(); }, 'sm');
    var lastRecollMatches = [];
    button(toolBtns, 'Quét công tắc hồi tưởng', function () {
        lastRecollMatches = api.recollectionCandidates();
        if (!lastRecollMatches.length) {
            recollNote.textContent = 'Không tìm thấy công tắc có từ khóa hồi tưởng, CG, Scene hoặc Gallery.';
            return;
        }
        var preview = lastRecollMatches.slice(0, 10).map(function (e) { return '#' + e.id + ' ' + e.name + (e.value ? ' (đã bật)' : ''); }).join(' · ');
        recollNote.textContent = 'Tìm thấy ' + lastRecollMatches.length + ' công tắc liên quan hồi tưởng: ' + preview + (lastRecollMatches.length > 10 ? ' …' : '');
        say('Đã quét được ' + lastRecollMatches.length + ' công tắc hồi tưởng.', 'ok');
    }, 'sm');
    riskButton(toolBtns, 'Mở khóa hồi tưởng tìm thấy', 'Xác nhận bật tất cả?', function () {
        var targets = lastRecollMatches.length ? lastRecollMatches : api.recollectionCandidates();
        if (!targets.length) { say('Không tìm thấy công tắc hồi tưởng.', 'warn'); return; }
        var res = api.unlockRecollection(targets.map(function (e) { return e.id; }));
        say('Đã bật ' + res.changed + ' công tắc hồi tưởng (tổng số phù hợp: ' + res.total + '), có thể hoàn tác bất cứ lúc nào.', 'ok');
        syncControls();
    }, 'danger sm');
    var undoRecollBtn = button(toolBtns, 'Hoàn tác mở khóa hồi tưởng', function () {
        var restored = api.undoRecollection();
        say('Đã khôi phục ' + restored + ' trạng thái công tắc.', 'ok');
        syncControls();
    }, 'sm');
    var recollNote = el('div', 'Quét công tắc có tên liên quan hồi tưởng, CG, Scene hoặc Gallery và bật cùng lúc.', toolCard);
    recollNote.className = 'note';

    var resetRow = row(toolCard);
    el('span', '', resetRow).className = 'spacer';
    riskButton(resetRow, 'Mở mọi khóa và đặt lại trợ giúp tạm thời', 'Xác nhận đặt lại tất cả?', function () {
        api.reset();
        syncControls();
        say('Đã mở mọi khóa và khôi phục tốc độ, trạng thái mặc định.', 'ok');
    }, 'danger sm');

    var lastResetRevision = 0;
    function syncControls() {
        updateHeaderStatus();
        var current = api.state();
        lastResetRevision = current.resetRevision;
        clip.checked = current.clip;
        encounters.checked = current.encounter;
        speedSeg.set(current.speed);
        holdTurbo.checked = !!current.holdTurbo;
        holdRateVal = String(current.holdTurboSpeed || 3);
        holdSeg.set(holdRateVal);
        animSeg.set(current.skipAnimation || 'off');
        undoRecollBtn.hidden = !current.canUndoRecollection;
        if (current.moveSpeed !== null) moveSeg.set(current.moveSpeed);
        if (api.ready()) {
            var g = api.get('gold');
            goldDisplay.textContent = String(g) + ' G';
            if (root.activeElement !== goldInput && document.activeElement !== goldInput) goldInput.value = String(g);
            var goldLocked = 'gold' in lockMap();
            goldLockBtn.textContent = goldLocked ? 'Vàng đã khóa' : 'Khóa vàng';
            goldLockBtn.className = goldLocked ? 'accent sm' : 'sm';
        } else {
            goldDisplay.textContent = '—';
        }
    }
    setInterval(function () {
        if (!panel.hidden && api.state().resetRevision !== lastResetRevision) syncControls();
    }, 500);

    // 左列密集条目、右列详情；Chọn不离Bật列表就能改值。
    function masterDetail(parent) {
        var box = el('div', undefined, parent); box.className = 'mm';
        var list = el('div', undefined, box); list.className = 'mm-list';
        var side = el('div', undefined, box); side.className = 'mm-side';
        return { box: box, list: list, side: side };
    }

    // 2. Vật phẩm
    var subnav = el('nav', undefined, data);
    subnav.className = 'subnav';
    var itemBar = row(data, true);
    var itemQuery = input(itemBar, '', 'Tìm ID hoặc tên…');
    itemQuery.style.flex = '1';
    itemQuery.style.minWidth = '140px';
    var itemFilter = 'all';
    var itemPills = el('div', undefined, itemBar);
    itemPills.className = 'pills';
    var itemPillBtns = {};
    [['all', 'Tất cả'], ['owned', 'Đang sở hữu'], ['locked', 'Đã khóa']].forEach(function (pair) {
        var b = el('button', pair[1], itemPills);
        b.type = 'button';
        if (pair[0] === 'all') b.classList.add('active');
        b.onclick = function () {
            itemFilter = pair[0];
            Object.keys(itemPillBtns).forEach(function (k) { itemPillBtns[k].classList.toggle('active', k === itemFilter); });
            run(refreshItems);
        };
        itemPillBtns[pair[0]] = b;
    });
    var bulkCount = input(itemBar, '99', 'Số lượng hàng loạt', 'number');
    bulkCount.style.width = '64px';
    button(itemBar, 'Đặt số lượng cho cả nhóm', function () {
        var n = api.setAll(currentTab.kind, currentTab.sub, Number(bulkCount.value));
        refreshItems();
        say('Đã đặt ' + n + ' mục trong nhóm thành ' + bulkCount.value + '。', 'ok');
    }, 'sm');
    riskButton(itemBar, 'Về 0', 'Xác nhận đặt về 0?', function () {
        var n = api.setAll(currentTab.kind, currentTab.sub, 0);
        refreshItems();
        say('Đã đặt về 0 ' + n + ' mục.', 'ok');
    }, 'danger sm');

    var itemCount = el('div', '', data);
    itemCount.className = 'note';
    itemCount.style.marginTop = '6px';
    var itemView = masterDetail(data);
    var currentTab = { kind: 'items', sub: 1, title: 'Vật phẩm' }, selectedItem = null, itemTimer = null;

    var iName = el('strong', 'Chưa chọn vật phẩm', itemView.side);
    var iMeta = el('div', 'Chạm mục bên trái để xem chi tiết và sửa số lượng', itemView.side);
    iMeta.className = 'note';
    var iDesc = el('div', 'Chọn mục bên trái để xem chi tiết.', itemView.side);
    iDesc.className = 'desc';
    var iNudgeRow = row(itemView.side, true);
    [-100, -10, -1, 1, 10, 100].forEach(function (d) {
        button(iNudgeRow, (d > 0 ? '+' : '') + d, function () {
            if (!selectedItem) return false;
            var next = api.nudge(currentTab.kind, selectedItem.id, d);
            selectedItem.value = next;
            iQty.value = String(next);
            paintRow(selectedItem.id, next);
            say(selectedItem.name + '  số lượng: ' + next, 'ok');
        }, 'sm');
    });
    var iSetRow = row(itemView.side, true);
    var iQty = input(iSetRow, '0', 'Số lượng', 'number');
    iQty.style.width = '84px';
    function applyItemQty() {
        if (!selectedItem) return false;
        var next = api.nudge(currentTab.kind, selectedItem.id, Number(iQty.value) - selectedItem.value);
        selectedItem.value = next;
        iQty.value = String(next);
        paintRow(selectedItem.id, next);
        say(selectedItem.name + ' đã được đặt thành ' + next + '。', 'ok');
    }
    onEnter(iQty, applyItemQty);
    button(iSetRow, 'Đặt số lượng', applyItemQty, 'primary sm');
    var iLock = checkbox(iSetRow, 'Khóa', function (on) {
        if (!selectedItem) return;
        if (on) { api.lock(selectedItem.key, Number(iQty.value)); say('Đã khóa ' + selectedItem.name + '。', 'ok'); }
        else { api.unlock(selectedItem.key); say('Đã mở khóa ' + selectedItem.name + '.', 'ok'); }
        updateHeaderStatus();
        refreshItems();
    });

    function paintRow(id, value) {
        var cell = itemView.list.querySelector('tr[data-id="' + id + '"] td.v');
        if (cell) {
            cell.textContent = '×' + value;
            cell.classList.toggle('nonzero', value > 0);
        }
    }
    function renderSubnav() {
        subnav.textContent = '';
        api.itemTabs().forEach(function (entry) {
            var b = el('button', entry.title, subnav);
            b.type = 'button';
            if (entry.kind === currentTab.kind && entry.sub === currentTab.sub) b.classList.add('active');
            b.onclick = function () { currentTab = entry; selectedItem = null; run(refreshItems); };
        });
    }
    function refreshItems() {
        if (!api.ready()) { itemView.list.textContent = ''; itemCount.textContent = 'Hãy vào game hoặc tải bản lưu trước.'; return; }
        renderSubnav();
        var locked = lockMap();
        var rows = api.catalog(currentTab.kind, currentTab.sub);
        var needle = itemQuery.value.trim().toLowerCase();
        if (itemFilter === 'owned') rows = rows.filter(function (e) { return e.value > 0; });
        else if (itemFilter === 'locked') rows = rows.filter(function (e) { return locked[e.key] !== undefined; });
        if (needle) {
            rows = rows.filter(function (entry) {
                return (entry.id + ' ' + entry.name + ' ' + entry.desc).toLowerCase().indexOf(needle) >= 0;
            });
        }
        var fragment = document.createDocumentFragment();
        var table = el('table', undefined, fragment);
        rows.forEach(function (entry) {
            var isLocked = locked[entry.key] !== undefined;
            var tr = el('tr', undefined, table);
            tr.setAttribute('data-id', entry.id);
            if (isLocked) tr.classList.add('locked');
            if (selectedItem && selectedItem.id === entry.id) tr.classList.add('sel');
            var cell = el('td', undefined, tr); cell.className = 'c';
            var box = input(cell, '', 'Khóa ' + entry.name, 'checkbox');
            box.checked = isLocked;
            box.onclick = function (event) { event.stopPropagation(); };
            box.onchange = function () {
                try {
                    if (box.checked) { api.lock(entry.key, entry.value); tr.classList.add('locked'); say('Đã khóa ' + entry.name + '。', 'ok'); }
                    else { api.unlock(entry.key); tr.classList.remove('locked'); say('Đã mở khóa ' + entry.name + '.', 'ok'); }
                    updateHeaderStatus();
                } catch (e) { box.checked = !box.checked; say(e.message, 'err'); }
            };
            var idTd = el('td', '#' + entry.id, tr); idTd.className = 'id';
            var name = el('td', entry.name, tr); name.className = 'n'; name.title = entry.name;
            var value = el('td', '×' + entry.value, tr);
            value.className = entry.value > 0 ? 'v nonzero' : 'v';
            tr.onclick = function () { selectItem(entry, tr); };
        });
        itemView.list.textContent = '';
        itemView.list.appendChild(fragment);
        itemCount.textContent = 'Tổng ' + rows.length + ' mục' + (needle || itemFilter !== 'all' ? ' (đã lọc)' : '') + ' · Chọn ô đầu dòng để khóa; số lượng chịu giới hạn của engine';
    }
    function selectItem(entry, tr) {
        selectedItem = entry;
        Array.prototype.forEach.call(itemView.list.querySelectorAll('tr'), function (node) { node.classList.remove('sel'); });
        tr.classList.add('sel');
        iName.textContent = entry.name;
        iMeta.textContent = 'ID #' + entry.id + ' · Tối đa ' + entry.max;
        iDesc.textContent = entry.desc || '(Không có mô tả)';
        iQty.value = String(entry.value);
        iLock.checked = entry.key in lockMap();
    }
    itemQuery.oninput = function () {
        if (itemTimer) clearTimeout(itemTimer);
        itemTimer = setTimeout(function () { run(refreshItems); }, 120);
    };

    // 3 & 4. Biến / Công tắc
    function scalarSection(id, title, kind) {
        var section = tab(id, title, function () { render(); });
        var bar = row(section, true);
        var query = input(bar, '', 'Tìm ID hoặc tên…');
        query.style.flex = '1';
        query.style.minWidth = '150px';
        var filterMode = 'all';
        var pills = el('div', undefined, bar);
        pills.className = 'pills';
        var pillBtns = {};
        var filterChoices = kind === 'switches'
            ? [['all', 'Tất cả'], ['active', 'Đã bật'], ['locked', 'Đã khóa']]
            : [['all', 'Tất cả'], ['active', 'Khác 0 / không rỗng'], ['locked', 'Đã khóa']];
        filterChoices.forEach(function (pair) {
            var b = el('button', pair[1], pills);
            b.type = 'button';
            if (pair[0] === 'all') b.classList.add('active');
            b.onclick = function () {
                filterMode = pair[0];
                Object.keys(pillBtns).forEach(function (k) { pillBtns[k].classList.toggle('active', k === filterMode); });
                run(render);
            };
            pillBtns[pair[0]] = b;
        });

        var hint = el('div', '', section);
        hint.className = 'note';
        hint.style.marginTop = '6px';
        var view = masterDetail(section);
        var name = el('strong', 'Chưa chọn mục', view.side);
        var meta = el('div', 'Chạm mục bên trái để xem hoặc sửa', view.side); meta.className = 'note';
        var desc = el('div', 'Chọn mục bên trái để xem giá trị hiện tại.', view.side); desc.className = 'desc';

        var choice = null, timer = null;
        var editRow = row(view.side, true);
        var value = kind === 'switches'
            ? checkbox(editRow, 'Trạng thái bật', function (on) {
                if (!choice) return;
                api.set(choice.key, on);
                choice.value = on;
                render();
                say('Công tắc #' + choice.id + ' đã ' + (on ? 'Bật' : 'Đóng') + '。', 'ok');
            })
            : input(editRow, '0', 'Giá trị biến');
        if (kind !== 'switches') value.style.flex = '1';

        function currentValue() { return kind === 'switches' ? value.checked : parse(value.value); }
        function commitScalar() {
            if (!choice) return false;
            var next = currentValue();
            api.set(choice.key, next);
            choice.value = next;
            render();
            say('Đã ghi #' + choice.id + ' = ' + JSON.stringify(next) + '。', 'ok');
        }
        if (kind !== 'switches') {
            onEnter(value, commitScalar);
            var nudgeRow = row(view.side, true);
            [-10, -1, 1, 10, 100].forEach(function (d) {
                button(nudgeRow, (d > 0 ? '+' : '') + d, function () {
                    if (!choice || typeof choice.value !== 'number') return;
                    var next = choice.value + d;
                    api.set(choice.key, next);
                    choice.value = next;
                    value.value = String(next);
                    desc.textContent = 'Giá trị hiện tại: ' + JSON.stringify(next);
                    render();
                    say('#' + choice.id + ' đã đổi thành ' + next + '。', 'ok');
                }, 'sm');
            });
        }
        var actionRow = row(view.side, true);
        button(actionRow, 'Ghi giá trị', commitScalar, 'primary sm');
        var lock = checkbox(actionRow, 'Khóa', function (on) {
            if (!choice) return;
            if (on) { api.lock(choice.key, currentValue()); say('Đã khóa #' + choice.id + '。', 'ok'); }
            else { api.unlock(choice.key); say('Đã mở khóa.', 'ok'); }
            updateHeaderStatus();
            render();
        });

        function render() {
            if (!api.ready()) { view.list.textContent = ''; hint.textContent = 'Hãy vào game hoặc tải bản lưu trước.'; return; }
            var locked = lockMap();
            var rows = api.list(kind);
            var needle = query.value.trim().toLowerCase();
            if (filterMode === 'locked') rows = rows.filter(function (e) { return locked[e.key] !== undefined; });
            else if (filterMode === 'active') {
                rows = rows.filter(function (e) { return kind === 'switches' ? !!e.value : (e.value !== 0 && e.value !== '' && e.value !== null && e.value !== undefined); });
            }
            if (needle) rows = rows.filter(function (entry) { return (entry.id + ' ' + entry.name).toLowerCase().indexOf(needle) >= 0; });
            var fragment = document.createDocumentFragment(), table = el('table', undefined, fragment);
            rows.forEach(function (entry) {
                var isLocked = locked[entry.key] !== undefined;
                var tr = el('tr', undefined, table), complex = entry.value !== null && typeof entry.value === 'object';
                if (isLocked) tr.classList.add('locked');
                if (choice && choice.id === entry.id) tr.classList.add('sel');
                var cell = el('td', undefined, tr); cell.className = 'c';
                var box = input(cell, '', 'Khóa #' + entry.id, 'checkbox');
                box.checked = isLocked;
                box.onclick = function (event) { event.stopPropagation(); };
                box.onchange = function () {
                    run(function () {
                        if (box.checked) { api.lock(entry.key, entry.value); tr.classList.add('locked'); say('Đã khóa #' + entry.id + '。', 'ok'); }
                        else { api.unlock(entry.key); tr.classList.remove('locked'); say('Đã mở khóa.', 'ok'); }
                        updateHeaderStatus();
                    });
                };
                el('td', '#' + entry.id, tr).className = 'id';
                var label = el('td', entry.name, tr); label.className = 'n'; label.title = entry.name;
                var valTd = el('td', complex ? '(Phức hợp)' : (kind === 'switches' ? (entry.value ? 'Bật' : 'Tắt') : String(entry.value)), tr);
                valTd.className = 'v' + (kind === 'switches' && entry.value ? ' on' : (entry.value ? ' nonzero' : ''));
                if (kind === 'switches') {
                    valTd.title = 'Chạm để chuyển công tắc nhanh';
                    valTd.onclick = function (event) {
                        event.stopPropagation();
                        run(function () {
                            var next = !entry.value;
                            api.set(entry.key, next);
                            render();
                            say('Công tắc #' + entry.id + ' ' + entry.name + ' → ' + (next ? 'Bật' : 'Tắt'), 'ok');
                        });
                    };
                }
                tr.onclick = function () {
                    choice = entry;
                    Array.prototype.forEach.call(view.list.querySelectorAll('tr'), function (node) { node.classList.remove('sel'); });
                    tr.classList.add('sel');
                    name.textContent = entry.name;
                    meta.textContent = 'ID #' + entry.id + (entry.key in lockMap() ? ' · Đã khóa' : '');
                    desc.textContent = complex ? 'Đây là đối tượng phức hợp, chỉ đọc; dùng mục Duyệt đối tượng để sửa thuộc tính.' : 'Giá trị hiện tại: ' + JSON.stringify(entry.value);
                    if (kind === 'switches') value.checked = !!entry.value;
                    else value.value = complex ? '' : (typeof entry.value === 'string' ? entry.value : String(entry.value));
                    lock.checked = entry.key in lockMap();
                };
            });
            view.list.textContent = '';
            view.list.appendChild(fragment);
            hint.textContent = 'Tổng ' + rows.length + ' mục' + (needle || filterMode !== 'all' ? ' (đã lọc)' : '') + (kind === 'switches' ? ' · Chạm Bật/Tắt để đổi ngay' : ' · Biến có thể ảnh hưởng nhánh cốt truyện');
        }
        query.oninput = function () { if (timer) clearTimeout(timer); timer = setTimeout(function () { run(render); }, 120); };
        return section;
    }

    // 5. Nhân vật
    var actorStack = el('div', undefined, actors);
    actorStack.className = 'stack';
    var actorTop = row(actorStack);
    el('span', 'Chọn nhân vật', actorTop).className = 'note';
    var actorPick = select(actorTop, []);
    actorPick.style.minWidth = '180px';
    el('span', '', actorTop).className = 'spacer';
    button(actorTop, 'Hồi phục cả đội', function () { api.recover(); renderActor(); say('Đã hồi đầy HP và MP cả đội.', 'ok'); }, 'accent sm');
    button(actorTop, 'Làm mới', function () { renderActor(); }, 'sm');

    var actorHint = el('div', '', actorStack); actorHint.className = 'note';
    var actorTable = el('table', undefined, actorStack); actorTable.className = 'data';
    var equipCard = card(actorStack, 'Ô trang bị', 'Thay trực tiếp ô trang bị, không trừ túi đồ');
    var equipTable = el('table', undefined, equipCard); equipTable.className = 'data';
    var equipHint = el('div', '', equipCard); equipHint.className = 'note';

    function refreshActors() {
        actorPick.textContent = '';
        if (!api.ready()) { actorHint.textContent = 'Hãy vào game hoặc tải bản lưu trước.'; actorTable.textContent = ''; equipTable.textContent = ''; return; }
        api.list('actors').forEach(function (entry) {
            var o = el('option', '#' + entry.id + ' ' + entry.name, actorPick);
            o.value = String(entry.id);
        });
        renderActor();
    }
    var FIELDS = [['hp', 'HP hiện tại'], ['mp', 'MP hiện tại'], ['tp', 'TP hiện tại'], ['level', 'Cấp độ'],
        ['param0', 'HP tối đa'], ['param1', 'MP tối đa'], ['param2', 'Tấn công'], ['param3', 'Phòng thủ'],
        ['param4', 'Tấn công phép'], ['param5', 'Phòng thủ phép'], ['param6', 'Nhanh nhẹn'], ['param7', 'May mắn']];

    function renderActor() {
        var id = actorPick.value;
        actorTable.textContent = '';
        equipTable.textContent = '';
        if (!id || !api.ready()) { actorHint.textContent = 'Hãy vào game hoặc tải bản lưu trước.'; return; }
        actorHint.textContent = 'Nhập giá trị rồi nhấn Enter hoặc Ghi giá trị; thuộc tính đã khóa được tô sáng.';
        var locked = lockMap();
        var thead = el('tr', undefined, actorTable);
        ['Thuộc tính', 'Giá trị hiện tại', 'Giá trị mục tiêu', 'Thao tác'].forEach(function (t) { el('th', t, thead); });
        FIELDS.forEach(function (pair) {
            var key = 'actor:' + id + ':' + pair[0];
            var cur = api.get(key);
            var isLocked = locked[key] !== undefined;
            var tr = el('tr', undefined, actorTable);
            if (isLocked) tr.classList.add('locked-row');
            el('td', pair[1], tr);
            var curTd = el('td', undefined, tr);
            el('span', String(cur), curTd).className = 'val-pill';
            var inputTd = el('td', undefined, tr);
            var field = input(inputTd, String(cur), 'Giá trị mục tiêu', 'number');
            var actTd = el('td', undefined, tr);
            var actRow = row(actTd, true);
            function writeAttr() {
                api.set(key, Number(field.value));
                renderActor();
                say('Đã ghi ' + pair[1] + ' = ' + field.value + '。', 'ok');
            }
            onEnter(field, writeAttr);
            button(actRow, 'Ghi giá trị', writeAttr, 'primary sm');
            button(actRow, isLocked ? 'Đã khóa' : 'Khóa', function () {
                if (isLocked) { api.unlock(key); say('Đã mở khóa ' + pair[1] + ' Khóa。', 'ok'); }
                else { api.lock(key, Number(field.value)); say('Đã khóa ' + pair[1] + ' = ' + field.value + '。', 'ok'); }
                updateHeaderStatus();
                renderActor();
            }, isLocked ? 'accent sm' : 'sm');
        });

        var slots = api.equips(id);
        if (!slots.length) { equipHint.textContent = 'Engine hiện tại không có ô trang bị chỉnh sửa được.'; return; }
        var ehead = el('tr', undefined, equipTable);
        ['Ô trang bị', 'Trang bị hiện tại', 'Đổi thành', 'Thao tác'].forEach(function (t) { el('th', t, ehead); });
        var allWeapons = [], allArmors = [];
        try { allWeapons = api.list('weapons'); } catch (_) {}
        try { allArmors = api.list('armors'); } catch (_) {}
        slots.forEach(function (slot) {
            var tr = el('tr', undefined, equipTable);
            el('td', slot.slot, tr);
            el('td', slot.id ? ('#' + slot.id + ' ' + slot.name) : '(Trống)', tr);
            var pickTd = el('td', undefined, tr);
            var choices = [['0', '(Tháo #0)']];
            var pool = slot.kind === 'weapons' ? allWeapons : allArmors;
            pool.forEach(function (entry) { choices.push([String(entry.id), '#' + entry.id + ' ' + entry.name]); });
            var equipSel = select(pickTd, choices);
            equipSel.value = String(slot.id);
            var actTd = el('td', undefined, tr);
            button(actTd, 'Thay đổi', function () {
                api.equip(id, slot.index, slot.kind, Number(equipSel.value));
                renderActor();
                say('Đã cập nhật “' + slot.slot + '” trang bị.', 'ok');
            }, 'sm');
        });
        equipHint.textContent = 'Chọn Tháo #0 để bỏ trống ô; engine sẽ từ chối trang bị không phù hợp nghề.';
    }
    actorPick.onchange = function () { run(renderActor); };

    // 6. Tìm giá trị
    var scanStack = el('div', undefined, search);
    scanStack.className = 'stack';
    var scanCard = card(scanStack, 'Quét giá trị kiểu CE', 'Phạm vi: Biến, vàng, HP/MP/TP/cấp độ nhân vật');
    var sr1 = row(scanCard, true);
    var target = input(sr1, '0', 'Giá trị cần tìm', 'number');
    target.style.width = '128px';
    onEnter(target, function () { doScan('exact'); });
    button(sr1, 'Tìm lại theo giá trị', function () { doScan('exact'); }, 'primary sm');
    button(sr1, 'Giá trị ban đầu chưa biết', function () { doScan('unknown'); }, 'sm');
    var sr2 = row(scanCard, true);
    el('span', 'Lọc tiếp: ', sr2).className = 'note';
    [['equal', 'Bằng giá trị nhập'], ['increased', 'Đã tăng'], ['decreased', 'Đã giảm'], ['changed', 'Đã đổi'], ['unchanged', 'Không đổi']]
        .forEach(function (c) { button(sr2, c[1], function () { doScan(c[0]); }, 'sm'); });

    var scanHint = el('div', 'Tạo ảnh chụp bằng Tìm lại theo giá trị hoặc Giá trị ban đầu chưa biết, rồi lọc dần khi giá trị thay đổi.', scanStack);
    scanHint.className = 'note';
    var scanTable = el('table', undefined, scanStack);
    scanTable.className = 'data';

    function doScan(mode) {
        var rows = api.scan(mode, target.value);
        scanTable.textContent = '';
        scanHint.textContent = 'Còn ' + rows.length + ' mục' + (rows.length > 100 ? '; hiển thị 100 mục đầu' : '') + '。';
        if (!rows.length) return;
        var head = el('tr', undefined, scanTable);
        ['Tên / Khóa', 'Giá trị hiện tại', 'Giá trị mới và thao tác'].forEach(function (t) { el('th', t, head); });
        rows.slice(0, 100).forEach(function (entry) {
            var tr = el('tr', undefined, scanTable);
            el('td', entry.name + '（' + entry.key + '）', tr);
            var curTd = el('td', undefined, tr);
            el('span', String(entry.value), curTd).className = 'val-pill';
            var td = el('td', undefined, tr);
            var act = row(td, true);
            var valInput = input(act, String(entry.value), 'Giá trị mục tiêu', 'number');
            function applyScanVal() {
                api.set(entry.key, Number(valInput.value));
                say('Đã sửa ' + entry.name + ' = ' + valInput.value + '。', 'ok');
            }
            onEnter(valInput, applyScanVal);
            button(act, 'Sửa', applyScanVal, 'primary sm');
            button(act, 'Khóa', function () {
                api.lock(entry.key, Number(valInput.value));
                updateHeaderStatus();
                say('Đã khóa ' + entry.name + ' = ' + valInput.value + '。', 'ok');
            }, 'sm');
        });
    }

    // 7. Bản đồ và sự kiện
    var mapStack = el('div', undefined, maps);
    mapStack.className = 'stack';

    var minimapCard = card(mapStack, 'Bản đồ nhỏ hiện tại');
    var mmBar = row(minimapCard, true);
    button(mmBar, 'Làm mới bản đồ nhỏ', function () { renderMinimapInto(embeddedStage, embeddedMeta, true); }, 'sm');
    button(mmBar, 'Bản đồ nhỏ nổi (Ctrl+Shift+M / Shift+F7)', function () { toggleFloatMinimap(); }, 'sm');
    var mmOnlyActive = checkbox(mmBar, 'Chỉ hiện sự kiện đang hoạt động', function () {
        renderMinimapInto(embeddedStage, embeddedMeta, true);
        if (!floatMap.hidden) renderMinimapInto(floatStage, floatMeta, false);
        renderEventList();
    });
    mmOnlyActive.checked = true;

    var mmWrap = el('div', undefined, minimapCard); mmWrap.className = 'mm-map-wrap';
    var embeddedStage = el('div', undefined, mmWrap); embeddedStage.className = 'minimap-stage';
    var mmSide = el('div', undefined, mmWrap);
    mmSide.style.flex = '1'; mmSide.style.minWidth = '210px';
    mmSide.style.display = 'flex'; mmSide.style.flexDirection = 'column'; mmSide.style.gap = '9px';
    var embeddedMeta = el('div', 'Chạm điểm sự kiện trên bản đồ để xem vị trí và loại.', mmSide); embeddedMeta.className = 'note';
    var selectedMapEvent = null;
    var mmActionRow = row(mmSide, true);
    riskButton(mmActionRow, 'Dịch chuyển đến sự kiện', 'Xác nhận dịch chuyển?', function () {
        if (!selectedMapEvent) { say('Chọn một điểm sự kiện trên bản đồ nhỏ trước.', 'warn'); return; }
        api.locate(selectedMapEvent.x, selectedMapEvent.y);
        say('Đã di chuyển đến (' + selectedMapEvent.x + ',' + selectedMapEvent.y + ')。', 'ok');
        renderMinimapInto(embeddedStage, embeddedMeta, true);
    }, 'primary sm');
    riskButton(mmActionRow, 'Kích hoạt sự kiện này', 'Xác nhận kích hoạt?', function () {
        if (!selectedMapEvent) { say('Chọn một điểm sự kiện trên bản đồ nhỏ trước.', 'warn'); return; }
        api.event('map', selectedMapEvent.id);
        say('Đã kích hoạt sự kiện #' + selectedMapEvent.id + '。', 'ok');
    }, 'danger sm');

    var mmLegend = el('div', undefined, mmSide); mmLegend.className = 'minimap-legend';
    [['#ff4d6d', 'Người chơi'], ['#38bdf8', 'Chuyển cảnh'], ['#fbbf24', 'Rương/Vật phẩm'], ['#4ade80', 'Hội thoại/NPC'], ['#cbd5e1', 'Sự kiện khác']].forEach(function (pair) {
        var item = el('span', undefined, mmLegend);
        var sw = el('span', '', item); sw.className = 'minimap-swatch'; sw.style.background = pair[0];
        el('span', pair[1], item);
    });

    // 悬浮小Bản đồ
    var floatMap = el('div', undefined, root); floatMap.id = 'minimap-float'; floatMap.hidden = true;
    var floatHead = row(floatMap, true);
    floatHead.style.marginBottom = '6px';
    floatHead.style.justifyContent = 'space-between';
    floatHead.style.cursor = 'move';
    floatHead.style.userSelect = 'none';
    var floatMeta = el('span', 'Bản đồ nhỏ sự kiện', floatHead); floatMeta.className = 'note';
    button(floatHead, '×', function () { floatMap.hidden = true; }, 'ghost sm');
    enableDrag(floatHead, floatMap);
    enableResize(floatMap, floatMap, 190, 150);
    var floatStage = el('div', undefined, floatMap); floatStage.className = 'minimap-stage';
    var KIND_LABEL = { transfer: 'Điểm chuyển cảnh', chest: 'Rương/Vật phẩm', npc: 'Hội thoại/NPC', event: 'Sự kiện', inactive: 'Chưa hoạt động' };

    function renderMinimapInto(stage, meta, interactive) {
        stage.textContent = '';
        if (!api.ready()) { meta.textContent = 'Hãy vào game hoặc tải bản lưu trước.'; return; }
        var mdata = api.minimap();
        var w = Math.max(mdata.width || 1, 1), h = Math.max(mdata.height || 1, 1);
        var list = mmOnlyActive.checked ? mdata.events.filter(function (e) { return e.active; }) : mdata.events;
        meta.textContent = mdata.mapName + ' (#' + mdata.mapId + ') · Người chơi (' + mdata.player.x + ',' + mdata.player.y + ') · Sự kiện ' + list.length;
        function pct(v, max) { return (((v + 0.5) / max) * 100).toFixed(2) + '%'; }
        var pDot = el('span', '', stage); pDot.className = 'minimap-dot player';
        pDot.style.left = pct(mdata.player.x, w); pDot.style.top = pct(mdata.player.y, h);
        pDot.title = 'Người chơi (' + mdata.player.x + ',' + mdata.player.y + ')';
        list.forEach(function (ev) {
            var dot = el('button', '', stage); dot.type = 'button';
            dot.className = 'minimap-dot ' + ev.kind + (selectedMapEvent && selectedMapEvent.id === ev.id ? ' sel' : '');
            dot.style.left = pct(ev.x, w); dot.style.top = pct(ev.y, h);
            dot.title = '#' + ev.id + ' ' + (ev.name || 'Chưa đặt tên') + ' (' + ev.x + ',' + ev.y + ') ' + (KIND_LABEL[ev.kind] || ev.kind);
            if (interactive) {
                dot.onclick = function () {
                    selectedMapEvent = ev;
                    meta.textContent = '#' + ev.id + ' ' + (ev.name || 'Chưa đặt tên') + ' · (' + ev.x + ',' + ev.y + ') · ' + (KIND_LABEL[ev.kind] || ev.kind);
                    Array.prototype.forEach.call(stage.querySelectorAll('.minimap-dot'), function (n) { n.classList.remove('sel'); });
                    dot.classList.add('sel');
                };
            }
        });
    }
    function toggleFloatMinimap() {
        floatMap.hidden = !floatMap.hidden;
        if (!floatMap.hidden) run(function () { renderMinimapInto(floatStage, floatMeta, false); });
    }
    setInterval(function () {
        if (!floatMap.hidden && api.ready()) run(function () { renderMinimapInto(floatStage, floatMeta, false); });
    }, 350);

    // Bản đồChuyển cảnh & Sự kiện列表双卡
    var mapToolsGrid = el('div', undefined, mapStack);
    mapToolsGrid.className = 'grid-2';

    var tpCard = card(mapToolsGrid, 'Bản đồChuyển cảnh', 'Chọn trong danh sách để điền ID tự động');
    var mapSearchRow = row(tpCard, true);
    var mapQuery = input(mapSearchRow, '', 'Tìm tên hoặc ID bản đồ…');
    mapQuery.style.flex = '1';
    var mapListBox = el('div', undefined, tpCard);
    mapListBox.className = 'mini-list';
    var tpRow = row(tpCard, true);
    var mapID = input(tpRow, '1', 'Bản đồ ID', 'number'); mapID.style.width = '70px';
    var tpX = input(tpRow, '0', 'X', 'number'); tpX.style.width = '56px';
    var tpY = input(tpRow, '0', 'Y', 'number'); tpY.style.width = '56px';
    riskButton(tpRow, 'Chuyển cảnh', 'Xác nhận chuyển cảnh?', function () {
        api.teleport(mapID.value, tpX.value, tpY.value);
        say('Đã yêu cầu chuyển đến bản đồ #' + mapID.value + ' (' + tpX.value + ',' + tpY.value + ')。', 'ok');
    }, 'primary sm');

    function renderMapList() {
        mapListBox.textContent = '';
        if (!api.ready()) { el('div', 'Hãy vào game trước.', mapListBox).className = 'empty'; return; }
        var q = mapQuery.value.trim().toLowerCase();
        var matches = api.list('maps').filter(function (m) { return !q || (m.id + ' ' + m.name).toLowerCase().indexOf(q) >= 0; });
        if (!matches.length) { el('div', 'Không có bản đồ phù hợp', mapListBox).className = 'empty'; return; }
        matches.slice(0, 120).forEach(function (m) {
            var r = el('div', undefined, mapListBox); r.className = 'mini-row';
            el('span', '#' + m.id, r).className = 'mini-id';
            var n = el('span', m.name, r); n.className = 'mini-name'; n.title = m.name;
            button(r, 'Chọn', function () {
                mapID.value = String(m.id);
                say('Đã chọn bản đồ #' + m.id + ' ' + m.name + '; chỉnh tọa độ rồi chọn Chuyển cảnh.');
            }, 'sm');
        });
    }
    mapQuery.oninput = function () { run(renderMapList); };

    var evCard = card(mapToolsGrid, 'Chạy sự kiện', 'Chạm để dịch chuyển hoặc kích hoạt');
    var evTop = row(evCard, true);
    var evMode = 'map';
    var evSeg = segmented(evTop, [['map', 'Sự kiện bản đồ hiện tại'], ['common', 'Sự kiện chung']], function (v) {
        evMode = v;
        renderEventList();
    });
    evSeg.set('map');
    var evQuery = input(evTop, '', 'Tìm sự kiện…');
    evQuery.style.flex = '1';
    evQuery.style.minWidth = '96px';
    var evListBox = el('div', undefined, evCard);
    evListBox.className = 'mini-list';

    function renderEventList() {
        evListBox.textContent = '';
        if (!api.ready()) { el('div', 'Hãy vào game trước.', evListBox).className = 'empty'; return; }
        var q = evQuery.value.trim().toLowerCase();
        var rows = evMode === 'map' ? api.events() : api.list('common');
        if (evMode === 'map' && mmOnlyActive.checked) rows = rows.filter(function (e) { return e.active; });
        if (q) rows = rows.filter(function (e) { return (e.id + ' ' + (e.name || '')).toLowerCase().indexOf(q) >= 0; });
        if (!rows.length) { el('div', 'Không có sự kiện phù hợp', evListBox).className = 'empty'; return; }
        rows.slice(0, 120).forEach(function (ev) {
            var r = el('div', undefined, evListBox); r.className = 'mini-row';
            el('span', '#' + ev.id, r).className = 'mini-id';
            var label = (ev.name || 'Chưa đặt tên') + (evMode === 'map' ? ' (' + ev.x + ',' + ev.y + ')' : '');
            var n = el('span', label, r); n.className = 'mini-name'; n.title = label;
            if (evMode === 'map') {
                button(r, 'Dịch chuyển', function () {
                    api.locate(ev.x, ev.y);
                    say('Đã dịch chuyển đến #' + ev.id + ' (' + ev.x + ',' + ev.y + ')。', 'ok');
                    renderMinimapInto(embeddedStage, embeddedMeta, true);
                }, 'sm');
            }
            riskButton(r, 'Thực hiện', 'Xác nhận？', function () {
                api.event(evMode, ev.id);
                say('Đã kích hoạt ' + (evMode === 'map' ? 'Bản đồ' : 'Chung') + 'Sự kiện #' + ev.id + '。', 'ok');
            }, 'danger sm');
        });
    }
    evQuery.oninput = function () { run(renderEventList); };

    function refreshMapsTab() {
        renderMinimapInto(embeddedStage, embeddedMeta, true);
        renderMapList();
        renderEventList();
    }

    // 8. Duyệt đối tượng
    var treeStack = el('div', undefined, tree);
    treeStack.className = 'stack';
    var treeReadCard = card(treeStack, 'Kiểm tra đối tượng', 'Chỉ chấp nhận đường dẫn thuộc tính bắt đầu bằng $');
    var presets = row(treeReadCard, true);
    ['$gameParty', '$gamePlayer', '$gameMap', '$gameVariables', '$gameSwitches', '$gameActors'].forEach(function (p) {
        button(presets, p, function () { treePath.value = p; probePath(); }, 'ghost sm');
    });
    var treeBar = row(treeReadCard, true);
    var treePath = input(treeBar, '$gameParty', 'Đường dẫn đối tượng');
    treePath.style.flex = '1';
    var treeDepth = input(treeBar, '2', 'Độ sâu', 'number');
    treeDepth.style.width = '64px';
    function probePath() {
        var node = api.probe(treePath.value, treeDepth.value), lines = [];
        (function walk(current, prefix) {
            lines.push(prefix + (current.type === 'array' ? '[' + current.size + ']' : current.type === 'object' ? '{' + current.size + '}' : String(current.value)));
            if (lines.length > 600) { lines.push('…Kết quả đã được cắt bớt'); return; }
            (current.children || []).forEach(function (child) { walk(child.value, prefix + '  ' + child.key + ': '); });
        }(node, ''));
        treeOut.textContent = lines.join('\n');
        say('Đã đọc ' + treePath.value + '。', 'ok');
    }
    onEnter(treePath, probePath);
    button(treeBar, 'Xem', probePath, 'primary sm');
    var treeOut = el('div', 'Chọn đường dẫn nhanh hoặc nhập đường dẫn bắt đầu bằng $ rồi nhấn Xem.', treeReadCard);
    treeOut.className = 'tree';

    var treeWriteCard = card(treeStack, 'Ghi trực tiếp giá trị đơn', 'Không thể ghi đè đối tượng hoặc chuỗi prototype');
    var assignBar = row(treeWriteCard, true);
    var assignPath = input(assignBar, '$gameParty._gold', 'Đường dẫn cần ghi');
    assignPath.style.flex = '1';
    var assignValue = input(assignBar, '0', 'Giá trị mới');
    assignValue.style.width = '120px';
    riskButton(assignBar, 'Ghi giá trị', 'Xác nhận ghi?', function () {
        api.assign(assignPath.value, parse(assignValue.value));
        say('Đã ghi ' + assignPath.value + '。', 'ok');
    }, 'danger sm');

    // 9. Khóa và trạng thái
    var lockStack = el('div', undefined, lockSection);
    lockStack.className = 'stack';
    var lockCard = card(lockStack, 'Các mục đang khóa', 'Tự xóa khi tải save hoặc bắt đầu game mới');
    var lockBar = row(lockCard, true);
    button(lockBar, 'Làm mới danh sách khóa', function () { refreshLocks(); }, 'sm');
    riskButton(lockBar, 'Mở khóa tất cả', 'Xác nhận xóa tất cả?', function () {
        api.locks().forEach(function (e) { api.unlock(e.key); });
        refreshLocks();
        say('Đã mở tất cả khóa.', 'ok');
    }, 'danger sm');
    var lockTable = el('table', undefined, lockCard);
    lockTable.className = 'data';

    var diagCard = card(lockStack, 'Chẩn đoán mô-đun');
    var diagOut = el('div', '', diagCard);
    diagOut.className = 'note';
    diagOut.style.whiteSpace = 'pre-wrap';
    button(row(diagCard, true), 'Kiểm tra trạng thái mô-đun', function () {
        var text = 'Mô-đun dịch: ' + (assist.translationReady ? 'Đã tải' : assist.options.translation ? 'Chưa sẵn sàng' : 'Chưa bật')
            + '\nMô-đun Trainer: ' + (assist.cheatsReady ? 'Đã tải' : 'Chưa sẵn sàng')
            + (assist.errors.length ? '\nNhật ký gần đây: \n' + assist.errors.slice(-10).join('\n') : '\nHoạt động bình thường, không có nhật ký lỗi.');
        diagOut.textContent = text;
        say('Đã kiểm tra trạng thái mô-đun.', 'ok');
    }, 'sm');

    function refreshLocks() {
        updateHeaderStatus();
        lockTable.textContent = '';
        var list = api.locks();
        if (!list.length) {
            var emptyTr = el('tr', undefined, lockTable);
            var td = el('td', 'Hiện không có mục nào đang khóa.', emptyTr);
            td.style.color = '#71717a';
        } else {
            var head = el('tr', undefined, lockTable);
            ['Khóa', 'Giá trị khóa', 'Thao tác'].forEach(function (t) { el('th', t, head); });
            list.forEach(function (entry) {
                var tr = el('tr', undefined, lockTable);
                el('td', entry.key, tr);
                var valTd = el('td', undefined, tr);
                el('span', JSON.stringify(entry.value), valTd).className = 'val-pill';
                button(el('td', undefined, tr), 'Mở khóa', function () {
                    api.unlock(entry.key);
                    refreshLocks();
                    say('Đã mở khóa: ' + entry.key, 'ok');
                }, 'sm');
            });
        }
        diagOut.textContent = 'Mô-đun dịch: ' + (assist.translationReady ? 'Đã tải' : assist.options.translation ? 'Chưa sẵn sàng' : 'Chưa bật')
            + ' · Mô-đun Trainer: ' + (assist.cheatsReady ? 'Đã tải' : 'Chưa sẵn sàng')
            + (assist.errors.length ? ' · Lỗi ' + assist.errors.length + ' mục' : '');
    }

    document.body.appendChild(host);
    // 有些游戏给画布Cài đặt最大层级；支持时使用非模态顶层，否则保持在画布之后。
    if (typeof host.showPopover === 'function') {
        host.setAttribute('popover', 'manual'); host.showPopover();
        document.addEventListener('fullscreenchange', function () { try { host.showPopover(); } catch (_) {} });
    } else if (typeof MutationObserver === 'function') {
        var observer = new MutationObserver(function () { if (host.nextSibling) document.body.appendChild(host); });
        observer.observe(document.body, { childList: true });
    }
    selectTab('common');
}());
