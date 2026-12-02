// Finds a playable video on the page (myVd for the video observer); android.onVidDet. hamCheck is the video_detect_ham_check line or nothing.
function mySrc(src){
  return src&&(src.indexOf('http')==0)&&!src.includes('youtube.com');
}
function myVi2(ele,win){
  if(((ele.tagName=='VIDEO')&&ele.src)||((ele.tagName=='SOURCE')&&ele.src&&ele.getAttribute('type').includes('video'))){
    if(mySrc(ele.src)){
      android.onVidDet(0);
    }
    if(win.sb_vi2){
      win.sb_vi2.disconnect();
      win.sb_vi2=null;
    }
    return true;
  }
  return false;
}
function myVd(doc,win){
  if(!doc||!win)return false;
  %%hamCheck%%var ele=doc.querySelector("video");
  if(!ele)return false;
  if(ele.src){
    if(mySrc(ele.src)){
      android.onVidDet(0);
    }
    return true;
  }
  var el2=ele.querySelector("source[type*='video']");
  if(el2&&el2.src){
    if(mySrc(el2.src)){
      android.onVidDet(0);
    }
    return true;
  }
  if(!win.sb_vi2){
    win.sb_vi2=new MutationObserver(e=>{
      for(var i=0;i<e.length;i++){
        if(myVi2(e[i].target,win))break;
      }
    }),win.sb_vi2.observe(doc,{childList:!0,subtree:!0,attributes:!0});
  }
  return true;
}
