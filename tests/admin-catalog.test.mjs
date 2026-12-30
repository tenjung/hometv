import {test} from 'node:test';
import assert from 'node:assert/strict';
import {adminCategoryCounts,adminReturnId,adminStatus,filterAdminChannels} from '../shared/admin-catalog.mjs';
import {seeds} from '../shared/seeds.mjs';

const channel=(id,extra={})=>({id,title:id,url:'https://example.org/'+id,originalUrl:'',kind:'external',category:'vod',visible:true,alternatives:[],...extra});
test('admin categories retain hidden, restricted and duplicate source records',()=>{
 const radio=seeds.find(c=>c.id==='kbs-21');assert.ok(radio);
 const channels=[channel('a'),channel('hidden',{visible:false}),channel('restricted',{access:'login'}),channel('copy',{url:'https://example.org/a'}),channel('tv',{kind:'hls',category:'live'}),channel('sample',{kind:'mp4'}),radio];
 assert.deepEqual(adminCategoryCounts(channels),{all:7,tv:1,radio:1,external:4,home:1});
 assert.deepEqual(filterAdminChannels(channels,{category:'external'}).map(c=>c.id),['a','hidden','restricted','copy']);
 assert.deepEqual(filterAdminChannels(channels),channels);
});
test('explicit hiding takes precedence over policy exclusion',()=>{
 assert.equal(adminStatus(channel('a')),'eligible');
 assert.equal(adminStatus(channel('a',{visible:false,access:'subscription'})),'hidden');
 assert.equal(adminStatus(channel('a',{access:'subscription'})),'excluded');
 assert.equal(adminStatus(channel('a',{url:'https://onair.imbc.com/',category:'live'})),'excluded');
});
test('search matches title, primary, original and alternate addresses, ignoring case and surrounding whitespace',()=>{
 const c=channel('first',{title:'나의 방송',url:'https://example.org/First',originalUrl:'https://origin.example.org/page',alternatives:[{title:'다른 주소',url:'https://backup.example.org/Second'}]});
 for(const query of ['방송',' FIRST ','ORIGIN.EXAMPLE','/second','   '])assert.deepEqual(filterAdminChannels([c],{query}),[c]);
 assert.deepEqual(filterAdminChannels([c],{query:'unmatched'}),[]);
});
test('category, status and search combine without changing source order or category counts',()=>{
 const list=[channel('external1',{visible:false}),channel('external2'),channel('tv',{kind:'hls',category:'live',visible:false})];
 const before=structuredClone(list);
 assert.deepEqual(filterAdminChannels(list,{category:'external',status:'hidden',query:'external'}).map(c=>c.id),['external1']);
 assert.deepEqual(filterAdminChannels(list,{category:'radio',status:'hidden'}),[]);
 assert.deepEqual(list,before);assert.equal(adminCategoryCounts(list).all,3);
});
test('return focus keeps the edited row or selects a surviving neighbour after movement/deletion',()=>{
 assert.equal(adminReturnId(['a','b','c'],'b',['a','b','c']),'b');
 assert.equal(adminReturnId(['a','b','c','d'],'b',['a','d']),'d');
 assert.equal(adminReturnId(['a','b','c'],'c',['a','b']),'b');
 assert.equal(adminReturnId(['a'],'a',['new']),'new');
 assert.equal(adminReturnId(['a'],'a',[]),null);
});
