// video_detect on native-app hosts: stop unless the page data has the banner tag.
var elh=doc.querySelector("script[id='initials-script']");
if(!elh||!myHamUr2(elh.innerHTML))return false;
