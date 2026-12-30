// Start scripts/responsive-fixture.mjs first. Usage: HOMETV_PLAYWRIGHT_MODULE=... node scripts/verify-responsive.mjs [url] [screenshot dir]
const {default:pw,chromium=pw?.chromium}=await import(process.env.HOMETV_PLAYWRIGHT_MODULE||'playwright-core');
import {mkdir} from 'node:fs/promises';
const base=process.argv[2]||'http://127.0.0.1:8767',shots=process.argv[3]||new URL('../.local/responsive-verification',import.meta.url).pathname;
await mkdir(shots,{recursive:true});
const browser=await chromium.launch({headless:true,executablePath:'/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'});
let failed=0,passed=0;const check=(value,label)=>{value?passed++:failed++;console.log((value?'PASS ':'FAIL ')+label);};
const mobileAgent='Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 Chrome/124.0 Mobile Safari/537.36',tvAgent='Mozilla/5.0 (Linux; Android 14; Google TV) AppleWebKit/537.36 Chrome/124.0 Safari/537.36 HomeTVApp/1.1 AndroidTV';
async function start(options,admin=false){
 const context=await browser.newContext({hasTouch:true,...options});if(admin)await context.addCookies([{name:'hometv-fixture-admin',value:'1',url:base}]);
 const page=await context.newPage();page.setDefaultTimeout(6000);page.on('pageerror',e=>check(false,'page error: '+e.message));
 await page.goto(base);await page.waitForSelector('#main-content .gtv-tile');await page.waitForTimeout(400);return page;
}
const tab=(page,view)=>page.locator(`.mobile-tabs [data-view="${view}"]`);
const overflow=page=>page.evaluate(()=>document.documentElement.scrollWidth-innerWidth);
const overlap=page=>page.evaluate(()=>{const r=[...document.querySelectorAll('.gtv-grid>*')].slice(0,24).map(e=>e.querySelector('.gtv-art').getBoundingClientRect());return r.some((a,i)=>r.some((b,j)=>j>i&&a.right>b.left+1&&b.right>a.left+1&&a.bottom>b.top+1&&b.bottom>a.top+1));});
async function phone(width,height){
 const name=`${width}x${height}`,page=await start({viewport:{width,height},screen:{width,height},deviceScaleFactor:2,isMobile:true,userAgent:mobileAgent});
 check(await page.locator('.mobile-tabs button').count()===5&&await page.locator('.rail').count()===0,name+' five bottom tabs, no side rail');
 const length=await page.evaluate(()=>history.length);
 for(const view of ['tv','radio','external','favorites','home']){
  await tab(page,view).tap();await page.waitForTimeout(150);
  check(await overflow(page)<=0&&!await overlap(page),`${name} ${view} fits without overlap`);
  check(await page.evaluate(()=>!document.activeElement.matches('input')),`${name} ${view} does not open the keyboard`);
  await page.screenshot({path:`${shots}/${name}-${view}.png`});
 }
 check(await page.evaluate(()=>history.length)===length,name+' tabs add no history');
 const small=await page.evaluate(()=>[...document.querySelectorAll('button')].filter(e=>{const r=e.getBoundingClientRect();return r.width&&(r.height<44||r.width<44);}).map(e=>e.className||e.textContent));
 check(!small.length,name+' touch targets are at least 44px '+small.slice(0,3));
 await tab(page,'tv').tap();await page.evaluate(()=>scrollTo(0,document.documentElement.scrollHeight));await page.waitForTimeout(150);
 check(await page.evaluate(()=>{const last=[...document.querySelectorAll('#main-content button')].at(-1).getBoundingClientRect(),bar=document.querySelector('.mobile-tabs').getBoundingClientRect();return last.bottom<=bar.top;}),name+' last item clears the tabs');
 await page.locator('.mobile-top [data-view="settings"]').tap();await page.waitForSelector('dialog[open]');await page.screenshot({path:`${shots}/${name}-settings.png`});
 await page.goBack();await page.waitForTimeout(150);check(await page.locator('dialog[open]').count()===0&&await tab(page,'tv').getAttribute('aria-current')==='page',name+' Back closes settings and keeps the tab');
 await page.evaluate(()=>scrollTo(0,0));await page.locator('[data-channel-id="fixture-video"]').tap();await page.waitForSelector('.player');
 check(!await page.locator('.mobile-tabs').isVisible()&&!await page.locator('.mobile-top').isVisible(),name+' player hides the menus');await page.screenshot({path:`${shots}/${name}-player.png`});
 await page.goBack();await page.waitForTimeout(200);check(await page.locator('.player').count()===0&&await page.locator('.mobile-tabs').isVisible(),name+' Back returns from the player');
 await tab(page,'external').tap();await page.locator('.external-more').first().tap();await page.waitForSelector('dialog[open]');check(await overflow(page)<=0,name+' external actions fit');await page.screenshot({path:`${shots}/${name}-actions.png`});await page.goBack();
 await page.waitForTimeout(150);
 await tab(page,'home').tap();await page.evaluate(()=>{window.__unrelated=0;new MutationObserver(()=>{if([...document.querySelectorAll('.gtv-search~.gtv-grid .gtv-tile')].some(e=>!e.textContent.includes('채널')))window.__unrelated++;}).observe(document.querySelector('#main-content'),{childList:true,subtree:true});});await page.locator('.gtv-search input').fill('채널');await page.waitForTimeout(300);check(await page.locator('.gtv-grid .gtv-tile').count()===120&&await page.locator('.more-row button').isVisible(),name+' search shows 120 results and more');check(await page.evaluate(()=>window.__unrelated)===0,name+' search never flashes unrelated cards');
 await page.locator('.more-row button').tap();await page.waitForTimeout(150);check(await page.locator('.gtv-grid .gtv-tile').count()>120,name+' more results load');
 if(width<height){
  await page.setViewportSize({width:height,height:width});await page.waitForTimeout(250);check(await page.locator('.mobile-tabs').isVisible()&&await page.locator('.rail').count()===0&&await overflow(page)<=0,name+' rotation keeps the bottom tabs');
  await page.setViewportSize({width,height});await page.locator('.gtv-search input').focus();await page.waitForTimeout(100);await page.setViewportSize({width,height:height-320});await page.waitForTimeout(200);check(!await page.locator('.mobile-tabs').isVisible(),name+' keyboard hides the tabs');
  await page.setViewportSize({width,height});await page.waitForTimeout(200);check(await page.locator('.mobile-tabs').isVisible(),name+' closing the keyboard restores the tabs');
 }
 await page.context().close();
}
async function admin(){
 const page=await start({viewport:{width:360,height:740},screen:{width:360,height:740},deviceScaleFactor:2,isMobile:true,userAgent:mobileAgent},true);
 await page.locator('.mobile-top [data-view="settings"]').tap();await page.getByRole('button',{name:/관리자 화면/}).tap();await page.waitForSelector('.admin-row');
 const fits=()=>page.evaluate(()=>{const d=document.querySelector('dialog[open]');return d.scrollWidth<=d.clientWidth+1;});
 check(await fits(),'admin list fits 360px');await page.screenshot({path:`${shots}/admin-list.png`});
 await page.locator('[data-admin-action="edit"]').first().tap();await page.waitForSelector('.editor');check(await fits(),'admin editor fits 360px');
 await page.setViewportSize({width:360,height:420});const save=page.locator('.editor-footer .primary');await save.scrollIntoViewIfNeeded();const box=await save.boundingBox();check(box.y>=0&&box.y+box.height<=420,'save stays reachable above a keyboard');await page.screenshot({path:`${shots}/admin-editor.png`});await page.context().close();
}
async function tv(){
 const page=await start({viewport:{width:960,height:540},screen:{width:960,height:540},deviceScaleFactor:2,hasTouch:false,userAgent:tvAgent}),view=()=>page.evaluate(()=>document.activeElement?.dataset.view||document.activeElement?.dataset.channelId||document.activeElement?.textContent),press=async key=>{await page.keyboard.press(key);await page.waitForTimeout(90);};
 check(await view()==='home'&&await page.locator('.mobile-tabs').count()===0,'TV starts on the side menu');
 await press('ArrowDown');check(await view()==='tv','TV Down moves in the menu');await press('ArrowRight');
 const first=await view();check(await page.evaluate(()=>!!document.activeElement.closest('#main-content')),'TV Right enters content');
 await press('ArrowRight');check(await view()!==first,'TV Right moves to the next card');await page.screenshot({path:`${shots}/tv-list.png`});
 check(await page.evaluate(()=>{const s=getComputedStyle(document.activeElement.querySelector('.gtv-art')),l=getComputedStyle(document.activeElement.querySelector('.gtv-label'));return s.outlineStyle==='solid'&&parseFloat(s.outlineWidth)>=3&&l.backgroundColor!=='rgba(0, 0, 0, 0)';}),'TV selection is visible without shadows');
 for(let i=0;i<14;i++){await press('ArrowDown');if(!await page.evaluate(()=>{const r=document.activeElement.getBoundingClientRect();return r.top>=-1&&r.bottom<=innerHeight+1;})){check(false,'TV focus stays visible at step '+i);break;}}
 await page.screenshot({path:`${shots}/tv-iptv.png`});
 await page.goBack();await page.waitForTimeout(150);check(await view()==='tv','TV Back returns to the menu');
 await press('ArrowUp');check(await page.evaluate(()=>document.activeElement.matches('.rail-item')),'TV menu stays reachable');
 await press('ArrowRight');await page.keyboard.press('ArrowDown');await page.waitForTimeout(150);await page.screenshot({path:`${shots}/tv-home.png`});
 await page.evaluate(()=>document.querySelector('[data-view="tv"]').click());await page.waitForTimeout(250);await page.locator('[data-channel-id="fixture-video"]').focus();await press('Enter');await page.waitForSelector('.player');await page.waitForTimeout(200);
 await press('ArrowDown');const panel=await page.locator('.channel-panel').count();if(panel){await page.screenshot({path:`${shots}/tv-panel.png`});await page.goBack();await page.waitForTimeout(250);check(await page.locator('.player').count()===1&&await page.locator('.channel-panel').count()===0,'TV Back closes only the channel panel');}else check(false,'TV Down opens the channel panel');
 if(await page.locator('.player').count()){await page.goBack();await page.waitForTimeout(250);}check(await page.locator('.player').count()===0&&await view()==='fixture-video','TV Back returns to the same card');await page.context().close();
}
// Search opens only from Up on the Home menu item, never while moving through cards.
async function tvSearch(){
 const page=await start({viewport:{width:960,height:540},screen:{width:960,height:540},deviceScaleFactor:2,hasTouch:false,userAgent:tvAgent});
 const at=()=>page.evaluate(()=>{const a=document.activeElement;return a.closest('.gtv-search')?(a.matches('input')?'search':'clear'):a.closest('.rail')?'menu:'+a.dataset.view:a.closest('#main-content .gtv-tile')?'card':a.tagName;});
 const press=async key=>{await page.keyboard.press(key);await page.waitForTimeout(120);},hold=async(key,n)=>{for(let i=0;i<n;i++){await page.keyboard.down(key);await page.waitForTimeout(30);}await page.keyboard.up(key);await page.waitForTimeout(120);};
 const menu=async()=>{await page.evaluate(()=>document.querySelector('.rail [data-view="home"]').focus());await page.waitForTimeout(120);};
 await press('ArrowRight');check(await at()==='card','TV Right on Home enters the first card');await menu();
 await press('Enter');check(await at()==='card','TV OK on Home enters the first card');
 for(let i=0;i<4;i++)await press('ArrowDown');for(let i=0;i<8;i++)await press('ArrowUp');
 check(await at()==='card'&&await page.evaluate(()=>scrollY)===0,'TV repeated Up stops on the top cards');
 await press('ArrowDown');await hold('ArrowUp',8);check(await at()==='card','TV held Up stops on the top cards');
 await page.goBack();await page.waitForTimeout(200);check(await at()==='menu:home','TV Back returns from cards to Home');
 await press('ArrowUp');check(await at()==='search','TV Up on Home opens search');
 await press('ArrowLeft');check(await at()==='menu:home','TV Left leaves an empty search');
 await press('ArrowUp');await press('ArrowDown');check(await at()==='card','TV Down leaves search for the cards');
 await menu();for(let i=0;i<2;i++)await press('ArrowDown');await hold('ArrowUp',8);check(await at()==='menu:home','TV held Up in the menu stops on Home');
 await press('ArrowDown');await press('ArrowRight');for(let i=0;i<5;i++)await press('ArrowUp');check(await at()==='card','TV repeated Up on the TV page stays in the list');
 await page.evaluate(()=>document.querySelector('.rail [data-view="home"]').focus());await page.waitForTimeout(120);await press('ArrowUp');check(await at()==='search','TV Up on Home opens search from another page');
 if(await at()!=='search'){await page.context().close();return;}
 const locked=()=>page.evaluate(()=>document.activeElement.readOnly);
 check(await locked(),'TV search does not open the keyboard on focus');await press('Enter');check(await at()==='search'&&!await locked(),'TV OK on search starts typing');
 await page.keyboard.type('채널');await page.waitForTimeout(300);await press('ArrowLeft');check(await at()==='search','TV Left moves inside typed text');await press('ArrowRight');
 await press('ArrowRight');check(await at()==='clear','TV Right after the text reaches the clear button');await press('ArrowLeft');check(await at()==='search','TV Left returns from the clear button');
 await press('ArrowDown');const result=await at();await press('ArrowDown');await hold('ArrowUp',8);check(result==='card'&&await at()==='card','TV held Up stays in the results');
 await press('ArrowUp');check(await at()==='search','TV Up from the first results returns to search');
 await page.context().close();
}
async function phoneApp(){
 const context=await browser.newContext({viewport:{width:412,height:800},screen:{width:412,height:800},isMobile:true,hasTouch:true,userAgent:mobileAgent+' HomeTVApp/1.1'}),page=await context.newPage();
 await page.route('**/seed',route=>route.fulfill({contentType:'text/html',body:'ok'}));await page.goto(base+'/seed');await page.evaluate(()=>localStorage.setItem('hometv-tv','true'));
 await page.goto(base);await page.waitForSelector('#main-content .gtv-tile');check(await page.locator('.mobile-tabs').isVisible(),'phone app drops the TV mode saved by mistake');
 await page.evaluate(()=>localStorage.setItem('hometv-tv','true'));await page.reload();await page.waitForSelector('#main-content .gtv-tile');check(await page.locator('.rail').count()===1,'phone app keeps a TV mode chosen afterwards');await context.close();
}
async function desktop(){
 const page=await start({viewport:{width:560,height:800},screen:{width:1440,height:900},hasTouch:false});check(await page.locator('.rail').count()===1&&await page.locator('.mobile-tabs').count()===0,'narrow PC window keeps the PC menu');await page.context().close();
}
const jobs={360:()=>phone(360,740),390:()=>phone(390,844),430:()=>phone(430,932),land:()=>phone(844,390),admin,tv,tvSearch,desktop,phoneApp};
await Promise.all(Object.entries(jobs).map(([name,run])=>run().catch(e=>check(false,name+' stopped: '+e.message.split('\n').slice(0,3).join(' ')))));
await browser.close();console.log(`${passed} passed, ${failed} failed`);process.exitCode=failed?1:0;
