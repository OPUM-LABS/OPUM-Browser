// Element picker (Block area, "Watch this page"): window.sbPick marks the part of the page under a point and hides it.
// The app (web/AreaPicker.kt) calls it; every call returns the state as JSON. Marks and hidden parts are style sheets, the
// page's own elements are never changed.
(function(){
  if(window.sbPick){window.sbPick.start();return;}
  var way=[];      // the part touched first, then each larger one around it
  var at=-1;       // the one that is marked
  var similar=true;
  var css='';
  var attrs=[];
  var mark=null;
  var calm=null;
  var hidden={};
  function sheet(text){
    try{
      var s=new CSSStyleSheet();
      s.replaceSync(text);
      document.adoptedStyleSheets=[].concat(Array.from(document.adoptedStyleSheets),[s]);
      return {set:function(t){s.replaceSync(t);},off:function(v){s.disabled=v;},drop:function(){
        document.adoptedStyleSheets=Array.from(document.adoptedStyleSheets).filter(function(o){return o!==s;});
      }};
    }catch(e){
      var el=document.createElement('style');
      el.textContent=text;
      (document.head||document.documentElement).appendChild(el);
      return {set:function(t){el.textContent=t;},off:function(v){el.disabled=v;},drop:function(){el.remove();}};
    }
  }
  function block(evt){
    // scrolling and zooming stay; taps and the page's own handlers do not
    evt.stopImmediatePropagation();
    if(((evt.type=='touchend')||(evt.type=='click')||(evt.type=='contextmenu'))&&evt.cancelable)evt.preventDefault();
  }
  var blocked=['touchstart','touchend','pointerdown','pointerup','mousedown','mouseup','click','contextmenu'];
  function isPage(ele){
    return !ele||(ele===document.body)||(ele===document.documentElement);
  }
  function above(ele){
    if(ele.parentElement)return ele.parentElement;
    var root=ele.getRootNode&&ele.getRootNode();
    return root&&root.host?root.host:null;
  }
  function same(a,b){
    return (Math.abs(a.left-b.left)<3)&&(Math.abs(a.top-b.top)<3)&&(Math.abs(a.right-b.right)<3)&&(Math.abs(a.bottom-b.bottom)<3);
  }
  function wayFrom(ele){
    var found=[],last=null;
    for(var e=ele;!isPage(e);e=above(e)){
      var box=e.getBoundingClientRect();
      if((box.width<1)||(box.height<1))continue;
      // a wrapper of the same size goes with what it holds
      if(last&&same(last,box))found[found.length-1]=e;else found.push(e);
      last=box;
    }
    return found;
  }
  function ownText(ele){
    for(var n=ele.firstChild;n;n=n.nextSibling){
      if((n.nodeType==3)&&n.nodeValue.trim())return true;
    }
    return false;
  }
  function startAt(){
    var i=0,room=window.innerWidth*window.innerHeight/2;
    while(i+1<way.length){
      var ele=way[i],box=ele.getBoundingClientRect(),next=way[i+1],big=next.getBoundingClientRect();
      if(big.width*big.height>room)break;
      var inline=(getComputedStyle(ele).display.indexOf('inline')==0)&&!/^(IMG|VIDEO|IFRAME|BUTTON|INPUT|SVG|CANVAS)$/i.test(ele.tagName);
      var alone=(next.childElementCount==1)&&!ownText(next);
      if(!inline&&!alone&&(box.width>=40)&&(box.height>=24))break;
      i++;
    }
    return i;
  }
  // an attribute's value as far as a rule can hold it; what is cut off makes it "begins with"
  function attr(key,val,url){
    if(!val)return null;
    var how='';
    if(url){
      var host=val.indexOf('//');
      if(host!=-1){
        var path=val.indexOf('/',host+2);
        val=((path==-1)||(path+1>=val.length))?val.substring(host+2):val.substring(path+1);
        how='$';
      }
      var ask=val.search(/[?#]/);
      if(ask>0){val=val.substring(0,ask);how='*';}
    }
    var bad=val.search(/["'\\\n\r\[\]<>{}]/);
    if(bad==0)return null;
    if(bad>0){val=val.substring(0,bad);how=how?'*':'^';}
    if(!val.trim())return null;
    return '['+key+how+'="'+val+'"]';
  }
  function best(ele){
    var keys=['id','class','alt','src','href','style'];
    for(var i=0;i<keys.length;i++){
      var a=attr(keys[i],ele.getAttribute(keys[i]),(keys[i]=='src')||(keys[i]=='href'));
      if(a)return a;
    }
    for(var j=0;j<ele.attributes.length;j++){
      var name=ele.attributes[j].nodeName;
      if(!/^[a-z][a-z0-9_-]*$/i.test(name))continue;
      var b=attr(name,ele.attributes[j].nodeValue,false);
      if(b)return b;
    }
    return null;
  }
  function all(ele){
    var text='';
    for(var i=0;i<ele.attributes.length;i++){
      var name=ele.attributes[i].nodeName;
      if(!/^[a-z][a-z0-9_-]*$/i.test(name))continue;
      text+=attr(name,ele.attributes[i].nodeValue,(name=='src')||(name=='href'))||'';
    }
    return text;
  }
  function tag(ele){
    var name=ele.tagName.toLowerCase();
    return /^[a-z][a-z0-9_-]*$/.test(name)?name:'*';
  }
  function nth(ele){
    var n=1;
    for(var p=ele.previousElementSibling;p;p=p.previousElementSibling)if(p.tagName==ele.tagName)n++;
    return ':nth-of-type('+n+')';
  }
  function hits(rule){
    try{return Array.from(document.querySelectorAll(rule));}catch(e){return [];}
  }
  function seen(list){
    return list.filter(function(e){var b=e.getBoundingClientRect();return (b.width>0)&&(b.height>0);}).length;
  }
  // the rule for [ele]: up to the first part that has something to tell it by
  function ruleFor(ele){
    var rule='';
    attrs=[];
    for(var e=ele;!isPage(e);e=e.parentElement){
      var a=best(e);
      rule=tag(e)+(a||'')+(rule?'>'+rule:'');
      attrs.unshift(all(e)||'null');
      if(a)break;
    }
    return rule;
  }
  // only this one: its place among its brothers, going up until the rule fits nothing else
  function exactFor(ele){
    var rule='';
    attrs=[];
    for(var e=ele;!isPage(e);e=e.parentElement){
      rule=tag(e)+nth(e)+(best(e)||'')+(rule?'>'+rule:'');
      attrs.unshift(all(e)||'null');
      if(hits(rule).length==1)break;
    }
    return rule;
  }
  function draw(){
    if(!mark)mark=sheet('');
    mark.set(css?css+'{outline:3px solid #E53935!important;outline-offset:-3px!important;box-shadow:inset 0 0 0 9999px rgba(229,57,53,.16)!important;}':'');
  }
  function choose(){
    var ele=way[at];
    css=ele?(similar?ruleFor(ele):exactFor(ele)):'';
    draw();
  }
  function state(){
    var list=css?hits(css):[];
    var alike=way[at]&&!similar?hits(ruleForCount(way[at])):list;
    return JSON.stringify({css:css,attrs:attrs,count:seen(list),alike:seen(alike),similar:similar,
      smaller:at>0,larger:(at>=0)&&(at+1<way.length)});
  }
  function ruleForCount(ele){
    var keep=attrs,rule=ruleFor(ele);
    attrs=keep;
    return rule;
  }
  function take(ele){
    way=wayFrom(ele);
    at=way.length?startAt():-1;
    choose();
  }
  window.sbPick={
    start:function(){
      if(!calm)calm=sheet('iframe,object,embed{pointer-events:none!important;}*{-webkit-user-select:none!important;user-select:none!important;-webkit-touch-callout:none!important;}');
      blocked.forEach(function(t){window.addEventListener(t,block,{capture:true,passive:false});});
    },
    stop:function(){
      blocked.forEach(function(t){window.removeEventListener(t,block,{capture:true});});
      if(calm)calm.drop();
      if(mark)mark.drop();
      calm=null;mark=null;way=[];at=-1;css='';attrs=[];
    },
    exact:function(){similar=false;},
    // x, y: the place in the page's window, from 0 to 1
    pick:function(x,y){
      var view=window.visualViewport;
      var px=view?view.offsetLeft+x*view.width:x*window.innerWidth;
      var py=view?view.offsetTop+y*view.height:y*window.innerHeight;
      if(calm)calm.off(true);
      var ele=document.elementFromPoint(px,py);
      if(calm)calm.off(false);
      take(ele);
      return state();
    },
    // the element a long press was on (long_press_block.js)
    pressed:function(){
      var ele=window.sbfirst;
      window.sbfirst=null;
      if(!ele||!ele.isConnected)return null;
      take(ele);
      return state();
    },
    larger:function(){if(at+1<way.length)at++;choose();return state();},
    smaller:function(){if(at>0)at--;choose();return state();},
    alike:function(on){similar=on;choose();return state();},
    // marks what a rule written by hand fits
    show:function(rule){css=rule;draw();return state();},
    hide:function(key,rule){
      if(hidden[key])hidden[key].drop();
      hidden[key]=sheet(rule+'{display:none!important;}');
      way=[];at=-1;css='';attrs=[];
      draw();
      return state();
    },
    unhide:function(key){
      if(hidden[key])hidden[key].drop();
      delete hidden[key];
      return state();
    }
  };
  window.sbPick.start();
})();
