// Bold text: a style tag that makes page text bold (icons excluded).
if(document.head&&!document.getElementById('sb_bold_style')){
  var ele=document.createElement('style');
  ele.id='sb_bold_style';
  ele.innerText='body,body *:not([class*="icon"]):not([class^="fa"]):not(ion-icon){font-weight:bold !important;}';
  document.head.appendChild(ele);
}
