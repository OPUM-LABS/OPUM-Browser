// Login pages: when a login is sent (click, Enter, submit) reads the typed name and password and hands them to the app (android.onPassResult); android.onPassClick keeps autofill quiet. Once per page.
(function(){
  if(window.__opumSaveWatch)return;
  if(!document.querySelector("input[type='password']"))return;
  window.__opumSaveWatch=1;
  var grab=function(){
    try{
      (function(){
        var eles=document.querySelectorAll("input[type='text'],input[type='email'],input[type='password']");
        if(eles&&(eles.length>0)){
          var uipt=null;
          var pipt=null;
          var user=null;
          var pass=null;
          for(var i=0;i<eles.length;i++){
            var ipt=eles[i];
            if(ipt.getAttribute('readonly')!=null)continue;
            if(ipt.type=='password'){
              pipt=ipt;
              pass=ipt.value;
            }else if(ipt.type=='email'){
              uipt=ipt;
              user=ipt.value;
            }
          }
          if(!pass){
            for(var i=0;i<eles.length;i++){
              var ipt=eles[i];
              if(ipt.getAttribute('readonly')!=null)continue;
              if((ipt!=uipt)&&ipt.value){
                var lid=ipt.id.toLowerCase();
                var lnm=ipt.name.toLowerCase();
                if((!lid.includes('search')&&!lnm.includes('search')&&!lid.includes('keyword')&&!lnm.includes('keyword')&&!lid.includes('captcha')&&!lnm.includes('captcha'))&&(lid.includes('pass')||lnm.includes('pass')||lid.includes('pw')||lnm.includes('pw'))){
                  pipt=ipt;
                  pass=ipt.value;
                  break;
                }
              }
            }
          }
          if(!user){
            for(var i=0;i<eles.length;i++){
              var ipt=eles[i];
              if(ipt.getAttribute('readonly')!=null)continue;
              if((ipt!=pipt)&&ipt.value){
                var lid=ipt.id.toLowerCase();
                var lnm=ipt.name.toLowerCase();
                if((!lid.includes('search')&&!lnm.includes('search')&&!lid.includes('keyword')&&!lnm.includes('keyword')&&!lid.includes('captcha')&&!lnm.includes('captcha'))&&(lid.includes('mail')||lnm.includes('mail')||lid.includes('user')||lnm.includes('user')||lid.includes('name')||lnm.includes('name'))){
                  uipt=ipt;
                  user=ipt.value;
                  break;
                }
              }
            }
          }
          if(!user){
            for(var i=0;i<eles.length;i++){
              var ipt=eles[i];
              if(ipt.getAttribute('readonly')!=null)continue;
              if((ipt!=pipt)&&ipt.value){
                var lid=ipt.id.toLowerCase();
                var lnm=ipt.name.toLowerCase();
                if((!lid.includes('search')&&!lnm.includes('search')&&!lid.includes('keyword')&&!lnm.includes('keyword')&&!lid.includes('captcha')&&!lnm.includes('captcha'))&&(lid.includes('un')||lnm.includes('un')||lid.includes('id')||lnm.includes('id'))){
                  uipt=ipt;
                  user=ipt.value;
                  break;
                }
              }
            }
          }
          if(!user){
            for(var i=0;i<eles.length;i++){
              var ipt=eles[i];
              if(ipt.getAttribute('readonly')!=null)continue;
              if((ipt!=pipt)&&ipt.value){
                var lid=ipt.id.toLowerCase();
                var lnm=ipt.name.toLowerCase();
                if(!lid.includes('search')&&!lnm.includes('search')&&!lid.includes('keyword')&&!lnm.includes('keyword')&&!lid.includes('captcha')&&!lnm.includes('captcha')){
                  uipt=ipt;
                  user=ipt.value;
                  break;
                }
              }
            }
          }
          if(!pass){
            for(var i=0;i<eles.length;i++){
              var ipt=eles[i];
              if(ipt.getAttribute('readonly')!=null)continue;
              if((ipt!=uipt)&&ipt.value){
                var lid=ipt.id.toLowerCase();
                var lnm=ipt.name.toLowerCase();
                if(!lid.includes('search')&&!lnm.includes('search')&&!lid.includes('keyword')&&!lnm.includes('keyword')&&!lid.includes('captcha')&&!lnm.includes('captcha')){
                  pipt=ipt;
                  pass=ipt.value;
                  break;
                }
              }
            }
          }
          if(user&&pass){
            android.onPassResult(user,pass);
          }
        }
      })();
    }catch(e){}
  };
  document.addEventListener('click',function(){
    android.onPassClick();
    grab();
  },true);
  document.addEventListener('keyup',function(e){
    if(e.keyCode==13){
      android.onPassClick();
      grab();
    }
  },true);
  document.addEventListener('submit',function(){
    android.onPassClick();
    grab();
  },true);
})();
