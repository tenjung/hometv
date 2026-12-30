import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';

function fixture(){
 const events={},docEvents={},videos=[],audible=[],playback=[],observers=[];
 const document={documentElement:{classList:{toggle(){}}},querySelectorAll:()=>videos,
  addEventListener:(name,fn)=>docEvents[name]=fn};
 const scrolls=[];
 const ctx={document,innerWidth:1280,innerHeight:720,scrollBy:(x,y)=>scrolls.push([x,y]),getComputedStyle:el=>({overflowY:el.overflowY}),HomeTVNative:{media:(_,on)=>audible.push(on),playback:(_,on)=>playback.push(on)},
  addEventListener:(name,fn)=>events[name]=fn,
  MutationObserver:class {constructor(fn){observers.push(fn);}observe(){}},
  setInterval(){throw Error('Playback detection must stay event-driven');}};
 ctx.window=ctx;ctx.parent=ctx;
 runInNewContext(readFileSync(new URL('../android/app/src/main/assets/hidebars.js',import.meta.url),'utf8'),ctx);
 const video=()=>{const v={tagName:'VIDEO',isConnected:true,paused:true,ended:false,muted:true,volume:1};videos.push(v);return v;};
 return {ctx,document,scrolls,events,docEvents,audible,playback,video,observers,emit:(name,v)=>docEvents[name]({target:v})};
}

test('muted playback selects volume mode without changing audible fullscreen detection',()=>{
 const f=fixture(),v=f.video();v.paused=false;f.emit('play',v);
 assert.deepEqual(f.playback,[true]);assert.deepEqual(f.audible,[]);
 v.muted=false;f.emit('volumechange',v);assert.deepEqual(f.audible,[true]);assert.deepEqual(f.playback,[true]);
 v.volume=0;f.emit('volumechange',v);assert.deepEqual(f.audible,[true,false]);assert.deepEqual(f.playback,[true]);
 v.paused=true;f.emit('pause',v);assert.deepEqual(f.playback,[true,false]);
});

test('multiple videos, removed players, end and history navigation cannot leave stale playback state',()=>{
 const f=fixture(),a=f.video(),b=f.video();
 a.paused=false;f.emit('playing',a);b.paused=false;f.emit('playing',b);
 a.paused=true;f.emit('pause',a);assert.deepEqual(f.playback,[true]);
 b.isConnected=false;f.observers[0]();assert.deepEqual(f.playback,[true,false]);
 a.paused=false;f.emit('play',a);f.events.pagehide();assert.deepEqual(f.playback,[true,false,true,false]);
 f.events.pageshow();assert.equal(f.playback.at(-1),true);
 a.ended=true;f.emit('ended',a);assert.equal(f.playback.at(-1),false);
});

test('cursor scroll targets an inner pane, forwards iframe coordinates, and ignores unrelated message senders',()=>{
 const f=fixture(),pane={scrollHeight:2000,clientHeight:200,scrollTop:0,overflowY:'auto',parentElement:f.document.documentElement};
 f.document.elementFromPoint=()=>pane;
 f.ctx.__homeTvScrollAt(.5,.5,1,true);assert.ok(pane.scrollTop>0);assert.equal(f.scrolls.length,0);
 const messages=[];
 f.document.elementFromPoint=()=>({tagName:'IFRAME',contentWindow:{postMessage:value=>messages.push(value),get document(){throw Error('cross-origin frame DOM accessed');}},getBoundingClientRect:()=>({left:320,top:180,width:640,height:360})});
 f.ctx.__homeTvScrollAt(.5,.5,-1,true);assert.equal(messages.length,1);assert.equal(messages[0].homeTvScroll.x,.5);assert.equal(messages[0].homeTvScroll.direction,-1);
 const parent={};f.ctx.parent=parent;
 f.document.elementFromPoint=()=>null;
 f.events.message({source:{},data:{homeTvScroll:{x:.5,y:.5,direction:1}}});assert.equal(f.scrolls.length,0);
 f.events.message({source:parent,data:{homeTvScroll:{x:.5,y:.5,direction:1}}});assert.equal(f.scrolls.length,1);
 f.events.message({source:parent,data:{homeTvScroll:{x:.5,y:.5,direction:Infinity}}});assert.equal(f.scrolls.length,1);
});
