// Instagram: adds a download button to videos.
function myIns(vid,art){
  if(!vid)return;
  var par=vid.parentNode.parentNode;
  if(par.parentNode){
    par=par.parentNode;
    if(par.parentNode){
      par=par.parentNode;
    }
  }
  var hasBt=false;
  for(var i2=0;i2<par.childNodes.length;i2++){
    if(par.childNodes[i2].id=='sb_btn_down'){
      hasBt=true;
      break;
    }
  }
  if(!hasBt){
    var btn=document.createElement("button");
    btn.id='sb_btn_down';
    btn.name=vid.src;
    if(art&&(!btn.name||(btn.name.indexOf('http')!=0))){
      var ref=art.querySelector("a[href*='/reel/']");
      if(ref){
        btn.name=ref.href;
      }else{
        ref=art.querySelector("a[href*='/liked_by/']");
        if(ref){
          btn.name=ref.href;
        }
      }
    }
    btn.innerHTML='↓';
    btn.onclick=function(e){
      e.stopPropagation();
      android.onSnsDet(this.name,1);
    };
    var loc=window.location.href;
    if(!btn.name||loc.startsWith('https://www.instagram.com/stories/')||loc.startsWith('https://www.instagram.com/reels/')){
      btn.style.display='none';
    }
    par.appendChild(btn);
  }
}
function mySns(ele){
  if(!ele)return;
  var elv=ele.querySelectorAll("article");
  if(elv&&(elv.length>0)){
    for(var i1=0;i1<elv.length;i1++){
      var vid=elv[i1].querySelector("video");
      myIns(vid,elv[i1]);
    }
  }else{
    elv=ele.querySelectorAll("video");
    if(elv&&(elv.length>0)){
      for(var i1=0;i1<elv.length;i1++){
        myIns(elv[i1],null);
      }
    }
  }
}
(function(){
  if(!document.getElementById('sb_btn_style')){
    var rnd=document.createElement('style');
    rnd.id='sb_btn_style';
    rnd.innerText='#sb_btn_down{position:absolute;top:10px;right:10px;width:30px;height:30px;padding:0;border:2px solid #818181;border-radius:15px;font-size:14px;text-align:center;color:white;background:black;}';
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
