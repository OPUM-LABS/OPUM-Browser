// AMP pages: the helpers mySm1/mySm2 (from the parts) and an observer that runs them on new content.
function mySm1(ele){
  if(!ele)return;
  var smps=ele.querySelectorAll("a[data-amp*='http']");
  if(smps&&(smps.length>0)){
    for(var i=0;i<smps.length;i++){
      smps[i].setAttribute('data-amp','');
    }
  }
}
function mySm2(ele){
  if(ele.tagName!='A')return;
  var dmp=ele.getAttribute('data-amp');
  if(!dmp)return;
  if(dmp.includes('http')){
    ele.setAttribute('data-amp','');
  }
}
{
  mySm1(document);
  if(!document.body||window.sb_sch)return;
  window.sb_sch=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      mySm2(e[i].target);
    }
  }),window.sb_sch.observe(document.body,{childList:!0,subtree:!0,attributeOldValue:0});
}
