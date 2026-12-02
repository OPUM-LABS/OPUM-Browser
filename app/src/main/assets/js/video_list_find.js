// Video list: the first playable video and its poster (android.onVidDe2).
function mySrc(src){
  return src&&(src.indexOf('http')==0)&&!src.includes('youtube.com');
}
(function(){
  var src=null;
  var pst=null;
  var ele=document.querySelector("video");
  if(ele){
    if(mySrc(ele.src)){
      src=ele.src;
    }else{
      var el2=ele.querySelector("source[type*='video']");
      if(el2){
        if(mySrc(el2.src)){
          src=el2.src;
        }
      }
    }
    pst=ele.poster;
  }
  android.onVidDe2(src,pst);
})();
