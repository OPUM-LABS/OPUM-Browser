// Google page translation: watches the translate frame and reports the prompt / finished language (android.onObserDet).
function myF1(ele){
  var gtb=ele.querySelector('iframe[id=":0.container"]');
  if(gtb){
    var gte=gtb.contentDocument.documentElement;
    if(gte&&gte.innerHTML){
      android.onObserDet(null,0);
      return gte;
    }
  }
  return null;
}
function myPs1(ele,win){
  var gtv=ele.querySelector("tr[id*='promptSection']");
  if(gtv){
    myPs4(ele,win);
    if(myPs3(gtv))return true;
  }
  return false;
}
function myPs2(ele,win){
  if(ele.id.includes('promptSection')){
    myPs4(ele,win);
    if(myPs3(ele))return true;
  }
  return false;
}
function myPs3(ele){
  var gtt=ele.querySelector("span[id*='promptTargetLang']");
  if(gtt&&(gtt.innerText.length>0)){
    android.onObserDet(gtt.innerText,1);
    return true;
  }
  return false;
}
function myPs4(ele,win){
  if(!win.sb_ps){
    win.sb_ps=new MutationObserver(e=>{
      for(var i=0;i<e.length;i++){
        if(myPs3(e[i].target))break;
        if(myPs3(e[i].target.parentNode))break;
      }
    }),win.sb_ps.observe(ele,{childList:!0,subtree:!0});
  }
}
function myFs1(ele,win){
  var gtv=ele.querySelector("tr[id*='finishSection']");
  if(gtv){
    myFs4(ele,win);
    if(myFs3(gtv))return true;
  }
  return false;
}
function myFs2(ele,win){
  if(ele.id.includes('finishSection')){
    myFs4(ele,win);
    if(myFs3(ele))return true;
  }
  return false;
}
function myFs3(ele){
  var gtt=ele.querySelector("span[id*='finishTargetLang']");
  if(gtt&&(gtt.innerText.length>0)){
    android.onObserDet(gtt.innerText,2);
    return true;
  }
  return false;
}
function myFs4(ele,win){
  if(!win.sb_fs){
    win.sb_fs=new MutationObserver(e=>{
      for(var i=0;i<e.length;i++){
        if(myFs3(e[i].target))break;
        if(myFs3(e[i].target.parentNode))break;
      }
    }),win.sb_fs.observe(ele,{childList:!0,subtree:!0,attributeOldValue:0});
  }
}
function myF5(ele,win){
  if(!win.sb_tr2){
    win.sb_tr2=new MutationObserver(e=>{
      for(var i=0;i<e.length;i++){
        if(myPs1(e[i].target,win))break;
        if(myPs2(e[i].target.parentNode,win))break;
        if(myFs1(e[i].target,win))break;
        if(myFs2(e[i].target.parentNode,win))break;
      }
    }),win.sb_tr2.observe(ele,{childList:!0,subtree:!0});
  }
}
function myF6(ele,win){
  if(!ele||!win)return false;
  var gte=myF1(ele);
  if(!gte)return false;
  myPs1(gte,win);
  myFs1(gte,win);
  myF5(gte,win);
  return true;
}
(function(){
  if(myF6(document,window))return;
  if(!document.body||window.sb_tr1)return;
  window.sb_tr1=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      var tgt=e[i].target;
      if(tgt.tagName=='BODY'){
        if(myF6(tgt,window)){
          if(window.sb_tr1){
            window.sb_tr1.disconnect();
            window.sb_tr1=null;
          }
        }
        break;
      }
    }
  }),window.sb_tr1.observe(document.body,{childList:!0,subtree:!0});
})();
