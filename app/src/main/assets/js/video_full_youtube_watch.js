// Full-screen video on YouTube: follows the player controls overlay and the expand button (android.onVidResult onYouCon / onYouExp).
youConEle=document.querySelector("div[id='player-control-overlay']");
if(youConEle){
  youConVal=myYouCon(youConEle.className);
  android.onVidResult('onYouCon',youConVal);
  youConOsb=new MutationObserver(function(){
    var val=myYouCon(youConEle.className);
    if(val!=youConVal){
      youConVal=val;
      android.onVidResult('onYouCon',youConVal);
    }
  });
  youConOsb.observe(youConEle,{attributes:true,childList:true});
}
youExpEle=document.querySelector("player-fullscreen-top-controls");
if(youExpEle){
  youExpVal=youExpEle.style.visibility;
  android.onVidResult('onYouExp',youExpVal);
  youExpOsb=new MutationObserver(function(){
    var val=youExpEle.style.visibility;
    if(youExpVal!=val){
      youExpVal=val;
      android.onVidResult('onYouExp',youExpVal);
    }
  });
  youExpOsb.observe(youExpEle,{attributes:true,childList:true});
}
