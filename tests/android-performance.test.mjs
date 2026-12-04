import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';

function fixture(asset,{home=false,count=0}={}){
 const timers=new Map(),listeners={},observers=[],styles=new Map();
 const stats={queries:0,styleReads:0,intervals:0,rectReads:0};
 let sequence=0;
 function node(tag='DIV'){
  const el={tagName:tag,nodeType:1,id:'',isConnected:true,parentElement:null,children:[],textContent:'',
   style:{setProperty(key,value){this[key]=value;}},classList:{add(){}},
   matches(selector){return selector.split(',').some(s=>s==='div'&&tag==='DIV'||s==='a'&&tag==='A'||s==='a[href]'&&tag==='A');},
   hasAttribute(){return false;},setAttribute(){},addEventListener(){},contains(){return false;},scrollIntoView(){},focus(){},
   appendChild(child){this.children.push(child);if(child.id)styles.set(child.id,child);},
   getBoundingClientRect(){stats.rectReads++;return {left:10,top:10,right:310,bottom:210,width:300,height:200};},
   querySelector(){return null;},querySelectorAll(){return [];}
  };return el;
 }
 const initial=Array.from({length:count},()=>node());
 const html=node('HTML'),body=node('BODY'),head=node('HEAD');
 body.querySelectorAll=()=>{stats.queries++;return initial;};
 const document={documentElement:html,body,head,readyState:'complete',hidden:false,activeElement:null,
  createElement:tag=>node(tag.toUpperCase()),getElementById:id=>styles.get(id),
  querySelectorAll:()=>initial,addEventListener:(name,fn)=>{listeners[name]=fn;}
 };
 const context={document,location:{hostname:'site.test',href:'https://site.test/'},URL,Map,Set,WeakSet,Date:{now:()=>0},
  innerWidth:1280,innerHeight:720,scrollY:0,
  HomeTVNative:{adblockOn:()=>true,isHomeHost:()=>home,adCss:()=>''},
  getComputedStyle:el=>{stats.styleReads++;return {position:el.position||'static',display:'block',visibility:'visible',opacity:'1'};},
  setTimeout:fn=>{const id=++sequence;timers.set(id,fn);return id;},clearTimeout:id=>timers.delete(id),
  setInterval:()=>{stats.intervals++;},
  requestAnimationFrame:fn=>{const id=++sequence;timers.set(id,fn);return id;},cancelAnimationFrame:id=>timers.delete(id),
  MutationObserver:class{constructor(fn){observers.push(fn);}observe(){}disconnect(){}},
  ResizeObserver:class{observe(){}unobserve(){}},
  addEventListener:(name,fn)=>{listeners[name]=fn;},scrollBy(){}
 };
 context.window=context;
 runInNewContext(readFileSync(new URL(`../android/app/src/main/assets/${asset}`,import.meta.url),'utf8'),context);
 const step=()=>{const first=timers.entries().next().value;if(first){timers.delete(first[0]);first[1]();}};
 const drain=()=>{let n=0;while(timers.size&&n++<100)step();assert.ok(n<100,'work queue must settle');};
 return {context,document,node,initial,stats,timers,listeners,observers,step,drain};
}

test('ad detection yields between batches and only inspects new subtrees after initial load',()=>{
 const f=fixture('adblock.js',{count:180});
 f.step();assert.ok(f.stats.styleReads<=60);assert.ok(f.timers.size,'large pages must yield to input');
 f.drain();assert.equal(f.stats.queries,1);
 const link=f.node('A');link.href='https://casino.example/';link.textContent='카지노';
 f.observers[0]([{target:f.document.body,addedNodes:[link]}]);f.drain();
 assert.equal(f.stats.queries,1,'DOM updates must not rescan the page');
 assert.equal(link.style.display,'none','new advertising links must still be hidden');
 assert.equal(f.timers.size,0,'no repeating idle work');
});

test('ad inspection pauses while hidden, resumes pending work, and preserves video containers',()=>{
 const f=fixture('adblock.js',{count:80});
 f.document.hidden=true;f.step();assert.equal(f.stats.styleReads,0);
 f.document.hidden=false;f.listeners.visibilitychange();f.drain();assert.ok(f.stats.styleReads>0);
 const player=f.node();player.position='fixed';player.textContent='카지노';player.querySelector=()=>({tagName:'VIDEO'});
 f.observers[0]([{target:f.document.body,addedNodes:[player]}]);f.drain();
 assert.notEqual(player.style.display,'none');
});

test('the home catalog never starts external ad inspection',()=>{
 const f=fixture('adblock.js',{home:true,count:180});
 assert.equal(f.stats.queries,0);assert.equal(f.timers.size,0);assert.equal(f.observers.length,0);
});

test('external remote focus has no idle polling and disabled focus never schedules redraws',()=>{
 const f=fixture('tvnav.js',{count:2});
 assert.equal(f.stats.intervals,0);assert.equal(f.timers.size,0);
 assert.equal(f.context.__tvnav.key('down'),'ok');
 assert.ok(f.context.__tvnav.current(),'remote selection still works');
 f.context.__tvnav.off();f.listeners.scroll();assert.equal(f.timers.size,0);
 f.context.__tvnav.on();f.listeners.scroll();assert.equal(f.timers.size,1);
 f.drain();assert.equal(f.timers.size,0);
});
