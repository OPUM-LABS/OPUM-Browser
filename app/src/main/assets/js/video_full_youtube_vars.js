// Full-screen video on YouTube: state for the player controls and expand button.
var youConEle=null;
var youConVal=null;
var youConOsb=null;
var youExpEle=null;
var youExpVal=null;
var youExpOsb=null;
function myYouCon(name){
  return (name&&name.endsWith('fadein'))?1:0;
}
