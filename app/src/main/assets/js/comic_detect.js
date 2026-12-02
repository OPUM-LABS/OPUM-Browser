// Comic pages: tells the app (android.onComicDet with kind) once the page element selector appears; captchaCheck stops early on a captcha page or is nothing.
function myComic(doc){
  if(!doc)return false;
  var ele=doc.querySelector("%%selector%%");
  if(!ele)return false;
  %%captchaCheck%%android.onComicDet(%%kind%%);
  return true;
}
(function(){
  if(myComic(document))return;
  if(!document.documentElement||window.sb_comic_osv)return;
  window.sb_comic_osv=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      var tgt=e[i].target;
      if(myComic(tgt)){
        if(window.sb_comic_osv){
          window.sb_comic_osv.disconnect();
          window.sb_comic_osv=null;
        }
        break;
      }
      if(tgt.tagName=='BODY')break;
    }
  }),window.sb_comic_osv.observe(document.documentElement,{childList:!0,subtree:!0});
})();
