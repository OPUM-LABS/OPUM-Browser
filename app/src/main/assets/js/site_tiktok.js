// TikTok: adds a download button to videos.
function mySns(ele){
  if(!ele)return false;
  var elv=ele.querySelectorAll("video");
  if(elv&&(elv.length>0)){
    for(var i1=0;i1<elv.length;i1++){
      if(!elv[i1].paused){
        android.onSnsDet(elv[i1].src,4);
        return true;
      }
    }
  }
  return false;
}
(function(){
  mySns(document);
  if(!document.body||window.sb_sns)return;
  window.sb_sns=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      var tgt=e[i].target;
      if(mySns(tgt))break;
      if(tgt.tagName=='BODY')break;
    }
  }),window.sb_sns.observe(document.body,{childList:!0,subtree:!0});
})();
