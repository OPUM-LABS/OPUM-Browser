// Blob download: fetches url as a blob, keeps an object link to it in a hidden sb_down_blob anchor and hands it to the app with mime, disposition and length (android.onBlobDown).
(function(){
  var xhr=new XMLHttpRequest();
  xhr.open('GET','%%url%%',true);
  xhr.responseType='blob';
  xhr.onload=function(){
    var sblnk='%%url%%';
    if(this.status==200){
      sblnk=URL.createObjectURL(this.response);
      var sbblb=document.getElementById('sb_down_blob');
      if(sbblb){
        document.body.removeChild(sbblb);
      }
      sbblb=document.createElement('a');
      sbblb.href=sblnk;
      sbblb.id='sb_down_blob';
      sbblb.style='display:none';
      document.body.appendChild(sbblb);
    }
    android.onBlobDown(sblnk,'%%mime%%','%%disposition%%','%%length%%');
  };
  xhr.send();
})();
