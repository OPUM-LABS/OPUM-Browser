// YouTube: links to videos open in a new tab.
function myBlank(ele){
  if(!ele)return false;
  var fnds=false;
  var blks=ele.querySelectorAll("a[href^='/watch'],a[href^='/shorts']");
  if(blks&&(blks.length>0)){
    for(var i=0;i<blks.length;i++){
      blks[i].target='_blank';
      fnds=true;
    }
  }
  return fnds;
}
{
  if(!myBlank(document)){
    setTimeout(myBlank,1000,document);
  }
  if(!document.body||window.sb_win_open)return;
  window.sb_win_open=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      if(myBlank(e[i].target))break;
    }
  }),window.sb_win_open.observe(document.body,{childList:!0,subtree:!0});
}
