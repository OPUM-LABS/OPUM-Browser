// Read aloud: setSelRange(element, start, end) selects the words being spoken.
function getTextNodesIn(node){
  var textNodes=[];
  if(node.nodeType==3){
    textNodes.push(node);
  }else{
    var children=node.childNodes;
    for(var i=0,len=children.length;i<len;++i){
      textNodes.push.apply(textNodes,getTextNodesIn(children[i]));
    }
  }
  return textNodes;
}
var range;
function setSelRange(el,start,end){
  range=document.createRange();
  range.selectNodeContents(el);
  var textNodes=getTextNodesIn(el);
  var foundStart=false;
  var charCount=0,endCharCount;
  for(var i=0,textNode;textNode=textNodes[i++];){
    endCharCount=charCount+textNode.length;
    if(!foundStart&&start>=charCount&&(start<endCharCount||(start==endCharCount&&i<=textNodes.length))){
      range.setStart(textNode,start-charCount);
      foundStart=true;
    }
    if(foundStart&&end<=endCharCount){
      range.setEnd(textNode,end-charCount);
      break;
    }
    charCount=endCharCount;
  }
  var sel=window.getSelection();
  sel.removeAllRanges();
  sel.addRange(range);
}
