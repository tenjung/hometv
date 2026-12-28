import {test} from 'node:test';
import assert from 'node:assert/strict';
import {viewingCatalog,watchable,menuGroup,mainMenus} from '../shared/catalog.mjs';
import {seeds} from '../shared/seeds.mjs';
const c=(id,url='https://example.com/'+id)=>({id,url,title:'동일 이름',visible:true,kind:'external',category:'vod',playbackCheck:{anonymous:true,played:true,url,checkedAt:'2026-12-28T00:00:00Z'}});
test('main navigation consolidates TV and exposes external sites directly',()=>{
 assert.deepEqual(mainMenus.map(x=>x[1]),['홈','TV','라디오','외부 사이트','즐겨찾기']);
 assert.equal(menuGroup({...c('tv'),kind:'iptv',category:'live'}),'tv');
 assert.equal(menuGroup({...c('external'),category:'vod'}),'external');
 assert.equal(menuGroup(seeds.find(c=>c.id==='kbs-21')),'radio');
});
test('deduplicate exact URLs and official channels, never just titles',()=>{
 const list=viewingCatalog([c('a'),c('b'),c('copy','https://example.com/a#video')]);
 assert.deepEqual(list.map(c=>c.id),['a','b']);
 const official=seeds.find(c=>c.url==='https://www.sbs.co.kr/live/S03');
 assert.ok(official);
 assert.equal(viewingCatalog([seeds[0],official]).length,1);
 const a={...c('ip-a'),kind:'iptv',iptv:{tvgId:'YTN.kr@SD'}},b={...c('ip-b'),kind:'iptv',iptv:{tvgId:'YTN.kr'}};
 assert.equal(viewingCatalog([a,b]).length,1);
 const kbs=seeds.find(c=>c.id==='kbs-81');
 assert.equal(viewingCatalog([kbs,{...a,iptv:{tvgId:'KR5100001TH'}}]).length,1);
 assert.equal(viewingCatalog([seeds.find(c=>c.id==='yt-ytn'),a,b]).length,1);
 for(const id of ['ebs','kbs','ext-tvchosun','ext-jtbc','yt-ytn','yt-kbs'])assert.equal(watchable(seeds.find(c=>c.id===id)),false,id);
});
test('legacy verified, landing pages and link collections cannot establish anonymous VOD playback',()=>{
 const vod={...c('vod'),category:'vod',verified:true,playbackCheck:undefined};assert.equal(watchable(vod),false);
 const check={anonymous:true,played:true,url:vod.url,checkedAt:'2026-12-28T00:00:00Z'};
 assert.equal(watchable({...vod,playbackCheck:check}),true);
 assert.equal(watchable({...vod,playbackCheck:{...check,url:'https://other.test/'}}),false);
 for(const access of ['login','subscription'])assert.equal(watchable({...vod,access,playbackCheck:check}),false);
});
test('one catalog prevents excluded favorites, recents, search and channel switch reappearance',()=>{
 const list=viewingCatalog(seeds),ids=new Set(list.map(c=>c.id));
 for(const id of ['ott-wavve','ott-tving','drama-links','drama-jusohot','drama-yugiyu','kbs-vod','sbs','sbs-s29','ext-mbc'])assert.equal(ids.has(id),false,id);
 const stored=['drama-links','ott-tving',list[0].id];
 assert.deepEqual(stored.map(id=>list.find(c=>c.id===id)).filter(Boolean).map(c=>c.id),[list[0].id]);
});
