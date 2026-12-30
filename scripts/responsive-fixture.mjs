// In-memory catalog for layout and performance checks. Localhost only; never opens the application DB.
// Usage: node scripts/responsive-fixture.mjs [client build directory] [port]
import http from 'node:http';
import {readFileSync} from 'node:fs';
import {resolve,extname,sep} from 'node:path';
import {seeds} from '../shared/seeds.mjs';
const root=resolve(process.argv[2]||'dist/client'),port=Number(process.argv[3])||8767;
const base={subtitle:'',description:'',art:'custom',badge:'',verified:false,visible:true,alternatives:[],revision:1,permission:true,access:'free'};
const channels=[...seeds.map(c=>({...base,...c})),
 ...Array.from({length:8},(_,i)=>({...base,id:'fixture-external-'+i,title:'다시보기 모음 '+(i+1),subtitle:'직접 등록한 주소',kind:'external',category:'vod',url:`https://example.org/${i}`,originalUrl:`https://example.org/${i}`,order:500+i,alternatives:[{title:'대체 주소',url:`https://example.net/${i}`}]})),
 {...base,id:'fixture-video',title:'재생 확인용 채널',subtitle:'소리 없는 영상',kind:'mp4',category:'live',url:`http://127.0.0.1:${port}/silent.mp4`,originalUrl:`http://127.0.0.1:${port}/silent.mp4`,order:1}];
// Same source sizes as the production lists when this fixture was written.
const sources=[['삼성 TV 플러스',151,11,true],['국내 채널',72,12],['지역 채널',55,12],['해외 채널',101,1],['음악·영화 채널',174,1]].map(([name,count,groups,hasEpg],s)=>({
 id:'source-'+s,name,type:s?'m3u':'samsung',channelCount:count,hasEpg:!!hasEpg,
 channels:Array.from({length:count},(_,i)=>({id:`source-${s}-${i}`,name:`${name} ${i+1}`,url:`https://example.test/${s}/${i}.m3u8`,logo:`http://127.0.0.1:${port}/logo/${s}-${i}.svg`,group:groups>1?'분류 '+(i%groups+1):'',tvgId:`fixture-${s}-${i}`}))}));
let requests=[];
const types={'.html':'text/html; charset=utf-8','.js':'text/javascript','.css':'text/css'};
http.createServer((req,res)=>{
 const url=new URL(req.url,'http://localhost'),path=url.pathname;
 const json=value=>{res.setHeader('Content-Type','application/json');res.setHeader('Cache-Control','no-store');res.end(JSON.stringify(value));};
 if(path==='/fixture/requests')return json(requests);
 if(path==='/fixture/reset'){requests=[];return json({ok:true});}
 if(path.startsWith('/api/')){
  requests.push(path);
  if(path==='/api/session')return json({authenticated:true,admin:url.searchParams.has('admin')||/hometv-fixture-admin/.test(req.headers.cookie||'')});
  if(path==='/api/channels')return json({channels});
  if(path==='/api/iptv')return json({sources});
  if(path==='/api/admin/iptv')return json({sources:[]});
  if(path==='/api/iptv/epg'){const hour=3600000,start=Math.floor(Date.now()/hour)*hour;return json({programs:Object.fromEntries((url.searchParams.get('ids')||'').split(',').map(id=>[id,[{s:start,e:start+hour,t:'지금 방송 중인 프로그램',d:''},{s:start+hour,e:start+2*hour,t:'다음 프로그램',d:''}]]))});}
  return json({ok:true});
 }
 if(path.startsWith('/logo/')){const hue=[...path].reduce((n,c)=>n*31+c.charCodeAt(0)|0,7)%360;res.setHeader('Content-Type','image/svg+xml');return res.end(`<svg xmlns="http://www.w3.org/2000/svg" width="320" height="180"><rect width="320" height="180" rx="20" fill="hsl(${Math.abs(hue)} 45% 45%)"/><circle cx="160" cy="90" r="50" fill="#fff8"/></svg>`);}
 const file=resolve(root,'.'+(path==='/'?'/index.html':path));
 try{if(!file.startsWith(root+sep))throw Error();const data=readFileSync(file);res.setHeader('Content-Type',types[extname(file)]||'application/octet-stream');res.end(data);}catch{res.statusCode=404;res.end();}
}).listen(port,'127.0.0.1',()=>console.log(`Responsive fixture: http://127.0.0.1:${port} (${root})`));
