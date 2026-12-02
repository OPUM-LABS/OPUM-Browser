// Element picker: moves the mark to the parent of the focused element.
(function(){
  if(!window.sbtouch)return;
  var act=document.activeElement;
  if(!act)return;
  var ele=act.parentNode;
  if(!ele)return;
  myAre2(ele,false);
})();
