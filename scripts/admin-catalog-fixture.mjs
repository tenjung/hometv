// In-memory administrator fixture. Binds to localhost and never opens the application DB.
// Run from the project root: node scripts/admin-catalog-fixture.mjs
import http from 'node:http';
import {readFileSync} from 'node:fs';
import {build} from 'esbuild';
import {seeds} from '../shared/seeds.mjs';

const base={subtitle:'',description:'',kind:'external',category:'vod',originalUrl:'',art:'custom',badge:'',verified:false,visible:true,alternatives:[],revision:1,permission:true,access:'free'};
const initial=Array.from({length:70},(_,i)=>({...base,id:'external-'+i,title:'외부 사이트 '+String(i).padStart(2,'0'),url:'https://example.org/page/'+i,order:i+1,
 visible:i%7!==0,access:i%11===0?'login':'free',originalUrl:'https://origin.example.org/'+i,alternatives:[{title:'대체 주소',url:'https://backup.example.org/'+i}]}));
initial.push({...initial[5],id:'duplicate',title:'중복 저장 항목'});
initial.push({...base,id:'tv-fixture',title:'TV 테스트',kind:'hls',category:'live',url:'https://example.org/tv.m3u8',order:80});
initial.push({...base,id:'sample-fixture',title:'다시보기 테스트',kind:'mp4',url:'https://example.org/sample.mp4',order:81});
initial.push({...seeds.find(c=>c.id==='kbs-21'),revision:1,permission:true});
let channels=structuredClone(initial),failNext=false,writes=[];
const bundle=await build({stdin:{loader:'tsx',resolveDir:process.cwd(),contents:`
 import {useEffect,useState} from 'react';
 import {createRoot} from 'react-dom/client';
 import {Manage} from './src/Manage';
 import {Dialog,useRemoteNavigation} from './src/lib';
 function Fixture(){
  useRemoteNavigation();const [channels,setChannels]=useState([]),[toast,setToast]=useState('');
  async function load(){const response=await fetch('/api/channels');if(!response.ok)throw Error('목록 갱신 실패');setChannels((await response.json()).channels);}
  useEffect(()=>{void load();document.documentElement.classList.toggle('tv-mode',new URLSearchParams(location.search).has('tv'));},[]);
  return <><Dialog title="링크 및 설정 관리" wide onClose={()=>{}}><Manage channels={channels} onChange={load} onClose={()=>{}} onToast={setToast}/></Dialog><output id="fixture-toast">{toast}</output></>;
 }
 createRoot(document.getElementById('root')).render(<Fixture/>);
 `},bundle:true,format:'esm',jsx:'automatic',write:false,define:{'process.env.NODE_ENV':'"production"'}});
const javascript=bundle.outputFiles[0].text,css=readFileSync('src/styles.css');
http.createServer(async(req,res)=>{
 const path=new URL(req.url,'http://localhost').pathname;
 const json=(value,status=200)=>{res.writeHead(status,{'Content-Type':'application/json'});res.end(JSON.stringify(value));};
 if(path==='/fixture/reset'){channels=structuredClone(initial);writes=[];failNext=false;return json({ok:true});}
 if(path==='/fixture/fail-next'){failNext=true;return json({ok:true});}
 if(path==='/fixture/writes')return json(writes);
 if(path==='/api/channels')return json({channels});
 if(path.startsWith('/api/admin/channels/')||path==='/api/admin/channels'){
  let body='';for await(const chunk of req)body+=chunk;
  const data=JSON.parse(body),id=decodeURIComponent(path.split('/').at(-1)),existing=channels.find(c=>c.id===id);
  if(failNext){failNext=false;return json({error:'테스트 저장 실패: 입력을 유지하세요.'},503);}
  if(existing&&data.revision!==existing.revision)return json({error:'다른 곳에서 수정한 항목입니다.'},409);
  writes.push({method:req.method,id});
  if(req.method==='DELETE')channels=channels.filter(c=>c.id!==id);
  else if(req.method==='PUT')channels=channels.map(c=>c.id===id?{...data,id,revision:c.revision+1}:c);
  else channels.push({...data,id:'created-fixture',revision:1});
  channels.sort((a,b)=>a.order-b.order||a.title.localeCompare(b.title,'ko'));
  return json({ok:true});
 }
 if(path==='/api/admin/iptv'||path==='/api/iptv')return json({sources:[]});
 if(path==='/fixture.js'){res.writeHead(200,{'Content-Type':'text/javascript'});return res.end(javascript);}
 if(path==='/fixture.css'){res.writeHead(200,{'Content-Type':'text/css'});return res.end(css);}
 if(path!=='/'){res.writeHead(404);return res.end();}
 res.writeHead(200,{'Content-Type':'text/html'});res.end('<!doctype html><html lang="ko"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><link rel="stylesheet" href="/fixture.css"><div id="root"></div><script type="module" src="/fixture.js"></script></html>');
}).listen(8766,'127.0.0.1',()=>console.log('In-memory admin fixture: http://127.0.0.1:8766'));
