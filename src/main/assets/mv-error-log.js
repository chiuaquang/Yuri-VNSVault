// Observe the stock MV/MZ error printer without altering the engine,
// replacing callbacks, preventing errors, or touching any game data.
(function () {
    "use strict";
    if (window.__YuriRpgErrorObserver || typeof MutationObserver !== "function") return;
    window.__YuriRpgErrorObserver = true;
    var previous = "", watched = null, printerObserver = null;
    var errorName = /^(?:ReferenceError|TypeError|SyntaxError|RangeError|URIError|EvalError|Error|Loading Error)$/;
    function record() {
        if (!watched) return;
        var children = Array.prototype.filter.call(watched.children || [], function (el) {
            return el.tagName !== "BR" && String(el.textContent || "").trim();
        });
        if (children.length < 2) return;
        var name = String(children[0].textContent || "").trim();
        if (!errorName.test(name)) return;
        // Only the missing variable name is needed for ReferenceError.
        // No raw error dialog or game content is forwarded.
        var detail = String(children[1].textContent || "").trim(), safe = "";
        // Some game-specific printers label an uncaught exception as "Error"
        // and put the complete exception name in the next element. Recognize
        // only the exact missing-identifier form; never forward dialog text.
        if (name === "Error") {
            var wrapped = /^(?:Uncaught )?ReferenceError: ([A-Za-z_$][A-Za-z0-9_$]{0,63}) is not defined\.?$/.exec(detail);
            if (wrapped) {
                name = "ReferenceError";
                safe = wrapped[1] + " is not defined";
            }
        } else if (name === "ReferenceError") {
            var match = /^([A-Za-z_$][A-Za-z0-9_$]{0,63}) is not defined\.?$/.exec(detail);
            if (match) safe = match[1] + " is not defined";
        }
        var value = name + ": " + safe;
        if (previous !== value) {
            previous = value;
            console.error("[Yuri MV/MZ error screen] " + value);
        }
    }
    function findPrinter() {
        var printer = document.getElementById("ErrorPrinter") || document.getElementById("errorPrinter");
        if (!printer || printer === watched) return;
        watched = printer;
        if (printerObserver) printerObserver.disconnect();
        printerObserver = new MutationObserver(record);
        printerObserver.observe(printer, {childList: true, characterData: true, subtree: true});
        record();
        // Stock MV/MZ keep this printer for the whole session.
        discovery.disconnect();
    }
    var discovery = new MutationObserver(findPrinter);
    if (document.documentElement) {
        discovery.observe(document.documentElement, {childList: true, subtree: true});
        findPrinter();
    }
}());
