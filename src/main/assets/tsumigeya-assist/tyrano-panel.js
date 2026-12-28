(function () {
    'use strict';
    var assist = window.TsumigeyaAssist, api = assist && assist.cheats;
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

        '#toggle{display:inline-flex;align-items:center;gap:7px;padding:7px 13px;border-radius:999px;border:1px solid rgba(255,255,255,.16);background:rgba(20,20,24,.88);backdrop-filter:blur(14px);-webkit-backdrop-filter:blur(14px);color:#f4f4f6;font-size:12.5px;font-weight:600;cursor:pointer;box-shadow:0 6px 20px rgba(0,0,0,.45);user-select:none}',
        '#toggle[hidden]{display:none!important}',
        '#toggle:hover{background:rgba(34,34,40,.95);border-color:rgba(255,255,255,.28)}',

        '#panel{position:relative;display:flex;flex-direction:column;width:min(880px,calc(100vw - 24px));height:min(640px,calc(100vh - 24px));min-width:0;min-height:0;max-width:calc(100vw - 24px);max-height:calc(100vh - 24px);background:rgba(22,22,26,.96);backdrop-filter:blur(18px);-webkit-backdrop-filter:blur(18px);border:1px solid rgba(255,255,255,.12);border-radius:14px;box-shadow:0 20px 60px rgba(0,0,0,.65),inset 0 1px 0 rgba(255,255,255,.08);overflow:hidden;transition:opacity .15s}',
        '.resizer{position:absolute;z-index:20;touch-action:none}',
        '.resizer-e{top:0;right:0;width:6px;height:100%;cursor:ew-resize}',
        '.resizer-s{left:0;bottom:0;width:100%;height:6px;cursor:ns-resize}',
        '.resizer-se{right:0;bottom:0;width:14px;height:14px;cursor:nwse-resize;background:linear-gradient(135deg,transparent 50%,rgba(255,255,255,.28) 50%,rgba(255,255,255,.28) 62%,transparent 62%,transparent 76%,rgba(255,255,255,.28) 76%,rgba(255,255,255,.28) 88%,transparent 88%);border-bottom-right-radius:10px}',
        '#panel[hidden]{display:none!important}',
        '#panel.ghost{opacity:.58}',
        '#panel.ghost:hover{opacity:.94}',

        '.topbar{display:flex;align-items:center;justify-content:space-between;gap:8px;padding:10px 14px;background:#121215;border-bottom:1px solid rgba(255,255,255,.08);cursor:move;user-select:none;flex-shrink:0}',
        '.topbar-left{display:flex;align-items:center;gap:8px;min-width:0}',
        '.topbar-title{font-size:13.5px;font-weight:650;margin:0;color:#f4f4f6;white-space:nowrap}',
        '.kbd{font-size:11px;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;color:#a1a1aa;background:#202026;border:1px solid rgba(255,255,255,.09);padding:1px 6px;border-radius:5px}',
        '.conn-pill{display:inline-flex;align-items:center;gap:5px;font-size:11.5px;color:#a1a1aa;background:#1c1c21;border:1px solid rgba(255,255,255,.08);padding:2px 8px;border-radius:999px}',
        '.conn-dot{width:7px;height:7px;border-radius:50%;background:#71717a}',
        '.conn-pill.on{color:#86efac;border-color:rgba(34,197,94,.28);background:rgba(34,197,94,.1)}',
        '.conn-pill.on .conn-dot{background:#22c55e}',
        '.topbar-right{display:flex;align-items:center;gap:6px}',

        // Match RPG Maker's existing sidebar + main content layout.
        '.shell{display:flex;flex:1;min-width:0;min-height:0;overflow:hidden}',
        'nav.sidebar{width:148px;flex-shrink:0;background:#111114;border-right:1px solid rgba(255,255,255,.08);padding:10px 8px;overflow-y:auto;display:flex;flex-direction:column;gap:2px;touch-action:manipulation}',
        '.nav-group{font-size:10.5px;font-weight:600;letter-spacing:.06em;text-transform:uppercase;color:#71717a;padding:2px 9px 4px}',
        'nav.sidebar button{text-align:left;padding:7px 10px;border-radius:8px;border:1px solid transparent;background:transparent;color:#a1a1aa;font-size:12.5px;font-weight:500;white-space:normal}',
        'nav.sidebar button:hover{color:#f4f4f6;background:rgba(255,255,255,.06)}',
        'nav.sidebar button.active{background:#24242b;color:#fff;border-color:rgba(255,255,255,.11);font-weight:600}',

        '.body{flex:1;min-width:0;min-height:0;overflow-y:auto;overflow-x:hidden;padding:14px 16px;background:#17171b;overscroll-behavior:contain;touch-action:none}',
        'section[hidden]{display:none!important}',
        '.stack{display:flex;flex-direction:column;gap:11px}',

        '.card{background:#1d1d22;border:1px solid rgba(255,255,255,.085);border-radius:11px;padding:13px 14px;box-shadow:inset 0 1px 0 rgba(255,255,255,.04);display:flex;flex-direction:column;gap:10px}',
        '.card-head{display:flex;align-items:center;justify-content:space-between;gap:8px}',
        '.card-title{font-size:12.5px;font-weight:650;color:#e4e4e7;margin:0}',
        '.card-sub{font-size:11.5px;color:#71717a}',
        '.row{display:flex;flex-wrap:wrap;gap:6px;align-items:center}',
        '.note{font-size:12px;color:#a1a1aa;line-height:1.5}',

        'button,input{font:inherit;color:#f4f4f6;border-radius:7px;border:1px solid rgba(255,255,255,.12);background:#232329;padding:5px 9px;outline:none;transition:background .12s,border-color .12s}',
        'input{background:#1b1b20;padding:5px 8px}',
        'input:focus{border-color:rgba(255,255,255,.36);background:#202026}',
        'input::placeholder{color:#71717a}',
        'input[type=checkbox]{padding:0;width:15px;height:15px;accent-color:#22c55e;cursor:pointer}',
        'button{cursor:pointer;font-weight:500;white-space:nowrap}',
        'button:hover{background:#2d2d36;border-color:rgba(255,255,255,.2)}',
        'button.primary{background:#f4f4f6;color:#111114;border-color:#f4f4f6;font-weight:600}',
        'button.primary:hover{background:#fff}',
        'button.accent{background:rgba(34,197,94,.16);color:#86efac;border-color:rgba(34,197,94,.35)}',
        'button.danger{background:rgba(239,68,68,.12);color:#fca5a5;border-color:rgba(239,68,68,.28)}',
        'button.danger.armed{background:#dc2626;color:#fff;border-color:#ef4444}',
        'button.ghost{background:transparent;border-color:rgba(255,255,255,.1);color:#a1a1aa}',
        'button.ghost:hover{background:rgba(255,255,255,.06);color:#f4f4f6}',
        'button.sm{padding:3px 8px;font-size:12px;border-radius:6px}',

        '.pills{display:inline-flex;gap:4px;flex-wrap:wrap}',
        '.pills button{padding:3px 9px;font-size:11.5px;border-radius:999px;background:#1c1c22;border-color:rgba(255,255,255,.09);color:#a1a1aa}',
        '.pills button.active{background:#2d2d37;color:#fff;border-color:rgba(255,255,255,.24)}',

        '.list{max-height:270px;overflow-y:auto;overflow-x:hidden;overscroll-behavior:contain;touch-action:none;border:1px solid rgba(255,255,255,.08);border-radius:9px;background:#141418}',
        '.var-row{display:flex;align-items:center;gap:8px;padding:7px 10px;border-bottom:1px solid rgba(255,255,255,.045)}',
        '.var-row:last-child{border-bottom:0}',
        '.var-row:hover{background:#1f1f26}',
        '.var-row.locked{background:rgba(34,197,94,.06)}',
        '.var-key{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-family:ui-monospace,SFMono-Regular,Menlo,monospace;font-size:12px;color:#e4e4e7}',
        '.var-row.locked .var-key{color:#86efac}',
        '.var-input{width:110px;padding:3px 7px;font-size:12px}',
        '.empty{padding:18px;text-align:center;color:#71717a;font-size:12px}',

        '.footer{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:7px 14px;background:#121215;border-top:1px solid rgba(255,255,255,.08);min-height:32px;flex-shrink:0}',
        '.status{font-size:12px;color:#d4d4d8;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;flex:1}',
        '.status.ok{color:#86efac}',
        '.status.err{color:#fca5a5}',
        '.status.warn{color:#fcd34d}',
        '.footer-tip{font-size:11px;color:#71717a;white-space:nowrap}',
        '@media(max-width:640px){.shell{flex-direction:column}nav.sidebar{width:auto;flex-direction:row;border-right:0;border-bottom:1px solid rgba(255,255,255,.08);padding:5px 8px;gap:4px}nav.sidebar .nav-group{display:none}nav.sidebar button{flex:1;text-align:center;padding:5px 7px}.topbar,.footer{flex-wrap:wrap;padding:7px 9px}.topbar-left{flex-wrap:wrap}.kbd{display:none}.body{padding:8px}.footer-tip{white-space:normal}.var-row{flex-wrap:wrap}.var-key{flex-basis:100%}.var-input{width:min(110px,32vw)}}'
    ].join('');
    root.appendChild(style);

    function el(tag, text, parent) {
        var node = document.createElement(tag);
        if (text !== undefined) node.textContent = text;
        (parent || root).appendChild(node);
        return node;
    }

    var toggle = el('button', 'Trợ giúp trò chơi');
    toggle.id = 'toggle';
    toggle.type = 'button';
    toggle.title = 'Mở hoặc thu gọn Trainer (Ctrl+Shift+G / Shift+F8)';

    var panel = el('div');
    panel.id = 'panel';
    panel.hidden = true;

    // Center the expanded Trainer in the game viewport. The compact
    // launcher remains at the previous top-right anchor. A manual drag or
    // resize stays within the viewport, including after device rotation.
    var centered = true, edge = 12;
    function viewport() {
        return { width: window.innerWidth || 1024, height: window.innerHeight || 768 };
    }
    function clampPosition(left, top) {
        if (panel.hidden || typeof panel.getBoundingClientRect !== 'function') return;
        var v = viewport(), rect = panel.getBoundingClientRect();
        var minX = Math.min(edge, Math.max(0, v.width - rect.width));
        var minY = Math.min(edge, Math.max(0, v.height - rect.height));
        var maxX = Math.max(minX, v.width - rect.width - edge);
        var maxY = Math.max(minY, v.height - rect.height - edge);
        host.style.left = Math.max(minX, Math.min(maxX, left)) + 'px';
        host.style.top = Math.max(minY, Math.min(maxY, top)) + 'px';
        host.style.right = 'auto';
        host.style.bottom = 'auto';
    }
    function placePanel() {
        if (panel.hidden) {
            host.style.left = 'auto'; host.style.top = edge + 'px';
            host.style.right = edge + 'px'; host.style.bottom = 'auto';
            return;
        }
        if (typeof panel.getBoundingClientRect !== 'function') return;
        var v = viewport(), rect = panel.getBoundingClientRect();
        if (centered) clampPosition((v.width - rect.width) / 2, (v.height - rect.height) / 2);
        else clampPosition(rect.left, rect.top);
    }
    if (typeof window.addEventListener === 'function') window.addEventListener('resize', placePanel);

    // 顶栏
    var topbar = el('div', undefined, panel); topbar.className = 'topbar';
    var topLeft = el('div', undefined, topbar); topLeft.className = 'topbar-left';
    el('h3', 'Trợ giúp trò chơi', topLeft).className = 'topbar-title';
    el('span', '⇧F8', topLeft).className = 'kbd';
    var connPill = el('span', undefined, topLeft); connPill.className = 'conn-pill';
    el('span', '', connPill).className = 'conn-dot';
    var connText = el('span', 'Chưa vào game', connPill);
    var topRight = el('div', undefined, topbar); topRight.className = 'topbar-right';
    var ghostBtn = el('button', 'Trong suốt', topRight); ghostBtn.type = 'button'; ghostBtn.className = 'ghost sm';
    ghostBtn.onclick = function () { panel.classList.toggle('ghost'); };
    var closeBtn = el('button', 'Thu gọn', topRight); closeBtn.type = 'button'; closeBtn.className = 'ghost sm';

    // 拖动支持；mouseup 挂在捕获阶段，避免被 host 的 stopPropagation 吞掉。
    (function enableDrag(handle) {
        if (typeof window.addEventListener !== 'function') return;
        var dragging = false, sx = 0, sy = 0, ol = 0, ot = 0;
        function stopDrag() { dragging = false; }
        handle.addEventListener('mousedown', function (e) {
            if (e.button !== undefined && e.button !== 0) return;
            if (e.target && e.target.tagName === 'BUTTON') return;
            if (typeof host.getBoundingClientRect !== 'function') return;
            var rect = host.getBoundingClientRect();
            centered = false;
            dragging = true; sx = e.clientX; sy = e.clientY; ol = rect.left; ot = rect.top;
            clampPosition(ol, ot);
            e.preventDefault();
        });
        window.addEventListener('mousemove', function (e) {
            if (!dragging) return;
            if (typeof e.buttons === 'number' && (e.buttons & 1) === 0) { stopDrag(); return; }
            clampPosition(ol + (e.clientX - sx), ot + (e.clientY - sy));
        }, true);
        window.addEventListener('mouseup', stopDrag, true);
        window.addEventListener('blur', stopDrag);
    }(topbar));
    (function enableResize(container, posTarget, minW, minH) {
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
                centered = false;
                clampPosition(pRect.left, pRect.top);
                resizing = true; sx = e.clientX; sy = e.clientY; sw = rect.width; sh = rect.height;
                e.preventDefault(); e.stopPropagation();
            });
            window.addEventListener('mousemove', function (e) {
                if (!resizing) return;
                if (typeof e.buttons === 'number' && (e.buttons & 1) === 0) { stopResize(); return; }
                var v = viewport(), maxW = Math.max(1, v.width - edge * 2), maxH = Math.max(1, v.height - edge * 2);
                if (spec[1]) container.style.width = Math.max(Math.min(minW, maxW), Math.min(maxW, sw + (e.clientX - sx))) + 'px';
                if (spec[2]) container.style.height = Math.max(Math.min(minH, maxH), Math.min(maxH, sh + (e.clientY - sy))) + 'px';
                placePanel();
            }, true);
            window.addEventListener('mouseup', stopResize, true);
            window.addEventListener('blur', stopResize);
        });
    }(panel, host, 400, 320));

    // Tab 栏
    var shell = el('div', undefined, panel); shell.className = 'shell';
    var tabBar = el('nav', undefined, shell); tabBar.className = 'sidebar';
    el('div', 'Công cụ', tabBar).className = 'nav-group';
    var body = el('div', undefined, shell); body.className = 'body';
    var footer = el('div', undefined, panel); footer.className = 'footer';
    var status = el('div', '', footer); status.className = 'status';
    el('span', 'sf là biến hệ thống dùng chung giữa các save', footer).className = 'footer-tip';

    function say(text, tone) {
        status.textContent = text;
        status.className = 'status' + (tone ? ' ' + tone : '');
    }
    function run(fn) {
        try { return fn(); }
        catch (e) { say(e.message || String(e), 'err'); return undefined; }
    }
    function button(parent, text, fn, cls) {
        var b = el('button', text, parent);
        b.type = 'button';
        if (cls) b.className = cls;
        b.onclick = function () { run(fn); };
        return b;
    }
    function riskButton(parent, text, confirmText, fn, cls) {
        var armed = false, timer = null;
        var b = el('button', text, parent);
        b.type = 'button';
        b.className = cls || 'danger sm';
        function disarm() {
            armed = false;
            if (timer) { clearTimeout(timer); timer = null; }
            b.textContent = text;
            b.classList.remove('armed');
        }
        b.onclick = function () {
            if (!armed) {
                armed = true; b.textContent = confirmText || ('Xác nhận' + text + '？');
                b.classList.add('armed');
                say('Nhấn lại để xác nhận thực hiện; tự hủy sau 3 giây.', 'warn');
                timer = setTimeout(disarm, 3500);
                return;
            }
            disarm(); run(fn);
        };
        return b;
    }
    function card(parent, title, sub) {
        var c = el('div', undefined, parent); c.className = 'card';
        if (title) {
            var h = el('div', undefined, c); h.className = 'card-head';
            el('h4', title, h).className = 'card-title';
            if (sub) el('span', sub, h).className = 'card-sub';
        }
        return c;
    }
    function row(parent) { var r = el('div', undefined, parent); r.className = 'row'; return r; }

    var sections = {}, tabBtns = {}, activeTab = 'vars';
    function addTab(id, title) {
        var s = el('section', undefined, body); s.hidden = true; sections[id] = s;
        var b = el('button', title, tabBar); b.type = 'button';
        b.onclick = function () { switchTab(id); };
        tabBtns[id] = b;
        return s;
    }
    function switchTab(id) {
        activeTab = id;
        Object.keys(sections).forEach(function (k) {
            sections[k].hidden = k !== id;
            tabBtns[k].classList.toggle('active', k === id);
        });
        if (id === 'vars') run(renderVars);
        else run(refreshWhere);
    }

    // Tab 1: Biến và tìm kiếm
    var varsTab = addTab('vars', 'Biến và tìm kiếm');
    var varStack = el('div', undefined, varsTab); varStack.className = 'stack';

    var scanCard = card(varStack, 'Trình tìm giá trị', 'Chỉ quét biến kiểu số');
    var scanRow1 = row(scanCard);
    var target = el('input', undefined, scanRow1);
    target.placeholder = 'Nhập giá trị đã biết'; target.type = 'number'; target.style.width = '128px';
    button(scanRow1, 'Giá trị đã biết', function () { candidates = api.scan('exact', Number(target.value)); renderVars(); say('Đã lọc theo giá trị.', 'ok'); }, 'primary sm');
    button(scanRow1, 'Giá trị chưa biết', function () { candidates = api.scan('unknown'); renderVars(); say('Đã tạo giá trị tham chiếu.', 'ok'); }, 'sm');
    button(scanRow1, 'Hiện tất cả', function () { candidates = null; renderVars(); say('Đã hiện tất cả biến.'); }, 'ghost sm');
    var scanRow2 = row(scanCard);
    [['increased', 'Tăng'], ['decreased', 'Giảm'], ['changed', 'Đổi'], ['unchanged', 'Không đổi']].forEach(function (pair) {
        button(scanRow2, pair[1], function () { candidates = api.scan(pair[0]); renderVars(); }, 'sm');
    });

    var listCard = card(varStack, 'Biến theo thời gian thực');
    var filterRow = row(listCard);
    var search = el('input', undefined, filterRow);
    search.placeholder = 'Tìm tên biến hoặc giá trị…'; search.style.flex = '1'; search.style.minWidth = '140px';
    search.oninput = function () { run(renderVars); };
    var scope = 'all', scopeBtns = {};
    var pills = el('div', undefined, filterRow); pills.className = 'pills';
    [['all', 'Tất cả'], ['f', 'Biến game f'], ['sf', 'Biến hệ thống sf'], ['locked', 'Đã khóa']].forEach(function (pair) {
        var b = el('button', pair[1], pills); b.type = 'button';
        if (pair[0] === 'all') b.classList.add('active');
        b.onclick = function () {
            scope = pair[0];
            Object.keys(scopeBtns).forEach(function (k) { scopeBtns[k].classList.toggle('active', k === scope); });
            run(renderVars);
        };
        scopeBtns[pair[0]] = b;
    });
    var listMetaRow = row(listCard);
    var listMeta = el('span', '', listMetaRow); listMeta.className = 'note'; listMeta.style.flex = '1';
    riskButton(listMetaRow, 'Mở tất cả khóa', 'Xác nhận mở khóa?', function () { api.reset(); renderVars(); say('Đã mở tất cả khóa.', 'ok'); }, 'danger sm');

    var listBox = el('div', undefined, listCard); listBox.className = 'list';
    var candidates = null, generation = api.generation;

    function updateConn() {
        var ready = api.ready();
        connPill.classList.toggle('on', ready);
        connText.textContent = ready ? 'Đã kết nối' : 'Chưa vào game';
    }

    function renderVars() {
        updateConn();
        if (generation !== api.generation) { candidates = null; generation = api.generation; }
        listBox.textContent = '';
        if (!api.ready()) {
            listMeta.textContent = 'Hãy vào game trước.';
            el('div', 'Danh sách biến có thể đọc/ghi sẽ hiện tự động khi vào game.', listBox).className = 'empty';
            return;
        }
        var rows = api.list();
        if (candidates) rows = rows.filter(function (r) { return candidates.some(function (c) { return c.key === r.key; }); });
        if (scope === 'f') rows = rows.filter(function (r) { return r.key.indexOf('f.') === 0; });
        else if (scope === 'sf') rows = rows.filter(function (r) { return r.key.indexOf('sf.') === 0; });
        else if (scope === 'locked') rows = rows.filter(function (r) { return r.locked; });
        var q = search.value.trim().toLowerCase();
        if (q) rows = rows.filter(function (r) { return r.key.toLowerCase().indexOf(q) >= 0 || String(r.value).toLowerCase().indexOf(q) >= 0; });

        listMeta.textContent = 'Khớp ' + rows.length + ' mục' + (rows.length > 100 ? ' (hiện 100 mục đầu)' : '') + ' · Nhấn Enter để ghi trực tiếp';
        if (!rows.length) { el('div', 'Không có biến phù hợp.', listBox).className = 'empty'; return; }

        rows.slice(0, 100).forEach(function (entry) {
            var wrap = el('div', undefined, listBox);
            wrap.className = entry.locked ? 'var-row locked' : 'var-row';
            var keyEl = el('span', entry.key, wrap); keyEl.className = 'var-key'; keyEl.title = entry.key;

            if (typeof entry.value === 'boolean') {
                button(wrap, entry.value ? 'Bật (true)' : 'Tắt (false)', function () {
                    api.set(entry.key, !entry.value);
                    renderVars();
                    say(entry.key + ' → ' + (!entry.value), 'ok');
                }, entry.value ? 'accent sm' : 'sm');
                button(wrap, entry.locked ? 'Mở khóa' : 'Khóa', function () {
                    if (entry.locked) { api.unlock(entry.key); say('Đã mở khóa ' + entry.key, 'ok'); }
                    else { api.lock(entry.key, entry.value); say('Đã khóa ' + entry.key, 'ok'); }
                    renderVars();
                }, entry.locked ? 'accent sm' : 'ghost sm');
                return;
            }

            var inp = el('input', undefined, wrap);
            inp.className = 'var-input';
            inp.type = typeof entry.value === 'number' ? 'number' : 'text';
            inp.value = String(entry.value);
            function commit(lock) {
                var parsed = inp.type === 'number' ? Number(inp.value) : inp.value;
                if (inp.type === 'number' && (!inp.value.trim() || !isFinite(parsed))) throw Error('Nhập giá trị hợp lệ.');
                (lock ? api.lock : api.set)(entry.key, parsed);
                renderVars();
                say((lock ? 'Đã khóa ' : 'Đã sửa ') + entry.key + ' = ' + parsed, 'ok');
            }
            inp.addEventListener('keydown', function (e) { if (e.key === 'Enter') { e.preventDefault(); run(function () { commit(false); }); } });
            button(wrap, 'Ghi giá trị', function () { commit(false); }, 'primary sm');
            button(wrap, entry.locked ? 'Mở khóa' : 'Khóa', function () {
                if (entry.locked) { api.unlock(entry.key); renderVars(); say('Đã mở khóa ' + entry.key, 'ok'); }
                else commit(true);
            }, entry.locked ? 'accent sm' : 'sm');
        });
    }

    // Tab 2: Chuyển cảnh
    var sceneTab = addTab('scene', 'Chuyển cảnh');
    var sceneStack = el('div', undefined, sceneTab); sceneStack.className = 'stack';
    var whereCard = card(sceneStack, 'Vị trí hiện tại');
    var whereText = el('div', 'Chưa đọc.', whereCard); whereText.className = 'note';
    button(row(whereCard), 'Làm mới vị trí hiện tại', function () { refreshWhere(); }, 'sm');

    var jumpCard = card(sceneStack, 'Chuyển đến cảnh chỉ định', 'Tiến độ chưa lưu có thể bị mất');
    var jumpRow1 = row(jumpCard);
    var sceneInput = el('input', undefined, jumpRow1);
    sceneInput.placeholder = 'Tệp cảnh, ví dụ scenario/first.ks'; sceneInput.style.flex = '1';
    var jumpRow2 = row(jumpCard);
    var labelInput = el('input', undefined, jumpRow2);
    labelInput.placeholder = 'Nhãn (có thể bỏ trống, ví dụ *start)'; labelInput.style.flex = '1';
    riskButton(jumpRow2, 'Thực hiện chuyển cảnh', 'Xác nhận chuyển cảnh?', function () {
        var info = api.jump(sceneInput.value, labelInput.value);
        say(info ? ('Đã chuyển tới ' + (info.scenario || 'Cảnh chưa biết') + ' ' + (info.label || '')) : 'Đã yêu cầu chuyển cảnh.', 'ok');
        refreshWhere();
    }, 'danger sm');

    function refreshWhere() {
        updateConn();
        var info = api.where();
        if (!info) { whereText.textContent = 'Hãy vào game trước.'; return; }
        whereText.textContent = 'Cảnh: ' + (info.scenario || '(Chưa biết)') + ' · Nhãn: ' + (info.label || '(Không có)') + ' · Dòng ' + (info.line || 0) + '';
    }

    function open() {
        panel.hidden = !panel.hidden;
        toggle.hidden = !panel.hidden;
        if (!panel.hidden) centered = true;
        placePanel();
        if (!panel.hidden) {
            updateConn();
            switchTab(activeTab);
        }
    }
    toggle.onclick = open;
    closeBtn.onclick = open;

    setInterval(function () { if (!panel.hidden && generation !== api.generation && activeTab === 'vars') run(renderVars); }, 500);
    // Tyrano games can disable default touch scrolling on their document.
    // Explicitly consume a swipe inside this panel rather than depend on
    // browser-default scrolling. Scroll the variable list first; pass any
    // remaining distance to the surrounding content so neither traps touch.
    (function enablePanelScroll() {
        if (typeof window.addEventListener !== 'function') return;
        var touch = null, mouse = null, suppress = null, slop = 6;
        function path(e) {
            if (typeof e.composedPath === 'function') return e.composedPath();
            var out = [], n = e.target;
            while (n) { out.push(n); n = n.parentNode || n.host; }
            return out;
        }
        function targets(e) {
            var nodes = path(e);
            if (panel.hidden || nodes.indexOf(body) < 0) return null;
            return nodes.indexOf(listBox) >= 0 ? [listBox, body] : [body];
        }
        function begin(chain, x, y, id) {
            return { chain: chain, x: x, y: y, lastY: y, id: id, dragging: false };
        }
        function consume(gesture, x, y) {
            if (!gesture.dragging) {
                if (Math.abs(x - gesture.x) < slop && Math.abs(y - gesture.y) < slop) return false;
                gesture.dragging = true;
            }
            var delta = gesture.lastY - y;
            gesture.lastY = y;
            gesture.chain.forEach(function (node) {
                if (!delta) return;
                var before = node.scrollTop || 0, max = Math.max(0, node.scrollHeight - node.clientHeight);
                node.scrollTop = Math.max(0, Math.min(max, before + delta));
                delta -= (node.scrollTop || 0) - before;
            });
            return true;
        }
        function cancel(e) {
            if (e.cancelable !== false) e.preventDefault();
            e.stopPropagation();
            if (typeof e.stopImmediatePropagation === 'function') e.stopImmediatePropagation();
        }
        function finish(gesture, e, x, y) {
            if (!gesture || !gesture.dragging) return;
            // Avoid a compatibility click activating a variable edit, or
            // reaching the game, when the finger ends outside the panel.
            suppress = { x: x, y: y, until: Date.now() + 500 };
            cancel(e);
        }
        function findTouch(list, id) {
            for (var i = 0; list && i < list.length; i++) if (list[i].identifier === id) return list[i];
            return null;
        }
        var capture = { capture: true, passive: false };
        window.addEventListener('touchstart', function (e) {
            if (touch && touch.dragging && e.touches && e.touches.length > 1) { cancel(e); return; }
            suppress = null; touch = null;
            var chain = targets(e), t = e.touches && e.touches.length === 1 && e.touches[0];
            if (chain && t) touch = begin(chain, t.clientX, t.clientY, t.identifier);
        }, capture);
        window.addEventListener('touchmove', function (e) {
            if (!touch) return;
            if (e.touches && e.touches.length > 1) { if (touch.dragging) cancel(e); else touch = null; return; }
            var t = findTouch(e.touches, touch.id);
            if (t && consume(touch, t.clientX, t.clientY)) cancel(e);
        }, capture);
        function touchEnd(e) {
            if (!touch) return;
            var t = findTouch(e.changedTouches, touch.id);
            if (t || e.type === 'touchcancel') {
                finish(touch, e, t ? t.clientX : touch.x, t ? t.clientY : touch.lastY);
                touch = null;
            } else if (touch.dragging) cancel(e);
        }
        window.addEventListener('touchend', touchEnd, capture);
        window.addEventListener('touchcancel', touchEnd, capture);
        // Yuri's enabled virtual cursor emits synthetic mouse events, not
        // native touches. Left-button drag is also a scroll gesture there;
        // ordinary trusted desktop clicks and selection are untouched.
        window.addEventListener('mousedown', function (e) {
            if (e.isTrusted || e.button !== 0 || touch) return;
            var chain = targets(e);
            if (path(e).indexOf(panel) >= 0) suppress = null;
            if (chain) { mouse = begin(chain, e.clientX, e.clientY, 0); }
        }, capture);
        window.addEventListener('mousemove', function (e) {
            if (!mouse || e.isTrusted) return;
            if (typeof e.buttons === 'number' && !(e.buttons & 1)) { mouse = null; return; }
            if (consume(mouse, e.clientX, e.clientY)) cancel(e);
        }, capture);
        window.addEventListener('mouseup', function (e) {
            if (!mouse || e.isTrusted) return;
            finish(mouse, e, e.clientX, e.clientY); mouse = null;
        }, capture);
        window.addEventListener('click', function (e) {
            if (!suppress) return;
            var close = Math.abs(e.clientX - suppress.x) < 24 && Math.abs(e.clientY - suppress.y) < 24;
            if (Date.now() <= suppress.until && (close || path(e).indexOf(panel) >= 0)) {
                suppress = null; cancel(e);
                if (typeof e.stopImmediatePropagation === 'function') e.stopImmediatePropagation();
            }
        }, capture);
        window.addEventListener('blur', function () { touch = mouse = suppress = null; });
    }());
    ['keydown', 'keyup', 'keypress', 'mousedown', 'mousemove', 'mouseup', 'click', 'wheel', 'touchstart', 'touchmove', 'touchend', 'touchcancel', 'pointerdown', 'pointermove', 'pointerup', 'pointercancel'].forEach(function (n) {
        host.addEventListener(n, function (e) { e.stopPropagation(); });
    });
    function handleHotkey(e) {
        var code = e.code || '', key = e.key || '';
        var isToggle = (e.shiftKey && (code === 'F8' || key === 'F8'))
            || (e.shiftKey && (e.ctrlKey || e.altKey) && !e.metaKey && (code === 'KeyG' || key === 'G' || key === 'g'));
        if (isToggle) {
            e.preventDefault();
            if (typeof e.stopImmediatePropagation === 'function') e.stopImmediatePropagation();
            open();
        }
    }
    if (typeof window.addEventListener === 'function') window.addEventListener('keydown', handleHotkey, true);
    else document.addEventListener('keydown', handleHotkey, true);

    document.body.appendChild(host);
    if (typeof host.showPopover === 'function') {
        host.setAttribute('popover', 'manual');
        try { host.showPopover(); } catch (_) {}
    }
}());
