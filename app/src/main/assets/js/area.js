// Element picker (block area / area select): touch handlers that mark the element under the finger. multi is "true;" or "false;" (several elements), toolbar the area_toolbar script or nothing.
function myClr(){
  window.sbfirst=null;
  window.sbspt=null;
  window.sbcmd=null;
  window.sbattr=null;
  var eles=window.sblist;
  window.sblist=null;
  if(eles){
    eles.forEach((ele)=>{
      ele.style.borderRadius='';
      ele.style.border='';
      ele.style.outline='';
    });
  }
}
function mySize(mw,pw,mh,ph){
  window.sbmaxw=Math.max(mw,pw);
  window.sbmaxh=Math.max(mh,ph);
}
function myPar(par,ele){
  if(!par)return false;
  if((par.tagName=='HTML')||(par.tagName=='BODY'))return false;
  if((par.style.display=='none')||(par.style.visibility=='hidden'))return false;
  var pw=par.clientWidth;
  var ph=par.clientHeight;
  var ew=ele.clientWidth;
  var eh=ele.clientHeight;
  var mw=Math.max(window.sbmaxw,ew);
  var mh=Math.max(window.sbmaxh,eh);
  if(par.childElementCount==1){
    mySize(mw,pw,mh,ph);
    return true;
  }
  if(((pw==ew)&&(ph==eh))||((pw==mw)&&(ph==mh))){
    mySize(mw,pw,mh,ph);
    return true;
  }
  if((pw!=0)&&(ph!=0)&&(pw<=mw)&&(ph<=mh)){
    mySize(mw,pw,mh,ph);
    return true;
  }
  var qar=par.parentNode;
  if(!qar)return false;
  var qw=qar.clientWidth;
  var qh=qar.clientHeight;
  if((qw!=0)&&(qh!=0)&&(qw<=mw)&&(qh<=mh)){
    mySize(mw,pw,mh,ph);
    return true;
  }
  return false;
}
function myPa2(ele){
  if(!window.sbmulti||!ele)return ele;
  window.sbmaxw=0;
  window.sbmaxh=0;
  while(myPar(ele.parentNode,ele)){
    ele=ele.parentNode;
  }
  return ele;
}
function myVis(par,ele){
  if(!par)return false;
  if(par.tagName=='HTML')return false;
  if(par.tagName=='BODY')return false;
  if(par.style.display=='none')return false;
  if(par.style.visibility=='hidden')return false;
  if(par.clientWidth!=ele.clientWidth)return false;
  if(par.clientHeight!=ele.clientHeight)return false;
  return true;
}
function myVi2(ele){
  if(window.sbmulti||!ele)return ele;
  while(myVis(ele.parentNode,ele)){
    ele=ele.parentNode;
  }
  return ele;
}
function myCld(ele,cld){
  if(!cld)return false;
  if(cld.style.display=='none')return false;
  if(cld.style.visibility=='hidden')return false;
  if(cld.clientHeight==0)return false;
  if(cld.clientWidth!=0)return false;
  return ele.clientWidth!=0;
}
function myCl2(ele){
  if(!ele)return null;
  var cld=ele.firstElementChild;
  if(myCld(ele,cld))return cld;
  return null;
}
function myCnt(cmd){
  if(!cmd)return false;
  var eles=document.querySelectorAll(cmd);
  if(!eles)return false;
  return eles.length!=0;
}
function myVal(val){
  window.sbspt=null;
  if(!val)return null;
  var p1=val.indexOf('"');
  var p2=val.indexOf("'");
  var p3=Math.min(p1,p2);
  if(p3==-1){
    p3=Math.max(p1,p2);
  }
  if((p3==-1)||(p3>=val.length))return val;
  val=val.substring(0,p3);
  if(!val)return null;
  window.sbspt='^';
  return val;
}
function myUrl(val){
  window.sbspt=null;
  if(!val)return null;
  var p1=val.indexOf('//');
  if((p1==-1)||(p1+2>=val.length))return val;
  window.sbspt='$';
  var p2=val.indexOf('/',p1+2);
  if((p2==-1)||(p2+1>=val.length))return val.substring(p1+2);
  return val.substring(p2+1);
}
function myMak(key,val){
  if(!key||!val)return null;
  if(window.sbspt){
    return '['+key+window.sbspt+'="'+val+'"]';
  }
  return '['+key+'="'+val+'"]';
}
function myMa2(ele){
  if(!ele)return null;
  var key,val;
  key='id';
  val=myVal(ele.id);
  if(val)return myMak(key,val);
  key='class';
  val=myVal(ele.className);
  if(val)return myMak(key,val);
  key='alt';
  val=myVal(ele.getAttribute(key));
  if(val)return myMak(key,val);
  key='src';
  val=myUrl(ele.getAttribute(key));
  if(val)return myMak(key,val);
  key='href';
  val=myUrl(ele.getAttribute(key));
  if(val)return myMak(key,val);
  key='style';
  val=myVal(ele.getAttribute(key));
  if(val)return myMak(key,val);
  var atts=ele.attributes;
  if(!atts||(atts.length==0))return null;
  for(var i=0;i<atts.length;i++){
    key=atts[i].nodeName;
    if(!key)continue;
    val=myVal(atts[i].nodeValue);
    if(!val)continue;
    return myMak(key,val);
  }
  return null;
}
function myAtr(ele){
  if(!ele)return null;
  var atrAll=null;
  var atts=ele.attributes;
  if(!atts||(atts.length==0))return null;
  for(var i=0;i<atts.length;i++){
    var key=atts[i].nodeName;
    if(!key)continue;
    var val=myVal(atts[i].nodeValue);
    if(!val)continue;
    var atrOne=myMak(key,val);
    if(!atrAll){
      atrAll=atrOne;
    }else{
      atrAll+=atrOne;
    }
  }
  return atrAll;
}
function myAt2(ele){
  var atr=myAtr(ele);
  if(!atr)atr='null';
  if(!window.sbattr)window.sbattr=[];
  window.sbattr.splice(0,0,atr);
}
function myTag(ele){
  if(!ele)return null;
  var tag=ele.tagName;
  if(!tag)return null;
  return tag.toLowerCase();
}
function myTa2(ele){
  if(!ele)return null;
  var cmd=myTag(ele);
  if(!cmd)return null;
  var val=myMa2(ele);
  window.sbspt=null;
  if(val)cmd+=val;
  if(myCnt(cmd))return cmd;
  return null;
}
function myCmd(ele){
  if(!ele)return -1;
  var cmd=myTa2(ele);
  if(!cmd)return -1;
  var ret=0;
  if(cmd.includes('[')){
    ret=1;
  }
  if(window.sbcmd){
    var cm2=cmd+'>'+window.sbcmd;
    if(myCnt(cm2)){
      cmd=cm2;
    }
  }
  window.sbcmd=cmd;
  myAt2(ele);
  return ret;
}
function myCm2(ele){
  if(!ele)return null;
  while(myCmd(ele)==0){
    ele=ele.parentNode;
  }
  return window.sbcmd;
}
function myDraw(cmd){
  if(!cmd)return;
  var eles=document.querySelectorAll(cmd);
  if(!eles||(eles.length==0))return;
  window.sblist=[];
  for(var i=0;i<eles.length;i++){
    var ele=myVi2(eles[i]);
    ele.style.borderRadius='4px';
    ele.style.border='2px solid red';
    ele.style.outline='2px solid red';
    window.sblist.push(ele);
  }
}
function myArea(ele){
  myClr();
  myDraw(myCm2(ele));
}
function myAre2(ele,chkCld){
  window.sblast=ele;
  window.sbchkc=chkCld;
  if(chkCld){
    var cld=myCl2(ele);
    if(cld){
      myArea(cld);
      return;
    }
  }
  myArea(myPa2(ele));
}
function myTc1(evt){
  window.sbtouch=false;
  if(!evt)return;
  evt.preventDefault();
  var tch=evt.touches[0]||evt.changedTouches[0];
  if(!tch)return;
  window.sbtcx=tch.pageX;
  window.sbtcy=tch.pageY;
}
function myTc2(evt){
  window.sbtouch=false;
  if(!evt)return;
  evt.preventDefault();
  var tch=evt.touches[0]||evt.changedTouches[0];
  if(!tch)return;
  if((Math.abs(window.sbtcx-tch.pageX)<10)&&(Math.abs(window.sbtcy-tch.pageY)<10))return;
  window.sbtcx=0;
  window.sbtcy=0;
}
function myTc3(evt){
  window.sbtouch=false;
  if(!evt)return;
  evt.preventDefault();
  var ele=evt.target||evt.srcElement;
  if(!ele)return;
  var tch=evt.touches[0]||evt.changedTouches[0];
  if(tch){
    if(Math.abs(window.sbtcx-tch.pageX)>10)return;
    if(Math.abs(window.sbtcy-tch.pageY)>10)return;
  }
  myAre2(ele,true);
}
(function(){
  window.sblast=null;
  window.sbchkc=false;
  document.addEventListener('touchstart',myTc1,false);
  document.addEventListener('touchmove',myTc2,false);
  document.addEventListener('touchend',myTc3,false);
  window.sbmulti=%%multi%%%%toolbar%%
})();
