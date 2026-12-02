// Full-screen video: finds the video, reports play / pause / seek / duration to the app (android.onVidResult, onVidFound). youVars and youWatch hold the YouTube parts or nothing; loop is true or false; resume restarts a paused YouTube video or nothing.
var vdEle=null;
var vdSeek=false;
var vdTgt=-1;
%%youVars%%function myVidPlaying(){
  android.onVidResult('onVidPaused',0);
}
function myVidPaused(){
  android.onVidResult('onVidPaused',1);
}
function myVidSeeking(){
  vdSeek=true;
  android.onVidResult('onVidSeek',1);
}
function myVidSeeked(){
  vdSeek=false;
  vdTgt=-1;
  android.onVidResult('onVidSeek',0);
}
function myVidPlay(){
  if(vdEle){
    vdEle.play();
  }
}
function myChkPlay(){
  if(vdEle){
    if(vdEle.paused){
      vdEle.play();
    }
  }
}
function myVidPause(){
  if(vdEle){
    vdEle.pause();
  }
}
function myVidToggle(){
  if(vdEle){
    if(vdEle.paused){
      vdEle.play();
    }else{
      vdEle.pause();
    }
  }
}
function myVidDur(){
  if(vdEle){
    var val=vdEle.duration;
    if(val){
      vdEle.removeEventListener('timeupdate',myVidDur);
      android.onVidResult('onVidDur',val);
    }
  }
}
function myVidPos(){
  var val='undefined';
  if(vdEle){
    val=vdEle.currentTime;
  }
  android.onVidResult('onVidPos',val);
}
function myVidTime(){
  var val='undefined';
  var va2='undefined';
  if(vdEle){
    val=vdEle.duration;
    va2=vdEle.currentTime;
  }
  android.onVidTime(val,va2);
}
function myVidSkip(d){
  if(!vdEle)return;
  var base=(vdSeek&&vdTgt>=0)?vdTgt:vdEle.currentTime;
  var t=base+d;
  if(t<0){
    t=0;
  }
  if(vdEle.duration&&t>vdEle.duration){
    t=vdEle.duration;
  }
  vdTgt=t;
  vdEle.currentTime=t;
}
function myVidFrwd(){
  myVidSkip(-10);
}
function myVidFfwd(){
  myVidSkip(10);
}
function myVidSeekPos(time){
  if(vdEle&&!vdSeek){
    vdEle.currentTime=time;
  }
}
function myVidLoop(loop){
  if(vdEle){
    vdEle.loop=loop;
  }
}
function myVidRate(){
  var val=1;
  if(vdEle){
    val=vdEle.playbackRate;
  }
  android.onVidResult('onVidRate',val);
}
function myVidRat2(rate){
  var val=0;
  if(vdEle){
    vdEle.playbackRate=rate;
    val=rate;
  }
  android.onVidResult('onVidRat2',val);
}
function myVidSize(){
  var val=0;
  if(vdEle){
    var vst=vdEle.style;
    val=vst.width+'/'+vst.height;
  }
  android.onVidResult('onVidSize',val);
}
(function(){
  if(vdEle)return;
  var eles=document.querySelectorAll("video");
  if(eles&&(eles.length>0)){
    if(eles.length==1){
      vdEle=eles[0];
    }else{
      for(var i=0;i<eles.length;i++){
        if(!eles[i].paused&&eles[i].duration){
          vdEle=eles[i];
          break;
        }
      }
      if(!vdEle){
        vdEle=eles[0];
      }
    }
  }
  if(!vdEle){
    eles=document.querySelectorAll("source[type*='video']");
    if(eles&&(eles.length>0)){
      if(eles.length==1){
        vdEle=eles[0].parentNode;
      }else{
        for(var i=0;i<eles.length;i++){
          if(!eles[i].parentNode.paused&&eles[i].parentNode.duration){
            vdEle=eles[i].parentNode;
            break;
          }
        }
        if(!vdEle){
          vdEle=eles[0].parentNode;
        }
      }
    }
  }
  if(!vdEle){
    android.onVidFound(false,false,null);
    return;
  }
  vdEle.addEventListener('playing',myVidPlaying);
  vdEle.addEventListener('pause',myVidPaused);
  vdEle.addEventListener('seeking',myVidSeeking);
  vdEle.addEventListener('seeked',myVidSeeked);
  %%youWatch%%var psd=vdEle.paused;
  var dur=vdEle.duration;
  if(!dur){
    vdEle.addEventListener('timeupdate',myVidDur);
  }
  android.onVidFound(true,psd,dur);
  vdEle.loop=%%loop%%;
  %%resume%%
})();
