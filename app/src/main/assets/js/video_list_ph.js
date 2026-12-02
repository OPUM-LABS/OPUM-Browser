// Video list, one video site: the script holding the media definitions (android.onVidDe3 kind 1).
(function(){
  var htm=null;
  var eles=document.querySelectorAll("div[id='mobileContainer']>script[type='text/javascript']");
  if(eles&&(eles.length>0)){
    for(var i=0;i<eles.length;i++){
      var val=eles[i].innerHTML;
      if(val&&val.includes('mediaDefinitions')){
        htm=val;
        break;
      }
    }
  }
  android.onVidDe3(htm,1);
})();
