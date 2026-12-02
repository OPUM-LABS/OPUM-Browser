// OnlyFans: adds a download button (label download) to videos.
function mySns(ele){
  if(!ele)return;
  var elv=ele.querySelectorAll("video,iframe");
  if(elv&&(elv.length>0)){
    for(var i1=0;i1<elv.length;i1++){
      var vid=elv[i1];
      var src=vid.src;
      if(!src||(src.indexOf('http')!=0)||src.includes('youtube.com'))continue;
      var par=vid.parentNode.parentNode.parentNode.parentNode.parentNode;
      var hasBt=false;
      for(var i2=0;i2<par.childNodes.length;i2++){
        var bid=par.childNodes[i2].id;
        if(bid=='sb_btn_down'){
          hasBt=true;
          break;
        }
      }
      if(!hasBt){
        var btn=document.createElement("button");
        btn.id='sb_btn_down';
        if(vid.tagName=='IFRAME'){
          btn.name=src;
          btn.label='iframe';
        }else{
          btn.name=vid.innerHTML;
          btn.label=vid.poster;
          android.onFansDet(btn.name,btn.label,0);
        }
        btn.innerHTML='%%download%%';
        btn.onclick=function(e){
          e.stopPropagation();
          android.onFansDet(this.name,this.label,1);
        };
        par.appendChild(btn);
      }
    }
  }
}
(function(){
  if(!document.getElementById('sb_btn_style')){
    var rnd=document.createElement('style');
    rnd.id='sb_btn_style';
    rnd.innerText='#sb_btn_down{display:block;margin:8px auto;width:90%;height:30px;border:none;border-radius:15px;font-size:14px;text-align:center;color:white;background:#1DA1F2;}';
    document.head.appendChild(rnd);
  }
  mySns(document);
  if(!document.body||window.sb_sns)return;
  window.sb_sns=new MutationObserver(e=>{
    for(var i=0;i<e.length;i++){
      var tgt=e[i].target;
      mySns(tgt);
      if(tgt.tagName=='BODY')break;
    }
  }),window.sb_sns.observe(document.body,{childList:!0,subtree:!0});
})();
