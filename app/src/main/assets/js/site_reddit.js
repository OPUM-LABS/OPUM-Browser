// Reddit: adds a download button to videos.
function myButton(ele,type){
  var bst=(type==0||type==3)?'sb_btn_dn1':'sb_btn_dn2';
  for(var i1=0;i1<ele.length;i1++){
    var par=ele[i1].parentNode;
    var hasBt=false;
    for(var i2=0;i2<par.childNodes.length;i2++){
      var bid=par.childNodes[i2].id;
      if(bid==bst){
        hasBt=true;
        break;
      }
    }
    if(!hasBt){
      var btn=document.createElement("button");
      btn.id=bst;
      btn.name=(type==2||type==3)?par.innerHTML:ele[i1].innerHTML;
      btn.innerHTML='↓';
      btn.onclick=function(e){
        e.stopPropagation();
        android.onSnsDet(this.name,3);
      };
      par.appendChild(btn);
    }
  }
}
function mySns(ele){
  if(!ele)return;
  var el1=ele.querySelectorAll("video");
  if(el1&&(el1.length>0)){
    myButton(el1,0);
  }
  var el2=ele.querySelectorAll("shreddit-player,shreddit-player-2");
  if(el2&&(el2.length>0)){
    myButton(el2,1);
  }
  var el3=ele.querySelectorAll("shreddit-embed");
  if(el3&&(el3.length>0)){
    myButton(el3,2);
  }
  var el4=ele.querySelectorAll("amp-iframe");
  if(el4&&(el4.length>0)){
    myButton(el4,3);
  }
}
(function(){
  if(!document.getElementById('sb_btn_st1')){
    var st1=document.createElement('style');
    st1.id='sb_btn_st1';
    st1.innerText='#sb_btn_dn1{float:right;margin-top:13px;margin-right:10px;margin-left:10px;width:30px;height:30px;padding:0;border:none;border-radius:15px;font-size:14px;text-align:center;color:white;background:#3477CC;}';
    document.head.appendChild(st1);
  }
  if(!document.getElementById('sb_btn_st2')){
    var st2=document.createElement('style');
    st2.id='sb_btn_st2';
    st2.innerText='#sb_btn_dn2{position:absolute;top:10%;right:10px;width:30px;height:30px;padding:0;border:2px solid #818181;border-radius:15px;font-size:14px;text-align:center;color:white;background:black;}';
    document.head.appendChild(st2);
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
