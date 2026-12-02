// Reader: the selected range as "startId,startOffset,endId,endOffset" (android.onJsResult onPartPlay).
(function(){
  var val=null;
  var sel=window.getSelection();
  if(sel){
    var ps1=sel.anchorOffset;
    var ps2=sel.focusOffset;
    var id1=sel.anchorNode.parentNode.id;
    var id2=sel.focusNode.parentNode.id;
    val=id1+','+ps1+','+id2+','+ps2;
  }
  android.onJsResult('onPartPlay',val);
})();
