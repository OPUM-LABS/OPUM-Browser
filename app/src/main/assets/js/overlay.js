// Removes full-page iframe overlays (z-index over 900, not captchas): the helpers.
function myOvr1(doc){
  if(!doc)return;
  var cnt=0;
  while((cnt<5)&&myOvr2(doc)){
    cnt++;
  }
}
function myOvr2(doc){
  if(!doc)return false;
  var find=false;
  var etm=doc.querySelector("html");
  if(etm&&(etm.childNodes.length>0)){
    for(var i=0;i<etm.childNodes.length;i++){
      if(etm.childNodes[i].tagName=='IFRAME'){
        if(myOvr3(etm.childNodes[i])){
          find=true;
        }
      }
    }
  }
  return find;
}
function myOvr3(ifm){
  if(ifm&&(Math.abs(ifm.style.zIndex)>900)&&(!ifm.parentNode.innerHTML.includes('captcha'))){
    ifm.parentNode.removeChild(ifm);
    return true;
  }
  return false;
}
