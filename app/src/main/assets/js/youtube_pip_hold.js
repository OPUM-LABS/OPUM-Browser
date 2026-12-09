// Picture-in-picture of a YouTube full-screen video. As the window shrinks YouTube leaves full screen (which would end
// PiP at once) and pauses the video. While the window is small: document.exitFullscreen does nothing, YouTube's own
// control overlay is hidden, the video fills the window (YouTube shrinks it to its page size), and a pause is undone unless it came from the PiP window's button (window.__opumPauseOk)
// or the video ended. youtube_pip_release undoes all of it.
(function(){
  if(!document.__opumExit){
    document.__opumExit=document.exitFullscreen;
    document.exitFullscreen=function(){return Promise.resolve();};
  }
  if(!document.getElementById('opum-pip-style')){
    var s=document.createElement('style');
    s.id='opum-pip-style';
    s.textContent="#player-control-overlay{display:none!important;}"+
      ":fullscreen video{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;"+
      "object-fit:contain!important;transform:none!important;margin:0!important;z-index:2147483647!important;background:#000!important;}";
    (document.head||document.documentElement).appendChild(s);
  }
  var v=document.querySelector('video');
  if(v&&!document.__opumKeep){
    document.__opumKeep=function(){
      if(!document.__opumExit||v.ended){return;}
      if(window.__opumPauseOk&&Date.now()-window.__opumPauseOk<2000){return;}
      v.play();
    };
    document.__opumKeepVideo=v;
    v.addEventListener('pause',document.__opumKeep);
  }
})();
