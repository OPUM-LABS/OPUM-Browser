// Google page translation: loads the translate element and hides its banner. hideClass is a CSS selector list ending in "," (the class prefix of Google's banner divs on this page), or nothing.
var uid='1E07F158C6FA4460B352973E9693B329';
var tid='TE_'+uid;
var cid='TECB_'+uid;
var setlid=false;
function setLangId(ele,win){
  if(win.setlid)return true;
  var gts=ele.querySelectorAll("iframe[class*='skiptranslate']");
  if(!gts||(gts.length==0))return false;
  var sid=-1;
  var swd=-1;
  for(var i=0;i<gts.length;i++){
    if(gts[i].id)continue;
    var w=parseInt(gts[i].style.width,10);
    if(w>swd){
      sid=i;
      swd=w;
    }
  }
  if(sid==-1)return false;
  gts[sid].id='sbtr_lang';
  win.setlid=true;
  for(var i=0;i<gts.length;i++){
    gts[i].style.display='none';
  }
  return true;
}
function changeLang(lang){
  if(!setLangId(document,window))return;
  var gtb=document.querySelector("iframe[id='sbtr_lang']");
  if(!gtb)return;
  var gti=gtb.contentDocument.documentElement.querySelectorAll('a[href="#"]');
  if(gti&&(gti.length>0)){
    for(var i=0;i<gti.length;i++){
      var spn=gti[i].querySelector('span.text');
      if(spn&&(spn.innerText==lang)){
        gti[i].click();
        break;
      }
    }
  }
}
function showGt(){
  window.setTimeout(function(){
    window[tid].showBanner(true);
  },10);
}
function newElem(){
  // no pageLanguage: Google detects the page's language itself
  var elem=new google.translate.TranslateElement({autoDisplay:false,floatPosition:0,multilanguagePage:true});
  return elem;
}
(function(){
  if(!document.getElementById('sb_trs_style')){
    var st=document.createElement('style');
    st.id='sb_trs_style';
    st.innerText='%%hideClass%%iframe[id=":0.container"],#goog-gt-,#goog-gt-tt,.goog-te-balloon-frame{display:none !important;}body{top:0px !important;}.goog-text-highlight{background:none !important;box-shadow:none !important;}';
    document.head.appendChild(st);
  }
  if(!document.getElementById('sb_trs_script')){
    var sc=document.createElement('script');
    var ttcp=trustedTypes.createPolicy('myTtcp',{createScriptURL:(s)=>s});
    sc.id='sb_trs_script';
    sc.src=ttcp.createScriptURL('https://translate.google.com/translate_a/element.js?cb='+encodeURIComponent(cid));
    document.head.appendChild(sc);
  }
  if(!window[cid]){
    window[cid]=function(){
      window[tid]=newElem();
      showGt();
    }
  }
  if(window[tid]){
    showGt();
  }
})();
