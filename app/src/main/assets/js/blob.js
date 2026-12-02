// Reads the blob at url and hands it to the app in 2 MB pieces (android.onBlobRead).
var xhr=new XMLHttpRequest();
xhr.open('GET','%%url%%',true);
xhr.responseType='arraybuffer';
xhr.onload=function(){
  if(xhr){
    xhr=null;
  }
  if(this.status==200){
    var blobBuf=new Uint8Array(this.response);
    var blobSize=blobBuf.length;
    var maxSize=blobSize-1;
    var bufSize=2*1024*1024;
    if(bufSize>blobSize){
      bufSize=blobSize;
    }
    var readBuf=new Uint8Array(bufSize);
    var readSize=0;
    var index=0;
    var txtdcd=new TextDecoder('iso-8859-1');
    for(var i=0;i<blobSize;i++){
      readBuf[readSize]=blobBuf[i];
      readSize++;
      if((readSize==bufSize)||(i==maxSize)){
        android.onBlobRead(txtdcd.decode(readBuf.buffer),readSize,blobSize,index);
        readSize=0;
        index++;
      }
    }
    blobBuf=null;
    readBuf=null;
  }else{
    android.onBlobRead(null,0,0,0);
  }
};
xhr.send();
