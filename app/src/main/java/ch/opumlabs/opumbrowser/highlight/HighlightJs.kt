package ch.opumlabs.opumbrowser.highlight

/**
 * The page scripts of highlights. A page's text is all its text nodes one after the other, scripts and styles left out
 * ([COLLECT]); [HighlightText] works on that text, so a passage is kept and found by the same rule. Marks are
 * `<mark data-opum-hl=id>` around (parts of) text nodes; reading the text takes them off first, so it is the page's own.
 * Only ids and colours go into a page, never notes.
 */
internal object HighlightJs {
    /** `c()`: the text nodes and their text. */
    private const val COLLECT =
        "function c(){var r=document.body,l=[],t='';if(!r)return{l:l,t:t};" +
            "var w=document.createTreeWalker(r,4,{acceptNode:function(n){for(var p=n.parentNode;p&&p!==r;p=p.parentNode){" +
            "var x=p.nodeName;if(x==='SCRIPT'||x==='STYLE'||x==='NOSCRIPT'||x==='TEXTAREA'||x==='TEMPLATE')return 2;}return 1;}});" +
            "for(var n=w.nextNode();n;n=w.nextNode()){l.push(n);t+=n.data;}return{l:l,t:t};}"

    /** `u()`: takes the marks off. */
    private const val UNWRAP =
        "function u(){var m=document.querySelectorAll('mark[data-opum-hl]');for(var i=0;i<m.length;i++){var e=m[i],p=e.parentNode;" +
            "if(!p)continue;while(e.firstChild)p.insertBefore(e.firstChild,e);p.removeChild(e);}}"

    /** The selection as `{"q":…,"b":…,"a":…}` (marked text, text before, after), or "" without one; the selection goes. */
    fun selection(context: Int): String =
        "(function(){$COLLECT var s=window.getSelection(),g=null;if(s&&s.rangeCount>0&&!s.isCollapsed)g=s.getRangeAt(0);" +
            "else if(window.__opumSelR&&!window.__opumSelR.collapsed)g=window.__opumSelR;window.__opumSelR=null;if(!g)return '';" +
            "var d=c(),pos=0,a=-1,b=-1;for(var i=0;i<d.l.length;i++){var n=d.l[i],k=n.data.length;" +
            "if(g.intersectsNode(n)){if(a<0)a=pos+(n===g.startContainer?g.startOffset:0);b=pos+(n===g.endContainer?g.endOffset:k);}pos+=k;}" +
            "if(a<0||b<=a)return '';if(s)s.removeAllRanges();" +
            "return JSON.stringify({q:d.t.substring(a,b),b:d.t.substring(Math.max(0,a-$context),a),a:d.t.substring(b,b+$context)});})()"

    /**
     * Keeps the page's last selected range while the selection menu is open: in the reader the menu's overflow takes
     * the focus and the page drops its selection before "Highlight" runs ([selection] falls back to it).
     */
    const val REMEMBER = "(function(){function k(){var s=window.getSelection();" +
        "if(s&&s.rangeCount>0&&!s.isCollapsed)window.__opumSelR=s.getRangeAt(0).cloneRange();}" +
        "if(!window.__opumSelL){window.__opumSelL=1;document.addEventListener('selectionchange',k);}k();})()"

    /** The page's own text (marks taken off). */
    const val TEXT = "(function(){$UNWRAP u();return c().t;$COLLECT})()"

    /**
     * Marks [places] (`[[id,start,end,color,note],…]`) when the page's text is still [length] long, else nothing (it
     * changed meanwhile); [focus] (an id, or -1) is scrolled to the middle. The number of marks set, or -1.
     */
    fun apply(length: Int, places: String, focus: Long): String =
        "(function(){$COLLECT $UNWRAP u();" +
            "if(!document.getElementById('opum-hl-style')&&document.head){var st=document.createElement('style');st.id='opum-hl-style';" +
            "st.textContent='mark[data-opum-hl]{color:inherit!important;padding:0!important;border-radius:2px;" +
            "-webkit-box-decoration-break:clone;box-decoration-break:clone}" +
            "mark[data-opum-c=\"0\"]{background:rgba(255,214,0,.45)!important}mark[data-opum-c=\"1\"]{background:rgba(76,175,80,.38)!important}" +
            "mark[data-opum-c=\"2\"]{background:rgba(66,165,245,.38)!important}mark[data-opum-c=\"3\"]{background:rgba(236,64,122,.33)!important}" +
            "mark[data-opum-n=\"1\"]{border-bottom:2px dotted currentColor}';document.head.appendChild(st);}" +
            "if(!window.__opumHl){window.__opumHl=1;document.addEventListener('click',function(e){var t=e.target;" +
            "var m=t&&t.closest?t.closest('mark[data-opum-hl]'):null;if(!m||m.closest('a'))return;" +
            "if(typeof android==='undefined'||!android.onHighlightTap)return;e.preventDefault();e.stopPropagation();" +
            "android.onHighlightTap(m.getAttribute('data-opum-hl'));},true);}" +
            "var d=c();if(d.t.length!==$length)return -1;var P=$places,done=0,f=null;" +
            "for(var j=P.length-1;j>=0;j--){var h=P[j],s=h[1],e=h[2],pos=0,l=c().l;for(var i=0;i<l.length;i++){" +
            "var n=l[i],k=n.data.length,ns=pos,ne=pos+k;pos=ne;if(ne<=s)continue;if(ns>=e)break;" +
            "var x=Math.max(s,ns)-ns,y=Math.min(e,ne)-ns;if(y<=x||!/\\S/.test(n.data.substring(x,y)))continue;" +
            "if(y<k)n.splitText(y);var t=x>0?n.splitText(x):n;var m=document.createElement('mark');" +
            "m.setAttribute('data-opum-hl',h[0]);m.setAttribute('data-opum-c',h[3]);m.setAttribute('data-opum-n',h[4]);" +
            "t.parentNode.insertBefore(m,t);m.appendChild(t);if(h[0]==$focus&&!f)f=m;}done++;}" +
            "if(f)f.scrollIntoView({block:'center'});return done;})()"
}
