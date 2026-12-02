// Facebook: adds a download button to videos.
function mySns(ele){
  if(!ele)return;
  elv=ele.querySelectorAll("div[data-type='video']");
  if(elv&&(elv.length>0)){
    for(var i1=0;i1<elv.length;i1++){
      var par=elv[i1];
      var hasBt=false;
      for(var i2=0;i2<par.childNodes.length;i2++){
        var bid=par.childNodes[i2].id;
        if(bid=='sb_btn_dn1'){
          hasBt=true;
          break;
        }
      }
      if(!hasBt){
        var btn=document.createElement("button");
        btn.id='sb_btn_dn1';
        btn.name=elv[i1].dataset.extra;
        btn.innerHTML='↓';
        if(!btn.name.includes('dash_manifest')&&!btn.name.includes('dashManifest')){
          btn.name=elv[i1].dataset.videoUrl;
        }
        if(window.location.href.startsWith('https://m.facebook.com/reel')){
          btn.style.top='10px';
          btn.style.right='0';
          btn.style.width='0';
          btn.style.height='0';
          btn.style.border='none';
          btn.innerHTML=null;
        }
        btn.onclick=function(e){
          e.stopPropagation();
          android.onSnsDet(this.name,0);
        };
        par.appendChild(btn);
        if(btn.name&&btn.name.includes('player_suborigin":"discover')){
          btn.style.display='none';
        }
      }
    }
  }
}
(function(){
  if(!document.getElementById('sb_btn_st1')){
    var st1=document.createElement('style');
    st1.id='sb_btn_st1';
    st1.innerText='#sb_btn_dn1{position:absolute;top:10px;right:10px;width:30px;height:30px;padding:0;border:2px solid #818181;border-radius:15px;font-size:14px;text-align:center;color:white;background:black;}';
    document.head.appendChild(st1);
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
