// Reader, translated page: the selected range as read_selection, offsets counted in the original paragraph.
(function(){
  var val=null;
  var sel=window.getSelection();
  if(sel){
    var ps1=sel.anchorOffset;
    var ps2=sel.focusOffset;
    var id1=sel.anchorNode.parentNode.id;
    if(!id1){
      var pn1=sel.anchorNode.parentNode.parentNode.parentNode;
      id1=pn1.id;
      var pt1=pn1.textContent;
      var ct1=sel.anchorNode.parentNode.textContent;
      var df1=pt1.indexOf(ct1);
      if(df1>0)ps1+=df1;
    }
    var id2=sel.focusNode.parentNode.id;
    if(!id2){
      var pn2=sel.focusNode.parentNode.parentNode.parentNode;
      id2=pn2.id;
      var pt2=pn2.textContent;
      var ct2=sel.focusNode.parentNode.textContent;
      var df2=pt2.indexOf(ct2);
      if(df2>0)ps2+=df2;
    }
    val=id1+','+ps1+','+id2+','+ps2;
  }
  android.onJsResult('onPartPlay',val);
})();
