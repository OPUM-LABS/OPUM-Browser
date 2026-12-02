// Google News: the article list (titles, links, sources, icons, dates) joined by !@! (android.onLoadList).
function myArt(doc,tag){
  if(doc){
    var ele=doc.querySelectorAll(tag);
    if((ele!=null)&&(ele.length>0)){
      return ele;
    }
  }
  return null;
}
function myAr2(doc){
  if(doc){
    var ele=myArt(doc,"div[role='listitem']");
    if(ele){
      return ele;
    }
    ele=myArt(doc,"div[class*='Iisyzf']");
    if(ele){
      return ele;
    }
    ele=myArt(doc,"div[jsdata]");
    if(ele){
      return ele;
    }
    ele=myArt(doc,"article");
    if(ele){
      return ele;
    }
  }
  return null;
}
function myRef(doc){
  if(doc){
    var ele=doc.querySelector("a[href]");
    if(ele&&ele.href&&(ele.href.indexOf('http')==0)){
      return ele.href;
    }
  }
  return null;
}
function myIco(doc){
  if(doc){
    var ele=doc.querySelector("img[src^='https://']");
    if(ele&&ele.src){
      return ele.src;
    }
  }
  return 'na';
}
function myDat(doc){
  if(doc){
    var ele=doc.querySelector("time[datetime]");
    if(ele&&ele.dateTime){
      return ele.dateTime;
    }
  }
  return 'na';
}
(function(){
  var ttl=null;
  var srl=null;
  var rel=null;
  var icl=null;
  var dtl=null;
  var ats=myAr2(document);
  if((ats!=null)&&(ats.length>0)){
    for(var i=0;i<ats.length;i++){
      var atc=ats[i];
      var tds=atc.querySelectorAll("a[data-n-tid]");
      if((tds==null)||(tds.length==0))continue;
      var tex1=null;
      var tex2=null;
      for(var j=0;j<tds.length;j++){
        var text=tds[j].innerText;
        if(!text)continue;
        if(!tex1){
          tex1=text;
        }else if(!tex2){
          tex2=text;
        }else{
          break;
        }
      }
      if(!tex1)continue;
      var len1=tex1.length;
      if(len1==0)continue;
      if(!tex2)continue;
      var len2=tex2.length;
      if(len2==0)continue;
      var tte;
      var src;
      if(len1>len2){
        tte=tex1;
        src=tex2;
      }else{
        tte=tex2;
        src=tex1;
      }
      var ref=myRef(atc);
      if(!ref)continue;
      var ico=myIco(atc);
      var dat=myDat(atc);
      if(!ttl){
        ttl=tte;
      }else{
        ttl+='!@!'+tte;
      }
      if(!srl){
        srl=src;
      }else{
        srl+='!@!'+src;
      }
      if(!rel){
        rel=ref;
      }else{
        rel+='!@!'+ref;
      }
      if(!icl){
        icl=ico;
      }else{
        icl+='!@!'+ico;
      }
      if(!dtl){
        dtl=dat;
      }else{
        dtl+='!@!'+dat;
      }
    }
  }
  android.onLoadList(ttl,srl,rel,icl,dtl);
})();
