// Usage: HOMETV_PLAYWRIGHT_MODULE=... node scripts/measure-responsive.mjs http://127.0.0.1:8767 [runs] [tv|mobile]
// Compares builds on this computer with 6x CPU throttling; the numbers are not real TV timings.
const {default:pw,chromium=pw?.chromium}=await import(process.env.HOMETV_PLAYWRIGHT_MODULE||'playwright-core');
const base=process.argv[2]||'http://127.0.0.1:8767',runs=Number(process.argv[3])||5;
const browser=await chromium.launch({headless:true,executablePath:'/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'});
const profiles={
 tv:{viewport:{width:960,height:540},deviceScaleFactor:2,userAgent:'Mozilla/5.0 (Linux; Android 14; Google TV) AppleWebKit/537.36 Chrome/124.0 Safari/537.36 HomeTVApp/1.1 AndroidTV'},
 mobile:{viewport:{width:390,height:844},deviceScaleFactor:3,isMobile:true,hasTouch:true,userAgent:'Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36'}
};
const results={};const add=(k,v)=>(results[k]??=[]).push(v);
const settle=page=>page.waitForTimeout(300);
for(const [name,options] of Object.entries(profiles).filter(([name])=>!process.argv[4]||process.argv[4]===name))for(let run=0;run<runs;run++){
 const context=await browser.newContext(options),page=await context.newPage(),cdp=await context.newCDPSession(page);
 await cdp.send('Emulation.setCPUThrottlingRate',{rate:6});
 await page.addInitScript(()=>{
  window.__timed=async action=>{const start=performance.now();action();await new Promise(done=>requestAnimationFrame(()=>setTimeout(done,0)));return performance.now()-start;};
  window.__shown=async action=>{const start=performance.now();let last=start;const watch=new MutationObserver(()=>requestAnimationFrame(()=>setTimeout(()=>{last=performance.now();},0)));watch.observe(document.querySelector('#main-content'),{childList:true,subtree:true});action();await new Promise(done=>setTimeout(done,700));watch.disconnect();return last-start;};
  window.__long=[];new PerformanceObserver(list=>{for(const e of list.getEntries())window.__long.push(e.duration);}).observe({type:'longtask',buffered:true});
 });
 await page.goto(base);await page.waitForSelector('#main-content .gtv-tile');
 add(name+' 첫 카드 표시',await page.evaluate(()=>performance.now()));
 await page.waitForFunction(()=>document.querySelectorAll('#main-content .gtv-row').length>=6);await settle(page);
 add(name+' 첫 화면 긴 작업 합계',await page.evaluate(()=>window.__long.reduce((a,b)=>a+b,0)));
 const input=value=>page.evaluate(v=>window.__timed(()=>{const el=document.querySelector('.gtv-search input');Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));}),value);
 for(const q of ['삼성','채널']){add(name+' 검색 입력',await input(q));await settle(page);}
 await input('');await settle(page);
 add(name+' 검색 결과 표시',await page.evaluate(()=>window.__shown(()=>{const el=document.querySelector('.gtv-search input');Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(el,'채');el.dispatchEvent(new Event('input',{bubbles:true}));})));
 add(name+' 검색 카드 수(개)',await page.locator('#main-content .gtv-tile').count());
 await input('');await settle(page);
 await page.evaluate(()=>document.querySelector('[data-view="tv"]').click());await page.waitForSelector('.iptv-groups');await settle(page);
 for(const at of [4,3,0])add(name+' 소스 전환',await page.evaluate(n=>window.__timed(()=>document.querySelector('[aria-label="IPTV 재생 목록"]').querySelectorAll('button')[n].click()),at)),await settle(page);
 if(name==='tv'){
  await page.evaluate(()=>document.querySelector('[data-channel-id="source-0-0"]').focus());await settle(page);
  const cost=async()=>(await cdp.send('Performance.getMetrics')).metrics.filter(m=>['ScriptDuration','LayoutDuration','RecalcStyleDuration'].includes(m.name)).reduce((n,m)=>n+m.value*1000,0);
  await cdp.send('Performance.enable');const started=await cost();
  for(const key of ['ArrowRight','ArrowDown','ArrowRight','ArrowDown','ArrowLeft','ArrowUp','ArrowDown','ArrowRight']){
   add('tv 방향키(목록)',await page.evaluate(k=>window.__timed(()=>document.activeElement.dispatchEvent(new KeyboardEvent('keydown',{key:k,bubbles:true,cancelable:true}))),key));await page.waitForTimeout(80);
  }
  // Frame timing hides work shorter than one frame, so record the work itself too.
  add('tv 방향키 8회 처리 비용',await cost()-started);
 }
 // A resumed WebView normally reports both events together.
 const before=(await (await fetch(base+'/fixture/requests')).json()).length;
 await page.evaluate(()=>{document.dispatchEvent(new Event('visibilitychange'));window.dispatchEvent(new Event('focus'));});await page.waitForTimeout(400);
 add(name+' 복귀 요청 수(개)',(await (await fetch(base+'/fixture/requests')).json()).slice(before).filter(p=>p==='/api/channels'||p==='/api/iptv').length);
 await context.close();
}
await browser.close();
console.log('| 항목 | 중앙값 | 가장 느림 | 표본 |\n|---|---:|---:|---:|');
for(const [key,values] of Object.entries(results)){const v=[...values].sort((a,b)=>a-b),unit=key.includes('(개)')?'개':'ms';console.log(`| ${key} | ${Math.round(v[Math.floor(v.length/2)])}${unit} | ${Math.round(v.at(-1))}${unit} | ${v.length} |`);}
