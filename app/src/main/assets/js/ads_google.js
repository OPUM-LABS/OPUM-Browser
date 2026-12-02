// Hides Google ad slots named in the page scripts (googletag.defineSlot) and reports them (myFndTag).
{
  var eles=document.querySelectorAll('script');
  if(eles&&(eles.length>0)){
    var cmd=null;
    for(var i=0;i<eles.length;i++){
      var txt=eles[i].innerText;
      if(!txt)continue;
      var p1=txt.indexOf('googletag.defineSlot(');
      if(p1==-1)continue;
      var p2=txt.indexOf(')',p1+21);
      if(p2==-1)continue;
      var p3=txt.lastIndexOf("'",p2);
      var p4=txt.lastIndexOf('"',p2);
      if(p3==p4)continue;
      var p6;
      var fnd;
      if(p3>p4){
        p6=p3;
        fnd="'";
      }else{
        p6=p4;
        fnd='"';
      }
      var p5=txt.lastIndexOf(fnd,p6-1);
      if(p5==-1)continue;
      var ads=txt.substring(p5+1,p6);
      if(!ads||ads.includes('div-gpt-ad'))continue;
      myFndTag('i',ads);
      ads='[id*="'+ads+'"]';
      if(!cmd){
        cmd=ads;
      }else{
        cmd+=','+ads;
      }
    }
    if(cmd){
      if(document.head){
        var stl=document.createElement('style');
        stl.innerText=cmd+'{display:none !important;}';
        document.head.appendChild(stl);
      }
      eles=document.querySelectorAll(cmd);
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
  }
}
