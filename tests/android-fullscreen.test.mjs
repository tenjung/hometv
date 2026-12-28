import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';

function fixture(tag='VIDEO',paused=false){
 const rect={left:100,top:100,right:500,bottom:400,width:400,height:300};
 const node=(tagName,parentElement=null)=>({tagName,parentElement,paused,ended:false,isConnected:true,
  style:{setProperty(){}},getAttribute:()=>null,setAttribute(){},removeAttribute(){},
  getBoundingClientRect:()=>rect,querySelectorAll:()=>[]});
 const html=node('HTML'),body=node('BODY',html),video=node(tag,body),overlay=node('DIV',body);
 let hit=video,selected=video;
 const document={body,documentElement:html,elementFromPoint:()=>hit};
 const context={document,innerWidth:1000,innerHeight:600,scrollTo(){},getComputedStyle:()=>({visibility:'visible',display:'block',opacity:'1',transform:'none',filter:'none',contain:'none',overflow:'visible',zIndex:'auto'}),__tvnav:{current:()=>selected}};
 context.window=context;
 runInNewContext(readFileSync(new URL('../android/app/src/main/assets/autofs.js',import.meta.url),'utf8'),context);
 return {fs:context.__homeTvFs,video,overlay,body,setHit:v=>hit=v,setSelected:v=>selected=v};
}

test('long OK expands playing video under cursor and back restores it',()=>{
 const f=fixture();assert.equal(f.fs.onAt(.2,.3,false),'on');assert.equal(f.fs.active(),true);
 assert.equal(f.fs.off(),'off');assert.equal(f.fs.active(),false);
});
test('long OK does not select a paused video or unrelated page area',()=>{
 const f=fixture('VIDEO',true);assert.equal(f.fs.onAt(.2,.3,false),'none');
 f.setHit(f.body);assert.equal(f.fs.onAt(.2,.3,false),'none');assert.equal(f.fs.active(),false);
});
test('player overlays resolve to playing video, while off-target players are excluded',()=>{
 const f=fixture();f.overlay.querySelectorAll=()=>[f.video];f.setHit(f.overlay);
 assert.equal(f.fs.onAt(.2,.3,false),'on');f.fs.off();
 assert.equal(f.fs.onAt(.8,.8,false),'none');
});
test('cross-origin iframe can be expanded without accessing its document',()=>{
 const f=fixture('IFRAME');assert.equal(f.fs.onAt(.2,.3,false),'on');
});
test('focus mode uses selected player rather than cursor position',()=>{
 const f=fixture();f.setHit(f.body);assert.equal(f.fs.onAt(.9,.9,true),'on');
});
