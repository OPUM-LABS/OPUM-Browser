// Instagram: asks the media info API for mediaId (app id appId) and hands the JSON to the app.
(async function(){
  let headers={method:'GET',headers:{Accept:'*/*','X-IG-App-ID':'%%appId%%'},credentials:'include',mode:'cors'};
  let url='https://i.instagram.com/api/v1/media/%%mediaId%%/info/';
  var data=null;
  var resp=null;
  try{
    resp=await fetch(url,headers);
  }catch(e){}
  if(resp){
    let json=await resp.json();
    if(json){
      data=JSON.stringify(json);
    }
  }
  android.onInstaData(data);
})();
