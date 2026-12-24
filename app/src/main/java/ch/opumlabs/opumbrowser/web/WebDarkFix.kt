package ch.opumlabs.opumbrowser.web

import android.util.Log
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Web dark mode fix for pages that claim a dark theme they do not have (2026-11-20, owner's report on ankersolix.com).
 *
 * Dark web pages come from the WebView's algorithmic darkening, which Chromium skips on pages that declare dark support
 * (`color-scheme: dark`). Many sites set that declaration as soon as the browser prefers dark (theme scripts such as
 * next-themes put `style="color-scheme: dark"` and `data-theme="dark"` on `<html>`), but their own dark styles are
 * missing or unfinished, so the page shows black while loading and then turns white.
 *
 * This document-start script runs only while the page sees `prefers-color-scheme: dark` (web dark mode on). When the
 * root declares `dark` but the page background is light, it sets `color-scheme: light !important` on `<html>`, so the
 * WebView darkens the page as it does for any light page. Pages with a real dark theme (dark background) are left as
 * they are. It re-checks when the page changes the root's attributes (theme scripts, route changes) and after load.
 *
 * It also lightens dark logos on darkened pages (owner's report: Wikipedia's black wordmark was unreadable): the WebView's
 * darkening lightens only small pictures itself, larger ones keep their colours; see [SCRIPT].
 */
object WebDarkFix {

    private const val TAG = "WebDarkFix"

    /**
     * The page script. Part 1: a background counts as light above relative luminance 0.4 (well above dark themes'
     * greys). Part 2 (dark logos): on pages the WebView darkens (no dark claim left), small pictures that are mostly
     * dark on a transparent background (logos, wordmarks; not photos) get `invert(1) hue-rotate(180deg)`, but only when
     * their longest side is at least 64 CSS px: below that the WebView inverts dark pictures and SVG icons itself
     * (WebView 157, measured 2026-12-02: up to 62 px for pictures and CSS backgrounds, up to 64 px for inline SVG,
     * whatever the file's resolution or the page zoom), and a second inversion made them dark again (owner's report on
     * vimeo.com: the icons turned dark once this script ran). Pictures in that range:
     * inline `<svg>` drawn only in dark colours (read from its style; SVGs that draw through `<use>`
     * are skipped, their real colours are not visible from here), `<img>`, CSS background
     * pictures of elements without text (a filter would invert their text too) and those of
     * `::before` / `::after`. Pixels are read through a 40x40 canvas;
     * cross-site pictures only when their server allows it (CORS), otherwise they are left alone.
     *
     * Small pictures the WebView skips: it judges a picture by its pixels that are at least half opaque, so a dark one
     * that is faint everywhere (a loading circle at 30 % opacity) keeps its colour and vanishes on the darkened page
     * (owner's report on hostpoint.ch, domain search). `faintImg` inverts those, also when the page adds them later;
     * only the site's own pictures and embedded ones, so no extra requests go to other servers.
     *
     * Part 3 (charts): the WebView keeps the colours of larger drawings, so the black labels of a chart stood on the
     * darkened page (owner's report on digitec.ch, price history). `charts` gives dark `<text>` and dark thin lines the
     * opposite lightness, but only where the page shows behind them: labels on a shape of the drawing (a white plot
     * area, a bright bar), on a picture or on an area that was dark already keep their colour. Charts drawn later
     * (opened sections, page changes) are found by a MutationObserver, those
     * drawn in a closed section by an IntersectionObserver once they show. Charts on a `<canvas>` cannot be reached.
     *
     * Every change goes through `put`, so it is taken back when the page turns light and returns when it turns dark.
     * The listener has a query object of its own: reading `matches` (`mq`, on page changes) just before the event swallows it.
     */
    private const val SCRIPT = """(function(){
if(window.__opumDarkFix)return;window.__opumDarkFix=1;
var mq;try{mq=window.matchMedia('(prefers-color-scheme: dark)');}catch(e){return;}
function parse(c){var m=/rgba?\(([^)]+)\)/.exec(c||'');if(!m)return null;var p=m[1].split(',');
if(p.length>3&&parseFloat(p[3])<0.5)return null;return[parseFloat(p[0]),parseFloat(p[1]),parseFloat(p[2])];}
function lum(c){function f(v){v/=255;return v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4);}
return 0.2126*f(c[0])+0.7152*f(c[1])+0.0722*f(c[2]);}
function bgOf(el){while(el&&el.nodeType===1){var c=parse(getComputedStyle(el).backgroundColor);if(c)return c;el=el.parentElement;}return null;}
function claimsDark(){var d=document.documentElement;return d&&(getComputedStyle(d).colorScheme||'').indexOf('dark')>=0;}
function check(){try{
if(!mq.matches)return;
var d=document.documentElement,b=document.body;if(!d||!b)return;
if(!claimsDark())return;
var c=parse(getComputedStyle(b).backgroundColor)||parse(getComputedStyle(d).backgroundColor);
if(!c&&window.innerWidth>0){c=bgOf(document.elementFromPoint(window.innerWidth/2,window.innerHeight/2));}
if(c&&lum(c)>0.4){put(d,'color-scheme','light');}
}catch(e){}}
var puts=[];
function put(el,prop,val){puts.push([el,prop,val,el.style.getPropertyValue(prop),el.style.getPropertyPriority(prop)]);el.style.setProperty(prop,val,'important');}
function turn(dark){for(var i=0;i<puts.length;i++){var p=puts[i];if(dark)p[0].style.setProperty(p[1],p[2],'important');
else if(p[3])p[0].style.setProperty(p[1],p[3],p[4]);else p[0].style.removeProperty(p[1]);}
if(sheet)sheet.disabled=!dark;}
var verdict={};
function analyse(url,done){
if(verdict[url]!==undefined){if(verdict[url]!==null)done(verdict[url]);else (verdict[url+'#w']=verdict[url+'#w']||[]).push(done);return;}
verdict[url]=null;var waiting=verdict[url+'#w']=[done];
function finish(v){verdict[url]=v;for(var i=0;i<waiting.length;i++){try{waiting[i](v);}catch(e){}}}
var img=new Image();
try{if(new URL(url,location.href).origin!==location.origin)img.crossOrigin='anonymous';}catch(e){finish(0);return;}
img.onload=function(){try{
var n=40,cv=document.createElement('canvas');cv.width=n;cv.height=n;var x=cv.getContext('2d');
x.drawImage(img,0,0,n,n);var px=x.getImageData(0,0,n,n).data;
var opaque=0,dark=0,faint=0,faintDark=0,total=n*n;
for(var i=0;i<px.length;i+=4){var al=px[i+3];if(al<20)continue;var dk=lum([px[i],px[i+1],px[i+2]])<0.18;
if(al>=128){opaque++;if(dk)dark++;}else{faint++;if(dk)faintDark++;}}
if(!opaque)finish(faint>0&&faint<=total*0.8&&faintDark>=faint*0.6?2:0);
else finish(opaque<=total*0.8&&dark>=opaque*0.6?1:0);
}catch(e){finish(0);}};
img.onerror=function(){finish(0);};
img.src=url;}
var sheet=null,rules={};
function invertPseudo(el,pseudo){
var id=el.getAttribute('data-opum-dk');if(!id){id=String(Math.random()).slice(2,10);el.setAttribute('data-opum-dk',id);}
var key=id+pseudo;if(rules[key])return;rules[key]=1;
if(!sheet){sheet=document.createElement('style');sheet.id='opum_dark_logos';(document.head||document.documentElement).appendChild(sheet);}
sheet.textContent+='[data-opum-dk="'+id+'"]'+pseudo+'{filter:invert(1) hue-rotate(180deg)!important}';}
function urlOf(bi){if(!bi||bi==='none'||bi.indexOf('gradient')>=0)return null;var m=/url\(["']?([^"')]+)["']?\)/.exec(bi);return m?m[1]:null;}
function small(w,h){return w>=8&&h>=8&&w<=600&&h<=250;}
function webViewInverts(w,h,svg){var m=Math.max(w,h);return svg?m<=64:m<64;}
function faintImg(el){try{
if(el.__opumDkF||!mq.matches||claimsDark())return;var src=el.currentSrc||el.src;if(!src)return;
if(!el.complete){el.addEventListener('load',function(){faintImg(el);},{once:true});return;}
var w=el.offsetWidth,h=el.offsetHeight;if(!small(w,h)||!webViewInverts(w,h,false))return;el.__opumDkF=1;
if(src.indexOf('data:')===0?src.length>20000:!/\.(svg|png|gif|webp)([?#]|$)/i.test(src)||new URL(src,location.href).origin!==location.origin)return;
analyse(src,function(v){if(v===2)put(el,'filter','invert(1) hue-rotate(180deg)');});
}catch(e){}}
function logos(){try{
if(!mq.matches||claimsDark())return;
var all=document.body?document.body.getElementsByTagName('*'):[];var max=Math.min(all.length,4000);
for(var i=0;i<max;i++){(function(el){
var r=el.getBoundingClientRect();
if(el.tagName==='svg'){
if(el.__opumDk||!small(r.width,r.height)||webViewInverts(r.width,r.height,true)||(el.parentElement&&el.parentElement.closest('svg')))return;el.__opumDk=1;
if(el.querySelector('use'))return;var shapes=el.querySelectorAll('path,rect,circle,ellipse,polygon,polyline,line,text');if(!shapes.length||shapes.length>300)return;
var paints=0,ok=true;
for(var k=0;k<shapes.length&&ok;k++){var sc=getComputedStyle(shapes[k]);[sc.fill,sc.stroke].forEach(function(v){
if(!ok||!v||v==='none')return;if(v.indexOf('url(')>=0){ok=false;return;}var pc=parse(v);if(!pc)return;paints++;if(lum(pc)>=0.18)ok=false;});}
if(ok&&paints>0)put(el,'filter','invert(1) hue-rotate(180deg)');return;}
if(el.tagName==='IMG'){faintImg(el);
if(el.__opumDk||!el.complete||!small(r.width,r.height)||webViewInverts(r.width,r.height,false))return;el.__opumDk=1;
var src=el.currentSrc||el.src;if(!src||src.indexOf('data:')===0&&src.length>20000)return;
analyse(src,function(v){if(v)put(el,'filter','invert(1) hue-rotate(180deg)');});return;}
var cs=getComputedStyle(el);
if(!el.__opumDkBg&&small(r.width,r.height)&&!webViewInverts(r.width,r.height,false)&&!(el.textContent||'').trim()&&!el.querySelector('img,svg,video,canvas,input')){var u=urlOf(cs.backgroundImage);if(u){el.__opumDkBg=1;
analyse(u,function(v){if(v)put(el,'filter','invert(1) hue-rotate(180deg)');});}}
['::before','::after'].forEach(function(ps){
if(el['__opumDk'+ps])return;var pc=getComputedStyle(el,ps);if(!pc||pc.content==='none')return;
var u2=urlOf(pc.backgroundImage)||urlOf(pc.content);if(!u2)return;
var pw=parseFloat(pc.width)||r.width,ph=parseFloat(pc.height)||r.height;if(!small(pw,ph)||webViewInverts(pw,ph,false))return;el['__opumDk'+ps]=1;
analyse(u2,function(v){if(v)invertPseudo(el,ps);});});
})(all[i]);}
}catch(e){}}
function flip(c){var m=Math.max(c[0],c[1],c[2]),n=Math.min(c[0],c[1],c[2]),t=255-m-n;
return'rgb('+c.map(function(v){return Math.max(0,Math.min(255,Math.round(v+t)));}).join(',')+')';}
function onPage(svg){for(var e=svg;e&&e.nodeType===1;e=e.parentElement){var cs=getComputedStyle(e);
if(cs.backgroundImage.indexOf('url(')>=0)return false;var c=parse(cs.backgroundColor);if(c)return lum(c)>0.4;}return true;}
function covers(sh,x,y){var r=sh.r;if(x<r.left||x>r.right||y<r.top||y>r.bottom)return false;if(!sh.el.isPointInFill)return true;
try{return sh.el.isPointInFill(new DOMPoint(x,y).matrixTransform(sh.el.getScreenCTM().inverse()));}catch(e){return true;}}
var io=null;
function shownLater(svg){if(!window.IntersectionObserver)return;
if(!io)io=new IntersectionObserver(function(l){for(var i=0;i<l.length;i++)if(l[i].isIntersecting&&l[i].boundingClientRect.width>=1){io.unobserve(l[i].target);later();}});
io.observe(svg);}
function chart(svg){
var r=svg.getBoundingClientRect();if(r.width<1||r.height<1){shownLater(svg);return;}if(webViewInverts(r.width,r.height,true)||svg.style.filter)return;
var els=svg.querySelectorAll('text,tspan,path,line,polyline,rect,circle,ellipse,polygon,image,use');
if(!els.length||els.length>4000||!onPage(svg))return;
var shapes=[];
function free(x,y){for(var i=shapes.length-1;i>=0;i--)if(covers(shapes[i],x,y))return false;return true;}
for(var i=0;i<els.length;i++){var el=els[i],tag=el.tagName;
if(el.closest('defs,clipPath,mask,pattern,marker,symbol'))continue;
if(tag==='image'||tag==='use'){shapes.push({el:el,r:el.getBoundingClientRect()});continue;}
var cs=getComputedStyle(el),b,c;
if(tag==='text'||tag==='tspan'){if(el.__opumDk)continue;c=parse(cs.fill);if(!c||lum(c)>=0.18)continue;
b=el.getBoundingClientRect();if(b.width<1||b.height<1)continue;
if(free((b.left+b.right)/2,(b.top+b.bottom)/2)){el.__opumDk=1;put(el,'fill',flip(c));}continue;}
if(tag!=='line'&&cs.fill!=='none'){if(parseFloat(cs.fillOpacity)*parseFloat(cs.opacity)>=0.5&&(cs.fill.indexOf('url(')>=0||parse(cs.fill)))shapes.push({el:el,r:el.getBoundingClientRect()});continue;}
if(el.__opumDk)continue;c=parse(cs.stroke);if(!c||lum(c)>=0.05)continue;
try{var m=el.getPointAtLength(el.getTotalLength()/2),q=new DOMPoint(m.x,m.y).matrixTransform(el.getScreenCTM());
if(free(q.x,q.y)){el.__opumDk=1;put(el,'stroke',flip(c));}}catch(e){}}}
function charts(){try{
if(!mq.matches||claimsDark())return;
var all=document.getElementsByTagName('svg'),max=Math.min(all.length,500);
for(var i=0;i<max;i++){if(!(all[i].parentElement&&all[i].parentElement.closest('svg')))chart(all[i]);}
}catch(e){}}
var planned=0;
function later(){if(planned)return;planned=setTimeout(function(){planned=0;charts();},300);}
var fresh=[],freshPlanned=0;
function faintFresh(){freshPlanned=0;var l=fresh;fresh=[];for(var i=0;i<l.length&&i<500;i++)if(l[i].isConnected)faintImg(l[i]);}
function drawn(list){if(!mq.matches)return;
for(var i=0;i<list.length;i++){var a=list[i].addedNodes;for(var j=0;j<a.length;j++){var n=a[j];if(n.nodeType!==1)continue;
if(n.tagName==='IMG')fresh.push(n);else{var im=n.getElementsByTagName('img');for(var k=0;k<im.length&&k<200;k++)fresh.push(im[k]);}
if(fresh.length&&!freshPlanned)freshPlanned=setTimeout(faintFresh,50);
if(!planned&&(n.ownerSVGElement||n.tagName==='svg'||n.getElementsByTagName('svg').length))later();}}}
function watch(){try{
new MutationObserver(drawn).observe(document,{childList:true,subtree:true});
new MutationObserver(check).observe(document.documentElement,{attributes:true,attributeFilter:['style','class','data-theme','data-mode','data-color-scheme']});
}catch(e){}}
if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',function(){check();watch();logos();charts();});}else{check();watch();logos();charts();}
window.addEventListener('load',function(){function run(){check();logos();charts();}run();setTimeout(run,500);setTimeout(run,2500);});
try{window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change',function(e){turn(e.matches);check();logos();charts();});}catch(e){}
})();"""

    /** Registers the script on [view] (once per WebView, like the other document-start scripts). */
    @JvmStatic
    fun attach(view: WebView?) {
        if (view == null) return
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        try {
            WebViewCompat.addDocumentStartJavaScript(view, PageSecret.rewrite(SCRIPT), setOf("*"))
        } catch (e: Throwable) {
            Log.w(TAG, "document-start script not registered", e)
        }
    }
}
