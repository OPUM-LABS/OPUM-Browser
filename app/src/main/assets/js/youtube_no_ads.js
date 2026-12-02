// YouTube: removes the ad entries from player responses (JSON.parse proxy).
{
  const e=['playerResponse.adPlacements','playerResponse.playerAds','adPlacements','playerAds'],n=function(e,n){
    let t=e,r=n;
    for(;;){
      if(t instanceof Object==!1)return;
      const e=r.indexOf('.');
      if(-1===e)return t.hasOwnProperty(r)?[t,r]:void 0;
      const n=r.slice(0,e);
      if(!1===t.hasOwnProperty(n))return;
      t=t[n],r=r.slice(e+1)
    }
  };
  JSON.parse=new Proxy(JSON.parse,{apply:function(){
    const t=Reflect.apply(...arguments);
    for(const r of e){
      const e=n(t,r);
      void 0!==e&&delete e[0][e[1]]
    }
    return t
  }})
}
