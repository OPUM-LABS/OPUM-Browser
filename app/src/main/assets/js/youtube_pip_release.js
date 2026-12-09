// Ends youtube_pip_hold: YouTube may leave full screen and pause again, and shows its control overlay.
(function(){
  if(document.__opumExit){
    document.exitFullscreen=document.__opumExit;
    delete document.__opumExit;
  }
  if(document.__opumKeep){
    document.__opumKeepVideo.removeEventListener('pause',document.__opumKeep);
    delete document.__opumKeep;
    delete document.__opumKeepVideo;
  }
  var s=document.getElementById('opum-pip-style');
  if(s){s.remove();}
})();
