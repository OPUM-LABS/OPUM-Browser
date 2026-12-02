// Video list, GIF pages: the gif and its jpg/mp4/webm versions joined by !@! (android.onVidDe3 kind 2).
(function(){
  var htm=null;
  var eles=document.querySelectorAll("div[id='js-gifWebMWrapper'][data-gif^='http']");
  if(eles&&(eles.length>0)){
    for(var i=0;i<eles.length;i++){
      var ele=eles[i];
      var val=ele.dataset.gif;
      if(!val)continue;
      if(ele.dataset.jpg)val+='!@!'+ele.dataset.jpg;
      if(ele.dataset.mp4)val+='!@!'+ele.dataset.mp4;
      if(ele.dataset.webm)val+='!@!'+ele.dataset.webm;
      htm=val;
      break;
    }
  }
  android.onVidDe3(htm,2);
})();
