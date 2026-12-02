// Finds the video data on one video site (myVd for the video observer); android.onVidDet.
function myVd(doc,win){
  if(!doc||!win)return false;
  var eles=doc.querySelectorAll("div[id='mobileContainer']>script[type='text/javascript']");
  if(eles&&(eles.length>0)){
    for(var i=0;i<eles.length;i++){
      var val=eles[i].innerHTML;
      if(val&&val.includes('mediaDefinitions')){
        android.onVidDet(1);
        return true;
      }
    }
  }
  eles=doc.querySelectorAll("div[id='js-gifWebMWrapper'][data-gif^='http']");
  if(eles&&(eles.length>0)){
    for(var i=0;i<eles.length;i++){
      if(eles[i].dataset.gif){
        android.onVidDet(2);
        return true;
      }
    }
  }
  return false;
}
