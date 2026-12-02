// Google News: the largest data script on the page (android.onLoadData).
(function(){
  var dsl=null;
  var sds=document.querySelectorAll("script[class*='ds:']");
  if(sds&&(sds.length>0)){
    for(var i=0;i<sds.length;i++){
      var sde=sds[i].innerText;
      if(sde&&sde.includes('http')){
        if(!dsl||(sde.length>dsl.length)){
          dsl=sde;
        }
      }
    }
  }
  android.onLoadData(dsl);
})();
