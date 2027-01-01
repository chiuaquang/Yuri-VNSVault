"use strict";
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const source = fs.readFileSync("src/main/assets/mv-error-log.js", "utf8");
function fixture(id, preexisting) {
    let printer = preexisting ? {children: []} : null, reports = [], observers = [];
    class MutationObserver {
        constructor(callback) { this.callback = callback; observers.push(this); }
        observe(target, options) { this.target = target; this.options = options; this.active = true; }
        disconnect() { this.active = false; }
    }
    const documentElement = {}, window = {}, context = vm.createContext({
        window, MutationObserver, document: {documentElement, getElementById(name) {return name === id ? printer : null;}},
        console: {error(msg) {reports.push(msg);}}
    });
    vm.runInContext(source, context);
    if (!preexisting) {
        printer = {children: []};
        observers[0].callback();
    }
    assert.equal(observers[0].active, false, "unregister document-wide observer once printer found");
    assert.equal(observers[1].target, printer);
    const node=(textContent,tagName="DIV")=>({textContent,tagName});
    printer.children = [node("ReferenceError", "FONT"), node("", "BR"), node("Textsize is not defined", "FONT")];
    observers[1].callback(); observers[1].callback();
    assert.deepEqual(reports, ["[Yuri MV/MZ error screen] ReferenceError: Textsize is not defined"]);
    printer.children = [node("TypeError"),node("secret game text and API key")];
    observers[1].callback();
    assert.equal(reports[1], "[Yuri MV/MZ error screen] TypeError: ");
    printer.children = [node("Error"),node("Uncaught ReferenceError: require is not defined"),node("private game text")];
    observers[1].callback(); observers[1].callback();
    assert.equal(reports[2], "[Yuri MV/MZ error screen] ReferenceError: require is not defined");
    assert.equal(reports.length, 3, "custom printer missing NW.js API logged once");
    printer.children = [node("Error"),node("Uncaught ReferenceError: require is not defined; private game text")];
    observers[1].callback();
    assert.equal(reports[3], "[Yuri MV/MZ error screen] Error: ", "reject non-exact exception detail");
    vm.runInContext(source, context);
    assert.equal(observers.length, 2, "duplicate injections do not add another observer");
}
fixture("ErrorPrinter",false);
fixture("errorPrinter",true);
console.log("PASS stock MV and MZ error printers, no crash required; no raw dialog or duplicate observer.");
