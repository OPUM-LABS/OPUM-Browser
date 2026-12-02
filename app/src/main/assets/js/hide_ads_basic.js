// Hides and removes common ad slots (adsbygoogle, div-gpt-ad, amp-ad).
(function(){
  if(document.head){
    var ele=document.createElement('style');
    ele.id='sb_cln_style';
    ele.innerText='ins[class*="adsbygoogle"],ins[class*="adsbyadop"],[id*="div-gpt-ad"],amp-ad{display:none !important;}';
    document.head.appendChild(ele);
  }
  {
    var eles=document.querySelectorAll('ins[class*="adsbygoogle"],ins[class*="adsbyadop"],[id*="div-gpt-ad"],amp-ad');
    if(eles&&(eles.length>0)){
      for(var i=0;i<eles.length;i++){
        var ele=eles[i];
        var par=ele.parentNode;
        if(par){
          par.removeChild(ele);
        }else{
          ele.style.display='none';
        }
      }
    }
  }
})();
