/* Resume game-created Web Audio contexts on genuine input and foreground return.
   Don't change the game's mixer, sound files, or user-selected volume. */
(function () {
  'use strict';
  if (window.__YuriAudio) return;
  var contexts = [];
  function wrap(key) {
    var Original = window[key];
    if (typeof Original !== 'function') return;
    try {
      var Wrapped = function () {
        var ctx = Reflect.construct(Original, Array.prototype.slice.call(arguments), new.target || Original);
        if (contexts.indexOf(ctx) < 0) contexts.push(ctx);
        return ctx;
      };
      Wrapped.prototype = Original.prototype;
      Object.setPrototypeOf(Wrapped, Original);
      window[key] = Wrapped;
    } catch (_) {}
  }
  wrap('AudioContext');
  wrap('webkitAudioContext');
  function resume() {
    if (document.hidden) return;
    var candidates = contexts.slice();
    try {
      if (window.WebAudio && WebAudio._context && candidates.indexOf(WebAudio._context) < 0)
        candidates.push(WebAudio._context);
    } catch (_) {}
    candidates.forEach(function (ctx) {
      if (ctx && (ctx.state === 'suspended' || ctx.state === 'interrupted')) {
        try { var p = ctx.resume(); if (p && p.catch) p.catch(function () {}); } catch (_) {}
      }
    });
  }
  ['pointerdown', 'touchend', 'keydown', 'click'].forEach(function (name) {
    document.addEventListener(name, resume, {capture: true, passive: true});
  });
  document.addEventListener('visibilitychange', resume);
  window.addEventListener('focus', resume);
  window.__YuriAudio = {resume: resume, states: function () {
    return contexts.map(function (c) {return c.state;});
  }};
}());
