// Picture-in-picture YouTube player: reports play / pause of the video in the ytplayer frame (android.onYouPaused) and whether one was found (android.onYouLoaded).
(function(){
  var val=0;
  var ele=document.querySelector("iframe[id='ytplayer']");
  if(ele){
    ele=ele.contentDocument.querySelector('video');
  }
  if(ele){
    function myYouPlay(evt){
      android.onYouPaused('0');
    }
    function myYouPause(evt){
      android.onYouPaused('1');
    }
    ele.addEventListener('playing',myYouPlay);
    ele.addEventListener('pause',myYouPause);
    val=1;
  }
  android.onYouLoaded(val);
})();
