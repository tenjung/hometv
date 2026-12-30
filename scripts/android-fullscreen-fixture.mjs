// Local, silent fixtures for FullscreenInstrumentation. Never served by the production app.
// ffmpeg -f lavfi -i color=c=green:s=640x360:r=24 -t 8 -an -c:v libx264 -pix_fmt yuv420p /tmp/hometv-silent.mp4
// node scripts/android-fullscreen-fixture.mjs /tmp/hometv-silent.mp4
// adb reverse tcp:8765 tcp:8765; gradle -p android connectedDebugAndroidTest
import http from 'node:http';
import {readFileSync} from 'node:fs';
import {resolve,extname} from 'node:path';
const menuFixture=process.env.HOMETV_MENU_FIXTURE==='1';
const sources=Array.from({length:3},(_,source)=>({id:'source-'+source,name:'Fixture '+source,type:'m3u',channelCount:180,channels:Array.from({length:180},(_,i)=>({id:`source-${source}-${i}`,name:`Channel ${source}-${i}`,url:`https://example.test/${source}/${i}.m3u8`,logo:'',group:'Group '+i%6,tvgId:`fixture-${source}-${i}`}))}));
const video=readFileSync(process.argv[2]||'/tmp/hometv-silent.mp4');
const videoPage='<!doctype html><meta name="viewport" content="width=device-width"><style>body{margin:0;background:#123}video{width:100vw;height:85vh}</style><video src="/silent.mp4" autoplay loop playsinline></video>';
const externalSample={id:'fixture-external',title:'External fixture',subtitle:'',description:'',url:'https://example.org/?hometv-return-test',originalUrl:'https://example.org/?hometv-return-test',kind:'external',category:'vod',art:'custom',badge:'',verified:false,visible:true,order:2,alternatives:[{title:'Registered alternate',url:'https://example.org/?hometv-alternate-test'},{title:'Duplicate',url:'https://example.org/?hometv-alternate-test'},{title:'Invalid',url:'javascript:alert(1)'},{title:'Same as primary',url:'https://example.org/?hometv-return-test'}],revision:1};
const noAlternatives={...externalSample,id:'fixture-no-alternatives',title:'No alternatives',url:'https://example.net/',originalUrl:'https://example.net/',alternatives:[],order:3};
const sample={id:'fixture-video',title:'Silent test',subtitle:'',description:'',url:'http://127.0.0.1:8765/silent.mp4',originalUrl:'http://127.0.0.1:8765/silent.mp4',kind:'mp4',category:'live',art:'sample',badge:'',verified:false,visible:true,order:1,alternatives:[],revision:1};
http.createServer((req,res)=>{
 const path=new URL(req.url,'http://localhost').pathname;
 if(path==='/volume.html'){res.setHeader('Content-Type','text/html');res.end('<!doctype html><meta name="viewport" content="width=device-width"><style>body{margin:0;min-height:6000px;background:linear-gradient(#123,#abc)}video{width:320px;height:180px}#nested{position:fixed;left:30vw;top:30vh;width:40vw;height:40vh;overflow:auto;display:none}#nested div{height:4000px}</style><video src="/silent.mp4" muted loop playsinline></video><div id="nested"><div>Nested scroll</div></div>');}
 else if(path==='/gesture.html'){res.setHeader('Content-Type','text/html');res.end('<!doctype html><meta name="viewport" content="width=device-width"><style>body{margin:0;background:#123}video{width:100vw;height:70vh;display:block}button{position:absolute;left:5vw;top:82vh;width:200px;height:50px}</style><video src="/silent.mp4" autoplay loop playsinline></video><button onclick="buttonClicks++">Test button</button><script>window.clicks=0;window.buttonClicks=0;var video=document.querySelector("video");video.onclick=function(){clicks++;if(video.paused)video.play();else video.pause();}</script>');}
 else if(path==='/video.html'){res.setHeader('Content-Type','text/html');res.end(videoPage);}
 else if(path==='/iframe.html'){res.setHeader('Content-Type','text/html');res.end('<!doctype html><style>body{margin:0}iframe{width:100vw;height:85vh;border:0}</style><iframe src="http://localhost:8765/video.html"></iframe>');}
 else if(path==='/silent.mp4'){res.setHeader('Content-Type','video/mp4');res.end(video);}
 else if(path.startsWith('/api/')){res.setHeader('Content-Type','application/json');res.end(JSON.stringify(path==='/api/session'?{authenticated:true,admin:false}:path==='/api/channels'?{channels:[sample,externalSample,noAlternatives]}:{sources:menuFixture?sources:[]}));}
 else {try{const file=resolve('dist/client','.'+(path==='/'?'/index.html':path));if(!file.startsWith(resolve('dist/client')+'/'))throw Error();res.setHeader('Content-Type',({'.html':'text/html','.js':'text/javascript','.css':'text/css'})[extname(file)]||'application/octet-stream');res.end(readFileSync(file));}catch{res.statusCode=404;res.end();}}
}).listen(8765,'0.0.0.0',()=>console.log('Silent fullscreen fixtures: http://localhost:8765'));
