// Removes full-page iframe overlays: runs the helpers now and on every iframe change.
(function(){
  myOvr1(document);
  if(!document.documentElement||window.sb_ovr)return;
  window.sb_ovr=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      var tgt=e[i].target;
      if((tgt.tagName=='IFRAME')&&(tgt.parentNode.tagName=='HTML'))myOvr3(tgt);
    }
  }),window.sb_ovr.observe(document.documentElement,{subtree:!0,attributes:!0});
})();
