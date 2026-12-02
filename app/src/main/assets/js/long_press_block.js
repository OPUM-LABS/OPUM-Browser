// Long press on a page element (no text selected): hands the HTML of the pressed element to the app (android.onLongPars2) and keeps it in window.sbfirst.
(function(){
  var ele=window.sblong;
  window.sblong=null;
  window.sbfirst=null;
  var sel=window.getSelection();
  if(sel&&sel.toString())return;
  if(!ele||(ele.tagName=='HTML')||(ele.tagName=='BODY'))return;
  var fsel=ele;
  if(!ele.innerHTML){
    ele=ele.parentNode;
  }
  if(!ele||(ele.tagName=='HTML')||(ele.tagName=='BODY'))return;
  window.sbfirst=fsel;
  android.onLongPars2(ele.innerHTML);
})();
