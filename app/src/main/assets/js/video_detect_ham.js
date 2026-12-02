// Video detection on native-app hosts: reads the banner tag from the page data (myHamTag, myHamUr2).
function myHamTag(html,len){
  var p1=html.indexOf('"bannerPrefix"');
  if((p1<=0)||(p1+14>=len))return null;
  p1+=14;
  var p2=html.indexOf('"',p1);
  if((p2<=p1)||(p2+1>=len))return null;
  p2+=1;
  var p3=html.indexOf('"',p2);
  if((p3<=p2)||(p3>=len))return null;
  return html.substring(p2,p3);
}
function myHamUr2(html){
  if(!html)return false;
  var len=html.length;
  if(len==0)return false;
  if(!window.sbhtag){
    window.sbhtag=myHamTag(html,len);
    if(window.sbhtag){
      android.onHamTag(window.sbhtag);
    }
  }
  return window.sbhtag?true:false;
}
