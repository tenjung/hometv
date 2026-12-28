import {test} from 'node:test';
import assert from 'node:assert/strict';
import {handleApi,validateChannel} from '../worker/api.mjs';
import {localDB} from '../scripts/local-db.mjs';

function fixture(t){const DB=localDB(':memory:');t.after(()=>DB.close());const env={DB,FAMILY_PIN:'482619',ADMIN_PIN:'73825194',SESSION_SECRET:'test-secret-is-at-least-thirty-two-characters',IPTV_DEFAULTS:'off'};
 const call=async(path,method='GET',payload,cookie='',origin='https://home.test')=>{const r=await handleApi(new Request('https://home.test/api'+path,{method,headers:{'Content-Type':'application/json',...(method!=='GET'?{Origin:origin}:{}),Cookie:cookie,'CF-Connecting-IP':'192.0.2.5'},...(payload!==undefined?{body:JSON.stringify(payload)}:{})}),env);return{status:r.status,body:await r.json(),cookie:r.headers.get('Set-Cookie')?.split(';')[0],headers:r.headers};};
 const login=async(role='family')=>{const r=await call('/login','POST',{role,pin:role==='admin'?env.ADMIN_PIN:env.FAMILY_PIN});assert.equal(r.status,200);return r.cookie;};return {env,call,login};}
const content={title:'테스트 채널',subtitle:'새 링크',category:'live',kind:'external',url:'https://example.com/watch',art:'custom',visible:true,order:10,description:'',alternatives:[]};

test('external registration uses the external menu even with the old live default',async t=>{
 const {call,login}=fixture(t),admin=await login('admin');
 await call('/channels');
 const created=await call('/admin/channels','POST',content,admin);
 assert.equal(created.status,201);
 assert.equal(created.body.channel.category,'vod');
 assert.ok((await call('/channels')).body.channels.some(c=>c.id===created.body.channel.id));
 const updated=await call('/admin/channels/'+created.body.channel.id,'PUT',{...created.body.channel,category:'live'},admin);
 assert.equal(updated.status,200);
 assert.equal(updated.body.channel.category,'vod');
 assert.ok((await call('/channels')).body.channels.some(c=>c.id===created.body.channel.id));
 const direct=validateChannel({...content,kind:'hls',permission:true});
 assert.equal(direct.category,'live');
});

test('version 4 upgrade adds the drama directory without duplicating or overwriting existing links',async t=>{
 const {env,call,login}=fixture(t);
 const admin=await login('admin');
 await env.DB.batch([
  env.DB.prepare('INSERT INTO settings (key,value) VALUES (?,?)').bind('catalog_version','4'),
  env.DB.prepare('INSERT INTO channels (id,payload,revision,updated_at) VALUES (?,?,1,?)').bind('drama-links',JSON.stringify({...content,title:'내 주소월드',category:'vod',url:'https://wdwd18.com/bbs/ContentsList.php?idx=5'}),Date.now())
 ]);
 const first=(await call('/channels','GET',undefined,admin)).body.channels;
 assert.equal(first.length,3);
 assert.equal(first.find(c=>c.id==='drama-links').url,'https://wdwd18.com/bbs/ContentsList.php?idx=5');
 assert.equal(first.find(c=>c.id==='drama-jusohot').url,'https://jusohot7.com/');
 assert.equal(first.find(c=>c.id==='drama-yugiyu').url,'https://yugiyu8.com/drama');
 assert.equal((await call('/channels','GET',undefined,admin)).body.channels.length,3);
});

test('family view opens without a PIN while management still needs the admin PIN',async t=>{const {call,env}=fixture(t);const s=await call('/session');assert.equal(s.body.authenticated,true);assert.equal(s.body.admin,false);const list=await call('/channels');assert.equal(list.status,200);assert.ok(list.body.channels.length>0);assert.ok(list.body.channels.every(c=>c.visible));assert.equal((await call('/iptv')).status,200);for(const [path,method,payload] of [['/admin/channels','POST',content],['/admin/reports','GET'],['/admin/iptv','GET'],['/admin/pin','PUT',{role:'admin',pin:'111111',currentPin:'x'}]])assert.equal((await call(path,method,payload)).status,403,path);const r=await call('/login','POST',{role:'admin',pin:env.ADMIN_PIN});assert.equal(r.status,200);assert.match(r.headers.get('Set-Cookie'),/HttpOnly; SameSite=Strict/);assert.match(r.headers.get('Set-Cookie'),/Secure/);assert.equal(r.headers.get('Cache-Control'),'no-store');assert.equal((await call('/session','GET',undefined,r.cookie)).body.admin,true);});
test('the service still runs when no family PIN is configured',async t=>{const {call,env}=fixture(t);delete env.FAMILY_PIN;assert.equal((await call('/channels')).status,200);assert.equal((await call('/admin/channels','POST',content)).status,403);});
test('anyone can report a playback problem once per channel and day',async t=>{const {call,login}=fixture(t);await call('/channels');assert.equal((await call('/reports','POST',{channelId:'solo',reason:'playback'})).status,200);assert.equal((await call('/reports','POST',{channelId:'solo',reason:'link'})).status,200);const admin=await login('admin');assert.equal((await call('/admin/reports','GET',undefined,admin)).body.reports.length,1);});
test('family PIN cannot change catalog, PINs, or read reports',async t=>{const {call,login}=fixture(t);const cookie=await login();for(const [path,method,payload] of [['/admin/channels','POST',content],['/admin/reports','GET'],['/admin/pin','PUT',{role:'admin',pin:'111111'}]])assert.equal((await call(path,method,payload,cookie)).status,403);});
test('cross-origin writes fail even with an admin cookie',async t=>{const {call,login}=fixture(t);const cookie=await login('admin');assert.equal((await call('/admin/channels','POST',content,cookie,'https://attacker.test')).status,403);});
test('seed appears once and explicit deletion survives reload',async t=>{const {call,login}=fixture(t);const cookie=await login('admin');const before=(await call('/channels','GET',undefined,cookie)).body.channels;assert.equal(before.length,56);const solo=before.find(c=>c.id==='solo');assert.equal((await call('/admin/channels/solo','DELETE',{revision:solo.revision},cookie)).status,200);const after=(await call('/channels','GET',undefined,cookie)).body.channels;assert.equal(after.length,55);assert.equal(after.some(c=>c.id==='solo'),false);});
test('create/update/hide and stale revision protection work across sessions',async t=>{const {call,login}=fixture(t);const admin=await login('admin'),family=await login();await call('/channels','GET',undefined,admin);const created=await call('/admin/channels','POST',content,admin);assert.equal(created.status,201);const c=created.body.channel;const changed=await call('/admin/channels/'+c.id,'PUT',{...c,visible:false},admin);assert.equal(changed.status,200);assert.equal((await call('/admin/channels/'+c.id,'PUT',c,admin)).status,409);assert.equal((await call('/channels','GET',undefined,family)).body.channels.some(x=>x.id===c.id),false);assert.equal((await call('/channels','GET',undefined,admin)).body.channels.find(x=>x.id===c.id).visible,false);});
test('untrusted URL protocols and internal streams without permission are rejected',async t=>{const {call,login}=fixture(t);const cookie=await login('admin');for(const url of ['javascript:alert(1)','http://example.com','https://user:pass@example.com'])assert.equal((await call('/admin/channels','POST',{...content,url},cookie)).status,400);assert.equal((await call('/admin/channels','POST',{...content,kind:'hls'},cookie)).status,400);assert.equal((await call('/admin/channels','POST',{...content,kind:'hls',permission:true},cookie)).status,201);assert.throws(()=>validateChannel({...content,alternatives:[{title:'oops',url:'data:text/html,test'}]}));});
test('reports are persisted, deduplicated, restricted, and can be resolved',async t=>{const {call,login}=fixture(t);const family=await login(),admin=await login('admin');await call('/channels','GET',undefined,family);for(let i=0;i<2;i++)assert.equal((await call('/reports','POST',{channelId:'solo',reason:'bot'},family)).status,200);assert.equal((await call('/reports','POST',{channelId:'missing',reason:'bot'},family)).status,404);const reports=(await call('/admin/reports','GET',undefined,admin)).body.reports;assert.equal(reports.length,1);assert.equal(reports[0].reason,'bot');await call('/admin/reports','DELETE',{id:reports[0].id},admin);assert.equal((await call('/admin/reports','GET',undefined,admin)).body.reports.length,0);});
test('changing family PIN invalidates old family sessions but retains admin access',async t=>{const {call,login}=fixture(t);const family=await login(),admin=await login('admin');assert.equal((await call('/admin/pin','PUT',{role:'family',pin:'629384',currentPin:'wrong'},admin)).status,403);assert.equal((await call('/admin/pin','PUT',{role:'family',pin:'629384',currentPin:'73825194'},admin)).status,200);assert.equal((await call('/channels','GET',undefined,family)).status,200);assert.equal((await call('/channels','GET',undefined,admin)).status,200);assert.equal((await call('/login','POST',{pin:'482619'})).status,401);assert.equal((await call('/login','POST',{pin:'629384'})).status,200);});
test('changing admin PIN renews current cookie and invalidates other admin sessions',async t=>{const {call,login}=fixture(t);const old=await login('admin');const updated=await call('/admin/pin','PUT',{role:'admin',pin:'91736284',currentPin:'73825194'},old);assert.equal(updated.status,200);assert.equal((await call('/admin/reports','GET',undefined,old)).status,403);assert.equal((await call('/admin/reports','GET',undefined,updated.cookie)).status,200);});
test('PIN guessing is rate limited by persisted attempts',async t=>{const {call}=fixture(t);for(let i=0;i<8;i++)assert.equal((await call('/login','POST',{pin:'000000'})).status,401);const blocked=await call('/login','POST',{pin:'482619'});assert.equal(blocked.status,429);assert.ok(Number(blocked.headers.get('Retry-After'))>0);});
test('tampered sessions never grant admin and oversized JSON is rejected',async t=>{const {call,login}=fixture(t);const cookie=await login('admin');assert.equal((await call('/admin/reports','GET',undefined,cookie+'broken')).status,403);assert.equal((await call('/session','GET',undefined,cookie+'broken')).body.admin,false);assert.equal((await call('/login','POST',{pin:'123456',padding:'x'.repeat(17000)})).status,413);});

test('family and admin may share a PIN while sessions retain their selected role',async t=>{const {call,login}=fixture(t);const oldFamily=await login(),oldAdmin=await login('admin');assert.equal((await call('/admin/pin','PUT',{role:'family',pin:'629384',currentPin:'73825194'},oldAdmin)).status,200);const changed=await call('/admin/pin','PUT',{role:'admin',pin:'629384',currentPin:'73825194'},oldAdmin);assert.equal(changed.status,200);assert.equal((await call('/channels','GET',undefined,oldFamily)).status,200);assert.equal((await call('/admin/reports','GET',undefined,oldAdmin)).status,403);const family=await call('/login','POST',{role:'family',pin:'629384'}),admin=await call('/login','POST',{role:'admin',pin:'629384'});assert.equal(family.status,200);assert.equal(family.body.admin,false);assert.equal(admin.status,200);assert.equal(admin.body.admin,true);assert.equal((await call('/admin/reports','GET',undefined,family.cookie)).status,403);assert.equal((await call('/admin/reports','GET',undefined,admin.cookie)).status,200);});
test('catalog upgrade adds new KBS channels once without restoring deleted seeds',async t=>{const {env,call,login}=fixture(t);const now=Date.now();await env.DB.batch([env.DB.prepare('INSERT INTO channels (id,payload,revision,updated_at) VALUES (?,?,1,?)').bind('kbs',JSON.stringify({title:'KBS 온에어',category:'live',kind:'external',url:'https://onair.kbs.co.kr/',visible:true,order:3,alternatives:[]}),now),env.DB.prepare("INSERT INTO settings (key,value) VALUES ('catalog_initialized','1')")]);const cookie=await login('admin');const list=(await call('/channels','GET',undefined,cookie)).body.channels;assert.equal(list.some(c=>c.id==='solo'),false);assert.equal(list.filter(c=>c.kind==='kbs-live').length,12);assert.ok(list.every(c=>!('since' in c)));const one=list.find(c=>c.id==='kbs-11');assert.equal((await call('/admin/channels/kbs-11','DELETE',{revision:one.revision},cookie)).status,200);assert.equal((await call('/channels','GET',undefined,cookie)).body.channels.some(c=>c.id==='kbs-11'),false);});
test('KBS direct playback only accepts official catalog channel pages',()=>{const base={...content,kind:'kbs-live',permission:true};assert.throws(()=>validateChannel({...base,url:'https://example.com/live.m3u8'}));assert.throws(()=>validateChannel({...base,category:'vod',url:'https://onair.kbs.co.kr/index.html?sname=onair&stype=live&ch_code=11&ch_type=globalList'}));assert.equal(validateChannel({...base,url:'https://onair.kbs.co.kr/index.html?sname=onair&stype=live&ch_code=11&ch_type=globalList'}).kind,'kbs-live');});


test('family catalog shows custom replay directories and hides gated broadcaster links while admin retains records',async t=>{
 const {call,login}=fixture(t),admin=await login('admin');
 const before=(await call('/channels','GET',undefined,admin)).body.channels;
 const family=(await call('/channels')).body.channels;
 for(const id of ['sbs','ott-wavve','ott-tving','kbs-vod']){
  assert.ok(before.some(c=>c.id===id),id+' retained');assert.ok(!family.some(c=>c.id===id),id+' excluded');
 }
 const payload={...content,category:'vod',verified:true};
 const created=(await call('/admin/channels','POST',payload,admin)).body.channel;
 assert.ok((await call('/channels')).body.channels.some(c=>c.id===created.id));
 for(const id of ['drama-links','drama-jusohot','drama-yugiyu'])assert.ok((await call('/channels')).body.channels.some(c=>c.id===id),id);
 const playbackCheck={anonymous:true,played:true,url:created.url,checkedAt:'2026-12-28T00:00:00Z'};
 assert.equal((await call('/admin/channels/'+created.id,'PUT',{...created,playbackCheck},admin)).status,200);
 assert.ok((await call('/channels')).body.channels.some(c=>c.id===created.id));
 assert.throws(()=>validateChannel({...payload,playbackCheck:{...playbackCheck,url:'https://different.test'}}));
});
