(function(){
  if(window.__LXAutoTranslation) return;
  window.__LXAutoTranslation=true;
  function codes(s){return String(s).match(/\\[A-Za-z]+(?:\[[^\]]*\])?|\\[{}.!|^><$]|\[[A-Za-z_][^\]]*\]|\{\/?[A-Za-z][^}]*\}|%[sdif]/g)||[];}
  var captured={};
  function capture(t){if(typeof t!=="string"||!t.trim()||captured[t]||t.length>4096||!window.__TSUMIGEYA_TOKEN__)return;captured[t]=true;fetch("/__lx__/capture",{method:"POST",headers:{"Content-Type":"application/json","X-Tsumigeya-Token":window.__TSUMIGEYA_TOKEN__},body:JSON.stringify({text:t})}).catch(function(){});}
  function tr(t){capture(t);if(!window.__LXTranslateEnabled||typeof t!=="string")return t;var d=window.__LXDictionary||{};if(!Object.prototype.hasOwnProperty.call(d,t)||typeof d[t]!=="string"||JSON.stringify(codes(t))!==JSON.stringify(codes(d[t])))return t;return window.__LXMode==="bilingual"?t+"\n"+d[t]:d[t];}
  function hook(){if(!window.Game_Message)return false;var p=Game_Message.prototype;if(p.__LXHook)return true;p.__LXHook=true;
    var add=p.add;p.add=function(t){return add.call(this,tr(t));};
    var choices=p.setChoices;if(choices)p.setChoices=function(a,d,c){return choices.call(this,a.map(tr),d,c);};
    var speaker=p.setSpeakerName;if(speaker)p.setSpeakerName=function(n){return speaker.call(this,tr(n));};
    return true;
  }
  if(!hook()){var timer=setInterval(function(){if(hook())clearInterval(timer);},30);setTimeout(function(){clearInterval(timer);},30000);}
})();
